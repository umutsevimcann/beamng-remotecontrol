package com.beamng.remotecontrol.ui.settings

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.input.BoardLesson
import com.beamng.remotecontrol.input.BoardLesson.Hint
import com.beamng.remotecontrol.input.BoardLesson.Step
import com.beamng.remotecontrol.input.PedalBoard
import com.beamng.remotecontrol.input.PedalFeel
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.BodyText
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.GameScreen
import com.beamng.remotecontrol.ui.ScreenTitle
import com.beamng.remotecontrol.ui.rowCard
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private val Orange = Color(0xFFFF6600)

private val FEELS = listOf(R.string.feel_soft, R.string.feel_medium, R.string.feel_direct)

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

/** Time to get up from the phone and put the foot on the board. */
private const val GET_READY_SECONDS = 5

/**
 * The player shows the pedals once: level, gas, brake. After the start nothing has to be touched.
 * [lesson] and [live] are for tests, which have no sensor; [startSeconds] null = not started.
 */
@Composable
internal fun BoardWizard(
    settings: SettingsManager, lesson: BoardLesson = remember { BoardLesson() }, live: Boolean = true, startSeconds: Int? = null, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val currentOnClose by rememberUpdatedState(onClose)
    // Null = not started; above 0 = counting down; 0 = the lesson runs.
    var seconds by remember { mutableStateOf(startSeconds) }
    var step by remember { mutableStateOf(lesson.step) }
    var hint by remember { mutableStateOf(lesson.hint) }
    val progress = remember { mutableFloatStateOf(lesson.progress) }
    val tilt = remember { mutableFloatStateOf(0f) }

    if (live) {
        BackHandler(onBack = onClose)
        LifecycleResumeEffect(Unit) {
            // The time in the background is not time in which a position was held.
            lesson.add(null, 0L)
            val board = PedalBoard(context)
            board.onAngle = { angle, nanos ->
                tilt.floatValue = (angle ?: 0f) * board.screenSign
                if (seconds == 0) {
                    // Heard and felt through the board: nobody looks at the phone from up there.
                    if (lesson.add(angle, nanos)) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        lesson.ends?.let { settings.boardEnds = it }
                    }
                    step = lesson.step
                    hint = lesson.hint
                    progress.floatValue = lesson.progress
                }
            }
            board.start()
            view.keepScreenOn = true
            onPauseOrDispose {
                board.stop()
                view.keepScreenOn = false
            }
        }
        LaunchedEffect(seconds) {
            val left = seconds ?: return@LaunchedEffect
            if (left > 0) {
                delay(1000)
                seconds = left - 1
            }
        }
        if (step == Step.DONE) LaunchedEffect(Unit) {
            delay(2500)
            currentOnClose()
        }
    }

    GameScreen(quiet = true) { u ->
        ScreenTitle(stringResource(R.string.board_teach), u, onClose)
        Spacer(Modifier.height(u * 2.6f))
        Row(
            Modifier.fillMaxSize().clip(RoundedCornerShape(u * 2.2f)).background(Graphite.Sheet).padding(u * 3.6f),
            horizontalArrangement = Arrangement.spacedBy(u * 4),
        ) {
            Column(Modifier.weight(1.1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(u * 1.6f)) {
                LessonStep(1, R.string.board_level, R.string.board_step_level_sub, step, Step.MIDDLE, seconds == 0, { progress.floatValue }, u)
                LessonStep(2, R.string.board_step_gas, R.string.board_step_gas_sub, step, Step.GAS, seconds == 0, { progress.floatValue }, u)
                LessonStep(3, R.string.board_step_brake, R.string.board_step_brake_sub, step, Step.BRAKE, seconds == 0, { progress.floatValue }, u)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(u * 1.8f)) {
                    if (step != Step.DONE) GameButton(stringResource(R.string.manual_cancel), u, Modifier.weight(1f).height(u * 12), ButtonLook.SECOND, onClick = onClose)
                    if (seconds == null) GameButton(stringResource(R.string.tilt_learn_start), u, Modifier.weight(1f).height(u * 12), ButtonLook.MAIN) {
                        seconds = GET_READY_SECONDS
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                val left = seconds
                when {
                    left == null -> BodyText(stringResource(R.string.board_tape), u)
                    left > 0 -> {
                        FitText("$left", u * 14, Graphite.Text, maxLines = 1)
                        FitText(stringResource(R.string.board_count_sub), u * 4.6f, Graphite.Soft, maxLines = 3, align = TextAlign.Center)
                    }
                    else -> FitText(
                        stringResource(
                            if (step == Step.DONE) R.string.mount_done
                            else when (hint) {
                                Hint.HOLD -> R.string.tilt_hint_stay
                                Hint.FURTHER -> R.string.board_hint_further
                                Hint.OTHER_SIDE -> R.string.board_hint_other
                                Hint.LIFTED -> R.string.board_lifted
                            },
                        ),
                        u * 6.4f, if (step == Step.DONE) Graphite.Green else Graphite.Text, maxLines = 2, align = TextAlign.Center,
                    )
                }
                BoardPicture({ tilt.floatValue }, u)
            }
        }
    }
}

/** One position: its number turns green when it is taken over, and the row fills while it is held. */
@Composable
private fun LessonStep(
    number: Int, @StringRes title: Int, @StringRes text: Int, now: Step, own: Step, running: Boolean, progress: () -> Float, u: Dp,
) {
    val active = running && now == own
    val done = now > own
    Row(
        Modifier.fillMaxWidth().height(u * 14).rowCard(u).background(if (active) Color(0xFFC24806) else Color.Transparent).padding(horizontal = u * 2),
        horizontalArrangement = Arrangement.spacedBy(u * 2), verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(u * 8)) {
            drawCircle(if (done) Graphite.Green else if (active) Color(0x55FFFFFF) else Graphite.Muted.copy(alpha = 0.35f))
            if (active) drawArc(Color.White, -90f, 360f * progress(), useCenter = true)
            if (done) {
                val tick = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.52f)
                    lineTo(size.width * 0.44f, size.height * 0.68f)
                    lineTo(size.width * 0.73f, size.height * 0.34f)
                }
                drawPath(tick, Color(0xFF101114), style = Stroke(size.width * 0.1f, cap = StrokeCap.Round))
            }
        }
        Column(Modifier.weight(1f)) {
            FitText("$number. ${stringResource(title)}", u * 4.2f, if (active) Color.White else Graphite.Text, maxLines = 1)
            FitText(stringResource(text), u * 3.5f, if (active) Color(0xFFFFE9DA) else Graphite.Soft, maxLines = 1)
        }
    }
}

