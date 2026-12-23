package com.beamng.remotecontrol

import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.settings.TiltIntro
import com.beamng.remotecontrol.ui.theme.RemoteTheme
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** The question for phones without a gyroscope goes away for good only when it is answered. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], qualifiers = "en-w800dp-h360dp-land-xhdpi", application = android.app.Application::class)
class TiltIntroTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings get() = SettingsManager.getInstance(compose.activity)
    private val title = "This phone has no gyroscope"
    private var visit by mutableIntStateOf(0)

    @Before fun openThePage() {
        settings.resetAll()
        compose.setContent { RemoteTheme { key(visit) { TiltIntro(settings, onSteps = {}) } } }
        compose.onNodeWithText(title).assertExists()
    }

    @After fun leaveNothingBehind() = settings.resetAll()

    @Test fun aTouchBesideTheCard_leavesItOpen() {
        compose.runOnUiThread {
            val at = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                ShadowDialog.getLatestDialog().dispatchTouchEvent(MotionEvent.obtain(at, at, action, -200f, -200f, 0))
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(title).assertExists()
        assertFalse(settings.isTiltIntroSeen)
    }

    @Test fun theBackKey_putsItOffUntilTheNextVisit() {
        @Suppress("DEPRECATION")
        compose.runOnUiThread { ShadowDialog.getLatestDialog().onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText(title).assertDoesNotExist()
        assertFalse(settings.isTiltIntroSeen)
        compose.runOnUiThread { visit++ }
        compose.waitForIdle()
        compose.onNodeWithText(title).assertExists()
    }

    @Test fun anAnswer_closesItForGood() {
        compose.onNodeWithText("Learn while driving").performClick()
        compose.waitForIdle()
        assertTrue(settings.isTiltIntroSeen)
        compose.runOnUiThread { visit++ }
        compose.waitForIdle()
        compose.onNodeWithText(title).assertDoesNotExist()
    }
}
