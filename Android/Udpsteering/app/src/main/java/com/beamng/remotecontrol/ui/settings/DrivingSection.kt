package com.beamng.remotecontrol.ui.settings

import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.BodyText
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.Chosen
import com.beamng.remotecontrol.ui.ControlPicture
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.PartImage
import com.beamng.remotecontrol.ui.SectionTitle
import com.beamng.remotecontrol.ui.drive.PedalPlate
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.ShifterPicture
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.roundToInt

/** The four presets, and one row for each page: what is chosen there can be seen from here. */
@Composable
internal fun DrivingSection(settings: SettingsManager, u: Dp, noGyroscope: Boolean, onOpen: (SettingsPage) -> Unit, onLearn: () -> Unit) {
    // The rows below follow the presets, and the highlight goes out when a setting of the preset is changed by hand.
    var changes by remember { mutableIntStateOf(0) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> changes++ }
        settings.addListener(listener)
        onDispose { settings.removeListener(listener) }
    }
    val active = remember(changes) { DrivePreset.active(settings.presetSetup) }
    val control = remember(changes) { settings.controlType }
    val wheel = remember(changes) { settings.wheelStyle }
    val pedalPhone = remember(changes) { settings.pedalPhone }
    val steers = pedalPhone == SettingsManager.PEDAL_PHONE_OFF

    if (noGyroscope && control == SettingsManager.CONTROL_GYROSCOPE) TiltIntro(settings, onLearn)
    EqualRow(u) {
        for (preset in DrivePreset.entries) {
            Choice(stringResource(preset.titleRes), steers && active == preset, u, Modifier.weight(1f).fillMaxHeight(), low = true) {
                preset.apply(settings)
                settings.pedalPhone = SettingsManager.PEDAL_PHONE_OFF
            }
        }
    }
    // A preset changes more than the rows below can show.
    if (steers && active != null) BodyText(stringResource(active.subRes), u, Modifier.padding(horizontal = u), soft = true)

    val turn = when {
        control != SettingsManager.CONTROL_GYROSCOPE -> ""
        settings.isWheelTurns -> stringResource(TURN_LABELS[SettingsManager.WHEEL_TURN_CHOICES.indexOf(settings.wheelTurnDeg).coerceAtLeast(0)])
        else -> "${settings.steeringLockDeg.roundToInt()}°"
    }
    // Pedals do not steer: naming a control type here would look as if it were in use.
    val controlNow = if (steers) listed(stringResource(CONTROL_TYPES.first { it.first == control }.second), turn) else stringResource(R.string.settings_pedals_heading)
    PageRow(stringResource(SettingsPage.CONTROL.title), controlNow, u, { onOpen(SettingsPage.CONTROL) }) {
        ControlPicture(control, wheel, Graphite.Text, Modifier.padding(u * 0.6f).fillMaxHeight().aspectRatio(1f))
    }
    // Arrow keys draw no wheel.
    if (control != SettingsManager.CONTROL_BUTTONS) {
        val size = if (settings.isFreeLayout) "" else percent(settings.wheelSizePercent.toFloat())
        PageRow(stringResource(SettingsPage.WHEEL.title), listed(stringResource(wheel.nameRes), size), u, { onOpen(SettingsPage.WHEEL) }) {
            PartImage(wheel.picture, Modifier.padding(u * 0.6f).fillMaxHeight().aspectRatio(1f))
        }
    }
    val pedals = settings.pedalStyle
    // The two share their names, "Sport, Sport" would say nothing.
    val parts = listed(
        "${stringResource(R.string.settings_pedals_heading)}: ${stringResource(pedals.nameRes)}",
        "${stringResource(R.string.settings_shift_style)}: ${stringResource(settings.shiftStyle.nameRes)}",
    )
    PageRow(stringResource(SettingsPage.PEDALS.title), parts, u, { onOpen(SettingsPage.PEDALS) }) {
        PedalPicture(pedals, u * 0.8f, Modifier.padding(vertical = u * 0.7f))
    }
    PageRow(stringResource(SettingsPage.PEDAL_PHONE.title), stringResource(PEDAL_PHONE_LABELS[pedalPhone]), u, { onOpen(SettingsPage.PEDAL_PHONE) }) {
        BoardScene({ -9f }, foot = true, modifier = Modifier.fillMaxSize().padding(u * 0.6f))
    }
    val mirrored = settings.isMirrored
    val places = stringResource(if (settings.isFreeLayout) R.string.arrange_free else R.string.arrange_fixed)
    PageRow(stringResource(SettingsPage.LAYOUT.title), listed(places, if (mirrored) stringResource(R.string.settings_mirrored) else ""), u, { onOpen(SettingsPage.LAYOUT) }) {
        LayoutPicture(mirrored, Modifier.padding(u).fillMaxSize())
    }
}

