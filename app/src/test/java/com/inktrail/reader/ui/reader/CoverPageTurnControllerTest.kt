package com.inktrail.reader.ui.reader

import com.inktrail.reader.domain.model.PageTurnMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoverPageTurnControllerTest {

    private class TestHarness(
        initialIndex: Int = 1,
        initialGeneration: Long = 1L,
        scope: kotlinx.coroutines.CoroutineScope
    ) {
        var offsetPx: Float = 0f
        var animGate: CompletableDeferred<Unit>? = null
        val settledPages = mutableListOf<Int>()
        val scrollStates = mutableListOf<Boolean>()

        val controller = CoverPageTurnController(
            initialIndex = initialIndex,
            initialGeneration = initialGeneration,
            scope = scope,
            snapOffset = { target -> offsetPx = target },
            animateOffsetTo = { target, _ ->
                animGate?.await()
                offsetPx = target
            },
            onScrollStateChanged = { scrolling -> scrollStates += scrolling },
            onSettlePage = { idx -> settledPages += idx }
        )
    }

    @Test
    fun `rapid consecutive clicks do not trigger duplicate settlement and reset offset to zero`() = runTest {
        val harness = TestHarness(initialIndex = 1, scope = this)
        val gate = CompletableDeferred<Unit>()
        harness.animGate = gate

        // Click Next twice while first animation is still in flight
        harness.controller.turnToPage(targetIdx = 2, mode = PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)
        harness.controller.turnToPage(targetIdx = 2, mode = PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)
        assertTrue(harness.controller.isAnimatingTurn)
        assertEquals(0, harness.settledPages.size)

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(harness.controller.isAnimatingTurn)
        assertEquals(2, harness.controller.currentIndex)
        assertEquals(0f, harness.offsetPx, 0.001f)
        assertEquals(listOf(2), harness.settledPages)
        assertFalse(harness.scrollStates.last())
    }

    @Test
    fun `reversing turn mid-animation cancels prior turn without settling cancelled target`() = runTest {
        val harness = TestHarness(initialIndex = 1, scope = this)
        val firstGate = CompletableDeferred<Unit>()
        harness.animGate = firstGate

        // Start 1 -> 2
        harness.controller.turnToPage(targetIdx = 2, mode = PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)
        assertTrue(harness.controller.isAnimatingTurn)

        // Mid-animation reverse to 0
        val secondGate = CompletableDeferred<Unit>()
        harness.animGate = secondGate
        harness.controller.turnToPage(targetIdx = 0, mode = PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)

        // Complete both gates; cancelled 1 -> 2 must never commit or settle 2
        firstGate.complete(Unit)
        secondGate.complete(Unit)
        advanceUntilIdle()

        assertFalse(harness.controller.isAnimatingTurn)
        assertEquals(0, harness.controller.currentIndex)
        assertEquals(0f, harness.offsetPx, 0.001f)
        assertEquals(listOf(0), harness.settledPages)
    }

    @Test
    fun `starting drag mid-animation cancels animation and preserves active scroll state`() = runTest {
        val harness = TestHarness(initialIndex = 1, scope = this)
        val gate = CompletableDeferred<Unit>()
        harness.animGate = gate

        harness.controller.turnToPage(targetIdx = 2, mode = PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)
        // Simulate partial animation progress before touch down
        harness.offsetPx = -320f

        harness.controller.onDragStart(currentAnimOffsetPx = harness.offsetPx, widthPx = 1000f, pageCount = 5)
        assertTrue(harness.controller.isDragging)
        assertFalse(harness.controller.isAnimatingTurn)
        assertEquals(-320f, harness.controller.manualDragOffsetPx, 0.001f)

        // Even if the cancelled animation's gate resolves, it must not reset scrollState or overwrite index
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(harness.controller.isDragging)
        assertEquals(1, harness.controller.currentIndex)
        assertTrue(harness.settledPages.isEmpty())
        assertTrue(harness.scrollStates.last())

        // Click during drag is ignored
        harness.controller.turnToPage(targetIdx = 3, mode = PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)
        assertTrue(harness.controller.isDragging)
        assertEquals(1, harness.controller.currentIndex)

        // Drag backwards (cancelling forward turn) -> snaps back to 1
        harness.animGate = null
        harness.controller.onHorizontalDrag(dragAmount = 250f, mode = PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)
        harness.controller.onDragEnd(mode = PageTurnMode.COVER, widthPx = 1000f, velocityX = 0f, pageCount = 5)

        assertFalse(harness.controller.isDragging)
        assertFalse(harness.controller.isAnimatingTurn)
        assertEquals(1, harness.controller.currentIndex)
        assertEquals(0f, harness.offsetPx, 0.001f)
        assertTrue(harness.settledPages.isEmpty())
        assertFalse(harness.scrollStates.last())
    }

    @Test
    fun `rapid consecutive drags cancel prior settle animation and settle final page once`() = runTest {
        val harness = TestHarness(initialIndex = 1, scope = this)
        val settleGate1 = CompletableDeferred<Unit>()
        harness.animGate = settleGate1

        // Drag 1 left past threshold and release -> begins settling 1 -> 2
        harness.controller.onDragStart(0f, widthPx = 1000f, pageCount = 5)
        harness.controller.onHorizontalDrag(-400f, PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)
        harness.controller.onDragEnd(PageTurnMode.COVER, widthPx = 1000f, velocityX = -800f, pageCount = 5)
        assertTrue(harness.controller.isAnimatingTurn)

        // Immediately start Drag 2 before Drag 1's settle animation finishes, dragging right to page 0
        val settleGate2 = CompletableDeferred<Unit>()
        harness.animGate = settleGate2
        harness.controller.onDragStart(currentAnimOffsetPx = -400f, widthPx = 1000f, pageCount = 5)
        harness.controller.onHorizontalDrag(800f, PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)
        harness.controller.onDragEnd(PageTurnMode.COVER, widthPx = 1000f, velocityX = 800f, pageCount = 5)

        settleGate1.complete(Unit)
        settleGate2.complete(Unit)
        advanceUntilIdle()

        assertFalse(harness.controller.isAnimatingTurn)
        assertEquals(0, harness.controller.currentIndex)
        assertEquals(0f, harness.offsetPx, 0.001f)
        assertEquals(listOf(0), harness.settledPages)
    }

    @Test
    fun `chapter boundary turns at index zero and lastIndex do not settle redundantly`() = runTest {
        val harness = TestHarness(initialIndex = 0, scope = this)
        harness.controller.turnToPage(-1, PageTurnMode.COVER, widthPx = 1000f, pageCount = 3)
        assertEquals(0, harness.controller.currentIndex)
        assertTrue(harness.settledPages.isEmpty())

        harness.controller.turnToPage(2, PageTurnMode.NONE, widthPx = 1000f, pageCount = 3)
        assertEquals(2, harness.controller.currentIndex)
        assertEquals(listOf(2), harness.settledPages)

        harness.controller.turnToPage(5, PageTurnMode.COVER, widthPx = 1000f, pageCount = 3)
        assertEquals(2, harness.controller.currentIndex)
        assertEquals(listOf(2), harness.settledPages)
    }

    @Test
    fun `deferred window generation sync applies after snap-back ends`() = runTest {
        val harness = TestHarness(initialIndex = 1, initialGeneration = 1L, scope = this)

        harness.controller.onDragStart(0f, widthPx = 1000f, pageCount = 6)
        // Background neighbor preload increments generation while user is dragging
        harness.controller.syncWindowGeneration(generation = 2L, targetPagerIndex = 4, pageCount = 6)
        assertEquals(1, harness.controller.currentIndex)

        // Drag cancels/snaps back without changing page -> deferred sync applies
        harness.controller.onHorizontalDrag(-20f, PageTurnMode.COVER, widthPx = 1000f, pageCount = 6)
        harness.controller.onDragEnd(PageTurnMode.COVER, widthPx = 1000f, velocityX = 0f, pageCount = 6)

        assertEquals(4, harness.controller.currentIndex)
        assertEquals(0f, harness.offsetPx, 0.001f)
    }

    @Test
    fun `continuous horizontal drag notifies dragOffset channel without firing discrete onStateChanged`() = runTest {
        var discreteStateChanges = 0
        val dragOffsets = mutableListOf<Float>()
        val controller = CoverPageTurnController(
            initialIndex = 1,
            initialGeneration = 1L,
            scope = this,
            snapOffset = {},
            animateOffsetTo = { _, _ -> },
            onScrollStateChanged = {},
            onSettlePage = {},
            onStateChanged = { discreteStateChanges++ },
            onDragOffsetChanged = { dragOffsets += it }
        )

        controller.onDragStart(0f, widthPx = 1000f, pageCount = 5)
        assertEquals(1, discreteStateChanges)
        assertEquals(listOf(0f), dragOffsets)

        // 5 continuous drag moves in COVER mode must NOT trigger discrete state ticks
        repeat(5) {
            controller.onHorizontalDrag(-40f, PageTurnMode.COVER, widthPx = 1000f, pageCount = 5)
        }
        assertEquals(1, discreteStateChanges)
        assertEquals(listOf(0f, -40f, -80f, -120f, -160f, -200f), dragOffsets)

        // Drag end resets dragOffset and emits discrete transition
        controller.onDragEnd(PageTurnMode.COVER, widthPx = 1000f, velocityX = -600f, pageCount = 5)
        assertEquals(0f, dragOffsets.last(), 0.001f)
        assertTrue(discreteStateChanges >= 2)
    }

    @Test
    fun `NONE mode horizontal drag triggers zero discrete state changes during movement`() = runTest {
        var discreteStateChanges = 0
        val controller = CoverPageTurnController(
            initialIndex = 1,
            initialGeneration = 1L,
            scope = this,
            snapOffset = {},
            animateOffsetTo = { _, _ -> },
            onScrollStateChanged = {},
            onSettlePage = {},
            onStateChanged = { discreteStateChanges++ }
        )

        controller.onDragStart(0f, widthPx = 1000f, pageCount = 5)
        assertEquals(1, discreteStateChanges)

        repeat(10) {
            controller.onHorizontalDrag(-25f, PageTurnMode.NONE, widthPx = 1000f, pageCount = 5)
        }
        assertEquals(1, discreteStateChanges)
    }

    @Test
    fun `discrete CoverPageSlots and continuous translationX match original COVER geometry`() {
        // Dead zone [-0.5, 0.5] stays IDLE
        assertEquals(CoverTurnDirection.IDLE, resolveCoverTurnDirection(0f))
        assertEquals(CoverTurnDirection.IDLE, resolveCoverTurnDirection(-0.5f))
        assertEquals(CoverTurnDirection.IDLE, resolveCoverTurnDirection(0.5f))
        assertEquals(CoverTurnDirection.NEXT, resolveCoverTurnDirection(-0.51f))
        assertEquals(CoverTurnDirection.PREV, resolveCoverTurnDirection(0.51f))

        // Mid-book NEXT turn: under=1, over=2, translationX = (width + offset).coerceAtLeast(0f)
        val nextSlots = resolveCoverPageSlots(CoverTurnDirection.NEXT, safeIndex = 1, pageCount = 5)
        assertEquals(CoverPageSlots(CoverTurnDirection.NEXT, underIndex = 1, overIndex = 2), nextSlots)
        assertEquals(800f, computeCoverOverTranslationX(nextSlots.direction, -200f, 1000f), 0.001f)
        assertEquals(0f, computeCoverOverTranslationX(nextSlots.direction, -1200f, 1000f), 0.001f)

        // Mid-book PREV turn: under=0, over=1, translationX = offset.coerceAtLeast(0f)
        val prevSlots = resolveCoverPageSlots(CoverTurnDirection.PREV, safeIndex = 1, pageCount = 5)
        assertEquals(CoverPageSlots(CoverTurnDirection.PREV, underIndex = 0, overIndex = 1), prevSlots)
        assertEquals(300f, computeCoverOverTranslationX(prevSlots.direction, 300f, 1000f), 0.001f)

        // Boundary clamps: NEXT on last page and PREV on first page degrade to IDLE with translationX = 0
        val lastNext = resolveCoverPageSlots(CoverTurnDirection.NEXT, safeIndex = 4, pageCount = 5)
        assertEquals(CoverPageSlots(CoverTurnDirection.IDLE, underIndex = null, overIndex = 4), lastNext)
        assertEquals(0f, computeCoverOverTranslationX(lastNext.direction, -200f, 1000f), 0.001f)

        val firstPrev = resolveCoverPageSlots(CoverTurnDirection.PREV, safeIndex = 0, pageCount = 5)
        assertEquals(CoverPageSlots(CoverTurnDirection.IDLE, underIndex = null, overIndex = 0), firstPrev)
        assertEquals(0f, computeCoverOverTranslationX(firstPrev.direction, 200f, 1000f), 0.001f)
    }
}
