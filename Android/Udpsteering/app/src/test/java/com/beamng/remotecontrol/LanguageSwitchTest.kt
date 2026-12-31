package com.beamng.remotecontrol

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.os.LocaleListCompat
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Picking a language must reach the whole settings screen, not only the part that was tapped.
 * Android 10: below 13 AppCompat applies the language itself and tells the activity only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], qualifiers = "en-w800dp-h360dp-land-xhdpi", application = RemoteControlApplication::class)
class LanguageSwitchTest {

    @get:Rule val compose = createAndroidComposeRule<SettingsActivity>()

    @After fun followTheSystemAgain() = compose.runOnUiThread { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }

    @Test fun headingAndTabsChangeAtOnce() {
        compose.onNodeWithText("Settings").assertExists()
        compose.onNodeWithText("General").performClick()
        compose.onNodeWithText("Language").performClick()
        for ((language, heading, tab) in listOf(Triple("Türkçe", "Dil", "Sürüş"), Triple("Deutsch", "Sprache", "Fahren"))) {
            compose.onNodeWithText(language).performClick()
            compose.waitForIdle()
            compose.onNodeWithText(heading).assertExists()
            compose.onNodeWithText(tab).assertExists()
        }
    }
}
