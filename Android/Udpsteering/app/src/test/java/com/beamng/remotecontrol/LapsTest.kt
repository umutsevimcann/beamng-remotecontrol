package com.beamng.remotecontrol

import com.beamng.remotecontrol.protocol.BrakeHeat
import com.beamng.remotecontrol.protocol.BrakeState
import com.beamng.remotecontrol.protocol.CarPoint
import com.beamng.remotecontrol.protocol.LapInfo
import com.beamng.remotecontrol.protocol.LapNews
import com.beamng.remotecontrol.protocol.LapWatch
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.ui.dash.brakePlaces
import com.beamng.remotecontrol.ui.dash.brakeText
import com.beamng.remotecontrol.ui.drive.lapDifference
import com.beamng.remotecontrol.ui.drive.lapTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lap times and brakes. The messages are the ones tools/mod-tests/test_mod.py expects from the mod. */
class LapsTest {

    private fun laps(message: String): LapInfo = LapInfo.parse(message)!!.laps!!

    @Test fun theHelloAsksForLapsAndBrakes() {
        fun hello(car: Boolean, route: Int, laps: Boolean, brakes: Boolean) = String(ModProtocol.hello("Phone", 100, car, route, laps, brakes))
        assertEquals("RCP?|1|Phone|100|0|0|1", hello(false, 0, true, false))
        assertEquals("RCP?|1|Phone|100|1|0|0|1", hello(true, 0, false, true))
        assertEquals("RCP?|1|Phone|100|1|2|1|1", hello(true, 2, true, true))
        assertEquals("RCP?|1|Phone|100", hello(false, 0, false, false))
        assertEquals("RCP?|1|Phone", String(ModProtocol.hello("Phone")))
    }

    @Test fun aRace() {
        assertEquals(LapInfo(false, 1, 5, 31400, null, 31400, null, 0, 1, emptyList()), laps("RCPT|r|1|5|31400||31400||0|1|"))
        val third = laps("RCPT|r|3|5|30000|-420|205000|85000|2|1|90000,85000")
        assertEquals(LapInfo(false, 3, 5, 30000, -420, 205000, 85000, 2, 1, listOf(90000, 85000)), third)
        assertEquals(2, third.done)
        assertTrue(laps("RCPT|f|1|5|0||90000|90000|1|1|90000").finished)
        assertEquals(60, laps("RCPT|r|61|0|10||10|85000|2|21|" + List(40) { "90000" }.joinToString(",")).done)
        assertNull(LapInfo.parse("RCPT|off")!!.laps)
    }

    @Test fun nonsenseIsNoRace() {
        for (bad in listOf(
            "RCPT", "RCPT|", "RCPT|x|1|5|1||1||0|1|", "RCPT|r|1|5|1||1||0|1", "RCPT|r|-1|5|1||1||0|1|", "RCPT|r|1|5|nan||1||0|1|", "RCPT|r|1|5|1|x|1||0|1|",
            "RCPT|r|1|5|99999999999||1||0|1|", "RCPT|r|1|5|1||1||0|0|", "RCPT|r|1|5|1||1||0|1|1,,2", "RCPT|r|1|5|1||1||0|1|" + "1,".repeat(40) + "1", "RCPN|off",
        )) assertNull(bad, LapInfo.parse(bad))
        for (bad in listOf("RCPK", "RCPK|FL,n", "RCPK|FL,q,20", "RCPK|FL,n,x", "RCPK|FL,n,99999", "RCPK|FL,n,20;", "RCPK|" + "FL,n,20;".repeat(70) + "FL,n,20", "RCPT|off"))
            assertNull(bad, BrakeHeat.parse(bad))
    }

