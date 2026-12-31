package com.beamng.remotecontrol.ui.drive

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.protocol.Receivepacket
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.MainButton
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.rememberPart
import com.beamng.remotecontrol.ui.dash.plainDigits
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.asSp
import com.beamng.remotecontrol.ui.theme.tracking
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

// The parts of the drive screen that stay the same whatever dash layout is chosen.

/**
 * The colour of a picture part's shadow at a given strength. Black belongs to the dark
 * ground and to the cabin's leather; on the daylight ground it looks like soot around the
 * part, so there it is a thin cool gray.
 */
@Composable
internal fun partShadow(): (Float) -> Color {
    val dark = Graphite.isDark || LocalPhysicalKeys.current
    return { strength -> if (dark) Color.Black.copy(alpha = strength) else Color(0xFF3A465E).copy(alpha = strength * 0.3f) }
}

/**
 * The shadow of the picture [id], in the picture's own outline: three copies, each a little
 * larger. [lift] 1 = standing free, 0 = lying on the ground, read in the draw phase.
 */
@Composable
internal fun PartShadow(@DrawableRes id: Int, u: Dp, modifier: Modifier, lift: () -> Float = { 1f }) {
    val shadow = partShadow()
    BoxWithConstraints(modifier) {
        val part = rememberPart(id, constraints.maxWidth)
        Canvas(Modifier.matchParentSize()) {
            if (part == null) return@Canvas
            val height = lift()
            val unit = u.toPx()
            for (i in 3 downTo 1) {
                val spread = unit * 0.5f * i * height
                drawImage(
                    part,
                    dstOffset = IntOffset((-spread).roundToInt(), (unit * 1.1f * height - spread).roundToInt()),
                    dstSize = IntSize((size.width + spread * 2f).roundToInt(), (size.height + spread * 1.6f).roundToInt()),
                    colorFilter = ColorFilter.tint(shadow(0.22f)), filterQuality = FilterQuality.Medium,
                )
            }
        }
    }
}

/**
 * Split screen (mod 2.5): a thin strip on both side edges and a chip at the top in the
 * colour the game gives this phone's player, so two phones are never mixed up. Both
 * edges, so it reads the same in a mirrored layout and in both landscape rotations.
 * Draws only; touches go through to the screen underneath.
 */
@Composable
fun PlayerTagOverlay(tag: ModProtocol.PlayerTag) {
    val color = Color(tag.color)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = maxHeight / 100
        Box(Modifier.align(Alignment.CenterStart).width(u * 1.2f).fillMaxHeight().background(color))
        Box(Modifier.align(Alignment.CenterEnd).width(u * 1.2f).fillMaxHeight().background(color))
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = u * 1.2f)
                .background(Graphite.PanelTop.copy(alpha = 0.92f), RoundedCornerShape(50))
                .padding(horizontal = u * 2f, vertical = u * 0.6f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(u * 2.2f).background(color, RoundedCornerShape(50)))
            Spacer(Modifier.width(u * 1.2f))
            Text(
                "P${tag.number}", color = Graphite.Text, fontSize = (u * 2.8f).asSp(), fontWeight = FontWeight.Bold,
            )
            if (tag.name != "P${tag.number}") {
                Spacer(Modifier.width(u * 1.2f))
                Text(tag.name, color = Graphite.Muted, fontSize = (u * 2.6f).asSp(), maxLines = 1)
            }
        }
    }
}

/**
 * Top-left: green dot + "Connected" while telemetry flows, grey otherwise.
 * With [onHelp] set, the grey "No dashboard data" state is a button (marked with
 * a "?") that opens the setup guide at its dashboard chapter.
 */
