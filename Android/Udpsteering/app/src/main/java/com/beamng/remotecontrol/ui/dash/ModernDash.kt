package com.beamng.remotecontrol.ui.dash

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.beamng.remotecontrol.ui.theme.Graphite

private const val CX = 70f
private const val CY = 53f
private const val R = 43f
private const val FROM = 145f
private const val SWEEP = 250f

private const val SIDE_TOP = 26f
private const val SIDE_HEIGHT = 46f

/** "Modern": one wide rev arc around the speed, the gear in its mouth, fuel and temperature as bars at the sides. */
@Composable
fun ModernDash(state: DashState, modifier: Modifier = Modifier) = Instrument(state, modifier, ModernFace, ModernLive)

private val ModernFace: Sketch = { v, words ->
    arc(CX, CY, R, FROM, FROM + SWEEP, 5f, Graphite.Track)
    arc(CX, CY, R, FROM + SWEEP * v.redFraction, FROM + SWEEP, 5f, Graphite.Red.copy(alpha = 0.32f))
    text(words.unitSmall, CX, 66f, 5.2f, Graphite.Muted, room = 40f)
    for (x in floatArrayOf(10f, 130f)) line(x, SIDE_TOP, x, SIDE_TOP + SIDE_HEIGHT, 2.6f, Graphite.Track, round = true)
    textWithin(words.fuel, 10f, 82f, 4.4f, Graphite.Muted, 1f, 32f)
    textWithin(words.temp, 130f, 82f, 4.4f, Graphite.Muted, 108f, 139f)
}

private val ModernLive: Sketch = { v, words ->
    val f = v.rpmFraction
    val red = v.redFraction
    arc(CX, CY, R, FROM, FROM + SWEEP * minOf(f, red), 5f, Graphite.Text)
    arc(CX, CY, R, FROM + SWEEP * red, FROM + SWEEP * f, 5f, Graphite.Red)
    v.scale.eachThousand { k, at ->
        val p = polar(Offset(CX, CY), 35.5f, FROM + SWEEP * at)
        val color = if (at >= red) Graphite.Red else if (at <= f + 0.04f) Graphite.Text else Graphite.Muted
        text("$k", p.x, p.y, 4.6f, color)
    }
    // The exact revs, number and unit centred together.
    val revs = v.rpmText
    val wide = width(revs, 5.2f, heavy = true)
    val gap = 1.6f
    val unit = minOf(width(words.rpm, 4f), 20f)
    val left = CX - (wide + gap + unit) / 2f
    text(revs, left + wide / 2f, 28.5f, 5.2f, if (v.overRev) Graphite.Red else Graphite.Text, heavy = true)
    text(words.rpm, left + wide + gap + unit / 2f, 28.7f, 4f, Graphite.Muted, room = unit)

    text(v.speedText, CX, 48f, 31f, Graphite.Text, heavy = true, room = 61f)
    text(v.gear, CX, 85f, 19f * gearScale(v.gear), if (v.overRev) Graphite.Red else Graphite.Orange, heavy = true)

    side(10f, words.fuelText(v), v.fuel, Graphite.Green, v, v.lowFuel, 1f, 34f)
    side(130f, v.tempText, v.tempFraction, Graphite.Blue, v, v.hot, 106f, 139f)

    val room = 58f
    val best = v.timerBest?.let { words.bestSeconds(it) }
    if (v.hasTurbo) {
        val run = if (v.timerOn) listOfNotNull(timerText(v, words), best).joinToString("  ·  ") else null
        corner("${words.boost} ${words.turboText(v)}", Graphite.Amber, run, right = false, room)
    } else if (v.timerOn) {
        corner(timerText(v, words), Graphite.Text, best, right = false, room)
    }
    driftCorner(v, words, room)
}

private fun Board.side(x: Float, value: String, fraction: Float, color: Color, v: Reading, alarm: Boolean, low: Float, high: Float) {
    if (fraction > 0f) line(x, SIDE_TOP + SIDE_HEIGHT * (1f - fraction), x, SIDE_TOP + SIDE_HEIGHT, 2.6f, v.alarm(alarm, color), round = true)
    textWithin(value, x, 17f, 6.4f, v.alarm(alarm, Graphite.Text), low, high, heavy = true)
}
