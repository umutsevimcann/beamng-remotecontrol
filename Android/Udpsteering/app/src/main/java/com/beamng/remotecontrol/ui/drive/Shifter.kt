package com.beamng.remotecontrol.ui.drive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.PartImage
import com.beamng.remotecontrol.ui.rememberPart
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Height / width of the pictures. */
internal const val LEVER_ASPECT = 1.7f
internal const val PADDLE_ASPECT = 0.81f

/** How long a tap on the knob holds the button: long enough to be in a packet and for the game to see it. */
private const val TAP_MS = 80L

/** Shift up and shift down in the look the player chose. [gear] is shown on a lever's knob. */
@Composable
fun Shifter(style: ShiftStyle, mod: ModControls, gear: String, u: Dp, modifier: Modifier) {
    when (val look = style.look) {
        is ShiftLook.Lever -> BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
            val width = minOf(maxWidth, maxHeight / LEVER_ASPECT)
            Lever(look, gear, u, width, mod.onButton)
        }
        is ShiftLook.Paddles -> Column(modifier, verticalArrangement = Arrangement.spacedBy(u)) {
            Paddle(look.up, u, ModProtocol.BUTTON_SHIFT_UP, mod.onButton, Modifier.fillMaxWidth().weight(1f))
            Paddle(look.down, u, ModProtocol.BUTTON_SHIFT_DOWN, mod.onButton, Modifier.fillMaxWidth().weight(1f))
        }
        ShiftLook.Keys -> Column(modifier, verticalArrangement = Arrangement.spacedBy(u * 0.9f)) {
            ShiftKey(true, mod, u, Modifier.fillMaxWidth().weight(1f))
            ShiftKey(false, mod, u, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/**
 * Where a lever is pushed: 1 up, -1 down, 0 neither. [offset] is the finger's distance below
 * the point it pushes from, [zone] how far counts. A lever that is [held] lets go later than
 * it catches, so a thumb resting on the edge does not shift twice.
 */
internal fun leverGear(offset: Float, zone: Float, held: Int): Int {
    val up = if (held > 0) zone * 0.6f else zone
    val down = if (held < 0) zone * 0.6f else zone
    return when {
        !offset.isFinite() -> 0
        offset < -up -> 1
        offset > down -> -1
        else -> 0
    }
}

/**
 * A sequential lever. Pushing the knob up shifts up, pulling it down shifts down; a touch
 * above or below the knob does the same at once, without a drag, for a thumb that finds it blind.
 */
@Composable
private fun Lever(look: ShiftLook.Lever, gear: String, u: Dp, width: Dp, onButton: (Int, Boolean) -> Unit) {
    val height = width * LEVER_ASPECT
    val scope = rememberCoroutineScope()
    val currentOnButton by rememberUpdatedState(onButton)
    val rest = look.knobs[look.knobs.size / 2]
    // -1 fully up .. 1 fully down.
    val lean = remember { Animatable(0f) }

    val touch = Modifier.pointerInput(look) {
        val restY = size.height * rest.y
        val knob = size.width * rest.radius
        val zone = knob * 0.55f
        val travel = size.height * (look.knobs.last().y - rest.y)
        fun bit(way: Int) = if (way > 0) ModProtocol.BUTTON_SHIFT_UP else ModProtocol.BUTTON_SHIFT_DOWN
        fun moveTo(target: Float) = scope.launch { lean.animateTo(target, tween(70)) }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val onKnob = abs(down.position.y - restY) <= knob
            val from = if (onKnob) down.position.y else restY
            var held = 0
            var shifted = false
            fun follow(y: Float) {
                val way = leverGear(y - from, zone, held)
                if (way != held) {
                    if (held != 0) currentOnButton(bit(held), false)
                    if (way != 0) {
                        currentOnButton(bit(way), true)
                        shifted = true
                    }
                    held = way
                }
                if (way != 0) moveTo(-way.toFloat()) else scope.launch { lean.snapTo(((y - from) / travel).coerceIn(-1f, 1f)) }
            }
            var lifted = false
            try {
                follow(down.position.y)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        // A cancelled gesture ends in a release too, one that is already consumed.
                        lifted = !change.isConsumed
                        break
                    }
                    follow(change.position.y)
                }
            } finally {
                if (held != 0) currentOnButton(bit(held), false)
                if (lifted && !shifted) {
                    // A plain tap on the knob: the half that was touched decides.
                    val way = if (down.position.y < restY) 1 else -1
                    scope.launch {
                        try {
                            currentOnButton(bit(way), true)
                            launch { lean.animateTo(-way.toFloat(), tween(70)) }
                            delay(TAP_MS)
                        } finally {
                            currentOnButton(bit(way), false)
                        }
                        lean.animateTo(0f, tween(120))
                    }
                } else {
                    scope.launch { lean.animateTo(0f, tween(120)) }
                }
            }
        }
    }

    BoxWithConstraints(Modifier.size(width, height).then(touch)) {
        PartShadow(look.frames[look.frames.size / 2], u, Modifier.fillMaxSize())
        // All of them at once, so none is missing the first time the lever passes it.
        val pictures = look.frames.map { rememberPart(it, constraints.maxWidth) }
        val at = (lean.value + 1f) / 2f * (look.frames.size - 1)
        val frame = at.roundToInt().coerceIn(look.frames.indices)
        Canvas(Modifier.fillMaxSize()) {
            pictures[frame]?.let { drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium) }
        }
        val knob = look.knobs[frame]
        val across = width * knob.radius * 2f
        Box(Modifier.offset((width - across) / 2, height * knob.y - across / 2).size(across), contentAlignment = Alignment.Center) {
            FitText(gear, across * 0.70f, if (look.inkIsLight) Color.White else Color(0xFF15171B), maxLines = 1)
        }
    }
}

