package com.inktrail.reader.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inktrail.reader.ui.theme.LocalInkDesignTokens
import kotlin.math.abs
import kotlin.math.roundToInt

private fun snapSliderValue(
    rawValue: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int
): Float {
    val start = range.start.takeIf { it.isFinite() } ?: 0f
    val end = range.endInclusive.takeIf { it.isFinite() } ?: start
    val safeMin = minOf(start, end)
    val safeMax = maxOf(start, end)
    if (!rawValue.isFinite()) {
        return safeMin
    }
    val span = (safeMax - safeMin).takeIf { it > 0f } ?: return safeMin
    val clamped = rawValue.coerceIn(safeMin, safeMax)
    if (steps <= 0) return clamped
    val rawFrac = ((clamped - safeMin) / span).coerceIn(0f, 1f)
    val segments = steps + 1
    val steppedFrac = (rawFrac * segments).roundToInt().toFloat() / segments.toFloat()
    return (safeMin + steppedFrac * span).coerceIn(safeMin, safeMax)
}

/**
 * Minimalist ink-style slider replacing Material 3 expressive chunky tracks.
 * Supports accessible range/step semantics, one-shot `SetProgress` commit, distinct
 * end vs cancel / disabled interruption handling, and 48dp minimum touch height while keeping
 * existing drag preview vs commit behavior intact.
 */
