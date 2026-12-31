package com.beamng.remotecontrol.ui.settings

import android.media.AudioManager
import android.media.ToneGenerator
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.input.BoardLesson
import com.beamng.remotecontrol.input.BoardLesson.Hint
import com.beamng.remotecontrol.input.BoardLesson.Step
import com.beamng.remotecontrol.input.BoardTrial
import com.beamng.remotecontrol.input.BoardTrial.Event
import com.beamng.remotecontrol.input.BoardTrial.Task
import com.beamng.remotecontrol.input.PedalBoard
import com.beamng.remotecontrol.input.PedalFeel
import com.beamng.remotecontrol.input.PedalRocker
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.GameScreen
import com.beamng.remotecontrol.ui.ScreenTitle
import com.beamng.remotecontrol.ui.rowCard
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Time to get up from the phone and put the foot on the board. */
private const val GET_READY_SECONDS = 5

/** Where the board in the picture touches the floor. */
private const val FLOOR_DEG = 16f

/** What the screen shows of a [BoardLesson] besides the numbers that change with every reading. */
private data class LessonLook(
    val step: Step, val hint: Hint, val onGasSide: Boolean, val task: Task?, val calmed: Boolean, val rest: Int, val feel: PedalFeel,
)

private fun BoardLesson.look() = LessonLook(
    step, hint, onGasSide, trial?.task, trial?.calmed == true, trial?.restPercent ?: 0, trial?.feel ?: PedalFeel.SOFT,
)

/**
 * Teaches a rocking board step by step, one thing on each screen: what is needed, level, gas,
 * brake, and a try. Between the start and the try nothing has to be touched or read, the phone
 * lies at the foot: it buzzes and beeps when a step is done.
 * [lesson] and [live] are for tests, which have no sensor; [startSeconds] null = not started.
 */
@Composable
internal fun BoardWizard(
    settings: SettingsManager, lesson: BoardLesson = remember { BoardLesson() }, live: Boolean = true, startSeconds: Int? = null, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    // Null = not started; above 0 = counting down; 0 = the lesson runs.
    var seconds by remember { mutableStateOf(startSeconds) }
    var look by remember { mutableStateOf(lesson.look()) }
    val progress = remember { mutableFloatStateOf(lesson.progress) }
    val tilt = remember { mutableFloatStateOf(lesson.tilt) }
    val level = remember { mutableFloatStateOf(0f) }
    val board = remember { if (live) PedalBoard(context) else null }

    fun keepTrial() {
        val trial = lesson.trial ?: return
        settings.boardRestPercent = trial.restPercent
        settings.boardGasFeel = trial.feel
        settings.boardBrakeFeel = trial.feel
        board?.readSettings()
        look = lesson.look()
    }

    if (board != null) {
        BackHandler(onBack = onClose)
        LifecycleResumeEffect(Unit) {
            // The time in the background is not time in which a position was held.
            lesson.add(null, 0L)
            lesson.trial?.add(0f, false, 0L)
            val beeper = Beeper()
            fun tell(last: Boolean) {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                beeper.beep(last)
            }
            board.onAngle = { angle, nanos ->
                level.floatValue = board.level
                val trial = lesson.trial
                if (seconds == 0 && trial == null) {
                    if (lesson.add(angle, nanos)) {
                        tell(last = false)
                        lesson.ends?.let {
                            settings.boardEnds = it
                            keepTrial()
                        }
                    }
                    progress.floatValue = lesson.progress
                    tilt.floatValue = lesson.tilt
                } else if (trial != null) {
                    when (trial.add(board.level, board.state == PedalRocker.State.READY, nanos)) {
                        Event.DONE -> tell(last = trial.task == Task.DONE)
                        Event.CALMED -> keepTrial()
                        Event.NONE -> Unit
                    }
                    progress.floatValue = trial.progress
                }
                look = lesson.look()
            }
            board.start()
            view.keepScreenOn = true
            onPauseOrDispose {
                board.stop()
                beeper.release()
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
    }

    // Only for the picture and the words: which side is the gas is seen from how it is pressed.
    var gasWithHeel by remember { mutableStateOf(false) }
    val left = seconds
    GameScreen(quiet = true) { u ->
        val (title, place) = when {
            left == null -> R.string.board_prepare to 0
            look.step == Step.MIDDLE -> R.string.board_level to 1
            look.step == Step.GAS -> R.string.board_step_gas to 2
            look.step == Step.BRAKE -> R.string.board_step_brake to 3
            else -> R.string.board_try to 4
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScreenTitle(stringResource(title), u, onClose) }
            Row(horizontalArrangement = Arrangement.spacedBy(u * 1.5f)) {
                for (i in 0..4) Box(
                    Modifier.size(u * 9, u * 1.8f).clip(CircleShape).background(if (i < place) Graphite.Green else if (i == place) Orange else Graphite.Muted.copy(alpha = 0.45f)),
                )
            }
        }
        Spacer(Modifier.height(u * 2.6f))
        val sheet = Modifier.fillMaxSize().clip(RoundedCornerShape(u * 2.2f)).background(Graphite.Sheet).padding(u * 3.2f)
        when {
            left == null -> Prepare(u, sheet, onClose) { seconds = GET_READY_SECONDS }
            look.step != Step.DONE -> LessonPage(look, left, { tilt.floatValue }, { progress.floatValue }, gasWithHeel, u, sheet, { gasWithHeel = !gasWithHeel }, onClose)
            else -> TrialPage(
                look, { level.floatValue }, { progress.floatValue }, board?.gasOnRight ?: true, board?.state ?: PedalRocker.State.READY, u, sheet,
                onCalmer = {
                    lesson.trial?.calmer()
                    keepTrial()
                },
                onFaster = {
                    lesson.trial?.faster()
                    keepTrial()
                },
                onClose,
            )
        }
    }
}

/** The phone lies on the floor, so that a step is done has to be heard. A phone without a free audio track stays silent. */
private class Beeper {
    private val tones = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull()

    fun beep(last: Boolean) {
        tones?.startTone(if (last) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP, if (last) 400 else 180)
    }

    fun release() = tones?.release()
}

/** What is needed, in three pictures. */
@Composable
private fun Prepare(u: Dp, modifier: Modifier, onBack: () -> Unit, onReady: () -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(u * 2)) {
    FitText(stringResource(R.string.board_prepare_sub), u * 5, Graphite.Text, Modifier.fillMaxWidth(), maxLines = 1)
    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(u * 2.4f)) {
        PrepareCard(1, R.string.board_prepare_1, u) { BoardScene({ 0f }, foot = false, phone = false, modifier = it) }
        PrepareCard(2, R.string.board_prepare_2, u) { BoardFromAbove(it) }
        PrepareCard(3, R.string.board_prepare_3, u) { BoardScene({ 0f }, foot = true, modifier = it) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 2.4f)) {
        GameButton(stringResource(R.string.menu_pad_back), u, Modifier.weight(1f).height(u * 12), ButtonLook.SECOND, onClick = onBack)
        Spacer(Modifier.weight(1f))
        GameButton(stringResource(R.string.board_ready), u, Modifier.weight(1f).height(u * 12), ButtonLook.MAIN, onClick = onReady)
    }
}

