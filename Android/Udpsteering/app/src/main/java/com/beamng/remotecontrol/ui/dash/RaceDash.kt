package com.beamng.remotecontrol.ui.dash

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import com.beamng.remotecontrol.ui.theme.DarkPalette
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.roundToInt

/*
 * A racing display is a black screen under its lamps in daylight too: it takes the night
 * palette whatever the theme, and the signal colours of its headers are its own.
 */

private const val LAMPS = 15
private const val BARS = 80
private const val HEADER = 6f

/** The three stages of the shift lights: early, near the redline, at it. */
private val Stages = listOf(Color(0xFF28E070), Color(0xFFFFD02E), Color(0xFFFF3535))
private val ColorBlindStages = listOf(Color(0xFF38A6FF), Color(0xFFFF7A1F), Color(0xFFFFD84A))
private val Lit get() = if (Graphite.colorBlind) ColorBlindStages else Stages
private val Speed = Color(0xFF38C6FF)
private val Yellow = Color(0xFFFFD02E)
private val Near get() = Lit[1]
private val Red get() = Lit[2]
private val Extra = Color(0xFFFF8A1F)
private val Green get() = Lit[0]
private val Silver = Color(0xFFE6E8EB)
private val DimBar = Color(0xFF1B1D21)
private val DimRed get() = if (Graphite.colorBlind) Color(0xFF3A300F) else Color(0xFF3A1214)
private val RedPrint get() = if (Graphite.colorBlind) ColorBlindStages[2] else Color(0xFFFF6B6B)

/** The light a lit lamp throws around itself, drawn around the origin. */
private val Halos = Stages.map(::halo)
private val ColorBlindHalos = ColorBlindStages.map(::halo)
private val Halo get() = if (Graphite.colorBlind) ColorBlindHalos else Halos
private fun halo(color: Color) =
    Brush.radialGradient(0.45f to color.copy(alpha = 0.55f), 1f to Color.Transparent, center = Offset.Zero, radius = HALO)
private const val HALO = 5f

/** "Race": a racing wheel's display. Shift lights, a rev bar, a very large gear and boxed numbers. */
@Composable
fun RaceDash(state: DashState, modifier: Modifier = Modifier) = Instrument(state, modifier, RaceFace, RaceLive)

private fun lampX(i: Int) = 12f + i * 116f / (LAMPS - 1)

private val RaceFace: Sketch = { v, words ->
    for (i in 0 until LAMPS) drawCircle(DarkPalette.track, 2.7f, Offset(lampX(i), 5.5f))
    rect(3f, 12f, 134f, 85f, Color.Black)
    for (i in 0 until BARS) bar(i, if (i / BARS.toFloat() >= v.redFraction) DimRed else DimBar)
    v.scale.eachThousand { k, at ->
        text("$k", 6.6f + at * 126.8f, 28f, 4.6f, if (at >= v.redFraction) RedPrint else DarkPalette.muted)
    }
    header(5f, 33f, 44f, words.unitSmall, Speed)
    header(5f, 67f, 44f, words.rpm, Yellow)
}

private val RaceLive: Sketch = { v, words ->
    val f = v.rpmFraction
    val red = v.redFraction
    if (!v.overRev || v.blinkOn) {
        for (i in 0 until LAMPS) {
            // The last lamp comes on just before the redline.
            if (f < red * (0.68f + 0.34f * i / LAMPS)) break
            translate(lampX(i), 5.5f) {
                drawCircle(Halo[i / 5], HALO, Offset.Zero)
                drawCircle(Lit[i / 5], 2.7f, Offset.Zero)
                drawCircle(Color.White.copy(alpha = 0.6f), 1.1f, Offset(0f, -0.5f))
            }
        }
    }
    for (i in 0 until BARS) {
        val p = i / BARS.toFloat()
        if (p >= f) break
        bar(i, if (p >= red) Red else if (p > red - 0.1f) Near else DarkPalette.text)
    }

    number(5f, 33f, 44f, 32f, v.speedText, 22f)
    number(5f, 67f, 44f, 28f, v.rpmText, 15f)
    text(v.gear, 70f, 64f, 56f * gearScale(v.gear), if (v.overRev) Red else Color.White, heavy = true, room = 40f)

    val fuel = if (v.connected) "${(v.fuel * 100).roundToInt()}" else NO_VALUE
    val temp = if (v.connected) "${v.temp.roundToInt()}" else NO_VALUE
    val fuelColor = if (v.lowFuel) (if (v.blinkOn) Red else DimRed) else Green
    val tempColor = if (v.hot) (if (v.blinkOn) Red else DimRed) else Silver
    // What is being measured gets the upper box; with nothing to show there, fuel and
    // temperature take a full box each.
    val drift = v.driftBest != null || v.drift != null
    val count = (if (v.timerOn) 1 else 0) + (if (v.hasTurbo) 1 else 0) + (if (drift) 1 else 0)
    if (count == 0) {
        cell(91f, 33f, 44f, 32f, words.fuel, fuel, fuelColor, 22f)
        cell(91f, 67f, 44f, 28f, words.temp, temp, tempColor, 15f)
    } else {
        var slot = 0
        fun extra(name: String, value: String, color: Color) {
            when {
                count == 1 -> cell(91f, 33f, 44f, 32f, name, value, color, 22f)
                count == 2 -> cell(91f + slot * 23f, 33f, 21f, 32f, name, value, color, 12.5f)
                slot == 0 -> cell(91f, 33f, 44f, 15f, name, value, color, 9f)
                else -> cell(91f + (slot - 1) * 23f, 50f, 21f, 15f, name, value, color, 8f)
            }
            slot++
        }
        if (v.timerOn) extra(words.timer, v.timerNow?.let { words.twoDecimals(it) } ?: "-.--", Green)
        if (v.hasTurbo) extra(words.boost, words.turboText(v), Yellow)
        if (drift) extra(words.drift, v.driftText, Extra)
        cell(91f, 67f, 21f, 28f, words.fuel, fuel, fuelColor, 12.5f)
        cell(114f, 67f, 21f, 28f, words.temp, temp, tempColor, 12.5f)
    }
}

private fun Board.bar(i: Int, color: Color) = rect(6f + i * 128f / BARS, 14.5f, 1.2f, 9f, color)

private fun Board.header(x: Float, y: Float, w: Float, name: String, color: Color) {
    rect(x, y, w, HEADER, color)
    text(name, x + w / 2f, y + HEADER / 2f, 4.3f, Color.Black, heavy = true, room = w - 1.6f)
}

private fun Board.number(x: Float, y: Float, w: Float, h: Float, value: String, px: Float) =
    text(value, x + w / 2f, y + HEADER + (h - HEADER) / 2f, px, Color.White, heavy = true, room = w - 3f)

private fun Board.cell(x: Float, y: Float, w: Float, h: Float, name: String, value: String, color: Color, px: Float) {
    header(x, y, w, name, color)
    number(x, y, w, h, value, px)
}
