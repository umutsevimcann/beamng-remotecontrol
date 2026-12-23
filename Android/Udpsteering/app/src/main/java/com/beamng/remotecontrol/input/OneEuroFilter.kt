package com.beamng.remotecontrol.input

import kotlin.math.PI
import kotlin.math.abs

/**
 * Low-pass filter whose cutoff rises with the speed of the signal: heavy while the phone
 * is held still, light while it turns. A fixed average has to choose one of the two.
 *
 * Casiez, Roussel, Vogel: "1€ Filter", CHI 2012, https://gery.casiez.net/1euro/
 *
 * The defaults are for a tilt angle in degrees.
 */
class OneEuroFilter(
    private val minCutoffHz: Float = 1f,
    private val cutoffPerSpeed: Float = 0.2f,
    private val speedCutoffHz: Float = 1f,
) {
    /** Scales the cutoff: 1 = the constants above, 2 = twice as quick. */
    var quickness = 1f

    private var value = 0f
    private var speed = 0f
    private var lastNanos = 0L
    private var started = false

    /** [timestampNanos] is SensorEvent.timestamp. A value that is not finite is ignored. */
    fun filter(input: Float, timestampNanos: Long): Float {
        if (!input.isFinite()) return value
        val dt = (timestampNanos - lastNanos) / 1e9f
        if (!started || dt > MAX_GAP_SECONDS) {
            started = true
            value = input
            speed = 0f
            lastNanos = timestampNanos
            return value
        }
        // Some phones deliver two samples with the same timestamp.
        if (dt <= 0f) return value
        lastNanos = timestampNanos
        speed += alpha(speedCutoffHz, dt) * ((input - value) / dt - speed)
        value += alpha(quickness * (minCutoffHz + cutoffPerSpeed * abs(speed)), dt) * (input - value)
        return value
    }

    fun reset() {
        value = 0f
        speed = 0f
        started = false
    }

    private fun alpha(cutoffHz: Float, dt: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoffHz)
        return 1f / (1f + tau / dt)
    }

    private companion object {
        /** After a pause in the sensor the old value says nothing about the phone. */
        const val MAX_GAP_SECONDS = 0.5f
    }
}
