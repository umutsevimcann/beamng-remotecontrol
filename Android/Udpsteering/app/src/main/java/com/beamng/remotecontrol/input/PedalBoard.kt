package com.beamng.remotecontrol.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import com.beamng.remotecontrol.settings.SettingsManager
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

/** How a pedal answers to the way it is pressed; every one of them is floored at the end. */
enum class PedalFeel(val power: Float) {
    SOFT(1.6f), MEDIUM(1.25f), DIRECT(1f);

    /** Pedal value for [way], both 0..1; the first [rest] of the way presses nothing. */
    fun press(way: Float, rest: Float): Float = if (way <= rest) 0f else ((way - rest) / (1f - rest)).coerceAtMost(1f).pow(power)
}

/** The three angles of a board that the player has shown: level, gas floored, brake floored. */
data class BoardEnds(val middle: Float, val gas: Float, val brake: Float) {
    /** Two ends on the same side, or hardly any way between them, would floor a pedal by accident. */
    val usable: Boolean
        get() = listOf(middle, gas, brake).all { it.isFinite() } && (gas - middle) * (brake - middle) < 0 &&
            minOf(abs(gas - middle), abs(brake - middle)) >= LEAST_WAY

    companion object {
        const val LEAST_WAY = 4f
    }
}

/**
 * Gas and brake from a phone that lies on a rocking board: one end down is the gas, the other
 * the brake. The angle is kept for the phone and not for its screen, which may come up either
 * way round while the phone lies flat.
 */
class PedalRocker {
    enum class State {
        /** The player has not shown the pedals yet. */
        NOT_TAUGHT,
        /** The phone does not lie on anything: in a hand it must not drive the car. */
        LIFTED,
        /** Nobody holds the board level yet: an empty board rests on one of its ends. */
        WAITING,
        READY,
    }

    var ends: BoardEnds? = null
        set(new) {
            field = new?.takeIf { it.usable }
        }
    /** Part of the way that presses nothing: a foot is never quite still. */
    var rest = SettingsManager.DEFAULT_BOARD_REST / 100f
    var gasFeel = PedalFeel.SOFT
    var brakeFeel = PedalFeel.SOFT

    var state = State.NOT_TAUGHT
        private set
    /** -1 = the brake is floored, 1 = the gas is. */
    var level = 0f
        private set
    /** Like [level], before [rest] and the feel: how far the foot has gone. */
    var way = 0f
        private set
    /** Tilt along the long side of the phone; null = it does not lie on anything. */
    var angle: Float? = null
        private set

    private var levelled = false
    private val filter = OneEuroFilter()

    /** [quickness] of the filter: an accelerometer trembles more than a sensor with a gyroscope behind it. */
    fun reset(quickness: Float) {
        filter.reset()
        filter.quickness = quickness
        angle = null
        levelled = false
        press()
    }

    /** One reading: "up" in device coordinates, of any length. */
    fun follow(rotation: Int, upX: Float, upY: Float, upZ: Float, timestampNanos: Long) {
        val length = sqrt(upX * upX + upY * upY + upZ * upZ)
        if (length.isFinite() && length > 0.1f && upZ / length > LYING) {
            val end = (tiltSide(rotation, upX, upY) / length).coerceIn(-1f, 1f) * screenSign(rotation)
            angle = filter.filter(Math.toDegrees(asin(end.toDouble())).toFloat(), timestampNanos)
        } else {
            filter.reset()
            angle = null
            levelled = false
        }
        press()
    }

    private fun press() {
        level = 0f
        way = 0f
        val ends = ends
        val angle = angle
        if (ends == null || angle == null) {
            state = if (ends == null) State.NOT_TAUGHT else State.LIFTED
            return
        }
        val tilt = angle - ends.middle
        val gas = sign(tilt) == sign(ends.gas - ends.middle)
        val gone = (abs(tilt) / abs((if (gas) ends.gas else ends.brake) - ends.middle)).coerceAtMost(1f)
        if (gone <= rest) levelled = true
        state = if (levelled) State.READY else State.WAITING
        way = if (gas) gone else -gone
        if (levelled) level = if (gas) gasFeel.press(gone, rest) else -brakeFeel.press(gone, rest)
    }

    companion object {
        /** Up to 60° from flat; no board leans that far. */
        private const val LYING = 0.5f

        /** From an angle of the phone to one of its screen, and back. */
        fun screenSign(rotation: Int) = if (rotation == Surface.ROTATION_270 || rotation == Surface.ROTATION_180) -1 else 1
    }
}

