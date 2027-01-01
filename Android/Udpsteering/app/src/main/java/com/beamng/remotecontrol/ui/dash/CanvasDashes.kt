package com.beamng.remotecontrol.ui.dash

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/*
 * Four layouts, each its own idea of a dashboard: Retro (an eighties display), Cockpit
 * (aircraft tapes), Drift (the car from above) and Telemetry (a rolling graph).
 */

// ==================== Retro ====================

/** A lit glass panel: its colours are those of its phosphor, by night and by day. */
private val Glass = Color(0xFF030807)
private val Teal = Color(0xFF5CF7D2)
private val AmberGlow = Color(0xFFFFB347)
private val RedGlow get() = if (Graphite.colorBlind) Color(0xFFFFF05A) else Color(0xFFFF5340)

private const val UNLIT = 0.11f
private const val REV_BARS = 48
private const val DIGIT_W = 18f
private const val DIGIT_H = 30f
private const val SMALL_W = 9f
private const val SMALL_H = 22f

/** Seven-segment patterns, bits a b c d e f g from the top bar on. Letters as a display of that time writes them. */
private fun segmentsOf(c: Char): Int? = when (c) {
    '0' -> 0b1111110
    '1' -> 0b0110000
    '2' -> 0b1101101
    '3' -> 0b1111001
    '4' -> 0b0110011
    '5', 'S' -> 0b1011011
    '6' -> 0b1011111
    '7' -> 0b1110000
    '8' -> 0b1111111
    '9' -> 0b1111011
    'N' -> 0b0010101
    'R' -> 0b0000101
    'P' -> 0b1100111
    'D' -> 0b0111101
    'A' -> 0b1110111
    ' ' -> 0
    else -> null
}

/** The lit and the unlit segments of one digit, as outlines at the origin. */
private class Glyph(val lit: Path, val unlit: Path)

/** Digits of [w] x [h] units, each built when it is first shown. */
private class DigitSet(private val w: Float, private val h: Float) {
    private val glyphs = HashMap<Int, Glyph>()

    fun glyph(bits: Int) = glyphs.getOrPut(bits) {
        Glyph(outline { bits shr (6 - it) and 1 == 1 }, outline { bits shr (6 - it) and 1 == 0 })
    }

    private inline fun outline(wanted: (Int) -> Boolean): Path {
        val path = Path()
        for (i in 0..6) if (wanted(i)) path.addSegment(i)
        return path
    }

    private fun Path.addSegment(i: Int) {
        val t = w * 0.17f
        val e = t / 2f
        val gap = t * 0.12f
        val m = h / 2f
        when (i) {
            0 -> flat(e, e, gap)
            1 -> upright(w - e, e, m, e, gap)
            2 -> upright(w - e, m, h - e, e, gap)
            3 -> flat(h - e, e, gap)
            4 -> upright(e, m, h - e, e, gap)
            5 -> upright(e, e, m, e, gap)
            else -> flat(m, e, gap)
        }
    }

    private fun Path.flat(y: Float, e: Float, gap: Float) = shape(
        gap + e, y, 2 * e + gap, y - e, w - 2 * e - gap, y - e, w - gap - e, y, w - 2 * e - gap, y + e, 2 * e + gap, y + e,
    )

    private fun Path.upright(x: Float, a: Float, b: Float, e: Float, gap: Float) = shape(
        x, a + gap + e, x + e, a + 2 * e + gap, x + e, b - 2 * e - gap, x, b - gap - e, x - e, b - 2 * e - gap, x - e, a + 2 * e + gap,
    )

    /** Adds a closed outline of x, y pairs, leaning to the right like the digits of a real display. */
    private fun Path.shape(vararg points: Float) {
        for (i in points.indices step 2) {
            val x = points[i] + (h - points[i + 1]) * 0.09f
            if (i == 0) moveTo(x, points[1]) else lineTo(x, points[i + 1])
        }
        close()
    }
}

private val LargeDigits = DigitSet(DIGIT_W, DIGIT_H)
private val SmallDigits = DigitSet(SMALL_W, SMALL_H)

private val WideGlow = Stroke(3.2f, join = StrokeJoin.Round)
private val TightGlow = Stroke(1.4f, join = StrokeJoin.Round)

