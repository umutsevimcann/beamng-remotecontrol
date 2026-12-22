package com.beamng.remotecontrol.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A point on the car in metres from the middle of its picture: [x] to the right, [y] to the front. */
data class CarPoint(val x: Float, val y: Float)

/** A lamp of the car: [value] is the place of its brightness in [CarLive.lamps], [beam] a headlight. */
data class CarLamp(val value: Int, val at: CarPoint, val rgb: Int, val beam: Boolean)

/**
 * "RCPI|<id>|<bytes>|<cm>|<wheels>|<lamps>" (mod 2.6): the mod has a picture of the car from
 * above, a square with sides of [sideM] metres. Its header in main.lua describes the format.
 */
class CarPictureInfo(val id: Long, val bytes: Int, val sideM: Float, val wheels: List<CarPoint>, val lamps: List<CarLamp>) {
    val pieces: Int get() = (bytes + PIECE - 1) / PIECE

    companion object {
        const val PIECE = 1024
        const val MAX_BYTES = 600 * 1024
        private const val MAX_ITEMS = 64
        private const val MAX_CM = 5000

        fun parse(message: String): CarPictureInfo? {
            val f = message.trim().split('|')
            if (f.size != 6 || f[0] != "RCPI") return null
            val id = f[1].toLongOrNull()?.takeIf { it in 1..0xFFFFFFFFL } ?: return null
            val bytes = f[2].toIntOrNull()?.takeIf { it in 1..MAX_BYTES } ?: return null
            val side = f[3].toIntOrNull()?.takeIf { it in 30..6000 } ?: return null
            val wheels = items(f[4]) { p -> if (p.size == 2) point(p[0], p[1]) else null }
            val lamps = items(f[5]) { p ->
                val value = p[0].toIntOrNull()?.takeIf { it in 0 until MAX_ITEMS }
                val at = if (p.size == 5) point(p[1], p[2]) else null
                val rgb = p.getOrNull(3)?.takeIf { it.length == 6 }?.toIntOrNull(16)?.takeIf { it >= 0 }
                if (value == null || at == null || rgb == null) null else CarLamp(value, at, rgb, p[4] == "1")
            }
            return CarPictureInfo(id, bytes, side / 100f, wheels, lamps)
        }

        private fun point(x: String, y: String): CarPoint? {
            val px = x.toIntOrNull()?.takeIf { it in -MAX_CM..MAX_CM } ?: return null
            val py = y.toIntOrNull()?.takeIf { it in -MAX_CM..MAX_CM } ?: return null
            return CarPoint(px / 100f, py / 100f)
        }

        private fun <T : Any> items(text: String, parse: (List<String>) -> T?): List<T> =
            if (text.isEmpty()) emptyList() else text.split(';').take(MAX_ITEMS).mapNotNull { parse(it.split(',')) }
    }
}

/**
 * "RCPL|<id>|<values>|<wheels>" (mod 2.6, up to 30 Hz): how bright each lamp is and how much
 * each tyre smokes, 0..1. [loose]: that wheel is on earth, sand or the like and throws up dust.
 */
class CarLive(val id: Long, val lamps: FloatArray, val smoke: FloatArray, val loose: BooleanArray) {
    companion object {
        private const val MAX_ITEMS = 64

        fun parse(message: String): CarLive? {
            val f = message.trim().split('|')
            if (f.size != 4 || f[0] != "RCPL" || f[2].length > MAX_ITEMS || f[3].length > MAX_ITEMS) return null
            val id = f[1].toLongOrNull() ?: return null
            return CarLive(
                id,
                FloatArray(f[2].length) { level(f[2][it], '0') },
                FloatArray(f[3].length) { val c = f[3][it]; if (c in 'a'..'j') level(c, 'a') else level(c, '0') },
                BooleanArray(f[3].length) { f[3][it] in 'a'..'j' },
            )
        }

        private fun level(c: Char, zero: Char): Float = ((c - zero) / 9f).coerceIn(0f, 1f)
    }
}

/**
 * Fetches the picture from the mod piece by piece. UDP loses packets, so the phone asks for
 * what it misses and nothing is sent twice for no reason. No I/O here: [send] gets the
 * requests, the caller passes in what arrives. Used from the receiver coroutine only.
 */
class CarPictureLoader(private val send: (ByteArray) -> Unit) {
    private var info: CarPictureInfo? = null
    private var data = ByteArray(0)
    private var have = BooleanArray(0)
    private var missing = 0
    private var askedAtMs = 0L
    private var expected = 0
    private var doneId = 0L

    /** The mod offers a picture (again). */
    fun onInfo(offer: CarPictureInfo, nowMs: Long) {
        if (offer.id == doneId) {
            // It did not hear that this one has arrived.
            tellDone(offer.id)
            return
        }
        if (offer.id == info?.id) return
        info = offer
        data = ByteArray(offer.bytes)
        have = BooleanArray(offer.pieces)
        missing = offer.pieces
        ask(nowMs)
    }

    /** The mod has no picture of the car. */
    fun onNone() {
        info = null
        doneId = 0L
    }

    /** A "RCPB" packet. Returns the finished picture with the last piece. */
    fun onPiece(packet: ByteArray, length: Int, nowMs: Long): Pair<CarPictureInfo, ByteArray>? {
        val wanted = info ?: return null
        if (length <= HEADER) return null
        val header = ByteBuffer.wrap(packet, 4, 6).order(ByteOrder.LITTLE_ENDIAN)
        if (header.int.toLong() and 0xFFFFFFFFL != wanted.id) return null
        val index = header.short.toInt() and 0xFFFF
        if (index >= have.size || have[index]) return null
        val from = index * CarPictureInfo.PIECE
        val size = minOf(CarPictureInfo.PIECE, wanted.bytes - from)
        if (length - HEADER != size) return null
        System.arraycopy(packet, HEADER, data, from, size)
        have[index] = true
        missing--
        if (missing > 0) {
            if (--expected <= 0) ask(nowMs)
            return null
        }
        info = null
        doneId = wanted.id
        tellDone(wanted.id)
        return wanted to data
    }

    /** Called with every packet and on silence: asks again for what got lost. */
    fun tick(nowMs: Long) {
        if (info != null && nowMs - askedAtMs >= RETRY_MS) ask(nowMs)
    }

    private fun ask(nowMs: Long) {
        val id = info?.id ?: return
        askedAtMs = nowMs
        val first = have.indexOf(false)
        val count = minOf(WINDOW, have.size - first)
        expected = (first until first + count).count { !have[it] }
        send("RCPG|$id|$first|$count".toByteArray())
    }

    private fun tellDone(id: Long) = send("RCPG|$id|-1|0".toByteArray())

    private companion object {
        const val HEADER = 10
        /** Pieces per request: the mod sends at most this many at once. */
        const val WINDOW = 32
        const val RETRY_MS = 150L
    }
}