@Composable
fun StatusChip(connected: Boolean, modLinked: Boolean, u: Dp, modifier: Modifier = Modifier, onHelp: (() -> Unit)? = null, wordsWidth: Dp = u * 34) {
    val helpable = !connected && onHelp != null
    val rowModifier = if (onHelp != null && helpable) {
        modifier.clip(RoundedCornerShape(50)).clickable(onClick = onHelp).padding(horizontal = u * 1.2f, vertical = u * 0.8f)
    } else {
        modifier
    }
    Row(
        rowModifier.height(u * 6.4f).background(Graphite.Row, RoundedCornerShape(u * 1.1f)).padding(end = if (modLinked) 0.dp else u * 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(u * 1.8f))
        Slant(if (connected) Graphite.Green else Graphite.Muted, Modifier.width(u * 1.3f).height(u * 3.2f))
        Spacer(Modifier.width(u * 1.7f))
        FitText(
            stringResource(if (connected) R.string.status_connected else R.string.status_no_telemetry), u * 3.3f,
            if (connected) Graphite.Text else Graphite.Soft, Modifier.widthIn(max = wordsWidth), maxLines = 1,
        )
        if (helpable) {
            Spacer(Modifier.width(u * 1.2f))
            Text("?", color = Graphite.Orange, fontSize = (u * 3.4f).asSp(), fontWeight = FontWeight.Bold)
        }
        if (modLinked) {
            Spacer(Modifier.width(u * 1.8f))
            Box(
                Modifier.fillMaxHeight().background(MainButton, RoundedCornerShape(topEnd = u * 1.1f, bottomEnd = u * 1.1f)).padding(horizontal = u * 1.6f),
                contentAlignment = Alignment.Center,
            ) { Text("Mod", color = Color.White, fontSize = (u * 2.9f).asSp(), fontWeight = FontWeight.Bold) }
        }
    }
}

/** Beside the status chip while something is broken: how much, and the way to the damage screen and back. */
@Composable
fun DamageButton(count: Int, open: Boolean, short: Boolean, u: Dp, onClick: () -> Unit) {
    val spoken = if (open) stringResource(R.string.damage_close) else stringResource(R.string.damage_count, "$count")
    // White on it has to stay readable in both themes.
    val fill = if (open) Color(0xFF4A4F5E) else if (Graphite.colorBlind) Color(0xFF7A5200) else Color(0xFFC62828)
    Row(
        Modifier.height(u * 6.4f).clip(RoundedCornerShape(u * 1.1f)).background(fill)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = spoken }.padding(horizontal = u * 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (open) GameIcon(GameIcon.CLOSE, Color.White, u * 4.4f) else CarOutline(Modifier.width(u * 2.8f).height(u * 4.8f))
        if (!short || !open) {
            Spacer(Modifier.width(u * 1.4f))
            FitText(if (short) "$count" else spoken, u * 3.1f, Color.White, Modifier.widthIn(max = u * 22), maxLines = 1)
        }
    }
}

/** A car from above in a few lines. */
@Composable
private fun CarOutline(modifier: Modifier) = Canvas(modifier) {
    withTransform({ scale(size.width / 22f, size.height / 36f, Offset.Zero) }) {
        val line = Stroke(2.6f, join = StrokeJoin.Round)
        val car = Path().apply {
            moveTo(5f, 3f); quadraticTo(11f, 0f, 17f, 3f); lineTo(19f, 9f); lineTo(19f, 31f); quadraticTo(11f, 36f, 3f, 31f); lineTo(3f, 9f); close()
            moveTo(4f, 12f); quadraticTo(11f, 9f, 18f, 12f)
            moveTo(5f, 26f); quadraticTo(11f, 28f, 17f, 26f)
        }
        drawPath(car, Color.White, style = line)
    }
}

/** The game's slanted mark in [color]. */
@Composable
internal fun Slant(color: Color, modifier: Modifier) = Canvas(modifier) {
    val lean = size.height * 0.182f
    drawPath(Path().apply { moveTo(lean, 0f); lineTo(size.width + lean, 0f); lineTo(size.width - lean, size.height); lineTo(-lean, size.height); close() }, color)
}