private fun Board.segments(bits: Int, digits: DigitSet, x: Float, y: Float, color: Color) = translate(x, y) {
    val glyph = digits.glyph(bits)
    drawPath(glyph.unlit, color, alpha = 0.07f)
    if (bits != 0) {
        drawPath(glyph.lit, color, alpha = 0.10f, style = WideGlow)
        drawPath(glyph.lit, color, alpha = 0.20f, style = TightGlow)
        drawPath(glyph.lit, color)
    }
}

/** A lit block with a little light around it. */
private fun Board.glowing(x: Float, y: Float, w: Float, h: Float, color: Color) {
    rect(x - 0.9f, y - 0.9f, w + 1.8f, h + 1.8f, color.copy(alpha = 0.10f))
    rect(x - 0.4f, y - 0.4f, w + 0.8f, h + 0.8f, color.copy(alpha = 0.18f))
    rect(x, y, w, h, color)
}

/** One dark line in every unit of height, the grid of the glass. */
private val Scanlines = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.22f), 0.28f to Color.Black.copy(alpha = 0.22f), 0.28f to Color.Transparent, 1f to Color.Transparent,
    startY = 0f, endY = 1f, tileMode = TileMode.Repeated,
)

private class Tank(val x: Float, val color: Color)

private val FuelTank = Tank(8f, Teal)
private val HeatTank = Tank(76f, AmberGlow)
private const val BLOCKS = 14
private const val TANK_W = 40f

/** "Retro": an eighties digital dash. A climbing bar-graph tachometer and seven-segment digits. */
@Composable
fun RetroDash(state: DashState, modifier: Modifier = Modifier) = Instrument(state, modifier, RetroFace, RetroLive)

private fun revBarX(p: Float) = 7f + p * 126f - 0.9f
private fun revBarH(p: Float) = 8f + 26f * p.pow(1.7f)

private val RetroFace: Sketch = { v, words ->
    drawRoundRect(Glass, Offset(1f, 1f), Size(138f, 98f), CornerRadius(4f))
    for (i in 0 until REV_BARS) {
        val p = (i + 0.5f) / REV_BARS
        val h = revBarH(p)
        rect(revBarX(p), 38f - h, 1.8f, h, (if (p >= v.redFraction) RedGlow else Teal).copy(alpha = UNLIT))
    }
    v.scale.eachThousand { k, at -> text("$k", 7f + at * 126f, 43.5f, 4.8f, if (at >= v.redFraction) RedGlow else Teal) }
    text(words.rpmX1000, 7f, 7.5f, 4f, Teal.copy(alpha = 0.7f), align = Paint.Align.LEFT, room = 60f)

    val unit = minOf(width(words.unitSmall, 5.6f), 20f)
    text(words.unitSmall, 80f, 77f, 5.6f, Teal, align = Paint.Align.LEFT, room = 20f)
    // A long word for the gear goes one line up, where it has the unit's room as well.
    val beside = 111f - (80f + unit + 3f)
    val lifted = width(words.gear, 5f) > beside * 1.2f
    text(words.gear, 111f, if (lifted) 69.5f else 77f, 5f, AmberGlow, align = Paint.Align.RIGHT, room = if (lifted) 30f else beside)

    for ((tank, name) in listOf(FuelTank to words.fuel, HeatTank to words.temp)) {
        for (i in 0 until BLOCKS) block(tank, i, tank.color.copy(alpha = UNLIT))
        text(name, tank.x + TANK_W + 2f, 90.5f, 4.6f, tank.color, align = Paint.Align.LEFT, room = if (tank === FuelTank) 23f else 17f)
    }
}

