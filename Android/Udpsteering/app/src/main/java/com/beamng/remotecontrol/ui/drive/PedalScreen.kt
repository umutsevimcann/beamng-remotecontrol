package com.beamng.remotecontrol.ui.drive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.input.PedalRocker
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GearButton
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.screenBackground
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a phone used as pedals shows around them: only the link and the way to the settings. */
@Composable
private fun PedalFrame(
    connected: Boolean, modLinked: Boolean, onOpenSettings: () -> Unit, onOpenGuide: () -> Unit, content: @Composable BoxScope.(Dp) -> Unit,
) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    BoxWithConstraints(Modifier.fillMaxSize().background(screenBackground()).windowInsetsPadding(WindowInsets.displayCutout)) {
        val u = minOf(maxHeight / 100, maxWidth / 150)
        content(u)
        StatusChip(connected, modLinked, u, Modifier.align(Alignment.TopStart).padding(u * 2.5f), onOpenGuide, wordsWidth = u * 70)
        GearButton(u * 13, onOpenSettings, Modifier.align(Alignment.TopEnd))
    }
}

/**
 * A second phone as pedals, pressed by hand: brake left and gas right like in a car, also for
 * players who have the drive screen mirrored.
 */
@Composable
fun HandPedals(
    connected: Boolean, modLinked: Boolean, style: PedalStyle,
    onThrottle: (Float) -> Unit, onBrake: (Float) -> Unit, onOpenSettings: () -> Unit, onOpenGuide: () -> Unit,
) = PedalFrame(connected, modLinked, onOpenSettings, onOpenGuide) { u ->
    Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = u * 3),
        horizontalArrangement = Arrangement.spacedBy(u * 20), verticalAlignment = Alignment.Bottom,
    ) {
        for (gas in listOf(false, true)) {
            var level by remember { mutableFloatStateOf(0f) }
            Pedal(
                pedalText(gas, level), if (gas) Graphite.Green else Graphite.Red, u * if (gas) 34 else 40, u * if (gas) 80 else 72,
                if (gas) PedalPlate.GAS_WIDE else PedalPlate.BRAKE, style,
                // The game's own phone link only knows pressed and not pressed.
                analog = modLinked, u = u,
            ) {
                level = it
                if (gas) onThrottle(it) else onBrake(it)
            }
        }
    }
}

@Composable
private fun pedalText(gas: Boolean, level: Float): String {
    val name = stringResource(if (gas) R.string.drive_gas else R.string.drive_brake)
    return if (level > 0f) "$name ${stringResource(R.string.percent_value, (level * 100).roundToInt())}" else name
}

/** What [BoardPedals] shows of a [com.beamng.remotecontrol.input.PedalBoard], read once a frame. */
interface BoardReading {
    val state: PedalRocker.State
    val level: Float
    val gasOnRight: Boolean
}

/**
 * A second phone as pedals, taped to a rocking board. The foot stands on the board and nobody
 * looks closely, so there is one large number and a bar. A tap opens the lesson.
 */
@Composable
fun BoardPedals(
    connected: Boolean, modLinked: Boolean, board: BoardReading,
    onTeach: () -> Unit, onOpenSettings: () -> Unit, onOpenGuide: () -> Unit,
) = PedalFrame(connected, modLinked, onOpenSettings, onOpenGuide) { u ->
    val current by rememberUpdatedState(board)
    val level = remember { mutableFloatStateOf(board.level) }
    var state by remember { mutableStateOf(board.state) }
    var gasOnRight by remember { mutableStateOf(board.gasOnRight) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            level.floatValue = current.level
            state = current.state
            gasOnRight = current.gasOnRight
        }
    }
    val released by remember { derivedStateOf { level.floatValue == 0f } }
    val driving = state == PedalRocker.State.READY
    Column(
        Modifier.align(Alignment.Center).padding(top = u * 6).width(u * 124).clip(RoundedCornerShape(u * 2))
            .clickable(enabled = released, role = Role.Button, onClick = onTeach).padding(u * 2),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 2),
    ) {
        if (driving) {
            val percent by remember { derivedStateOf { (level.floatValue * 100).roundToInt() } }
            FitText(
                if (percent == 0) stringResource(R.string.board_teach_again) else stringResource(if (percent > 0) R.string.drive_gas else R.string.drive_brake),
                u * 5.5f, Graphite.Muted, Modifier.width(u * 116), maxLines = 1, align = TextAlign.Center,
            )
            FitText(
                stringResource(R.string.percent_value, abs(percent)), u * 34, Graphite.Text, Modifier.width(u * 116).height(u * 38),
                maxLines = 1, align = TextAlign.Center,
            )
        } else {
            val (title, line) = when {
                state == PedalRocker.State.NOT_TAUGHT -> R.string.board_teach_tap to R.string.board_tape
                state == PedalRocker.State.LIFTED -> R.string.board_lifted to R.string.board_lifted_sub
                else -> R.string.board_level to R.string.board_waiting_sub
            }
            Column(Modifier.height(u * 45.5f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 2, Alignment.CenterVertically)) {
                FitText(stringResource(title), u * 8, Graphite.Text, Modifier.width(u * 116), maxLines = 2, align = TextAlign.Center)
                FitText(stringResource(line), u * 5, Graphite.Muted, Modifier.width(u * 116), maxLines = 3, align = TextAlign.Center)
            }
        }
        Canvas(Modifier.width(u * 116).height(u * 10)) {
            val bar = size.height * 0.56f
            val top = (size.height - bar) / 2
            drawRoundRect(Graphite.Track, Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2))
            val pressed = level.floatValue
            val length = abs(pressed) * size.width / 2
            val right = (pressed > 0) == gasOnRight
            if (length > 0f) drawRoundRect(
                if (pressed > 0) Graphite.Green else Graphite.Red, Offset(if (right) center.x else center.x - length, top), Size(length, bar),
                CornerRadius(minOf(bar, length) / 2),
            )
            drawRect(Graphite.Text, Offset(center.x - u.toPx() * 0.3f, 0f), Size(u.toPx() * 0.6f, size.height))
        }
        Row(Modifier.width(u * 116), horizontalArrangement = Arrangement.SpaceBetween) {
            for (gas in listOf(!gasOnRight, gasOnRight)) FitText(
                stringResource(if (gas) R.string.drive_gas else R.string.drive_brake), u * 5, if (gas) Graphite.Green else Graphite.Red,
                Modifier.width(u * 56), maxLines = 1, align = if (gas == gasOnRight) TextAlign.End else TextAlign.Start,
            )
        }
    }
}
