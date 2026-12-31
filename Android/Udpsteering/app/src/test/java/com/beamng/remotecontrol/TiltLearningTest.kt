package com.beamng.remotecontrol

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.input.GyroLook
import com.beamng.remotecontrol.input.GyroscopeInputHandler
import com.beamng.remotecontrol.input.TiltLook
import com.beamng.remotecontrol.ui.GuideChapter
import com.beamng.remotecontrol.ui.SetupGuideScreen
import com.beamng.remotecontrol.input.TiltCalibration
import com.beamng.remotecontrol.input.TiltCalibration.Hint
import com.beamng.remotecontrol.input.TiltCalibration.Step
import com.beamng.remotecontrol.input.TiltRecording
import com.beamng.remotecontrol.input.hasOnlyAccelerometer
import com.beamng.remotecontrol.input.tiltSensor
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.settings.SettingsPage
import com.beamng.remotecontrol.ui.settings.SettingsScreen
import com.beamng.remotecontrol.ui.theme.RemoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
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
import kotlin.math.roundToInt
import kotlin.math.sin

/** The exercises as a player does them: still, right 40° and left 40°, right [reach] and left [reach]. */
private fun exercises(reach: Float): List<Float> {
    fun swing(top: Float, seconds: Double) = List((seconds * 100).toInt()) { (top * sin(PI * it / (seconds * 100))).toFloat() }
    return List(320) { 0f } + swing(40f, 2.4) + swing(-40f, 2.4) + swing(reach, 2.6) + swing(-reach, 2.6) + List(20) { 0f }
}

private fun TiltCalibration.play(readings: List<Float>, until: TiltCalibration.() -> Boolean = { false }): TiltCalibration {
    for ((i, v) in readings.withIndex()) {
        if (until()) break
        add(v, 1_000_000_000L + i * 10_000_000L)
    }
    return this
}

