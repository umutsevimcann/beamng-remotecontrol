package com.beamng.remotecontrol.ui.settings

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import android.view.Surface
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.input.AccelerometerTilt
import com.beamng.remotecontrol.input.TiltCalibration
import com.beamng.remotecontrol.input.TiltCalibration.Hint
import com.beamng.remotecontrol.input.TiltCalibration.Step
import com.beamng.remotecontrol.input.TiltSetup
import com.beamng.remotecontrol.input.sidewaysDegrees
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.BodyText
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.Chosen
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.GameScreen
import com.beamng.remotecontrol.ui.PartImage
import com.beamng.remotecontrol.ui.ScreenTitle
import com.beamng.remotecontrol.ui.SecondButton
import com.beamng.remotecontrol.ui.SectionTitle
import com.beamng.remotecontrol.ui.rowCard
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.isArabic
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Only phones without a gyroscope come here: see hasOnlyAccelerometer().

private val Orange = Color(0xFFFF6600)
private val Good get() = if (Graphite.colorBlind) Color(0xFF4AA8FF) else Color(0xFF4FDC88)

/**
 * The question when tilt steering is chosen. Only an answer ends it: a stray touch beside the
 * card does nothing, and the back key puts it off until the page is opened again.
 */
@Composable
internal fun TiltIntro(settings: SettingsManager, onSteps: () -> Unit) {
    var open by remember { mutableStateOf(!settings.isTiltIntroSeen) }
    if (!open) return
    val close = {
        settings.isTiltIntroSeen = true
        open = false
    }
    val auto = {
        settings.isTiltAutoLearn = true
        close()
    }
    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        TiltIntroCard(onSteps = { close(); onSteps() }, onAuto = auto)
    }
}

/** The question on its own, so that it can be drawn without a second window. */
@Composable
internal fun TiltIntroCard(onSteps: () -> Unit, onAuto: () -> Unit) {
    val screen = LocalConfiguration.current
    val u = minOf(screen.screenHeightDp / 100f, screen.screenWidthDp / 165f).dp
    CompositionLocalProvider(LocalLayoutDirection provides if (isArabic()) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(
            Modifier
                .width(u * 140)
                .background(Graphite.PanelBottom, RoundedCornerShape(u * 2.2f))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = u * 4, vertical = u * 3),
            verticalArrangement = Arrangement.spacedBy(u * 2),
        ) {
            SectionTitle(stringResource(R.string.tilt_ask_title), u)
            BodyText(stringResource(R.string.tilt_ask_body), u)
            EqualRow(u) {
                Answer(R.string.tilt_ask_steps, R.string.tilt_ask_steps_sub, Chosen, u, onSteps)
                Answer(R.string.tilt_ask_auto, R.string.tilt_ask_auto_sub, SecondButton, u, onAuto)
            }
        }
    }
}

@Composable
private fun RowScope.Answer(@StringRes title: Int, @StringRes text: Int, ground: Color, u: Dp, onClick: () -> Unit) = Column(
    Modifier
        .weight(1f)
        .fillMaxHeight()
        .clip(RoundedCornerShape(u * 1.1f))
        .background(ground)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = u * 2.8f, vertical = u * 2.4f),
) {
    FitText(stringResource(title), u * 4.6f, Color.White)
    Spacer(Modifier.height(u * 0.8f))
    FitText(stringResource(text), u * 4, Color.White, maxLines = 5, weight = FontWeight.SemiBold)
}

/** What the screen shows of a [TiltCalibration] at one moment. */
private data class Look(val step: Step, val hint: Hint, val angle: Float, val right: Float, val left: Float, val progress: Float)

private fun TiltCalibration.look() = Look(step, hint, angle, right, left, progress)

/**
 * The three steps and their result, over the whole screen. [calibration] and [live] are for
 * tests, which have no sensor.
 */
