package com.beamng.remotecontrol.ui.drive

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.protocol.ModProtocol.EngineState
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.rememberPart
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.abs

/** What the start/stop button asks the car for. */
enum class EngineCommand(val bit: Int) {
    START(ModProtocol.ENGINE_START),

    /** Engine and ignition off. */
    STOP(ModProtocol.ENGINE_STOP),

    /** Ignition on, engine not started; also lets go of a turning starter. */
    IGNITION(ModProtocol.ENGINE_IGNITION),
}

/** Which command a touch on the button means. */
object StartTouch {
    const val HOLD_MS = 1000L
    private const val STANDING_SPEED = 1f // metres per second

    /** Without gauges nobody knows the speed, so the car counts as moving. */
    fun isMoving(connected: Boolean, speedMs: Float): Boolean = !connected || !(abs(speedMs) < STANDING_SPEED)

    fun tap(state: EngineState, moving: Boolean): EngineCommand? = when (state) {
        EngineState.OFF, EngineState.IGNITION, EngineState.STALLED -> EngineCommand.START
        EngineState.CRANKING -> EngineCommand.IGNITION
        EngineState.RUNNING -> if (moving) null else EngineCommand.STOP
        EngineState.NONE, EngineState.BROKEN -> null
    }

    fun hold(state: EngineState): EngineCommand? = when (state) {
        EngineState.OFF -> EngineCommand.IGNITION
        EngineState.IGNITION, EngineState.STALLED, EngineState.RUNNING -> EngineCommand.STOP
        EngineState.NONE, EngineState.CRANKING, EngineState.BROKEN -> null
    }
}

private val Amber = Color(0xFFFFA800)
private val Orange = Color(0xFFFF6600)
private val Green get() = if (Graphite.colorBlind) Color(0xFF2F9BFF) else Color(0xFF1FD36B)
private val Red get() = if (Graphite.colorBlind) Color(0xFFFFD84A) else Color(0xFFFF2A1F)
private val Blue = Color(0xFF2F9BFF)
private val Lit = Color(0xFFF2F3F5)
private val Unlit = Color(0xFFC6CAD2)
private val Symbol = Color(0xFFC3C8D1)
private val Fault get() = if (Graphite.colorBlind) Color(0xFFFFDF70) else Color(0xFFFF6A60)

private const val RING_INSET = 0.1235f
private const val RING_SIZE = 1f - 2 * RING_INSET
private const val RING_WIDTH = 0.026f

/** A hold shows itself only after this long, so a tap does not flash it. */
private const val HOLD_SHOWN_AFTER_MS = 200L

/** The start/stop button of the car. START and STOP stay as they are in every language, like on the real one. */
@Composable
fun StartKey(telemetry: TelemetryUiState, dia: Dp, onCommand: (EngineCommand) -> Unit, modifier: Modifier = Modifier) {
    val state = telemetry.engine
    if (state == EngineState.NONE) {
        Box(modifier.size(dia))
        return
    }
    val command by rememberUpdatedState(onCommand)
    var pressed by remember { mutableStateOf(false) }
    var held by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(pressed) {
        held = 0f
        if (!pressed || StartTouch.hold(telemetry.engine) == null) return@LaunchedEffect
        val from = SystemClock.uptimeMillis()
        while (held < 1f) {
            withFrameNanos { }
            val ms = SystemClock.uptimeMillis() - from
            if (ms > HOLD_SHOWN_AFTER_MS) held = (ms.toFloat() / StartTouch.HOLD_MS).coerceAtMost(1f)
        }
    }

    val name = stringResource(R.string.mod_show_start)
    val word = when (state) {
        EngineState.RUNNING -> "STOP"
        EngineState.BROKEN -> null
        else -> "START"
    }
    fun tap() = StartTouch.tap(telemetry.engine, StartTouch.isMoving(telemetry.connected, telemetry.speedMs))
    val touch = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val before = telemetry.engine
            pressed = true
            try {
                var lifted = false
                // Null = still down when the time was up.
                val ended = withTimeoutOrNull(StartTouch.HOLD_MS) {
                    lifted = awaitLift(down.id)
                    true
                }
                if (ended == null) {
                    val hold = StartTouch.hold(before)
                    if (hold != null) command(hold)
                    lifted = awaitLift(down.id) && hold == null
                }
                if (lifted) {
                    StartTouch.tap(before, StartTouch.isMoving(telemetry.connected, telemetry.speedMs))?.let { command(it) }
                }
            } finally {
                pressed = false
            }
        }
    }
    BoxWithConstraints(
        modifier.size(dia).then(touch)
            .semantics {
                role = Role.Button
                contentDescription = name
                stateDescription = word ?: "!"
                onClick { tap()?.let { command(it) } != null }
            }
            .graphicsLayer { if (pressed) { scaleX = 0.95f; scaleY = 0.95f } },
        contentAlignment = Alignment.TopCenter,
    ) {
        val body = rememberPart(R.drawable.start_body, constraints.maxWidth)
        val light = rememberPart(R.drawable.start_light, constraints.maxWidth)
        val ring = when (state) {
            EngineState.IGNITION -> Amber
            EngineState.CRANKING -> Orange
            EngineState.RUNNING -> if (telemetry.isElectric) Blue else Green
            EngineState.STALLED -> Red
            EngineState.BROKEN -> Red.copy(alpha = 0.55f)
            else -> null
        }
        // Runs only in the two states that move, the rest of the time nothing redraws.
        val beat = if (state == EngineState.CRANKING || state == EngineState.STALLED) {
            rememberInfiniteTransition(label = "engine").animateFloat(
                0f, 1f, infiniteRepeatable(tween(if (state == EngineState.CRANKING) 900 else 1000, easing = LinearEasing), RepeatMode.Restart), label = "beat",
            )
        } else {
            null
        }
        Canvas(Modifier.matchParentSize()) {
            val whole = IntSize(size.width.toInt(), size.height.toInt())
            if (body != null) drawImage(body, dstSize = whole, filterQuality = FilterQuality.Medium)
            val phase = beat?.value ?: 0f
            val dark = state == EngineState.STALLED && phase > 0.5f
            if (ring != null && !dark) {
                if (state == EngineState.CRANKING) drawRing(ring, 360f * phase - 90f, 225f) else drawRing(ring, -90f, 360f)
                if (light != null) {
                    drawImage(
                        light, dstSize = whole, alpha = 0.30f, colorFilter = ColorFilter.tint(ring, BlendMode.Modulate),
                        blendMode = BlendMode.Plus, filterQuality = FilterQuality.Medium,
                    )
                }
            }
            if (held > 0f) drawRing(Color.White, -90f, 360f * held)
        }
        val ink = when (state) {
            EngineState.OFF -> Unlit
            EngineState.STALLED, EngineState.BROKEN -> Fault
            else -> Lit
        }
        Canvas(Modifier.padding(top = dia * 0.235f).size(dia * 0.26f, dia * 0.19f)) {
            val c = if (state == EngineState.BROKEN) ink else Symbol
            if (telemetry.isElectric) drawBolt(c) else drawEngine(c)
        }
        if (word != null) {
            FitText(word, dia * 0.205f, ink, Modifier.padding(top = dia * 0.455f).width(dia * 0.59f), maxLines = 1, align = TextAlign.Center)
        } else {
            Canvas(Modifier.padding(top = dia * 0.50f).size(dia * 0.26f, dia * 0.22f)) { drawWarning(ink) }
        }
    }
}

