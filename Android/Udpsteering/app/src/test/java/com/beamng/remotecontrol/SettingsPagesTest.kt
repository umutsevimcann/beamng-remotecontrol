package com.beamng.remotecontrol

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.settings.MountKey
import com.beamng.remotecontrol.settings.MountKeys
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.settings.DrivePreset
import com.beamng.remotecontrol.ui.settings.SettingsPage
import com.beamng.remotecontrol.ui.settings.SettingsScreen
import com.beamng.remotecontrol.ui.settings.SettingsSection
import com.beamng.remotecontrol.ui.theme.RemoteTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings behind a row are only there as long as the row leads to them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w800dp-h360dp-land-xhdpi")
class SettingsPagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = SettingsManager.getInstance(context)
    private var left = 0

    @Before
    fun fresh() = settings.resetAll()

    @After
    fun clean() = settings.resetAll()

    private fun open(section: SettingsSection) {
        compose.setContent { RemoteTheme { SettingsScreen(settings, { left++ }, {}, section) } }
    }

    private fun heading() = compose.onAllNodesWithText(context.getString(R.string.settings_heading)).fetchSemanticsNodes().size

    private fun walkThrough(section: SettingsSection) {
        open(section)
        for (page in SettingsPage.entries.filter { it.section == section }) {
            assertEquals("$page", 1, heading())
            // The last one: a tab on the left may have the same name.
            val rows = compose.onAllNodes(hasText(context.getString(page.title)) and hasClickAction())
            rows[rows.fetchSemanticsNodes().lastIndex].performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals("$page", 0, heading())
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
        }
        assertEquals(1, heading())
        assertEquals("back from a page must not leave the settings", 0, left)
    }

    @Test fun driving() = walkThrough(SettingsSection.DRIVING)

    @Test fun keys() = walkThrough(SettingsSection.MOD)

    @Test fun walking() = walkThrough(SettingsSection.WALK)

    @Test fun general() = walkThrough(SettingsSection.GENERAL)

    @Test
    fun aPreset_isSeenInTheRowsAtOnce() {
        open(SettingsSection.DRIVING)
        val drift = context.getString(DrivePreset.DRIFT.subRes)
        assertEquals(0, compose.onAllNodesWithText(drift).fetchSemanticsNodes().size)
        compose.onAllNodes(hasText(context.getString(DrivePreset.DRIFT.titleRes)) and hasClickAction())[0].performClick()
        compose.waitForIdle()
        assertEquals(1, compose.onAllNodesWithText(drift).fetchSemanticsNodes().size)
    }

    private fun tap(text: Int) {
        val nodes = compose.onAllNodes(hasText(context.getString(text), substring = true) and hasClickAction())
        nodes[nodes.fetchSemanticsNodes().lastIndex].performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun theKeysOfTheMountedPhone_areReachedAndLeft() {
        settings.controlType = SettingsManager.CONTROL_GYROSCOPE
        settings.isWheelTurns = true
        settings.isWheelMounted = true
        open(SettingsSection.DRIVING)
        tap(SettingsPage.CONTROL.title)
        tap(R.string.mount_keys)
        // The place in the middle on the left is the chosen one.
        tap(R.string.key_headlights)
        assertEquals(MountKey.HEADLIGHTS, settings.mountKeys[MountKeys.LEFT_MIDDLE])
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals("back on the page it was opened from", 1, compose.onAllNodes(hasText(context.getString(R.string.key_headlights), substring = true)).fetchSemanticsNodes().size)
        assertEquals(0, left)
    }

    @Test
    fun aPhoneUsedAsPedals_steersAgain() {
        fun pedals() { settings.pedalPhone = SettingsManager.PEDAL_PHONE_FOOT }
        pedals()
        open(SettingsSection.DRIVING)
        tap(SettingsPage.PEDAL_PHONE.title)
        tap(R.string.settings_pedal_phone_sub)
        assertEquals("its own switch", SettingsManager.PEDAL_PHONE_OFF, settings.pedalPhone)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        pedals()
        compose.waitForIdle()
        tap(DrivePreset.DRIFT.titleRes)
        assertEquals("a preset", SettingsManager.PEDAL_PHONE_OFF, settings.pedalPhone)

        pedals()
        compose.waitForIdle()
        tap(SettingsPage.CONTROL.title)
        tap(R.string.control_gyro)
        assertEquals("a control type", SettingsManager.PEDAL_PHONE_OFF, settings.pedalPhone)
        assertEquals(SettingsManager.CONTROL_GYROSCOPE, settings.controlType)
    }
}
