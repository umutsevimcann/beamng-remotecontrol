package com.beamng.remotecontrol

import com.beamng.remotecontrol.protocol.CarLive
import com.beamng.remotecontrol.protocol.CarPictureInfo
import com.beamng.remotecontrol.protocol.CarPictureLoader
import com.beamng.remotecontrol.protocol.ModProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The picture of the car from above, format in BeamNG-Mod/lua/ge/extensions/remotecontrolpro/main.lua. */
class CarPictureTest {

    private val requests = mutableListOf<String>()
    private val loader = CarPictureLoader { requests += String(it) }

    private fun offer(id: Long, bytes: Int) = CarPictureInfo.parse("RCPI|$id|$bytes|420|-70,130;70,130|0,-60,200,ffffff,1")!!

    private fun piece(id: Long, index: Int, picture: ByteArray): ByteArray {
        val part = picture.copyOfRange(index * 1024, minOf(picture.size, (index + 1) * 1024))
        return ByteBuffer.allocate(10 + part.size).order(ByteOrder.LITTLE_ENDIAN)
            .put("RCPB".toByteArray()).putInt(id.toInt()).putShort(index.toShort()).put(part).array()
    }

    private fun CarPictureLoader.give(packet: ByteArray, now: Long = 0) = onPiece(packet, packet.size, now)

    @Test
    fun hello_asksForTheCarOnlyWhenItIsShown() {
        assertEquals("RCP?|1|Phone|100|1", String(ModProtocol.hello("Phone", 100, wantsCar = true)))
        assertEquals("RCP?|1|Phone|100", String(ModProtocol.hello("Phone", 100, wantsCar = false)))
    }

    @Test
    fun info_isParsedInMetres() {
        val info = CarPictureInfo.parse("RCPI|4000000000|95000|480|-75,130;75,130|0,-60,210,fff0dc,1;3,10,-220,ff1000,0")!!
        assertEquals(4000000000L, info.id)
        assertEquals(93, info.pieces)
        assertEquals(4.8f, info.sideM, 1e-4f)
        assertEquals(-0.75f, info.wheels[0].x, 1e-4f)
        assertEquals(3, info.lamps[1].value)
        assertEquals(-2.2f, info.lamps[1].at.y, 1e-4f)
        assertEquals(0xFF1000, info.lamps[1].rgb)
        assertTrue(info.lamps[0].beam)
        assertFalse(info.lamps[1].beam)
        assertEquals(0, CarPictureInfo.parse("RCPI|1|10|420||")!!.lamps.size) // a car without lamps or wheels
    }

    @Test
    fun info_refusesWhatNoModSends() {
        for (bad in listOf(
            "RCPI|0", "RCPI|1|0|420||", "RCPI|1|-5|420||", "RCPI|1|999999999|420||", "RCPI|1|10|NaN||",
            "RCPI|1|10|0||", "RCPI|1|10|99999999||", "RCPI|-1|10|420||", "RCPI|x|10|420||", "RCPI|1|10|420|", "",
        )) assertNull(bad, CarPictureInfo.parse(bad))
        val info = CarPictureInfo.parse("RCPI|1|10|420|1;1,x;9999999,0;5,5|-1,0,0,ffffff,0;0,0,0,zz,0;0,0,0,-fffff,0;1,2")!!
        assertEquals(1, info.wheels.size)
        assertEquals(0, info.lamps.size)
    }

    @Test
    fun live_levelsAndLooseGround() {
        val live = CarLive.parse("RCPL|7|0905|09aj")!!
        assertArrayEquals(floatArrayOf(0f, 1f, 0f, 5 / 9f), live.lamps, 1e-4f)
        assertArrayEquals(floatArrayOf(0f, 1f, 0f, 1f), live.smoke, 1e-4f)
        assertArrayEquals(booleanArrayOf(false, false, true, true), live.loose)
        assertEquals(1f, CarLive.parse("RCPL|7|~|")!!.lamps[0], 0f) // junk stays in range
        for (bad in listOf("RCPL|7|1", "RCPL|x|1|1", "RCPL|7|" + "9".repeat(65) + "|")) assertNull(bad, CarLive.parse(bad))
    }

    @Test
    fun loader_putsThePictureTogetherWhateverTheOrder() {
        val picture = ByteArray(40 * 1024 + 17) { (it * 31).toByte() }
        loader.onInfo(offer(9, picture.size), 0)
        assertEquals(listOf("RCPG|9|0|32"), requests)
        for (i in 31 downTo 0) assertNull(loader.give(piece(9, i, picture)))
        assertEquals("RCPG|9|32|9", requests.last()) // the next lot at once, without waiting
        for (i in 32 until 40) assertNull(loader.give(piece(9, i, picture)))
        val done = loader.give(piece(9, 40, picture))
        assertArrayEquals(picture, done!!.second)
        assertEquals("RCPG|9|-1|0", requests.last())
    }

    @Test
    fun loader_asksAgainForALostPiece() {
        val picture = ByteArray(3000) { it.toByte() }
        loader.onInfo(offer(9, picture.size), 0)
        loader.give(piece(9, 0, picture))
        loader.give(piece(9, 2, picture))
        loader.tick(100)
        assertEquals(1, requests.size)
        loader.tick(200)
        assertEquals("RCPG|9|1|2", requests.last())
        assertNotNull(loader.give(piece(9, 1, picture)))
        loader.tick(9999)
        assertEquals("RCPG|9|-1|0", requests.last())
    }

    @Test
    fun loader_ignoresPiecesThatDoNotFit() {
        val picture = ByteArray(3000) { it.toByte() }
        assertNull(loader.give(piece(9, 0, picture))) // nothing asked for
        loader.onInfo(offer(9, picture.size), 0)
        assertNull(loader.give(piece(8, 0, picture))) // another picture
        assertNull(loader.give(piece(9, 0, picture).copyOf(500))) // cut short
        assertNull(loader.give(piece(9, 0, picture).also { it[8] = -1; it[9] = -1 })) // piece 65535
        assertNull(loader.give("RCPB".toByteArray()))
        for (i in 0..1) assertNull(loader.give(piece(9, i, picture)))
        assertNull(loader.give(piece(9, 1, picture))) // twice
        assertArrayEquals(picture, loader.give(piece(9, 2, picture))!!.second)
    }

    @Test
    fun loader_aNewerPictureReplacesTheOneOnItsWay_andNoneForgetsIt() {
        val picture = ByteArray(1500) { it.toByte() }
        loader.onInfo(offer(1, 3000), 0)
        loader.onInfo(offer(2, picture.size), 0)
        loader.give(piece(2, 0, picture))
        assertNotNull(loader.give(piece(2, 1, picture)))
        loader.onInfo(offer(2, picture.size), 500) // the mod missed that it arrived
        assertEquals("RCPG|2|-1|0", requests.last())
        loader.onNone()
        loader.onInfo(offer(2, picture.size), 1000)
        assertEquals("RCPG|2|0|2", requests.last())
    }

    /** Linear light from the game: its orange came out red on the phone. */
    @Test fun theColoursAreTheGames() {
        assertEquals(0xFFC25A47.toInt(), com.beamng.remotecontrol.ui.dash.CarView.shown(0xFF891A10.toInt()))
        assertEquals(0, com.beamng.remotecontrol.ui.dash.CarView.shown(0))
        assertEquals(-1, com.beamng.remotecontrol.ui.dash.CarView.shown(-1))
    }
}
