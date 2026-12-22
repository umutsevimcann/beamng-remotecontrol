package com.beamng.remotecontrol.ui.drive

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.rememberPart
import kotlin.math.roundToInt

/**
 * What stands on the round keys, on a 24 by 24 grid. The [solid] ones are the game's own
 * icons (docs/licenses/BeamNG-UI-MIT.txt); it has none for the others, so those are drawn
 * to match: limbs two units wide with round ends, a head of three.
 */
internal enum class PadIcon(private val path: String, private val solid: Boolean = false, private val fills: String = "") {
    RUN(
        "M12.96,6.25l0.43,0.05 0.4,0.16 0.35,0.24 0.28,0.33 1.41,2.11 0.21,0.11 1.96,0 0.29,0.06 0.24,0.16 0.16,0.24 0.06,0.29 -0.06,0.29 -0.16,0.24 -0.24,0.16 -0.29,0.06 -1.96,0 -0.43,-0.05 -0.4,-0.16 -0.35,-0.24 -0.28,-0.33 -1.08,-1.62 0,3.29 2.04,2.44 0.34,0.6 0.12,0.68 0,3.64 -0.08,0.39 -0.21,0.32 -0.32,0.21 -0.39,0.08 -0.39,-0.08 -0.32,-0.21 -0.21,-0.32 -0.08,-0.39 0,-3.64 -1.88,-2.26 -1.06,2.46 -0.38,0.58 -0.56,0.42 -2.67,1.33 -0.39,0.11 -0.38,-0.05 -0.33,-0.19 -0.24,-0.31 -0.11,-0.39 0.05,-0.38 0.19,-0.33 0.31,-0.24 2.68,-1.34 1.27,-2.98 0,-3.83 -1.66,1.33 -0.09,0.19 0,2.02 -0.06,0.29 -0.16,0.24 -0.24,0.16 -0.29,0.06 -0.29,-0.06 -0.24,-0.16 -0.16,-0.24 -0.06,-0.29 0,-2.02 0.17,-0.76 0.49,-0.61 1.85,-1.48 0.51,-0.28 0.58,-0.1 2.11,0ZM12,6l-0.58,-0.12 -0.48,-0.32 -0.32,-0.48 -0.12,-0.58 0.12,-0.58 0.32,-0.48 0.48,-0.32 0.58,-0.12 0.58,0.12 0.48,0.32 0.32,0.48 0.12,0.58 -0.12,0.58 -0.32,0.48 -0.48,0.32 -0.58,0.12Z",
        solid = true,
    ),
    ENTER_CAR(
        "M16.61,10.09l1.42,0.27 1.37,0.41 1.33,0.55 1.27,0.68 0,6 -0.08,0.81 -0.23,0.75 -0.37,0.68 -0.49,0.59 -0.59,0.49 -0.68,0.37 -0.75,0.23 -0.81,0.08 -0.81,-0.08 -0.75,-0.23 -0.68,-0.37 -0.59,-0.49 -0.49,-0.59 -0.37,-0.68 -0.23,-0.75 -0.08,-0.81 -10,0 0,-4 0.4,0 0.45,0.1 0.35,0.28 0.21,0.4 0.01,0.47 0.01,0.47 0.21,0.4 0.35,0.28 0.46,0.1 7.14,0 0.32,-0.11 0.17,-0.29 0.38,-1.91 0.04,-0.39 0,-2.6 -0.11,-0.66 -0.33,-0.59 -3.41,-4.26 -0.17,-0.14 -0.22,-0.05 -3.81,0 -0.46,0.1 -0.35,0.28 -0.21,0.4 -0.01,0.47 -0.01,0.47 -0.21,0.4 -0.35,0.28 -0.45,0.1 -0.4,0 0,-4 6.06,0 0.85,0.19 0.37,0.22 0.32,0.31 4.4,5.28 0.61,0.09ZM12,11l-4,4 -1,0 0.5,-2.5 -5,0 0,-3 5,0 -0.5,-2.5 1,0 4,4ZM18,20l0.78,-0.16 0.63,-0.43 0.43,-0.63 0.16,-0.78 -0.16,-0.78 -0.43,-0.63 -0.63,-0.43 -0.78,-0.16 -0.78,0.16 -0.63,0.43 -0.43,0.63 -0.16,0.78 0.16,0.78 0.43,0.63 0.63,0.43 0.78,0.16Z",
        solid = true,
    ),
    BACK(
        "M20.87,14.77l-0.38,1.1 -0.6,0.95 -0.79,0.78 -0.97,0.61 -1.1,0.44 -1.22,0.26 -1.31,0.09 -2.5,0 0,-2 2.5,0 0.68,-0.05 0.6,-0.14 0.52,-0.23 0.42,-0.33 0.34,-0.42 0.24,-0.52 0.15,-0.61 0.05,-0.7 -0.07,-0.7 -0.21,-0.61 -0.32,-0.52 -0.43,-0.42 -0.51,-0.33 -0.6,-0.23 -0.65,-0.14 -0.71,-0.05 -4.6,0 0.6,3 -1,0 -6,-5 6,-5 1,0 -0.6,3 5.1,0 1.31,0.13 1.22,0.38 1.1,0.6 0.97,0.79 0.79,0.97 0.6,1.1 0.38,1.22 0.13,1.31Z",
        solid = true,
    ),
    SELECT(
        "M12.31,20.74l-2.58,0.06 -5,-8 2.27,-2.8 4,6 7,-13 3.31,1.74Z",
        solid = true,
    ),
    MAP(
        "M11.28,21.6l-0.94,-1.46 -0.85,-1.3 -0.76,-1.16 -0.67,-1.02 -0.58,-0.91 -0.51,-0.8 -0.44,-0.71 -0.38,-0.64 -0.56,-1.11 -0.35,-0.98 -0.19,-0.96 -0.05,-1.05 0.14,-1.51 0.41,-1.41 0.65,-1.27 0.85,-1.11 1.04,-0.92 1.19,-0.69 1.31,-0.44 1.41,-0.15 1.41,0.15 1.31,0.44 1.19,0.69 1.04,0.92 0.85,1.11 0.65,1.27 0.41,1.41 0.14,1.51 -0.05,1.05 -0.19,0.96 -0.35,0.98 -0.56,1.11 -0.38,0.64 -0.44,0.71 -0.51,0.8 -0.58,0.91 -0.67,1.02 -0.76,1.16 -0.85,1.3 -0.94,1.46 -0.32,0.3 -0.4,0.1 -0.4,-0.1 -0.32,-0.3ZM12,12.63l0.59,-0.07 0.55,-0.18 0.49,-0.29 0.43,-0.38 0.36,-0.46 0.27,-0.53 0.17,-0.59 0.06,-0.63 -0.06,-0.63 -0.17,-0.59 -0.27,-0.53 -0.36,-0.46 -0.43,-0.38 -0.49,-0.29 -0.55,-0.18 -0.59,-0.06 -0.59,0.06 -0.55,0.18 -0.49,0.29 -0.43,0.38 -0.36,0.46 -0.27,0.53 -0.17,0.59 -0.06,0.63 0.06,0.63 0.17,0.59 0.27,0.53 0.36,0.46 0.43,0.38 0.49,0.29 0.55,0.18 0.59,0.07Z",
        solid = true,
    ),
    JUMP("M12 8.2v4.8M6.4 4.4L12 8.2l5.6-3.8M12 13l-2.8 2.6 1 3M12 13l2.8 2.6-1 3M6.5 21.6h11", fills = head(12f, 3.4f)),
    CROUCH("M12.8 8.6L7.6 13.6M7.6 13.6l6.8.8-.8 6h2.6M7.6 13.6l2.2 3.4-4.4 3.4h3M12.4 9.2l2.4 3 3.6-.8", fills = head(15.4f, 5.2f, 1.9f)),
    ZOOM("M20.4 20.4l-5.2-5.2M10.4 7.4v6M7.4 10.4h6M4 10.4a6.4 6.4 0 1 0 12.8 0a6.4 6.4 0 1 0-12.8 0"),
    HAND(
        "M4.6 6.4l-1.4-.8M9.6 1.6v-.4M14.6 6.4l1.4-.8",
        fills = "M7.9 5.4a1.7 1.7 0 0 1 3.4 0v5l6.3 1.2a2.6 2.6 0 0 1 2.1 3l-.7 4.3a4 4 0 0 1-4 3.4h-3.3a4 4 0 0 1-3.1-1.5l-4-5a1.6 1.6 0 0 1 2.3-2.2l1 .8z",
    ),
    EYE("M2.6 12c2.4-4.2 5.6-6.3 9.4-6.3s7 2.1 9.4 6.3c-2.4 4.2-5.6 6.3-9.4 6.3S5 16.2 2.6 12z", fills = "M8.9 12a3.1 3.1 0 1 0 6.2 0a3.1 3.1 0 1 0-6.2 0"),
    MENU("M5 7h14M5 12h14M5 17h14");

