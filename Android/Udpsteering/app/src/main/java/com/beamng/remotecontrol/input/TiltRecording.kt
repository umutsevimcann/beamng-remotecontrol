package com.beamng.remotecontrol.input

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The last minute of tilt readings of a phone without a gyroscope, and the least smoothing
 * that still gives a calm wheel for them.
 */
class TiltRecording {
    private val degrees = FloatArray(CAPACITY)
    private val nanos = LongArray(CAPACITY)
    private var added = 0L

    val size: Int get() = min(added, CAPACITY.toLong()).toInt()

    fun add(reading: Float, timestampNanos: Long) {
        if (!reading.isFinite()) return
        val at = (added++ % CAPACITY).toInt()
        degrees[at] = reading
        nanos[at] = timestampNanos
    }

    fun clear() {
        added = 0L
    }

    /** Runs the real filter over the recording, quickest first; null if the drive says too little. */
    fun leastSmoothing(gapDegrees: Float, deadZone: Float): Float? {
        for (smoothing in CHOICES) {
            val roughness = roughness(smoothing, gapDegrees, deadZone) ?: return null
            if (roughness <= CALM_DEGREES) return smoothing
        }
        return CHOICES.last()
    }

    /**
     * What is left of the filtered angle beside a parabola through its neighbours: turning
     * the phone, even quickly, is such a curve, and trembling or a sensor's steps are not.
     * The median over half seconds, so a few bumps do not decide.
     */
    internal fun roughness(smoothing: Float, gapDegrees: Float, deadZone: Float): Float? {
        val filter = AccelerometerTilt()
        filter.gapDegrees = gapDegrees
        val first = added - size
        val angle = FloatArray(size) {
            val at = ((first + it) % CAPACITY).toInt()
            filter.filter(degrees[at], nanos[at], smoothing, deadZone)
        }
        val half = PARABOLA.size / 2
        val windows = ArrayList<Float>()
        var start = half
        while (start + WINDOW <= angle.size - half) {
            var sum = 0f
            var way = 0f
            var last = Float.NaN
            for (i in start until start + WINDOW) {
                var smooth = 0f
                for (k in PARABOLA.indices) smooth += PARABOLA[k] * angle[i - half + k]
                smooth /= PARABOLA_SUM
                if (!last.isNaN()) way += abs(smooth - last)
                last = smooth
                val rest = angle[i] - smooth
                sum += rest * rest
            }
            val rms = sqrt(sum / WINDOW)
            // Lying still says nothing, and in a quick turn nobody feels a tremble.
            if (way <= QUICK && (way > RESTING || rms > STILL)) windows += rms
            start += WINDOW
        }
        if (windows.size < WINDOWS_NEEDED) return null
        windows.sort()
        return windows[windows.size / 2]
    }

    private companion object {
        const val CAPACITY = 6000
        const val WINDOW = 50
        const val WINDOWS_NEEDED = 5
        const val STILL = 0.005f

        /** Degrees turned within one window: 2 and 50 degrees per second. */
        const val RESTING = 1f
        const val QUICK = 25f

        /** Savitzky-Golay, second order over 11 samples. */
        val PARABOLA = intArrayOf(-36, 9, 44, 69, 84, 89, 84, 69, 44, 9, -36)
        const val PARABOLA_SUM = 429f

        /** From two recorded drives with a Redmi 9C, whose steps need 40 to 50 % for this. */
        const val CALM_DEGREES = 0.08f

        /** Ends at 60 %: beyond it the wheel falls behind by more than 65 ms. */
        val CHOICES = floatArrayOf(0f, 0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f)
    }
}