private val RetroLive: Sketch = { v, _ ->
    if (!v.overRev || v.blinkOn) {
        for (i in 0 until REV_BARS) {
            val p = (i + 0.5f) / REV_BARS
            if (p > v.rpmFraction) break
            val h = revBarH(p)
            glowing(revBarX(p), 38f - h, 1.8f, h, if (p >= v.redFraction) RedGlow else Teal)
        }
    }
    var rest = v.speed.roundToInt()
    for (i in 2 downTo 0) {
        val bits = if (i == 2 || rest > 0) segmentsOf('0' + rest % 10) ?: 0 else 0
        segments(bits, LargeDigits, 10f + i * 23f, 50f, Teal)
        rest /= 10
    }
    val gear = v.gear
    val gearColor = if (v.overRev) RedGlow else AmberGlow
    if (gear.length !in 1..2 || gear.any { segmentsOf(it) == null }) {
        text(gear, 123f, 65f, 22f * gearScale(gear), gearColor, heavy = true, room = 22f)
    } else if (gear.length == 1) {
        segments(segmentsOf(gear[0]) ?: 0, LargeDigits, 114f, 50f, gearColor)
    } else {
        for (i in 0..1) segments(segmentsOf(gear[i]) ?: 0, SmallDigits, 113f + i * 11.5f, 58f, gearColor)
    }
    level(FuelTank, v.fuel, v.lowFuel, v.blinkOn)
    level(HeatTank, v.tempFraction, v.hot, v.blinkOn)

    // Below three pixels a line the grid would only shimmer.
    if (k >= 3f) drawRoundRect(Scanlines, Offset(1f, 1f), Size(138f, 98f), CornerRadius(4f))
}

private const val BLOCK_STEP = TANK_W / BLOCKS

private fun Board.block(tank: Tank, i: Int, color: Color) = rect(tank.x + i * BLOCK_STEP, 88f, BLOCK_STEP - 0.8f, 5f, color)

private fun Board.level(tank: Tank, fraction: Float, alarm: Boolean, blinkOn: Boolean) {
    if (alarm && !blinkOn) return
    for (i in 0 until BLOCKS) {
        // An empty tank still has one block to blink with.
        if (i / BLOCKS.toFloat() >= fraction && !(alarm && i == 0)) break
        glowing(tank.x + i * BLOCK_STEP, 88f, BLOCK_STEP - 0.8f, 5f, if (alarm) RedGlow else tank.color)
    }
}

// ==================== Cockpit ====================

private const val TAPE_W = 25f
private const val TAPE_TOP = 12f
private const val TAPE_H = 80f
private const val TAPE_MID = 52f
private const val SPEED_TAPE = 4f
private const val REV_TAPE = 111f

private val EngineSpots = listOf(floatArrayOf(52f, 88f), floatArrayOf(49f, 70f, 91f))

/** The cyan captions of a glass cockpit; on a pale ground they need the darker blue. */
private val captionBlue get() = if (Graphite.isDark) Color(0xFF35D6FF) else Graphite.Blue
private val windowFill get() = if (Graphite.isDark) Color.Black else Color.White

/** The notched frame around a tape's present value, for the speed tape; the rev tape has its mirror image. */
private fun windowFrame(notch: Float, inner: Float, outer: Float) = Path().apply {
    moveTo(notch, TAPE_MID)
    lineTo(inner, TAPE_MID - 3f)
    lineTo(inner, TAPE_MID - 6.5f)
    lineTo(outer, TAPE_MID - 6.5f)
    lineTo(outer, TAPE_MID + 6.5f)
    lineTo(inner, TAPE_MID + 6.5f)
    lineTo(inner, TAPE_MID + 3f)
    close()
}

private val SpeedWindow = windowFrame(28f, 25f, 2f)
private val RevWindow = windowFrame(112f, 115f, 138f)
private val WindowEdge = Stroke(0.7f)
private val SlipCaret = Path().apply {
    moveTo(70f, 23f)
    lineTo(67f, 17.5f)
    lineTo(73f, 17.5f)
    close()
}

/** "Cockpit": an airliner's display. A speed tape, a rev tape and the slip angle on a compass arc. */
@Composable
fun CockpitDash(state: DashState, modifier: Modifier = Modifier) = Instrument(state, modifier, CockpitFace, CockpitLive)

