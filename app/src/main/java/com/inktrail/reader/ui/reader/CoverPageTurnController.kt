package com.inktrail.reader.ui.reader

import com.inktrail.reader.domain.model.PageTurnMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Discrete page-turn direction for [PageTurnMode.COVER], derived from the continuous horizontal
 * offset with a 0.5 px dead zone so Composition only updates when direction transitions rather
 * than on every animation or drag frame.
 */
internal enum class CoverTurnDirection {
    IDLE,
    NEXT,
    PREV
}

internal data class CoverPageSlots(
    val direction: CoverTurnDirection,
    val underIndex: Int?,
    val overIndex: Int
)

internal fun resolveCoverTurnDirection(offsetPx: Float): CoverTurnDirection = when {
    offsetPx < -0.5f -> CoverTurnDirection.NEXT
    offsetPx > 0.5f -> CoverTurnDirection.PREV
    else -> CoverTurnDirection.IDLE
}

internal fun resolveCoverPageSlots(
    direction: CoverTurnDirection,
    safeIndex: Int,
    pageCount: Int
): CoverPageSlots = when {
    direction == CoverTurnDirection.NEXT && safeIndex + 1 < pageCount -> CoverPageSlots(
        direction = CoverTurnDirection.NEXT,
        underIndex = safeIndex,
        overIndex = safeIndex + 1
    )
    direction == CoverTurnDirection.PREV && safeIndex > 0 -> CoverPageSlots(
        direction = CoverTurnDirection.PREV,
        underIndex = safeIndex - 1,
        overIndex = safeIndex
    )
    else -> CoverPageSlots(
        direction = CoverTurnDirection.IDLE,
        underIndex = null,
        overIndex = safeIndex
    )
}

internal fun computeCoverOverTranslationX(
    direction: CoverTurnDirection,
    offsetPx: Float,
    containerWidthPx: Float
): Float = when (direction) {
    CoverTurnDirection.NEXT -> (containerWidthPx + offsetPx).coerceAtLeast(0f)
    CoverTurnDirection.PREV -> offsetPx.coerceAtLeast(0f)
    CoverTurnDirection.IDLE -> 0f
}

/**
 * Coordinates page-turn animations and horizontal drag gestures for [PageTurnMode.COVER]
 * and [PageTurnMode.NONE], guaranteeing a single active animation [Job], clean cancellation
 * on user drag/reverse turns, idempotent offset reset, and at-most-once page settlement.
 *
 * Discrete state transitions (page index, dragging/animating lifecycle) notify [onStateChanged],
 * while continuous manual drag offsets notify [onDragOffsetChanged] so UI layers can defer
 * offset reads to draw/graphicsLayer phases without recomposing on every drag move.
 */
