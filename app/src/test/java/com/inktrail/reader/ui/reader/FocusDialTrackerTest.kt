package com.inktrail.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class FocusDialTrackerTest {

    @Test
    fun `clockwise advances positive steps and counter-clockwise reverses`() {
        val tracker = FocusDialTracker(sensitivity = 1.0f) // 45 deg per step
        // Start at 0 deg (right)
        assertEquals(0, tracker.onPointerAngle(100f, 0f))
        // Move clockwise 90 deg (down in screen coords) -> +2 steps
        assertEquals(2, tracker.onPointerAngle(0f, 100f))
        // Move clockwise across 180 deg wrap: 90 -> 170 -> -145 (total +125 deg)
        assertEquals(1, tracker.onPointerAngle(100f * cos(Math.toRadians(170.0)).toFloat(), 100f * sin(Math.toRadians(170.0)).toFloat()))
        assertEquals(1, tracker.onPointerAngle(100f * cos(Math.toRadians(-145.0)).toFloat(), 100f * sin(Math.toRadians(-145.0)).toFloat()))

        // Move counter-clockwise back by 90 deg -> -2 steps
        tracker.reset()
        assertEquals(0, tracker.onPointerAngle(0f, 100f)) // 90 deg
        assertEquals(-2, tracker.onPointerAngle(100f, 0f)) // 0 deg
    }

    @Test
    fun `higher sensitivity requires fewer degrees per step`() {
        val tracker = FocusDialTracker(sensitivity = 2.0f) // 22.5 deg per step
        assertEquals(0, tracker.onPointerAngle(100f, 0f))
        val rad = Math.toRadians(45.0)
        assertEquals(2, tracker.onPointerAngle((100.0 * cos(rad)).toFloat(), (100.0 * sin(rad)).toFloat()))
    }

    @Test
    fun `center-free drag delta detects clockwise and counter-clockwise circles anywhere`() {
        val tracker = FocusDialTracker(sensitivity = 1.0f) // 45 deg per step
        // Clockwise square-ish path: right -> down -> left -> up (each turn is +90 deg = +2 steps)
        assertEquals(0, tracker.onDragDelta(20f, 0f))
        assertEquals(2, tracker.onDragDelta(0f, 20f))
        assertEquals(2, tracker.onDragDelta(-20f, 0f))
        assertEquals(2, tracker.onDragDelta(0f, -20f))

        // Counter-clockwise path: right -> up -> left (-90 deg per turn = -2 steps)
        tracker.reset()
        assertEquals(0, tracker.onDragDelta(20f, 0f))
        assertEquals(-2, tracker.onDragDelta(0f, -20f))
        assertEquals(-2, tracker.onDragDelta(-20f, 0f))
    }
}
