package com.beamng.remotecontrol.protocol

import org.apache.commons.io.EndianUtils
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Parses the game's MotionSim protocol packet
 * (lua/vehicle/protocols/motionSim.lua): "BNG1" magic + 21 little-endian
 * floats — world position/velocity/acceleration, up vector, roll/pitch/yaw
 * position/velocity/acceleration. 88 bytes total.
 *
 * Used for the drift indicator: slip = angle between where the car points
 * (yawPos) and where it travels (atan2 of the horizontal world velocity).
 * Positive = the car travels to the right of its nose.
 */
class MotionPacket(data: ByteArray, length: Int) {

    var isValid = false; private set
    var velX = 0f; private set
    var velY = 0f; private set
    /** Body acceleration in m/s², gravity excluded (z up): what a crash or a landing shows up in. */
    var accX = 0f; private set
    var accY = 0f; private set
    var accZ = 0f; private set
    var yawPos = 0f; private set

    init {
        if (length >= PACKET_LENGTH &&
            data[0] == 'B'.code.toByte() && data[1] == 'N'.code.toByte() &&
            data[2] == 'G'.code.toByte() && data[3] == '1'.code.toByte()
        ) {
            velX = EndianUtils.readSwappedFloat(data, 16)
            velY = EndianUtils.readSwappedFloat(data, 20)
            accX = EndianUtils.readSwappedFloat(data, 28)
            accY = EndianUtils.readSwappedFloat(data, 32)
            accZ = EndianUtils.readSwappedFloat(data, 36)
            yawPos = EndianUtils.readSwappedFloat(data, 60)
            isValid = true
        }
    }

    /**
     * Signed slip angle in degrees, or null when not meaningfully drifting:
     * below ~20 km/h, or pointing backwards (reverse gear reads ~180°).
     */
    fun slipAngleDeg(): Float? {
        // Non-finite input: no drift. Infinity here would also never leave the
        // normalising loops below.
        if (!velX.isFinite() || !velY.isFinite() || !yawPos.isFinite()) return null

        val speedH = hypot(velX, velY)
        if (speedH < 5.5f) return null // ~20 km/h

        // Both clockwise from north (+y). A BeamNG car is modelled facing -y, so its yaw is 0
        // when it points south; protocols.lua sends that yaw negated, which makes it clockwise.
        val travelDir = atan2(velX, velY).toDouble()
        val heading = yawPos + Math.PI
        // Wrap into [-180, 180] in one bounded step. Never by repeated subtraction:
        // for a huge angle, subtracting 360 changes nothing in float precision and
        // such a loop would spin forever on the main thread.
        val deg = Math.toDegrees(Math.IEEEremainder(travelDir - heading, 2 * Math.PI)).toFloat()
        if (!deg.isFinite()) return null

        if (abs(deg) > 120f) return null // reversing, not drifting
        return deg
    }

    /**
     * Sideways G as the driver feels it, positive to the right: a left turn throws them right.
     * Against the acceleration, like the game's own G-force app (ui/modules/apps/gForcesDebug).
     */
    val gLat: Float get() = toG(-accX)

    /** The same lengthways, positive to the front: braking throws the driver forward. */
    val gLong: Float get() = toG(-accY)

    companion object {
        const val PACKET_LENGTH = 88

        /**
         * The most G the meter shows. Hard driving stays under 3 and a wall gave 15 (see
         * HapticEngine); past this it is a physics glitch or a stray packet, and one such
         * value would otherwise stay on the screen as the maximum.
         */
        const val MAX_G = 20f

        private const val STANDARD_GRAVITY = 9.81f

        /** m/s² to G; a value that is not a number counts as none. */
        fun toG(acc: Float): Float = if (acc.isFinite()) (acc / STANDARD_GRAVITY).coerceIn(-MAX_G, MAX_G) else 0f
    }
}
