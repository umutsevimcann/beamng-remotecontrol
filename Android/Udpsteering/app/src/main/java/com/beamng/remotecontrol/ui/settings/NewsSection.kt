package com.beamng.remotecontrol.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.core.os.ConfigurationCompat
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.network.News
import com.beamng.remotecontrol.network.UpdateCheck
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.AppLanguage
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.PointTexts
import com.beamng.remotecontrol.ui.SectionTitle
import com.beamng.remotecontrol.ui.rowCard
import kotlinx.coroutines.launch

internal enum class CheckState { IDLE, RUNNING, DONE, FAILED }

/** The installed version, whether there is a newer one, and what each of them brought. */
@Composable
internal fun NewsSection(settings: SettingsManager, u: Dp, start: CheckState = if (UpdateCheck.isDue(settings.lastUpdateCheck)) CheckState.IDLE else CheckState.DONE) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed = remember { UpdateCheck.installed(context) }
    var state by remember { mutableStateOf(start) }
    val newer = UpdateCheck.known(settings, installed)
    val tag = AppLanguage.of(ConfigurationCompat.getLocales(LocalConfiguration.current)[0]).tag

    if (newer != null) {
        SettingRow(stringResource(R.string.update_ready), stringResource(R.string.update_versions, newer, installed), u) {
            GameButton(stringResource(R.string.update_download), u, Modifier.width(u * 36), ButtonLook.MAIN) { UpdateCheck.openDownload(context) }
        }
        NewsList(newer, News.lines(settings.newsFile, newer, tag), u)
    }
    val status = when (state) {
        CheckState.RUNNING -> stringResource(R.string.update_checking)
        CheckState.FAILED -> stringResource(R.string.update_failed)
        CheckState.DONE -> if (newer == null) stringResource(R.string.update_current) else ""
        CheckState.IDLE -> ""
    }
    SettingRow("BeamNG Remote $installed", status, u) {
        GameButton(stringResource(R.string.update_check), u, Modifier.width(u * 36), ButtonLook.SECOND) {
            if (state != CheckState.RUNNING) {
                state = CheckState.RUNNING
                scope.launch { state = if (UpdateCheck.run(settings)) CheckState.DONE else CheckState.FAILED }
            }
        }
    }
    settingToggle(R.string.update_notice, R.string.update_notice_sub, settings::isUpdateNotice, u)

    // GitHub's copy comes first: it may hold a better translation than the one built in.
    val bundled = remember { News.bundled(context) }
    val own = remember { News.newest(bundled) } ?: return
    if (own != newer) NewsList(own, News.lines(settings.newsFile, own, tag).ifEmpty { News.lines(bundled, own, tag) }, u)
}

@Composable
private fun NewsList(version: String, lines: List<String>, u: Dp) {
    if (lines.isEmpty()) return
    SectionTitle(stringResource(R.string.news_title, version), u)
    Column(Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 2)) { PointTexts(lines, u) }
}