    val vector: ImageVector by lazy {
        val white = SolidColor(Color.White)
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            if (solid) {
                addPath(addPathNodes(path), PathFillType.EvenOdd, fill = white)
            } else {
                addPath(addPathNodes(path), stroke = white, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
                if (fills.isNotEmpty()) addPath(addPathNodes(fills), fill = white)
            }
        }.build()
    }
}

private fun head(x: Float, y: Float, r: Float = 1.6f) = "M${x - r} ${y}a$r $r 0 1 0 ${r * 2} 0a$r $r 0 1 0-${r * 2} 0"

@Composable
internal fun PadIconImage(icon: PadIcon, size: Dp, tint: Color, modifier: Modifier = Modifier) {
    Image(icon.vector, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** The colour of a round key: orange for what the thumb presses most, blue for leaving, dark for the rest. */
internal enum class PadColor(@DrawableRes val up: Int, @DrawableRes val down: Int) {
    ORANGE(R.drawable.pad_button_orange_0, R.drawable.pad_button_orange_1),
    BLUE(R.drawable.pad_button_blue_0, R.drawable.pad_button_blue_1),
    DARK(R.drawable.pad_button_dark_0, R.drawable.pad_button_dark_1),
}

/** Draws [id], or [other] while [showOther]; both are kept decoded, so a press never blinks. */
@Composable
internal fun TwoStatePart(@DrawableRes id: Int, @DrawableRes other: Int, showOther: Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val rest = rememberPart(id, constraints.maxWidth)
        val held = rememberPart(other, constraints.maxWidth)
        Canvas(Modifier.matchParentSize()) {
            (if (showOther) held ?: rest else rest)?.let {
                drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
            }
        }
    }
}

/**
 * A round key like a gamepad's: down for as long as it is held, let go on lift or a
 * cancelled gesture. Only touches inside the circle count, so neighbours can stand close.
 * [latched]: null for a plain key; otherwise a tap reports the opposite state and the key
 * stays down in orange while it is on.
 */
@Composable
internal fun RoundKey(
    diameter: Dp, u: Dp, color: PadColor, icon: PadIcon, label: String, modifier: Modifier = Modifier,
    latched: Boolean? = null, onPress: (Boolean) -> Unit,
) {
    var held by remember { mutableStateOf(false) }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentLatched by rememberUpdatedState(latched)
    val down = latched ?: held
    val look = if (latched == true) PadColor.ORANGE else color
    Box(
        modifier.size(diameter).pointerInput(Unit) {
            awaitEachGesture {
                val first = awaitFirstDown(requireUnconsumed = false)
                val middle = Offset(size.width / 2f, size.height / 2f)
                if ((first.position - middle).getDistance() > size.width / 2f) return@awaitEachGesture
                first.consume()
                val latch = currentLatched
                if (latch != null) {
                    currentOnPress(!latch)
                    return@awaitEachGesture
                }
                try {
                    held = true
                    currentOnPress(true)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                        if (!change.pressed) break
                    }
                } finally {
                    held = false
                    currentOnPress(false)
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        PartShadow(look.up, u, Modifier.matchParentSize())
        TwoStatePart(look.up, look.down, down, Modifier.matchParentSize())
        Column(
            Modifier.width(diameter * 0.70f).offset(y = diameter * if (down) 0.015f else 0f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PadIconImage(icon, diameter * 0.43f, Color.White)
            FitText(label, diameter * 0.135f, Color.White, maxLines = 1, align = TextAlign.Center)
        }
    }
}
