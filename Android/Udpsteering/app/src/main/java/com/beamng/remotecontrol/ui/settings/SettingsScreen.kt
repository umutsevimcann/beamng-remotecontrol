package com.beamng.remotecontrol.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.input.hasOnlyAccelerometer
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.PageTab
import com.beamng.remotecontrol.ui.PagesScreen
import com.beamng.remotecontrol.ui.SectionTitle
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.dash.DashPreview
import com.beamng.remotecontrol.ui.dash.sampleDashState
import kotlin.math.roundToInt

enum class SettingsSection { DRIVING, DASHBOARD, FEEDBACK, MOD, WALK, GENERAL, NEWS }

/** A page behind a row of its [section]. */
enum class SettingsPage(val section: SettingsSection, @StringRes val title: Int) {
    CONTROL(SettingsSection.DRIVING, R.string.settings_control_type),
    WHEEL(SettingsSection.DRIVING, R.string.settings_wheel_style),
    PEDALS(SettingsSection.DRIVING, R.string.settings_pedals_shift),
    PEDAL_PHONE(SettingsSection.DRIVING, R.string.settings_pedal_phone),
    LAYOUT(SettingsSection.DRIVING, R.string.settings_layout_heading),
    KEYS_DRIVE(SettingsSection.MOD, R.string.keys_drive),
    KEYS_VEHICLE(SettingsSection.MOD, R.string.mod_vehicle_title),
    KEYS_GAME(SettingsSection.MOD, R.string.mod_game_title),
    MOD_INFO(SettingsSection.MOD, R.string.mod_status_title),
    WALK_MOVE(SettingsSection.WALK, R.string.walk_move_heading),
    WALK_LOOK(SettingsSection.WALK, R.string.walk_look_heading),
    LANGUAGE(SettingsSection.GENERAL, R.string.settings_language),
    THEME(SettingsSection.GENERAL, R.string.settings_theme),
    BACKUP(SettingsSection.GENERAL, R.string.backup_title),
}

/**
 * The settings, laid out like the game's options: sections on the left, the open one on
 * the right. A section is short: what takes room lies on a [SettingsPage] behind one of its
 * rows. Every change is written at once; there is no Save.
 */