    @Test fun aFinishedLapIsNewsForFourSeconds() {
        val watch = LapWatch()
        assertNull(watch.update(laps("RCPT|r|1|5|89900||89900||0|1|"), 0))
        assertEquals("the first lap is no record", LapNews(1, 90000, null, false), watch.update(laps("RCPT|r|2|5|100||90100|90000|1|1|90000"), 100))
        assertFalse(watch.isRecord)
        assertNotNull(watch.update(laps("RCPT|r|2|5|3900||93900|90000|1|1|90000"), 4000))
        assertNull(watch.update(laps("RCPT|r|2|5|4100||94100|90000|1|1|90000"), 4200))
        assertEquals(LapNews(2, 89580, -420, true), watch.update(laps("RCPT|r|3|5|0||179580|89580|2|1|90000,89580"), 90000))
        assertTrue(watch.isRecord)
        watch.update(laps("RCPT|r|3|5|100||179680|89580|2|1|90000,89580"), 90100)
        assertFalse("said once", watch.isRecord)
        assertEquals(LapNews(3, 90920, 1340, false), watch.update(laps("RCPT|r|4|5|0||270500|89580|2|1|90000,89580,90920"), 180000))
    }

    @Test fun joiningOrStartingAgainIsNoNews() {
        val watch = LapWatch()
        val third = laps("RCPT|r|3|5|30000||205000|85000|2|1|90000,85000")
        assertNull(watch.update(third, 0))
        assertNull(watch.update(laps("RCPT|r|1|5|10||10||0|1|"), 100))
        assertNull(watch.update(null, 200))
        assertNull(watch.update(third, 300))
    }

    @Test fun timesAsTheyAreWritten() {
        assertEquals(listOf("0:00.0", "0:52.8", "1:00.0", "0:59.9"), listOf(0, 52849, 60000, 59999).map { lapTime(it, 1) })
        assertEquals(listOf("1:24.68", "7:08.31", "1:02:03.40", "0:05.01"), listOf(84680, 428310, 3723400, 5009).map { lapTime(it) })
        assertEquals(listOf("−0.42", "+0.61", "+1:02.34", "0.00", "+12.00"), listOf(-420, 610, 62340, 3, 12000).map(::lapDifference))
    }

    @Test fun brakesStandAtTheirWheels() {
        val hot = BrakeHeat.parse("RCPK|FR,h,412;FL,w,385;RR,m,1200;RL,-,15")!!
        assertEquals(listOf(BrakeState.HOT, BrakeState.WARM, BrakeState.MELTED, BrakeState.NONE), hot.map { it.state })
        val drawn = brakePlaces(hot, null, 1f)
        assertEquals(listOf("FL", "FR", "RR"), drawn.map { it.heat.wheel })
        assertTrue(drawn[0].x < 0 && drawn[0].y < 0 && drawn[2].x > 0 && drawn[2].y > 0)
        // The picture's wheels, in the order of the brakes: x to the right, y to the front, in metres.
        val own = brakePlaces(hot, listOf(CarPoint(0.8f, 1.3f), CarPoint(-0.8f, 1.3f), CarPoint(0.8f, -1.3f), CarPoint(-0.8f, -1.3f)), 8f)
        assertEquals(6.4f, own[0].x, 0.01f)
        assertEquals(-10.4f, own[0].y, 0.01f)
        assertTrue("another car's picture", brakePlaces(hot, listOf(CarPoint(0f, 0f)), 8f).isEmpty())
    }

    @Test fun twinTyresShareOneBar() {
        val truck = BrakeHeat.parse("RCPK|RL1,n,200;RL2,x,700")!!
        val one = brakePlaces(truck, listOf(CarPoint(-0.8f, 0f), CarPoint(-1.1f, 0f)), 8f).single()
        assertEquals(-8.8f, one.x, 0.01f)
        assertEquals(700, one.heat.celsius)
    }

    @Test fun degreesInTheChosenUnit() {
        val hot = BrakeHeat("FL", BrakeState.HOT, 400)
        assertEquals("400°", brakeText(hot, true, "Gone"))
        assertEquals("752°", brakeText(hot, false, "Gone"))
        assertEquals("Gone", brakeText(hot.copy(state = BrakeState.MELTED), true, "Gone"))
    }
}
