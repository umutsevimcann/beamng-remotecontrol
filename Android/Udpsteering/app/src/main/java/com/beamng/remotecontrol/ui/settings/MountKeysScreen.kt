package com.beamng.remotecontrol.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.settings.MountKey
import com.beamng.remotecontrol.settings.MountKeys
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.Chosen
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameScreen
import com.beamng.remotecontrol.ui.ScreenTitle
import com.beamng.remotecontrol.ui.drive.SixPlaces
import com.beamng.remotecontrol.ui.drive.drawGlyph
import com.beamng.remotecontrol.ui.drive.drawPlusMinus
import com.beamng.remotecontrol.ui.drive.glyphOf
import com.beamng.remotecontrol.ui.theme.Graphite

private val PLACE_NAMES = listOf(
    R.string.mount_top_left, R.string.mount_middle_left, R.string.mount_bottom_left,
    R.string.mount_top_right, R.string.mount_middle_right, R.string.mount_bottom_right,
)

@StringRes
internal fun nameOf(key: MountKey?): Int = when (key) {
    null -> R.string.mount_empty
    MountKey.HORN -> R.string.mod_key_horn
    MountKey.HANDBRAKE -> R.string.mod_key_handbrake
    MountKey.SHIFT_UP -> R.string.key_shift_up
    MountKey.SHIFT_DOWN -> R.string.key_shift_down
    MountKey.HEADLIGHTS -> R.string.key_headlights
    MountKey.FOG -> R.string.mod_key_fog
    MountKey.SIGNAL_LEFT -> R.string.key_signal_left
    MountKey.SIGNAL_RIGHT -> R.string.key_signal_right
    MountKey.HAZARD -> R.string.key_hazard
    MountKey.CAMERA -> R.string.mod_key_camera
    MountKey.RECOVER -> R.string.mod_key_recover
    MountKey.RESET -> R.string.mod_key_reset
    MountKey.CLUTCH -> R.string.drive_clutch
    MountKey.GEARBOX -> R.string.mod_show_gearbox
    MountKey.ESC -> R.string.mod_show_drive_mode
    MountKey.FOUR_WD -> R.string.mod_show_4wd
    MountKey.LOW_RANGE -> R.string.mod_show_low_range
    MountKey.DIFF_LOCK -> R.string.mod_show_diff_lock
    MountKey.NITROUS -> R.string.mod_show_nitrous
    MountKey.DOORS -> R.string.mod_key_doors
    MountKey.CRUISE -> R.string.mod_show_cruise
    MountKey.SLOW_MO -> R.string.mod_show_slow_mo
    MountKey.PAUSE -> R.string.mod_key_pause
    MountKey.MENU -> R.string.mod_key_menu
    MountKey.MAP -> R.string.mod_key_map
    MountKey.WALK -> R.string.mod_show_walk
    MountKey.INTERACT -> R.string.mod_show_interact
}

/** The empty place comes after the keys most players want, where it is seen without scrolling. */
private val OFFERED: List<MountKey?> = MountKey.entries.take(11) + null + MountKey.entries.drop(11)

@Composable
private fun MountMark(key: MountKey?, tint: Color, size: Dp) = Canvas(Modifier.size(size)) {
    val drive = key?.drive
    when {
        key == null -> drawCircle(
            tint, this.size.width * 0.4f, style = Stroke(this.size.width * 0.085f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(this.size.width * 0.16f, this.size.width * 0.12f))),
        )
        drive == null -> drawPlusMinus(key == MountKey.SHIFT_UP, tint)
        else -> drawGlyph(glyphOf(drive), tint)
    }
}

/** Which key stands where on the screen of a phone that is fixed to a wheel: a place on the left, a key on the right. */
@Composable
internal fun MountKeysScreen(settings: SettingsManager, initialPlace: Int = MountKeys.LEFT_MIDDLE, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var keys by remember { mutableStateOf(settings.mountKeys) }
    var place by rememberSaveable { mutableIntStateOf(initialPlace) }
    GameScreen(quiet = true) { u ->
        ScreenTitle(stringResource(R.string.mount_keys), u, onBack)
        Spacer(Modifier.height(u * 2.6f))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val card = minOf(u * 78, maxWidth * 0.38f)
            val columns = ((maxWidth - card) / (u * 27)).toInt().coerceIn(2, 4)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(u * 2.4f)) {
                Column(
                    Modifier.width(card).fillMaxHeight().clip(RoundedCornerShape(u * 1.6f)).background(Graphite.Inset).padding(u * 2.4f),
                    Arrangement.SpaceEvenly, Alignment.CenterHorizontally,
                ) {
                    FitText(stringResource(R.string.mount_keys_hint), u * 4.2f, Graphite.Text, maxLines = 2, align = TextAlign.Center)
                    SmallPhone(keys, place, card - u * 4.8f) { place = it }
                    FitText(
                        stringResource(R.string.mount_place, stringResource(PLACE_NAMES[place]), stringResource(nameOf(keys[place]))),
                        u * 5, Graphite.Text, maxLines = 2, align = TextAlign.Center,
                    )
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(u * 1.4f)).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(u * 1.7f),
                ) {
                    for (row in OFFERED.chunked(columns)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.9f)) {
                        for (key in row) KeyChoice(key, keys[place] == key, u, Modifier.weight(1f)) {
                            keys = MountKeys.put(keys, place, key)
                            settings.mountKeys = keys
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyChoice(key: MountKey?, on: Boolean, u: Dp, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (on) Color.White else Graphite.Text
    Column(
        modifier.height(u * 23.3f).clip(RoundedCornerShape(u * 1.4f)).background(if (on) Chosen else Graphite.Row)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.padding(horizontal = u * 1.2f, vertical = u * 1.4f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MountMark(key, if (key == null && !on) Graphite.Muted else ink, u * 10) }
        Box(Modifier.height(u * 8), contentAlignment = Alignment.Center) {
            FitText(stringResource(nameOf(key)), u * 3.7f, ink, maxLines = 2, weight = FontWeight.Bold, align = TextAlign.Center)
        }
    }
}

/** The mounted screen in small, 1600 to 720, always with its left on the left. */
@Composable
private fun SmallPhone(keys: List<MountKey?>, place: Int, width: Dp, onPlace: (Int) -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val u = width / 222
        val frame = RoundedCornerShape(u * 11)
        Box(Modifier.size(width, u * 100).clip(frame).background(Graphite.Bg1).border(u * 1.1f, Graphite.Off, frame), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(u * 86)) { drawCircle(Graphite.Track, size.width / 2 - size.width * 0.021f, Offset(size.width / 2, size.height / 2), style = Stroke(size.width * 0.042f)) }
            keys.forEachIndexed { i, key ->
                val on = i == place
                val (x, y) = SixPlaces.at[i]
                val name = stringResource(R.string.mount_place, stringResource(PLACE_NAMES[i]), stringResource(nameOf(key)))
                Box(
                    Modifier.offset(u * x, u * y).size(u * 28).clip(CircleShape).background(if (on) Color(0xFFFFB27D) else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onPlace(i) }.semantics { selected = on; contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(u * 24.4f).clip(CircleShape).background(if (on) Chosen else Graphite.Track), contentAlignment = Alignment.Center) {
                        MountMark(key, if (on) Color.White else if (key == null) Graphite.Muted else Graphite.Text, u * 14.2f)
                    }
                }
            }
        }
    }