/** One calibration stopped at each thing the wizard can say, for the layout tests. */
internal fun tiltMoments(): List<TiltCalibration> {
    val done = exercises(65f)
    fun stopped(readings: List<Float> = done, at: TiltCalibration.() -> Boolean) = TiltCalibration(5f, 0.5f).play(readings, at)
    return listOf(
        stopped { progress > 0.6f },
        stopped(List(50) { 14f }) { angle > 12f },
        stopped { step == Step.SLOW && angle > 20f },
        stopped { step == Step.SLOW && angle < -18f },
        stopped { step == Step.FULL && angle > 50f },
        stopped { step == Step.FULL && left < -60f && angle > -50f },
        stopped { step == Step.DONE },
    )
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land-mdpi", application = android.app.Application::class)
class TiltLearningTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val settings = SettingsManager.getInstance(context)

    @Before
    fun freshSettings() {
        settings.controlType = SettingsManager.CONTROL_GYROSCOPE
        settings.tiltSensorGap = 0f
        settings.steeringSmoothing = 0.5f
        settings.deadZone = 3f
        settings.steeringLockDeg = 70f
        settings.isTiltAutoLearn = true
        settings.isTiltIntroSeen = true
    }

    private fun sensors(vararg types: Int) = types.map { ShadowSensor.newInstance(it).also(shadowOf(manager)::addSensor) }

    // ---- who sees it ----

    private fun shownTexts(): Int {
        compose.setContent { RemoteTheme { SettingsScreen(settings, {}, {}, initialPage = SettingsPage.CONTROL) } }
        compose.waitForIdle()
        return listOf(R.string.tilt_ask_title, R.string.tilt_learn, R.string.tilt_auto)
            .sumOf { compose.onAllNodesWithText(context.getString(it)).fetchSemanticsNodes().size }
    }

    @Test
    fun aPhoneWithAGyroscope_seesNothingOfIt() {
        settings.isTiltIntroSeen = false
        sensors(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR)
        assertFalse(hasOnlyAccelerometer(context))
        assertEquals(0, shownTexts())
        assertFalse(settings.isTiltIntroSeen)
    }

    @Test
    fun aPhoneWithoutAGyroscope_getsBothRows() {
        sensors(Sensor.TYPE_ACCELEROMETER)
        assertTrue(hasOnlyAccelerometer(context))
        assertEquals(2, shownTexts())
    }

    @Test
    fun anyGyroscope_isEnoughToHideIt() {
        sensors(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE)
        assertFalse(hasOnlyAccelerometer(context))
    }

    @Test
    fun theSensor_isTheGyroscopesWhereThereIsOne() {
        sensors(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_ROTATION_VECTOR)
        // Made from the compass on such a phone.
        assertEquals(Sensor.TYPE_ACCELEROMETER, tiltSensor(manager)?.type)
        assertTrue(hasOnlyAccelerometer(context))
        sensors(Sensor.TYPE_GYROSCOPE)
        assertEquals(Sensor.TYPE_ROTATION_VECTOR, tiltSensor(manager)?.type)
        sensors(Sensor.TYPE_GAME_ROTATION_VECTOR)
        assertEquals(Sensor.TYPE_GAME_ROTATION_VECTOR, tiltSensor(manager)?.type)
        assertFalse(hasOnlyAccelerometer(context))
    }

    // ---- the guide, and looking around on foot ----

    private fun guideNames(): Int {
        compose.setContent { RemoteTheme { SetupGuideScreen("192.168.1.5", {}, GuideChapter.TROUBLE) } }
        compose.waitForIdle()
        val question = context.getString(R.string.guide_trouble_tilt).substringBefore('?') + "?"
        return compose.onAllNodesWithText(question).fetchSemanticsNodes().size
    }

    @Test
    fun theGuide_namesTheToolWhereItExists() {
        sensors(Sensor.TYPE_ACCELEROMETER)
        assertEquals(1, guideNames())
    }

    @Test
    fun theGuide_saysNothingOfItWithAGyroscope() {
        sensors(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GAME_ROTATION_VECTOR)
        assertEquals(0, guideNames())
    }

    /** Camera degrees after [seconds] at [degrees] of tilt. */
    private fun TiltLook.hold(degrees: Float, seconds: Int, from: Int = 0, gap: Float = 0f, speed: Float = 1f): Float =
        (from * 50 until (from + seconds) * 50).sumOf { turn(degrees, 1_000_000_000L + it * 20_000_000L, gap, speed).toDouble() }.toFloat() / GyroLook.UNITS_PER_DEGREE

    @Test
    fun tiltingOnFoot_turnsTheCamera_andLevelStopsIt() {
        assertEquals("held level by hand", 0f, TiltLook().hold(5f, 10), 0f)
        assertEquals("inside the sensor's gap", 0f, TiltLook().hold(7f, 10, gap = 8f), 0f)
        val right = TiltLook().hold(20f, 2)
        assertTrue("$right", right in 60f..110f)
        assertEquals(-right, TiltLook().hold(-20f, 2), 0.01f)
        assertEquals(right * 2, TiltLook().hold(20f, 2, speed = 2f), 0.1f)
        assertTrue(TiltLook().hold(90f, 1) <= 120f)
        val look = TiltLook()
        look.hold(40f, 1)
        assertTrue("runs on after levelling", look.hold(0f, 1, from = 1) < 12f)
        assertEquals(0f, look.hold(0f, 1, from = 2), 0f)
    }

    @Test
    fun tiltLook_ignoresGarbageAndPauses() {
        val look = TiltLook()
        assertEquals(0f, look.turn(40f, 1_000_000_000L, 0f, 1f), 0f)
        assertEquals(0f, look.turn(Float.NaN, 1_020_000_000L, 0f, 1f), 0f)
        assertEquals(0f, look.turn(40f, 90_000_000_000L, 0f, 1f), 0f)
        assertEquals(0f, look.turn(40f, 90_000_000_000L, 0f, 1f), 0f)
    }

    // ---- the three steps ----

    private fun hiding(degrees: Float) = if (abs(degrees) < 5f) 0f else (degrees / 4).roundToInt() * 4f

    @Test
    fun theSteps_followTheHands_andFitTheSettings() {
        assertEquals(
            listOf(Hint.STAY, Hint.LEVEL, Hint.RIGHT, Hint.LEFT, Hint.FURTHER, Hint.BACK, Hint.RIGHT),
            tiltMoments().map { it.hint },
        )
        val cal = TiltCalibration(0f, 0.5f).play(exercises(65f))
        assertEquals(Step.DONE, cal.step)
        val setup = cal.result()
        assertEquals(1f, setup.deadZone, 0f)
        assertEquals(64f, setup.lockDegrees, 2f)
        assertEquals("a silent sensor needs no smoothing", 0f, setup.smoothing, 0f)
        assertEquals(0f, setup.gapDegrees, 0f)
    }

    @Test
    fun aHidingSensor_isFoundByTheSteps() {
        val setup = TiltCalibration(0f, 0.5f).play(exercises(65f).map(::hiding)).result()
        assertEquals(6f, setup.gapDegrees, 2f)
        assertEquals(setup.gapDegrees, setup.deadZone, 0f)
        assertTrue("smoothing ${setup.smoothing}", setup.smoothing in 0.3f..0.6f)
        assertTrue(setup.lockDegrees + setup.deadZone <= 65f)
    }

    @Test
    fun aCrookedOrNoisyHand_neverLeavesTheRange() {
        val random = Random(3)
        for (offset in listOf(-7f, 0f, 7f)) for (noise in listOf(0f, 1f, 3f)) for (reach in listOf(42f, 90f)) {
            val cal = TiltCalibration(0f, 0.5f).play(List(3) { exercises(reach) }.flatten().map { it + offset + (random.nextGaussian() * noise).toFloat() })
            if (cal.step != Step.DONE) continue
            val setup = cal.result()
            assertTrue("$setup", setup.lockDegrees in 30f..85f && setup.deadZone in 1f..12f && setup.smoothing in 0f..0.6f)
        }
        val cal = TiltCalibration(0f, 0.5f).play(List(500) { Float.NaN })
        assertEquals(Step.LEVEL, cal.step)
        assertEquals(0f, cal.progress, 0f)
    }

    @Test
    fun aPause_doesNotCountAsHolding() {
        val cal = TiltCalibration(0f, 0.5f)
        cal.add(0f, 1_000_000_000L)
        cal.add(0f, 60_000_000_000L)
        assertEquals(Step.LEVEL, cal.step)
        assertTrue(cal.progress < 0.1f)
    }

    // ---- learning while driving ----

    private val turning = List(6000) { 25 * sin(2 * PI * 0.3 * it * 0.01).toFloat() }

    private fun recorded(readings: List<Float>) = TiltRecording().apply { readings.forEachIndexed { i, v -> add(v, 1_000_000_000L + i * 10_000_000L) } }

    @Test
    fun moreTrembling_getsMoreSmoothing_andQuickTurnsDoNot() {
        val random = Random(4)
        fun noisy(noise: Double) = turning.map { it + (random.nextGaussian() * noise).toFloat() }
        val calm = recorded(noisy(0.1)).leastSmoothing(0f, 3f)!!
        val rough = recorded(noisy(0.8)).leastSmoothing(0f, 3f)!!
        assertEquals(0f, calm, 0f)
        assertTrue("$rough", rough > 0.4f)
        val quick = List(6000) { 40 * sin(2 * PI * 0.7 * it * 0.01).toFloat() }
        assertNull("only quick turns: nothing to learn from", recorded(quick).leastSmoothing(0f, 3f))
        assertNull("a phone on a stand says nothing", recorded(List(6000) { 0f }).leastSmoothing(0f, 3f))
    }

    private fun drive(vararg types: Int, readings: List<Float> = turning) {
        val used = sensors(*types)
        @Suppress("DEPRECATION")
        val rotation = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
        val upright = rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_180
        val handler = GyroscopeInputHandler(context)
        handler.start()
        readings.forEachIndexed { i, d ->
            val a = Math.toRadians(d.toDouble())
            val side = (9.81 * sin(a)).toFloat()
            handler.onSensorChanged(event(used[0], (i + 1) * 10_000_000L, if (upright) side else 0f, if (upright) 0f else side, (9.81 * cos(a)).toFloat()))
        }
        handler.stop()
    }

    private fun event(sensor: Sensor, nanos: Long, vararg values: Float): SensorEvent =
        SensorEventBuilder.newBuilder().setSensor(sensor).setTimestamp(nanos).setValues(values).build()

    @Test
    fun aDrive_setsTheSmoothing_onlyWhileLearningIsOn() {
        drive(Sensor.TYPE_ACCELEROMETER)
        assertEquals(0f, settings.steeringSmoothing, 0f)
        assertTrue(settings.isTiltAutoLearn)
        settings.steeringSmoothing = 0.8f
        settings.isTiltAutoLearn = false
        drive(Sensor.TYPE_ACCELEROMETER)
        assertEquals(0.8f, settings.steeringSmoothing, 0f)
    }

    @Test
    fun aShortDrive_changesNothing() {
        drive(Sensor.TYPE_ACCELEROMETER, readings = turning.take(1500))
        assertEquals(0.5f, settings.steeringSmoothing, 0f)
    }

    @Test
    fun aDriveWithAGyroscope_changesNoSetting() {
        drive(Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_ACCELEROMETER)
        assertEquals(0.5f, settings.steeringSmoothing, 0f)
        assertEquals(3f, settings.deadZone, 0f)
        assertEquals(0f, settings.tiltSensorGap, 0f)
    }
}