@Composable
internal fun TiltWizard(
    settings: SettingsManager,
    calibration: TiltCalibration = remember { TiltCalibration(settings.tiltSensorGap, settings.steeringSmoothing) },
    live: Boolean = true,
    onClose: () -> Unit,
) {
    var look by remember { mutableStateOf(calibration.look()) }
    var steering by remember { mutableFloatStateOf(0f) }
    val step by remember { derivedStateOf { look.step } }
    val setup = remember(step) { if (step == Step.DONE) calibration.result() else null }
    val trial = remember(setup) { setup?.let { AccelerometerTilt().apply { gapDegrees = it.gapDegrees } } }

    if (live) {
        BackHandler(onBack = onClose)
        val view = LocalView.current
        DisposableEffect(trial) {
            val stop = readTilt(view) { degrees, nanos ->
                if (setup != null && trial != null) {
                    steering = trial.steering(trial.filter(degrees, nanos, setup.smoothing, setup.deadZone), setup.lockDegrees)
                } else {
                    // Felt, not only seen: the player looks at the phone from an angle here.
                    if (calibration.add(degrees, nanos)) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    look = calibration.look()
                }
            }
            onDispose(stop)
        }
        // Nobody touches the screen during the steps.
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
    }

    GameScreen(quiet = true) { u ->
        ScreenTitle(stringResource(R.string.tilt_learn), u, onClose)
        Spacer(Modifier.height(u * 2.6f))
        Row(
            Modifier.fillMaxSize().clip(RoundedCornerShape(u * 2.2f)).background(Graphite.Sheet).padding(u * 3.6f),
            horizontalArrangement = Arrangement.spacedBy(u * 4),
        ) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(u * 1.6f)) {
                if (setup == null) {
                    StepWords(step, { look }, u, onClose)
                } else {
                    ResultWords(settings, setup, u, onClose) {
                        settings.steeringLockDeg = setup.lockDegrees
                        settings.deadZone = setup.deadZone
                        settings.tiltSensorGap = setup.gapDegrees
                        settings.setLearnedSmoothing(setup.smoothing)
                        settings.isTiltIntroSeen = true
                        onClose()
                    }
                }
            }
            if (setup == null) StepPicture({ look }, settings, u) else TrialWheel({ steering }, settings, u)
        }
    }
}

/** Calls [onTilt] with every reading of the accelerometer; returns how to end it. */
private fun readTilt(view: View, onTilt: (Float, Long) -> Unit): () -> Unit {
    val manager = view.context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val rotation = view.display?.rotation ?: Surface.ROTATION_90
            sidewaysDegrees(rotation, event.values[0], event.values[1], event.values[2])?.let { onTilt(it, event.timestamp) }
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }
    manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { manager.registerListener(listener, it, AccelerometerTilt.SAMPLE_PERIOD_US) }
    return { manager.unregisterListener(listener) }
}

@Composable
private fun ColumnScope.StepWords(step: Step, look: () -> Look, u: Dp, onClose: () -> Unit) {
    val (title, text) = when (step) {
        Step.LEVEL -> R.string.tilt_level to R.string.tilt_level_text
        Step.SLOW -> R.string.tilt_slow to R.string.tilt_slow_text
        else -> R.string.tilt_full to R.string.tilt_full_text
    }
    val hint by remember { derivedStateOf { look().hint } }
    Row(horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        for (part in listOf(Step.LEVEL, Step.SLOW, Step.FULL)) {
            Canvas(Modifier.weight(1f).height(u * 1.6f)) {
                val done = if (part < step) 1f else if (part == step) look().progress else 0f
                val round = CornerRadius(size.height / 2)
                drawRoundRect(Color(0xFF606570), cornerRadius = round)
                val filled = size.width * done
                drawRoundRect(Orange, Offset(if (rtl) size.width - filled else 0f, 0f), Size(filled, size.height), round)
            }
        }
    }
    FitText(stringResource(title), u * 6.6f, Graphite.Text, heading = true)
    BodyText(stringResource(text), u, color = Graphite.Soft)
    Spacer(Modifier.weight(1f))
    FitText(
        stringResource(
            when (hint) {
                Hint.STAY -> R.string.tilt_hint_stay
                Hint.LEVEL -> R.string.tilt_hint_level
                Hint.RIGHT -> R.string.tilt_hint_right
                Hint.LEFT -> R.string.tilt_hint_left
                Hint.FURTHER -> R.string.tilt_hint_further
                Hint.BACK -> R.string.tilt_hint_back
            },
        ),
        u * 5, Graphite.Text,
    )
    GameButton(stringResource(R.string.manual_cancel), u, Modifier.fillMaxWidth().height(u * 12), ButtonLook.SECOND, onClick = onClose)
}

@Composable
private fun ColumnScope.ResultWords(settings: SettingsManager, setup: TiltSetup, u: Dp, onKeepOld: () -> Unit, onUse: () -> Unit) {
    FitText(stringResource(R.string.tilt_done), u * 6.6f, Graphite.Text, heading = true)
    BodyText(stringResource(R.string.tilt_done_text), u, color = Graphite.Soft)
    Change(R.string.settings_lock_angle, "${settings.steeringLockDeg.roundToInt()}°", "${setup.lockDegrees.roundToInt()}°", u)
    Change(R.string.settings_dead_zone, "${settings.deadZone.roundToInt()}°", "${setup.deadZone.roundToInt()}°", u)
    Change(R.string.settings_steering_smoothing, percent(settings.steeringSmoothing * 100), percent(setup.smoothing * 100), u)
    Spacer(Modifier.weight(1f))
    Row(horizontalArrangement = Arrangement.spacedBy(u * 1.8f)) {
        GameButton(stringResource(R.string.tilt_keep_old), u, Modifier.weight(1f).height(u * 12), ButtonLook.SECOND, onClick = onKeepOld)
        GameButton(stringResource(R.string.tilt_use), u, Modifier.weight(1f).height(u * 12), ButtonLook.MAIN, onClick = onUse)
    }
}

