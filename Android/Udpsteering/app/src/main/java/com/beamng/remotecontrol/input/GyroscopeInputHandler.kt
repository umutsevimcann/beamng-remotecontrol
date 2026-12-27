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

/**
 * Tilt-based steering using Android's fused rotation vector sensor.
 * Uses GAME_ROTATION_VECTOR (accel+gyro fusion, no magnetometer).
 * Pipeline: rotation vector → world-up vector → sideways tilt angle
 *           → dead zone → smoothing → linear map to the full-lock tilt → speed limit, if on
 */
class GyroscopeInputHandler(context: Context) : SteeringInputHandler, SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val settings: SettingsManager = SettingsManager.getInstance(context)
    @Suppress("DEPRECATION")
    private val display: Display =
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay

    @Volatile
    private var currentSteering = 0f
    private var smoothedRoll = 0f
    private var useAccelerometerFallback = false
    private var lastRotation = -1

    private val rotationMatrix = FloatArray(9)
    private val accelTilt = AccelerometerTilt()
    private val recording = TiltRecording()
    private val speedLimit = SteeringSpeedLimit()

    override fun getSteeringValue(): Float = currentSteering

    override fun start() {
        smoothedRoll = 0f
        accelTilt.reset()
        recording.clear()
        speedLimit.reset()
        accelTilt.gapDegrees = settings.tiltSensorGap
        currentSteering = 0f

        val sensor = tiltSensor(sensorManager) ?: return
        useAccelerometerFallback = sensor.type == Sensor.TYPE_ACCELEROMETER
        val period = if (useAccelerometerFallback) AccelerometerTilt.SAMPLE_PERIOD_US else SensorManager.SENSOR_DELAY_GAME
        sensorManager.registerListener(this, sensor, period)
    }

    override fun stop() {
        sensorManager.unregisterListener(this)
        learnFromDrive()
        currentSteering = 0f
        smoothedRoll = 0f
    }

    /** Between drives, so that the wheel never changes its feel while it is turned. */
    private fun learnFromDrive() {
        if (!useAccelerometerFallback || !settings.isTiltAutoLearn || recording.size < DRIVE_SAMPLES) return
        recording.leastSmoothing(accelTilt.gapDegrees, settings.deadZone)?.let(settings::setLearnedSmoothing)
        recording.clear()
    }

    override fun onSensorChanged(event: SensorEvent) {
        // sensorLandscape allows both 90° and 270° rotations (handled below).
        // The flip can happen mid-session (configChanges suppresses recreation),
        // so reset the smoothing whenever the rotation changes.
        val rotation = display.rotation
        if (rotation != lastRotation) {
            lastRotation = rotation
            smoothedRoll = 0f
            accelTilt.reset()
        }

        // "Up" (opposite of gravity) in device coordinates. Both sensor paths
        // yield the same physical vector, so both share one steering formula.
        val upX: Float
        val upY: Float
        val upZ: Float
        if (useAccelerometerFallback && event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            // At rest the accelerometer reads +g along the axis pointing up.
            upX = event.values[0]
            upY = event.values[1]
            upZ = event.values[2]
        } else if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR
            || event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            // Row 2 of the device→world rotation matrix is world-up in device coords.
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            upX = rotationMatrix[6]
            upY = rotationMatrix[7]
            upZ = rotationMatrix[8]
        } else {
            return
        }

        val rollDegrees = sidewaysDegrees(rotation, upX, upY, upZ) ?: return

        // No "first reading = center" calibration: this angle is absolute (0° =
        // screen level side to side), so level is always straight ahead. The old
        // auto-calibration latched whatever tilt the phone had when the screen
        // opened, which shifted the centre and left one direction short of full
        // lock (reported on device: left easy, right weak).
        if (useAccelerometerFallback) {
            recording.add(rollDegrees, event.timestamp)
            smoothedRoll = accelTilt.filter(rollDegrees, event.timestamp, settings.steeringSmoothing, settings.deadZone)
            if (accelTilt.gapDegrees != settings.tiltSensorGap) settings.tiltSensorGap = accelTilt.gapDegrees
            currentSteering = limited(accelTilt.steering(smoothedRoll, settings.steeringLockDeg), event.timestamp)
            return
        }
        var rawAngle = rollDegrees

        // Dead zone with smooth transition
        val deadZone = settings.deadZone
        rawAngle = if (kotlin.math.abs(rawAngle) < deadZone) {
            0f
        } else {
            val sign = if (rawAngle > 0) 1f else -1f
            sign * (kotlin.math.abs(rawAngle) - deadZone)
        }

        // Low-pass filter: steeringSmoothing 0 = raw (alpha 1), 0.5 = default, 0.9 = heaviest.
        val alpha = (1f - settings.steeringSmoothing).coerceIn(0.1f, 1f)
        smoothedRoll = smoothedRoll * (1f - alpha) + rawAngle * alpha

        // Normalize to -1..1: full lock at the user's chosen tilt angle. Linear on
        // purpose — the game's own binding already softens the centre (linearity
        // 2.5 in bngremotectrlv1.json); stacking a second curve here made small
        // tilts do nothing and the last few degrees do everything.
        val lockAngle = settings.steeringLockDeg
        currentSteering = limited((smoothedRoll / lockAngle).coerceIn(-1f, 1f), event.timestamp)
    }

    private fun limited(steering: Float, timestampNanos: Long): Float =
        speedLimit.follow(steering, timestampNanos, if (settings.isSteeringSpeedLimited) settings.fullLockSeconds else 0f)

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
    }

    private companion object {
        /** 20 s at 100 Hz: less says little about how the phone is held. */
        const val DRIVE_SAMPLES = 2000
    }
}

/**
 * The component of "up" along the screen's left edge, for a unit up-vector in device
 * coordinates — i.e. how far the screen is tilted to the right, as a sine.
 *
 * Which device axis is "sideways" depends on how the screen is rotated. Phones on a
 * sensorLandscape screen report ROTATION_90 or ROTATION_270 (device Y is sideways;
 * signs confirmed on a device). Tablets whose natural orientation is landscape
 * report ROTATION_0 or ROTATION_180, where device X is sideways instead.
 */
internal fun tiltSide(rotation: Int, upX: Float, upY: Float): Float = when (rotation) {
    Surface.ROTATION_90 -> upY
    Surface.ROTATION_270 -> -upY
    Surface.ROTATION_180 -> upX
    else -> -upX // ROTATION_0
}
