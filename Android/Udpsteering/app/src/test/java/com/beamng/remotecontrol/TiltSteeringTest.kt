package com.beamng.remotecontrol

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.input.AccelerometerTilt
import com.beamng.remotecontrol.input.GyroscopeInputHandler
import com.beamng.remotecontrol.input.SensorGap
import com.beamng.remotecontrol.settings.SettingsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TiltSteeringTest {

    // ---- the filter for phones without a gyroscope, at its 100 Hz ----

    private fun run(input: List<Float>, smoothing: Float = 0.5f): List<Float> {
        val f = AccelerometerTilt()
        return input.mapIndexed { i, v -> f.filter(v, 1_000_000_000L + i * 10_000_000L, smoothing, 0f) }
    }

    /** v3.0.8: a mean of 8 samples at 50 Hz, then half of the way per sample. */
    private fun v308(input: List<Float>): List<Float> {
        val slow = input.filterIndexed { i, _ -> i % 2 == 0 }
        var y = 0f
        val out = slow.indices.map { i ->
            y += 0.5f * (slow.subList(maxOf(0, i - 7), i + 1).average().toFloat() - y)
            y
        }
        return input.indices.map { out[it / 2] }
    }

    private fun error(out: List<Float>, wanted: List<Float>) =
        sqrt(out.indices.drop(100).map { ((out[it] - wanted[it]) * (out[it] - wanted[it])).toDouble() }.average())

    @Test
    fun aTurn_isFollowedMuchCloserThanInV308() {
        for ((degrees, hz) in listOf(35f to 1f, 8f to 0.4f)) {
            val turn = List(1000) { degrees * sin(2 * PI * hz * it * 0.01).toFloat() }
            val ratio = error(run(turn), turn) / error(v308(turn), turn)
            assertTrue("$degrees° at $hz Hz: $ratio", ratio < 0.4)
        }
    }

    @Test
    fun aPhoneHeldStill_tremblesNoMoreThanInV308() {
        val random = Random(1)
        val noise = List(10000) { (random.nextGaussian() * 0.4).toFloat() }
        val still = List(10000) { 0f }
        assertTrue(error(run(noise), still) <= error(v308(noise), still))
    }

    @Test
    fun aKnockOnThePedal_hardlyMovesTheWheel() {
        // 1.5 m/s² sideways looks like 8.7° for a moment and rings out.
        val knock = List(200) {
            val t = (it - 100) * 0.01
            if (t < 0) 0f else (8.7 * exp(-t / 0.02) * cos(2 * PI * 25 * t)).toFloat()
        }
        assertTrue(run(knock).maxOf { abs(it) } < 1f)
    }

    @Test
    fun theSmoothingSetting_stillWorks_andNothingOvershoots() {
        val turn = List(50) { 0f } + List(50) { 30f }
        val quick = run(turn, 0f)
        val normal = run(turn)
        val calm = run(turn, 0.9f)
        assertTrue(quick[54] > normal[54] && normal[54] > calm[54])
        assertTrue((quick + normal + calm).all { it in 0f..30f })
    }

    @Test
    fun garbageAndOddTimestamps_doNotBreakIt() {
        val f = AccelerometerTilt()
        val step = 10_000_000L
        assertEquals(10f, f.filter(10f, step, 0.5f, 0f))
        assertEquals(10f, f.filter(Float.NaN, 2 * step, 0.5f, 0f))
        assertEquals(10f, f.filter(50f, step, 0.5f, 0f)) // same timestamp again
        f.reset()
        assertEquals(-5f, f.filter(-5f, 3 * step, 0.5f, 0f))
    }

    // ---- a sensor that hides small tilts, like the one of the Redmi 9C ----

    private fun hiding(degrees: Float) = if (abs(degrees) < 5f) 0f else degrees

    private fun gapAfter(readings: List<Float>) = SensorGap().also { g -> readings.forEach(g::learn) }.degrees

    private val slowTurns = List(3000) { 15 * sin(2 * PI * 0.3 * it * 0.01).toFloat() }

    @Test
    fun aHidingSensor_isRecognised_andAnHonestOneIsNot() {
        assertEquals(5f, gapAfter(slowTurns.map(::hiding)), 0.3f)
        assertEquals(0f, gapAfter(slowTurns))
        val random = Random(2)
        assertEquals(0f, gapAfter(slowTurns.map { it + (random.nextGaussian() * 0.4).toFloat() }))
        // Lying on a table and then picked up: zeros and big steps, but small angles in between.
        assertEquals(0f, gapAfter(List(50) { 0f } + slowTurns + List(50) { 0f } + slowTurns))
        // One small angle is enough to give up a gap learned by mistake.
        assertEquals(0f, gapAfter(slowTurns.map(::hiding) + 1f))
    }

    @Test
    fun theStepsOfAHidingSensor_areRoundedOff_withoutFallingBehind() {
        // It also reports a slow turn as a staircase of 4°.
        val seen = slowTurns.map { hiding((it / 4).roundToInt() * 4f) }
        val f = AccelerometerTilt()
        val out = seen.mapIndexed { i, v -> f.filter(v, 1_000_000_000L + i * 10_000_000L, 0.5f, 3f) }.drop(1500)
        assertTrue("largest step ${out.zipWithNext { a, b -> abs(b - a) }.max()}", out.zipWithNext { a, b -> abs(b - a) }.max() < 1.1f)
        // The turn ends at 16° and the zone begins at 8°, the smallest step it reports.
        assertEquals(8f, out.max(), 0.1f)
        val late = AccelerometerTilt().apply { gapDegrees = 8f }
        val sudden = (List(50) { 0f } + List(50) { 30f }).mapIndexed { i, v -> late.filter(v, 1_000_000_000L + i * 10_000_000L, 0.5f, 3f) }
        assertTrue("90 % within 110 ms: ${sudden[61]}", sudden[61] >= 0.9f * 22f)
    }

    @Test
    fun onlyAHidingSensor_getsACalmerCentre_andFullLockStays() {
        val honest = AccelerometerTilt()
        val hiding = AccelerometerTilt().apply { gapDegrees = 5f }
        for (angle in listOf(-90f, -35f, 0f, 7f, 70f)) assertEquals((angle / 70f).coerceIn(-1f, 1f), honest.steering(angle, 70f), 1e-6f)
        assertTrue(hiding.steering(7f, 70f) in 0.02f..0.06f)
        assertEquals(hiding.steering(7f, 70f), -hiding.steering(-7f, 70f), 1e-6f)
        assertEquals(-1f, hiding.steering(-70f, 70f), 1e-6f)
    }

    @Test
    fun theLearnedGap_isRememberedForTheNextDrive() {
        val (handler, sensors) = phone(Sensor.TYPE_ACCELEROMETER)
        slowTurns.map(::hiding).forEachIndexed { i, d ->
            val a = Math.toRadians(d.toDouble())
            handler.onSensorChanged(event(sensors[0], (i + 1) * 10_000_000L, (9.81 * sin(a)).toFloat(), 0f, (9.81 * cos(a)).toFloat()))
        }
        handler.stop()
        assertEquals(5f, SettingsManager.getInstance(context).tiltSensorGap, 0.3f)
    }

    // ---- which sensor the handler uses ----

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    @Before
    fun aPhoneNothingIsKnownAbout() {
        SettingsManager.getInstance(context).tiltSensorGap = 0f
    }

    private fun phone(vararg types: Int): Pair<GyroscopeInputHandler, List<Sensor>> {
        val sensors = types.map { ShadowSensor.newInstance(it) }
        sensors.forEach { shadowOf(manager).addSensor(it) }
        return GyroscopeInputHandler(context).also { it.start() } to sensors
    }

    private fun event(sensor: Sensor, nanos: Long, vararg values: Float): SensorEvent =
        SensorEventBuilder.newBuilder().setSensor(sensor).setTimestamp(nanos).setValues(values).build()

    /** Turned by [degrees] about the device y axis, as a rotation vector. */
    private fun turned(degrees: Double) =
        floatArrayOf(0f, sin(Math.toRadians(degrees / 2)).toFloat(), 0f, cos(Math.toRadians(degrees / 2)).toFloat())

    @Test
    fun withAGyroscope_steeringIsExactlyThatOfV308() {
        val (handler, sensors) = phone(Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ACCELEROMETER)
        val settings = SettingsManager.getInstance(context)
        var smoothed = 0f
        for (i in 1..40) {
            val degrees = 40 * sin(i * 0.2)
            // An accelerometer event must not touch the wheel on this phone.
            handler.onSensorChanged(event(sensors[1], i * 20_000_000L, 9.8f, 0f, 0f))
            handler.onSensorChanged(event(sensors[0], i * 20_000_000L, *turned(degrees)))
            val a = degrees.toFloat()
            val raw = if (abs(a) < settings.deadZone) 0f else (if (a > 0) 1 else -1) * (abs(a) - settings.deadZone)
            smoothed = smoothed * 0.5f + raw * 0.5f
            assertEquals("sample $i", abs(smoothed / settings.steeringLockDeg), abs(handler.getSteeringValue()), 1e-3f)
        }
        handler.stop()
    }

    @Test
    fun withoutAGyroscope_theAccelerometerSteers() {
        val (handler, sensors) = phone(Sensor.TYPE_ACCELEROMETER)
        for (i in 1..60) handler.onSensorChanged(event(sensors[0], i * 10_000_000L, 4.905f, 0f, 8.4957f)) // 30°
        val settings = SettingsManager.getInstance(context)
        assertEquals((30f - settings.deadZone) / settings.steeringLockDeg, abs(handler.getSteeringValue()), 5e-3f)
        handler.onSensorChanged(event(sensors[0], 700_000_000L, Float.NaN, 0f, 0f))
        assertTrue(handler.getSteeringValue().isFinite())
        handler.stop()
    }

    @Test
    fun theSpeedLimit_holdsOnBothKindsOfPhone() {
        val settings = SettingsManager.getInstance(context)
        settings.isSteeringSpeedLimited = true
        settings.fullLockSeconds = 1f
        try {
            for (type in listOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GAME_ROTATION_VECTOR)) {
                val sensor = ShadowSensor.newInstance(type)
                shadowOf(manager).addSensor(sensor)
                val handler = GyroscopeInputHandler(context).also { it.start() }
                // Held at 85° from the first moment: half lock after half a second, full lock after one.
                val held = if (type == Sensor.TYPE_ACCELEROMETER) floatArrayOf(9.773f, 0f, 0.855f) else turned(85.0)
                for (i in 0..110) {
                    handler.onSensorChanged(event(sensor, i * 10_000_000L, *held))
                    if (i == 50) assertEquals("sensor $type", 0.5f, abs(handler.getSteeringValue()), 0.03f)
                }
                assertEquals("sensor $type", 1f, abs(handler.getSteeringValue()), 0f)
                handler.stop()
                assertEquals(0f, handler.getSteeringValue(), 0f)
            }
        } finally {
            settings.isSteeringSpeedLimited = false
        }
    }
}