/** A setting with its value before and after. */
@Composable
private fun Change(@StringRes name: Int, before: String, after: String, u: Dp) = Row(
    Modifier.fillMaxWidth().rowCard(u).height(u * 8.4f).padding(horizontal = u * 2.2f),
    verticalAlignment = Alignment.CenterVertically,
) {
    FitText(stringResource(name), u * 3.9f, Graphite.Text, Modifier.weight(1f))
    if (before != after) FitText(before, u * 3.6f, Graphite.Muted, Modifier.padding(horizontal = u * 1.6f), maxLines = 1)
    FitText(after, u * 4.4f, Graphite.Text, Modifier.width(u * 9), maxLines = 1, align = TextAlign.End)
}

/** The phone as it is held now, under a scale that fills up with what was reached. */
@Composable
private fun RowScope.StepPicture(look: () -> Look, settings: SettingsManager, u: Dp) = Column(
    Modifier.weight(1.12f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    val track = if (Graphite.isDark) Color(0xFF606570) else Color(0xFFA7AEBF)
    val ink = Graphite.Text
    Box(Modifier.weight(1f, fill = false).aspectRatio(1.28f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.height * 0.55f
            val centre = Offset(size.width / 2, size.height * 0.62f)
            val now = look()
            val wide = size.height * 0.05f
            arc(centre, r, -90f, 90f, track, wide * 0.8f)
            when (now.step) {
                Step.LEVEL -> arc(centre, r, -TiltCalibration.LEVEL_DEGREES, TiltCalibration.LEVEL_DEGREES, Good, wide)
                Step.SLOW -> {
                    val end = TiltCalibration.SLOW_DEGREES
                    arc(centre, r, now.left.coerceAtLeast(-end), now.right.coerceAtMost(end), Orange, wide)
                    for (mark in listOf(-end, end)) tick(centre, r, mark, ink, wide * 0.4f)
                }
                else -> arc(centre, r, now.left, now.right, Orange, wide)
            }
            tick(centre, r, now.angle, ink, wide * 0.65f)
            rotate(now.angle, centre) {
                val w = r * 1.22f
                val h = w * 0.5f
                val corner = centre - Offset(w / 2, h / 2)
                drawRoundRect(Color(0xFF0A0B0E), corner, Size(w, h), CornerRadius(w * 0.07f))
                drawRoundRect(Color(0xFF9AA1B1), corner, Size(w, h), CornerRadius(w * 0.07f), style = Stroke(w * 0.022f))
                drawRoundRect(Color(0xFF26303F), corner + Offset(w * 0.06f, h * 0.09f), Size(w * 0.88f, h * 0.82f), CornerRadius(w * 0.03f))
            }
        }
        // On the drawn phone: its centre lies 12 % of the height below the middle of the box.
        PartImage(
            settings.wheelStyle.picture,
            Modifier.fillMaxHeight(0.24f).aspectRatio(1f).graphicsLayer {
                translationY = size.height / 0.24f * 0.12f
                rotationZ = look().angle
            },
        )
    }
    val degrees by remember { derivedStateOf { abs(look().angle).roundToInt() } }
    FitText("$degrees°", u * 6, Graphite.Text, maxLines = 1, heading = true)
}

/** An arc of the scale from [from] to [to], degrees from the top, positive = right. */
private fun DrawScope.arc(centre: Offset, r: Float, from: Float, to: Float, color: Color, width: Float) {
    if (to <= from) return
    drawArc(color, from - 90f, to - from, false, centre - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(width, cap = StrokeCap.Round))
}

private fun DrawScope.tick(centre: Offset, r: Float, degrees: Float, color: Color, width: Float) {
    val a = Math.toRadians(degrees - 90.0)
    val out = Offset(cos(a).toFloat(), sin(a).toFloat())
    drawLine(color, centre + out * (r * 0.9f), centre + out * (r * 1.1f), width, StrokeCap.Round)
}

/** The player's own wheel, turned by the new settings before they are kept. */
@Composable
private fun RowScope.TrialWheel(steering: () -> Float, settings: SettingsManager, u: Dp) = Column(
    Modifier.weight(1.12f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 3),
) {
    PartImage(settings.wheelStyle.picture, Modifier.weight(1f).aspectRatio(1f).graphicsLayer { rotationZ = steering() * 100f })
    Canvas(Modifier.fillMaxWidth(0.8f).height(u * 2)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(Color(0xFF606570), cornerRadius = round)
        val reach = size.width / 2 * steering()
        drawRoundRect(Orange, Offset(size.width / 2 + minOf(0f, reach), 0f), Size(abs(reach), size.height), round)
    }
}
