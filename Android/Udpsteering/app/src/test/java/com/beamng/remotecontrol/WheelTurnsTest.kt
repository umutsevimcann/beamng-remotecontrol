package com.beamng.remotecontrol

import android.view.Surface
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.beamng.remotecontrol.input.WheelTurns
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.TurnFrame
import com.beamng.remotecontrol.ui.drive.quarters
import com.beamng.remotecontrol.ui.drive.shiftLight
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land")
class WheelTurnsTest {

    @get:Rule val compose = createComposeRule()

    /** The phone turned by [degrees] to the right, leaning back by [lean] from upright. */
    private fun WheelTurns.turn(degrees: Float, rotation: Int = Surface.ROTATION_90, lean: Double = 40.0, lock: Float = 450f): Float {
        val a = Math.toRadians(degrees.toDouble())
        val plane = 9.81 * cos(Math.toRadians(lean))
        val side = (plane * sin(a)).toFloat()
        val up = (plane * cos(a)).toFloat()
        val z = (9.81 * sin(Math.toRadians(lean))).toFloat()
        return when (rotation) {
            Surface.ROTATION_90 -> follow(rotation, up, side, z, lock)
            Surface.ROTATION_270 -> follow(rotation, -up, -side, z, lock)
            Surface.ROTATION_180 -> follow(rotation, side, -up, z, lock)
            else -> follow(rotation, -side, up, z, lock)
        }
    }

    @Test
    fun wholeTurns_areCountedBothWaysAndBack() {
        for (rotation in listOf(Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_180, Surface.ROTATION_270)) for (way in listOf(1, -1)) {
            val turns = WheelTurns()
            for (d in 0..450 step 10) assertEquals(way * d.toFloat(), turns.turn(way * d.toFloat(), rotation), 0.01f)
            for (d in 450 downTo -450 step 10) assertEquals(way * d.toFloat(), turns.turn(way * d.toFloat(), rotation), 0.01f)
        }
    }

    @Test
    fun aFlatOrBrokenReading_keepsTheAngle() {
        val turns = WheelTurns()
        for (d in 0..200 step 10) turns.turn(d.toFloat())
        assertEquals(200f, turns.follow(Surface.ROTATION_90, 0.3f, -0.2f, 9.8f, 450f), 0.01f)
        assertEquals(200f, turns.follow(Surface.ROTATION_90, Float.NaN, 1f, 1f, 450f), 0.01f)
        assertEquals(200f, turns.follow(Surface.ROTATION_90, 0f, 0f, 0f, 450f), 0.01f)
        assertEquals(210f, turns.turn(210f), 0.01f)
    }

    @Test
    fun turnsBeyondTheLock_areForgottenAndCentreFindsTheNearestLevel() {
        val turns = WheelTurns()
        for (d in 0..1500 step 10) turns.turn(d.toFloat(), lock = 180f)
        assertEquals(420f, turns.degrees, 0.01f) // 1500 less three turns, still past the lock
        val other = WheelTurns()
        for (d in 0..365 step 5) other.turn(d.toFloat())
        other.centre()
        assertEquals(5f, other.degrees, 0.01f)
    }

    @Test
    fun aCrookedPhone_isStraightWhereThePlayerSaysSo() {
        val turns = WheelTurns()
        turns.turn(9f)
        turns.setStraight()
        assertEquals(0f, turns.degrees, 0.01f)
        for (d in 9..459 step 10) assertEquals(d - 9f, turns.turn(d.toFloat()), 0.01f)
        turns.reset()
        assertEquals(-20f, turns.turn(-11f), 0.01f)
    }

    @Test
    fun theShiftLight_staysOnOverTheLimiterAndOffWhereNothingIsToShift() {
        fun light(rpm: Float, lit: Boolean = false, gear: String = "2", noShift: Boolean = false) = shiftLight(rpm, 7000f, gear, noShift, 0.95f, lit)
        assertEquals(listOf(false, true), listOf(light(6600f), light(6660f)))
        assertEquals(listOf(true, false), listOf(light(6500f, lit = true), light(6300f, lit = true)))
        for (gear in listOf("N", "R", "P", "")) assertEquals(gear, false, light(7000f, gear = gear))
        assertEquals(false, light(7000f, noShift = true))
        assertEquals(false, light(Float.NaN))
    }

    @Test
    fun quarters_areWrittenAsFractions() {
        assertEquals(listOf("0", "¼", "½", "1", "1¼", "1¼", "2¾"), listOf(10f, -80f, 180f, 350f, 450f, 472f, 990f).map(::quarters))
        assertEquals("0", quarters(Float.NaN))
    }

    @Test
    fun aHeldPedal_staysItselfWhileTheScreenChanges() {
        val angle = mutableFloatStateOf(0f)
        var gas = 0f
        var brake = 0f
        // The frame reads the angle in every frame, so it never becomes idle by itself.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize().testTag("all")) {
                TurnFrame({ angle.floatValue }, 450f, TelemetryUiState(), true, null, PedalStyle.SPORT, false, false, {}, { gas = it }, { brake = it }) { onGas, _ ->
                    Box(Modifier.fillMaxSize().pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            onGas(1f)
                            while (awaitPointerEvent().changes.any { it.id == down.id && it.pressed }) Unit
                            onGas(0f)
                        }
                    })
                }
            }
        }
        val all = compose.onNodeWithTag("all")
        fun turnTo(degrees: Float) {
            angle.floatValue = degrees
            compose.mainClock.advanceTimeBy(100)
        }
        fun check(text: String, wantedGas: Float, wantedBrake: Float) = compose.runOnIdle {
            assertEquals("$text, gas", wantedGas, gas, 0f)
            assertEquals("$text, brake", wantedBrake, brake, 0f)
        }

        all.performTouchInput { down(0, Offset(width * 0.9f, height * 0.5f)) }
        check("pressed on the usual screen", 1f, 0f)
        turnTo(180f)
        check("half a turn later", 1f, 0f)
        all.performTouchInput { up(0) }
        check("lifted", 0f, 0f)

        // Nothing is held, so the ends have changed: the gas is at the player's right.
        turnTo(181f)
        all.performTouchInput { down(0, Offset(width * 0.1f, height * 0.5f)) }
        check("left end, upside down", 1f, 0f)
        turnTo(360f)
        check("still held when the phone is level again", 1f, 0f)
        all.performTouchInput { down(1, Offset(width * 0.9f, height * 0.5f)) }
        check("the other end is the brake meanwhile", 1f, 1f)
        all.performTouchInput { up(1); up(0) }
        turnTo(361f)
        all.performTouchInput { down(0, Offset(width * 0.1f, height * 0.5f)) }
        check("left end, level", 0f, 1f)
        all.performTouchInput { up(0) }
        check("all lifted", 0f, 0f)
    }
}
