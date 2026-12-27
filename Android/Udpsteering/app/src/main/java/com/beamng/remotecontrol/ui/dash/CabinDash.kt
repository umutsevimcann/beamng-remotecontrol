package com.beamng.remotecontrol.ui.dash

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.content.res.ResourcesCompat
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.ui.rememberPart
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * "Cabin": two real instruments in metal rings, sunk into the leather of a dashboard.
 * They are objects, not interface: the same in the night and the daylight palette, so
 * their colours are their own and do not come from Graphite.
 */

private val Print = Color(0xFFECEDEE)
private val Caption = Color(0xFFA6AAB0)
private val Warm = Color(0xFFFF6A10)
private val Hot get() = if (Graphite.colorBlind) Color(0xFFFFD84A) else Color(0xFFFF4A3D)
private val Good get() = if (Graphite.colorBlind) Color(0xFF4AA8FF) else Color(0xFF3DDC84)
private val Slot = Color(0xFF060708)

/** The picture shows the ring at 95% of its own width: 1 / 0.95 of the dial. */
private const val RING_IN_PICTURE = 1.05f

private const val SWEEP_FROM = -132f // degrees from straight up
private const val SWEEP = 264f

/** The leather the cabin's instruments and controls are set in, darker towards the corners. */
@Composable
internal fun CabinLeather(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.background(Color(0xFF0E0F11))) {
        val leather = rememberPart(R.drawable.cabin_deck, constraints.maxWidth)
        Canvas(Modifier.fillMaxSize()) {
            if (leather != null) {
                // Cover: fills the screen whatever its shape, cropping the picture's longer side.
                val k = maxOf(size.width / leather.width, size.height / leather.height)
                val cut = Size(size.width / k, size.height / k)
                drawImage(
                    leather,
                    srcOffset = IntOffset(((leather.width - cut.width) / 2f).toInt(), ((leather.height - cut.height) / 2f).toInt()),
                    srcSize = IntSize(cut.width.toInt(), cut.height.toInt()), dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                )
            }
            val far = size.width * 0.62f
            drawRect(Brush.radialGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f), center = center.copy(y = size.height * 0.42f), radius = far))
        }
    }
}

/** Overpass, the app's typeface, for text drawn on a canvas. */
private class CabinInk(val bold: Typeface, val heavy: Typeface) {
    val ink = Ink()
}

@Composable
fun CabinDash(state: DashState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val type = remember(context) {
        CabinInk(
            ResourcesCompat.getFont(context, R.font.overpass_bold) ?: Typeface.DEFAULT_BOLD,
            ResourcesCompat.getFont(context, R.font.overpass_extrabold) ?: Typeface.DEFAULT_BOLD,
        )
    }
    val speedMax = if (state.metricUnits) 260f else 160f
    BoxWithConstraints(modifier) {
        val ring = rememberPart(R.drawable.cabin_gauge, constraints.maxWidth / 2)
        DashCanvas(state, Modifier.matchParentSize()) { v, words, _ ->
            val w = size.width
            val h = size.height
            // The two dials side by side, the bars below them, all of it centred.
            val gap = h * 0.025f
            val barsH = h * 0.115f
            val d = min((w - gap) / 2f, h - barsH - gap)
            val top = (h - d - gap - barsH) / 2f
            val left = Offset(w / 2f - gap / 2f - d / 2f, top + d / 2f)
            val right = Offset(w / 2f + gap / 2f + d / 2f, top + d / 2f)
            val r = d / 2f

            dial(ring, left, r)
            val every = if (v.scale.max > 12000f) 2000f else 1000f
            scale(type, left, r, v.scale.max, every, v.scale.redline) { "${(it / 1000f).roundToInt()}" }
            cabinText(type, words.rpmX1000, left.x, left.y - r * 0.30f, r * 0.075f, Caption)
            val gearTint = if (v.overRev) (if (v.blinkOn) Hot else Hot.copy(alpha = 0.35f)) else Print
            cabinText(type, v.gear, left.x, left.y + r * 0.50f, r * 0.34f * gearScale(v.gear), gearTint, heavy = true)
            needle(left, r, v.rpm / v.scale.max)

            dial(ring, right, r)
            scale(type, right, r, speedMax, if (state.metricUnits) 40f else 20f, null) { "${it.roundToInt()}" }
            cabinText(type, v.speedText, right.x, right.y + r * 0.47f, r * 0.27f, Print, heavy = true)
            cabinText(type, words.unit, right.x, right.y + r * 0.68f, r * 0.085f, Caption)
            needle(right, r, v.speed / speedMax)

            // Fuel under the tachometer, temperature under the speedometer.
            val y = top + d + gap + barsH * 0.28f
            val barW = d * 0.80f
            val warnOff = if (Graphite.colorBlind) Color(0xFF3A300F) else Color(0xFF3A1614)
            slotBar(type, words.fuel, words.percent((v.fuel * 100).roundToInt()), left.x - barW / 2f, y, barW, barsH, v.fuel, if (v.lowFuel) (if (v.blinkOn) Hot else warnOff) else Good)
            slotBar(type, words.temp, "${v.temp.roundToInt()}°", right.x - barW / 2f, y, barW, barsH, v.tempFraction, if (v.hot) (if (v.blinkOn) Hot else warnOff) else Print)

            // Drift angle, 0-100 run or boost: a small window at the top of the speedometer.
            extraReadout(v, words)?.let { (name, value, color) ->
                cabinText(type, name, right.x, right.y - r * 0.38f, r * 0.075f, Caption)
                cabinText(type, value, right.x, right.y - r * 0.24f, r * 0.15f, color)
            }
        }
    }
}

