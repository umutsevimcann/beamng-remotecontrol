package com.beamng.remotecontrol.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.SectionTitle
import com.beamng.remotecontrol.ui.theme.Graphite

/** On foot (mod 2.3+): the walking screen that replaces the drive screen when you get out. */
@Composable
internal fun WalkSection(settings: SettingsManager, u: Dp, onOpen: (SettingsPage) -> Unit) {
    // Said first and plainly: none of this exists without the mod.
    NoteCard(stringResource(R.string.walk_title), stringResource(R.string.walk_mod_note), Graphite.Orange, u, stringResource(R.string.walk_note))
    val stick = stringResource(if (settings.isWalkStickRight) R.string.walk_stick_right else R.string.walk_stick_left)
    PageRow(stringResource(SettingsPage.WALK_MOVE.title), "${stringResource(R.string.walk_stick)}: $stick", GameIcon.WALK, u) { onOpen(SettingsPage.WALK_MOVE) }
    val speed = "×%.1f".format(settings.walkLookSpeed)
    PageRow(stringResource(SettingsPage.WALK_LOOK.title), "${stringResource(R.string.walk_look)}: $speed", GameIcon.LOOK, u) { onOpen(SettingsPage.WALK_LOOK) }
    SectionTitle(stringResource(R.string.walk_keys_title), u)
    ToggleGrid(
        listOf(
            Toggle(R.string.walk_show_interact, R.string.walk_show_interact_sub, settings::walkShowInteract),
            Toggle(R.string.walk_show_view, R.string.walk_show_view_sub, settings::walkShowView),
        ), u,
    )
}

@Composable
internal fun WalkMovePage(settings: SettingsManager, u: Dp) {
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
}

@Composable
internal fun WalkLookPage(settings: SettingsManager, u: Dp, noGyroscope: Boolean) {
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
}
