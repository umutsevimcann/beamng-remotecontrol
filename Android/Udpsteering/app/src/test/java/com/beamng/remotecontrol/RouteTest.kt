package com.beamng.remotecontrol

import com.beamng.remotecontrol.protocol.CarPlaceOnMap
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.protocol.RoadShape
import com.beamng.remotecontrol.protocol.RouteInfo
import com.beamng.remotecontrol.protocol.RouteTalk
import com.beamng.remotecontrol.protocol.Say
import com.beamng.remotecontrol.protocol.Turn
import com.beamng.remotecontrol.protocol.TurnAlert
import com.beamng.remotecontrol.ui.drive.distance
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The messages are the ones tools/mod-tests/test_mod.py expects from the mod. */
class RouteTest {

    @Test fun theHelloAsksForTheRoute() {
        fun hello(car: Boolean, route: Int) = String(ModProtocol.hello("Phone", 100, car, route))
        assertEquals("RCP?|1|Phone|100", hello(false, ModProtocol.ROUTE_OFF))
        assertEquals("RCP?|1|Phone|100|1", hello(true, ModProtocol.ROUTE_OFF))
        assertEquals("RCP?|1|Phone|100|0|1", hello(false, ModProtocol.ROUTE_TURNS))
        assertEquals("RCP?|1|Phone|100|1|2", hello(true, ModProtocol.ROUTE_ROAD))
    }

    @Test fun turns() {
        assertEquals(RouteInfo(1000, Turn.RIGHT, 200, Turn.LEFT, 300), RouteInfo.parse("RCPN|1000|90|200|-90|300|0")!!.route)
        assertEquals(RouteInfo(400), RouteInfo.parse("RCPN|400|0|0|0|0|0")!!.route)
        assertTrue(RouteInfo.parse("RCPN|400|0|0|0|0|1")!!.route!!.wrongWay)
        assertTrue(RouteInfo.parse("RCPN|arrived")!!.route!!.arrived)
        assertNull(RouteInfo.parse("RCPN|off")!!.route)
        assertEquals(listOf(Turn.SLIGHT_LEFT, Turn.SLIGHT_RIGHT, Turn.LEFT, Turn.RIGHT, Turn.BACK, Turn.BACK), listOf(-30, 45, -46, 150, 151, -180).map(Turn::of))
    }

    @Test fun nonsenseIsNoRoute() {
        for (bad in listOf("RCPN", "RCPN|", "RCPN|x", "RCPN|1|2|3|4|5", "RCPN|-1|0|0|0|0|0", "RCPN|nan|0|0|0|0|0", "RCPN|9|999|0|0|0|0", "RCPN|99999999|0|0|0|0|0", "RCPV|1"))
            assertNull(bad, RouteInfo.parse(bad))
        for (bad in listOf("RCPR|0|0|0,0|", "RCPR|0|0|0,0;1|", "RCPR|0|0|0,0;x,1|", "RCPR|0|0|0,0;1,1", "RCPR|999999999|0|0,0;1,1|", "RCPR|0|0|0,0;1,1|2,2", "RCPR|0|0|" + "1,1;".repeat(500) + "1,1|"))
            assertNull(bad, RoadShape.parse(bad))
        for (bad in listOf("RCPM|0|0|0|0", "RCPM|NaN|0|0|1", "RCPM|0|Infinity|0|1", "RCPM|0|0|1", "RCPM|1e30|0|0|1"))
            assertNull(bad, CarPlaceOnMap.parse(bad))
    }

    @Test fun theRoadAhead() {
        val road = RoadShape.parse("RCPR|-122|-188|0,0;0,2000;1000,2005|0,2000;0,4000/1000,2000;2000,2000")!!
        assertArrayEquals(floatArrayOf(-122f, -188f, -122f, 12f, -22f, 12.5f), road.way, 0.001f)
        assertEquals(2, road.sides.size)
        assertTrue(RoadShape.parse("RCPR|0|0|0,0;1,1|")!!.sides.isEmpty())
        assertNotNull(CarPlaceOnMap.parse("RCPM|-122.01|-188.01|-0.000|1.000"))
    }

    @Test fun aTurnIsNearEarlierAtSpeed() {
        val at = { metres: Int -> RouteInfo(900, Turn.LEFT, metres) }
        assertFalse(at(60).isNear(5f))
        assertTrue(at(50).isNear(5f))
        assertTrue(at(110).isNear(28f))
        assertFalse(at(110).isNear(Float.NaN))
        assertFalse(RouteInfo(40).isNear(5f))
    }