private val CONTROL_TYPES = listOf(
    Triple(SettingsManager.CONTROL_SLIDER, R.string.control_slider, R.string.control_slider_sub),
    Triple(SettingsManager.CONTROL_GYROSCOPE, R.string.control_gyro, R.string.control_gyro_sub),
    Triple(SettingsManager.CONTROL_BUTTONS, R.string.control_buttons, R.string.control_buttons_sub),
)

private val TURN_LABELS = listOf(R.string.turn_half, R.string.turn_three_quarters, R.string.turn_one, R.string.turn_one_quarter, R.string.turn_car)

private val PEDAL_PHONE_LABELS = listOf(R.string.pedal_phone_off, R.string.pedal_phone_hand, R.string.pedal_phone_foot)

/** Brake and gas of a [style], the brake shorter as in a car. */
@Composable
private fun PedalPicture(style: PedalStyle, gap: Dp, modifier: Modifier) =
    Row(modifier.fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
        for ((plate, tall) in listOf(PedalPlate.BRAKE to 0.62f, PedalPlate.GAS to 1f)) {
            PartImage(style.picture(plate), Modifier.fillMaxHeight(tall).aspectRatio(1f / plate.aspect))
        }
    }

/** A small drive screen: wheel, gauges, pedals. */
@Composable
private fun LayoutPicture(mirrored: Boolean, modifier: Modifier) = Canvas(modifier) {
    val h = size.height
    val line = h * 0.07f
    drawRoundRect(Graphite.Text, Offset(line, line), Size(size.width - 2 * line, h - 2 * line), CornerRadius(h * 0.14f), Stroke(line))
    fun side(x: Float) = size.width * if (mirrored) 1f - x else x
    drawCircle(Graphite.Orange, h * 0.22f, Offset(side(0.24f), h * 0.56f), style = Stroke(line))
    drawRect(Graphite.Muted, Offset(size.width * 0.42f, h * 0.24f), Size(size.width * 0.18f, h * 0.36f))
    for ((x, top) in listOf(0.72f to 0.42f, 0.84f to 0.28f)) {
        drawRect(Graphite.Orange, Offset(side(x) - h * 0.06f, h * top), Size(h * 0.12f, h * (0.78f - top)))
    }
}

/** How the car is steered, with only the settings of the chosen way. */
@Composable
internal fun ControlPage(
    settings: SettingsManager, u: Dp, noGyroscope: Boolean, onLearn: () -> Unit, startOpen: Boolean = false, onMountKeys: () -> Unit = {},
) {
    var controlType by remember { mutableIntStateOf(settings.controlType) }
    var steers by remember { mutableStateOf(settings.pedalPhone == SettingsManager.PEDAL_PHONE_OFF) }
    val wheelStyle = settings.wheelStyle
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.8f)) {
        for ((type, title) in CONTROL_TYPES) {
            PictureChoice(stringResource(title), steers && controlType == type, u, Modifier.weight(1f), shape = 1.6f, onClick = {
                controlType = type
                settings.controlType = type
                // Whoever picks how to steer wants the drive screen back, not the pedals.
                steers = true
                settings.pedalPhone = SettingsManager.PEDAL_PHONE_OFF
            }) { ControlPicture(type, wheelStyle, Graphite.Text, Modifier.padding(u * 1.6f).fillMaxHeight().aspectRatio(1f)) }
        }
    }
    BodyText(stringResource(CONTROL_TYPES.first { it.first == controlType }.third), u, Modifier.padding(horizontal = u, vertical = u * 0.4f), soft = true)

    if (controlType == SettingsManager.CONTROL_GYROSCOPE) {
        var autoTick by remember { mutableIntStateOf(0) }
        if (noGyroscope) {
            SettingRow(stringResource(R.string.tilt_learn), stringResource(R.string.tilt_learn_sub), u) {
                GameButton(stringResource(R.string.tilt_learn_start), u, Modifier.width(u * 30), ButtonLook.MAIN, onClick = onLearn)
            }
            key(autoTick) { settingToggle(R.string.tilt_auto, R.string.tilt_auto_sub, settings::isTiltAutoLearn, u) }
        }
        if (settingToggle(R.string.settings_wheel_turns, R.string.settings_wheel_turns_sub, settings::isWheelTurns, u)) WheelTurnControls(settings, u, onMountKeys)
        else SettingSlider(
            R.string.settings_lock_angle, R.string.settings_lock_angle_sub, settings.steeringLockDeg, 30f..120f, u, { "${it.roundToInt()}°" },
        ) { settings.steeringLockDeg = it }
        Folded(
            stringResource(R.string.settings_fine_tuning),
            listed(stringResource(R.string.settings_speed_limit), stringResource(R.string.settings_dead_zone), stringResource(R.string.settings_steering_smoothing)),
            u, startOpen,
        ) {
            if (settingToggle(R.string.settings_speed_limit, R.string.settings_speed_limit_sub, settings::isSteeringSpeedLimited, u)) {
                SettingSlider(
                    R.string.settings_lock_time, R.string.settings_lock_time_sub, settings.fullLockSeconds,
                    SettingsManager.FULL_LOCK_SECONDS_MIN..SettingsManager.FULL_LOCK_SECONDS_MAX, u, { stringResource(R.string.seconds_value, it) },
                ) { settings.fullLockSeconds = it }
            }
            SettingSlider(
                R.string.settings_dead_zone, R.string.settings_dead_zone_sub, settings.deadZone, 0f..10f, u, { "${it.roundToInt()}°" },
            ) { settings.deadZone = it }
            SettingSlider(
                R.string.settings_steering_smoothing, R.string.settings_steering_smoothing_sub, settings.steeringSmoothing, 0f..0.9f, u, { percent(it * 100) },
            ) {
                // Set by hand, it must not be changed again after the next drive.
                if (noGyroscope && settings.isTiltAutoLearn) {
                    settings.isTiltAutoLearn = false
                    autoTick++
                }
                settings.steeringSmoothing = it
            }
        }
    }
    // Only the on-screen wheel can be let go of.
    if (controlType == SettingsManager.CONTROL_SLIDER &&
        settingToggle(R.string.settings_self_align, R.string.settings_self_align_sub, settings::isWheelSelfAlign, u)
    ) {
        SettingSlider(
            R.string.settings_wheel_return, R.string.settings_wheel_return_sub, settings.wheelReturnPercent.toFloat(),
            ModProtocol.WHEEL_RETURN_MIN.toFloat()..ModProtocol.WHEEL_RETURN_MAX.toFloat(), u, { percent(it) },
        ) { settings.wheelReturnPercent = it.roundToInt() }
    }
}

