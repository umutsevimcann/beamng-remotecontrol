package com.beamng.remotecontrol.ui.drive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.protocol.SelfAlign
import com.beamng.remotecontrol.ui.PartImage
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlinx.coroutines.launch

/** Finger-driven lock: a road car turns about 900° lock to lock, 450° each way. */
const val WHEEL_LOCK_DEG = 450f

/** Fraction of the wheel radius around the hub where dragging does not steer. */
private const val HUB_DEAD_RADIUS = 0.22f

/** Time constant, in seconds, that turns the game's wheel angles (about 60 a second) into an even motion. */
private const val GAME_ANGLE_SMOOTHING = 0.02f

/** How long a wheel just let go waits for the game's first angle before it moves by itself, in seconds. */
private const val GAME_ANGLE_WAIT = 0.25f

/**
 * The steering wheel of the drive screen.
 *
 * [draggable] = false: a display. It shows [displayValue] (-1..1) as the angle the
 * car's wheel is at, value × [WHEEL_LOCK_DEG]. It is a lambda read in the draw
 * phase, so a value that changes every frame (tilt) redraws without recomposing.
 * [draggable] = true: the control. Drag it around its centre, up to ±450°
 * (multi-turn); it emits -1..1 through [onValue] and springs back on release.
 * With [restValue] the released wheel is not snapped to the centre: it keeps
 * steering, turning towards wherever [restValue] says the car's front wheels are
 * being pulled (-1..1; counter-steer in a slide, the centre otherwise), as hard as
 * [restStrength] says (see [SelfAlign.strength]). It moves like a wheel with weight.
 * Better still, when [gameAngle] has a value the game itself is turning the released
 * wheel with its force feedback, and the wheel simply shows that. [gameTurnsIt]: such
 * angles are on their way, so right after release the wheel waits for the first one
 * instead of starting off on the estimate. [onHeld] tells the caller when a finger
 * takes the wheel and when it lets go.
 */
