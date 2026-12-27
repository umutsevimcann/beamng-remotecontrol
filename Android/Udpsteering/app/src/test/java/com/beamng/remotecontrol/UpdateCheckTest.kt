package com.beamng.remotecontrol

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.network.UpdateCheck
import com.beamng.remotecontrol.settings.SettingsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class UpdateCheckTest {

    private val tag = "https://github.com/umutsevimcann/beamng-remotecontrol/releases/tag/"

    @Test fun onlyAReleaseOfThisAppCounts() {
        assertEquals("3.0.10", UpdateCheck.versionIn(tag + "v3.0.10"))
        for (other in listOf(
            null, "", tag, tag + "v3.0", tag + "v3.0.10-beta", tag + "v3.0.10/../x", tag + "v99999.0.0",
            "https://github.com/umutsevimcann/beamng-remotecontrol/releases", "https://github.com/login",
            "http://github.com/umutsevimcann/beamng-remotecontrol/releases/tag/v9.0.0",
            "https://example.com/umutsevimcann/beamng-remotecontrol/releases/tag/v9.0.0",
        )) assertNull("$other", UpdateCheck.versionIn(other))
    }

    @Test fun versionsAreComparedAsNumbers() {
        assertTrue(UpdateCheck.isNewer("3.0.10", "3.0.9"))
        assertTrue(UpdateCheck.isNewer("4.0.0", "3.9.9"))
        assertFalse(UpdateCheck.isNewer("3.0.9", "3.0.10"))
        assertFalse(UpdateCheck.isNewer("3.0.10", "3.0.10"))
        assertFalse(UpdateCheck.isNewer("3.0.10", "3.0.10-debug"))
        assertFalse(UpdateCheck.isNewer("", "3.0.9"))
        assertFalse(UpdateCheck.isNewer("3.0.10", ""))
    }

    @Test fun askedOnceADay() {
        val hour = 3_600_000L
        val now = 1_000_000 * hour
        assertTrue(UpdateCheck.isDue(0, now))
        assertFalse(UpdateCheck.isDue(now - 23 * hour, now))
        assertTrue(UpdateCheck.isDue(now - 24 * hour, now))
        assertTrue("the clock was set back", UpdateCheck.isDue(now + hour, now))
    }

    @Test fun announcedUntilHiddenOrSwitchedOff() {
        val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
        settings.resetAll()
        assertNull(UpdateCheck.announced(settings, "3.0.9"))
        settings.latestVersion = "3.0.10"
        assertEquals("3.0.10", UpdateCheck.announced(settings, "3.0.9"))
        assertNull("already installed", UpdateCheck.announced(settings, "3.0.10"))
        settings.hiddenVersion = "3.0.10"
        assertNull(UpdateCheck.announced(settings, "3.0.9"))
        settings.latestVersion = "3.0.11"
        assertEquals("3.0.11", UpdateCheck.announced(settings, "3.0.9"))
        settings.isUpdateNotice = false
        assertNull(UpdateCheck.announced(settings, "3.0.9"))
        assertEquals("the settings page still says so", "3.0.11", UpdateCheck.known(settings, "3.0.9"))
        settings.resetAll()
    }
}
