package com.beamng.remotecontrol.ui.drive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.ui.rememberPart
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.asSp
import com.beamng.remotecontrol.ui.theme.screenBackground
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** How far past the ring, as a fraction of its radius, the stick must go to sprint. */
private const val SPRINT_AT = 0.97f

/** Key diameters and the stick's housing, in units of 1% of the screen height. */
private const val JUMP_SIZE = 29f
private const val KEY_SIZE = 20f
private const val SMALL_SIZE = 17f
private const val STICK_SIZE = 42f

/** The narrowest the screen may be, in units, before everything on it scales down. */
private const val MIN_WIDTH_UNITS = 125

/**
 * The screen while the player is on foot (mod 2.3+), laid out like a mobile shooter:
 * a stick on the left half (it appears where the thumb lands), the right half drags
 * the camera, and the action keys sit at the bottom right where the thumb rests.
 *
 * [onStick]: x right, y forward, both -1..1, and whether the stick is pushed to its
 * edge (sprint, when [sprintOnEdge]). [onLook]: drag in dp since the last call.
 * [onButton]: a ModProtocol bit held (true) or let go. [onSprintKey]: the separate
 * sprint key, shown only when sprinting is not on the stick's edge.
 */
@Composable
fun WalkScreen(
    connected: Boolean,
    sprintOnEdge: Boolean,
    /** Left-handed: the stick on the right, the look area and keys on the left. */
    stickOnRight: Boolean,
    showMap: Boolean,
    /** Crouch latches (tap on, tap off) instead of only while held. */
    crouchToggle: Boolean,
    showInteract: Boolean,
    showView: Boolean,
    onStick: (x: Float, y: Float, sprint: Boolean) -> Unit,
    onLook: (dxDp: Float, dyDp: Float) -> Unit,
    onButton: (bit: Int, pressed: Boolean) -> Unit,
    onSprintKey: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit = {},
) {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(screenBackground()).windowInsetsPadding(WindowInsets.displayCutout),
    ) {
        // 1% of the height, held back on a squarish screen so the stick and the keys stay apart.
        val u = minOf(maxHeight / 100, maxWidth / MIN_WIDTH_UNITS)
        val narrow = maxWidth < u * 160
        // Latched crouch (crouch mode "tap on, tap off"); a new screen starts standing.
        var crouched by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxSize()) {
            if (stickOnRight) {
                LookPad(u, true, narrow, onLook, Modifier.weight(0.55f).fillMaxHeight())
                WalkStick(u, sprintOnEdge, true, onStick, Modifier.weight(0.45f).fillMaxHeight())
            } else {
                WalkStick(u, sprintOnEdge, false, onStick, Modifier.weight(0.45f).fillMaxHeight())
                LookPad(u, false, narrow, onLook, Modifier.weight(0.55f).fillMaxHeight())
            }
        }

        // Action keys, drawn after the look pad so a press on them never turns the camera. They
        // stand on an arc around the jump key, all the same reach away from the thumb.
        val side = if (stickOnRight) Alignment.BottomStart else Alignment.BottomEnd
        val out = if (stickOnRight) 1f else -1f
        Box(
            Modifier.align(side).padding(horizontal = u * 4, vertical = u * 4).size(u * JUMP_SIZE),
            contentAlignment = Alignment.Center,
        ) {
            RoundKey(u * JUMP_SIZE, u, PadColor.ORANGE, PadIcon.JUMP, stringResource(R.string.walk_key_jump)) { onButton(ModProtocol.BUTTON_SHIFT_UP, it) }
        }
        val keys = buildList<@Composable (Modifier) -> Unit> {
            add { m ->
                RoundKey(
                    u * KEY_SIZE, u, PadColor.DARK, PadIcon.CROUCH, stringResource(R.string.walk_key_crouch), m,
                    latched = if (crouchToggle) crouched else null,
                ) { on ->
                    if (crouchToggle) crouched = on
                    onButton(ModProtocol.BUTTON_SHIFT_DOWN, on)
                }
            }
            if (!sprintOnEdge) add { m -> RoundKey(u * KEY_SIZE, u, PadColor.DARK, PadIcon.RUN, stringResource(R.string.walk_key_sprint), m, onPress = onSprintKey) }
            if (showInteract) add { m ->
                RoundKey(u * KEY_SIZE, u, PadColor.DARK, PadIcon.HAND, stringResource(R.string.walk_key_interact), m) { onButton(ModProtocol.BUTTON_INTERACT, it) }
            }
            add { m -> RoundKey(u * KEY_SIZE, u, PadColor.BLUE, PadIcon.ENTER_CAR, stringResource(R.string.walk_key_enter), m) { onButton(ModProtocol.BUTTON_WALK, it) } }
        }
        // From beside the jump key (0 degrees) to above it (90); four keys need a wider arc.
        val reach = if (keys.size > 3) 33.5f else 29f
        val from = if (keys.size > 3) -4f else if (keys.size == 2) 14f else 0f
        val to = if (keys.size > 3) 100f else if (keys.size == 2) 68f else 90f
        keys.forEachIndexed { i, key ->
            val a = Math.toRadians((from + (to - from) * i / (keys.size - 1)).toDouble())
            val inset = 4f + (JUMP_SIZE - KEY_SIZE) / 2f
            key(
                Modifier.align(side).offset(
                    x = u * (out * (inset + reach * cos(a).toFloat())),
                    y = u * -(inset + reach * sin(a).toFloat()),
                ),
            )
        }
        val corner = if (stickOnRight) Alignment.TopStart else Alignment.TopEnd
        Row(
            Modifier.align(corner).padding(horizontal = u * 5, vertical = u * 15),
            horizontalArrangement = Arrangement.spacedBy(u * 2f),
        ) {
            if (showView) RoundKey(u * SMALL_SIZE, u, PadColor.DARK, PadIcon.ZOOM, stringResource(R.string.walk_key_view)) { onButton(ModProtocol.BUTTON_VIEW, it) }
            if (showMap) RoundKey(u * SMALL_SIZE, u, PadColor.DARK, PadIcon.MAP, stringResource(R.string.mod_key_map)) { onButton(ModProtocol.BUTTON_MAP, it) }
        }
        StatusChip(connected, true, u, Modifier.padding(start = u * 4, top = u * 4), onHelp = onOpenGuide)
        SettingsGear(u, onOpenSettings, Modifier.align(Alignment.TopEnd))
    }
}

