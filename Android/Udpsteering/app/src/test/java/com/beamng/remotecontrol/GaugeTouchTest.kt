package com.beamng.remotecontrol

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.beamng.remotecontrol.ui.drive.gaugeTouch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class GaugeTouchTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var next = 0
    private var looked = 0f

    private fun touch(look: Boolean, gesture: TouchInjectionScope.() -> Unit) {
        compose.setContent {
            Box(Modifier.size(200.dp).testTag("gauges").gaugeTouch(if (look) { x, _ -> looked += x } else null) { next++ })
        }
        compose.onNodeWithTag("gauges").performTouchInput(gesture)
        compose.waitForIdle()
    }

    private val twoSwipes: TouchInjectionScope.() -> Unit = {
        swipe(centerLeft, center, 80)
        advanceEventTime(80)
        swipe(centerLeft, center, 80)
    }

    @Test fun doubleTap_showsTheNextDashboard() {
        touch(look = false) { doubleClick() }
        assertEquals(1, next)
    }

    @Test fun twoQuickSwipes_areNoDoubleTap() {
        touch(look = false, twoSwipes)
        assertEquals(0, next)
    }

    @Test fun swipes_lookAroundWhereThatIsOn() {
        touch(look = true, twoSwipes)
        assertEquals(0, next)
        assertTrue(looked > 0f)
    }
}
