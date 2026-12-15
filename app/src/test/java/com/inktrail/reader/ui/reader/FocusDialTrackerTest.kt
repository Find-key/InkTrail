package com.inktrail.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class FocusDialTrackerTest {

    @Test
    fun `clockwise advances positive steps and counter-clockwise reverses`() {
        val tracker = FocusDialTracker(sensitivity = 1.0f) // 55 deg per step
        // Start at 0 deg (right)
        assertEquals(0, tracker.onPointerAngle(100f, 0f))
        // Move clockwise 120 deg -> +2 steps
        val rad120 = Math.toRadians(120.0)
        assertEquals(2, tracker.onPointerAngle((100.0 * cos(rad120)).toFloat(), (100.0 * sin(rad120)).toFloat()))
        // Move clockwise across 180 deg wrap: 120 -> 170 (+50 + 10 = 60 -> +1 step, rem 5) -> -130 (+60 + 5 = 65 -> +1 step)
        assertEquals(1, tracker.onPointerAngle(100f * cos(Math.toRadians(170.0)).toFloat(), 100f * sin(Math.toRadians(170.0)).toFloat()))
        assertEquals(1, tracker.onPointerAngle(100f * cos(Math.toRadians(-130.0)).toFloat(), 100f * sin(Math.toRadians(-130.0)).toFloat()))

        // Move counter-clockwise back by 120 deg -> -2 steps
        tracker.reset()
        assertEquals(0, tracker.onPointerAngle((100.0 * cos(rad120)).toFloat(), (100.0 * sin(rad120)).toFloat()))
        assertEquals(-2, tracker.onPointerAngle(100f, 0f))
    }

    @Test
    fun `higher sensitivity requires fewer degrees per step`() {
        val tracker = FocusDialTracker(sensitivity = 2.0f) // 27.5 deg per step
        assertEquals(0, tracker.onPointerAngle(100f, 0f))
        val rad = Math.toRadians(60.0)
        assertEquals(2, tracker.onPointerAngle((100.0 * cos(rad)).toFloat(), (100.0 * sin(rad)).toFloat()))
    }

    @Test
    fun `center-free drag delta detects clockwise and counter-clockwise circles without jumping`() {
        val tracker = FocusDialTracker(sensitivity = 1.0f) // 55 deg per step, single-step capped
        // Clockwise square-ish path: right -> down -> left -> up (each turn clamped to +55 deg = +1 step)
        assertEquals(0, tracker.onDragDelta(35f, 0f))
        assertEquals(1, tracker.onDragDelta(0f, 35f))
        assertEquals(1, tracker.onDragDelta(-35f, 0f))
        assertEquals(1, tracker.onDragDelta(0f, -35f))

        // Counter-clockwise path: right -> up -> left (-1 step each)
        tracker.reset()
        assertEquals(0, tracker.onDragDelta(35f, 0f))
        assertEquals(-1, tracker.onDragDelta(0f, -35f))
        assertEquals(-1, tracker.onDragDelta(-35f, 0f))
    }
}