@Composable
private fun RowScope.PrepareCard(number: Int, @StringRes text: Int, u: Dp, picture: @Composable (Modifier) -> Unit) =
    Column(Modifier.weight(1f).fillMaxHeight().rowCard(u)) {
        Box(Modifier.fillMaxWidth().weight(1f).background(Graphite.Inset)) { picture(Modifier.fillMaxSize().padding(u * 2)) }
        FitText("$number. ${stringResource(text)}", u * 4.1f, Graphite.Text, Modifier.fillMaxWidth().height(u * 16).padding(horizontal = u * 2, vertical = u * 1.4f), maxLines = 3)
    }

/** One position: the foot in the picture shows how, the side on the right how far it is. */
@Composable
private fun LessonPage(
    look: LessonLook, seconds: Int, tilt: () -> Float, progress: () -> Float, gasWithHeel: Boolean, u: Dp, modifier: Modifier, onOtherEnd: () -> Unit, onClose: () -> Unit,
) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(u * 3)) {
    val gas = look.step == Step.GAS
    val middle = look.step == Step.MIDDLE
    val toes = gas != gasWithHeel
    Column(Modifier.weight(1.45f).fillMaxHeight()) {
        val words = when {
            middle -> R.string.board_relax to R.string.board_relax_sub
            toes -> R.string.board_toes to R.string.board_hold
            else -> R.string.board_heel to R.string.board_hold
        }
        FitText(stringResource(words.first), u * 7.4f, Graphite.Text, Modifier.fillMaxWidth(), maxLines = 1)
        Spacer(Modifier.height(u))
        FitText(stringResource(words.second), u * 4.3f, Graphite.Soft, Modifier.fillMaxWidth(), maxLines = 1)
        val ink = if (gas) Graphite.Green else Graphite.Red
        BoardScene(
            tilt = {
                // The phone may lie either way round: only for the brake is it known which end goes down.
                val down = if (look.step == Step.BRAKE && look.onGasSide) !toes else toes
                if (middle) 0f else abs(tilt()).coerceAtMost(FLOOR_DEG) * if (down) 1 else -1
            },
            foot = true, arrow = if (middle) null else ink, toes = toes, modifier = Modifier.fillMaxWidth().weight(1f).padding(top = u * 1.5f),
        )
    }
    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (seconds > 0 || middle) HoldRing(if (seconds > 0) "$seconds" else "", { if (seconds > 0) 0f else progress() }, u)
        else TiltGauge({ if (look.step == Step.BRAKE && look.onGasSide) 0f else abs(tilt()) }, progress, if (gas) Graphite.Green else Graphite.Red, u)
        Spacer(Modifier.height(u * 1.6f))
        val hint = if (seconds > 0) R.string.board_count_sub else when (look.hint) {
            Hint.HOLD -> R.string.tilt_hint_stay
            Hint.FURTHER -> R.string.board_hint_further
            Hint.OTHER_SIDE -> R.string.board_hint_other
            Hint.LIFTED -> R.string.board_lifted
        }
        FitText(stringResource(hint), u * 5.2f, if (seconds == 0 && look.hint == Hint.HOLD) Graphite.Green else Graphite.Text, Modifier.fillMaxWidth(), maxLines = 2, align = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        if (gas) {
            val other = if (gasWithHeel) R.string.board_gas_toes else R.string.board_gas_heel
            GameButton(stringResource(other), u, Modifier.fillMaxWidth().height(u * 11), ButtonLook.SECOND, onClick = onOtherEnd)
            Spacer(Modifier.height(u * 1.4f))
        }
        GameButton(stringResource(R.string.manual_cancel), u, Modifier.fillMaxWidth().height(u * 11), ButtonLook.SECOND, onClick = onClose)
    }
}