/**
 * A floating stick: it centres where the thumb lands in its half of the screen and
 * rests in the lower corner otherwise, so it is where the thumb already is.
 */
@Composable
private fun WalkStick(
    u: Dp, sprintOnEdge: Boolean, onRight: Boolean, onStick: (Float, Float, Boolean) -> Unit, modifier: Modifier,
) {
    val currentOnStick by rememberUpdatedState(onStick)
    val currentEdge by rememberUpdatedState(sprintOnEdge)
    var centre by remember { mutableStateOf<Offset?>(null) }
    var knob by remember { mutableStateOf(Offset.Zero) }
    var sprinting by remember { mutableStateOf(false) }
    val radiusPx = with(LocalDensity.current) { (u * STICK_SIZE / 2.2f).toPx() }
    val hint = stringResource(R.string.walk_hint_move)

    Box(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // Keep the whole ring on screen whatever spot the thumb lands on.
                val c = Offset(
                    down.position.x.coerceIn(radiusPx, maxOf(radiusPx, size.width - radiusPx)),
                    down.position.y.coerceIn(radiusPx, maxOf(radiusPx, size.height - radiusPx)),
                )
                centre = c
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val d = change.position - c
                        val len = hypot(d.x, d.y)
                        val reach = (len / radiusPx).coerceAtMost(1f)
                        val unit = if (len > 0f) d / len else Offset.Zero
                        knob = unit * (reach * radiusPx)
                        sprinting = currentEdge && len / radiusPx >= SPRINT_AT
                        // Screen y grows downwards; forward is up.
                        currentOnStick(unit.x * reach, -unit.y * reach, sprinting)
                        change.consume()
                    }
                } finally {
                    centre = null
                    knob = Offset.Zero
                    sprinting = false
                    currentOnStick(0f, 0f, false)
                }
            }
        },
    ) {
        val basePx = with(LocalDensity.current) { (u * STICK_SIZE).toPx() }
        val base = rememberPart(R.drawable.pad_base, basePx.roundToInt())
        val cap = rememberPart(R.drawable.pad_stick, (basePx * 0.56f).roundToInt())
        val shadow = partShadow()
        Canvas(Modifier.fillMaxSize()) {
            // At rest it waits in the outer lower corner, where the thumb hangs.
            val c = centre ?: Offset(
                if (onRight) size.width - basePx * 0.68f else basePx * 0.68f,
                size.height - basePx * 0.72f,
            )
            fun part(image: ImageBitmap?, middle: Offset, width: Float) {
                if (image == null) return
                drawImage(
                    image, dstOffset = IntOffset((middle.x - width / 2f).roundToInt(), (middle.y - width / 2f).roundToInt()),
                    dstSize = IntSize(width.roundToInt(), width.roundToInt()), filterQuality = FilterQuality.Medium,
                )
            }
            for (i in 3 downTo 1) drawCircle(shadow(0.22f), basePx * (0.49f + 0.012f * i), c + Offset(0f, basePx * 0.02f))
            part(base, c, basePx)
            if (sprinting) drawCircle(Graphite.Orange, basePx * 0.505f, c, style = Stroke(basePx * 0.022f))
            // The cap leans less than the thumb moves: a real one stays inside its housing.
            val at = c + knob * (basePx * 0.2f / radiusPx)
            for (i in 3 downTo 1) drawCircle(Color.Black.copy(alpha = 0.2f), basePx * (0.27f + 0.012f * i), at + Offset(0f, basePx * 0.025f))
            part(cap, at, basePx * 0.56f)
        }
        if (centre == null) {
            Text(
                hint, color = Graphite.Muted, fontSize = (u * 2.6f).asSp(), textAlign = TextAlign.Center,
                // Centred under the resting stick.
                modifier = Modifier.align(if (onRight) Alignment.BottomEnd else Alignment.BottomStart)
                    .padding(horizontal = u * (STICK_SIZE * 0.68f - 24f), vertical = u * 2.4f).width(u * 48),
            )
        }
    }
}

/** The right half: drag to look, like a mouse. Several fingers each drag on their own. */
@Composable
private fun LookPad(u: Dp, keysLeft: Boolean, narrow: Boolean, onLook: (Float, Float) -> Unit, modifier: Modifier) {
    val currentOnLook by rememberUpdatedState(onLook)
    val density = LocalDensity.current.density
    val hint = stringResource(R.string.walk_hint_look)
    Box(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var last = down.position
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val d = change.position - last
                    last = change.position
                    if (d != Offset.Zero) currentOnLook(d.x / density, d.y / density)
                    change.consume()
                }
            }
        },
    ) {
        // On a squarish screen the keys reach under the middle, so the hint moves to the free edge.
        val across = if (narrow) 1f else 0.45f
        Column(
            Modifier.align(BiasAlignment(if (keysLeft) across else -across, if (narrow) -0.3f else -0.1f)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u),
        ) {
            PadIconImage(PadIcon.EYE, u * 7, Graphite.Muted.copy(alpha = 0.7f))
            Text(
                hint, color = Graphite.Muted.copy(alpha = 0.9f), fontSize = (u * 2.6f).asSp(),
                textAlign = TextAlign.Center, modifier = Modifier.width(u * if (narrow) 24 else 30),
            )
        }
    }
}
