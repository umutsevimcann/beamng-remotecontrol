package com.beamng.remotecontrol.ui.settings

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.input.hasOnlyAccelerometer
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.BodyText
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.ControlPicture
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.PageTab
import com.beamng.remotecontrol.ui.PagesScreen
import com.beamng.remotecontrol.ui.PartImage
import com.beamng.remotecontrol.ui.SectionTitle
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.dash.DashPreview
import com.beamng.remotecontrol.ui.dash.sampleDashState
import com.beamng.remotecontrol.ui.drive.PedalPlate
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.ShifterPicture
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.roundToInt

enum class SettingsSection { DRIVING, DASHBOARD, FEEDBACK, MOD, WALK, GENERAL, NEWS }

/**
 * The settings, laid out like the game's options: sections on the left, the open one on
 * the right. Every change is written at once; there is no Save.
 */
@Composable
fun SettingsScreen(
    settings: SettingsManager, onBack: () -> Unit, onSetupGuide: () -> Unit,
    initialSection: SettingsSection = SettingsSection.DRIVING, onBackup: () -> Unit = {}, onRestore: () -> Unit = {},
    /** Opens the arranging screen. [visit] goes up on the way back: that screen changes settings shown here. */
    onArrange: () -> Unit = {}, visit: Int = 0,
) {
    val context = LocalContext.current
    // Before the wizards, which take its place: afterwards the same page is open again.
    var section by rememberSaveable { mutableStateOf(initialSection) }
    // Everything about learning the phone hangs on this: with a gyroscope none of it exists.
    val noGyroscope = remember { hasOnlyAccelerometer(context) }
    var learning by rememberSaveable { mutableStateOf(false) }
    if (noGyroscope && learning) {
        TiltWizard(settings) { learning = false }
        return
    }
    var teachingBoard by rememberSaveable { mutableStateOf(false) }
    if (teachingBoard) {
        BoardWizard(settings) { teachingBoard = false }
        return
    }
    val tabs = listOf(
        PageTab(SettingsSection.DRIVING, GameIcon.WHEEL, stringResource(R.string.settings_sec_driving)),
        PageTab(SettingsSection.DASHBOARD, GameIcon.GAUGE, stringResource(R.string.settings_sec_dashboard)),
        PageTab(SettingsSection.FEEDBACK, GameIcon.VIBRATE, stringResource(R.string.settings_sec_feedback)),
        PageTab(SettingsSection.MOD, GameIcon.MOD, stringResource(R.string.settings_sec_mod)),
        PageTab(SettingsSection.WALK, GameIcon.WALK, stringResource(R.string.settings_sec_walk)),
        PageTab(SettingsSection.GENERAL, GameIcon.GENERAL, stringResource(R.string.settings_sec_general)),
        PageTab(SettingsSection.NEWS, GameIcon.NEWS, stringResource(R.string.settings_sec_news)),
    )
    PagesScreen(stringResource(R.string.settings_heading), onBack, tabs, section, { section = it }) { u ->
        when (section) {
            SettingsSection.DRIVING -> DrivingSection(settings, u, noGyroscope, visit, onArrange, { learning = true }) { teachingBoard = true }
            SettingsSection.DASHBOARD -> DashboardSection(settings, u)
            SettingsSection.FEEDBACK -> FeedbackSection(settings, u)
            SettingsSection.MOD -> ModSection(settings, u, onArrange)
            SettingsSection.WALK -> WalkSection(settings, u, noGyroscope)
            SettingsSection.GENERAL -> GeneralSection(settings, u, onSetupGuide, onReset = onBack, onBackup, onRestore)
            SettingsSection.NEWS -> NewsSection(settings, u)
        }
    }
}

@Composable
internal fun percent(value: Float): String = stringResource(R.string.percent_value, value.roundToInt())

@Composable
private fun DrivingSection(settings: SettingsManager, u: Dp, noGyroscope: Boolean, visit: Int, onArrange: () -> Unit, onLearn: () -> Unit, onTeachBoard: () -> Unit) {
    var presetTick by remember { mutableIntStateOf(0) }
    // Read back from the settings, so the highlight goes out when one of them is changed by hand.
    var activePreset by remember { mutableStateOf(DrivePreset.active(settings.presetSetup)) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            activePreset = DrivePreset.active(settings.presetSetup)
        }
        settings.addListener(listener)
        onDispose { settings.removeListener(listener) }
    }

    SectionTitle(stringResource(R.string.settings_presets_heading), u)
    for (pair in DrivePreset.entries.chunked(2)) {
        EqualRow(u) {
            for (preset in pair) {
                Choice(
                    stringResource(preset.titleRes), activePreset == preset, u, Modifier.weight(1f).fillMaxHeight(),
                    subtitle = stringResource(preset.subRes),
                ) {
                    preset.apply(settings)
                    presetTick++
                }
            }
        }
    }
    // A preset writes several of the settings below: they are read again after it.
    key(presetTick, visit) { DrivingControls(settings, u, noGyroscope, onArrange, onLearn, onTeachBoard) }
}

