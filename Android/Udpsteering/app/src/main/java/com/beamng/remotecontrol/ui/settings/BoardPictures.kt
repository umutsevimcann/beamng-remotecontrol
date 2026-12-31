package com.beamng.remotecontrol.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.beamng.remotecontrol.ui.PartImage
import com.beamng.remotecontrol.ui.drive.PedalPlate
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.theme.Graphite

private val Wood = Color(0xFFB98A55)
private val WoodLight = Color(0xFFD3A673)
private val Shoe = Color(0xFF39404F)
private val Sole = Color(0xFFEBEBEB)

private fun path(data: String) = PathParser().parsePathString(data).toPath()

private val ShoeShape by lazy { path("M112 262c-6-30-4-56 8-76l4-104c1-12 10-18 24-18h52c14 0 22 7 23 20l3 74c42 28 92 40 142 48 34 6 48 22 48 56z") }
private val Laces by lazy { path("M236 170l-20 22M264 184l-18 22M294 196l-14 22") }
private val ToeArrow by lazy { path("M392 86v78M364 138l28 30 28-30") }
private val HeelArrow by lazy { path("M60 110v84M32 168l28 30 28-30") }

/** Draws in a space of [width] by [height], as large as fits and in the middle. */
private fun DrawScope.fitted(width: Float, height: Float, draw: DrawScope.() -> Unit) {
    val scale = minOf(size.width / width, size.height / height)
    withTransform({
        translate((size.width - width * scale) / 2, (size.height - height * scale) / 2)
        scale(scale, scale, Offset.Zero)
    }, draw)
}

/** The board on its roll from the side, [tilt] degrees down at the toes. [arrow] = the colour of the push, at the [toes] or the heel. */
@Composable
internal fun BoardScene(
    tilt: () -> Float, foot: Boolean, modifier: Modifier, phone: Boolean = true, arrow: Color? = null, toes: Boolean = true,
) = Canvas(modifier) {
    val top = if (foot) 20f else 170f
    fitted(640f, 370f - top) {
        withTransform({ translate(0f, -top) }) {
            val hub = Offset(320f, 316f)
            drawLine(Graphite.Muted, Offset(20f, 352f), Offset(620f, 352f), 8f, StrokeCap.Round)
            drawCircle(Color(0xFF6D7488), 32f, hub)
            drawCircle(Shoe, 13f, hub)
            rotate(tilt(), hub) {
                drawRoundRect(Wood, Offset(70f, 262f), Size(500f, 22f), CornerRadius(6f))
                drawLine(WoodLight, Offset(80f, 269f), Offset(560f, 269f), 4f)
                if (phone) {
                    drawRoundRect(Graphite.Text, Offset(434f, 246f), Size(122f, 16f), CornerRadius(5f))
                    for (x in listOf(450f, 528f)) drawRect(Orange, Offset(x, 243f), Size(12f, 22f))
                }
                if (foot) {
                    drawPath(ShoeShape, Shoe)
                    drawPath(ShoeShape, Color(0xFF8A91A3), style = Stroke(6f, join = StrokeJoin.Round))
                    drawRect(Sole, Offset(108f, 246f), Size(308f, 16f))
                    drawPath(Laces, Sole, style = Stroke(7f, cap = StrokeCap.Round))
                }
                if (arrow != null) drawPath(if (toes) ToeArrow else HeelArrow, arrow, style = Stroke(16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Where the phone is taped, its long side the way the foot points. */
@Composable
internal fun BoardFromAbove(modifier: Modifier) = Canvas(modifier) {
    fitted(560f, 200f) {
        drawRoundRect(Wood, Offset(10f, 15f), Size(540f, 170f), CornerRadius(12f))
        val sole = path("M40 100c0-30 22-44 60-42 50 2 90-10 150-8 44 2 70 20 70 50s-26 48-70 50c-60 2-100-10-150-8-38 2-60-12-60-42z")
        drawPath(sole, WoodLight)
        drawPath(sole, Color(0xFF7A5630), style = Stroke(5f))
        drawRoundRect(Color(0xFF101114), Offset(350f, 45f), Size(180f, 110f), CornerRadius(14f))
        drawRoundRect(Sole, Offset(350f, 45f), Size(180f, 110f), CornerRadius(14f), Stroke(6f))
        for (x in listOf(372f, 490f)) drawRect(Orange, Offset(x, 34f), Size(18f, 132f))
    }
}

/** A phone with the two pedals on its screen. */
@Composable
internal fun PhoneWithPedals(style: PedalStyle, modifier: Modifier) = Box(modifier.aspectRatio(1.9f), Alignment.Center) {
    Canvas(Modifier.matchParentSize()) {
        val line = size.height * 0.06f
        drawRoundRect(Graphite.Text, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(size.height * 0.13f), Stroke(line))
    }
    Row(Modifier.fillMaxHeight(0.72f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
        PartImage(style.picture(PedalPlate.BRAKE), Modifier.fillMaxHeight(0.66f).aspectRatio(1f / PedalPlate.BRAKE.aspect))
        Spacer(Modifier.fillMaxHeight().aspectRatio(0.3f))
        PartImage(style.picture(PedalPlate.GAS), Modifier.fillMaxHeight().aspectRatio(1f / PedalPlate.GAS.aspect))
    }
}
