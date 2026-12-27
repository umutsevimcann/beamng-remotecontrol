package com.beamng.remotecontrol.ui.dash

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.CarPlace
import com.beamng.remotecontrol.protocol.CarPoint
import com.beamng.remotecontrol.protocol.DamageKind
import com.beamng.remotecontrol.protocol.DamageReport
import com.beamng.remotecontrol.protocol.DamageRow
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.asSp
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The damage screen (mod 2.7+), in the place of the gauges while it is open: the player's own
 * car from above with the damaged parts coloured, the list of faults, speed and gear.
 */

private const val VISIBLE_ROWS = 5

/** Colour-blind mode turns red into a yellow that amber cannot be told from, so light damage is blue there. */
private fun damageColor(heavy: Boolean): Color =
    if (heavy) Graphite.Red else if (Graphite.colorBlind) Graphite.Blue else Graphite.Amber

@Composable
fun DamageArea(report: DamageReport, state: DashState, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val h = maxHeight
        val w = maxWidth
        val gap = h * 0.017f
        // A tall tablet would otherwise get rows far higher than their text is wide.
        val row = minOf((h * 0.70f - gap * 4) / VISIBLE_ROWS, w * 0.09f)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(w * 0.045f), verticalAlignment = Alignment.CenterVertically) {
            DamagedCar(report, state.telemetry.car, Modifier.width(minOf(h * 0.5f, w * 0.33f)).fillMaxHeight())
            Column(Modifier.weight(1f)) {
                Faults(report.rows, row, gap)
                Row(Modifier.fillMaxWidth().height(row * 1.6f), verticalAlignment = Alignment.Bottom) {
                    BigNumber("${state.safeSpeedShown()}", row * 1.45f, Graphite.Text)
                    Spacer(Modifier.width(gap * 2))
                    Text(
                        stringResource(if (state.metricUnits) R.string.unit_kmh else R.string.unit_mph), color = Graphite.Muted,
                        fontSize = (row * 0.36f).asSp(), fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(bottom = row * 0.22f),
                    )
                    Spacer(Modifier.weight(1f))
                    val gear = state.telemetry.gear
                    BigNumber(gear, row * 1.45f * gearScale(gear), Graphite.Orange)
                }
            }
        }
    }
}

private fun DashState.safeSpeedShown(): Int = speed().let { if (it.isFinite()) it.coerceIn(0f, 999f).roundToInt() else 0 }

@Composable
private fun BigNumber(text: String, size: Dp, color: Color) = Text(
    text, color = color, fontSize = size.asSp(), lineHeight = size.asSp(), fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, maxLines = 1,
    // The font's own line is higher than its digits; only the digits need the room.
    modifier = Modifier.wrapContentHeight(unbounded = true),
)