/**
 * The player shows the board its three positions. Nothing is touched in between, the foot is on
 * the board: a position counts once it is held still.
 */
class BoardLesson {
    enum class Step { MIDDLE, GAS, BRAKE, DONE }
    enum class Hint { HOLD, FURTHER, OTHER_SIDE, LIFTED }

    var step = Step.MIDDLE
        private set
    var hint = Hint.HOLD
        private set
    /** How long the position is held already, 0..1. */
    var progress = 0f
        private set
    var middle = 0f
        private set
    /** From the middle to the angle of now. */
    var tilt = 0f
        private set
    /** The brake is asked for, but the foot is still on the side of the gas. */
    val onGasSide get() = sign(tilt) == sign(gas - middle)
    /** What was learned; null before [Step.DONE]. */
    var ends: BoardEnds? = null
        private set
    /** Tries out what was learned; there from [Step.DONE] on. */
    var trial: BoardTrial? = null
        private set

    private var gas = 0f
    private var tremble = 0f
    private var since = 0L
    private var low = 0f
    private var high = 0f

    /** One reading, null = the phone does not lie on the board. True when a position was taken over. */
    fun add(angle: Float?, timestampNanos: Long): Boolean {
        if (step == Step.DONE) return false
        tilt = (angle ?: middle) - middle
        hint = when {
            angle == null -> Hint.LIFTED
            step == Step.MIDDLE -> Hint.HOLD
            // Not at once: the foot comes back through the middle from the other pedal.
            step == Step.BRAKE && abs(tilt) >= NOT_LEVEL && onGasSide -> Hint.OTHER_SIDE
            abs(tilt) < LEAST_PRESS -> Hint.FURTHER
            else -> Hint.HOLD
        }
        if (angle == null || hint != Hint.HOLD || since == 0L || maxOf(high, angle) - minOf(low, angle) > STILL) {
            since = if (hint == Hint.HOLD) timestampNanos else 0L
            low = angle ?: 0f
            high = low
            progress = 0f
            return false
        }
        low = minOf(low, angle)
        high = maxOf(high, angle)
        progress = ((timestampNanos - since) / HOLD_NANOS).coerceIn(0f, 1f)
        if (progress < 1f) return false

        val held = (low + high) / 2
        when (step) {
            Step.MIDDLE -> {
                middle = held
                tremble = high - low
            }
            Step.GAS -> gas = held
            else -> ends = BoardEnds(middle, reachable(gas), reachable(held)).also { trial = BoardTrial(it, tremble) }
        }
        step = Step.entries[step.ordinal + 1]
        since = 0L
        progress = 0f
        return true
    }

    /** Nobody presses exactly as far every time. */
    private fun reachable(end: Float) = middle + (end - middle) * 0.95f

    companion object {
        private const val HOLD_NANOS = 1.5e9f
        /** Degrees the foot may move while it holds a position. */
        private const val STILL = 3f
        private const val NOT_LEVEL = 5f
        /** With less way than this every tremble of the foot is a good part of the pedal. */
        const val LEAST_PRESS = 15f
    }
}

/**
 * After the lesson: how calm the pedals have to be for this foot. Starts from how much it
 * trembled, asks for half of each pedal, and calms them further when that cannot be held.
 */
class BoardTrial(ends: BoardEnds, tremble: Float) {
    enum class Task { REST, HALF_GAS, HALF_BRAKE, DONE }
    enum class Event { NONE, DONE, CALMED }

    var task = Task.REST
        private set
    /** How long what is asked for is held already, 0..1. */
    var progress = 0f
        private set
    /** The pedals had to be calmed for the task of now. */
    var calmed = false
        private set
    var restPercent: Int
        private set
    var feel: PedalFeel
        private set

    private val leastRest: Int
    private var since = 0L
    private var begun = 0L

    init {
        val way = minOf(abs(ends.gas - ends.middle), abs(ends.brake - ends.middle))
        restPercent = ((tremble + 1.5f) / way * 100).roundToInt().coerceIn(10, SettingsManager.BOARD_REST_MAX)
        leastRest = restPercent
        feel = if (way < 20f || tremble > 1.5f) PedalFeel.SOFT else PedalFeel.MEDIUM
    }