private fun DrawScope.cabinText(
    type: CabinInk, text: String, x: Float, y: Float, px: Float, color: Color, heavy: Boolean = false, align: Paint.Align = Paint.Align.CENTER,
) = write(type.ink, text, x, y, px, color, if (heavy) type.heavy else type.bold, align)

/** The ring and the sunken face. The ring casts a soft shadow on the leather. */
private fun DrawScope.dial(ring: ImageBitmap?, c: Offset, r: Float) {
    val shadow = r * 1.14f
    val low = c + Offset(0f, r * 0.05f)
    drawCircle(Brush.radialGradient(0.80f to Color.Black.copy(alpha = 0.7f), 1f to Color.Transparent, center = low, radius = shadow), shadow, low)
    if (ring == null) return
    val side = r * 2f * RING_IN_PICTURE
    drawImage(
        ring, dstOffset = IntOffset((c.x - side / 2f).roundToInt(), (c.y - side / 2f).roundToInt()),
        dstSize = IntSize(side.roundToInt(), side.roundToInt()), filterQuality = FilterQuality.Medium,
    )
}

private fun angleAt(fraction: Float) = SWEEP_FROM + SWEEP * fraction.coerceIn(0f, 1f)

/** Marks with a number at every [step] and a short mark halfway; from [redFrom] on in red. */
private fun DrawScope.scale(type: CabinInk, c: Offset, r: Float, max: Float, step: Float, redFrom: Float?, label: (Float) -> String) {
    if (redFrom != null && redFrom < max) {
        val a = angleAt(redFrom / max)
        val q = r * 0.845f
        drawArc(
            Hot, a - 90f, SWEEP_FROM + SWEEP - a, false, Offset(c.x - q, c.y - q), Size(q * 2f, q * 2f), style = Stroke(r * 0.022f),
        )
    }
    val halves = (max / step * 2f).toInt()
    for (i in 0..halves) {
        val value = i * step / 2f
        val a = angleAt(value / max) - 90f
        val major = i % 2 == 0
        val color = if (redFrom != null && value >= redFrom) Hot else Print
        drawLine(color, polar(c, r * (if (major) 0.70f else 0.755f), a), polar(c, r * 0.82f, a), r * (if (major) 0.030f else 0.016f))
        if (major) {
            val at = polar(c, r * 0.56f, a)
            cabinText(type, label(value), at.x, at.y, r * (if (max / step > 11f) 0.115f else 0.14f), color)
        }
    }
}

private fun DrawScope.needle(c: Offset, r: Float, fraction: Float) {
    val pointer = Path().apply {
        moveTo(-r * 0.012f, -r * 0.76f)
        lineTo(r * 0.012f, -r * 0.76f)
        lineTo(r * 0.036f, r * 0.17f)
        lineTo(-r * 0.036f, r * 0.17f)
        close()
    }
    val a = angleAt(if (fraction.isFinite()) fraction else 0f)
    // Its shadow falls on the face, so it is offset the same way whatever the angle.
    translate(c.x + r * 0.018f, c.y + r * 0.030f) { rotate(a, Offset.Zero) { drawPath(pointer, Color.Black.copy(alpha = 0.5f)) } }
    translate(c.x, c.y) { rotate(a, Offset.Zero) { drawPath(pointer, Warm) } }
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF3A3D41), Color(0xFF17181A)), c.y - r * 0.13f, c.y + r * 0.13f), r * 0.13f, c)
    drawCircle(Color(0xFF585C62), r * 0.13f, c, style = Stroke(r * 0.010f))
}

/** A level in a slot cut into the leather, its name and value above it. */
private fun DrawScope.slotBar(type: CabinInk, name: String, value: String, x: Float, y: Float, w: Float, h: Float, fraction: Float, color: Color) {
    val px = h * 0.40f
    cabinText(type, name, x, y, px, Caption, align = Paint.Align.LEFT)
    cabinText(type, value, x + w, y, px, Print, align = Paint.Align.RIGHT)
    val line = h * 0.16f
    val ly = y + h * 0.48f
    drawLine(Color.White.copy(alpha = 0.10f), Offset(x, ly + line * 0.35f), Offset(x + w, ly + line * 0.35f), line * 1.5f, StrokeCap.Round)
    drawLine(Slot, Offset(x, ly), Offset(x + w, ly), line * 1.5f, StrokeCap.Round)
    if (fraction > 0f) drawLine(color, Offset(x, ly), Offset(x + w * fraction.coerceIn(0f, 1f), ly), line * 0.9f, StrokeCap.Round)
}
