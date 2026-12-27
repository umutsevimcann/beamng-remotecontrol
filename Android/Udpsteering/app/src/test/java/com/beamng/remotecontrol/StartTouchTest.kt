package com.beamng.remotecontrol

import com.beamng.remotecontrol.protocol.ModProtocol.EngineState
import com.beamng.remotecontrol.ui.drive.EngineCommand
import com.beamng.remotecontrol.ui.drive.StartTouch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartTouchTest {

    @Test
    fun aTapStartsAnEngineThatIsNotRunning() {
        for (state in listOf(EngineState.OFF, EngineState.IGNITION, EngineState.STALLED)) {
            for (moving in listOf(false, true)) assertEquals(EngineCommand.START, StartTouch.tap(state, moving))
        }
    }

    @Test
    fun aTapStopsTheEngineOnlyWhileTheCarStands() {
        assertEquals(EngineCommand.STOP, StartTouch.tap(EngineState.RUNNING, moving = false))
        assertNull(StartTouch.tap(EngineState.RUNNING, moving = true))
        assertEquals(EngineCommand.STOP, StartTouch.hold(EngineState.RUNNING))
    }

    @Test
    fun aHoldSwitchesTheIgnition() {
        assertEquals(EngineCommand.IGNITION, StartTouch.hold(EngineState.OFF))
        assertEquals(EngineCommand.STOP, StartTouch.hold(EngineState.IGNITION))
        assertEquals(EngineCommand.STOP, StartTouch.hold(EngineState.STALLED))
    }

    @Test
    fun aTapLetsGoOfTheStarter() = assertEquals(EngineCommand.IGNITION, StartTouch.tap(EngineState.CRANKING, moving = false))

    @Test
    fun aBrokenOrMissingEngineIsLeftAlone() {
        for (state in listOf(EngineState.NONE, EngineState.BROKEN)) {
            assertNull(StartTouch.tap(state, moving = false))
            assertNull(StartTouch.hold(state))
        }
    }

    @Test
    fun anUnknownSpeedCountsAsMoving() {
        assertEquals(false, StartTouch.isMoving(connected = true, speedMs = 0.2f))
        assertEquals(true, StartTouch.isMoving(connected = true, speedMs = 8f))
        assertEquals(true, StartTouch.isMoving(connected = true, speedMs = -8f))
        assertEquals(true, StartTouch.isMoving(connected = false, speedMs = 0f))
        assertEquals(true, StartTouch.isMoving(connected = true, speedMs = Float.NaN))
    }
}
