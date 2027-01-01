package com.beamng.remotecontrol.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.feedback.RouteSpeaker
import com.beamng.remotecontrol.protocol.Say
import com.beamng.remotecontrol.protocol.Turn
import com.beamng.remotecontrol.ui.BodyText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.GameIcon
import com.beamng.remotecontrol.ui.rowCard
import com.beamng.remotecontrol.ui.theme.Graphite

/** Lets the player hear the phone's voice, or says that there is none for the language. */
@Composable
internal fun VoiceCheck(metric: Boolean, u: Dp) {
    val context = LocalContext.current
    var speaker by remember { mutableStateOf<RouteSpeaker?>(null) }
    DisposableEffect(context) {
        val own = RouteSpeaker(context)
        speaker = own
        onDispose { own.shutdown() }
    }
    VoiceCard(
        speaker?.state == RouteSpeaker.State.MISSING, u,
        onListen = { speaker?.speak(RouteSpeaker.sentence(context.resources, Say.Ahead(Turn.RIGHT, 200), metric), true) },
        onOpen = { openVoiceSettings(context) },
    )
}

@Composable
internal fun VoiceCard(missing: Boolean, u: Dp, onListen: () -> Unit, onOpen: () -> Unit) = Column(
    Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 1.8f), verticalArrangement = Arrangement.spacedBy(u * 1.6f),
) {
    if (missing) {
        BodyText(stringResource(R.string.nav_voice_missing), u, color = Graphite.Amber)
        GameButton(stringResource(R.string.nav_voice_open), u, Modifier.fillMaxWidth(), onClick = onOpen)
    } else {
        GameButton(stringResource(R.string.nav_voice_listen), u, Modifier.fillMaxWidth(), icon = GameIcon.SPEAKER, onClick = onListen)
    }
}

/** Android has no public name for the page with the voices; where it is missing, the settings themselves open. */
private fun openVoiceSettings(context: Context) {
    for (page in listOf("com.android.settings.TTS_SETTINGS", Settings.ACTION_SETTINGS)) {
        try {
            return context.startActivity(Intent(page))
        } catch (e: ActivityNotFoundException) {
            // The next one.
        } catch (e: SecurityException) {
            // Closed to other apps on this phone.
        }
    }
}
