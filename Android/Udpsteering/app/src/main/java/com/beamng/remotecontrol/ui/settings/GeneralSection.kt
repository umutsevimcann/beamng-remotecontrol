package com.beamng.remotecontrol.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.network.UpdateCheck
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.AppLanguage
import com.beamng.remotecontrol.ui.BodyText
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.Chosen
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.SectionTitle
import com.beamng.remotecontrol.ui.rowCard
import com.beamng.remotecontrol.ui.theme.DarkPalette
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.LightPalette
import com.beamng.remotecontrol.ui.theme.Palette
import com.beamng.remotecontrol.ui.theme.ThemeMode
import com.beamng.remotecontrol.ui.theme.ThemeState
import com.beamng.remotecontrol.ui.theme.asSp
import com.beamng.remotecontrol.ui.theme.isArabic

private val THEMES = listOf(ThemeMode.DARK to R.string.theme_dark, ThemeMode.LIGHT to R.string.theme_light, ThemeMode.SYSTEM to R.string.theme_system)

@Composable
internal fun GeneralSection(settings: SettingsManager, u: Dp, onOpen: (SettingsPage) -> Unit, onSetupGuide: () -> Unit, onReset: () -> Unit) {
    val language = AppLanguage.current()
    PageRow(stringResource(SettingsPage.LANGUAGE.title), language.nativeName, u, { onOpen(SettingsPage.LANGUAGE) }) {
        Text(language.flag, fontSize = (u * 5.6f).asSp())
    }
    PageRow(stringResource(SettingsPage.THEME.title), stringResource(THEMES.first { it.first == ThemeState.mode }.second), u, { onOpen(SettingsPage.THEME) }) {
        ThemePicture(ThemeState.mode)
    }
    PageRow(stringResource(R.string.guide_title), stringResource(R.string.settings_guide_sub), GameIcon.GUIDE, u, onSetupGuide)
    PageRow(stringResource(SettingsPage.BACKUP.title), listed(stringResource(R.string.backup_save), stringResource(R.string.backup_load)), GameIcon.NEWS, u) {
        onOpen(SettingsPage.BACKUP)
    }
    settingToggle(R.string.settings_usb_auto, R.string.settings_usb_auto_sub, settings::isUsbAutoConnect, u)
    var asking by remember { mutableStateOf(false) }
    SettingRow(
        stringResource(R.string.reset_all), stringResource(R.string.reset_all_sub), u,
        Modifier.clip(RoundedCornerShape(u * 1.1f)).clickable(role = Role.Button) { asking = true },
    ) { GameIcon(GameIcon.FORWARD, Graphite.Red, u * 6.4f) }
    if (asking) {
        Dialog(onDismissRequest = { asking = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            ResetCard(onCancel = { asking = false }) {
                asking = false
                settings.resetAll()
                ThemeState.mode = settings.themeMode
                ThemeState.colorBlind = settings.isColorBlind
                AppLanguage.followSystem()
                // The open page still holds the old values, so it is left.
                onReset()
            }
        }
    }
    val context = LocalContext.current
    val version = remember { UpdateCheck.installed(context) }
    SettingRow("BeamNG Remote $version", stringResource(R.string.settings_about_sub), u) {}
}

@Composable
internal fun LanguagePage(u: Dp) {
    var current by remember { mutableStateOf(AppLanguage.current()) }
    for (languages in AppLanguage.entries.chunked(3)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
            for (language in languages) {
                LanguageChoice(language, language == current, u, Modifier.weight(1f)) {
                    current = language
                    AppLanguage.apply(language)
                }
            }
            // keep the last row's cards the same width as the others
            repeat(3 - languages.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
internal fun ThemePage(settings: SettingsManager, u: Dp) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.8f)) {
        for ((mode, label) in THEMES) {
            PictureChoice(stringResource(label), ThemeState.mode == mode, u, Modifier.weight(1f), shape = 2.2f, onClick = {
                ThemeState.mode = mode // repaints every screen at once
                settings.themeMode = mode
            }) { ThemePicture(mode) }
        }
    }
    settingToggle(R.string.settings_color_blind, R.string.settings_color_blind_sub, settings::isColorBlind, u) { ThemeState.colorBlind = it }
}

@Composable
internal fun BackupPage(u: Dp, onBackup: () -> Unit, onRestore: () -> Unit) {
    BodyText(stringResource(R.string.backup_sub), u, Modifier.padding(u))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
        GameButton(stringResource(R.string.backup_save), u, Modifier.weight(1f).height(u * 13), ButtonLook.SECOND, onClick = onBackup)
        GameButton(stringResource(R.string.backup_load), u, Modifier.weight(1f).height(u * 13), ButtonLook.SECOND, onClick = onRestore)
    }
}

/** The question before everything is reset, on its own so that it can be drawn without a second window. */
@Composable
internal fun ResetCard(onCancel: () -> Unit, onReset: () -> Unit) {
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
            SectionTitle(stringResource(R.string.reset_all_ask), u)
            BodyText(stringResource(R.string.reset_all_text), u)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(u * 1.4f)) {
                GameButton(stringResource(R.string.manual_cancel), u, Modifier.weight(1f).height(u * 13), ButtonLook.SECOND, onClick = onCancel)
                GameButton(stringResource(R.string.reset_all_yes), u, Modifier.weight(1f).height(u * 13), ButtonLook.DANGER, onClick = onReset)
            }
        }
    }
}

@Composable
private fun LanguageChoice(language: AppLanguage, on: Boolean, u: Dp, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier
        .height(u * 11)
        .rowCard(u)
        .background(if (on) Chosen else Color.Transparent)
        .clickable(role = Role.RadioButton, onClick = onClick)
        .semantics { selected = on }
        .padding(horizontal = u * 1.8f),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(language.flag, fontSize = (u * 4.6f).asSp())
    Spacer(Modifier.width(u * 1.6f))
    FitText(language.nativeName, u * 4, if (on) Color.White else Graphite.Text, Modifier.weight(1f), maxLines = 1)
}

/** A miniature screen in the palette it selects; System shows both, split diagonally. */
@Composable
private fun ThemePicture(mode: ThemeMode) = Canvas(Modifier.fillMaxSize()) {
    fun screen(p: Palette) {
        val round = CornerRadius(size.height * 0.05f)
        drawRect(p.bg1)
        // a panel, two lines of text and the accent: enough to read as a screen
        drawRoundRect(p.track, Offset(size.width * 0.10f, size.height * 0.20f), Size(size.width * 0.48f, size.height * 0.62f), round)
        drawRoundRect(p.text, Offset(size.width * 0.16f, size.height * 0.34f), Size(size.width * 0.26f, size.height * 0.11f), round)
        drawRoundRect(p.muted, Offset(size.width * 0.16f, size.height * 0.56f), Size(size.width * 0.36f, size.height * 0.07f), round)
        drawRoundRect(p.orange, Offset(size.width * 0.66f, size.height * 0.38f), Size(size.width * 0.24f, size.height * 0.26f), round)
    }
    when (mode) {
        ThemeMode.DARK -> screen(DarkPalette)
        ThemeMode.LIGHT -> screen(LightPalette)
        ThemeMode.SYSTEM -> {
            screen(DarkPalette)
            val half = Path().apply { moveTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            clipPath(half) { screen(LightPalette) }
        }
    }
}
