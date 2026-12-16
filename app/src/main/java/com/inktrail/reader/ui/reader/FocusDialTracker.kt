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
     * Center-free circular gesture tracking using smoothed turning angles between
     * drag segments, tuned for one-handed thumb arcs:
     * - ignores sub-threshold touch jitter
     * - clamps sharp spikes / 180-deg reversals
     * - advances at most 1 line per event so lines never jump unexpectedly
     */
    fun onDragDelta(dx: Float, dy: Float, minSegmentPx: Float = 28f): Int {
        if (dx * dx + dy * dy < minSegmentPx * minSegmentPx) return 0
        val px = prevVecX
        val py = prevVecY
        prevVecX = dx
        prevVecY = dy
        if (px == null || py == null) return 0

        val cross = px * dy - py * dx
        val dot = px * dx + prevVecY_safe(py) * dy
        val rawTurnDeg = Math.toDegrees(atan2(cross.toDouble(), dot.toDouble())).toFloat()

        // Ignore near-180-degree reversals caused by finger lift/wobble at arc endpoints.
        if (kotlin.math.abs(rawTurnDeg) > MAX_VALID_TURN_DEG) return 0

        val clampedTurn = rawTurnDeg.coerceIn(-MAX_TURN_PER_SEGMENT_DEG, MAX_TURN_PER_SEGMENT_DEG)

        // When direction flips cleanly, bleed off opposite residual momentum to avoid wobble.
        if ((accumulatedDeg > 0f && clampedTurn < -8f) || (accumulatedDeg < 0f && clampedTurn > 8f)) {
            accumulatedDeg *= 0.25f
        }
        return accumulateDelta(clampedTurn, singleStepCap = true)
    }

    private fun prevVecY_safe(py: Float): Float = py

    fun onPointerAngle(dx: Float, dy: Float, minRadiusPx: Float = 8f): Int {
        if (dx * dx + dy * dy < minRadiusPx * minRadiusPx) return 0
        val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        val prev = lastAngleDeg
        lastAngleDeg = angleDeg
        if (prev == null) return 0

        var delta = angleDeg - prev
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return accumulateDelta(delta, singleStepCap = false)
    }

    private fun accumulateDelta(deltaDeg: Float, singleStepCap: Boolean): Int {
        accumulatedDeg += deltaDeg
        val stepDeg = BASE_DEGREES_PER_STEP / sensitivity
        if (singleStepCap) {
            return when {
                accumulatedDeg >= stepDeg -> {
                    accumulatedDeg = (accumulatedDeg - stepDeg).coerceAtMost(stepDeg * 0.4f)
                    1
                }
                accumulatedDeg <= -stepDeg -> {
                    accumulatedDeg = (accumulatedDeg + stepDeg).coerceAtLeast(-stepDeg * 0.4f)
                    -1
                }
                else -> 0
            }
        }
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
        const val BASE_DEGREES_PER_STEP = 55f
        private const val MAX_TURN_PER_SEGMENT_DEG = 55f
        private const val MAX_VALID_TURN_DEG = 135f
    }
}