private val CockpitFace: Sketch = { v, words ->
    for (x in floatArrayOf(SPEED_TAPE, REV_TAPE)) rect(x, TAPE_TOP, TAPE_W, TAPE_H, Graphite.Track)
    textWithin(words.unitSmall, SPEED_TAPE + TAPE_W / 2f, 6.5f, 4.6f, captionBlue, 1f, 42f)
    textWithin(words.rpm + " ×100", REV_TAPE + TAPE_W / 2f, 6.5f, 4.6f, captionBlue, 98f, 139f)
    text(words.drift, 70f, 5f, 4.2f, captionBlue, room = 26f)
    arc(70f, 66f, 42f, 218f, 322f, 0.7f, Graphite.Text)

    val spots = EngineSpots[if (v.hasTurbo) 1 else 0]
    engine(spots[0], words.fuel, 0f, v.lowFuelFraction)
    engine(spots[1], words.temp, v.hotFraction, 1f)
    if (v.hasTurbo) engine(spots[2], words.boost, 1f, 1f)
}

/** The scale of a small engine gauge, its red zone and its name. */
private fun Board.engine(x: Float, name: String, redFrom: Float, redTo: Float) {
    arc(x, 82f, 9f, 180f, 360f, 1.1f, Graphite.Muted)
    arc(x, 82f, 9f, 180f + 180f * redFrom, 180f + 180f * redTo, 1.8f, Graphite.Red)
    text(name, x, 94.5f, 4.2f, captionBlue, room = 20f)
}

private val CockpitLive: Sketch = { v, words ->
    tape(SPEED_TAPE, v.speed, 0.8f, 10, Float.POSITIVE_INFINITY, left = true)
    tape(REV_TAPE, v.rpm / 100f, 1.5f, 5, v.scale.redline / 100f, left = false)
    for (frame in arrayOf(SpeedWindow, RevWindow)) {
        drawPath(frame, windowFill)
        drawPath(frame, Graphite.Text, style = WindowEdge)
    }
    text(v.speedText, 13.5f, TAPE_MID, 8.6f, Graphite.Text, heavy = true, room = 21f)
    text("${(v.rpm / 100f).roundToInt()}", 126.5f, TAPE_MID, 8.6f, if (v.overRev) Graphite.Red else Graphite.Text, heavy = true, room = 21f)

    // The compass turns under a fixed caret.
    val slip = (v.driftSigned ?: 0f).coerceIn(-60f, 60f)
    val c = Offset(70f, 66f)
    for (tick in -18..18) {
        val a = 270f + (tick * 10f - slip) * 0.9f
        val off = abs(a - 270f)
        if (off > 52f) continue
        val major = tick % 3 == 0
        drawLine(Graphite.Text, polar(c, 42f, a), polar(c, if (major) 38f else 39.8f, a), 0.7f)
        if (major && off < 40f) {
            val p = polar(c, 34f, a)
            text("${abs(tick * 10)}", p.x, p.y, 4.8f, Graphite.Text)
        }
    }
    val driftColor = if (v.drift != null) Graphite.Amber else Graphite.Muted
    drawPath(SlipCaret, driftColor)
    text(v.driftText, 70f, 12f, 7f, driftColor, heavy = true)

    text(v.gear, 70f, 54f, 24f * gearScale(v.gear), if (v.overRev) Graphite.Red else Graphite.Text, heavy = true)
    v.timer?.let { text("${words.timer}  ${words.twoDecimals(it)}", 70f, 69f, 4.8f, Graphite.Text, room = 60f) }

    val spots = EngineSpots[if (v.hasTurbo) 1 else 0]
    val normal = if (v.connected) Graphite.Green else Graphite.Muted
    engineHand(spots[0], v.fuel, words.fuelText(v), v.alarm(v.lowFuel, normal))
    engineHand(spots[1], v.tempFraction, v.tempText, v.alarm(v.hot, normal))
    if (v.hasTurbo) engineHand(spots[2], v.turboFraction, words.turboText(v), Graphite.Green)
}

private fun Board.engineHand(x: Float, fraction: Float, value: String, color: Color) {
    val tip = polar(Offset(x, 82f), 9f, 180f + 180f * fraction)
    line(x, 82f, tip.x, tip.y, 1f, Graphite.Text, round = true)
    text(value, x, 88f, 6.2f, color, heavy = true, room = 20f)
}