/** What belongs to turning the phone like a wheel; every part of the mounted screen has its own switch. */
@Composable
internal fun WheelTurnControls(settings: SettingsManager, u: Dp) {
    SettingOptions(
        R.string.settings_turn_lock, R.string.settings_turn_lock_sub,
        listOf(R.string.turn_half, R.string.turn_three_quarters, R.string.turn_one, R.string.turn_one_quarter, R.string.turn_car),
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
    settingToggle(R.string.settings_mount_horn, R.string.settings_mount_key_sub, settings::isMountHorn, u)
    settingToggle(R.string.settings_mount_handbrake, R.string.settings_mount_key_sub, settings::isMountHandbrake, u)
    settingToggle(R.string.settings_mount_shift, R.string.settings_mount_key_sub, settings::isMountShift, u)
    if (settingToggle(R.string.settings_mount_light, R.string.settings_mount_light_sub, settings::isMountLight, u)) {
        SettingSlider(
            R.string.settings_mount_light_from, R.string.settings_mount_light_from_sub, settings.mountLightPercent.toFloat(),
            SettingsManager.MOUNT_LIGHT_MIN.toFloat()..SettingsManager.MOUNT_LIGHT_MAX.toFloat(), u, { percent(it) },
        ) { settings.mountLightPercent = it.roundToInt() }
    }
}

/** A second phone that is only gas and brake. */
@Composable
internal fun PedalPhoneControls(settings: SettingsManager, u: Dp, onTeach: () -> Unit = {}) {
    var mode by remember { mutableIntStateOf(settings.pedalPhone) }
    SettingOptions(
        R.string.settings_pedal_phone, R.string.settings_pedal_phone_sub,
        listOf(R.string.pedal_phone_off, R.string.pedal_phone_hand, R.string.pedal_phone_foot), mode, u,
    ) {
        mode = it
        settings.pedalPhone = it
    }
    if (mode == SettingsManager.PEDAL_PHONE_FOOT) BoardControls(settings, u, onTeach)
}

@Composable
internal fun DrivingControls(settings: SettingsManager, u: Dp, noGyroscope: Boolean = false, onArrange: () -> Unit = {}, onLearn: () -> Unit = {}, onTeachBoard: () -> Unit = {}) {
    var controlType by remember { mutableIntStateOf(settings.controlType) }
    var wheelStyle by remember { mutableStateOf(settings.wheelStyle) }

    SectionTitle(stringResource(R.string.settings_control_type), u)
    val types = listOf(
        Triple(SettingsManager.CONTROL_SLIDER, R.string.control_slider, R.string.control_slider_sub),
        Triple(SettingsManager.CONTROL_GYROSCOPE, R.string.control_gyro, R.string.control_gyro_sub),
        Triple(SettingsManager.CONTROL_BUTTONS, R.string.control_buttons, R.string.control_buttons_sub),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.8f)) {
        for ((type, title) in types) {
            PictureChoice(stringResource(title), controlType == type, u, Modifier.weight(1f), shape = 1.6f, onClick = {
                controlType = type
                settings.controlType = type
            }) { ControlPicture(type, wheelStyle, Graphite.Text, Modifier.padding(u * 1.6f).fillMaxHeight().aspectRatio(1f)) }
        }
    }
    BodyText(stringResource(types.first { it.first == controlType }.third), u, Modifier.padding(horizontal = u, vertical = u * 0.4f), soft = true)

    // These only shape tilt steering; elsewhere they would be dead controls.
    if (controlType == SettingsManager.CONTROL_GYROSCOPE) {
        var autoTick by remember { mutableIntStateOf(0) }
        if (noGyroscope) {
            TiltIntro(settings, onLearn)
            SettingRow(stringResource(R.string.tilt_learn), stringResource(R.string.tilt_learn_sub), u) {
                GameButton(stringResource(R.string.tilt_learn_start), u, Modifier.width(u * 30), ButtonLook.MAIN, onClick = onLearn)
            }
            key(autoTick) { settingToggle(R.string.tilt_auto, R.string.tilt_auto_sub, settings::isTiltAutoLearn, u) }
        }
        if (settingToggle(R.string.settings_wheel_turns, R.string.settings_wheel_turns_sub, settings::isWheelTurns, u)) WheelTurnControls(settings, u)
        else SettingSlider(
            R.string.settings_lock_angle, R.string.settings_lock_angle_sub, settings.steeringLockDeg, 30f..120f, u, { "${it.roundToInt()}°" },
        ) { settings.steeringLockDeg = it }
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
    // Arrow keys draw no wheel.
    if (controlType != SettingsManager.CONTROL_BUTTONS) {
        SectionTitle(stringResource(R.string.settings_wheel_style), u)
        for (styles in WheelStyle.entries.chunked(4)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
                for (option in styles) {
                    PictureChoice(stringResource(option.nameRes), option == wheelStyle, u, Modifier.weight(1f), shape = 1.2f, onClick = {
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
    // Only the on-screen wheel can be let go of.
    if (controlType == SettingsManager.CONTROL_SLIDER &&
        settingToggle(R.string.settings_self_align, R.string.settings_self_align_sub, settings::isWheelSelfAlign, u)
    ) {
        SettingSlider(
            R.string.settings_wheel_return, R.string.settings_wheel_return_sub, settings.wheelReturnPercent.toFloat(),
            ModProtocol.WHEEL_RETURN_MIN.toFloat()..ModProtocol.WHEEL_RETURN_MAX.toFloat(), u, { percent(it) },
        ) { settings.wheelReturnPercent = it.roundToInt() }
    }
    SectionTitle(stringResource(R.string.settings_pedals_heading), u)
    PedalPhoneControls(settings, u, onTeachBoard)
    var pedalStyle by remember { mutableStateOf(settings.pedalStyle) }
    for (styles in PedalStyle.entries.chunked(3)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
            for (option in styles) {
                PictureChoice(stringResource(option.nameRes), option == pedalStyle, u, Modifier.weight(1f), shape = 1.4f, onClick = {
                    pedalStyle = option
                    settings.pedalStyle = option
                }) {
                    Row(
                        Modifier.fillMaxHeight().padding(vertical = u * 1.6f), horizontalArrangement = Arrangement.spacedBy(u * 2),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        for ((plate, tall) in listOf(PedalPlate.BRAKE to 0.62f, PedalPlate.GAS to 1f)) {
                            PartImage(option.picture(plate), Modifier.fillMaxHeight(tall).aspectRatio(1f / plate.aspect))
                        }
                    }
                }
            }
        }
    }
    // With tilt the phone steers itself, so both thumbs are free for pedals.
    if (controlType == SettingsManager.CONTROL_GYROSCOPE) {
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
    SectionTitle(stringResource(R.string.settings_layout_heading), u)
    if (!settings.isFreeLayout) settingToggle(R.string.settings_mirrored, R.string.settings_mirrored_sub, settings::isMirrored, u)
    ArrangeRow(u, onArrange)
}

@Composable
private fun DashboardSection(settings: SettingsManager, u: Dp) {
    var layout by remember { mutableStateOf(settings.dashLayout) }
    var metric by remember { mutableStateOf(settings.useMetricUnits()) }

    SectionTitle(stringResource(R.string.settings_dash_layout), u)
    val sample = remember(metric) { sampleDashState(metric) }
    // Nine layouts: three rows of three, large enough to tell them apart.
    for (layouts in DashLayout.entries.chunked(3)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.8f)) {
            for (option in layouts) {
                PictureChoice(stringResource(option.nameRes), option == layout, u, Modifier.weight(1f), onClick = {
                    layout = option
                    settings.dashLayout = option
                }) {
                    // A real, scaled-down instance of the layout: the thumbnail can't drift from the truth.
                    DashPreview(option, sample, u * 1.4f, u * 0f, Modifier.fillMaxSize())
                }
            }
        }
    }
    settingToggle(R.string.settings_perf_timer, R.string.settings_perf_timer_sub, settings::isPerfTimerEnabled, u)
    settingToggle(R.string.settings_gforce, R.string.settings_gforce_sub, settings::showGForce, u)
    settingToggle(R.string.settings_dashboard_only, R.string.settings_dashboard_only_sub, settings::isDashboardOnly, u)
    SettingOptions(R.string.settings_units, R.string.settings_units_sub, listOf(R.string.unit_kmh, R.string.unit_mph), if (metric) 0 else 1, u) {
        metric = it == 0
        settings.setUseMetricUnits(metric)
    }
}

@Composable
private fun FeedbackSection(settings: SettingsManager, u: Dp) {
    // One switch per event; hidden while vibration is off altogether.
    if (settingToggle(R.string.settings_haptics, R.string.settings_haptics_sub, settings::isHapticEnabled, u)) {
        SectionTitle(stringResource(R.string.settings_haptics_when), u)
        settingToggle(R.string.haptic_gear, R.string.haptic_gear_sub, settings::hapticGear, u)
        settingToggle(R.string.haptic_impact, R.string.haptic_impact_sub, settings::hapticImpact, u)
        settingToggle(R.string.haptic_landing, R.string.haptic_landing_sub, settings::hapticLanding, u)
        settingToggle(R.string.haptic_abs, R.string.haptic_abs_sub, settings::hapticAbs, u)
        settingToggle(R.string.haptic_traction, R.string.haptic_traction_sub, settings::hapticTraction, u)
        settingToggle(R.string.haptic_redline, R.string.haptic_redline_sub, settings::hapticRedline, u)
    }
}

/** On foot (mod 2.3+): the walking screen that replaces the drive screen when you get out. */
@Composable
internal fun WalkSection(settings: SettingsManager, u: Dp, noGyroscope: Boolean) {
    // Said first and plainly: none of this exists without the mod.
    NoteCard(stringResource(R.string.walk_title), stringResource(R.string.walk_mod_note), Graphite.Orange, u, stringResource(R.string.walk_note))

    SectionTitle(stringResource(R.string.walk_move_heading), u)
    SettingOptions(
        R.string.walk_stick, R.string.walk_stick_sub, listOf(R.string.walk_stick_left, R.string.walk_stick_right), if (settings.isWalkStickRight) 1 else 0, u,
    ) { settings.isWalkStickRight = it == 1 }
    SettingOptions(
        R.string.walk_sprint, R.string.walk_sprint_sub, listOf(R.string.walk_sprint_edge, R.string.walk_sprint_key_option),
        if (settings.isWalkSprintKey) 1 else 0, u,
    ) { settings.isWalkSprintKey = it == 1 }
    SettingOptions(
        R.string.walk_crouch, R.string.walk_crouch_sub, listOf(R.string.walk_crouch_hold, R.string.walk_crouch_toggle),
        if (settings.isWalkCrouchToggle) 1 else 0, u,
    ) { settings.isWalkCrouchToggle = it == 1 }

    SectionTitle(stringResource(R.string.walk_look_heading), u)
    SettingSlider(R.string.walk_look, R.string.walk_look_sub, settings.walkLookSpeed, 0.3f..3f, u, { "×%.1f".format(it) }) { settings.walkLookSpeed = it }
    settingToggle(R.string.walk_invert, R.string.walk_invert_sub, settings::isWalkInvertLook, u)
    if (noGyroscope) {
        // The same setting, but such a phone feels only a tilt: see TiltLook.
        if (settingToggle(R.string.walk_tilt, R.string.walk_tilt_sub, settings::isWalkGyroAim, u)) {
            SettingSlider(
                R.string.walk_gyro_speed, R.string.walk_tilt_speed_sub, settings.walkGyroSpeed, 0.3f..3f, u, { "×%.1f".format(it) },
            ) { settings.walkGyroSpeed = it }
        }
    } else if (settingToggle(R.string.walk_gyro, R.string.walk_gyro_sub, settings::isWalkGyroAim, u)) {
        SettingSlider(
            R.string.walk_gyro_speed, R.string.walk_gyro_speed_sub, settings.walkGyroSpeed, 0.3f..3f, u, { "×%.1f".format(it) },
        ) { settings.walkGyroSpeed = it }
        SettingSlider(
            R.string.walk_gyro_smoothing, R.string.walk_gyro_smoothing_sub, settings.walkGyroSmoothing, 0f..0.85f, u, { percent(it * 100) },
        ) { settings.walkGyroSmoothing = it }
    }
    SectionTitle(stringResource(R.string.walk_keys_title), u)
    settingToggle(R.string.walk_show_interact, R.string.walk_show_interact_sub, settings::walkShowInteract, u)
    settingToggle(R.string.walk_show_view, R.string.walk_show_view_sub, settings::walkShowView, u)
}
