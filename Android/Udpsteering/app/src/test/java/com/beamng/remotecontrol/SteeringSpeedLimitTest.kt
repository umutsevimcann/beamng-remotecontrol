package com.beamng.remotecontrol

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.input.SteeringSpeedLimit
import com.beamng.remotecontrol.settings.SettingsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SteeringSpeedLimitTest {
    private val limit = SteeringSpeedLimit()
    private var nanos = 5_000_000_000L

    /** Runs [seconds] at [hz] with the phone held at [target]; returns where the wheel ends. */
    private fun hold(target: Float, seconds: Float, toLock: Float, hz: Int = 100): Float {
        var out = 0f
        repeat((seconds * hz).toInt()) {
            nanos += 1_000_000_000L / hz
            out = limit.follow(target, nanos, toLock)
        }
        return out
    }

    @Test fun offChangesNothing() {
        for (v in listOf(0.3f, -1f, 1f, 0.01f)) assertEquals(v, limit.follow(v, nanos, 0f), 0f)
    }

    @Test fun reachesFullLockInTheSetTime() {
        limit.follow(0f, nanos, 1f)
        assertEquals(0.5f, hold(1f, 0.5f, 1f), 0.01f)
        assertEquals(1f, hold(1f, 0.52f, 1f), 0f)
    }

    @Test fun sameSpeedAtEverySensorRate() {
        for (hz in listOf(50, 100, 200)) {
            limit.reset()
            limit.follow(0f, nanos, 0.8f)
            assertEquals(-0.5f, hold(-1f, 0.4f, 0.8f, hz), 0.03f)
        }
    }

    @Test fun sameBothWaysAndBackToCentre() {
        limit.follow(1f, nanos, 0f)
        assertEquals(0f, hold(-1f, 1f, 1f), 0.01f)
        assertEquals(-1f, hold(-1f, 1.02f, 1f), 0f)
        assertEquals(0f, hold(0f, 1.02f, 1f), 0f)
    }

    @Test fun slowTiltIsNotDelayed() {
        limit.follow(0f, nanos, 1f)
        for (i in 1..100) {
            nanos += 10_000_000
            assertEquals(i * 0.005f, limit.follow(i * 0.005f, nanos, 1f), 1e-5f)
        }
    }

    @Test fun noJumpAfterAPauseOrWhenSwitchedOn() {
        limit.follow(0.6f, nanos, 0f)
        nanos += 10_000_000
        assertEquals(0.61f, limit.follow(1f, nanos, 1f), 1e-4f)
        nanos += 10_000_000_000
        assertEquals(0.71f, limit.follow(1f, nanos, 1f), 1e-4f)
        nanos -= 1_000_000_000
        assertEquals(0.71f, limit.follow(1f, nanos, 1f), 1e-4f)
    }

    @Test fun offUntilSwitchedOnAndKeptInRange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsManager.getInstance(context)
        settings.resetAll()
        assertFalse(settings.isSteeringSpeedLimited)
        settings.isSteeringSpeedLimited = true
        assertTrue(settings.isSteeringSpeedLimited)
        settings.fullLockSeconds = 50f
        assertEquals(3f, settings.fullLockSeconds, 0f)
        settings.fullLockSeconds = 0f
        assertEquals(0.3f, settings.fullLockSeconds, 0f)
        settings.resetAll()
        assertFalse(settings.isSteeringSpeedLimited)
    }
}