/** Dashboard warning lights, lit from the game's showLights bits. */
@Composable
fun WarningRow(telemetry: TelemetryUiState, u: Dp, modifier: Modifier = Modifier) {
    val spoken = listOf(
        Receivepacket.INDEX_FULLBEAM to stringResource(R.string.warn_highbeam),
        Receivepacket.INDEX_HANDBRAKE to stringResource(R.string.mod_key_handbrake),
        Receivepacket.INDEX_ABS to "ABS",
        Receivepacket.INDEX_TC to stringResource(R.string.warn_tc),
        Receivepacket.INDEX_OILWARN to stringResource(R.string.warn_oil),
        Receivepacket.INDEX_BATTERY to stringResource(R.string.warn_battery),
    ).filter { telemetry.lights[it.first] }.joinToString { it.second }
    val items = listOf(
        Triple(KeyGlyph.SIGNAL_LEFT, Receivepacket.INDEX_SIGNAL_L, Graphite.Green),
        Triple(KeyGlyph.HEADLIGHTS, Receivepacket.INDEX_FULLBEAM, Graphite.Blue),
        Triple(KeyGlyph.HANDBRAKE, Receivepacket.INDEX_HANDBRAKE, Graphite.Red),
        Triple(KeyGlyph.ABS, Receivepacket.INDEX_ABS, Graphite.Amber),
        Triple(KeyGlyph.STABILITY, Receivepacket.INDEX_TC, Graphite.Amber),
        Triple(KeyGlyph.OIL, Receivepacket.INDEX_OILWARN, Graphite.Red),
        Triple(KeyGlyph.BATTERY, Receivepacket.INDEX_BATTERY, Graphite.Red),
        Triple(KeyGlyph.SIGNAL_RIGHT, Receivepacket.INDEX_SIGNAL_R, Graphite.Green),
    )
    val unlit = if (LocalPhysicalKeys.current) Color(0xFF63676D) else Graphite.Off
    Row(modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        for ((glyph, index, color) in items) {
            val on = telemetry.lights[index]
            Canvas(Modifier.size(u * 5.6f)) { drawGlyph(glyph, if (on) color else unlit) }
        }
    }
}

/** How far the steering is turned, -1..1, as a bar growing from the centre mark. */
@Composable
fun SteerBar(value: () -> Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val barH = size.height * 0.30f
        val y = (size.height - barH) / 2f
        drawRoundRect(Graphite.Track, Offset(0f, y), Size(size.width, barH), CornerRadius(barH * 0.25f))
        val mid = size.width / 2f
        val v = value() // read while drawing: a per-frame value redraws, it doesn't recompose
        val len = (if (v.isFinite()) v else 0f).coerceIn(-1f, 1f) * mid
        drawRect(Graphite.Orange, Offset(if (len >= 0) mid else mid + len, y), Size(abs(len), barH))
        val w = size.height * 0.11f
        val lean = size.height * 0.182f
        drawPath(Path().apply { moveTo(mid + lean - w, 0f); lineTo(mid + lean + w, 0f); lineTo(mid - lean + w, size.height); lineTo(mid - lean - w, size.height); close() }, Graphite.Text)
    }
}

/**
 * Dashboard-only mode: what the game is applying (throttle / brake / clutch echo),
 * since the phone isn't the one driving.
 */
@Composable
fun EchoBars(telemetry: TelemetryUiState, u: Dp, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(u * 3), verticalAlignment = Alignment.Bottom) {
        EchoBar(stringResource(R.string.drive_thr), telemetry.throttleEcho, Graphite.Orange, u)
        EchoBar(stringResource(R.string.drive_brk), telemetry.brakeEcho, Graphite.Red, u)
        EchoBar(stringResource(R.string.drive_clt), telemetry.clutchEcho, Graphite.Blue, u)
    }
}

@Composable
private fun EchoBar(label: String, value: Float, color: Color, u: Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.width(u * 3).height(u * 46).background(Graphite.Track, RoundedCornerShape(50)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val f = if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().fillMaxHeight(f).background(color, RoundedCornerShape(50)))
        }
        Spacer(Modifier.height(u * 1.4f))
        Text(label, color = Graphite.Muted, fontSize = (u * 2.3f).asSp(), fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Non-intrusive top banner shown when the game/mod stops replying for several seconds.
 * Stays out of the steering/pedal zones and auto-hides the moment packets resume.
 */
@Composable
fun ConnectionBanner(onDisconnect: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val u = maxHeight / 100
        val shape = RoundedCornerShape(50)
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = u * 2.5f)
                .background(Graphite.PanelTop.copy(alpha = 0.95f), shape)
                .border(1.5.dp, Graphite.Red.copy(alpha = 0.85f), shape)
                .padding(start = u * 2.6f, end = u * 1.6f, top = u * 1.1f, bottom = u * 1.1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(u * 2.2f).background(Graphite.Red, RoundedCornerShape(50)))
            Spacer(Modifier.width(u * 1.6f))
            Text(
                stringResource(R.string.banner_reconnecting),
                color = Graphite.Text, fontSize = (u * 2.9f).asSp(), fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            Spacer(Modifier.width(u * 2.2f))
            Text(
                stringResource(R.string.banner_disconnect),
                color = Graphite.OnOrange, fontSize = (u * 2.6f).asSp(), fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Graphite.Red)
                    .clickable(onClick = onDisconnect)
                    .padding(horizontal = u * 2.4f, vertical = u * 0.7f),
            )
        }
    }
}

