package com.beamng.remotecontrol

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.dash.DashState
import com.beamng.remotecontrol.ui.dash.NO_VALUE
import com.beamng.remotecontrol.ui.dash.Reading
import com.beamng.remotecontrol.ui.dash.RpmScale
import com.beamng.remotecontrol.ui.dash.decimal
import com.beamng.remotecontrol.ui.dash.eachThousand
import com.beamng.remotecontrol.ui.dash.fieldPoint
import com.beamng.remotecontrol.ui.dash.fieldScale
import com.beamng.remotecontrol.ui.dash.plainDigits
import com.beamng.remotecontrol.ui.dash.safeRpm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashKitTest {

    private fun reading(timer: Boolean = false, telemetry: TelemetryUiState.() -> Unit): Reading {
        val state = DashState(TelemetryUiState().apply(telemetry), metricUnits = true, perfTimerEnabled = timer, rpmScale = RpmScale(8000f, 6500f))
        return Reading(state, mutableFloatStateOf(state.safeRpm()), mutableFloatStateOf(0f), mutableStateOf(true))
    }

    @Test
    fun garbageNeverReachesADash() {
        for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 1e30f, -1e30f)) {
            val v = reading(timer = true) {
                connected = true
                speedMs = bad; rpm = bad; fuel = bad; engTemp = bad; turbo = bad
                throttleEcho = bad; brakeEcho = bad; driftDeg = bad; driftMaxDeg = bad; timerLiveSec = bad
            }
            assertTrue(v.speed in 0f..999f)
            assertTrue(v.rpm in 0f..99_999f)
            for (fraction in listOf(v.rpmFraction, v.fuel, v.tempFraction, v.turboFraction, v.throttle, v.brake)) assertTrue(fraction in 0f..1f)
            assertTrue(v.temp in -50f..300f)
            assertTrue((v.driftSigned ?: 0f) in -180f..180f)
            assertTrue((v.driftBest ?: 0f) in 0f..180f)
            assertTrue((v.timerNow ?: 0f) in 0f..999f)
        }
    }

    @Test
    fun valuesNeverSentShowNoNumber() {
        val v = reading { }
        assertEquals(NO_VALUE, v.tempText)
        assertEquals(NO_VALUE, v.driftText)
        assertFalse("no data is not an empty tank", v.lowFuel)
        assertNull(v.timer)
        assertEquals("0°", reading { hasMotion = true }.driftText)
        assertEquals("18°", reading { driftDeg = -18.2f }.driftText)
    }

    @Test
    fun decimalsKeepTheirSignAndZeros() {
        assertEquals("7,42", decimal(7.42f, 2, ','))
        assertEquals("6.90", decimal(6.9f, 2, '.'))
        assertEquals("10.05", decimal(10.05f, 2, '.'))
        assertEquals("-0.5", decimal(-0.5f, 1, '.'))
        assertEquals("0.0", decimal(-0.04f, 1, '.'))
        assertEquals("best 6.90", plainDigits("best ٦٫٩٠"))
    }

    @Test
    fun longRevScalesPrintEveryOtherThousand() {
        fun thousands(max: Float) = buildList { RpmScale(max, max * 0.81f).eachThousand { k, _ -> add(k) } }
        assertEquals((0..8).toList(), thousands(8000f))
        assertEquals((0..9).toList(), thousands(9500f))
        assertEquals((0..24 step 2).toList(), thousands(25000f))
    }

    @Test
    fun fieldIsFittedAndCentred() {
        assertEquals(3f, fieldScale(Size(1000f, 300f)), 0f)
        assertEquals(Offset(290f, 0f), fieldPoint(Size(1000f, 300f), 0f, 0f))
        assertEquals(2f, fieldScale(Size(280f, 400f)), 0f)
        assertEquals(Offset(280f, 300f), fieldPoint(Size(280f, 400f), 140f, 100f))
    }
}
