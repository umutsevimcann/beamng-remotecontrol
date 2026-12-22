package com.beamng.remotecontrol.ui.dash

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

/*
 * A silver coupe from above, nose up, around the point it turns about. In field units:
 * 14 wide without its mirrors, from -17.5 at the nose to 16.7 at the tail.
 */

/** A shape that is the same on the left as on the right: [half] walks its right side from top to bottom, as x, y pairs. */
private fun mirrored(vararg half: Float) = Path().apply {
    moveTo(half[0], half[1])
    for (i in 2 until half.size step 2) lineTo(half[i], half[i + 1])
    for (i in half.size - 2 downTo 0 step 2) lineTo(-half[i], half[i + 1])
    close()
}

/** A band between two arcs, each [bend] units deep in its middle (negative = towards the nose). */
private fun band(topX: Float, topY: Float, topBend: Float, bottomX: Float, bottomY: Float, bottomBend: Float) = Path().apply {
    moveTo(-topX, topY)
    quadraticTo(0f, topY + topBend * 2f, topX, topY)
    lineTo(bottomX, bottomY)
    quadraticTo(0f, bottomY + bottomBend * 2f, -bottomX, bottomY)
    close()
}

private fun down(from: Float, to: Float, vararg colors: Long) = Brush.verticalGradient(colors.map { Color(it) }, from, to)

private val Body = mirrored(
    3.2f, -17.5f, 5.3f, -16.9f, 6.4f, -15.6f, 6.9f, -13.6f, 7.0f, -7.5f, 6.8f, -2f,
    6.9f, 4.5f, 7.1f, 9f, 6.9f, 14.6f, 6.3f, 16.0f, 5.6f, 16.6f,
)
private val BodyPaint = down(-17.5f, 16.7f, 0xFFAEB4BC, 0xFFA2A8B1, 0xFF8A9099, 0xFF747B85, 0xFF5A626D, 0xFF3F4651)
/** The flanks turn away from the light. */
private val Flanks = Brush.horizontalGradient(
    0f to Color.Black.copy(alpha = 0.55f), 0.20f to Color.Black.copy(alpha = 0.10f), 0.34f to Color.Transparent,
    0.66f to Color.Transparent, 0.80f to Color.Black.copy(alpha = 0.10f), 1f to Color.Black.copy(alpha = 0.55f), startX = -7.1f, endX = 7.1f,
)
private val Bonnet = mirrored(4.4f, -15.4f, 4.7f, -13.2f, 4.2f, -7.4f, 3.3f, -6.4f)
private val BonnetPaint = down(-15.4f, -6.4f, 0xFFD3D7DD, 0xFFB4BAC4, 0xFFC4C9D2, 0xFFAFB5BF)
private val Windscreen = band(4.9f, -3.0f, -0.85f, 5.05f, 1.0f, -0.85f)
private val WindscreenGlass = down(-4.6f, 1f, 0xFF3A3835, 0xFF6A645C, 0xFF2A2A2B)
private val Roof = band(4.6f, 0.9f, -0.85f, 4.35f, 7.3f, 0.4f)
private val RoofPaint = down(-0.4f, 7.7f, 0xFFA2A8B0, 0xFF858C95, 0xFF757C86, 0xFF8D939B)
private val RearWindow = band(4.45f, 7.3f, 0.4f, 4.0f, 10.7f, 0.45f)
private val SideWindows = listOf(-1f, 1f).flatMap { s ->
    listOf(quad(s, 5.3f, -0.3f, 5.55f, 3.4f, 4.75f, 4.45f), quad(s, 5.5f, 3.9f, 4.95f, 9.7f, 4.55f, 4.4f))
}

/** A pane along the side [s]: from its upper outer corner to its lower one, [insideTop] and [insideBottom] being the inner edge. */
private fun quad(s: Float, outTopX: Float, topY: Float, outBottomX: Float, bottomY: Float, insideTop: Float, insideBottom: Float) = Path().apply {
    moveTo(s * outTopX, topY)
    lineTo(s * outBottomX, bottomY)
    lineTo(s * insideBottom, bottomY)
    lineTo(s * insideTop, topY + 0.3f)
    close()
}

private val Shadow = Brush.radialGradient(0.35f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent, center = Offset.Zero, radius = 1f)
private val Seam = Color(0xB3101216)
private val Tyre = Color(0xFF111112)
private val Mirror = Color(0xFF8B929C)
private val Lamp = Color(0xFFF4F7FF)
private val TailLamp = Color(0xFFFF3B30)

/** Draws the car around the origin of a field-unit canvas. */
internal fun DrawScope.topCar() {
    withShape(10.5f, 20f) { drawCircle(Shadow, 1f, Offset.Zero) }
    for (s in floatArrayOf(-1f, 1f)) {
        for (y in floatArrayOf(-13.5f, 7.4f)) {
            drawRoundRect(Tyre, Offset(if (s > 0) 6.4f else -7.8f, y), Size(1.4f, 4.9f), CornerRadius(0.45f))
        }
        rotate(s * 12f, Offset(s * 7.8f, -3.1f)) { drawOval(Mirror, Offset(s * 7.8f - 1f, -3.5f), Size(2f, 0.85f)) }
    }
    drawPath(Body, BodyPaint)
    drawPath(Body, Flanks)
    drawPath(Bonnet, BonnetPaint)
    for (s in floatArrayOf(-1f, 1f)) {
        drawLine(Lamp, Offset(s * 6.6f, -13.6f), Offset(s * 4.9f, -14.9f), 0.5f, StrokeCap.Round)
        drawLine(Lamp, Offset(s * 4.9f, -14.9f), Offset(s * 3.4f, -15.5f), 0.45f, StrokeCap.Round)
        drawLine(Seam, Offset(s * 4.9f, -14.6f), Offset(s * 5.4f, -5.8f), 0.12f)
        for (y in floatArrayOf(-4.1f, 4.7f)) drawLine(Seam, Offset(s * 5.8f, y), Offset(s * 6.85f, y), 0.14f)
        drawRect(TailLamp, Offset(if (s > 0) 1.7f else -5.6f, 16.0f), Size(3.9f, 0.62f))
    }
    drawPath(Windscreen, WindscreenGlass)
    drawPath(RearWindow, Color(0xFF07080A))
    for (pane in SideWindows) drawPath(pane, Color(0xFF24282E))
    drawPath(Roof, RoofPaint)
    drawPath(Roof, Color.White.copy(alpha = 0.10f), style = Stroke(0.2f))
    drawPath(RearLid, Seam, style = Stroke(0.12f))
}

private val RearLid = Path().apply {
    moveTo(-4.5f, 14.4f)
    quadraticTo(0f, 15.0f, 4.5f, 14.4f)
}

private inline fun DrawScope.withShape(w: Float, h: Float, draw: DrawScope.() -> Unit) {
    drawContext.canvas.save()
    drawContext.canvas.scale(w, h)
    draw()
    drawContext.canvas.restore()
}
