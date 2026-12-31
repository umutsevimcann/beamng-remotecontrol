package com.beamng.remotecontrol.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.input.PedalBoard
import com.beamng.remotecontrol.input.PedalFeel
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.rowCard
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.abs
import kotlin.math.roundToInt

internal val Orange = Color(0xFFFF6600)

internal val FEELS = listOf(R.string.feel_soft, R.string.feel_medium, R.string.feel_direct)

/** What belongs to pedals pressed with the foot. The curve shows the pedal that is pressed now, live from the board. */
@Composable
internal fun BoardControls(settings: SettingsManager, u: Dp, onTeach: () -> Unit) {
    val context = LocalContext.current
    var gasFeel by remember { mutableStateOf(settings.boardGasFeel) }
    var brakeFeel by remember { mutableStateOf(settings.boardBrakeFeel) }
    var rest by remember { mutableIntStateOf(settings.boardRestPercent) }
    val ends = remember { settings.boardEnds }
    val way = remember { mutableFloatStateOf(0f) }
    if (ends != null) {
        val board = remember { PedalBoard(context) }
        LifecycleResumeEffect(board) {
            board.onAngle = { _, _ -> way.floatValue = board.way }
            board.start()
            onPauseOrDispose { board.stop() }
        }
    }

    val taught = if (ends == null) stringResource(R.string.board_tape)
    else stringResource(R.string.board_taught, "${abs(ends.gas - ends.middle).roundToInt()}°", "${abs(ends.brake - ends.middle).roundToInt()}°")
    SettingRow(stringResource(R.string.board_teach), taught, u) {
        GameButton(stringResource(R.string.tilt_learn_start), u, Modifier.width(u * 30), ButtonLook.MAIN, onClick = onTeach)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
        FeelCurve({ way.floatValue }, gasFeel, brakeFeel, rest / 100f, u)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(u * 1.4f)) {
            FeelChoice(R.string.board_gas_feel, gasFeel, rest, u) {
                gasFeel = it
                settings.boardGasFeel = it
            }
            FeelChoice(R.string.board_brake_feel, brakeFeel, rest, u) {
                brakeFeel = it
                settings.boardBrakeFeel = it
            }
        }
    }
    SettingSlider(
        R.string.board_rest, R.string.board_rest_sub, rest.toFloat(),
        SettingsManager.BOARD_REST_MIN.toFloat()..SettingsManager.BOARD_REST_MAX.toFloat(), u, { percent(it) },
    ) {
        rest = it.roundToInt()
        settings.boardRestPercent = rest
    }
}

@Composable
private fun FeelChoice(@StringRes title: Int, feel: PedalFeel, rest: Int, u: Dp, onSelect: (PedalFeel) -> Unit) =
    Column(Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 1.6f), verticalArrangement = Arrangement.spacedBy(u * 1.2f)) {
        FitText(stringResource(title), u * 4.2f, Graphite.Text, maxLines = 1)
        FitText(stringResource(R.string.board_half, percent(feel.press(0.5f, rest / 100f) * 100)), u * 3.5f, Graphite.Soft, maxLines = 1)
        EqualRow(u) {
            PedalFeel.entries.forEachIndexed { i, option ->
                Choice(stringResource(FEELS[i]), option == feel, u, Modifier.weight(1f).fillMaxHeight(), Graphite.Glass) { onSelect(option) }
            }
        }
    }

/** Across: how far the foot has gone. Up: what the game gets. */
@Composable
private fun FeelCurve(way: () -> Float, gasFeel: PedalFeel, brakeFeel: PedalFeel, rest: Float, u: Dp) =
    Column(Modifier.width(u * 42).rowCard(u).padding(u * 1.8f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u)) {
        FitText(stringResource(R.string.board_pedal), u * 3.3f, Graphite.Soft, Modifier.fillMaxWidth(), maxLines = 1)
        Canvas(Modifier.size(u * 38, u * 36)) {
            val dot = u.toPx() * 1.7f
            val w = size.width - 2 * dot
            val h = size.height - 2 * dot
            fun at(x: Float, y: Float) = Offset(dot + x * w, dot + (1f - y) * h)
            for (part in listOf(0f, 0.5f, 1f)) {
                drawLine(Graphite.Muted.copy(alpha = 0.35f), at(part, 0f), at(part, 1f), u.toPx() * 0.25f)
                drawLine(Graphite.Muted.copy(alpha = 0.35f), at(0f, part), at(1f, part), u.toPx() * 0.25f)
            }
            val now = way()
            val feel = if (now < 0f) brakeFeel else gasFeel
            val curve = Path().apply {
                moveTo(at(0f, 0f).x, at(0f, 0f).y)
                for (i in 1..40) at(i / 40f, feel.press(i / 40f, rest)).let { lineTo(it.x, it.y) }
            }
            val ink = if (now < 0f) Graphite.Red else Graphite.Green
            drawPath(curve, Orange, style = Stroke(u.toPx() * 0.9f, cap = StrokeCap.Round))
            drawCircle(ink, dot, at(abs(now), feel.press(abs(now), rest)))
        }
        FitText(stringResource(R.string.board_foot), u * 3.3f, Graphite.Soft, Modifier.fillMaxWidth(), maxLines = 1, align = TextAlign.End)
    }
