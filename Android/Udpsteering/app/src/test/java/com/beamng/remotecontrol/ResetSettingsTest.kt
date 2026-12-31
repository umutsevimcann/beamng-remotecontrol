package com.beamng.remotecontrol

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.os.LocaleListCompat
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.theme.ThemeMode
import com.beamng.remotecontrol.ui.theme.ThemeState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Reset all settings" forgets everything, but only after the question was answered with yes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], qualifiers = "en-w800dp-h360dp-land-xhdpi", application = RemoteControlApplication::class)
class ResetSettingsTest {

    @get:Rule val compose = createAndroidComposeRule<SettingsActivity>()

    private val settings get() = SettingsManager.getInstance(compose.activity)

    @Before fun changeThings() {
        settings.lastIP = "192.168.1.10"
        settings.modShowHorn = false
        settings.controlType = SettingsManager.CONTROL_SLIDER
        settings.isTiltIntroSeen = true
        settings.themeMode = ThemeMode.LIGHT
        settings.isColorBlind = true
        compose.runOnUiThread {
            ThemeState.mode = ThemeMode.LIGHT
            ThemeState.colorBlind = true
        }
        compose.onNodeWithText("General").performClick()
        compose.onNodeWithText("Language").performClick()
        compose.onNodeWithText("Deutsch").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Allgemein").performClick()
        compose.onNodeWithText("Alle Einstellungen zurücksetzen").performScrollTo().performClick()
    }

    @After fun leaveNothingBehind() = compose.runOnUiThread {
        settings.resetAll()
        ThemeState.mode = ThemeMode.DARK
        ThemeState.colorBlind = false
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    @Test fun yes_forgetsEverythingAndLeavesThePage() {
        compose.onNodeWithText("Zurücksetzen").performClick()
        compose.waitForIdle()
        assertEquals("", settings.lastIP)
        assertTrue(settings.modShowHorn)
        assertEquals(SettingsManager.CONTROL_GYROSCOPE, settings.controlType)
        assertFalse(settings.isTiltIntroSeen)
        assertEquals(ThemeMode.DARK, settings.themeMode)
        assertEquals(ThemeMode.DARK, ThemeState.mode)
        assertFalse(settings.isColorBlind)
        assertFalse(ThemeState.colorBlind)
        assertTrue(AppCompatDelegate.getApplicationLocales().isEmpty)
        assertTrue(compose.activity.isFinishing)
    }

    @Test fun cancel_changesNothing() {
        compose.onNodeWithText("Abbrechen").performClick()
        compose.waitForIdle()
        assertEquals("192.168.1.10", settings.lastIP)
        assertFalse(settings.modShowHorn)
        assertFalse(compose.activity.isFinishing)
    }
}