internal class CoverPageTurnController(
    initialIndex: Int,
    initialGeneration: Long,
    private val scope: CoroutineScope,
    private val snapOffset: suspend (Float) -> Unit,
    private val animateOffsetTo: suspend (targetPx: Float, durationMillis: Int) -> Unit,
    private val onScrollStateChanged: (Boolean) -> Unit,
    private val onSettlePage: (Int) -> Unit,
    private val onStateChanged: () -> Unit = {},
    private val onDragOffsetChanged: (Float) -> Unit = {}
) {
    var currentIndex: Int = initialIndex.coerceAtLeast(0)
        private set

    var manualDragOffsetPx: Float = 0f
        private set

    var isAnimatingTurn: Boolean = false
        private set

    var isDragging: Boolean = false
        private set

    var noneDragAccumPx: Float = 0f
        private set

    private var activeAnimJob: Job? = null
    private var activeAnimToken: Long = 0L
    private var activeAnimTargetIndex: Int? = null

    private var lastSyncedGeneration: Long = initialGeneration
    private var pendingSyncTargetIndex: Int? = null

    fun safeIndex(pageCount: Int): Int {
        if (pageCount <= 0) return 0
        return currentIndex.coerceIn(0, pageCount - 1)
    }

    fun syncWindowGeneration(
        generation: Long,
        targetPagerIndex: Int,
        pageCount: Int
    ) {
        if (pageCount <= 0) return
        val clampedTarget = targetPagerIndex.coerceIn(0, pageCount - 1)
        if (generation != lastSyncedGeneration) {
            lastSyncedGeneration = generation
            if (!isAnimatingTurn && !isDragging) {
                currentIndex = clampedTarget
                pendingSyncTargetIndex = null
            } else {
                pendingSyncTargetIndex = clampedTarget
            }
        } else if (!isAnimatingTurn && !isDragging && currentIndex >= pageCount) {
            currentIndex = pageCount - 1
        }
    }

    fun onModeChanged(mode: PageTurnMode, pageCount: Int) {
        if (mode == PageTurnMode.NONE && (isAnimatingTurn || isDragging)) {
            cancelActiveAnimation()
            isDragging = false
            manualDragOffsetPx = 0f
            noneDragAccumPx = 0f
            onDragOffsetChanged(0f)
            applyPendingSyncIfIdle(pageCount)
            onStateChanged()
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                snapOffset(0f)
            }
            onScrollStateChanged(false)
        }
    }

    fun turnToPage(
        targetIdx: Int,
        mode: PageTurnMode,
        widthPx: Float,
        pageCount: Int
    ) {
        if (pageCount <= 0 || isDragging) return
        val clamped = targetIdx.coerceIn(0, pageCount - 1)
        val baseIndex = safeIndex(pageCount)

        if (mode == PageTurnMode.NONE) {
            cancelActiveAnimation()
            manualDragOffsetPx = 0f
            noneDragAccumPx = 0f
            onDragOffsetChanged(0f)
            pendingSyncTargetIndex = null
            val changed = clamped != baseIndex
            if (changed) {
                currentIndex = clamped
            }
            onStateChanged()
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                snapOffset(0f)
            }
            if (changed) {
                onSettlePage(clamped)
            }
            onScrollStateChanged(false)
            return
        }

        if (isAnimatingTurn && activeAnimTargetIndex == clamped) {
            return
        }

        if (clamped == baseIndex && !isAnimatingTurn) {
            return
        }

        cancelActiveAnimation()

        if (clamped == baseIndex) {
            // Reversed back to base page while an animation had not settled yet.
            val token = ++activeAnimToken
            activeAnimTargetIndex = null
            isAnimatingTurn = true
            onStateChanged()
            onScrollStateChanged(true)
            activeAnimJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    animateOffsetTo(0f, SNAP_BACK_DURATION_MS)
                    if (!isActive || token != activeAnimToken) return@launch
                    snapOffset(0f)
                    applyPendingSyncIfIdle(pageCount)
                } finally {
                    finishAnimationIfOwner(token)
                }
            }
            return
        }

        val goingNext = clamped > baseIndex
        val width = widthPx.coerceAtLeast(1f)
        val token = ++activeAnimToken
        activeAnimTargetIndex = clamped
        isAnimatingTurn = true
        pendingSyncTargetIndex = null
        onStateChanged()
        onScrollStateChanged(true)

        activeAnimJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                snapOffset(0f)
                animateOffsetTo(if (goingNext) -width else width, TURN_DURATION_MS)
                if (!isActive || token != activeAnimToken) return@launch

                currentIndex = clamped
                snapOffset(0f)
                activeAnimTargetIndex = null
                isAnimatingTurn = false
                onStateChanged()
                onSettlePage(clamped)
            } finally {
                finishAnimationIfOwner(token)
            }
        }
    }

    fun onDragStart(
        currentAnimOffsetPx: Float,
        widthPx: Float,
        pageCount: Int
    ) {
        if (pageCount <= 0) return
        val baseIndex = safeIndex(pageCount)
        val width = widthPx.coerceAtLeast(1f)
        val minDrag = if (baseIndex + 1 < pageCount) -width else 0f
        val maxDrag = if (baseIndex > 0) width else 0f

        val wasAnimating = isAnimatingTurn
        cancelActiveAnimation()

        isDragging = true
        manualDragOffsetPx = if (wasAnimating) currentAnimOffsetPx.coerceIn(minDrag, maxDrag) else 0f
        noneDragAccumPx = 0f
        onDragOffsetChanged(manualDragOffsetPx)
        onStateChanged()
        onScrollStateChanged(true)
    }

    fun onHorizontalDrag(
        dragAmount: Float,
        mode: PageTurnMode,
        widthPx: Float,
        pageCount: Int
    ) {
        if (!isDragging || pageCount <= 0) return
        if (mode == PageTurnMode.NONE) {
            noneDragAccumPx += dragAmount
            return
        }
        val baseIndex = safeIndex(pageCount)
        val width = widthPx.coerceAtLeast(1f)
        val minDrag = if (baseIndex + 1 < pageCount) -width else 0f
        val maxDrag = if (baseIndex > 0) width else 0f
        manualDragOffsetPx = (manualDragOffsetPx + dragAmount).coerceIn(minDrag, maxDrag)
        onDragOffsetChanged(manualDragOffsetPx)
    }

    fun onDragCancel(mode: PageTurnMode, pageCount: Int) {
        if (!isDragging) return
        val startSnap = manualDragOffsetPx
        isDragging = false
        manualDragOffsetPx = 0f
        noneDragAccumPx = 0f
        onDragOffsetChanged(0f)

        if (mode == PageTurnMode.NONE) {
            applyPendingSyncIfIdle(pageCount)
            onStateChanged()
            onScrollStateChanged(false)
            return
        }

        cancelActiveAnimation()
        val token = ++activeAnimToken
        activeAnimTargetIndex = null
        isAnimatingTurn = true
        onStateChanged()

        activeAnimJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                snapOffset(startSnap)
                animateOffsetTo(0f, SNAP_BACK_DURATION_MS)
                if (!isActive || token != activeAnimToken) return@launch
                snapOffset(0f)
                applyPendingSyncIfIdle(pageCount)
            } finally {
                finishAnimationIfOwner(token)
            }
        }
    }

    fun onDragEnd(
        mode: PageTurnMode,
        widthPx: Float,
        velocityX: Float,
        pageCount: Int
    ) {
        if (!isDragging) return
        val width = widthPx.coerceAtLeast(1f)
        val baseIndex = safeIndex(pageCount)

        if (mode == PageTurnMode.NONE) {
            val cur = noneDragAccumPx
            isDragging = false
            manualDragOffsetPx = 0f
            noneDragAccumPx = 0f
            onDragOffsetChanged(0f)
            val nextIdx = when {
                (cur < -width * NONE_DRAG_THRESHOLD || velocityX < -NONE_VELOCITY_THRESHOLD) &&
                    baseIndex + 1 < pageCount -> baseIndex + 1
                (cur > width * NONE_DRAG_THRESHOLD || velocityX > NONE_VELOCITY_THRESHOLD) &&
                    baseIndex > 0 -> baseIndex - 1
                else -> null
            }
            if (nextIdx != null) {
                currentIndex = nextIdx
                pendingSyncTargetIndex = null
                onStateChanged()
                onSettlePage(nextIdx)
            } else {
                applyPendingSyncIfIdle(pageCount)
                onStateChanged()
            }
            onScrollStateChanged(false)
            return
        }

        val cur = manualDragOffsetPx
        val targetIdx: Int? = when {
            (cur < -width * COVER_DRAG_THRESHOLD || velocityX < -COVER_VELOCITY_THRESHOLD) &&
                baseIndex + 1 < pageCount -> baseIndex + 1
            (cur > width * COVER_DRAG_THRESHOLD || velocityX > COVER_VELOCITY_THRESHOLD) &&
                baseIndex > 0 -> baseIndex - 1
            else -> null
        }

        cancelActiveAnimation()
        val token = ++activeAnimToken
        activeAnimTargetIndex = targetIdx
        isDragging = false
        manualDragOffsetPx = 0f
        isAnimatingTurn = true
        onDragOffsetChanged(0f)
        if (targetIdx != null) {
            pendingSyncTargetIndex = null
        }
        onStateChanged()

        activeAnimJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                snapOffset(cur)
                if (targetIdx != null) {
                    val animTarget = if (targetIdx > baseIndex) -width else width
                    animateOffsetTo(animTarget, DRAG_SETTLE_DURATION_MS)
                    if (!isActive || token != activeAnimToken) return@launch

                    currentIndex = targetIdx
                    snapOffset(0f)
                    activeAnimTargetIndex = null
                    isAnimatingTurn = false
                    onStateChanged()
                    onSettlePage(targetIdx)
                } else {
                    animateOffsetTo(0f, SNAP_BACK_ANIM_DURATION_MS)
                    if (!isActive || token != activeAnimToken) return@launch
                    snapOffset(0f)
                    applyPendingSyncIfIdle(pageCount)
                }
            } finally {
                finishAnimationIfOwner(token)
            }
        }
    }

    private fun cancelActiveAnimation() {
        activeAnimToken++
        activeAnimTargetIndex = null
        isAnimatingTurn = false
        activeAnimJob?.cancel()
        activeAnimJob = null
    }

    private suspend fun finishAnimationIfOwner(token: Long) {
        if (token != activeAnimToken) return
        activeAnimJob = null
        activeAnimTargetIndex = null
        isAnimatingTurn = false
        withContext(NonCancellable) {
            try {
                snapOffset(0f)
            } catch (_: CancellationException) {
                // Ignore
            }
        }
        onStateChanged()
        if (!isDragging) {
            onScrollStateChanged(false)
        }
    }

    private fun applyPendingSyncIfIdle(pageCount: Int) {
        val pending = pendingSyncTargetIndex ?: return
        if (isDragging || pageCount <= 0) return
        val clamped = pending.coerceIn(0, pageCount - 1)
        pendingSyncTargetIndex = null
        if (currentIndex != clamped) {
            currentIndex = clamped
            onStateChanged()
        }
    }

    companion object {
        private const val TURN_DURATION_MS = 220
        private const val DRAG_SETTLE_DURATION_MS = 200
        private const val SNAP_BACK_ANIM_DURATION_MS = 180
        private const val SNAP_BACK_DURATION_MS = 160

        private const val COVER_DRAG_THRESHOLD = 0.18f
        private const val COVER_VELOCITY_THRESHOLD = 500f
        private const val NONE_DRAG_THRESHOLD = 0.12f
        private const val NONE_VELOCITY_THRESHOLD = 450f
    }
}
