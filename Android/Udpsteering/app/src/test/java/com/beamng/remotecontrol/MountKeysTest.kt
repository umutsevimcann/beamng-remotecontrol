package com.beamng.remotecontrol

import com.beamng.remotecontrol.settings.DriveKey
import com.beamng.remotecontrol.settings.MountKey
import com.beamng.remotecontrol.settings.MountKeys
import com.beamng.remotecontrol.ui.drive.mountPlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class MountKeysTest {

    @Test fun everyKeyOfTheDriveScreenIsOffered() {
        assertEquals(DriveKey.entries.toSet(), MountKey.entries.mapNotNull { it.drive }.toSet())
        assertEquals(MountKey.entries.size, MountKey.entries.map { it.id }.toSet().size)
    }

    @Test fun writtenAndReadBack() {
        val keys = listOf(MountKey.HORN, null, MountKey.HANDBRAKE, MountKey.SHIFT_UP, MountKey.CAMERA, null)
        assertEquals("horn,,handbrake,shift_up,camera,", MountKeys.write(keys))
        assertEquals(keys, MountKeys.parse(MountKeys.write(keys)))
        assertEquals(List(6) { null }, MountKeys.parse(",,,,,"))
        for (bad in listOf(null, "", "horn", "a,b,c,d,e,f,g")) assertNull(MountKeys.parse(bad))
        assertEquals(listOf(MountKey.HORN, null, null, null, null, null), MountKeys.parse("horn,horn,rocket,,,"))
    }

    @Test fun aKeyStandsOnlyOnce() {
        val moved = MountKeys.put(MountKeys.DEFAULT, MountKeys.LEFT_MIDDLE, MountKey.HORN)
        assertEquals(listOf(null, MountKey.HORN, MountKey.HANDBRAKE, MountKey.SHIFT_UP, null, MountKey.SHIFT_DOWN), moved)
        val traded = MountKeys.put(MountKeys.DEFAULT, 0, MountKey.HANDBRAKE)
        assertEquals(listOf(MountKey.HANDBRAKE, null, MountKey.HORN), traded.take(3))
        assertEquals(null, MountKeys.put(MountKeys.DEFAULT, 0, null)[0])
        assertEquals(MountKeys.DEFAULT, MountKeys.put(MountKeys.DEFAULT, 0, MountKey.HORN))
    }

    @Test fun noKeyTouchesTheDialOrAnother() {
        for (keys in listOf(MountKeys.DEFAULT, MountKeys.put(MountKeys.DEFAULT, MountKeys.LEFT_MIDDLE, MountKey.FOG))) {
            val places = mountPlaces(keys)
            val used = places.at.filterIndexed { i, _ -> keys[i] != null }
            for ((i, a) in used.withIndex()) {
                assertTrue(hypot(a.first, a.second) > 91.7f / 2 + places.size / 2)
                for (b in used.drop(i + 1)) assertTrue(hypot(a.first - b.first, a.second - b.second) > places.size)
            }
        }
    }
}
