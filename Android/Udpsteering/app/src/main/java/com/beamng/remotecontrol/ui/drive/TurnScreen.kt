package com.beamng.remotecontrol.ui.drive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.ui.PartImage
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.asSp
import com.beamng.remotecontrol.ui.theme.screenBackground
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt

/** Where the simple screen comes and goes. Apart, so that it does not flicker at one angle. */
private const val TURNED_FROM = 60f
private const val TURNED_UNTIL = 45f

/** The cosine beyond which the phone counts as the other way up. */
private const val FLIP_BEYOND = 0.15f

/** A pedal that can be pressed on both screens at once: the thumb of the one before may still be down. */
private class SharedPedal(private val send: (Float) -> Unit) {
    private val levels = FloatArray(2)
    val held get() = levels.any { it > 0f }

    fun press(screen: Int, level: Float) {
        levels[screen] = level
        send(levels.max())
    }
}

/**
 * Tilt steering over whole turns: [normal] is the usual drive screen, and once the phone is
 * turned far a simple one that can be used at any angle takes over. Both stay composed: a
 * thumb that is down when they change keeps its pedal until it is lifted.
 *
 * [angle] null = this way of steering is off, and [normal] is all there is.
 */
@Composable
fun TurnFrame(
    angle: (() -> Float)?,
    lockDegrees: Float,
    telemetry: TelemetryUiState,
    metricUnits: Boolean,
    mod: ModControls?,
    pedalStyle: PedalStyle,
    analogPedals: Boolean,
    mirrored: Boolean,
    onCentre: () -> Unit,
    onThrottle: (Float) -> Unit,
    onBrake: (Float) -> Unit,
    normal: @Composable (onThrottle: (Float) -> Unit, onBrake: (Float) -> Unit) -> Unit,
) {
    if (angle == null) {
        normal(onThrottle, onBrake)
        return
    }
    val currentAngle by rememberUpdatedState(angle)
    val currentThrottle by rememberUpdatedState(onThrottle)
    val currentBrake by rememberUpdatedState(onBrake)
    val gas = remember { SharedPedal { currentThrottle(it) } }
    val brake = remember { SharedPedal { currentBrake(it) } }
    val degrees = remember { mutableFloatStateOf(angle()) }
    var turned by remember { mutableStateOf(abs(degrees.floatValue) > TURNED_FROM) }
    var upsideDown by remember { mutableStateOf(uprightness(degrees.floatValue) < 0f) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            val now = currentAngle()
            degrees.floatValue = now
            turned = abs(now) > if (turned) TURNED_UNTIL else TURNED_FROM
            // The pedals trade ends only while no thumb is on one.
            if (!gas.held && !brake.held) {
                val up = uprightness(now)
                if (up < -FLIP_BEYOND) upsideDown = true else if (up > FLIP_BEYOND) upsideDown = false
            }
        }
    }
    val throttleBelow = remember { { v: Float -> gas.press(0, v) } }
    val brakeBelow = remember { { v: Float -> brake.press(0, v) } }

    Box(Modifier.fillMaxSize()) {
        Layer(shown = !turned) { normal(throttleBelow, brakeBelow) }
        Layer(shown = turned) {
            TurnScreen(
                { degrees.floatValue }, upsideDown, lockDegrees, telemetry, metricUnits, mod, pedalStyle, analogPedals, mirrored,
                onCentre, { gas.press(1, it) }, { brake.press(1, it) },
            )
        }
    }
}

/** 1 = the phone is the right way up, -1 = upside down. */
private fun uprightness(degrees: Float) = cos(Math.toRadians(degrees.toDouble())).toFloat()

/** One of two screens on top of each other. The empty pointerInput keeps touches from the one below. */
@Composable
private fun Layer(shown: Boolean, content: @Composable () -> Unit) = Box(
    Modifier.fillMaxSize().zIndex(if (shown) 1f else 0f).graphicsLayer { alpha = if (shown) 1f else 0f }.pointerInput(Unit) {},
) { content() }

/**
 * The simple screen: a pedal at each end of the phone, a round dial that stays upright, four
 * keys. [upsideDown] swaps the ends, so that the gas stays at the player's right hand.
 */
