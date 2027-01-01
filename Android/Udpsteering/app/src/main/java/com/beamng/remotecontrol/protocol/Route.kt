package com.beamng.remotecontrol.protocol

import kotlin.math.abs
import kotlin.math.hypot

/** Which way the road goes at the next junction. */
enum class Turn {
    LEFT, RIGHT, SLIGHT_LEFT, SLIGHT_RIGHT, BACK;

    companion object {
        /** [angle] in degrees, positive to the right; null for 0, which the mod sends for "no turn". */
        fun of(angle: Int): Turn? = when {
            angle == 0 -> null
            abs(angle) > 150 -> BACK
            abs(angle) <= 45 -> if (angle > 0) SLIGHT_RIGHT else SLIGHT_LEFT
            else -> if (angle > 0) RIGHT else LEFT
        }
    }
}

/** The way to the target of the game's map (mod 2.9+). Distances in metres from the car. */
data class RouteInfo(
    val left: Int, val turn: Turn? = null, val turnIn: Int = 0, val then: Turn? = null, val thenIn: Int = 0,
    val wrongWay: Boolean = false, val arrived: Boolean = false,
) {
    /** Time to act: [NEAR_SECONDS] before the turn, but never later than [NEAR_METRES]. */
    fun isNear(speedMs: Float): Boolean =
        turn != null && turnIn <= maxOf(NEAR_METRES, if (speedMs.isFinite()) abs(speedMs).coerceAtMost(150f) * NEAR_SECONDS else 0f)

    companion object {
        private const val NEAR_METRES = 50f
        internal const val NEAR_SECONDS = 4f
        private const val MAX_METRES = 200_000

        /** "RCPN|..", described in the mod's main.lua. Null for anything malformed. */
        fun parse(message: String): Message? {
            val f = message.trim().split('|')
            if (f[0] != "RCPN") return null
            if (f.size == 2) return when (f[1]) {
                "off" -> Message(null)
                "arrived" -> Message(RouteInfo(0, arrived = true))
                else -> null
            }
            if (f.size != 7) return null
            val n = f.drop(1).map { it.toIntOrNull() ?: return null }
            if (n[0] !in 0..MAX_METRES || n[1] !in -180..180 || n[2] !in 0..MAX_METRES || n[3] !in -180..180 || n[4] !in 0..MAX_METRES) return null
            return Message(RouteInfo(n[0], Turn.of(n[1]), n[2], Turn.of(n[3]), n[4], wrongWay = n[5] == 1))
        }
    }

    /** What the mod said; a null [route] = there is none. */
    class Message(val route: RouteInfo?)
}

/** The road ahead, in the game's metres: x east, y north. Points as x, y, x, y, .. */
class RoadShape(val way: FloatArray, val sides: List<FloatArray>) {
    companion object {
        private const val MAX_POINTS = 120
        private const val MAX_SIDES = 40
        private const val MAX_WORLD = 100_000

        /** "RCPR|<x>|<y>|<way>|<other roads>". Null for anything malformed. */
        fun parse(message: String): RoadShape? {
            val f = message.trim().split('|')
            if (f.size != 5 || f[0] != "RCPR") return null
            val x = f[1].toIntOrNull()?.takeIf { abs(it) <= MAX_WORLD } ?: return null
            val y = f[2].toIntOrNull()?.takeIf { abs(it) <= MAX_WORLD } ?: return null
            val way = points(f[3], x, y) ?: return null
            val roads = if (f[4].isEmpty()) emptyList() else f[4].split('/')
            if (roads.size > MAX_SIDES) return null
            return RoadShape(way, roads.map { points(it, x, y) ?: return null })
        }

        private fun points(text: String, x: Int, y: Int): FloatArray? {
            val all = text.split(';')
            if (all.size !in 2..MAX_POINTS) return null
            val out = FloatArray(all.size * 2)
            all.forEachIndexed { i, point ->
                val xy = point.split(',')
                if (xy.size != 2) return null
                out[i * 2] = x + (xy[0].toIntOrNull()?.takeIf { abs(it) <= MAX_WORLD } ?: return null) / 10f
                out[i * 2 + 1] = y + (xy[1].toIntOrNull()?.takeIf { abs(it) <= MAX_WORLD } ?: return null) / 10f
            }
            return out
        }
    }
}

/** Where the car is on that map, and the direction it points in, a vector of length 1. */
data class CarPlaceOnMap(val x: Float, val y: Float, val dirX: Float, val dirY: Float) {
    companion object {
        /** "RCPM|<x>|<y>|<dirX>|<dirY>". Null for anything malformed. */
        fun parse(message: String): CarPlaceOnMap? {
            val f = message.trim().split('|')
            if (f.size != 5 || f[0] != "RCPM") return null
            val n = f.drop(1).map { v -> v.toFloatOrNull()?.takeIf { it.isFinite() && abs(it) <= 100_000f } ?: return null }
            val length = hypot(n[2], n[3])
            // Standing on its nose the car points nowhere on a map.
            return if (length < 0.01f) null else CarPlaceOnMap(n[0], n[1], n[2] / length, n[3] / length)
        }
    }
}

