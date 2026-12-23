package com.beamng.remotecontrol.input

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign

/**
 * Turns the tilt angle of a phone without a gyroscope into a steering angle.
 *
 * An accelerometer feels a knock of the hand as a tilt, so the median of three samples
 * drops the short spikes first. Then the dead zone, and one of two filters:
 * - [OneEuroFilter] for a sensor that is only noisy: quick, and calm at rest.
 * - Two equal low-pass stages for a sensor with a [SensorGap]. Such a sensor moves in
 *   steps of about 4° everywhere, which [OneEuroFilter] takes for quick turns and lets
 *   through. In a recorded drive the two stages were closest to the real movement.
 */
class AccelerometerTilt {
    private val euro = OneEuroFilter()
    private val gap = SensorGap()
    private var older = 0f
    private var previous = 0f
    private var stage1 = 0f
    private var stage2 = 0f
    private var lastNanos = 0L
    private var started = false

    /** The gap learned so far, 0 = none. Handing it to the next drive saves learning it again. */
    var gapDegrees: Float
        get() = gap.degrees
        set(value) { gap.degrees = value }

    /**
     * [deadZone] and [smoothing] are the player's settings; smoothing 0 = quickest,
     * 0.5 = default, 0.9 = calmest. The result has the dead zone taken off.
     */
    fun filter(degrees: Float, timestampNanos: Long, smoothing: Float, deadZone: Float): Float {
        if (!degrees.isFinite()) return if (gap.degrees > 0f) stage2 else euro.filter(degrees, timestampNanos)
        if (!started) {
            started = true
            older = degrees
            previous = degrees
            lastNanos = timestampNanos
        }
        gap.learn(degrees)
        val median = max(min(older, previous), min(max(older, previous), degrees))
        older = previous
        previous = degrees

        val zone = max(deadZone, gap.degrees)
        val angle = if (abs(median) < zone) 0f else if (median > 0) median - zone else median + zone

        val dt = ((timestampNanos - lastNanos) / 1e9f).coerceAtLeast(0f)
        lastNanos = timestampNanos
        val quickness = (1f - smoothing).coerceIn(0.1f, 1f) / DEFAULT_REMAINDER

        // Both run all the time, so the change after the gap is learned is not felt.
        val alpha = 1f - exp(-dt * quickness / STAGE_SECONDS)
        stage1 += alpha * (angle - stage1)
        stage2 += alpha * (stage1 - stage2)
        euro.quickness = quickness
        val quick = euro.filter(angle, timestampNanos)
        return if (gap.degrees > 0f) stage2 else quick
    }

    /**
     * Steering in -1..1 for a [filter]ed angle, full at [lockDegrees]. With a [SensorGap]
     * the centre is calmer, because there each step of the sensor moves the car the most.
     */
    fun steering(angle: Float, lockDegrees: Float): Float {
        val v = (angle / lockDegrees).coerceIn(-1f, 1f)
        return if (gap.degrees > 0f) sign(v) * abs(v).pow(CENTRE_CURVE) else v
    }

    fun reset() {
        started = false
        stage1 = 0f
        stage2 = 0f
        gap.pause()
        euro.reset()
    }

    companion object {
        /** 100 Hz. Android allows up to 200 Hz without a permission. */
        const val SAMPLE_PERIOD_US = 10_000

        /** 1 - the default smoothing, where the filter runs with its own constants. */
        private const val DEFAULT_REMAINDER = 0.5f
        private const val STAGE_SECONDS = 0.025f
        private const val CENTRE_CURVE = 1.4f
    }
}

/**
 * Finds out whether the phone hides small tilts. The driver of the Redmi 9C (sc7a20)
 * reports exactly 0 below 0.76 m/s², about 5°, and then jumps. Measured on the phone,
 * 24,000 samples. A sensor that reports small angles never gets a gap.
 */
class SensorGap {
    /** Smallest angle the sensor reports besides 0; 0 = it reports all of them. */
    var degrees = 0f
        internal set

    private var zeros = 0
    private var jumps = 0
    private var smallest = Float.MAX_VALUE

    fun learn(reading: Float) {
        val size = abs(reading)
        if (size < ZERO) {
            zeros++
            return
        }
        if (size < REAL_SMALL_ANGLE) {
            degrees = 0f
            jumps = 0
            smallest = Float.MAX_VALUE
        } else if (degrees > 0f) {
            degrees = min(degrees, size)
        } else if (zeros >= ZEROS_BEFORE_JUMP && size < LARGEST_GAP) {
            smallest = min(smallest, size)
            if (++jumps >= JUMPS_NEEDED) degrees = smallest
        }
        zeros = 0
    }

    /** The next reading does not follow the last one. */
    fun pause() {
        zeros = 0
    }

    private companion object {
        const val ZERO = 0.02f
        const val REAL_SMALL_ANGLE = 2f
        const val LARGEST_GAP = 12f
        const val ZEROS_BEFORE_JUMP = 5
        const val JUMPS_NEEDED = 3
    }
}
