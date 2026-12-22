package com.beamng.remotecontrol.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.BodyText
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.NumberedStep
import com.beamng.remotecontrol.ui.PointList
import com.beamng.remotecontrol.ui.SectionTitle
import com.beamng.remotecontrol.ui.rowCard
import com.beamng.remotecontrol.ui.theme.Graphite

/** What the mod adds, for this page and the setup guide. */
internal val MOD_FEATURES = listOf(
    R.string.mod_what_1, R.string.mod_what_2, R.string.mod_what_3, R.string.mod_what_4, R.string.mod_what_6, R.string.mod_what_5,
    R.string.mod_what_7, R.string.mod_what_8, R.string.mod_what_9, R.string.mod_what_10, R.string.mod_what_11, R.string.mod_what_12,
    R.string.mod_what_13, R.string.mod_what_14,
)
internal val MOD_INSTALL_STEPS = listOf(R.string.mod_install_1, R.string.mod_install_2, R.string.mod_install_3)

/**
 * The optional RemoteControlPro game mod: whether we have ever met it, which of its keys
 * the drive screen shows (a switch for each), what it adds and how to install it.
 */
@Composable
internal fun ModSection(settings: SettingsManager, u: Dp) {
    val modVersion = settings.lastModVersion
    if (modVersion.isNotEmpty()) {
        val seen = stringResource(R.string.mod_status_seen, settings.lastPcName.ifEmpty { "PC" }, modVersion)
        NoteCard(stringResource(R.string.mod_status_title), seen, Graphite.Green, u)
    } else {
        NoteCard(stringResource(R.string.mod_status_title), stringResource(R.string.mod_status_never), Graphite.Soft, u)
    }

    SectionTitle(stringResource(R.string.mod_keys_title), u)
    settingToggle(R.string.mod_show_shift, R.string.mod_show_shift_sub, settings::modShowShift, u)
    settingToggle(R.string.mod_show_lights, R.string.mod_show_lights_sub, settings::modShowLights, u)
    // Each key's own choice sits right under its switch.
    if (settingToggle(R.string.mod_show_handbrake, R.string.mod_show_handbrake_sub, settings::modShowHandbrake, u)) {
        SettingOptions(
            R.string.settings_handbrake_style, R.string.settings_handbrake_style_sub,
            listOf(R.string.settings_handbrake_latch, R.string.settings_handbrake_hold), if (settings.isHandbrakeHold) 1 else 0, u,
        ) { settings.isHandbrakeHold = it == 1 }
    }
    settingToggle(R.string.mod_show_clutch, R.string.mod_show_clutch_sub, settings::modShowClutch, u)
    if (settingToggle(R.string.mod_show_horn, R.string.mod_show_horn_sub, settings::modShowHorn, u)) {
        SettingOptions(
            R.string.settings_horn_place, R.string.settings_horn_place_sub,
            listOf(R.string.settings_horn_key, R.string.settings_horn_hub, R.string.settings_horn_both), settings.hornPlace, u,
        ) { settings.hornPlace = it }
    }

    SectionTitle(stringResource(R.string.mod_vehicle_title), u)
    BodyText(stringResource(R.string.mod_vehicle_note), u, Modifier.padding(horizontal = u), soft = true)
    settingToggle(R.string.mod_show_drive_mode, R.string.mod_show_drive_mode_sub, settings::modShowDriveMode, u)
    settingToggle(R.string.mod_show_4wd, R.string.mod_show_4wd_sub, settings::modShow4wd, u)
    settingToggle(R.string.mod_show_low_range, R.string.mod_show_low_range_sub, settings::modShowLowRange, u)
    settingToggle(R.string.mod_show_diff_lock, R.string.mod_show_diff_lock_sub, settings::modShowDiffLock, u)
    settingToggle(R.string.mod_show_nitrous, R.string.mod_show_nitrous_sub, settings::modShowNitrous, u)
    settingToggle(R.string.mod_show_doors, R.string.mod_show_doors_sub, settings::modShowDoors, u)
    SectionTitle(stringResource(R.string.mod_game_title), u)
    BodyText(stringResource(R.string.mod_game_note), u, Modifier.padding(horizontal = u), soft = true)
    settingToggle(R.string.mod_show_camera, R.string.mod_show_camera_sub, settings::modShowCamera, u)
    settingToggle(R.string.mod_show_gearbox, R.string.mod_show_gearbox_sub, settings::modShowGearbox, u)
    settingToggle(R.string.mod_show_reset, R.string.mod_show_reset_sub, settings::modShowReset, u)
    settingToggle(R.string.mod_show_pause, R.string.mod_show_pause_sub, settings::modShowPause, u)
    settingToggle(R.string.mod_show_map, R.string.mod_show_map_sub, settings::modShowMap, u)
    settingToggle(R.string.mod_show_walk, R.string.mod_show_walk_sub, settings::modShowWalk, u)
    settingToggle(R.string.mod_show_interact, R.string.mod_show_interact_sub, settings::modShowInteract, u)
    settingToggle(R.string.mod_show_menu, R.string.mod_show_menu_sub, settings::modShowMenu, u)
    settingToggle(R.string.mod_show_slow_mo, R.string.mod_show_slow_mo_sub, settings::modShowSlowMo, u)
    settingToggle(R.string.mod_show_cruise, R.string.mod_show_cruise_sub, settings::modShowCruise, u)
    SectionTitle(stringResource(R.string.mod_key_order_title), u)
    KeyOrder(settings, u)

    // Not a key: dragging the gauges turns the camera.
    SectionTitle(stringResource(R.string.mod_look_heading), u)
    settingToggle(R.string.mod_look_drag, R.string.mod_look_drag_sub, settings::isLookDrag, u)

    // What the mod is and how to get it: reference, so it sits below the switches.
    SectionTitle(stringResource(R.string.mod_what_title), u)
    Box(Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 2)) { PointList(MOD_FEATURES, u) }
    SectionTitle(stringResource(R.string.mod_install_title), u)
    MOD_INSTALL_STEPS.forEachIndexed { i, step -> NumberedStep(i + 1, stringResource(step), u) }
    BodyText(stringResource(R.string.mod_install_note), u, Modifier.padding(horizontal = u), soft = true)
}

