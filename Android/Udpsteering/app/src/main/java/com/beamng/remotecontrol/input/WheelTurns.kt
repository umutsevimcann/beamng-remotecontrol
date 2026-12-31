package com.beamng.remotecontrol.input

import android.view.Surface
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Counts how far the phone has been turned like a steering wheel, over whole turns.
 * Gravity only tells the angle within one turn, so each reading is taken as the nearest
 * angle to the last one.
 */
class WheelTurns {
    /** 0 = level, positive = to the right, 360 = one whole turn. */
    var degrees = 0f
        private set

    /** Where the phone stands when the wheel is straight, for one that is fixed to it crookedly. */
    var straight = 0f

    private var started = false

    /**
     * One reading: "up" in device coordinates, of any length. While the phone lies nearly
     * flat, gravity says nothing about the turn and the last angle stays.
     */
    fun follow(rotation: Int, upX: Float, upY: Float, upZ: Float, lockDegrees: Float): Float {
        val length = sqrt(upX * upX + upY * upY + upZ * upZ)
        if (!length.isFinite() || length < 0.1f) return degrees
        val side = tiltSide(rotation, upX, upY)
        val upright = tiltUpright(rotation, upX, upY)
        if (hypot(side, upright) < length * LEAST_LEAN) return degrees

        val angle = nearest(Math.toDegrees(atan2(side, upright).toDouble()).toFloat() - straight)
        degrees = if (started) degrees + nearest(angle - degrees) else angle
        started = true
        // Past the lock the wheel is at its end anyway. Whole turns beyond it are forgotten,
        // or they would have to be turned back before the wheel moves again.
        while (abs(degrees) - 360f >= lockDegrees) degrees -= 360f * sign(degrees)
        return degrees
    }

    /** The turns were miscounted: the nearest level position is straight ahead. */
    fun centre() {
        degrees = nearest(degrees)
    }

    /** The wheel is straight now, however the phone stands on it. */
    fun setStraight() {
        straight = nearest(straight + degrees)
        degrees = 0f
    }

    fun reset() {
        degrees = 0f
        started = false
    }

    private fun nearest(difference: Float): Float = difference - 360f * Math.round(difference / 360f)

    private companion object {
        /** The phone has to be raised about 14° from lying flat. */
        const val LEAST_LEAN = 0.25f
    }
}

/** The part of "up" along the top of the screen; the other half of [tiltSide]. */
internal fun tiltUpright(rotation: Int, upX: Float, upY: Float): Float = when (rotation) {
    Surface.ROTATION_90 -> upX
    Surface.ROTATION_270 -> -upX
    Surface.ROTATION_180 -> -upY
    else -> upY // ROTATION_0
}