/** Fills while the position is held. */
@Composable
private fun HoldRing(text: String, progress: () -> Float, u: Dp) = Box(Modifier.size(u * 28), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize().padding(u * 2)) {
        val line = u.toPx() * 3.2f
        drawArc(Graphite.Track, 0f, 360f, useCenter = false, style = Stroke(line))
        drawArc(Orange, -90f, 360f * progress(), useCenter = false, style = Stroke(line, cap = StrokeCap.Round))
    }
    if (text.isNotEmpty()) FitText(text, u * 11, Graphite.Text, maxLines = 1)
}

/** How far the board leans, 0 to 30°, with the mark it has to pass. The rim fills while it is held. */
@Composable
private fun TiltGauge(tilt: () -> Float, progress: () -> Float, ink: Color, u: Dp) {
    val degrees by remember { derivedStateOf { tilt().roundToInt() } }
    Box(Modifier.size(u * 44, u * 26)) {
        Canvas(Modifier.fillMaxSize()) {
            val line = u.toPx() * 4
            val r = size.width / 2 - line
            val hub = Offset(center.x, r + line)
            fun ring(from: Float, to: Float, radius: Float, width: Float, color: Color) = drawArc(
                color, 180f + from * 6, (to - from) * 6, useCenter = false, hub - Offset(radius, radius), Size(radius * 2, radius * 2), style = Stroke(width),
            )
            ring(0f, 30f, r, line, Graphite.Track)
            ring(BoardLesson.LEAST_PRESS, 30f, r, line, ink.copy(alpha = 0.35f))
            ring(0f, tilt().coerceIn(0f, 30f), r, line, ink)
            ring(0f, 30f * progress(), r + line * 0.75f, line * 0.25f, Orange)
            drawLine(Graphite.Text, hub - Offset(0f, r + line * 0.6f), hub - Offset(0f, r - line * 0.6f), line * 0.2f)
        }
        Column(Modifier.align(Alignment.BottomCenter).width(u * 28), horizontalAlignment = Alignment.CenterHorizontally) {
            FitText("$degrees°", u * 9, Graphite.Text, maxLines = 1)
            FitText(stringResource(R.string.board_least, "${BoardLesson.LEAST_PRESS.roundToInt()}°"), u * 3.3f, Graphite.Soft, Modifier.fillMaxWidth(), maxLines = 1, align = TextAlign.Center)
        }
    }
}

private val TASKS = listOf(Task.REST to R.string.board_try_rest, Task.HALF_GAS to R.string.board_try_gas, Task.HALF_BRAKE to R.string.board_try_brake)