/** The player's own order of the game keys: the first ones stay on the first page of the key row. */
@Composable
private fun KeyOrder(settings: SettingsManager, u: Dp) {
    var order by remember { mutableStateOf(settings.gameKeyOrder) }
    fun save(next: List<String>) {
        order = next
        settings.gameKeyOrder = next
    }
    fun move(from: Int, to: Int) = save(order.toMutableList().apply { add(to, removeAt(from)) })

    BodyText(stringResource(R.string.mod_key_order_sub), u, Modifier.padding(horizontal = u), soft = true)
    order.forEachIndexed { i, id ->
        val name = stringResource(gameKeyName(id))
        Row(Modifier.fillMaxWidth().rowCard(u).padding(start = u * 2.6f, end = u), verticalAlignment = Alignment.CenterVertically) {
            FitText("${i + 1}", u * 4.6f, Graphite.Orange, Modifier.width(u * 6), maxLines = 1, heading = true)
            BodyText(name, u, Modifier.weight(1f), weight = FontWeight.Bold)
            MoveKey(GameIcon.UP, "$name ▲", i > 0, u) { move(i, i - 1) }
            MoveKey(GameIcon.DOWN, "$name ▼", i < order.lastIndex, u) { move(i, i + 1) }
        }
    }
    GameButton(stringResource(R.string.mod_key_order_reset), u, Modifier.fillMaxWidth(), ButtonLook.SECOND) { save(SettingsManager.DEFAULT_GAME_KEY_ORDER) }
}

@Composable
private fun MoveKey(icon: GameIcon, label: String, active: Boolean, u: Dp, onClick: () -> Unit) = Box(
    Modifier.size(u * 12).clip(CircleShape).clickable(enabled = active, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { GameIcon(icon, if (active) Graphite.Text else Graphite.Off, u * 6.4f) }

@StringRes
private fun gameKeyName(id: String): Int = when (id) {
    SettingsManager.GAME_KEY_CAMERA -> R.string.mod_show_camera
    SettingsManager.GAME_KEY_GEARBOX -> R.string.mod_show_gearbox
    SettingsManager.GAME_KEY_RESET -> R.string.mod_show_reset
    SettingsManager.GAME_KEY_PAUSE -> R.string.mod_show_pause
    SettingsManager.GAME_KEY_SLOW_MO -> R.string.mod_show_slow_mo
    SettingsManager.GAME_KEY_CRUISE -> R.string.mod_show_cruise
    SettingsManager.GAME_KEY_MAP -> R.string.mod_show_map
    SettingsManager.GAME_KEY_WALK -> R.string.mod_show_walk
    SettingsManager.GAME_KEY_INTERACT -> R.string.mod_show_interact
    else -> R.string.mod_show_menu
}

/** A card with a title, one line that matters in [ink], and more in the usual ink. */
@Composable
internal fun NoteCard(title: String, line: String, ink: Color, u: Dp, more: String? = null) =
    Column(Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 2)) {
        BodyText(title, u, weight = FontWeight.Bold)
        BodyText(line, u, soft = true, color = ink)
        if (more != null) BodyText(more, u, soft = true)
    }