/** Says once per turn that it is near. */
class TurnAlert {
    private var told = false
    private var lastIn = Int.MAX_VALUE

    fun update(route: RouteInfo?, speedMs: Float): Boolean {
        if (route?.turn == null) {
            reset()
            return false
        }
        // The distance only grows when the turn is behind and another one is meant.
        if (route.turnIn > lastIn + NEW_TURN) told = false
        lastIn = route.turnIn
        if (told || route.wrongWay || !route.isNear(speedMs)) return false
        told = true
        return true
    }

    private fun reset() {
        told = false
        lastIn = Int.MAX_VALUE
    }

    private companion object {
        const val NEW_TURN = 15
    }
}

/** What the phone says aloud on the way. */
sealed interface Say {
    /** Has to be heard at this moment: cuts off what is being said. */
    val urgent: Boolean get() = true

    data class Target(val metres: Int) : Say { override val urgent get() = false }
    data class Ahead(val turn: Turn, val metres: Int) : Say { override val urgent get() = false }
    /** [then] = the turn that follows so soon that there is no time for a sentence of its own. */
    data class Now(val turn: Turn, val then: Turn? = null) : Say
    data object WrongWay : Say
    data object Arrived : Say
}

/** Decides when there is something to say: at most twice per turn, once for everything else. */
class RouteTalk {
    private enum class Told { NOTHING, AHEAD, NOW }

    private var told = Told.NOTHING
    private var turnIn = Int.MAX_VALUE
    private var underWay = false
    private var left: Int? = null
    private var arrived = false
    private var wrong = false
    private var wrongMs: Long? = null

    fun update(route: RouteInfo?, speedMs: Float, nowMs: Long): Say? {
        if (route == null) {
            underWay = false
            wrong = false
            forgetTurn()
            return null
        }
        if (route.arrived) return if (arrived) null else Say.Arrived.also { arrived = true }
        arrived = false
        // A route that was only out of sight (settings, a lost link) is not a new one.
        val fresh = !underWay && left.let { it == null || abs(route.left - it) > SAME_ROUTE }
        underWay = true
        left = route.left
        if (route.wrongWay) {
            val last = wrongMs
            if (wrong || last != null && nowMs - last < WRONG_AGAIN_MS) return null
            wrong = true
            wrongMs = nowMs
            forgetTurn()
            return Say.WrongWay
        }
        wrong = false
        val turn = route.turn
        if (turn == null) forgetTurn() else {
            // The distance only grows when the turn is behind and another one is meant.
            if (turnIn != Int.MAX_VALUE && route.turnIn > turnIn + NEW_TURN) told = Told.NOTHING
            turnIn = route.turnIn
            if (route.isNear(speedMs)) {
                if (told == Told.NOW) return null
                told = Told.NOW
                val soon = route.then?.takeIf { it != Turn.BACK && route.thenIn - route.turnIn <= maxOf(SOON_METRES, speed(speedMs) * SOON_SECONDS) }
                return Say.Now(turn, soon)
            }
        }
        if (fresh) return Say.Target(route.left)
        if (turn == null || told != Told.NOTHING) return null
        val speed = speed(speedMs)
        val from = maxOf(AHEAD_METRES, speed * AHEAD_SECONDS).coerceAtMost(AHEAD_MOST)
        // Too late for the long sentence: "now" would cut it off.
        val until = maxOf(AHEAD_LEAST, speed * (RouteInfo.NEAR_SECONDS + SENTENCE_SECONDS))
        if (route.turnIn > from || route.turnIn < until) return null
        told = Told.AHEAD
        return Say.Ahead(turn, route.turnIn)
    }

    private fun speed(ms: Float) = if (ms.isFinite()) abs(ms).coerceAtMost(150f) else 0f

    private fun forgetTurn() {
        told = Told.NOTHING
        turnIn = Int.MAX_VALUE
    }

    private companion object {
        const val NEW_TURN = 15
        const val SAME_ROUTE = 100
        const val WRONG_AGAIN_MS = 10_000L
        const val SOON_METRES = 50f
        const val SOON_SECONDS = 3f
        const val AHEAD_METRES = 150f
        const val AHEAD_SECONDS = 10f
        const val AHEAD_MOST = 800f
        const val AHEAD_LEAST = 70f
        const val SENTENCE_SECONDS = 3f
    }
}