@Composable
internal fun TurnScreen(
    degrees: () -> Float,
    upsideDown: Boolean,
    lockDegrees: Float,
    telemetry: TelemetryUiState,
    metricUnits: Boolean,
    mod: ModControls?,
    pedalStyle: PedalStyle,
    analogPedals: Boolean,
    mirrored: Boolean,
    onCentre: () -> Unit,
    onThrottle: (Float) -> Unit,
    onBrake: (Float) -> Unit,
) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    BoxWithConstraints(Modifier.fillMaxSize().background(screenBackground()).windowInsetsPadding(WindowInsets.displayCutout)) {
        val w = maxWidth
        val h = maxHeight
        // Drawn for 222 x 100; squarish screens get everything smaller.
        val u = minOf(h / 100, w / 215)
        val upright = Modifier.graphicsLayer { rotationZ = -degrees() }

        for (right in listOf(false, true)) {
            val gas = right xor upsideDown xor mirrored
            TurnPedal(
                gas, upsideDown, pedalStyle, analogPedals, u, upright, if (gas) onThrottle else onBrake,
                Modifier.align(if (right) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = u * 4.7f).size(u * 36.4f, minOf(h - u * 10, u * 90)),
            )
        }

        TurnDial(
            degrees, lockDegrees, telemetry, metricUnits,
            Modifier.align(Alignment.Center).size(u * 91.7f).pointerInput(Unit) { detectTapGestures(onLongPress = { onCentre() }) }.then(upright), u,
        )

        if (mod != null) {
            val key = u * 16.7f
            val x = u * 58
            val y = h / 2 - u * 15.3f
            // Offsets from the centre, as the player sees them.
            fun at(dx: Dp, dy: Dp) = Modifier.align(Alignment.Center).offset(if (upsideDown) -dx else dx, if (upsideDown) -dy else dy).size(key).clip(CircleShape)
            val face = upright.size(key * 0.6f)
            if (mod.showHorn || mod.hornOnHub) RoundHorn(mod, u, at(-x, -y), face)
            if (mod.showHandbrake) RoundHandbrake(mod, u, at(-x, y), face)
            if (mod.showShift) for (up in listOf(true, false)) RoundShift(up, mod, u, at(x, if (up) -y else y), face)
        }
    }
}

/** The round keys of both turning screens; [face] keeps their marks upright. */
@Composable
internal fun RoundHorn(mod: ModControls, u: Dp, modifier: Modifier, face: Modifier) =
    HoldKey(u, modifier, onPress = { mod.onButton(ModProtocol.BUTTON_HORN, it) }) { tint -> Canvas(face) { drawGlyph(KeyGlyph.HORN, tint) } }

@Composable
internal fun RoundHandbrake(mod: ModControls, u: Dp, modifier: Modifier, face: Modifier) {
    val mark: @Composable (Color) -> Unit = { tint -> Canvas(face) { drawGlyph(KeyGlyph.HANDBRAKE, tint) } }
    if (mod.handbrakeHold) HoldKey(u, modifier, Graphite.Red, onPress = mod.onHandbrake, content = mark)
    else LatchKey(mod.handbrakeOn, u, modifier, Graphite.Red, mod.onHandbrake, mark)
}

@Composable
internal fun RoundShift(up: Boolean, mod: ModControls, u: Dp, modifier: Modifier, face: Modifier) {
    val bit = if (up) ModProtocol.BUTTON_SHIFT_UP else ModProtocol.BUTTON_SHIFT_DOWN
    HoldKey(u, modifier, onPress = { mod.onButton(bit, it) }) { tint -> Canvas(face) { drawPlusMinus(up, tint) } }
}

internal fun DrawScope.drawPlusMinus(plus: Boolean, tint: Color) {
    val arm = size.width * 0.32f
    val line = size.width * 0.14f
    drawLine(tint, center - Offset(arm, 0f), center + Offset(arm, 0f), line)
    if (plus) drawLine(tint, center - Offset(0f, arm), center + Offset(0f, arm), line)
}