/** One paddle; pressed, it goes away from the thumb and into its own shade. */
@Composable
private fun Paddle(picture: Int, u: Dp, bit: Int, onButton: (Int, Boolean) -> Unit, modifier: Modifier) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnButton by rememberUpdatedState(onButton)
    BoxWithConstraints(
        modifier.pointerInput(bit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                try {
                    pressed = true
                    currentOnButton(bit, true)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                    }
                } finally {
                    pressed = false
                    currentOnButton(bit, false)
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val width = minOf(maxWidth, maxHeight / PADDLE_ASPECT)
        val scale = if (pressed) 0.95f else 1f
        val shape = Modifier.size(width, width * PADDLE_ASPECT)
        PartShadow(picture, u, shape) { if (pressed) 0.4f else 1f }
        PartImage(
            picture, shape.graphicsLayer { scaleX = scale; scaleY = scale },
        ) { if (pressed) ColorFilter.lighting(Color(0xFFB8B8B8), Color.Black) else null }
    }
}

/** The shifter as a picture, for the list in Settings. */
@Composable
fun ShifterPicture(style: ShiftStyle, modifier: Modifier) = when (val look = style.look) {
    is ShiftLook.Lever -> PartImage(look.frames[look.frames.size / 2], modifier.aspectRatio(1f / LEVER_ASPECT))
    is ShiftLook.Paddles -> Column(modifier.aspectRatio(1f / (2f * PADDLE_ASPECT + 0.06f)), verticalArrangement = Arrangement.SpaceBetween) {
        for (picture in listOf(look.up, look.down)) PartImage(picture, Modifier.fillMaxWidth().aspectRatio(1f / PADDLE_ASPECT))
    }
    ShiftLook.Keys -> BoxWithConstraints(modifier.aspectRatio(0.6f)) {
        val u = maxHeight / 36
        Column(verticalArrangement = Arrangement.spacedBy(u * 0.9f)) {
            for (up in listOf(true, false)) ShiftKeyFace(up, false, u, Modifier.fillMaxWidth().weight(1f))
        }
    }
}
