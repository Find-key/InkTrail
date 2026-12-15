package com.inktrail.reader.ui.reader

import kotlin.math.atan2

/**
 * Pure-Kotlin angular accumulator for the focus-line circular dial gesture.
 *
 * In Android screen coordinates (+x right, +y down), clockwise rotation increases
 * `atan2(dy, dx)`. Crossing the +-180 deg discontinuity is normalized to [-180, 180].
 *
 * Returns the signed number of line steps to advance:
 * - positive -> clockwise -> next line(s)
 * - negative -> counter-clockwise -> previous line(s)
 */
class FocusDialTracker(
    private var sensitivity: Float = 1.0f
) {
    private var lastAngleDeg: Float? = null
    private var prevVecX: Float? = null
    private var prevVecY: Float? = null
    private var accumulatedDeg: Float = 0f

    fun setSensitivity(value: Float) {
        sensitivity = value.coerceIn(0.5f, 2.5f)
    }

    fun reset() {
        lastAngleDeg = null
        prevVecX = null
        prevVecY = null
        accumulatedDeg = 0f
    }

    /**
     * Center-free circular gesture tracking using the turning angle between consecutive
     * drag segments. Works anywhere on screen without a fixed dial center:
     * - clockwise turn -> positive steps (next line)
     * - counter-clockwise turn -> negative steps (previous line)
     */
    fun onDragDelta(dx: Float, dy: Float, minSegmentPx: Float = 10f): Int {
        if (dx * dx + dy * dy < minSegmentPx * minSegmentPx) return 0
        val px = prevVecX
        val py = prevVecY
        prevVecX = dx
        prevVecY = dy
        if (px == null || py == null) return 0

        val cross = px * dy - py * dx
        val dot = px * dx + py * dy
        val turnDeg = Math.toDegrees(atan2(cross.toDouble(), dot.toDouble())).toFloat()
        return accumulateDelta(turnDeg)
    }

    fun onPointerAngle(dx: Float, dy: Float, minRadiusPx: Float = 8f): Int {
        if (dx * dx + dy * dy < minRadiusPx * minRadiusPx) return 0
        val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        val prev = lastAngleDeg
        lastAngleDeg = angleDeg
        if (prev == null) return 0

        var delta = angleDeg - prev
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return accumulateDelta(delta)
    }

    private fun accumulateDelta(deltaDeg: Float): Int {
        accumulatedDeg += deltaDeg
        val stepDeg = BASE_DEGREES_PER_STEP / sensitivity
        var steps = 0
        while (accumulatedDeg >= stepDeg) {
            accumulatedDeg -= stepDeg
            steps++
        }
        while (accumulatedDeg <= -stepDeg) {
            accumulatedDeg += stepDeg
            steps--
        }
        return steps
    }

    companion object {
        const val BASE_DEGREES_PER_STEP = 45f
    }
}
