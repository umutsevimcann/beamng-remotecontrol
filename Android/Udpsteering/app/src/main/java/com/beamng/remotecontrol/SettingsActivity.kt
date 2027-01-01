package com.beamng.remotecontrol

import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.beamng.remotecontrol.settings.SettingsBackup
import com.beamng.remotecontrol.settings.SettingsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.beamng.remotecontrol.ui.settings.SettingsScreen
import com.beamng.remotecontrol.ui.settings.SettingsSection
import com.beamng.remotecontrol.ui.theme.RemoteTheme
import com.beamng.remotecontrol.ui.theme.ThemeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings screen: control type and preferences. Changes save instantly
 * (SettingsScreen writes straight to SettingsManager on every change).
 */
class SettingsActivity : AppCompatActivity() {

    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) backUp(uri)
    }
    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restore(uri)
    }

    private var visit by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        visit++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC // for trying out the spoken directions
        // Draw edge to edge on every Android version; the screens pad themselves
        // with safeDrawingPadding (system bars + display cutout).
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            RemoteTheme {
                SettingsScreen(
                    settings = SettingsManager.getInstance(this),
                    onBack = ::finish,
                    initialSection = SettingsSection.entries.getOrElse(intent.getIntExtra(EXTRA_SECTION, 0)) { SettingsSection.DRIVING },
                    onBackup = { pick { saveFile.launch(SettingsBackup.FILE_NAME) } },
                    // Any type: many file managers do not know what JSON is and would gray it out.
                    onRestore = { pick { openFile.launch(arrayOf("*/*")) } },
                    onArrange = { startActivity(Intent(this, ArrangeActivity::class.java)) },
                    visit = visit,
                    onSetupGuide = { startActivity(Intent(this, SetupGuideActivity::class.java)) },
                )
            }
        }
    }

    /** Some devices, televisions among them, have no file picker. */
    private fun pick(open: () -> Unit) = try {
        open()
    } catch (e: ActivityNotFoundException) {
        say(R.string.backup_failed)
    }

    private fun say(@StringRes text: Int) = Toast.makeText(this, getString(text), Toast.LENGTH_LONG).show()

    private fun backUp(uri: Uri) {
        val text = SettingsManager.getInstance(this).backup()
        lifecycleScope.launch {
            val done = withContext(Dispatchers.IO) {
                // "wt": a file that is replaced must not keep the end of the old one.
                runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
            }
            say(if (done) R.string.backup_saved else R.string.backup_failed)
        }
    }

    private fun restore(uri: Uri) {
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { readSmallFile(uri) }.getOrNull() }
            val settings = SettingsManager.getInstance(this@SettingsActivity)
            if (text == null || !settings.restore(text)) return@launch say(R.string.backup_failed)
            ThemeState.mode = settings.themeMode
            ThemeState.colorBlind = settings.isColorBlind
            say(R.string.backup_loaded)
            // The open page still shows the old values.
            recreate()
        }
    }

    /** Null when it is larger than any settings file. */
    private fun readSmallFile(uri: Uri): String? = contentResolver.openInputStream(uri)?.use { input ->
        val bytes = ByteArray(SettingsBackup.MAX_BYTES + 1)
        var size = 0
        while (size < bytes.size) {
            val n = input.read(bytes, size, bytes.size - size)
            if (n < 0) break
            size += n
        }
        if (size > SettingsBackup.MAX_BYTES) null else String(bytes, 0, size)
    }

    /**
     * Below Android 13 AppCompat applies a new app language itself and tells the activity, but
     * not its views: only what is recomposed anyway would read its texts in the new language.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            window.decorView.dispatchConfigurationChanged(resources.configuration)
        }
    }

    companion object {
        private const val EXTRA_SECTION = "section"

        /** Opens the settings at [section]. */
        fun intent(context: Context, section: SettingsSection): Intent =
            Intent(context, SettingsActivity::class.java).putExtra(EXTRA_SECTION, section.ordinal)
    }
}
