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
}