/** The board as it lies now, seen from the side of the screen. */
@Composable
private fun ColumnScope.BoardPicture(tilt: () -> Float, u: Dp) = Canvas(Modifier.fillMaxWidth().weight(1f)) {
    val unit = u.toPx()
    val pivot = Offset(center.x, size.height * 0.6f)
    val half = minOf(size.width * 0.44f, unit * 34)
    val foot = Path().apply {
        moveTo(pivot.x, pivot.y)
        lineTo(pivot.x - unit * 5, pivot.y + unit * 10)
        lineTo(pivot.x + unit * 5, pivot.y + unit * 10)
        close()
    }
    drawPath(foot, Graphite.Muted)
    drawLine(Graphite.Muted, Offset(center.x - half, pivot.y + unit * 10), Offset(center.x + half, pivot.y + unit * 10), unit * 0.8f)
    rotate(tilt().coerceIn(-35f, 35f), pivot) {
        drawRoundRect(Color(0xFFB98A55), Offset(pivot.x - half, pivot.y - unit * 2.4f), Size(half * 2, unit * 2.4f), CornerRadius(unit))
        drawRoundRect(Graphite.Text, Offset(pivot.x - unit * 9, pivot.y - unit * 4.4f), Size(unit * 18, unit * 2), CornerRadius(unit * 0.6f))
    }
}