/** The scale that slides behind the window: [perUnit] field units for one of the value's, a mark at every [every]. */
private fun Board.tape(x: Float, value: Float, perUnit: Float, every: Int, redFrom: Float, left: Boolean) {
    val reach = TAPE_H / 2f / perUnit
    val edge = if (left) x + TAPE_W else x
    val inward = if (left) -1f else 1f
    clipRect(x, TAPE_TOP, x + TAPE_W, TAPE_TOP + TAPE_H) {
        val first = floor((value - reach) / every).toInt().coerceAtLeast(0)
        for (i in first..ceil((value + reach) / every).toInt()) {
            val at = i * every
            val y = TAPE_MID + (value - at) * perUnit
            val major = i % 2 == 0
            val color = if (at >= redFrom) Graphite.Red else Graphite.Text
            this@tape.line(edge, y, edge + inward * (if (major) 4f else 2.5f), y, 0.7f, color)
            if (major) this@tape.text("$at", edge + inward * 6f, y, 5.6f, color, align = if (left) Paint.Align.RIGHT else Paint.Align.LEFT)
        }
    }
}

// ==================== Drift ====================

private const val FAN_X = 70f
private const val FAN_Y = 78f
private const val FAN_R = 60f
private const val FAN_EDGE = 70
private const val CAR_Y = 62f
private const val REV_LEFT = 30f
private const val REV_RIGHT = 133f

/** The most the car is turned; past it the game's angle means reversing. */
private const val MAX_TURN = 120f
/** The rear wheels of the drawn car, from its middle. */
private const val REAR_X = 7.1f
private const val REAR_Y = 9.8f
/** Below this slip the tyres still grip and leave no rubber; from the second on the marks are at full strength. */
private const val SKID_FROM = 6f
private const val SKID_FULL = 20f

private fun skid(color: Color) = Brush.verticalGradient(listOf(color.copy(alpha = 0.5f), color.copy(alpha = 0f)), CAR_Y, 98f)

private val NightSkid = skid(Color(0xFF8E949D))
private val DaySkid = skid(Color(0xFF33363B))
private val SkidStroke = Stroke(1.5f)
private val SkidPath = Path()

/**
 * "Drift": the car seen from above. Up is where it travels, so the car turns with the
 * slide, and the fan lights up on the side its nose points to.
 */
@Composable
fun DriftDash(state: DashState, modifier: Modifier = Modifier) {
    Instrument(state, modifier, DriftFace, DriftLive) { v ->
        val type = rememberType()
        val turn = rememberTurn(v)
        val turned = Modifier.graphicsLayer {
            val pivot = fieldPoint(size, FAN_X, CAR_Y)
            transformOrigin = TransformOrigin(pivot.x / size.width.coerceAtLeast(1f), pivot.y / size.height.coerceAtLeast(1f))
            rotationZ = turn.value
        }
        val car = v.car
        if (car != null) {
            RealCar(car, { v.carLive }, FAN_X, CAR_Y, turn, turned)
        } else {
            // Under the car: the rubber lies on the road.
            Canvas(Modifier.fillMaxSize()) { onField(type) { skidMarks(turn.value) } }
            // The car is recorded once; a slide only turns its layer.
            Canvas(Modifier.fillMaxSize().then(turned)) { onField(type) { translate(FAN_X, CAR_Y) { topCar() } } }
        }
        BrakeGlow({ v.brakes }, car, FAN_X, CAR_Y, turn, v.metric, stringResource(R.string.brake_gone))
    }
}

/** Where the nose points, in degrees clockwise from the way the car travels. */
private fun Reading.turn() = -(driftSigned ?: 0f).coerceIn(-MAX_TURN, MAX_TURN)

/**
 * [turn], followed almost at once during a slide. When the game stops giving an angle (too slow,
 * or spun round) the car swings back to straight at a calmer pace.
 */
@Composable
private fun rememberTurn(v: Reading): State<Float> {
    val shown = remember(v) { Animatable(v.turn()) }
    LaunchedEffect(shown) {
        snapshotFlow { v.driftSigned }.collectLatest { slip ->
            val stiffness = if (slip == null) Spring.StiffnessMediumLow else Spring.StiffnessHigh
            shown.animateTo(v.turn(), spring(stiffness = stiffness, visibilityThreshold = 0.1f))
        }
    }
    return shown.asState()
}

private fun Board.fanBlock(from: Int, color: Color) = arc(FAN_X, FAN_Y, FAN_R, 270.3f + from, 271.7f + from, 5f, color)

