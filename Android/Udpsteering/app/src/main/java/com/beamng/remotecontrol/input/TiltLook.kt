package com.beamng.remotecontrol.input

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sign

/**
 * Looks left and right on foot on a phone without a gyroscope. Its accelerometer cannot feel
 * the phone being turned about "up", only tilted, so the tilt works like a stick: the
 * further, the faster the camera turns, and level stops it.
 */
class TiltLook {
    private var rate = 0f
    private var lastNanos = 0L

    /** Look units to the right since the last reading; [degrees] from [sidewaysDegrees]. */
    fun turn(degrees: Float, timestampNanos: Long, gapDegrees: Float, speed: Float): Float {
        if (!degrees.isFinite() || !speed.isFinite()) return 0f
        val dt = (timestampNanos - lastNanos) / 1e9f
        val first = lastNanos == 0L
        lastNanos = timestampNanos
        if (first || dt <= 0f || dt > MAX_PAUSE_SECONDS) {
            rate = 0f
            return 0f
        }
        val zone = max(LEVEL_DEGREES, gapDegrees)
        val share = ((abs(degrees) - zone) / (FULL_DEGREES - zone)).coerceIn(0f, 1f)
        val wanted = sign(degrees) * share * FULL_RATE
        rate += (1f - exp(-dt / SOFT_SECONDS)) * (wanted - rate)
        // Level means stop: without this the camera would creep on for a moment.
        if (share == 0f && abs(rate) < STOP_RATE) rate = 0f
        return rate * dt * GyroLook.UNITS_PER_DEGREE * speed
    }

    fun reset() {
        rate = 0f
        lastNanos = 0L
    }

    private companion object {
        /** Hands holding a phone "level" are off by a few degrees; the camera must not drift. */
        const val LEVEL_DEGREES = 6f
        const val FULL_DEGREES = 40f

        /** Camera degrees per second at full tilt: once around in 3 s. */
        const val FULL_RATE = 120f
        const val STOP_RATE = 2f

        /** Rounds off the 4 degree steps of a coarse sensor. */
        const val SOFT_SECONDS = 0.08f
        const val MAX_PAUSE_SECONDS = 0.1f
    }
}