@Composable
fun SteeringWheel(
    size: Dp,
    draggable: Boolean,
    displayValue: () -> Float,
    lockDeg: Float = WHEEL_LOCK_DEG,
    style: WheelStyle = WheelStyle.SPORT,
    restValue: (() -> Float)? = null,
    restStrength: () -> Float = { 1f },
    gameAngle: () -> Float? = { null },
    gameTurnsIt: () -> Boolean = { false },
    onHeld: (Boolean) -> Unit = {},
    /** Non-null: the hub is a horn button, pressed (true) and let go (false). */
    onHub: ((Boolean) -> Unit)? = null,
    onValue: (Float) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) } // degrees, touch modes only
    val currentOnValue by rememberUpdatedState(onValue)
    val currentOnRelease by rememberUpdatedState(onRelease)
    // The mod reports each car's real steering lock; without it, 450° each way.
    val currentLock by rememberUpdatedState(lockDeg)
    val currentRest by rememberUpdatedState(restValue)
    val currentStrength by rememberUpdatedState(restStrength)
    val currentGameAngle by rememberUpdatedState(gameAngle)
    val currentGameTurnsIt by rememberUpdatedState(gameTurnsIt)
    val currentOnHeld by rememberUpdatedState(onHeld)
    val currentOnHub by rememberUpdatedState(onHub)
    var held by remember { mutableStateOf(false) }

    // Let go, the wheel is the car's: every frame it moves towards the rest position
    // and that is what gets sent, until a finger takes it again.
    if (draggable && restValue != null) {
        LaunchedEffect(Unit) {
            var lastNanos = 0L
            var parked = true
            var speed = 0f
            var sinceRelease = Float.MAX_VALUE
            while (true) {
                val now = withFrameNanos { it }
                val dt = if (lastNanos == 0L) 0f else (now - lastNanos) / 1e9f
                lastNanos = now
                val rest = currentRest
                if (held || rest == null) {
                    parked = false
                    speed = 0f
                    sinceRelease = 0f
                    continue
                }
                sinceRelease += dt
                val fromGame = currentGameAngle()
                if (fromGame != null && fromGame.isFinite()) {
                    // The game has the wheel. Keep the handler on the same angle, so a
                    // finger that takes it back carries on from here.
                    val goal = fromGame.coerceIn(-1f, 1f) * currentLock
                    val shown = goal + (drag.value - goal) * exp(-dt / GAME_ANGLE_SMOOTHING)
                    parked = false
                    speed = 0f
                    drag.snapTo(shown)
                    currentOnValue(shown / currentLock)
                    continue
                }
                if (sinceRelease < GAME_ANGLE_WAIT && currentGameTurnsIt()) continue
                val target = rest().let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f } * currentLock
                val moved = SelfAlign.step(SelfAlign.WheelMotion(drag.value, speed), target, currentStrength(), dt)
                // The steering stops are solid.
                val next = moved.angle.coerceIn(-currentLock, currentLock)
                speed = if (next == moved.angle) moved.speed else 0f
                if (target == 0f && abs(next) < 0.5f && abs(speed) < 5f) {
                    // Settled on the centre: say so once, then stay quiet.
                    if (!parked) {
                        parked = true
                        speed = 0f
                        drag.snapTo(0f)
                        currentOnRelease()
                    }
                } else {
                    parked = false
                    drag.snapTo(next)
                    currentOnValue(next / currentLock)
                }
            }
        }
    }

    // The gesture coroutine outlives recompositions, hence currentOnValue/currentOnRelease:
    // with stale lambdas the wheel kept driving the previous control type's handler.
    val input = if (!draggable && onHub == null) Modifier else Modifier.pointerInput(draggable) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val hubR = minOf(cx, cy) * HUB_DEAD_RADIUS
            val hub = currentOnHub
            val ox = down.position.x - cx
            val oy = down.position.y - cy
            if (hub != null && ox * ox + oy * oy < hubR * hubR) {
                // A press that starts on the hub sounds the horn until the finger lifts;
                // it never steers, so the wheel stays where it was.
                hub(true)
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                    }
                } finally {
                    hub(false)
                }
                return@awaitEachGesture
            }
            if (!draggable) return@awaitEachGesture
            var last = atan2(down.position.y - cy, down.position.x - cx)
            // Grabbed while still springing back: carry on from where the wheel is
            // and tell the handler, which was already reset to 0 on release —
            // otherwise the first move would jump from 0 to that angle.
            var current = drag.value
            held = true
            currentOnHeld(true)
            scope.launch { drag.stop() }
            currentOnValue(current / currentLock)
            val deadRadius = minOf(cx, cy) * HUB_DEAD_RADIUS
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val dx = change.position.x - cx
                    val dy = change.position.y - cy
                    // Near the hub a few pixels are a huge angle, and crossing the
                    // centre flips it by 180°: ignore movement in there.
                    if (dx * dx + dy * dy < deadRadius * deadRadius) continue
                    val a = atan2(dy, dx)
                    var delta = Math.toDegrees((a - last).toDouble()).toFloat()
                    if (delta > 180f) delta -= 360f
                    if (delta < -180f) delta += 360f
                    last = a
                    current = (current + delta).coerceIn(-currentLock, currentLock)
                    scope.launch { drag.snapTo(current) }
                    currentOnValue(current / currentLock)
                }
            } finally {
                held = false
                currentOnHeld(false)
                if (currentRest == null) {
                    // Plain self-centring: the car gets 0 at once, the picture springs back.
                    currentOnRelease()
                    scope.launch { drag.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)) }
                }
            }
        }
    }

    val shadow = partShadow()
    Box(modifier.size(size).then(input)) {
        // Soft contact shadow, drawn outside the rotating layer so it stays put. A round
        // wheel is open in the middle: only its rim throws one.
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension * (if (style.round) 0.56f else 0.50f)
            val at = center + Offset(0f, this.size.minDimension * 0.03f)
            val stops = if (style.round) {
                arrayOf(0.58f to Color.Transparent, 0.74f to shadow(0.45f), 0.80f to shadow(0.55f), 1f to Color.Transparent)
            } else {
                arrayOf(0.35f to shadow(0.38f), 1f to Color.Transparent)
            }
            drawCircle(Brush.radialGradient(*stops, center = at, radius = r), radius = r, center = at)
        }
        PartImage(
            style.picture,
            Modifier.fillMaxSize().graphicsLayer {
                rotationZ = if (draggable) drag.value else displayValue() * currentLock
            },
        )
    }
}
