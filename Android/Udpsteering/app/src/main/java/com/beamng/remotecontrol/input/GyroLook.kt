package com.beamng.remotecontrol.input

import kotlin.math.sqrt

/**
 * Aim by turning the phone, on the walking screen: the gyroscope's rotation rate
 * becomes look drag in the units the mod passes to the game's mouse-look.
 *
 * The camera looks where the back of the phone points.
 * Left/right is the rotation about "up" (the gravity direction), so it works the same
 * whether the phone is held upright, tilted or flat. Up/down is the rotation about the
 * screen's horizontal axis, which in landscape is device +y (rotation 90) or -y (270).
 */
object GyroLook {
    /** Look units per degree turned at the game's default field of view (≈ 4500 / 65). */
    const val UNITS_PER_DEGREE = 70f

    private const val DEG_PER_RAD = 57.29578f

    /**
     * [omega]: gyroscope rad/s about device x, y, z. [gravity]: the gravity sensor's
     * vector (pointing up). [rotation]: Surface.ROTATION_*. Returns (x, y) look drag:
     * x right, y down — the same sign as dragging the screen.
     */
    fun delta(omega: FloatArray, gravity: FloatArray, rotation: Int, dtSeconds: Float, speed: Float): Pair<Float, Float> {
        if (omega.size < 3 || gravity.size < 3 || !dtSeconds.isFinite() || dtSeconds <= 0f || !speed.isFinite()) return 0f to 0f
        if (omega.any { !it.isFinite() } || gravity.any { !it.isFinite() }) return 0f to 0f
        val g = sqrt(gravity[0] * gravity[0] + gravity[1] * gravity[1] + gravity[2] * gravity[2])
        if (g < 1f) return 0f to 0f // no gravity reading yet
        // Counter-clockwise about up = turning left.
        val yawRate = (omega[0] * gravity[0] + omega[1] * gravity[1] + omega[2] * gravity[2]) / g
        // About the screen's horizontal axis: positive moves the top edge away from you,
        // so the back of the phone aims down = look down.
        val pitchRate = when (rotation) {
            1 -> omega[1]   // ROTATION_90
            3 -> -omega[1]  // ROTATION_270
            2 -> -omega[0]  // ROTATION_180
            else -> omega[0]
        }
        val k = dtSeconds * DEG_PER_RAD * UNITS_PER_DEGREE * speed
        return (-yawRate * k) to (pitchRate * k)
    }
}

/**
 * Exponential low-pass filter for gyroscope aim deltas: damps hand tremor while
 * keeping intentional turns responsive. [smoothing] 0 = pass-through, 0.85 = heavy.
 */
class GyroLookSmoother {
    private var sx = 0f
    private var sy = 0f

    fun filter(dx: Float, dy: Float, smoothing: Float): Pair<Float, Float> {
        if (!dx.isFinite() || !dy.isFinite()) return 0f to 0f
        val s = if (smoothing.isFinite()) smoothing.coerceIn(0f, 0.85f) else 0f
        val alpha = 1f - s
        sx = sx * s + dx * alpha
        sy = sy * s + dy * alpha
        // Suppress sub-pixel tremor drift when the phone is held still.
        val outX = if (kotlin.math.abs(sx) < DEADBAND) 0f else sx
        val outY = if (kotlin.math.abs(sy) < DEADBAND) 0f else sy
        return outX to outY
    }

    fun reset() {
        sx = 0f
        sy = 0f
    }

    companion object {
        private const val DEADBAND = 0.35f
    }
}
