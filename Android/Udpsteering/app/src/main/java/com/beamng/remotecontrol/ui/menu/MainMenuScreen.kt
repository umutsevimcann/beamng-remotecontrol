package com.beamng.remotecontrol.ui.menu

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.beamng.remotecontrol.network.UdpDiscovery.SweepPhase
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.ControlPicture
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.GameScreen
import com.beamng.remotecontrol.ui.GameTile
import com.beamng.remotecontrol.ui.OnPhoto
import com.beamng.remotecontrol.ui.ScreenTitle
import com.beamng.remotecontrol.ui.TilePhoto
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.dash.DashPreview
import com.beamng.remotecontrol.ui.dash.sampleDashState
import com.beamng.remotecontrol.ui.drive.Slant
import com.beamng.remotecontrol.ui.PartImage
import com.beamng.remotecontrol.ui.drive.PedalPlate
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.photoShadow
import com.beamng.remotecontrol.ui.theme.Graphite

/** A search in progress, shown on the computer's tile. [progress] is 0..1 of the current pass. */
data class SearchUi(val phase: SweepPhase, val progress: Float)

/** A newer version to announce, and the one on this phone. */
data class UpdateUi(val version: String, val installed: String)

/**
 * The main menu, laid out like the game's: three large tiles (the computer, the gauges, the
 * controls), small ones below, plain buttons in the corner. [savedPcIp] null = first run.
 * [usbCable] = a computer is on the USB cable: offer to connect over it.
 */
@Composable
fun MainMenuScreen(
    savedPcIp: String?,
    savedPcName: String?,
    layout: DashLayout,
    controlType: Int,
    wheel: WheelStyle,
    search: SearchUi?,
    usbCable: Boolean,
    onConnect: () -> Unit,
    onConnectUsb: () -> Unit,
    onNewPc: () -> Unit,
    onCancel: () -> Unit,
    onScanQr: () -> Unit,
    onEnterCode: () -> Unit,
    onDashboard: () -> Unit,
    onControls: () -> Unit,
    onSetupGuide: () -> Unit,
    onSettings: () -> Unit,
    update: UpdateUi? = null,
    onDownload: () -> Unit = {},
    onHideUpdate: () -> Unit = {},
    /** Not off = this phone is the pedals, and what steers is another one. */
    pedalPhone: Int = SettingsManager.PEDAL_PHONE_OFF,
    pedals: PedalStyle = PedalStyle.SPORT,
) = GameScreen(quiet = false) { u ->
    val gap = Arrangement.spacedBy(u * 2.2f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ScreenTitle("BeamNG Remote", u)
        // During a search the way out to the browser would only end it.
        if (update != null && search == null) UpdateNotice(update, u, onDownload, onHideUpdate)
    }
    Spacer(Modifier.height(u * 2.6f))
    Row(Modifier.fillMaxWidth().weight(1.72f), horizontalArrangement = gap) {
        ComputerTile(savedPcIp, savedPcName, search, usbCable, onConnect, onConnectUsb, onCancel, u, Modifier.weight(4.4f).fillMaxHeight())
        if (search?.phase == SweepPhase.FULL_SEARCH) {
            // The long search is the moment these steps matter: it only ends if they are done.
            StepsTile(u, Modifier.weight(6f).fillMaxHeight())
        } else {
            PictureTile(stringResource(R.string.settings_sec_dashboard), stringResource(layout.nameRes), u, onDashboard) {
                DashPreview(layout, remember { sampleDashState() }, u * 1.2f, u * 1.4f, Modifier.matchParentSize().background(Graphite.Inset))
            }
            val steering = when (controlType) {
                SettingsManager.CONTROL_BUTTONS -> R.string.control_buttons
                SettingsManager.CONTROL_SLIDER -> R.string.control_slider
                else -> R.string.control_gyro
            }
            if (pedalPhone != SettingsManager.PEDAL_PHONE_OFF) PictureTile(
                stringResource(R.string.settings_pedals_heading),
                stringResource(if (pedalPhone == SettingsManager.PEDAL_PHONE_HAND) R.string.pedal_phone_hand else R.string.pedal_phone_foot), u, onControls,
            ) {
                Row(Modifier.fillMaxHeight().padding(u * 3).align(Alignment.Center), Arrangement.spacedBy(u * 3), Alignment.Bottom) {
                    for ((plate, tall) in listOf(PedalPlate.BRAKE to 0.62f, PedalPlate.GAS to 1f)) {
                        PartImage(pedals.picture(plate), Modifier.fillMaxHeight(tall).aspectRatio(1f / plate.aspect))
                    }
                }
            } else PictureTile(stringResource(R.string.menu_control), stringResource(steering), u, onControls) {
                ControlPicture(controlType, wheel, Graphite.Text, Modifier.padding(u * 1.6f).fillMaxHeight().aspectRatio(1f).align(Alignment.Center))
            }
        }
    }
    Spacer(Modifier.height(u * 2.2f))
    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = gap) {
        if (search == null) {
            SmallTile(R.drawable.photo_scan, GameIcon.QR, stringResource(R.string.menu_qr), u, onScanQr)
            SmallTile(R.drawable.photo_code, GameIcon.CODE, stringResource(R.string.menu_code), u, onEnterCode)
            if (savedPcIp != null) SmallTile(R.drawable.photo_search, GameIcon.COMPUTER, stringResource(R.string.menu_new_pc), u, onNewPc)
        } else {
            Spacer(Modifier.weight(3f)) // other ways to connect would only disturb the search
        }
        Column(Modifier.weight(1.35f).fillMaxHeight(), verticalArrangement = gap) {
            GameButton(stringResource(R.string.guide_title), u, Modifier.fillMaxWidth().weight(1f), icon = GameIcon.GUIDE, onClick = onSetupGuide)
            GameButton(stringResource(R.string.settings_heading), u, Modifier.fillMaxWidth().weight(1f), icon = GameIcon.SETTINGS, onClick = onSettings)
        }
    }
}

