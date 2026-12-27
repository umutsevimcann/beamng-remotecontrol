package com.beamng.remotecontrol.ui.dash

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.roundToInt

/*
 * "Classic": the instruments of a sixties sports car, ivory faces in chrome rings. They
 * are objects, the same by night and by day, so their colours are their own.
 */

private val Print = Color(0xFF2A2118)
private val Caption = Color(0xFF6B5D49)
private val Needle get() = if (Graphite.colorBlind) Color(0xFF9C6400) else Color(0xFFB3261E)
private val Hub = Color(0xFF1B1A18)
private val Digit = Color(0xFFF6F1E4)

private const val FROM = 138f
private const val SWEEP = 264f

/** One of the two large dials. */
private const val R = 34f
private const val DIAL_Y = 37f
private const val REV_X = 37f
private const val SPEED_X = 103f

private const val SMALL_FROM = 200f
private const val SMALL_SWEEP = 140f

@Composable
fun ClassicDash(state: DashState, modifier: Modifier = Modifier) = Instrument(state, modifier, ClassicFace, ClassicLive)

/** Full deflection of the speedometer and the step between its numbers. */
private fun speedMax(metric: Boolean) = if (metric) 240 else 160
private fun speedStep(metric: Boolean) = if (metric) 40 else 20

private val ClassicFace: Sketch = { v, words ->
    ivory(REV_X, DIAL_Y, R)
    ivory(SPEED_X, DIAL_Y, R)
    val halves = (v.scale.max / 500f).toInt().coerceIn(1, 60)
    for (i in 0..halves) mark(REV_X, i * 500f / v.scale.max, i % 2 == 0, i * 500f >= v.scale.redline)
    v.scale.eachThousand { k, at -> numeral(REV_X, "$k", at, at >= v.redFraction) }
    val max = speedMax(v.metric)
    val step = speedStep(v.metric)
    for (i in 0..max / step * 2) mark(SPEED_X, i * step / 2f / max, i % 2 == 0, false)
    for (value in 0..max step step) numeral(SPEED_X, "$value", value / max.toFloat(), false)
    text(words.rpmX1000, REV_X, 46.7f, 3.2f, Caption, room = 23f)
    text(words.unitSmall, SPEED_X, 46.7f, 3.4f, Caption, room = 23f)

    val small = smallDials(v.hasTurbo)
    smallFace(small, 0, words.fuel, "0", "1")
    smallFace(small, 1, words.temp, "50", "130")
    if (v.hasTurbo) smallFace(small, 2, words.boost, "0", "2")
}

private val ClassicLive: Sketch = { v, words ->
    drum(REV_X, 56.5f, 9.5f, v.gear, GearDrum)
    drum(SPEED_X, 57f, 6.2f, "${v.speed.roundToInt()}".padStart(3, '0'), SpeedDrum)
    hand(REV_X, DIAL_Y, R, FROM + SWEEP * v.rpmFraction)
    hand(SPEED_X, DIAL_Y, R, FROM + SWEEP * (v.needleSpeed / speedMax(v.metric)).coerceIn(0f, 1f))

    val small = smallDials(v.hasTurbo)
    smallHand(small, 0, v.fuel)
    smallHand(small, 1, v.tempFraction)
    if (v.hasTurbo) smallHand(small, 2, v.turboFraction)

    val room = small.x[0] - small.r - 4f
    if (v.timerOn) corner(timerText(v, words), Graphite.Text, v.timerBest?.let { words.bestSeconds(it) }, right = false, room)
    driftCorner(v, words, room)
}

// ==================== The large dials ====================

private fun Board.mark(cx: Float, at: Float, major: Boolean, red: Boolean) {
    val c = Offset(cx, DIAL_Y)
    val a = FROM + SWEEP * at
    drawLine(if (red) Needle else Print, polar(c, R * (if (major) 0.72f else 0.77f), a), polar(c, R * 0.83f, a), R * (if (major) 0.028f else 0.013f))
}

private fun Board.numeral(cx: Float, label: String, at: Float, red: Boolean) {
    val p = polar(Offset(cx, DIAL_Y), R * 0.57f, FROM + SWEEP * at)
    text(label, p.x, p.y, R * 0.17f, if (red) Needle else Print)
}

private fun dialShade(vararg stops: Pair<Float, Long>) =
    Brush.verticalGradient(*Array(stops.size) { stops[it].first to Color(stops[it].second) }, startY = -1f, endY = 1f)

/** The chrome ring and the sunken face, from the outside in, for a dial of radius 1 around the origin. */
private val Chrome = dialShade(0f to 0xFF9A9C9E, 0.15f to 0xFF989C9F, 0.5f to 0xFF64696A, 0.70f to 0xFF14171C, 0.85f to 0xFF000408, 1f to 0xFF00040A)
private val Glint = dialShade(0f to 0xFFFCFEFF, 0.2f to 0xFFEDEFF0, 0.5f to 0xFFB4B8BB, 0.8f to 0xFFF4F6F6, 1f to 0xFFFCFFFE)
private val Groove = dialShade(0f to 0xFF020108, 0.25f to 0xFF1C1E20, 0.5f to 0xFF5D6165, 0.8f to 0xFF9DA09C, 1f to 0xFFD6D8D9)
private val Lip = dialShade(0f to 0xFFCDCAB2, 0.5f to 0xFFD4CFBA, 1f to 0xFFCEC9B8)
private val LipEdge = dialShade(0f to 0xFF403C2D, 0.5f to 0xFF5D5445, 1f to 0xFF6E6855)
private val Ivory = dialShade(0f to 0xFFEFE5CD, 0.5f to 0xFFEBE4CB, 1f to 0xFFE6DCC4)