/** The pedals as the game would get them, but the car does not. */
@Composable
private fun TrialPage(
    look: LessonLook, level: () -> Float, progress: () -> Float, gasOnRight: Boolean, state: PedalRocker.State, u: Dp, modifier: Modifier,
    onCalmer: () -> Unit, onFaster: () -> Unit, onDone: () -> Unit,
) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(u * 3)) {
    val task = look.task ?: Task.REST
    Column(Modifier.weight(1.05f).fillMaxHeight()) {
        val say = when {
            state == PedalRocker.State.LIFTED -> R.string.board_lifted
            state == PedalRocker.State.WAITING || task == Task.REST -> R.string.board_level
            task == Task.DONE -> R.string.board_try_done
            else -> TASKS.first { it.first == task }.second
        }
        FitText(stringResource(say), u * 7, if (task == Task.DONE) Graphite.Green else Graphite.Text, Modifier.fillMaxWidth(), maxLines = 2)
        Spacer(Modifier.height(u))
        FitText(stringResource(if (look.calmed) R.string.board_calmed else R.string.board_try_sub), u * 4, if (look.calmed) Graphite.Orange else Graphite.Soft, Modifier.fillMaxWidth(), maxLines = 2)
        Spacer(Modifier.weight(1f))
        TrialBar(level, progress, task, gasOnRight, u)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(u * 1.6f)) {
            GameButton(stringResource(R.string.board_calmer), u, Modifier.weight(1f).height(u * 12), ButtonLook.SECOND, onClick = onCalmer)
            GameButton(stringResource(R.string.board_faster), u, Modifier.weight(1f).height(u * 12), ButtonLook.SECOND, onClick = onFaster)
        }
    }
    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(u * 1.4f)) {
        for ((own, title) in TASKS) {
            Row(Modifier.fillMaxWidth().rowCard(u).height(u * 11).padding(horizontal = u * 2.4f), verticalAlignment = Alignment.CenterVertically) {
                DoneMark(task > own, u * 6)
                FitText(stringResource(title), u * 4, if (task == own) Graphite.Text else Graphite.Soft, Modifier.weight(1f).padding(start = u * 2), maxLines = 2)
            }
        }
        FitText(
            stringResource(R.string.board_set, percent(look.rest.toFloat()), stringResource(FEELS[look.feel.ordinal])), u * 3.7f, Graphite.Soft,
            Modifier.fillMaxWidth().padding(horizontal = u), maxLines = 3,
        )
        Spacer(Modifier.weight(1f))
        GameButton(stringResource(R.string.mount_done), u, Modifier.fillMaxWidth().height(u * 12), ButtonLook.MAIN, onClick = onDone)
    }
}

@Composable
private fun DoneMark(done: Boolean, size: Dp) = Canvas(Modifier.size(size)) {
    drawCircle(if (done) Graphite.Green else Graphite.Muted.copy(alpha = 0.35f))
    if (done) {
        val tick = Path().apply {
            moveTo(this@Canvas.size.width * 0.28f, this@Canvas.size.height * 0.52f)
            lineTo(this@Canvas.size.width * 0.44f, this@Canvas.size.height * 0.68f)
            lineTo(this@Canvas.size.width * 0.73f, this@Canvas.size.height * 0.34f)
        }
        drawPath(tick, Color(0xFF101114), style = Stroke(this.size.width * 0.1f, cap = StrokeCap.Round))
    }
}

/** Brake to one side, gas to the other, and a frame around what is asked for; it fills while that is held. */
@Composable
private fun TrialBar(level: () -> Float, progress: () -> Float, task: Task, gasOnRight: Boolean, u: Dp) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(u * 1.4f)).background(Graphite.Inset).padding(u * 2.6f)) {
        Canvas(Modifier.fillMaxWidth().height(u * 10)) {
            val bar = size.height * 0.62f
            val top = (size.height - bar) / 2
            val side = if (gasOnRight) 1f else -1f
            drawRoundRect(Graphite.Track, Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2))
            val now = level()
            val end = center.x + now * side * size.width / 2
            if (now != 0f) drawRoundRect(if (now > 0) Graphite.Green else Graphite.Red, Offset(minOf(center.x, end), top), Size(abs(end - center.x), bar), CornerRadius(minOf(bar, abs(end - center.x)) / 2))
            drawRect(Graphite.Text, Offset(center.x - bar * 0.05f, 0f), Size(bar * 0.1f, size.height))
            val wanted = when (task) {
                Task.HALF_GAS -> 0.5f
                Task.HALF_BRAKE -> -0.5f
                Task.REST -> 0f
                Task.DONE -> return@Canvas
            }
            val width = BoardTrial.NEAR * size.width
            val corner = Offset(center.x + wanted * side * size.width / 2 - width / 2, 0f)
            drawRoundRect(Orange.copy(alpha = 0.6f), corner, Size(width * progress(), size.height), CornerRadius(bar * 0.2f))
            drawRoundRect(Graphite.Text, corner, Size(width, size.height), CornerRadius(bar * 0.2f), Stroke(bar * 0.1f))
        }
        Spacer(Modifier.height(u))
        // The sides are those of the bar above, also where the text runs from right to left.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (gas in if (LocalLayoutDirection.current == LayoutDirection.Rtl) listOf(gasOnRight, !gasOnRight) else listOf(!gasOnRight, gasOnRight)) FitText(
                stringResource(if (gas) R.string.drive_gas else R.string.drive_brake), u * 4, if (gas) Graphite.Green else Graphite.Red, maxLines = 1,
            )
        }
    }