/** Waits for the finger; false when the touch was taken away or left the button. */
private suspend fun AwaitPointerEventScope.awaitLift(id: PointerId): Boolean {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return false
        change.consume()
        val slack = size.width * 0.3f
        val p = change.position
        val inside = p.x in -slack..size.width + slack && p.y in -slack..size.height + slack
        if (!change.pressed) return inside
    }
}

private fun DrawScope.drawRing(color: Color, from: Float, sweep: Float) = drawArc(
    color, from, sweep, false, Offset(size.width * RING_INSET, size.height * RING_INSET),
    Size(size.width * RING_SIZE, size.height * RING_SIZE), style = Stroke(size.width * RING_WIDTH),
)

private val ENGINE_OUTLINE = floatArrayOf(
    .20f, .30f, .36f, .30f, .44f, .20f, .66f, .20f, .74f, .34f, .74f, .44f, .82f, .44f, .82f, .34f, .95f, .34f,
    .95f, .84f, .82f, .84f, .82f, .72f, .74f, .72f, .66f, .90f, .36f, .90f, .28f, .76f, .20f, .76f,
)

/** The check-engine outline every car shows. */
private fun DrawScope.drawEngine(color: Color) {
    fun p(x: Float, y: Float) = Offset(x * size.width, y * size.height)
    val line = size.height * 0.11f
    val outline = Path().apply {
        for (i in ENGINE_OUTLINE.indices step 2) {
            val at = p(ENGINE_OUTLINE[i], ENGINE_OUTLINE[i + 1])
            if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
        }
        close()
    }
    drawPath(outline, color, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawLine(color, p(.42f, .05f), p(.66f, .05f), line, StrokeCap.Round)
    drawLine(color, p(.54f, .05f), p(.54f, .20f), line)
    drawLine(color, p(.05f, .32f), p(.05f, .74f), line, StrokeCap.Round)
    drawLine(color, p(.05f, .53f), p(.20f, .53f), line)
}

private fun DrawScope.drawBolt(color: Color) {
    val w = size.width
    val h = size.height
    val bolt = Path().apply {
        moveTo(w * .56f, 0f)
        lineTo(w * .28f, h * .56f)
        lineTo(w * .47f, h * .56f)
        lineTo(w * .42f, h)
        lineTo(w * .72f, h * .40f)
        lineTo(w * .52f, h * .40f)
        close()
    }
    drawPath(bolt, color)
}

private fun DrawScope.drawWarning(color: Color) {
    val w = size.width
    val h = size.height
    val triangle = Path().apply {
        moveTo(w / 2, h * .04f)
        lineTo(w * .96f, h * .96f)
        lineTo(w * .04f, h * .96f)
        close()
    }
    drawPath(triangle, color, style = Stroke(h * .11f, join = StrokeJoin.Round))
    drawLine(color, Offset(w / 2, h * .38f), Offset(w / 2, h * .62f), h * .12f, StrokeCap.Round)
    drawCircle(color, h * .07f, Offset(w / 2, h * .81f))
}
