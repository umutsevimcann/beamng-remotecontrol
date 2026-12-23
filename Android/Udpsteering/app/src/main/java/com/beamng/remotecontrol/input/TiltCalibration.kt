package com.beamng.remotecontrol.input

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Tilt settings that fit one phone and the hands holding it. */
data class TiltSetup(val lockDegrees: Float, val deadZone: Float, val smoothing: Float, val gapDegrees: Float)

/**
 * Three short exercises that find the [TiltSetup] of a phone without a gyroscope. They end
 * by themselves, because both hands are on the phone. [knownGap] is what earlier drives
 * learned; [smoothing] stays if the exercises say nothing about it.
 */
class TiltCalibration(private val knownGap: Float, private val smoothing: Float) {
    enum class Step { LEVEL, SLOW, FULL, DONE }
    enum class Hint { STAY, LEVEL, RIGHT, LEFT, FURTHER, BACK }

    var step = Step.LEVEL
        private set

    /** The tilt now, calmed enough to be looked at. */
    var angle = 0f
        private set

    /** The furthest of the current step: [right] is 0 or more, [left] 0 or less. */
    var right = 0f
        private set
    var left = 0f
        private set

    private var heldSeconds = 0f
    private var lastNanos = 0L
    private var count = 0
    private var sum = 0.0
    private var squares = 0.0
    private val gap = SensorGap().apply { degrees = knownGap }
    private val recording = TiltRecording()

    /** How much of the current step is done, 0..1. */
    val progress: Float
        get() = when (step) {
            Step.LEVEL -> heldSeconds / HOLD_SECONDS
            Step.SLOW -> (min(right, SLOW_DEGREES) - max(left, -SLOW_DEGREES)) / (2 * SLOW_DEGREES)
            Step.FULL -> (min(right, FULL_DEGREES) - max(left, -FULL_DEGREES)) / (2 * FULL_DEGREES)
            Step.DONE -> 1f
        }.coerceIn(0f, 1f)

    val hint: Hint
        get() = when {
            step == Step.LEVEL -> if (abs(angle) > LEVEL_DEGREES) Hint.LEVEL else Hint.STAY
            right < goal -> Hint.RIGHT
            // The goal of the last step is only its least: the player decides where the end is.
            step == Step.FULL && angle > right - TURNED_BACK -> Hint.FURTHER
            left > -goal -> Hint.LEFT
            step == Step.FULL && angle < left + TURNED_BACK -> Hint.FURTHER
            else -> Hint.BACK
        }

    private val goal get() = if (step == Step.SLOW) SLOW_DEGREES else FULL_DEGREES

    /** Takes one reading; true when it finished a step. */
    fun add(degrees: Float, timestampNanos: Long): Boolean {
        if (!degrees.isFinite() || step == Step.DONE) return false
        // After a pause of the sensor the time in between was not held.
        val dt = if (lastNanos == 0L) 0f else ((timestampNanos - lastNanos) / 1e9f).coerceIn(0f, 0.05f)
        lastNanos = timestampNanos
        angle += 0.3f * (degrees - angle)
        gap.learn(degrees)
        recording.add(degrees, timestampNanos)
        if (step == Step.LEVEL) {
            if (abs(angle) > LEVEL_DEGREES) {
                heldSeconds = 0f
                count = 0
                sum = 0.0
                squares = 0.0
                return false
            }
            heldSeconds += dt
            count++
            sum += degrees
            squares += degrees.toDouble() * degrees
            return heldSeconds >= HOLD_SECONDS && next(Step.SLOW)
        }
        right = max(right, angle)
        left = min(left, angle)
        if (right < goal || left > -goal || abs(angle) > BACK_DEGREES) return false
        if (step == Step.SLOW) return next(Step.FULL)
        comfortable = min(right, -left)
        return next(Step.DONE)
    }

    private var comfortable = 0f

    private fun next(to: Step): Boolean {
        step = to
        right = 0f
        left = 0f
        return true
    }

    /** What the finished exercises say. */
    fun result(): TiltSetup {
        val mean = if (count == 0) 0.0 else sum / count
        val tremble = if (count == 0) 0.0 else sqrt(max(0.0, squares / count - mean * mean))
        // Wide enough that the way this player holds the phone "level" drives straight on.
        val held = (abs(mean) + 2 * tremble).toFloat().coerceIn(ZONE_MIN, ZONE_MAX)
        val zone = max((held * 2).roundToInt() / 2f, gap.degrees)
        // The steering angle is counted from the edge of the dead zone.
        val lock = (comfortable - zone).roundToInt().toFloat().coerceIn(LOCK_MIN, LOCK_MAX)
        return TiltSetup(lock, zone, recording.leastSmoothing(gap.degrees, zone) ?: smoothing, gap.degrees)
    }

    companion object {
        const val LEVEL_DEGREES = 9f
        const val SLOW_DEGREES = 35f
        const val FULL_DEGREES = 40f
        private const val TURNED_BACK = 6f
        private const val BACK_DEGREES = 8f
        private const val HOLD_SECONDS = 3f
        private const val ZONE_MIN = 1f
        private const val ZONE_MAX = 4f
        private const val LOCK_MIN = 30f
        private const val LOCK_MAX = 85f
    }
}