@Composable
fun InkSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color = activeTrackColor,
    thumbBorderColor: Color = Color.White,
    trackHeight: Dp = 3.dp,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
    contentDescription: String? = null,
    stateDescription: String? = null,
    disabledActiveTrackColor: Color = inkDisabledContentColor(LocalInkDesignTokens.current.isEink, activeTrackColor),
    disabledInactiveTrackColor: Color = inkDisabledContainerColor(LocalInkDesignTokens.current.isEink, activeTrackColor),
    disabledThumbColor: Color = disabledActiveTrackColor,
    disabledThumbBorderColor: Color = thumbBorderColor,
    onValueChangeCancelled: (() -> Unit)? = null
) {
    val density = LocalDensity.current
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    val dragSession = remember {
        object {
            var active = false
        }
    }

    val safeStart = valueRange.start.takeIf { it.isFinite() } ?: 0f
    val safeEnd = valueRange.endInclusive.takeIf { it.isFinite() } ?: safeStart
    val safeRange = minOf(safeStart, safeEnd)..maxOf(safeStart, safeEnd)
    val coercedValue = if (value.isFinite()) {
        value.coerceIn(safeRange.start, safeRange.endInclusive)
    } else {
        safeRange.start
    }

    val latestEnabled by rememberUpdatedState(enabled)
    val latestValue by rememberUpdatedState(coercedValue)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestOnCancelled by rememberUpdatedState(onValueChangeCancelled)
    val latestRange by rememberUpdatedState(safeRange)
    val latestSteps by rememberUpdatedState(steps)

    val isEink = LocalInkDesignTokens.current.isEink

    fun finishActiveDrag() {
        if (!dragSession.active) return
        dragSession.active = false
        isDragging = false
        latestOnFinished?.invoke()
    }

    fun cancelActiveDrag() {
        if (!dragSession.active) return
        dragSession.active = false
        isDragging = false
        latestOnCancelled?.invoke()
    }

    LaunchedEffect(enabled) {
        if (!enabled) {
            cancelActiveDrag()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cancelActiveDrag()
        }
    }

    val thumbRadiusTarget = if (enabled && isDragging) 9.5.dp else 7.5.dp
    val thumbRadius by animateDpAsState(
        targetValue = if (isEink) 7.5.dp else thumbRadiusTarget,
        label = "thumbRadius"
    )
    val effectiveThumbRadius = if (isEink) thumbRadiusTarget else thumbRadius

    val span = (safeRange.endInclusive - safeRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((coercedValue - safeRange.start) / span).coerceIn(0f, 1f)

    val resolvedActiveTrackColor = if (enabled) activeTrackColor else disabledActiveTrackColor
    val resolvedInactiveTrackColor = if (enabled) inactiveTrackColor else disabledInactiveTrackColor
    val resolvedThumbColor = if (enabled) thumbColor else disabledThumbColor
    val resolvedThumbBorderColor = if (enabled) thumbBorderColor else disabledThumbBorderColor

    fun mapOffsetToValue(x: Float): Float {
        val pad = with(density) { 10.dp.toPx() }
        val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
        val rawFrac = ((x - pad) / usable).coerceIn(0f, 1f)
        val range = latestRange
        val rangeSpan = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
        return snapSliderValue(range.start + rawFrac * rangeSpan, range, latestSteps)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = InkMinimumTouchSize)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(safeRange, steps) {
                detectTapGestures { pos ->
                    if (!latestEnabled) return@detectTapGestures
                    latestOnValueChange(mapOffsetToValue(pos.x))
                    latestOnFinished?.invoke()
                }
            }
            .pointerInput(safeRange, steps) {
                detectHorizontalDragGestures(
                    onDragStart = { pos ->
                        if (!latestEnabled) {
                            dragSession.active = false
                            isDragging = false
                            return@detectHorizontalDragGestures
                        }
                        dragSession.active = true
                        isDragging = true
                        latestOnValueChange(mapOffsetToValue(pos.x))
                    },
                    onDragEnd = {
                        if (latestEnabled) {
                            finishActiveDrag()
                        } else {
                            cancelActiveDrag()
                        }
                    },
                    onDragCancel = {
                        cancelActiveDrag()
                    },
                    onHorizontalDrag = { change, _ ->
                        if (!latestEnabled || !dragSession.active) return@detectHorizontalDragGestures
                        change.consume()
                        latestOnValueChange(mapOffsetToValue(change.position.x))
                    }
                )
            }
            .semantics(mergeDescendants = true) {
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
                if (!stateDescription.isNullOrBlank()) {
                    this.stateDescription = stateDescription
                }
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = coercedValue,
                    range = safeRange,
                    steps = steps.coerceAtLeast(0)
                )
                if (!enabled) {
                    disabled()
                }
                setProgress { targetValue ->
                    if (!enabled || !targetValue.isFinite()) {
                        return@setProgress false
                    }
                    val snapped = snapSliderValue(targetValue, latestRange, latestSteps)
                    if (abs(snapped - latestValue) > 1e-4f) {
                        latestOnValueChange(snapped)
                        latestOnFinished?.invoke()
                        true
                    } else {
                        false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(32.dp)) {
            val pad = 10.dp.toPx()
            val usable = (size.width - pad * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val trackH = trackHeight.toPx()
            val radius = CornerRadius(trackH / 2f, trackH / 2f)

            // Inactive background track
            drawRoundRect(
                color = resolvedInactiveTrackColor,
                topLeft = Offset(pad, centerY - trackH / 2f),
                size = Size(usable, trackH),
                cornerRadius = radius
            )

            // Active filled track
            val activeW = usable * fraction
            if (activeW > 0f) {
                drawRoundRect(
                    color = resolvedActiveTrackColor,
                    topLeft = Offset(pad, centerY - trackH / 2f),
                    size = Size(activeW, trackH),
                    cornerRadius = radius
                )
            }

            // Thumb halo while dragging
            val thumbX = pad + activeW
            val tRadiusPx = effectiveThumbRadius.toPx()
            if (enabled && isDragging) {
                drawCircle(
                    color = activeTrackColor.copy(alpha = 0.18f),
                    radius = tRadiusPx + 5.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
            }

            // Outer border & thumb core
            drawCircle(
                color = resolvedThumbBorderColor,
                radius = tRadiusPx,
                center = Offset(thumbX, centerY)
            )
            drawCircle(
                color = resolvedThumbColor,
                radius = (tRadiusPx - 1.5.dp.toPx()).coerceAtLeast(2f),
                center = Offset(thumbX, centerY)
            )
        }
    }
}
