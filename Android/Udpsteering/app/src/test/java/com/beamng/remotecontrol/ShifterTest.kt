package com.beamng.remotecontrol

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.beamng.remotecontrol.protocol.ModProtocol.BUTTON_SHIFT_DOWN
import com.beamng.remotecontrol.protocol.ModProtocol.BUTTON_SHIFT_UP
import com.beamng.remotecontrol.ui.drive.ModControls
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.ShiftLook
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.Shifter
import com.beamng.remotecontrol.ui.drive.leverGear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every shifter sends one press and one release per shift, whatever the thumb does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h400dp-mdpi", application = android.app.Application::class)
class ShifterTest {
    @get:Rule val compose = createComposeRule()

    private val sent = mutableListOf<Pair<Int, Boolean>>()
    private var style by mutableStateOf(ShiftStyle.LEVER)
    private val up = listOf(BUTTON_SHIFT_UP to true, BUTTON_SHIFT_UP to false)
    private val down = listOf(BUTTON_SHIFT_DOWN to true, BUTTON_SHIFT_DOWN to false)

    private val mod = ModControls(
        showShift = true, showHandbrake = false, showHorn = false, showLights = false, showDriveMode = false, show4wd = false,
        showNitrous = false, showDoors = false, showLowRange = false, showDiffLock = false, showCamera = false, showGearbox = false,
        showReset = false, showPause = false, showMap = false, showWalk = false, showInteract = false, showMenu = false,
        onMenuPad = {}, handbrakeHold = false, hornOnHub = false, features = null, handbrakeOn = false,
        onButton = { bit, pressed -> sent += bit to pressed }, onHandbrake = {},
    )

    private fun shifter() = compose.setContent { Shifter(style, mod, "3", 5.dp, Modifier.size(100.dp, 170.dp).testTag("shifter")) }

    private fun touch(block: androidx.compose.ui.test.TouchInjectionScope.() -> Unit): List<Pair<Int, Boolean>> {
        sent.clear()
        compose.onNodeWithTag("shifter").performTouchInput(block)
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        return sent.toList()
    }

    @Test fun everyStyleShiftsUpAboveAndDownBelow() {
        shifter()
        for (option in ShiftStyle.entries) {
            style = option
            compose.waitForIdle()
            assertEquals(option.key, up, touch { down(Offset(50f, 20f)); up() })
            assertEquals(option.key, down, touch { down(Offset(50f, 150f)); up() })
        }
    }

    @Test fun aLeverIsPushedPulledAndTapped() {
        shifter()
        val knob = 170f * (ShiftStyle.LEVER.look as ShiftLook.Lever).knobs[2].y
        assertEquals("push", up, touch { down(Offset(50f, knob)); moveBy(Offset(0f, -40f)); up() })
        assertEquals("pull", down, touch { down(Offset(50f, knob)); moveBy(Offset(0f, 40f)); up() })
        assertEquals("tap on its upper half", up, touch { down(Offset(50f, knob - 5f)); up() })
        assertEquals("tap on its lower half", down, touch { down(Offset(50f, knob + 5f)); up() })
        assertEquals("push and pull in one go", up + down, touch { down(Offset(50f, knob)); moveBy(Offset(0f, -40f)); moveBy(Offset(0f, 80f)); up() })
        assertEquals("a stolen gesture lets go", up, touch { down(Offset(50f, knob)); moveBy(Offset(0f, -40f)); cancel() })
        assertEquals("a stolen touch shifts nothing", emptyList<Any>(), touch { down(Offset(50f, knob)); cancel() })
    }

    @Test fun aThumbOnTheEdgeShiftsOnce() {
        assertEquals(0, leverGear(-9f, 10f, held = 0))
        assertEquals(1, leverGear(-11f, 10f, held = 0))
        assertEquals("still held a little back", 1, leverGear(-7f, 10f, held = 1))
        assertEquals(0, leverGear(-5f, 10f, held = 1))
        assertEquals(-1, leverGear(11f, 10f, held = 1))
        assertEquals(0, leverGear(Float.NaN, 10f, held = 0))
    }

    @Test fun unknownKeysFallBackAndLeversAreComplete() {
        assertEquals(ShiftStyle.LEVER, ShiftStyle.fromKey("from the future"))
        assertEquals(PedalStyle.SPORT, PedalStyle.fromKey(null))
        for (option in ShiftStyle.entries) (option.look as? ShiftLook.Lever)?.let {
            assertEquals(it.frames.size, it.knobs.size)
            assertTrue(option.key, it.knobs.zipWithNext().all { (a, b) -> a.y < b.y })
        }
    }
}
