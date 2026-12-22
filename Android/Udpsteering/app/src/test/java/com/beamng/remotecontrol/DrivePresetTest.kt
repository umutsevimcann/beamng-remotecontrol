package com.beamng.remotecontrol

import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.settings.DrivePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrivePresetTest {

    private val handbrake = SettingsManager.KEY_MOD_HANDBRAKE

    /** Applies the key plans of [presets] in turn to a set of visible keys, as apply() does. */
    private fun visibleAfter(start: Set<String>, vararg presets: DrivePreset): Set<String> {
        var visible = start
        var borrowed = emptySet<String>()
        for (preset in presets) {
            val plan = DrivePreset.planKeys(preset.keys, borrowed) { it in visible }
            visible = visible - plan.hide + plan.show
            borrowed = plan.shownByPreset
        }
        return visible
    }

    @Test
    fun everyPreset_isRecognisedFromItsOwnSettings() {
        // Two presets with the same setup would light up the wrong card.
        for (preset in DrivePreset.entries) assertEquals(preset, DrivePreset.active(preset.setup))
    }

    @Test
    fun changingOneSettingByHand_turnsTheHighlightOff() {
        assertNull(DrivePreset.active(DrivePreset.RACE.setup.copy(wheel = WheelStyle.SPORT)))
        assertNull(DrivePreset.active(DrivePreset.DAILY.setup.copy(gForce = true)))
    }

    @Test
    fun aHiddenKey_isOnlyLentToThePresetThatNeedsIt() {
        assertEquals(setOf(handbrake), visibleAfter(emptySet(), DrivePreset.DRIFT))
        assertEquals(emptySet<String>(), visibleAfter(emptySet(), DrivePreset.DRIFT, DrivePreset.DAILY))
        assertEquals(DrivePreset.OFFROAD.keys, visibleAfter(emptySet(), DrivePreset.DRIFT, DrivePreset.OFFROAD))
        // The same preset twice still remembers that the key was lent.
        assertEquals(emptySet<String>(), visibleAfter(emptySet(), DrivePreset.DRIFT, DrivePreset.DRIFT, DrivePreset.RACE))
    }

    @Test
    fun aKeyThePlayerShows_isNeverHiddenByAPreset() {
        val all = DrivePreset.entries.flatMap { it.keys }.toSet()
        assertEquals(all, visibleAfter(all, DrivePreset.DRIFT, DrivePreset.OFFROAD, DrivePreset.RACE, DrivePreset.DAILY))
    }
}