    @Test fun everyTurnIsToldOnce() {
        val alert = TurnAlert()
        fun at(metres: Int, wrong: Boolean = false) = alert.update(RouteInfo(900, Turn.LEFT, metres, wrongWay = wrong), 5f)
        assertEquals(listOf(false, true, false, false), listOf(at(80), at(48), at(20), at(2)))
        assertEquals("the next one, and it is near at once", listOf(true, false), listOf(at(45), at(40)))
        assertEquals("standing before it", false, at(41))
        assertEquals(listOf(false, true), listOf(at(500), at(30)))
        alert.update(null, 5f)
        assertEquals("not while going the wrong way", listOf(false, true), listOf(at(40, wrong = true), at(40)))
    }

    private val talk = RouteTalk()
    private var clock = 0L
    private fun hear(route: RouteInfo?, speed: Float = 20f): Say? {
        clock += 500
        return talk.update(route, speed, clock)
    }
    private fun left(metres: Int, total: Int = 2000, then: Turn? = null, thenIn: Int = 0) = RouteInfo(total, Turn.LEFT, metres, then, thenIn)

    @Test fun everyTurnIsSaidTwice() {
        assertEquals(Say.Target(2000), hear(left(900)))
        assertEquals(listOf(null, Say.Ahead(Turn.LEFT, 195), null, null, Say.Now(Turn.LEFT), null, null), listOf(900, 195, 190, 100, 78, 60, 3).map { hear(left(it)) })
        assertEquals("the next turn", listOf(null, Say.Ahead(Turn.LEFT, 180)), listOf(400, 180).map { hear(left(it)) })
    }

    @Test fun noLongSentenceRightBeforeTheShortOne() {
        hear(left(900))
        hear(left(5))
        assertEquals(listOf(null, null, Say.Now(Turn.LEFT)), listOf(130, 100, 79).map { hear(left(it)) })
        assertEquals("standing", null, hear(left(60), 0f))
    }

    @Test fun fastCarsHearItEarlier() {
        hear(left(2000), 60f)
        assertEquals(listOf(null, Say.Ahead(Turn.LEFT, 590), Say.Now(Turn.LEFT)), listOf(700, 590, 235).map { hear(left(it), 60f) })
        for (odd in listOf(Float.NaN, Float.POSITIVE_INFINITY, -1e9f)) hear(left(100), odd)
    }

    @Test fun twoTurnsInOneSentence() {
        assertEquals(Say.Now(Turn.LEFT, Turn.RIGHT), hear(left(40, then = Turn.RIGHT, thenIn = 90)))
        hear(null)
        assertEquals("too far behind it", Say.Now(Turn.LEFT), hear(left(40, then = Turn.RIGHT, thenIn = 140)))
        hear(null)
        assertEquals("nobody turns round right after a turn", Say.Now(Turn.LEFT), hear(left(40, then = Turn.BACK, thenIn = 60)))
    }

    @Test fun aRouteSeenAgainIsNotAnnounced() {
        assertEquals(Say.Target(2000), hear(RouteInfo(2000)))
        hear(null)
        assertNull(hear(RouteInfo(1990)))
        hear(null)
        assertEquals(Say.Target(700), hear(RouteInfo(700)))
    }

    @Test fun wrongWayAndArrival() {
        fun wrong(yes: Boolean) = hear(RouteInfo(500, wrongWay = yes))
        hear(RouteInfo(500))
        assertEquals(listOf(Say.WrongWay, null, null, null), listOf(true, true, false, true).map { wrong(it) })
        clock += 10_000
        assertEquals("still wrong", Say.WrongWay, wrong(true))
        val there = RouteInfo(0, arrived = true)
        assertEquals(listOf(Say.Arrived, null), listOf(hear(there), hear(there)))
        hear(null)
        assertNull("after a look at the settings", hear(there))
    }

    @Test fun distancesAsWritten() {
        fun metric(m: Int) = distance(m, true)
        assertEquals("200" to R.string.unit_m, metric(203))
        assertEquals("10" to R.string.unit_m, metric(0))
        assertEquals("990" to R.string.unit_m, metric(994))
        assertEquals("1.0" to R.string.unit_km, metric(995))
        assertEquals("1.8" to R.string.unit_km, metric(1812))
        assertEquals("650" to R.string.unit_ft, distance(200, false))
        assertEquals("1.1" to R.string.unit_mi, distance(1812, false))
    }
}
