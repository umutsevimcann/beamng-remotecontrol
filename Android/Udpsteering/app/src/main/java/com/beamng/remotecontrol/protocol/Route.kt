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
        private const val NEAR_SECONDS = 4f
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