private val DriftFace: Sketch = { v, words ->
    for (d in -FAN_EDGE until FAN_EDGE step 2) fanBlock(d, Graphite.Track)
    for (d in -60..60 step 30) {
        val p = polar(Offset(FAN_X, FAN_Y), FAN_R - 7f, 270f + d)
        text("${abs(d)}", p.x, p.y, 5f, Graphite.Muted)
    }
    line(REV_LEFT, 5f, REV_RIGHT, 5f, 0.9f, Graphite.Track, round = true)
    line(REV_LEFT + (REV_RIGHT - REV_LEFT) * v.redFraction, 5f, REV_RIGHT, 5f, 0.9f, Graphite.Red.copy(alpha = 0.5f), round = true)
    for (x in floatArrayOf(7f, 133f)) line(x, 34f, x, 88f, 3.2f, Graphite.Track, round = true)
    textWithin(words.brake, 7f, 96f, 4.2f, Graphite.Muted, 1f, 18.5f)
    textWithin(words.gas, 133f, 96f, 4.2f, Graphite.Muted, 121.5f, 139f)
    text(words.unitSmall, 30f, 77f, 4.8f, Graphite.Muted, room = 30f)
}

private val DriftLive: Sketch = { v, words ->
    val f = v.rpmFraction
    if (f > 0f) line(REV_LEFT, 5f, REV_LEFT + (REV_RIGHT - REV_LEFT) * f, 5f, 2.2f, if (v.overRev) Graphite.Red else Graphite.Text, round = true)

    val turn = v.turn()
    for (d in 0 until FAN_EDGE step 2) {
        if (d >= abs(turn)) break
        val color = if (d < 15) Graphite.Text else if (d < 45) Graphite.Amber else Graphite.Red
        fanBlock(if (turn > 0f) d else -d - 2, color)
    }

    text(v.driftText, 110f, 88f, 17f, if (v.drift != null) Graphite.Amber else Graphite.Muted, heavy = true, room = 42f)
    text(v.driftBest?.let { words.bestDrift(it) } ?: words.drift, 110f, 77f, 4.8f, Graphite.Muted, room = 40f)
    text(v.speedText, 30f, 88f, 17f, Graphite.Text, heavy = true, room = 42f)
    text(v.gear, 16f, 13f, 15f * gearScale(v.gear), if (v.overRev) Graphite.Red else Graphite.Orange, heavy = true)
    pedal(7f, v.brake, Graphite.Red)
    pedal(133f, v.throttle, Graphite.Green)
}

private fun Board.pedal(x: Float, value: Float, color: Color) {
    if (value > 0.02f) line(x, 88f - 54f * value, x, 88f, 3.2f, color, round = true)
}

/** The rubber the rear tyres leave: back along the way the car came, with a slight bend to the inside of the corner. */
private fun Board.skidMarks(turn: Float) {
    val strength = ((abs(turn) - SKID_FROM) / (SKID_FULL - SKID_FROM)).coerceIn(0f, 1f)
    if (strength == 0f) return
    val a = Math.toRadians(turn.toDouble())
    val sin = sin(a).toFloat()
    val cos = cos(a).toFloat()
    val bend = turn.coerceIn(-45f, 45f) * 0.12f
    SkidPath.rewind()
    for (wheel in floatArrayOf(-REAR_X, REAR_X)) {
        val x = FAN_X + wheel * cos - REAR_Y * sin
        val y = CAR_Y + wheel * sin + REAR_Y * cos
        SkidPath.moveTo(x, y)
        SkidPath.quadraticTo(x, (y + 98f) / 2f, x + bend, 98f)
    }
    drawPath(SkidPath, if (Graphite.isDark) NightSkid else DaySkid, alpha = strength, style = SkidStroke)
}

// ==================== Telemetry ====================

private const val PLOT_X = 12f
private const val PLOT_W = 100f
private const val PLOT_END = PLOT_X + PLOT_W
private const val UPPER_Y = 10f
private const val UPPER_H = 51f
private const val LOWER_Y = 73f
private const val LOWER_H = 18f

private const val HISTORY_SAMPLES = 160
private const val HISTORY_PERIOD_MS = 62L // ten seconds across the graph

