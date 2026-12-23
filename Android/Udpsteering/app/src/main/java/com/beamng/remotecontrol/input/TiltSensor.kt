package com.beamng.remotecontrol.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import kotlin.math.asin
import kotlin.math.sqrt

/**
 * The sensor that tilt steering reads: the gyroscope-based rotation, else the accelerometer.
 * Without a gyroscope a phone may still offer ROTATION_VECTOR, made from the compass; the
 * accelerometer alone is quicker and does not care about metal nearby.
 */
internal fun tiltSensor(manager: SensorManager): Sensor? =
    manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        ?: manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
        ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

/** Whether this phone has no gyroscope and tilts by its accelerometer. Only such a phone gets [TiltCalibration]. */
fun hasOnlyAccelerometer(context: Context): Boolean {
    val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    return manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) == null && tiltSensor(manager)?.type == Sensor.TYPE_ACCELEROMETER
}

/**
 * How far the screen's left or right edge dips, in degrees, positive = right, for an "up"
 * vector in device coordinates; null for a reading that is not a number.
 *
 * This is the one measure that behaves the same however the phone is held: flat like a
 * tray, tilted back, or upright like a wheel, with 0 at level. An atan2 within the screen
 * plane breaks when the phone lies nearly flat: tiny tilts read as ±90° there.
 */
internal fun sidewaysDegrees(rotation: Int, upX: Float, upY: Float, upZ: Float): Float? {
    var magnitude = sqrt(upX * upX + upY * upY + upZ * upZ)
    if (magnitude < 0.1f) magnitude = 1f
    if (!magnitude.isFinite()) return null
    val side = tiltSide(rotation, upX / magnitude, upY / magnitude).coerceIn(-1f, 1f)
    return Math.toDegrees(asin(side.toDouble())).toFloat()
}
