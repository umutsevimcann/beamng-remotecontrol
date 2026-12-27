package com.beamng.remotecontrol.input

/**
 * Keeps the wheel from turning faster than a set speed, in both directions. The game does
 * the same to keyboard and gamepad steering (lua/vehicle/input.lua). Full lock stays in
 * reach, it only takes longer.
 */
class SteeringSpeedLimit {
    private var value = 0f
    private var lastNanos = 0L
    private var started = false

    /**
     * One step towards [target] (-1..1). [secondsToLock] is the time from centre to full
     * lock; 0 = no limit, [target] comes back unchanged. It is followed even then, so that
     * switching the limit on during a drive does not make the wheel jump.
     */
    fun follow(target: Float, timestampNanos: Long, secondsToLock: Float): Float {
        val dt = if (started) ((timestampNanos - lastNanos) / 1e9f).coerceIn(0f, LONGEST_STEP) else 0f
        started = true
        lastNanos = timestampNanos
        val step = dt / secondsToLock
        value = if (secondsToLock > 0f) value + (target - value).coerceIn(-step, step) else target
        return value
    }

    fun reset() {
        value = 0f
        started = false
    }

    private companion object {
        /** After a pause of the sensor the wheel must not catch up in one jump. */
        const val LONGEST_STEP = 0.1f
    }
}