private val TraceStroke = Stroke(0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun speedAxis(metric: Boolean) = if (metric) 240 else 160

/** One value over the last ten seconds, 0..1, and its line on the graph. */
private class Trace(private val y: Float, private val h: Float, private val filled: Boolean) {
    private val samples = FloatArray(HISTORY_SAMPLES)
    val line = Path()
    val area = Path()

    fun fill(value: (Int) -> Float) {
        for (i in samples.indices) samples[i] = value(i)
        draw()
    }

    fun push(value: Float) {
        samples.copyInto(samples, 0, 1)
        samples[HISTORY_SAMPLES - 1] = value
        draw()
    }

    private fun draw() {
        line.trace()
        if (!filled) return
        area.trace()
        area.lineTo(PLOT_END, y + h)
        area.lineTo(PLOT_X, y + h)
        area.close()
    }

    private fun Path.trace() {
        rewind()
        for (i in samples.indices) {
            val px = PLOT_X + PLOT_W * i / (HISTORY_SAMPLES - 1f)
            val py = y + h * (1f - samples[i])
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
    }
}

private class History {
    val rpm = Trace(UPPER_Y, UPPER_H, filled = false)
    val speed = Trace(UPPER_Y, UPPER_H, filled = false)
    val throttle = Trace(LOWER_Y, LOWER_H, filled = true)
    val brake = Trace(LOWER_Y, LOWER_H, filled = true)
    /** Counts the samples, so that the graph redraws with each. */
    var tick by mutableIntStateOf(0)

    private fun DashState.revs() = (safeRpm() / rpmScale.max).unit()
    private fun DashState.pace() = (speed() / speedAxis(metricUnits)).unit()
    private fun Float.unit() = if (isFinite()) coerceIn(0f, 1f) else 0f

    /** A flat line at the present values, not a ramp up from zero. */
    fun start(s: DashState) {
        val rpmNow = s.revs()
        val speedNow = s.pace()
        rpm.fill { rpmNow }
        speed.fill { speedNow }
        throttle.fill { s.telemetry.throttleEcho.unit() }
        brake.fill { s.telemetry.brakeEcho.unit() }
    }

    fun push(s: DashState) {
        rpm.push(s.revs())
        speed.push(s.pace())
        throttle.push(s.telemetry.throttleEcho.unit())
        brake.push(s.telemetry.brakeEcho.unit())
        tick++
    }

    /** Three gear changes and a touch of the brake, ending at the present values: the picture of a drive. */
    fun example(s: DashState) {
        val rpmNow = s.revs()
        val speedNow = s.pace()
        val last = HISTORY_SAMPLES - 1f
        fun gearTime(i: Int) = (i / last * 3.4f) % 1f
        rpm.fill { (rpmNow + 0.35f * (gearTime(it) - gearTime(HISTORY_SAMPLES - 1))).unit() }
        speed.fill { (speedNow - 0.25f * (1f - it / last) + 0.02f * sin(9f * it / last)).unit() }
        throttle.fill { if (gearTime(it) > 0.08f && it / last < 0.82f) 0.9f else 0f }
        brake.fill { if (it / last in 0.86f..0.95f) 0.7f else 0f }
    }
}

/**
 * "Telemetry": a rolling graph of revs, speed and both pedals, like a data logger.
 * [still] shows an example drive that does not run on, for a picture of the layout.
 */
@Composable
fun TelemetryDash(state: DashState, modifier: Modifier = Modifier, still: Boolean = false) {
    val history = remember { History().apply { if (still) example(state) else start(state) } }
    val current by rememberUpdatedState(state)
    if (!still) {
        LaunchedEffect(history) {
            while (true) {
                delay(HISTORY_PERIOD_MS)
                history.push(current)
            }
        }
    }
    val live: Sketch = remember(history) { { v, words -> telemetryLive(history, v, words) } }
    Instrument(state, modifier, TelemetryFace, live)
}

private val TelemetryFace: Sketch = { v, words ->
    plot(UPPER_Y, UPPER_H)
    plot(LOWER_Y, LOWER_H)
    for (i in 0..4) level(UPPER_Y + UPPER_H * (1f - i / 4f), "${speedAxis(v.metric) * i / 4}")
    level(LOWER_Y + LOWER_H, "0")
    level(LOWER_Y, "1")
    // The redline, as a level on the rev trace.
    val redY = UPPER_Y + UPPER_H * (1f - v.redFraction)
    line(PLOT_X, redY, PLOT_END, redY, 0.4f, Graphite.Red.copy(alpha = 0.6f))
    for (i in 0..5) text("${i * 2 - 10}", PLOT_X + PLOT_W * i / 5f, 95f, 3.8f, Graphite.Muted)
    legend(5f, words.rpm, Graphite.Orange, words.unitSmall, Graphite.Text)
    legend(68f, words.gas, Graphite.Green, words.brake, Graphite.Red)
}

private fun Board.plot(y: Float, h: Float) {
    rect(PLOT_X, y, PLOT_W, h, Graphite.Inset)
    for (i in 0..5) line(PLOT_X + PLOT_W * i / 5f, y, PLOT_X + PLOT_W * i / 5f, y + h, 0.25f, Graphite.Edge)
}

private fun Board.level(y: Float, label: String) {
    line(PLOT_X, y, PLOT_END, y, 0.25f, Graphite.Edge)
    text(label, PLOT_X - 1.5f, y, 3.8f, Graphite.Muted, align = Paint.Align.RIGHT)
}

private fun Board.legend(y: Float, first: String, firstColor: Color, second: String, secondColor: Color) {
    text(first, PLOT_X, y, 4.6f, firstColor, align = Paint.Align.LEFT, room = 36f)
    text(second, PLOT_X + minOf(width(first, 4.6f), 36f) + 3f, y, 4.6f, secondColor, align = Paint.Align.LEFT, room = 36f)
}

private fun Board.telemetryLive(history: History, v: Reading, words: Words) {
    history.tick // read here, so that every sample redraws this layer
    drawPath(history.rpm.line, Graphite.Orange, style = TraceStroke)
    drawPath(history.speed.line, Graphite.Text, style = TraceStroke)
    drawPath(history.throttle.area, Graphite.Green, alpha = 0.18f)
    drawPath(history.throttle.line, Graphite.Green, style = TraceStroke)
    drawPath(history.brake.area, Graphite.Red, alpha = 0.18f)
    drawPath(history.brake.line, Graphite.Red, style = TraceStroke)

    // The present values stand at the end of their lines, moved apart where they would meet.
    var revY = UPPER_Y + UPPER_H * (1f - v.rpmFraction)
    var speedY = UPPER_Y + UPPER_H * (1f - (v.speed / speedAxis(v.metric)).coerceIn(0f, 1f))
    if (abs(revY - speedY) < 9.6f) {
        val middle = (revY + speedY) / 2f
        val side = if (revY < speedY) -4.8f else 4.8f
        revY = middle + side
        speedY = middle - side
    }
    tag(revY, words.oneDecimal(v.rpm / 1000f), if (v.overRev) Graphite.Red else Graphite.Orange, Graphite.OnOrange)
    tag(speedY, v.speedText, Graphite.Text, Graphite.Bg1)

    text(v.gear, 126f, 82f, 21f * gearScale(v.gear), if (v.overRev) Graphite.Red else Graphite.Text, heavy = true)
    val warning = if (v.lowFuel) "${words.fuel} ${words.fuelText(v)}" else if (v.hot) "${words.temp} ${v.tempText}" else null
    if (warning != null && v.blinkOn) text(warning, 138.5f, 5f, 4.6f, Graphite.Red, align = Paint.Align.RIGHT, room = 48f)
}

/** The flag of a tag, pointing at the graph's edge; its origin is the point. */
private val TagShape = Path().apply {
    lineTo(3f, -4.5f)
    lineTo(26.5f, -4.5f)
    lineTo(26.5f, 4.5f)
    lineTo(3f, 4.5f)
    close()
}

private fun Board.tag(y: Float, value: String, fill: Color, ink: Color) {
    translate(PLOT_END, y) { drawPath(TagShape, fill) }
    text(value, 137f, y, 6.4f, ink, heavy = true, align = Paint.Align.RIGHT, room = 21f)
}