@Composable
fun SettingsScreen(
    settings: SettingsManager, onBack: () -> Unit, onSetupGuide: () -> Unit,
    initialSection: SettingsSection = SettingsSection.DRIVING, onBackup: () -> Unit = {}, onRestore: () -> Unit = {},
    /** Opens the arranging screen. [visit] goes up on the way back: that screen changes settings shown here. */
    onArrange: () -> Unit = {}, visit: Int = 0, initialPage: SettingsPage? = null,
) {
    val context = LocalContext.current
    // Before the wizards, which take its place: afterwards the same page is open again.
    var section by rememberSaveable { mutableStateOf(initialPage?.section ?: initialSection) }
    var page by rememberSaveable { mutableStateOf(initialPage) }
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
    var choosingMountKeys by rememberSaveable { mutableStateOf(false) }
    if (choosingMountKeys) {
        MountKeysScreen(settings) { choosingMountKeys = false }
        return
    }
    val tabs = listOf(
        PageTab(SettingsSection.DRIVING, GameIcon.WHEEL, stringResource(R.string.settings_sec_driving)),
        PageTab(SettingsSection.DASHBOARD, GameIcon.GAUGE, stringResource(R.string.settings_sec_dashboard)),
        PageTab(SettingsSection.MOD, GameIcon.KEYS, stringResource(R.string.settings_sec_keys)),
        PageTab(SettingsSection.FEEDBACK, GameIcon.VIBRATE, stringResource(R.string.settings_haptics)),
        PageTab(SettingsSection.WALK, GameIcon.WALK, stringResource(R.string.settings_sec_walk)),
        PageTab(SettingsSection.GENERAL, GameIcon.GENERAL, stringResource(R.string.settings_sec_general)),
        PageTab(SettingsSection.NEWS, GameIcon.NEWS, stringResource(R.string.settings_sec_news)),
    )
    val opened = page
    val back = { if (page != null) page = null else onBack() }
    BackHandler(enabled = opened != null, onBack = back)
    val openPage = { it: SettingsPage -> page = it }
    PagesScreen(
        stringResource(opened?.title ?: R.string.settings_heading), back, tabs, section,
        onOpen = {
            section = it
            page = null
        },
        place = section to opened,
    ) { u ->
        key(visit) {
            when (opened) {
                null -> when (section) {
                    SettingsSection.DRIVING -> DrivingSection(settings, u, noGyroscope, openPage) { learning = true }
                    SettingsSection.DASHBOARD -> DashboardSection(settings, u)
                    SettingsSection.FEEDBACK -> FeedbackSection(settings, u)
                    SettingsSection.MOD -> KeysSection(settings, u, openPage, onArrange)
                    SettingsSection.WALK -> WalkSection(settings, u, openPage)
                    SettingsSection.GENERAL -> GeneralSection(settings, u, openPage, onSetupGuide, onReset = onBack)
                    SettingsSection.NEWS -> NewsSection(settings, u)
                }
                SettingsPage.CONTROL -> ControlPage(settings, u, noGyroscope, { learning = true }, onMountKeys = { choosingMountKeys = true })
                SettingsPage.WHEEL -> WheelPage(settings, u)
                SettingsPage.PEDALS -> PedalsPage(settings, u)
                SettingsPage.PEDAL_PHONE -> PedalPhoneControls(settings, u) { teachingBoard = true }
                SettingsPage.LAYOUT -> LayoutPage(settings, u, onArrange)
                SettingsPage.KEYS_DRIVE -> DriveKeysPage(settings, u)
                SettingsPage.KEYS_VEHICLE -> VehicleKeysPage(settings, u)
                SettingsPage.KEYS_GAME -> GameKeysPage(settings, u)
                SettingsPage.MOD_INFO -> ModPage(settings, u)
                SettingsPage.WALK_MOVE -> WalkMovePage(settings, u)
                SettingsPage.WALK_LOOK -> WalkLookPage(settings, u, noGyroscope)
                SettingsPage.LANGUAGE -> LanguagePage(u)
                SettingsPage.THEME -> ThemePage(settings, u)
                SettingsPage.BACKUP -> BackupPage(u, onBackup, onRestore)
            }
        }
    }
}

@Composable
internal fun percent(value: Float): String = stringResource(R.string.percent_value, value.roundToInt())

@Composable
internal fun DashboardSection(settings: SettingsManager, u: Dp) {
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
    ToggleGrid(
        listOf(
            Toggle(R.string.settings_perf_timer, R.string.settings_perf_timer_sub, settings::isPerfTimerEnabled),
            Toggle(R.string.settings_gforce, R.string.settings_gforce_sub, settings::showGForce),
        ), u,
    )
    // The two others belong to the directions and mean nothing without them.
    if (settingToggle(R.string.nav_show, R.string.nav_show_sub, settings::isRouteShown, u)) {
        ToggleGrid(
            listOf(
                Toggle(R.string.nav_buzz, R.string.nav_buzz_sub, settings::isRouteBuzz),
                Toggle(R.string.nav_wrong, R.string.nav_wrong_sub, settings::isRouteWrongWay),
            ), u,
        )
        if (settingToggle(R.string.nav_voice, R.string.nav_voice_sub, settings::isRouteSpoken, u)) VoiceCheck(metric, u)
    }
    if (settingToggle(R.string.laps_show, R.string.laps_show_sub, settings::isLapsShown, u)) {
        settingToggle(R.string.laps_buzz, R.string.laps_buzz_sub, settings::isLapBuzz, u)
    }
    settingToggle(R.string.brakes_show, R.string.brakes_show_sub, settings::isBrakeHeatShown, u)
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
        ToggleGrid(
            listOf(
                Toggle(R.string.haptic_gear, R.string.haptic_gear_sub, settings::hapticGear),
                Toggle(R.string.haptic_impact, R.string.haptic_impact_sub, settings::hapticImpact),
                Toggle(R.string.haptic_landing, R.string.haptic_landing_sub, settings::hapticLanding),
                Toggle(R.string.haptic_abs, R.string.haptic_abs_sub, settings::hapticAbs),
                Toggle(R.string.haptic_traction, R.string.haptic_traction_sub, settings::hapticTraction),
                Toggle(R.string.haptic_redline, R.string.haptic_redline_sub, settings::hapticRedline),
            ), u,
        )
    }
}
