package com.beamng.remotecontrol

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.arrange.ArrangeLook
import com.beamng.remotecontrol.ui.arrange.ArrangeScreen
import com.beamng.remotecontrol.ui.drive.ModControls
import com.beamng.remotecontrol.ui.theme.RemoteTheme

/** Moves the keys and parts of the drive screen. Sends nothing; every change is saved at once. */
class ArrangeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val settings = SettingsManager.getInstance(this)
        val look = ArrangeLook(
            controlType = settings.controlType, splitPedals = settings.isSplitPedals, layout = settings.dashLayout, wheel = settings.wheelStyle,
            pedals = settings.pedalStyle, shifter = settings.shiftStyle, metric = settings.useMetricUnits(), gForce = settings.showGForce,
            mod = if (settings.lastModVersion.isEmpty()) null else ModControls.wanted(settings),
        )
        setContent {
            RemoteTheme {
                ArrangeScreen(settings.arrangement(look.thumbs), look, onChange = { settings.saveArrangement(it, look.thumbs) }, onDone = ::finish)
            }
        }
    }

    // The same room the drive screen has: a part placed at an edge must stand there while driving.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