@Composable
internal fun WheelPage(settings: SettingsManager, u: Dp) {
    var wheelStyle by remember { mutableStateOf(settings.wheelStyle) }
    for (styles in WheelStyle.entries.chunked(4)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
            for (option in styles) {
                PictureChoice(stringResource(option.nameRes), option == wheelStyle, u, Modifier.weight(1f), shape = 1.75f, onClick = {
                    wheelStyle = option
                    settings.wheelStyle = option
                }) { PartImage(option.picture, Modifier.padding(u * 1.4f).fillMaxHeight().aspectRatio(1f)) }
            }
        }
    }
    if (!settings.isFreeLayout) SettingSlider(
        R.string.settings_wheel_size, R.string.settings_wheel_size_sub, settings.wheelSizePercent.toFloat(),
        SettingsManager.WHEEL_SIZE_MIN.toFloat()..SettingsManager.WHEEL_SIZE_MAX.toFloat(), u, { percent(it) },
    ) { settings.wheelSizePercent = it.roundToInt() }
}

@Composable
internal fun PedalsPage(settings: SettingsManager, u: Dp) {
    var pedalStyle by remember { mutableStateOf(settings.pedalStyle) }
    for (styles in PedalStyle.entries.chunked(3)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
            for (option in styles) {
                PictureChoice(stringResource(option.nameRes), option == pedalStyle, u, Modifier.weight(1f), shape = 2.1f, onClick = {
                    pedalStyle = option
                    settings.pedalStyle = option
                }) { PedalPicture(option, u * 2, Modifier.padding(vertical = u * 1.6f)) }
            }
        }
    }
    // With tilt the phone steers itself, so both thumbs are free for pedals.
    if (settings.controlType == SettingsManager.CONTROL_GYROSCOPE) {
        SettingOptions(
            R.string.settings_pedals, R.string.settings_pedals_sub,
            listOf(R.string.settings_pedals_together, R.string.settings_pedals_split), if (settings.isSplitPedals) 1 else 0, u,
        ) { settings.isSplitPedals = it == 1 }
    }
    settingToggle(R.string.settings_analog_pedals, R.string.settings_analog_pedals_sub, settings::isAnalogPedals, u)
    SectionTitle(stringResource(R.string.settings_shift_style), u)
    var shiftStyle by remember { mutableStateOf(settings.shiftStyle) }
    for (styles in ShiftStyle.entries.chunked(4)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
            for (option in styles) {
                PictureChoice(stringResource(option.nameRes), option == shiftStyle, u, Modifier.weight(1f), shape = 1.05f, onClick = {
                    shiftStyle = option
                    settings.shiftStyle = option
                }) { ShifterPicture(option, Modifier.fillMaxHeight().padding(vertical = u * 1.4f)) }
            }
            repeat(4 - styles.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
internal fun LayoutPage(settings: SettingsManager, u: Dp, onArrange: () -> Unit) {
    if (!settings.isFreeLayout) settingToggle(R.string.settings_mirrored, R.string.settings_mirrored_sub, settings::isMirrored, u)
    ArrangeRow(u, onArrange)
}

/** What belongs to turning the phone like a wheel; every part of the mounted screen has its own switch. */
@Composable
internal fun WheelTurnControls(settings: SettingsManager, u: Dp, onMountKeys: () -> Unit = {}) {
    SettingOptions(
        R.string.settings_turn_lock, R.string.settings_turn_lock_sub, TURN_LABELS,
        SettingsManager.WHEEL_TURN_CHOICES.indexOf(settings.wheelTurnDeg), u, lastWidth = 1.5f,
    ) { settings.wheelTurnDeg = SettingsManager.WHEEL_TURN_CHOICES[it] }
    var mounted by remember { mutableStateOf(settings.isWheelMounted) }
    SettingOptions(
        R.string.settings_mount, R.string.settings_mount_sub, listOf(R.string.mount_hands, R.string.mount_wheel), if (mounted) 1 else 0, u,
    ) {
        mounted = it == 1
        settings.isWheelMounted = mounted
    }
    if (!mounted) return
    val keys = settings.mountKeys.filterNotNull().map { stringResource(nameOf(it)) }.ifEmpty { listOf(stringResource(R.string.mount_empty)) }
    PageRow(stringResource(R.string.mount_keys), listed(*keys.toTypedArray()), GameIcon.KEYS, u, onMountKeys)
    if (settingToggle(R.string.settings_mount_light, R.string.settings_mount_light_sub, settings::isMountLight, u)) {
        SettingSlider(
            R.string.settings_mount_light_from, R.string.settings_mount_light_from_sub, settings.mountLightPercent.toFloat(),
            SettingsManager.MOUNT_LIGHT_MIN.toFloat()..SettingsManager.MOUNT_LIGHT_MAX.toFloat(), u, { percent(it) },
        ) { settings.mountLightPercent = it.roundToInt() }
    }
}

/** A second phone that is only gas and brake. A board nobody has shown yet is taught at once. */
@Composable
internal fun PedalPhoneControls(settings: SettingsManager, u: Dp, onTeach: () -> Unit = {}) {
    var mode by remember { mutableIntStateOf(settings.pedalPhone) }
    fun choose(new: Int) {
        mode = new
        settings.pedalPhone = new
    }
    val on = mode != SettingsManager.PEDAL_PHONE_OFF
    SettingRow(
        stringResource(R.string.settings_pedal_phone), stringResource(R.string.settings_pedal_phone_sub), u,
        Modifier.clip(RoundedCornerShape(u * 1.1f)).toggleable(on, role = Role.Switch) {
            choose(if (it) SettingsManager.PEDAL_PHONE_HAND else SettingsManager.PEDAL_PHONE_OFF)
        },
    ) { GameSwitch(on, u) }
    if (!on) return
    SectionTitle(stringResource(R.string.board_how), u)
    EqualRow(u) {
        WayCard(R.string.pedal_phone_hand, R.string.pedal_hand_sub, mode == SettingsManager.PEDAL_PHONE_HAND, u, { choose(SettingsManager.PEDAL_PHONE_HAND) }) {
            PhoneWithPedals(settings.pedalStyle, Modifier.fillMaxHeight())
        }
        WayCard(R.string.pedal_phone_foot, R.string.pedal_foot_sub, mode == SettingsManager.PEDAL_PHONE_FOOT, u, {
            choose(SettingsManager.PEDAL_PHONE_FOOT)
            if (settings.boardEnds == null) onTeach()
        }) { BoardScene({ -9f }, foot = true, modifier = Modifier.fillMaxSize()) }
    }
    if (mode == SettingsManager.PEDAL_PHONE_FOOT) BoardControls(settings, u, onTeach)
}

/** A way to press the pedals: its picture, its name and what it needs. */
@Composable
private fun RowScope.WayCard(@StringRes title: Int, @StringRes text: Int, on: Boolean, u: Dp, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) {
    val corner = RoundedCornerShape(u * 1.4f)
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(corner).background(if (on) Chosen else Graphite.Row).border(u * 0.7f, if (on) Orange else Color.Transparent, corner)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on },
    ) {
        Box(Modifier.fillMaxWidth().height(u * 26).background(Graphite.Inset).padding(u * 2.4f), contentAlignment = Alignment.Center, content = picture)
        Column(Modifier.padding(horizontal = u * 2.4f, vertical = u * 1.6f)) {
            FitText(stringResource(title), u * 5, if (on) Color.White else Graphite.Text, maxLines = 1)
            FitText(stringResource(text), u * 3.7f, if (on) Color(0xFFFFE9DA) else Graphite.Soft, maxLines = 4)
        }
    }
}
