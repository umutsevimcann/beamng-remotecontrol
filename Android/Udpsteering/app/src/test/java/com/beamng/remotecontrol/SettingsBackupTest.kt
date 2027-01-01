package com.beamng.remotecontrol

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.settings.MountKey
import com.beamng.remotecontrol.settings.MountKeys
import com.beamng.remotecontrol.settings.SettingsBackup
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.drive.WheelStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SettingsBackupTest {

    private val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())

    @After fun clean() = settings.resetAll()

    /** A new setting has to be put on one of the two lists. */
    @Test fun everyKeyIsEitherSavedOrLeftOut() {
        val all = SettingsManager::class.java.declaredFields
            .filter { it.name.startsWith("KEY_") }.map { it.isAccessible = true; it.get(null) as String }.toSet()
        assertTrue(all.size > 60)
        assertEquals(all, SettingsBackup.keys + SettingsBackup.LEFT_OUT)
        assertTrue((SettingsBackup.keys intersect SettingsBackup.LEFT_OUT).isEmpty())
    }

    @Test fun whatWasSavedComesBack() {
        settings.lastIP = "192.168.1.10"
        settings.lastPcName = "MY-PC"
        settings.steeringLockDeg = 95.5f
        settings.wheelStyle = WheelStyle.YOKE
        settings.wheelSizePercent = 80
        settings.modShowHorn = false
        settings.mountKeys = MountKeys.put(MountKeys.DEFAULT, 1, MountKey.FOG)
        val file = settings.backup()
        assertFalse("the computer stays out of the file", "192.168" in file || "MY-PC" in file)

        settings.resetAll()
        settings.lastIP = "10.0.0.5"
        settings.isColorBlind = true
        assertTrue(settings.restore(file))
        assertEquals(95.5f, settings.steeringLockDeg, 0f)
        assertEquals(WheelStyle.YOKE, settings.wheelStyle)
        assertEquals(80, settings.wheelSizePercent)
        assertEquals(MountKey.FOG, settings.mountKeys[1])
        assertFalse(settings.modShowHorn)
        assertFalse("not in the file, so back to its default", settings.isColorBlind)
        assertEquals("this phone keeps its computer", "10.0.0.5", settings.lastIP)
    }

    @Test fun otherFilesChangeNothing() {
        settings.steeringLockDeg = 100f
        for (bad in listOf("", "hello", "[]", "{}", """{"settings": {"steering_lock_deg": 50}}""", """{"file": "beamng-remote-settings"}"""))
            assertFalse(bad, settings.restore(bad))
        assertEquals(100f, settings.steeringLockDeg, 0f)
    }

    @Test fun wrongTypesAndNumbersCannotBreakTheApp() {
        val file = """{"file": "beamng-remote-settings", "settings": {
            "steering_lock_deg": 100000, "dead_zone": "x", "control_type": 77, "theme_mode": true, "mirrored_layout": 1,
            "wheel_style": "no such wheel", "game_key_order": "a,b,,c", "last_ip": "6.6.6.6", "unknown": 5}}"""
        assertTrue(settings.restore(file))
        assertEquals(120f, settings.steeringLockDeg, 0f)
        assertEquals(3f, settings.deadZone, 0f)
        assertTrue(settings.controlType in 0..2)
        assertFalse(settings.isMirrored)
        settings.themeMode
        assertEquals(SettingsManager.DEFAULT_GAME_KEY_ORDER.toSet(), settings.gameKeyOrder.toSet())
        assertTrue(settings.wheelStyle in WheelStyle.entries)
        assertEquals("", settings.lastIP)
    }
}