    /** One reading; [level] as in [PedalRocker.level], [ready] = the pedals are live. */
    fun add(level: Float, ready: Boolean, timestampNanos: Long): Event {
        if (task == Task.DONE) return Event.NONE
        if (!ready) {
            since = 0L
            begun = 0L
            progress = 0f
            return Event.NONE
        }
        if (begun == 0L) begun = timestampNanos
        val held = when (task) {
            Task.HALF_GAS -> abs(level - 0.5f) <= NEAR
            Task.HALF_BRAKE -> abs(level + 0.5f) <= NEAR
            else -> level == 0f
        }
        if (!held) since = 0L else if (since == 0L) since = timestampNanos
        progress = if (held) ((timestampNanos - since) / HOLD_NANOS).coerceIn(0f, 1f) else 0f
        if (progress >= 1f) {
            begin(Task.entries[task.ordinal + 1])
            return Event.DONE
        }
        if (timestampNanos - begun < PATIENCE_NANOS) return Event.NONE
        begun = timestampNanos
        if (!calm()) return Event.NONE
        since = 0L
        calmed = true
        return Event.CALMED
    }

    private fun begin(next: Task) {
        task = next
        since = 0L
        begun = 0L
        progress = 0f
        calmed = false
    }

    /** False when it cannot get any calmer. */
    private fun calm(): Boolean {
        when {
            // A foot that is still needs room, not a softer pedal.
            feel != PedalFeel.SOFT && task != Task.REST -> feel = PedalFeel.entries[feel.ordinal - 1]
            restPercent < SettingsManager.BOARD_REST_MAX -> restPercent = (restPercent + 5).coerceAtMost(SettingsManager.BOARD_REST_MAX)
            else -> return false
        }
        return true
    }

    /** The player's own wish; half of each pedal is asked for again, so that the difference is felt. */
    fun calmer() {
        begin(Task.HALF_GAS)
        calm()
    }

    fun faster() {
        begin(Task.HALF_GAS)
        when {
            restPercent > leastRest -> restPercent = (restPercent - 5).coerceAtLeast(leastRest)
            feel != PedalFeel.DIRECT -> feel = PedalFeel.entries[feel.ordinal + 1]
            else -> restPercent = (restPercent - 5).coerceAtLeast(SettingsManager.BOARD_REST_MIN)
        }
    }

    companion object {
        /** So far from half of the pedal still counts as half. */
        const val NEAR = 0.15f
        private const val HOLD_NANOS = 1.5e9f
        private const val PATIENCE_NANOS = 10_000_000_000L
    }
}

/** Reads the sensor for a [PedalRocker]. Main thread, except for [gas] and [brake]. */
class PedalBoard(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val settings = SettingsManager.getInstance(context)
    @Suppress("DEPRECATION")
    private val display: Display = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
    private val rocker = PedalRocker()
    private val matrix = FloatArray(9)

    /** Every reading: the angle of [PedalRocker.angle] and the time of the sensor. */
    var onAngle: ((Float?, Long) -> Unit)? = null

    @Volatile var gas = 0f
        private set
    @Volatile var brake = 0f
        private set

    val state get() = rocker.state
    val level get() = rocker.level
    val way get() = rocker.way
    val screenSign get() = PedalRocker.screenSign(display.rotation)
    val gasOnRight get() = rocker.ends.let { it == null || (it.gas - it.middle) * screenSign > 0 }

    /** Also while it runs, after a setting of the board was changed. */
    fun readSettings() {
        rocker.ends = settings.boardEnds
        rocker.rest = settings.boardRestPercent / 100f
        rocker.gasFeel = settings.boardGasFeel
        rocker.brakeFeel = settings.boardBrakeFeel
    }

    fun start() {
        readSettings()
        val sensor = tiltSensor(manager) ?: return
        val accelerometer = sensor.type == Sensor.TYPE_ACCELEROMETER
        rocker.reset(if (accelerometer) 2f else 6f)
        manager.registerListener(this, sensor, if (accelerometer) AccelerometerTilt.SAMPLE_PERIOD_US else SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        manager.unregisterListener(this)
        rocker.reset(1f)
        gas = 0f
        brake = 0f
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            rocker.follow(display.rotation, event.values[0], event.values[1], event.values[2], event.timestamp)
        } else {
            // Row 2 of the device→world matrix is "up" in device coordinates.
            SensorManager.getRotationMatrixFromVector(matrix, event.values)
            rocker.follow(display.rotation, matrix[6], matrix[7], matrix[8], event.timestamp)
        }
        gas = rocker.level.coerceAtLeast(0f)
        brake = (-rocker.level).coerceAtLeast(0f)
        onAngle?.invoke(rocker.angle, event.timestamp)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
}