/** Light falls from above: the ring shades the upper part of the face most. */
private val Shade = Brush.radialGradient(
    0.70f to Color.Transparent, 0.80f to Color.Black.copy(alpha = 0.05f), 0.87f to Color.Black.copy(alpha = 0.13f),
    0.95f to Color.Black.copy(alpha = 0.21f), 1f to Color.Black.copy(alpha = 0.55f), center = Offset(0f, 0.12f), radius = 1f,
)

/** The shadow ends inside the field, where the layer the dials are drawn on ends too. */
private const val SHADOW = 1.08f
private fun shadowOf(alpha: Float) =
    Brush.radialGradient(0.88f to Color.Black.copy(alpha = alpha), 1f to Color.Transparent, center = Offset(0f, 0.07f), radius = SHADOW)
private val NightShadow = shadowOf(0.65f)
private val DayShadow = shadowOf(0.30f)

/** An empty dial with [r] to the outside of its ring. */
private fun Board.ivory(x: Float, y: Float, r: Float) = translate(x, y) {
    scale(r, r, Offset.Zero) {
        val c = Offset.Zero
        drawCircle(if (Graphite.isDark) NightShadow else DayShadow, SHADOW, Offset(0f, 0.07f))
        drawCircle(Chrome, 1f, c)
        // The lit edge of the ring sits higher at the top than at the bottom.
        drawCircle(Glint, 0.950f, Offset(0f, -0.010f), style = Stroke(0.020f))
        drawCircle(Groove, 0.940f, c, style = Stroke(0.014f))
        drawCircle(Lip, 0.933f, c)
        drawCircle(LipEdge, 0.888f, c, style = Stroke(0.018f))
        drawCircle(Ivory, 0.880f, c)
        drawCircle(Shade, 0.880f, c)
    }
}

/** A tapering pointer of a dial of radius 1, pointing up. */
private val Pointer = Path().apply {
    moveTo(-0.010f, -0.75f)
    lineTo(0.010f, -0.75f)
    lineTo(0.034f, 0.20f)
    lineTo(-0.034f, 0.20f)
    close()
}

private fun Board.hand(x: Float, y: Float, r: Float, angle: Float) = translate(x, y) {
    scale(r, r, Offset.Zero) {
        // The shadow falls the same way whatever the angle.
        translate(0.022f, 0.032f) { rotate(angle + 90f, Offset.Zero) { drawPath(Pointer, Color.Black.copy(alpha = 0.2f)) } }
        rotate(angle + 90f, Offset.Zero) { drawPath(Pointer, Needle) }
        drawCircle(Hub, 0.1f, Offset.Zero)
        drawCircle(Color.White.copy(alpha = 0.13f), 0.04f, Offset(-0.02f, -0.03f))
    }
}

// ==================== Number drums ====================

private fun drumShade(y: Float, h: Float) = Brush.verticalGradient(
    0f to Color(0xFF0C0B0A), 0.5f to Color(0xFF3A3733), 1f to Color(0xFF0C0B0A), startY = y - h / 2f, endY = y + h / 2f,
)

private val GearDrum = drumShade(56.5f, 9.5f)
private val SpeedDrum = drumShade(57f, 6.2f)

/** A window in the face with one rolling drum for each character. */
private fun Board.drum(x: Float, y: Float, h: Float, value: String, shade: Brush) {
    val w = h * 0.72f
    val left = x - value.length * w / 2f
    rect(left - h * 0.1f, y - h * 0.62f, value.length * w + h * 0.2f, h * 1.24f, Color(0xFF14120F))
    for (i in value.indices) {
        rect(left + i * w + h * 0.03f, y - h / 2f, w - h * 0.06f, h, shade)
        text(value.substring(i, i + 1), left + (i + 0.5f) * w, y, h * 0.78f, Digit)
    }
}

// ==================== The small dials ====================

/** Where the small dials stand: [x] of each, and what they are reduced to when there are three. */
private class SmallDials(val x: FloatArray, val y: Float, val r: Float)

private val Two = SmallDials(floatArrayOf(54f, 86f), 84f, 13.5f)
private val Three = SmallDials(floatArrayOf(43.5f, 70f, 96.5f), 86f, 12f)

private fun smallDials(turbo: Boolean) = if (turbo) Three else Two

private fun Board.smallFace(dials: SmallDials, i: Int, name: String, low: String, high: String) {
    val x = dials.x[i]
    val u = dials.r / 13.5f
    ivory(x, dials.y, dials.r)
    val c = Offset(x, dials.y + 3f * u)
    for (k in 0..4) {
        val a = SMALL_FROM + SMALL_SWEEP * k / 4f
        drawLine(Print, polar(c, 7.2f * u, a), polar(c, 8.8f * u, a), 0.6f * u)
    }
    text(low, x - 6.4f * u, c.y + 2.6f * u, 3.2f * u, Print, room = 6f * u)
    text(high, x + 6.4f * u, c.y + 2.6f * u, 3.2f * u, Print, room = 6f * u)
    text(name, x, c.y + 5.8f * u, 2.8f * u, Caption, room = 12f * u)
}

private fun Board.smallHand(dials: SmallDials, i: Int, fraction: Float) {
    val u = dials.r / 13.5f
    hand(dials.x[i], dials.y + 3f * u, 9.4f * u, SMALL_FROM + SMALL_SWEEP * fraction)
}
