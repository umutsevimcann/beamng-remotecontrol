package com.beamng.remotecontrol.ui.drive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.MainButton
import com.beamng.remotecontrol.ui.rememberPart
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.screenBackground
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The phone as a gamepad for the game's menus (mod 2.4+), laid out like one: a round
 * D-pad under the left thumb, select and back as face buttons under the right, the
 * menu's tabs as shoulder keys in the top corners, the menu key in the middle. They
 * are the keys a controller uses, so every menu that works with a gamepad works from here.
 *
 * [onMenu]: a ModProtocol.MENU_* bit held (true) or let go. [onClose]: back to the
 * drive (or walking) screen; the game's menu stays as it is.
 */
@Composable
fun MenuPad(connected: Boolean, onMenu: (bit: Int, pressed: Boolean) -> Unit, onClose: () -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(screenBackground()).windowInsetsPadding(WindowInsets.displayCutout),
    ) {
        // 1% of the height, held back on a squarish screen so both thumb clusters still fit side by side.
        val u = minOf(maxHeight / 100, maxWidth / MIN_WIDTH_UNITS)
        fun key(bit: Int): (Boolean) -> Unit = { pressed -> onMenu(bit, pressed) }

        // Shoulder keys in the top corners: the menu's tabs, where a gamepad has its bumpers.
        val soft = u * 1.1f
        val shoulder = Modifier.width(u * 38).height(u * 13)
        PadKey(
            RoundedCornerShape(topStart = u * 6.5f, topEnd = soft, bottomEnd = soft, bottomStart = soft),
            Modifier.align(Alignment.TopStart).padding(start = u * 6, top = u * 4).then(shoulder),
            onPress = key(ModProtocol.MENU_TAB_LEFT),
        ) { tint -> TabLabel(stringResource(R.string.menu_pad_tab), -1f, tint, u) }
        PadKey(
            RoundedCornerShape(topStart = soft, topEnd = u * 6.5f, bottomEnd = soft, bottomStart = soft),
            Modifier.align(Alignment.TopEnd).padding(end = u * 6, top = u * 4).then(shoulder),
            onPress = key(ModProtocol.MENU_TAB_RIGHT),
        ) { tint -> TabLabel(stringResource(R.string.menu_pad_tab), 1f, tint, u) }

        // Left thumb: one round D-pad. Sliding across it moves from one direction to the next.
        DPad(u, Modifier.align(Alignment.CenterStart).padding(start = u * 7, top = u * 12).size(u * 58), onMenu)

        // Right thumb: select low and near, back higher and further out, like A and B.
        Box(Modifier.align(Alignment.CenterEnd).padding(end = u * 7, top = u * 12).size(u * 58)) {
            RoundKey(u * 36, u, PadColor.ORANGE, PadIcon.SELECT, stringResource(R.string.menu_pad_ok), Modifier.align(Alignment.BottomStart), onPress = key(ModProtocol.MENU_OK))
            RoundKey(u * 27, u, PadColor.BLUE, PadIcon.BACK, stringResource(R.string.menu_pad_back), Modifier.align(Alignment.TopEnd), onPress = key(ModProtocol.MENU_BACK))
        }

        // Between the thumbs, out of both their ways: where we are, and the menu key.
        StatusChip(connected, true, u, Modifier.align(Alignment.TopCenter).padding(top = u * 5))
        RoundKey(
            u * 21, u, PadColor.DARK, PadIcon.MENU, stringResource(R.string.menu_pad_menu),
            Modifier.align(Alignment.Center).offset(y = u * 6), onPress = key(ModProtocol.MENU_TOGGLE),
        )

        // Back to driving: small, quiet, at the bottom edge between the thumbs, and it only
        // acts when the finger lifts while still on it, so a stray touch can be slid away.
        PadKey(
            RoundedCornerShape(u * 1.1f),
            Modifier.align(Alignment.BottomCenter).padding(bottom = u * 4).height(u * 11).widthIn(min = u * 30),
            onPress = {}, onTap = onClose,
        ) { tint ->
            Row(Modifier.padding(horizontal = u * 3.5f), Arrangement.spacedBy(u * 1.8f), Alignment.CenterVertically) {
                Image(GameIcon.WHEEL.vector, null, Modifier.size(u * 5.4f), colorFilter = ColorFilter.tint(tint))
                PadLabel(stringResource(R.string.menu_pad_close), tint, u * 2.7f)
            }
        }
    }
}

/** The narrowest the screen may be, in units, before the whole pad scales down to fit. */
private const val MIN_WIDTH_UNITS = 168

@Composable
private fun PadLabel(text: String, tint: Color, size: Dp) {
    FitText(text, size * 1.25f, tint, maxLines = 1, heading = true, align = TextAlign.Center)
}

/** A shoulder key's word with a chevron on the side the menu's tabs move to. */
@Composable
private fun TabLabel(text: String, dir: Float, tint: Color, u: Dp) {
    val chevron = @Composable {
        Canvas(Modifier.size(u * 4f)) {
            val k = size.minDimension
            val p = Path().apply { moveTo(k * (0.5f - dir * 0.17f), k * 0.1f); lineTo(k * (0.5f + dir * 0.2f), k * 0.5f); lineTo(k * (0.5f - dir * 0.17f), k * 0.9f) }
            drawPath(p, tint, style = Stroke(k * 0.17f))
        }
    }
    Row(Modifier.padding(horizontal = u * 2), Arrangement.spacedBy(u * 1.6f), Alignment.CenterVertically) {
        if (dir < 0f) chevron()
        Box(Modifier.weight(1f, fill = false)) { PadLabel(text, tint, u * 3.4f) }
        if (dir > 0f) chevron()
    }
}