/**
 * Compact circular G-force ball meter (2G outer ring, 1G inner ring) with a short
 * fading trail behind the live ball (GT7/Forza MFD style). A tap forgets the maximum:
 * after a crash it says nothing about the driving any more.
 */
@Composable
fun GForceMeter(gLat: Float, gLong: Float, gPeak: Float, u: Dp, modifier: Modifier = Modifier, onResetPeak: () -> Unit = {}) {
    val safeLat = if (gLat.isFinite()) gLat else 0f
    val safeLong = if (gLong.isFinite()) gLong else 0f
    val totalG = hypot(safeLat, safeLong)
    val safePeak = if (gPeak.isFinite()) gPeak else 0f
    val trail = remember { ArrayDeque<Pair<Float, Float>>(12) }
    LaunchedEffect(safeLat, safeLong) {
        if (trail.size >= 10) trail.removeFirst()
        trail.addLast(safeLat to safeLong)
    }
    Column(
        modifier
            .clip(RoundedCornerShape(u * 1.1f))
            .background(Graphite.Row)
            .clickable(onClick = onResetPeak)
            .padding(u * 1.6f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.drive_gforce),
            color = Graphite.Muted, fontSize = (u * 2.1f).asSp(), fontWeight = FontWeight.Bold, letterSpacing = tracking(0.14f),
        )
        Spacer(Modifier.height(u * 0.8f))
        Canvas(Modifier.size(u * 20)) {
            val r = size.minDimension / 2f - 3f
            val c = center
            // Outer 2G ring & inner 1G ring.
            drawCircle(Graphite.Track, r, c, style = Stroke(2f))
            drawCircle(Graphite.Edge, r * 0.5f, c, style = Stroke(1.5f))
            // Crosshair.
            drawLine(Graphite.Edge, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5f)
            drawLine(Graphite.Edge, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5f)
            val maxG = 2f
            fun toPoint(lx: Float, ly: Float): Offset {
                val mag = hypot(lx, ly)
                val sc = if (mag > maxG) maxG / mag else 1f
                return Offset(c.x + (lx * sc / maxG) * r, c.y + (-ly * sc / maxG) * r)
            }
            // Fading trail dots behind the live G-ball.
            val n = trail.size
            trail.forEachIndexed { i, (tx, ty) ->
                if (i < n - 1) {
                    val frac = (i + 1).toFloat() / n
                    drawCircle(Graphite.Amber.copy(alpha = frac * 0.45f), r * (0.04f + 0.05f * frac), toPoint(tx, ty))
                }
            }
            val dotPos = toPoint(safeLat, safeLong)
            val dotColor = if (totalG >= 1.2f) Graphite.Red else Graphite.Orange
            drawCircle(dotColor.copy(alpha = 0.25f), r * 0.22f, dotPos)
            drawCircle(dotColor, r * 0.12f, dotPos)
        }
        Spacer(Modifier.height(u * 0.8f))
        Text(
            plainDigits("%.1fG".format(totalG)),
            color = Graphite.Text, fontSize = (u * 3.1f).asSp(), fontWeight = FontWeight.Bold,
        )
        Text(
            plainDigits("MAX %.1f".format(safePeak)),
            color = Graphite.Muted, fontSize = (u * 2.0f).asSp(), fontWeight = FontWeight.SemiBold,
        )
    }
}
