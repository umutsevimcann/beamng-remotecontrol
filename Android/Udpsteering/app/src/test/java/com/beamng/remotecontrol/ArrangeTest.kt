package com.beamng.remotecontrol

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.settings.DriveArrangement
import com.beamng.remotecontrol.settings.DriveKey
import com.beamng.remotecontrol.settings.DrivePart
import com.beamng.remotecontrol.settings.FreeLayout
import com.beamng.remotecontrol.settings.KeySlots
import com.beamng.remotecontrol.settings.Place
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.arrange.ArrangeLook
import com.beamng.remotecontrol.ui.arrange.ArrangeScreen
import com.beamng.remotecontrol.ui.arrange.Arranger
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.drive.ModControls
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.theme.RemoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Moving the keys and parts of the drive screen, on the real layout. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1200dp-h800dp-land-mdpi", application = android.app.Application::class)
class ArrangeTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
    private var shown by mutableStateOf<Triple<Arranger, ArrangeLook, Pair<Int, Int>>?>(null)
    private var saved: DriveArrangement? = null
    private var done = false
    private var started = false

    @Before fun clean() = settings.resetAll()

    private fun open(
        start: DriveArrangement = DriveArrangement(), control: Int = SettingsManager.CONTROL_SLIDER, size: Pair<Int, Int> = 800 to 360,
        mod: ModControls? = ModControls.wanted(settings).copy(showClutch = true),
    ): Arranger {
        val look = ArrangeLook(control, true, DashLayout.MODERN, WheelStyle.SPORT, PedalStyle.SPORT, ShiftStyle.LEVER, metric = true, gForce = false, mod = mod)
        val arranger = Arranger(start, look.thumbs, control == SettingsManager.CONTROL_BUTTONS, look::parts)
        compose.mainClock.autoAdvance = false
        if (!started) compose.setContent {
            shown?.let { (a, l, s) ->
                key(a) {
                    CompositionLocalProvider(LocalDensity provides Density(1f)) {
                        RemoteTheme { Box(Modifier.requiredSize(s.first.dp, s.second.dp)) { ArrangeScreen(a, l, { saved = it }, { done = true }) } }
                    }
                }
            }
        }
        started = true
        compose.runOnUiThread { shown = Triple(arranger, look, size) }
        settle()
        return arranger
    }

    private fun settle() = repeat(4) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun drag(from: Offset, to: Offset) {
        compose.onRoot().performTouchInput { down(from); moveTo((from + to) / 2f); moveTo(to); up() }
        settle()
    }

    private fun Arranger.at(part: DrivePart) = rectOf(part)!!

    @Test fun aKeyTradesPlacesAndIsSaved() {
        val a = open()
        drag(a.slots.getValue(8).center, a.slots.getValue(0).center)
        assertEquals(DriveKey.LOW_RANGE, a.now.shownSlots[0])
        assertEquals(DriveKey.HEADLIGHTS, a.now.shownSlots[8])
        assertEquals(a.now, saved)
        drag(a.slots.getValue(1).center, a.slots.getValue(KeySlots.WHEEL_START).center)
        assertEquals(DriveKey.FOG, a.now.shownSlots[KeySlots.WHEEL_START])
        assertEquals(DriveKey.HORN, a.now.shownSlots[1])
        val before = a.now
        drag(a.slots.getValue(1).center, a.at(DrivePart.GAS).center)
        assertEquals("let go beside every place", before, a.now)
    }

    @Test fun partsTradePlacesAndSides() {
        val a = open()
        drag(a.at(DrivePart.SHIFTER).center, a.at(DrivePart.START).center)
        assertTrue(a.now.swapped)
        assertTrue(a.at(DrivePart.SHIFTER).center.x > a.at(DrivePart.START).center.x)
        drag(a.at(DrivePart.SHIFTER).center, a.at(DrivePart.BRAKE).center)
        assertFalse(a.now.swapped)
        drag(a.at(DrivePart.STEER).center, a.at(DrivePart.BRAKE).center)
        assertTrue(a.now.mirrored)
        assertTrue(a.at(DrivePart.STEER).center.x > 400)
        assertTrue("brake stays left of gas", a.at(DrivePart.BRAKE).center.x < a.at(DrivePart.GAS).center.x)
        drag(a.at(DrivePart.GAS).center, a.at(DrivePart.STEER).center)
        assertFalse(a.now.mirrored)
    }

    @Test fun sizesStayInTheirRange() {
        val a = open()
        val wheel = a.at(DrivePart.STEER).width
        drag(a.handle(DrivePart.STEER)!!, a.at(DrivePart.STEER).center)
        assertEquals(SettingsManager.WHEEL_SIZE_MIN, a.now.wheelPercent)
        assertTrue(a.at(DrivePart.STEER).width < wheel)
        val gas = a.at(DrivePart.GAS).height
        drag(a.handle(DrivePart.GAS)!!, a.handle(DrivePart.GAS)!! + Offset(0f, 40f))
        assertTrue("${a.now.gasPercent}", a.now.gasPercent in SettingsManager.PEDAL_SIZE_MIN..95)
        assertTrue(a.at(DrivePart.GAS).height < gas)
        assertEquals(a.now, saved)
    }

    /** In every way of steering and on every screen, the free layout starts as the fixed one looked. */
    @Test fun freeStartsWhereEverythingStood() {
        for (size in listOf(800 to 360, 640 to 360, 915 to 375, 1200 to 752, 841 to 701)) {
            for (control in listOf(SettingsManager.CONTROL_SLIDER, SettingsManager.CONTROL_GYROSCOPE, SettingsManager.CONTROL_BUTTONS)) {
                for (mirrored in listOf(false, true)) for (swapped in listOf(false, true)) {
                    val name = "$size, control $control, mirrored $mirrored, swapped $swapped"
                    val a = open(DriveArrangement(mirrored = mirrored, swapped = swapped), control, size)
                    val before = a.wanted.filter { it != DrivePart.GAUGES && it != DrivePart.KEYS }.associateWith { a.at(it) }
                    compose.runOnUiThread { a.showFree(true) }
                    settle()
                    assertEquals(name, a.wanted.toSet(), a.now.places.keys)
                    for ((part, r) in before) {
                        if (part !in a.wanted) continue
                        val now = a.at(part)
                        assertTrue("$name: $part from $r to $now", (now.center - r.center).getDistance() < size.second * 0.02f)
                    }
                    assertEquals("$name: what is saved is what is read", a.now.places.keys, FreeLayout.parse(FreeLayout.write(a.now.places)).keys)
                    for (part in a.wanted) assertTrue("$name: $part could not be put back", a.canStay(part))
                }
            }
        }
    }

    @Test fun freePartsMoveButNeverOverEachOther() {
        val a = open(DriveArrangement(free = true))
        val start = a.at(DrivePart.STEER)
        drag(start.center, a.at(DrivePart.GAUGES).center)
        assertEquals("over the gauges it goes back", start, a.at(DrivePart.STEER))
        drag(a.handle(DrivePart.GAUGES)!!, a.at(DrivePart.GAUGES).center)
        val gauges = a.at(DrivePart.GAUGES)
        assertTrue(gauges.height < 200 && gauges.height > 80)
        val shifter = a.at(DrivePart.SHIFTER)
        drag(shifter.center, Offset(gauges.right + 60f, shifter.center.y))
        assertEquals("the lamps keep their place", shifter, a.at(DrivePart.SHIFTER))
        drag(shifter.center, Offset(gauges.right + 60f, shifter.center.y + 20f))
        assertTrue(a.at(DrivePart.SHIFTER).left < shifter.left)
        val all = a.wanted.map { a.now.places.getValue(it) }
        for (i in all.indices) for (j in 0 until i) assertFalse("${a.wanted[i]} on ${a.wanted[j]}", all[i].hits(all[j]))
        assertEquals(a.now, saved)
    }

    @Test fun firstLayoutCanBeTakenBack() {
        val a = open(DriveArrangement(mirrored = true, wheelPercent = 70))
        val before = a.now
        compose.onNodeWithText("First layout").performClick()
        settle()
        assertEquals(DriveArrangement(), a.now)
        compose.onNodeWithText("Undo").performClick()
        settle()
        assertEquals(before, a.now)
        assertNull(a.undo)
        compose.onNodeWithText("Done").performClick()
        assertTrue(done)
    }

    @Test fun withoutTheModOnlyWheelAndPedals() {
        val a = open(mod = null)
        assertEquals(setOf(DrivePart.STEER, DrivePart.BRAKE, DrivePart.GAS), a.movable.toSet())
        drag(a.at(DrivePart.STEER).center, a.at(DrivePart.GAS).center)
        assertTrue(a.now.mirrored)
    }

    @Test fun damagedTextsAreLeftOut() {
        assertNull(KeySlots.parse(null))
        for (text in listOf("", "horn", ",,,", "x:y", "horn," .repeat(27))) KeySlots.parse(text)?.let { slots ->
            assertEquals(KeySlots.SIZE, slots.size)
            assertEquals("every key once in \"$text\"", DriveKey.entries.toSet(), slots.filterNotNull().toSet())
            assertEquals(DriveKey.entries.size, slots.filterNotNull().size)
        }
        val slots = KeySlots.swap(KeySlots.default(SettingsManager.DEFAULT_GAME_KEY_ORDER), 0, 25)
        assertEquals(slots, KeySlots.parse(KeySlots.write(slots)))
        assertTrue(FreeLayout.parse("steer:0:0:99999:5,gas:NaN:1:1:1,brake:9000:0:5000:5000,nothing:0:0:1000:1000,keys").isEmpty())
        assertNotNull(FreeLayout.parse("steer:0:2000:2000:4000")[DrivePart.STEER])
        val filled = FreeLayout.fill(mapOf(DrivePart.STEER to Place(0.3f, 0.2f, 0.35f, 0.6f)), DrivePart.entries)
        for ((one, p) in filled) for ((other, q) in filled) if (one != other) assertFalse("$one on $other", p.hits(q))
    }

    @Test fun eachWayOfSteeringKeepsItsOwnPlaces() {
        val wheel = DriveArrangement(free = true, places = mapOf(DrivePart.STEER to Place(0.1f, 0.2f, 0.2f, 0.4f)))
        val tilt = DriveArrangement(free = true, places = mapOf(DrivePart.GAS to Place(0.7f, 0.2f, 0.2f, 0.4f)))
        settings.saveArrangement(wheel, split = false)
        settings.saveArrangement(tilt, split = true)
        assertEquals(wheel, settings.arrangement(false))
        assertEquals(tilt, settings.arrangement(true))
        val text = settings.backup()
        settings.resetAll()
        assertEquals(DriveArrangement(), settings.arrangement(false))
        assertTrue(settings.restore(text))
        assertEquals(wheel, settings.arrangement(false))
        assertEquals(tilt, settings.arrangement(true))
    }
}