/**
 * One key of the pad in any [shape]; like HoldKey it is down for as long as it is held
 * and released on lift or a cancelled gesture, and it lights in orange while held.
 *
 * [onTap]: called when the finger lifts while still on the key.
 */
@Composable
private fun PadKey(
    shape: Shape,
    modifier: Modifier,
    onPress: (Boolean) -> Unit,
    onTap: (() -> Unit)? = null,
    content: @Composable (tint: Color) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnTap by rememberUpdatedState(onTap)
    Box(
        modifier.background(if (pressed) MainButton else Graphite.Row, shape).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var tapped = false
                try {
                    pressed = true
                    currentOnPress(true)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            val at = change.position
                            tapped = !change.isConsumed && at.x >= 0f && at.y >= 0f && at.x <= size.width && at.y <= size.height
                            break
                        }
                    }
                } finally {
                    pressed = false
                    currentOnPress(false)
                }
                if (tapped) currentOnTap?.invoke()
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        content(if (pressed) Color.White else Graphite.Text)
    }
}

// ==================== D-pad ====================

/** The four directions: the bit each sends and where it sits, in degrees clockwise from "right". */
private val DPAD_SEGMENTS = listOf(
    ModProtocol.MENU_RIGHT to 0f,
    ModProtocol.MENU_DOWN to 90f,
    ModProtocol.MENU_LEFT to 180f,
    ModProtocol.MENU_UP to 270f,
)

/** The cross tipped towards the direction that is held. */
private val DPAD_PICTURES = mapOf(
    ModProtocol.MENU_RIGHT to R.drawable.pad_cross_right,
    ModProtocol.MENU_DOWN to R.drawable.pad_cross_down,
    ModProtocol.MENU_LEFT to R.drawable.pad_cross_left,
    ModProtocol.MENU_UP to R.drawable.pad_cross_up,
)

/** The hub in the middle presses nothing, as a share of the pad's radius. */
private const val DPAD_HUB = 0.24f

/** How far past a segment's edge the thumb must go before the next one takes over, in degrees. */
private const val DPAD_STICKY_DEG = 10f

private fun angleBetween(a: Float, b: Float): Float {
    val d = abs(a - b) % 360f
    return if (d > 180f) 360f - d else d
}

/**
 * Which direction a touch at [at] means on a pad of [size]; 0 for none. [held] is the
 * direction already down: it stays down over the hub and a little past its own edges,
 * so a thumb resting on a boundary does not chatter between two directions.
 */
private fun dpadSegment(at: Offset, size: IntSize, held: Int, firstTouch: Boolean): Int {
    val radius = minOf(size.width, size.height) / 2f
    val dx = at.x - size.width / 2f
    val dy = at.y - size.height / 2f
    val distance = hypot(dx, dy)
    if (!distance.isFinite() || radius <= 0f) return held
    if (distance < radius * DPAD_HUB) return held
    // A touch that starts off the disc is not for the pad; one that slides off it still is.
    if (firstTouch && distance > radius) return 0
    val angle = (Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 360f) % 360f
    val heldAngle = DPAD_SEGMENTS.firstOrNull { it.first == held }?.second
    if (heldAngle != null && angleBetween(angle, heldAngle) < 45f + DPAD_STICKY_DEG) return held
    return DPAD_SEGMENTS.minByOrNull { angleBetween(angle, it.second) }?.first ?: 0
}

/**
 * A single round D-pad, read as four sectors of its disc. One direction is down at a time;
 * sliding to another releases the first and presses the next, which the game's menus
 * take as a new step.
 */
@Composable
private fun DPad(u: Dp, modifier: Modifier, onMenu: (bit: Int, pressed: Boolean) -> Unit) {
    var held by remember { mutableStateOf(0) }
    val currentOnMenu by rememberUpdatedState(onMenu)
    Box(
        modifier.pointerInput(Unit) {
            fun hold(bit: Int) {
                if (bit == held) return
                if (held != 0) currentOnMenu(held, false)
                held = bit
                if (bit != 0) currentOnMenu(bit, true)
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                try {
                    hold(dpadSegment(down.position, size, held, firstTouch = true))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        hold(dpadSegment(change.position, size, held, firstTouch = false))
                    }
                } finally {
                    hold(0)
                }
            }
        },
    ) {
        PartShadow(R.drawable.pad_cross, u, Modifier.matchParentSize())
        BoxWithConstraints(Modifier.matchParentSize()) {
            val rest = rememberPart(R.drawable.pad_cross, constraints.maxWidth)
            val tipped = DPAD_PICTURES.mapValues { rememberPart(it.value, constraints.maxWidth) }
            Canvas(Modifier.matchParentSize()) {
                (tipped[held] ?: rest)?.let {
                    drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
                }
            }
        }
    }
}
