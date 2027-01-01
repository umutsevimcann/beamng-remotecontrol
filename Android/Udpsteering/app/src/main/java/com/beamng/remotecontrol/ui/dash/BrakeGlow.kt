package com.beamng.remotecontrol.ui.dash

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.beamng.remotecontrol.protocol.BrakeHeat
import com.beamng.remotecontrol.protocol.BrakeState
import com.beamng.remotecontrol.protocol.CarPoint
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A brake and where its wheel is, in field units from the middle of the car: x to the right, y to the back. */
internal class BrakePlace(val x: Float, val y: Float, val heat: BrakeHeat)

/** Wheels of one axle closer together than this are twins and get one bar. */
private const val TWINS = 3.5f
private const val LONGEST_BAR = 8f

/** [wheels] are those of the car's picture, in the order of [brakes]; null = the drawn car, which has four. */
internal fun brakePlaces(brakes: List<BrakeHeat>, wheels: List<CarPoint>?, unitsPerMetre: Float): List<BrakePlace> {
    val all = if (wheels == null) {
        listOf("FL" to (-7.1f to -11f), "FR" to (7.1f to -11f), "RL" to (-7.1f to 9.85f), "RR" to (7.1f to 9.85f)).mapNotNull { (name, at) ->
            brakes.filter { it.wheel.startsWith(name) && it.state != BrakeState.NONE }.maxByOrNull { it.state.ordinal }?.let { BrakePlace(at.first, at.second, it) }
        }
    } else {
        if (wheels.size != brakes.size) return emptyList()
        brakes.mapIndexedNotNull { i, heat ->
            if (heat.state == BrakeState.NONE) null else BrakePlace(wheels[i].x * unitsPerMetre, -wheels[i].y * unitsPerMetre, heat)
        }
    }
    val places = ArrayList<BrakePlace>()
    for (one in all) {
        val twin = places.indexOfFirst { (it.x < 0) == (one.x < 0) && abs(it.y - one.y) < TWINS }
        if (twin < 0) {
            places += one
        } else {
            // The outer place, and the brake that is worse off.
            val other = places[twin]
            val worse = if (one.heat.state > other.heat.state || one.heat.state == other.heat.state && one.heat.celsius > other.heat.celsius) one else other
            places[twin] = BrakePlace(if (abs(one.x) > abs(other.x)) one.x else other.x, other.y, worse.heat)
        }
    }
    return places
}

private fun colorOf(state: BrakeState): Color = if (Graphite.isDark) when (state) {
    BrakeState.COLD -> Color(0xFF4AA8FF)
    BrakeState.WARM -> Color(0xFFFFC23D)
    BrakeState.HOT -> Color(0xFFFF8A3D)
    BrakeState.TOO_HOT, BrakeState.MELTED -> Color(0xFFFB4B3A)
    else -> Color(0xFFC9CEDB)
} else when (state) {
    BrakeState.COLD -> Color(0xFF1763C9)
    BrakeState.WARM -> Color(0xFF9A6A00)
    BrakeState.HOT -> Color(0xFFC24A05)
    BrakeState.TOO_HOT, BrakeState.MELTED -> Color(0xFFC4241A)
    else -> Color(0xFF5A6070)
}

/** The number at a wheel. Orange and red look alike to some players, so "too hot" gets a mark of its own there. */
internal fun brakeText(heat: BrakeHeat, metric: Boolean, gone: String): String {
    if (heat.state == BrakeState.MELTED) return gone
    val degrees = if (metric) heat.celsius else (heat.celsius * 1.8f + 32f).roundToInt()
    return if (Graphite.colorBlind && heat.state == BrakeState.TOO_HOT) "$degrees°!" else "$degrees°"
}

/** A bar at every wheel, which turns with the car, and its temperature beside it, which stays upright. */
@Composable
internal fun BrakeGlow(brakes: () -> List<BrakeHeat>?, car: CarView?, x: Float, y: Float, turn: State<Float>, metric: Boolean, gone: String) {
    val type = rememberType()
    val heat = brakes() ?: return
    val places = remember(heat, car) { brakePlaces(heat, car?.info?.wheels, car?.unitsPerMetre ?: 1f) }
    if (places.isEmpty()) return
    // Trucks: shorter bars and smaller numbers where the axles are close.
    val gap = places.groupBy { it.x < 0 }.values.minOf { side -> side.map { it.y }.sorted().zipWithNext { a, b -> b - a }.minOrNull() ?: 100f }
    val length = min(LONGEST_BAR, gap * 0.8f)
    val letters = min(5.8f, gap * 0.85f)
    Canvas(Modifier.fillMaxSize()) {
        onField(type) {
            val a = Math.toRadians(turn.value.toDouble())
            val sin = sin(a).toFloat()
            val cos = cos(a).toFloat()
            for (place in places) {
                val out = if (place.x < 0) -1f else 1f
                // On the outer edge of the tyre, so that the wheel itself stays visible.
                val px = place.x + out * 1.3f
                val bx = x + px * cos - place.y * sin
                val by = y + px * sin + place.y * cos
                val color = colorOf(place.heat.state)
                translate(bx, by) {
                    rotate(turn.value, Offset.Zero) {
                        fun bar(grow: Float, alpha: Float) {
                            val w = LONGEST_BAR * 0.26f + grow * 2
                            val h = length + grow * 2
                            drawRoundRect(color, Offset(-w / 2, -h / 2), Size(w, h), CornerRadius(w / 2), alpha = alpha)
                        }
                        if (place.heat.state != BrakeState.NORMAL) for (ring in 5 downTo 1) bar(ring * 0.55f, 0.11f)
                        bar(0f, 1f)
                    }
                }
                val text = brakeText(place.heat, metric, gone)
                // Outwards from the wheel, as far as the number needs at this turn of the car.
                val half = width(text, letters, heavy = true) / 2
                val away = 2.4f + half * abs(cos) + (length / 2 + letters / 2) * 0.25f * abs(sin) + letters * 0.4f * abs(sin)
                textWithin(text, bx + out * cos * away, by + out * sin * away, letters, color, 1f, FIELD_W - 1f, heavy = true)
            }
        }
    }
}
