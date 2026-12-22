package com.beamng.remotecontrol

import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import com.beamng.remotecontrol.settings.SettingsManager
import android.content.Context
import android.content.Intent
import com.beamng.remotecontrol.ui.settings.SettingsScreen
import com.beamng.remotecontrol.ui.settings.SettingsSection
import com.beamng.remotecontrol.ui.theme.RemoteTheme

/**
 * Settings screen: control type and preferences. Changes save instantly
 * (SettingsScreen writes straight to SettingsManager on every change).
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Draw edge to edge on every Android version; the screens pad themselves
        // with safeDrawingPadding (system bars + display cutout).
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            RemoteTheme {
                SettingsScreen(
                    settings = SettingsManager.getInstance(this),
                    onBack = ::finish,
                    initialSection = SettingsSection.entries.getOrElse(intent.getIntExtra(EXTRA_SECTION, 0)) { SettingsSection.DRIVING },
                    onSetupGuide = { startActivity(Intent(this, SetupGuideActivity::class.java)) },
                )
            }
        }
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