@Composable
private fun Faults(rows: List<DamageRow>, rowHeight: Dp, gap: Dp) {
    val scroll = rememberScrollState()
    val step = with(LocalDensity.current) { (rowHeight + gap).toPx() }
    val hidden = rows.size - VISIBLE_ROWS
    val above by remember(step, hidden) { derivedStateOf { (scroll.value / step).roundToInt().coerceIn(0, hidden.coerceAtLeast(0)) } }
    Row(Modifier.fillMaxWidth().height(rowHeight * VISIBLE_ROWS + gap * (VISIBLE_ROWS - 1)), horizontalArrangement = Arrangement.spacedBy(gap)) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in rows) FaultRow(row, rowHeight)
        }
        if (hidden > 0) {
            Canvas(Modifier.width(gap).fillMaxHeight()) {
                val round = CornerRadius(size.width / 2f)
                drawRoundRect(Graphite.Track, cornerRadius = round)
                val part = VISIBLE_ROWS.toFloat() / rows.size
                val at = if (scroll.maxValue in 1 until Int.MAX_VALUE) scroll.value.toFloat() / scroll.maxValue else 0f
                drawRoundRect(Graphite.Muted, Offset(0f, size.height * (1f - part) * at), Size(size.width, size.height * part), round)
            }
        }
    }
    // Always there, so the speed below does not jump when a sixth fault comes in.
    Row(Modifier.height(rowHeight * 0.72f).padding(start = rowHeight * 0.32f), verticalAlignment = Alignment.CenterVertically) {
        if (hidden > 0) {
            val atEnd = above >= hidden
            Canvas(Modifier.width(rowHeight * 0.34f).height(rowHeight * 0.2f)) {
                val tip = if (atEnd) 0f else size.height
                val path = Path().apply { moveTo(0f, size.height - tip); lineTo(size.width / 2f, tip); lineTo(size.width, size.height - tip) }
                drawPath(path, Graphite.Muted, style = Stroke(size.width * 0.16f, cap = StrokeCap.Round))
            }
            Spacer(Modifier.width(rowHeight * 0.24f))
            FitText(stringResource(R.string.damage_more, "${if (atEnd) hidden else hidden - above}"), rowHeight * 0.4f, Graphite.Muted, maxLines = 1, weight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FaultRow(row: DamageRow, height: Dp) {
    val label = stringResource(row.kind.label)
    val detail = row.place?.let { stringResource(it.label) } ?: row.count.takeIf { it > 1 }?.toString()
    Row(
        Modifier.fillMaxWidth().height(height).background(Graphite.Row, RoundedCornerShape(height * 0.14f)).padding(horizontal = height * 0.3f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = damageColor(row.kind.heavy)
        Canvas(Modifier.width(height * 0.2f).height(height * 0.52f)) {
            val lean = size.height * 0.182f
            drawPath(Path().apply { moveTo(lean, 0f); lineTo(size.width + lean, 0f); lineTo(size.width - lean, size.height); lineTo(-lean, size.height); close() }, color)
        }
        Spacer(Modifier.width(height * 0.3f))
        FitText(if (detail == null) label else stringResource(R.string.damage_detail, label, detail), height * 0.42f, Graphite.Text)
    }
}

// ==================== the car ====================

/** The drawn car, for as long as there is no picture: half its width and length, and its wheels, in its own units. */
private const val DRAWN_HALF_WIDTH = 7.1f
private const val DRAWN_HALF_LENGTH = 17.2f
private val DrawnWheels = listOf(CarPoint(-7.1f, 10f), CarPoint(7.1f, 10f), CarPoint(-7.1f, -9.8f), CarPoint(7.1f, -9.8f))

@Composable
private fun DamagedCar(report: DamageReport, car: CarView?, modifier: Modifier) {
    val halfWidth = car?.let { it.halfWidth / it.unitsPerMetre } ?: DRAWN_HALF_WIDTH
    val halfLength = car?.let { it.halfLength / it.unitsPerMetre } ?: DRAWN_HALF_LENGTH
    val points = car?.info?.wheels ?: DrawnWheels
    Box(modifier) {
        // Wheels lie under the body and look out at its sides.
        Canvas(Modifier.fillMaxSize()) {
            onCar(halfWidth, halfLength) {
                val long = halfLength * 0.15f
                val wide = halfWidth * 0.2f
                points.indices.sortedBy { i -> report.wheels.getOrNull(i)?.let { if (it.heavy) 2 else if (it.any) 1 else 0 } ?: 0 }.forEach { i ->
                    val wheel = report.wheels.getOrNull(i)?.takeIf { report.wheels.size == points.size }
                    val p = points[i]
                    val side = if (p.x < 0f) -1f else 1f
                    // A single wheel in the middle (motorbikes, trikes) stays where it is.
                    val x = if (abs(p.x) < halfWidth * 0.4f) p.x else side * (halfWidth + wide * 0.35f)
                    drawRoundRect(
                        if (wheel?.any == true) damageColor(wheel.heavy) else Graphite.Muted.copy(alpha = 0.6f),
                        Offset(x - wide / 2f, -p.y - long / 2f), Size(wide, long), CornerRadius(wide * 0.35f),
                    )
                }
            }
        }
        // A layer of its own, so the colours stay within the outline of the car.
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            onCar(halfWidth, halfLength) {
                if (car == null) {
                    topCar()
                } else {
                    val side = car.info.sideM
                    withTransform({
                        translate(-side / 2f, -side / 2f)
                        scale(side / car.image.width, side / car.image.height, Offset.Zero)
                    }) {
                        drawImage(car.image, IntOffset.Zero, IntSize(car.image.width, car.image.height), IntOffset.Zero, filterQuality = FilterQuality.Medium)
                    }
                }
                report.body.forEachIndexed { i, level -> if (level > 0) zone(i, level, halfWidth, halfLength) }
            }
        }
    }
}

/** Draws around the middle of the car, nose up, in the car's own units. */
private inline fun DrawScope.onCar(halfWidth: Float, halfLength: Float, crossinline draw: DrawScope.() -> Unit) {
    val k = minOf(size.height / 2f / halfLength, size.width / 2f / (halfWidth * 1.2f))
    withTransform({
        translate(center.x, center.y)
        scale(k, k, Offset.Zero)
    }) { draw() }
}

/** Zone [index] of [DamageReport.body] as a soft patch: two columns, three rows. */
private fun DrawScope.zone(index: Int, level: Int, halfWidth: Float, halfLength: Float) {
    val heavy = level >= DamageReport.HEAVY
    val color = damageColor(heavy)
    val strength = if (heavy) 0.9f else 0.45f + 0.07f * level
    val x = (if (index % 2 == 0) -0.62f else 0.62f) * halfWidth
    val y = (index / 2 - 1) * 0.74f * halfLength
    val patch = Brush.radialGradient(
        0f to color.copy(alpha = strength), 0.45f to color.copy(alpha = strength * 0.75f), 1f to color.copy(alpha = 0f), center = Offset.Zero, radius = 1f,
    )
    withTransform({
        translate(x, y)
        scale(halfWidth * 0.8f, halfLength * 0.52f, Offset.Zero)
    }) { drawCircle(patch, 1f, Offset.Zero, blendMode = BlendMode.SrcAtop) }
}

// ==================== words ====================

private val CarPlace.label: Int
    @StringRes get() = when (this) {
        CarPlace.FRONT_LEFT -> R.string.damage_at_front_left
        CarPlace.FRONT_RIGHT -> R.string.damage_at_front_right
        CarPlace.LEFT -> R.string.damage_at_left
        CarPlace.RIGHT -> R.string.damage_at_right
        CarPlace.REAR_LEFT -> R.string.damage_at_rear_left
        CarPlace.REAR_RIGHT -> R.string.damage_at_rear_right
        CarPlace.FRONT -> R.string.damage_at_front
        CarPlace.REAR -> R.string.damage_at_rear
    }

private val DamageKind.label: Int
    @StringRes get() = when (this) {
        DamageKind.WHEEL_OFF -> R.string.damage_wheel_off
        DamageKind.TIRE -> R.string.damage_tire
        DamageKind.ENGINE -> R.string.damage_engine
        DamageKind.ENGINE_LOCKED -> R.string.damage_locked
        DamageKind.ENGINE_WATER -> R.string.damage_water
        DamageKind.ENGINE_MELTED -> R.string.damage_melted
        DamageKind.GEARBOX -> R.string.damage_gearbox
        DamageKind.CLUTCH -> R.string.damage_clutch
        DamageKind.DRIVETRAIN -> R.string.damage_drivetrain
        DamageKind.RADIATOR -> R.string.damage_radiator
        DamageKind.OIL_PAN -> R.string.damage_oil_pan
        DamageKind.TANK -> R.string.damage_tank
        DamageKind.BATTERY -> R.string.damage_battery
        DamageKind.AIR -> R.string.damage_air
        DamageKind.BRAKE -> R.string.damage_brake
        DamageKind.BODY_HEAVY -> R.string.damage_body_heavy
        DamageKind.HOT -> R.string.damage_hot
        DamageKind.OIL_LOW -> R.string.damage_oil_low
        DamageKind.BRAKE_HOT -> R.string.damage_brake_hot
        DamageKind.GASKET -> R.string.damage_gasket
        DamageKind.BEARINGS -> R.string.damage_bearings
        DamageKind.RINGS -> R.string.damage_rings
        DamageKind.WEAK -> R.string.damage_weak
        DamageKind.TURBO -> R.string.damage_turbo
        DamageKind.OIL_COOLER -> R.string.damage_oil_cooler
        DamageKind.EXHAUST -> R.string.damage_exhaust
        DamageKind.BODY -> R.string.damage_body
    }
