package com.beamng.remotecontrol.ui.drive

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.PartImage
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.asSp
import com.beamng.remotecontrol.ui.theme.tracking

/** How far a floored pedal leans back, and how much darker it gets down there. */
private const val PEDAL_LEAN_DEG = 24f
private const val PEDAL_SHADE = 0.28f

/**
 * A pedal: an aluminium plate hinged at the floor. Digital by default (any touch = 1);
 * with [analog] the value follows the finger's height on the plate, never below 0.05 while
 * touched and 1 at the top edge and above. The plate leans back with the value and the side
 * meter fills. A lifted or cancelled gesture always reports 0.
 */
@Composable
fun Pedal(
    label: String,
    tint: Color,
    width: Dp,
    height: Dp,
    plate: PedalPlate,
    style: PedalStyle,
    analog: Boolean,
    u: Dp,
    /** How tall the plate stands. */
    plateHeight: Dp = minOf(width * plate.aspect, height),
    onValue: (Float) -> Unit,
) {
    var level by remember { mutableFloatStateOf(0f) }
    val currentOnValue by rememberUpdatedState(onValue)
    val shown by animateFloatAsState(level, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessHigh), label = "pedal")

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(width + u * 3, height)
                .pointerInput(analog, plateHeight) {
                    val travel = plateHeight.toPx()
                    fun valueAt(y: Float) = if (analog) ((size.height - y) / travel).coerceIn(0.05f, 1f) else 1f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        try {
                            level = valueAt(down.position.y)
                            currentOnValue(level)
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                if (analog) {
                                    val v = valueAt(change.position.y)
                                    if (v != level) {
                                        level = v
                                        currentOnValue(v)
                                    }
                                }
                            }
                        } finally {
                            level = 0f
                            currentOnValue(0f)
                        }
                    }
                },
            contentAlignment = Alignment.BottomStart,
        ) {
            Canvas(Modifier.size(width + u * 3, plateHeight)) { drawMeter(shown, width.toPx(), tint, u.toPx()) }
            PartShadow(style.picture(plate), u, Modifier.size(width, plateHeight)) { 1f - 0.7f * shown }
            PartImage(
                style.picture(plate),
                Modifier.size(width, plateHeight).graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    rotationX = PEDAL_LEAN_DEG * shown
                    cameraDistance = 12f
                },
            ) {
                if (shown < 0.01f) null else (1f - PEDAL_SHADE * shown).let { ColorFilter.lighting(Color(it, it, it), Color.Black) }
            }
        }
        Spacer(Modifier.height(u * 0.9f))
        FitText(
            label, u * 3.6f, if (LocalPhysicalKeys.current) Color(0xFFE9EAEC) else Graphite.Text,
            Modifier.width(width + u * 3), maxLines = 1, heading = true, align = TextAlign.Center,
        )
    }
}

/** The level meter beside the plate. */
private fun DrawScope.drawMeter(press: Float, plateW: Float, tint: Color, u: Float) {
    val meterW = u * 1.2f
    val meterX = plateW + u * 1.4f
    drawRoundRect(Graphite.Track, Offset(meterX, 0f), Size(meterW, size.height), CornerRadius(meterW / 2f))
    if (press > 0.01f) {
        val filled = size.height * press.coerceAtMost(1f)
        drawRoundRect(tint, Offset(meterX, size.height - filled), Size(meterW, filled), CornerRadius(meterW / 2f))
    }
}
