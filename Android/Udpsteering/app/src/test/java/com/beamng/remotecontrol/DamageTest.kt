package com.beamng.remotecontrol

import com.beamng.remotecontrol.protocol.CarPlace
import com.beamng.remotecontrol.protocol.DamageKind
import com.beamng.remotecontrol.protocol.DamageReport
import com.beamng.remotecontrol.protocol.DamageRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DamageTest {
    private fun rows(message: String) = DamageReport.parse(message)!!.rows

    @Test fun aWholeCarHasNoRows() {
        assertTrue(rows("RCPD|000000|FL0,FR0,RL0,RR0|").isEmpty())
        assertTrue(rows("RCPD|000000||").isEmpty())
    }

    @Test fun oneWheelIsNamedAndSeveralAreCounted() {
        assertEquals(listOf(DamageRow(DamageKind.TIRE, 1, CarPlace.FRONT_LEFT)), rows("RCPD|000000|FL1,FR0,RL0,RR0|"))
        assertEquals(listOf(DamageRow(DamageKind.TIRE, 4)), rows("RCPD|000000|FL1,FR1,RL1,RR1|"))
        // A truck's wheels have names of their own.
        assertEquals(listOf(DamageRow(DamageKind.WHEEL_OFF, 1)), rows("RCPD|000000|FL0,RL12|"))
        assertEquals(
            listOf(DamageRow(DamageKind.TIRE, 1, CarPlace.REAR_RIGHT), DamageRow(DamageKind.BRAKE_HOT, 1, CarPlace.REAR_RIGHT)),
            rows("RCPD|000000|RR9|"),
        )
    }

    @Test fun neighbouringZonesShareALine() {
        assertEquals(
            listOf(DamageRow(DamageKind.BODY_HEAVY, 1, CarPlace.FRONT), DamageRow(DamageKind.BODY, 1, CarPlace.REAR_LEFT)), rows("RCPD|960010||"),
        )
        assertEquals(listOf(DamageRow(DamageKind.BODY)), rows("RCPD|100001||"))
        assertEquals(listOf(DamageRow(DamageKind.BODY, 1, CarPlace.LEFT)), rows("RCPD|102010||"))
    }

    @Test fun theWorstComesFirst() {
        val kinds = rows("RCPD|900100|FL1,FR8|exhaust,hot,radiator,locked").map { it.kind }
        assertEquals(kinds.sorted(), kinds)
        assertEquals(DamageKind.TIRE, kinds.first())
        assertEquals(kinds.sortedByDescending { it.heavy }, kinds)
    }

    @Test fun wordsOfANewerModAreLeftOut() = assertEquals(listOf(DamageRow(DamageKind.TANK)), rows("RCPD|000000||tank,flux"))

    @Test fun garbageIsRefused() {
        for (bad in listOf("", "RCPD", "RCPD|00000||", "RCPD|00x000||", "RCPD|000000|FLg|", "RCPD|000000|FL0,|", "RCPD|000000||a|b", "RCPV|000000||",
            "RCPD|000000|" + List(13) { "FL0" }.joinToString(",") + "|")) assertNull(bad, DamageReport.parse(bad))
        assertNotNull(DamageReport.parse("RCPD|999999|f|"))
    }
}