/** One line in the empty corner beside the title; the cross hides this version for good. */
@Composable
private fun UpdateNotice(update: UpdateUi, u: Dp, onDownload: () -> Unit, onHide: () -> Unit) = Row(
    Modifier.width(u * 88).height(u * 11.5f).clip(RoundedCornerShape(u * 1.1f)).background(Graphite.Glass).padding(start = u * 2.4f),
    verticalAlignment = Alignment.CenterVertically,
) {
    Slant(Graphite.Blue, Modifier.width(u * 1.9f).height(u * 5.4f))
    Column(Modifier.weight(1f).padding(start = u * 2.6f, end = u * 2)) {
        FitText(stringResource(R.string.update_ready), u * 4.1f, Graphite.Text, maxLines = 1)
        FitText(
            stringResource(R.string.update_versions, update.version, update.installed), u * 3.2f, Graphite.Soft,
            maxLines = 1, weight = FontWeight.SemiBold,
        )
    }
    GameButton(stringResource(R.string.update_download), u, Modifier.width(u * 28).height(u * 8.6f), ButtonLook.MAIN, onClick = onDownload)
    val hide = stringResource(R.string.update_hide)
    Box(
        Modifier.width(u * 10).fillMaxHeight().clickable(role = Role.Button, onClick = onHide).semantics { contentDescription = hide },
        contentAlignment = Alignment.Center,
    ) { GameIcon(GameIcon.CLOSE, Graphite.Soft, u * 5.6f) }
}