/** A plate as tall as the screen. With [analog] the value grows towards the player's top edge. */
@Composable
private fun TurnPedal(
    gas: Boolean, upsideDown: Boolean, style: PedalStyle, analog: Boolean, u: Dp, upright: Modifier, onValue: (Float) -> Unit, modifier: Modifier,
) {
    var level by remember { mutableFloatStateOf(0f) }
    val currentOnValue by rememberUpdatedState(onValue)
    val fromTop by rememberUpdatedState(upsideDown)
    Box(
        modifier.pointerInput(analog) {
            fun valueAt(y: Float): Float {
                val up = if (fromTop) y / size.height else 1f - y / size.height
                return if (analog) up.coerceIn(0.05f, 1f) else 1f
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // The pedal under this thumb, whatever this end of the phone becomes meanwhile.
                val send = currentOnValue
                try {
                    level = valueAt(down.position.y)
                    send(level)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val v = valueAt(change.position.y)
                        if (v != level) {
                            level = v
                            send(v)
                        }
                    }
                } finally {
                    level = 0f
                    send(0f)
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        PartImage(style.picture(PedalPlate.GAS_WIDE), Modifier.fillMaxSize()) {
            if (level <= 0f) null else (1f - 0.35f * level).let { ColorFilter.lighting(Color(it, it, it), Color.Black) }
        }
        Text(
            stringResource(if (gas) R.string.drive_gas else R.string.drive_brake),
            upright.background(keyFill(if (gas) Graphite.Orange else Graphite.Red), RoundedCornerShape(u * 1.6f)).padding(horizontal = u * 2.6f, vertical = u * 0.8f),
            color = Color.White, fontSize = (u * 5.4f).asSp(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        )
    }
}

private val Lap = Color(0xFF8F3A00)

/** Speed, gear and revs, and around them how far the wheel is turned. */
@Composable
internal fun TurnDial(degrees: () -> Float, lockDegrees: Float, telemetry: TelemetryUiState, metricUnits: Boolean, modifier: Modifier, u: Dp) = Box(modifier) {
    val turns by remember { derivedStateOf { quarters(degrees()) } }
    Canvas(Modifier.fillMaxSize()) {
        val unit = size.width / 660f
        ring(313f, 0f, 360f, Graphite.Track, 22f, unit)
        val angle = degrees()
        val lap = angle % 360f
        if (abs(angle) >= 360f) ring(313f, 0f, 360f, Lap, 22f, unit)
        ring(313f, 0f, lap, Color(0xFFFF6600), 22f, unit)
        drawLine(Graphite.Text, Offset(center.x, 2f * unit), Offset(center.x, 46f * unit), 9f * unit)

        val scale = telemetry.rpmScale
        fun at(rpm: Float) = if (rpm.isFinite() && scale.max > 0f) (rpm / scale.max).coerceIn(0f, 1f) * 250f else 0f
        val red = at(scale.redline)
        val now = at(telemetry.rpm)
        ring(252f, -125f, red, Graphite.Track, 24f, unit)
        ring(252f, -125f + red, 250f - red, Graphite.Red.copy(alpha = 0.45f), 24f, unit)
        ring(252f, -125f, min(now, red), Graphite.Text, 24f, unit)
        if (now > red) ring(252f, -125f + red, now - red, Graphite.Red, 24f, unit)
    }
    val speed = (telemetry.speedMs * if (metricUnits) 3.6f else 2.23694f).let { if (it.isFinite()) abs(it).coerceAtMost(999f).roundToInt() else 0 }
    val racing by remember(telemetry) { derivedStateOf { telemetry.laps != null } }
    val route = telemetry.route
    if (racing) LapLines(telemetry, u, Modifier.align(Alignment.Center).offset(y = u * (-162 / 7.2f)))
    else if (route == null) Line(stringResource(R.string.turns_of, turns, quarters(lockDegrees)), -146, 34, Graphite.Text, u)
    else DirectionLine(route, telemetry.speedMs, metricUnits, u * 6.4f, Modifier.align(Alignment.Center).offset(y = u * (-150 / 7.2f)))
    Line("$speed", -20, 178, Graphite.Text, u)
    Line(stringResource(if (metricUnits) R.string.unit_kmh else R.string.unit_mph), 84, 32, Graphite.Muted, u)
    Line(telemetry.gear, 175, 112, Graphite.Orange, u)
}

/** Text of the dial, [y] below its middle, in the 660ths the dial is drawn in. */
@Composable
private fun BoxScope.Line(text: String, y: Int, size: Int, color: Color, u: Dp) = Text(
    text, Modifier.align(Alignment.Center).offset(y = u * (y / 7.2f)),
    color = color, fontSize = (u * (size / 7.2f)).asSp(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
)

/** An arc in 660ths of the dial; [from] counts from the top, a negative [sweep] runs to the left. */
private fun DrawScope.ring(radius: Float, from: Float, sweep: Float, color: Color, width: Float, unit: Float) {
    val r = radius * unit
    drawArc(color, from - 90f, sweep, false, center - Offset(r, r), Size(r * 2, r * 2), style = Stroke(width * unit))
}

/** An angle as turns, to the nearest quarter: 450 = 1¼. */
internal fun quarters(degrees: Float): String {
    if (!degrees.isFinite()) return "0"
    val n = (abs(degrees) / 90f).roundToInt()
    val part = arrayOf("", "¼", "½", "¾")[n % 4]
    return if (n < 4 && part.isNotEmpty()) part else "${n / 4}$part"
}