@Composable
private fun ComputerTile(
    savedPcIp: String?, savedPcName: String?, search: SearchUi?, usbCable: Boolean,
    onConnect: () -> Unit, onConnectUsb: () -> Unit, onCancel: () -> Unit, u: Dp, modifier: Modifier,
) = GameTile(u, modifier) {
    TilePhoto(R.drawable.photo_sunset, 0.9f)
    val shadow = photoShadow(u)
    Column(Modifier.fillMaxSize().padding(horizontal = u * 3, vertical = u * 2.4f)) {
        FitText(
            savedPcName ?: savedPcIp ?: stringResource(R.string.menu_not_connected), u * 5.4f, OnPhoto,
            maxLines = if (usbCable) 1 else 2, heading = true, shadow = shadow,
        )
        val note = when {
            search?.phase == SweepPhase.SAVED_PC -> R.string.menu_phase_saved
            search?.phase == SweepPhase.FULL_SEARCH -> R.string.menu_phase_full
            savedPcIp == null -> R.string.menu_same_wifi
            else -> R.string.menu_saved_note
        }
        // With the cable in, both buttons need the height and Wi-Fi is beside the point.
        if (search != null || savedPcIp != null || !usbCable) {
            FitText(stringResource(note), u * 3.7f, OnPhoto, weight = FontWeight.SemiBold, shadow = shadow)
        }
        Spacer(Modifier.weight(1f))
        if (search == null) {
            GameButton(
                stringResource(if (savedPcIp == null) R.string.menu_find else R.string.menu_connect), u,
                Modifier.fillMaxWidth().height(u * (if (usbCable) 12.4f else 14f)), ButtonLook.MAIN, GameIcon.LINK, big = true, onClick = onConnect,
            )
            if (usbCable) {
                Spacer(Modifier.height(u * 1.4f))
                GameButton(
                    stringResource(R.string.menu_usb), u, Modifier.fillMaxWidth().height(u * 11.4f),
                    ButtonLook.SECOND, GameIcon.USB, onClick = onConnectUsb,
                )
            }
        } else {
            SearchBar(search.progress, u)
            Spacer(Modifier.height(u * 2))
            GameButton(stringResource(R.string.manual_cancel), u, Modifier.fillMaxWidth().height(u * 12.4f), ButtonLook.SECOND, onClick = onCancel)
        }
    }
}

@Composable
private fun SearchBar(progress: Float, u: Dp) {
    val shape = RoundedCornerShape(50)
    Box(Modifier.fillMaxWidth().height(u * 2).clip(shape).background(Color(0xB30F0F0F))) {
        val done = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth(done).fillMaxHeight().background(Color(0xFFFF6600), shape))
    }
}

@Composable
private fun StepsTile(u: Dp, modifier: Modifier) = GameTile(u, modifier) {
    Column(Modifier.fillMaxSize().padding(horizontal = u * 3.4f, vertical = u * 2.8f), verticalArrangement = Arrangement.SpaceEvenly) {
        FitText(stringResource(R.string.menu_steps_title), u * 5.4f, OnPhoto, maxLines = 1, heading = true)
        val steps = listOf(R.string.connect_step_1, R.string.connect_step_2, R.string.menu_same_wifi)
        steps.forEachIndexed { i, step ->
            Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically) {
                FitText("${i + 1}", u * 6, Color(0xFFFF6600), Modifier.width(u * 6.5f), maxLines = 1, heading = true)
                FitText(stringResource(step), u * 4.1f, OnPhoto, Modifier.weight(1f), weight = FontWeight.SemiBold)
            }
        }
    }
}

/** A large tile that shows a choice as a picture, with its kind and name beneath. */
@Composable
private fun RowScope.PictureTile(kind: String, name: String, u: Dp, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) =
    GameTile(u, Modifier.weight(3f).fillMaxHeight(), onClick) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f).padding(start = u * 1.2f, top = u * 1.2f, end = u * 1.2f).clip(RoundedCornerShape(u * 1.4f)).background(Graphite.Inset), content = picture)
            Column(Modifier.fillMaxWidth().padding(horizontal = u * 2.6f, vertical = u * 1.4f)) {
                FitText(kind, u * 3.7f, Color(0xFFDFE4EE), maxLines = 1, weight = FontWeight.SemiBold)
                FitText(name, u * 5.2f, OnPhoto, maxLines = 1, heading = true)
            }
        }
    }

@Composable
private fun RowScope.SmallTile(@DrawableRes photo: Int, icon: GameIcon, label: String, u: Dp, onClick: () -> Unit) =
    GameTile(u, Modifier.weight(1f).fillMaxHeight(), onClick) {
        TilePhoto(photo, 0.6f)
        Column(Modifier.fillMaxSize().padding(horizontal = u * 2.6f, vertical = u * 1.8f), verticalArrangement = Arrangement.Bottom) {
            GameIcon(icon, Color(0xD9FFFFFF), u * 7.4f)
            Spacer(Modifier.height(u * 0.6f))
            FitText(label, u * 4.5f, OnPhoto, heading = true, shadow = photoShadow(u))
        }
    }
