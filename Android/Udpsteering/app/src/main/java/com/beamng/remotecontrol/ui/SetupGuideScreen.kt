package com.beamng.remotecontrol.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.input.hasOnlyAccelerometer
import com.beamng.remotecontrol.protocol.Ports
import com.beamng.remotecontrol.ui.settings.MOD_FEATURES
import com.beamng.remotecontrol.ui.settings.MOD_INSTALL_STEPS
import com.beamng.remotecontrol.ui.theme.Graphite

private const val RECOMMENDED_RATE = "60"

enum class GuideChapter { CONNECT, FEATURES, DASHBOARD, DRIFT, MOD, TROUBLE }

/**
 * In-app setup documentation, laid out like Settings: chapters on the left, one
 * chapter at a time on the right. Every value on it is the user's real value
 * (live Wi-Fi IP, exact ports), so nothing gets mistyped into the game; the
 * phone's address stays in view under the chapters whichever one is open.
 */
@Composable
fun SetupGuideScreen(phoneIp: String?, onBack: () -> Unit, initialChapter: GuideChapter = GuideChapter.CONNECT) {
    val context = LocalContext.current
    val noGyroscope = remember { hasOnlyAccelerometer(context) }
    var chapter by rememberSaveable { mutableStateOf(initialChapter) }
    val tabs = listOf(
        PageTab(GuideChapter.CONNECT, GameIcon.LINK, stringResource(R.string.guide_tab_connect)),
        PageTab(GuideChapter.FEATURES, GameIcon.GUIDE, stringResource(R.string.guide_tab_use)),
        PageTab(GuideChapter.DASHBOARD, GameIcon.GAUGE, stringResource(R.string.guide_tab_dash)),
        PageTab(GuideChapter.DRIFT, GameIcon.DRIFT, stringResource(R.string.guide_tab_drift)),
        PageTab(GuideChapter.MOD, GameIcon.MOD, stringResource(R.string.guide_tab_mod)),
        PageTab(GuideChapter.TROUBLE, GameIcon.HELP, stringResource(R.string.guide_tab_trouble)),
    )
    PagesScreen(stringResource(R.string.guide_title), onBack, tabs, chapter, { chapter = it }, under = { u -> PhoneAddress(phoneIp, u) }) { u ->
        when (chapter) {
            GuideChapter.CONNECT -> ConnectChapter(u)
            GuideChapter.FEATURES -> FeaturesChapter(u)
            GuideChapter.DASHBOARD -> StreamChapter(
                u, phoneIp, Ports.APP.toString(), R.string.guide_dash_title, R.string.guide_dash_what,
                R.string.guide_dash_s1, R.string.guide_dash_s2, R.string.guide_dash_s3,
            )
            GuideChapter.DRIFT -> StreamChapter(
                u, phoneIp, Ports.MOTION.toString(), R.string.guide_drift_title, R.string.guide_drift_what,
                R.string.guide_drift_s1, R.string.guide_drift_s2, R.string.guide_drift_s3,
            )
            GuideChapter.MOD -> ModChapter(u)
            GuideChapter.TROUBLE -> TroubleChapter(u, noGyroscope)
        }
    }
}

@Composable
private fun PhoneAddress(phoneIp: String?, u: Dp) =
    Column(Modifier.fillMaxWidth().padding(end = u * 1.6f).rowCard(u).padding(horizontal = u * 2, vertical = u * 1.4f)) {
        FitText(stringResource(R.string.guide_ip_label), u * 3.4f, Graphite.Soft, weight = FontWeight.SemiBold)
        if (phoneIp != null) {
            // On the hotspot and the cable at once the phone has two addresses, one to a line.
            FitText(phoneIp, u * (if ('\n' in phoneIp) 4f else 5f), Graphite.Text, maxLines = 3)
        } else {
            BodyText(stringResource(R.string.guide_ip_missing), u, soft = true, color = Graphite.Red)
        }
    }

// ==================== chapters ====================

@Composable
private fun ConnectChapter(u: Dp) {
    SectionTitle(stringResource(R.string.guide_connect_title), u)
    Lead(stringResource(R.string.guide_connect_what), u)
    NumberedStep(1, stringResource(R.string.guide_connect_s1), u)
    NumberedStep(2, stringResource(R.string.guide_connect_s2), u)
    NumberedStep(3, stringResource(R.string.guide_connect_s3), u)
    Note(stringResource(R.string.guide_connect_s_note), u)

    SectionTitle(stringResource(R.string.guide_ways_title), u)
    Note(stringResource(R.string.guide_ways_intro), u)
    TitledCard(stringResource(R.string.guide_way_scan_t), stringResource(R.string.guide_way_scan_b), u)
    TitledCard(stringResource(R.string.guide_way_photo_t), stringResource(R.string.guide_way_photo_b), u)
    TitledCard(stringResource(R.string.guide_way_code_t), stringResource(R.string.guide_way_code_b), u)
}

/** Every feature that has to be found and switched on: where it is, and how it is used. */
@Composable
private fun FeaturesChapter(u: Dp) {
    SectionTitle(stringResource(R.string.guide_use_title), u)
    Lead(stringResource(R.string.guide_use_lead), u)
    val control = intArrayOf(R.string.settings_sec_driving, R.string.settings_control_type)
    val keys = intArrayOf(R.string.settings_sec_keys, R.string.mod_game_title)
    val wheelKeys = intArrayOf(R.string.settings_sec_keys, R.string.keys_drive)
    val dash = R.string.settings_sec_dashboard
    FeatureCard(R.string.settings_wheel_turns, stringResource(R.string.use_turns, stringResource(R.string.control_gyro)), u, *control)
    FeatureCard(R.string.mount_wheel, stringResource(R.string.use_mounted), u, *control, R.string.settings_wheel_turns)
    FeatureCard(R.string.settings_pedal_phone, stringResource(R.string.use_pedals), u, R.string.settings_sec_driving)
    FeatureCard(R.string.nav_show, stringResource(R.string.use_route, stringResource(R.string.nav_voice)), u, dash)
    FeatureCard(R.string.laps_show, stringResource(R.string.use_laps), u, dash)
    FeatureCard(R.string.brakes_show, stringResource(R.string.use_brakes, stringResource(R.string.dash_drift)), u, dash)
    FeatureCard(R.string.mod_show_damage, stringResource(R.string.mod_show_damage_sub), u, *keys)
    FeatureCard(R.string.mod_show_start, stringResource(R.string.mod_show_start_sub), u, *wheelKeys)
    FeatureCard(R.string.mod_volume_shift, stringResource(R.string.mod_volume_shift_sub), u, *wheelKeys)
    FeatureCard(R.string.mod_show_menu, stringResource(R.string.mod_show_menu_sub), u, *keys)
    FeatureCard(R.string.settings_sec_walk, stringResource(R.string.mod_what_9), u)
    FeatureCard(R.string.arrange_open, stringResource(R.string.arrange_open_sub), u, R.string.settings_sec_driving, R.string.settings_layout_heading)
    FeatureCard(R.string.settings_dashboard_only, stringResource(R.string.settings_dashboard_only_sub), u, dash)
    FeatureCard(R.string.settings_color_blind, stringResource(R.string.settings_color_blind_sub), u, R.string.settings_sec_general, R.string.settings_theme)
    FeatureCard(R.string.backup_title, stringResource(R.string.backup_sub), u, R.string.settings_sec_general)
}

/** [way]: from the settings to where the feature is switched on, in the words that stand there. */
@Composable
private fun FeatureCard(@StringRes title: Int, body: String, u: Dp, @StringRes vararg way: Int) {
    val arrow = if (LocalLayoutDirection.current == LayoutDirection.Rtl) " ← " else " → "
    Column(Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 1.8f), verticalArrangement = Arrangement.spacedBy(u * 0.6f)) {
        BodyText(stringResource(title), u, weight = FontWeight.Bold)
        val places = (intArrayOf(R.string.settings_heading) + way + title).map { stringResource(it) }
        BodyText(places.joinToString(arrow), u, soft = true, color = Graphite.Orange)
        BodyText(body, u, soft = true)
    }
}

/** OutGauge and MotionSim are set up the same way: tick a box, type three values, reload the car. */
@Composable
private fun StreamChapter(u: Dp, phoneIp: String?, port: String, title: Int, what: Int, s1: Int, s2: Int, s3: Int) {
    SectionTitle(stringResource(title), u)
    Lead(stringResource(what), u)
    // With mod 2.5 this needs no setup; the steps stay for playing without the mod.
    BodyText(stringResource(R.string.guide_stream_mod), u, Modifier.padding(horizontal = u), soft = true, color = Graphite.Orange)
    NumberedStep(1, stringResource(s1), u)
    NumberedStep(2, stringResource(s2), u) {
        ValueRow(stringResource(R.string.guide_value_address), phoneIp ?: "?", phoneIp != null, u)
        ValueRow(stringResource(R.string.guide_value_port), port, true, u)
        ValueRow(stringResource(R.string.guide_value_rate), RECOMMENDED_RATE, true, u)
    }
    NumberedStep(3, stringResource(s3), u)
    Note(stringResource(R.string.guide_intro), u)
}

/** The optional game mod: what you have without it, what you get with it, how to add it. */
@Composable
private fun ModChapter(u: Dp) {
    SectionTitle(stringResource(R.string.guide_mod_title), u)
    Lead(stringResource(R.string.guide_mod_what), u)
    val without = listOf(R.string.guide_mod_without_1, R.string.guide_mod_without_2, R.string.guide_mod_without_3, R.string.guide_mod_without_4)
    for ((title, points) in listOf(R.string.guide_mod_without_title to without, R.string.guide_mod_with_title to MOD_FEATURES)) {
        Column(Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 2), verticalArrangement = Arrangement.spacedBy(u * 1.4f)) {
            FitText(stringResource(title), u * 4.4f, Graphite.Text, heading = true)
            PointList(points, u)
        }
    }
    SectionTitle(stringResource(R.string.mod_install_title), u)
    MOD_INSTALL_STEPS.forEachIndexed { i, step -> NumberedStep(i + 1, stringResource(step), u) }
    Note(stringResource(R.string.mod_install_note), u)
    Note(stringResource(R.string.guide_mod_gauges_note), u)
}

@Composable
internal fun TroubleChapter(u: Dp, noGyroscope: Boolean) {
    SectionTitle(stringResource(R.string.guide_trouble_title), u)
    val items = listOfNotNull(
        // Its answer is a setting that other phones do not have.
        R.string.guide_trouble_tilt.takeIf { noGyroscope },
        R.string.guide_trouble_9, R.string.guide_trouble_10, R.string.guide_trouble_7, R.string.guide_trouble_8,
        R.string.guide_trouble_1, R.string.guide_trouble_2, R.string.guide_trouble_3,
        R.string.guide_trouble_4, R.string.guide_trouble_5, R.string.guide_trouble_6,
    )
    for (item in items) {
        // Most are "Question? Answer.": the question is what the eye looks for.
        val text = stringResource(item)
        val split = text.indexOfAny(charArrayOf('?', '？', '؟')) + 1
        if (split in 1 until text.length) {
            TitledCard(text.substring(0, split), text.substring(split).trim(), u)
        } else {
            BodyText(text, u, Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 1.8f))
        }
    }
}

// ==================== pieces ====================

/** What this chapter gives you: the reason to bother with its steps. */
@Composable
private fun Lead(text: String, u: Dp) = BodyText(text, u, Modifier.padding(horizontal = u, vertical = u * 0.6f), weight = FontWeight.Bold)

@Composable
private fun Note(text: String, u: Dp) = BodyText(text, u, Modifier.padding(horizontal = u, vertical = u * 0.6f), soft = true)

@Composable
private fun TitledCard(title: String, body: String, u: Dp) =
    Column(Modifier.fillMaxWidth().rowCard(u).padding(horizontal = u * 2.6f, vertical = u * 1.8f), verticalArrangement = Arrangement.spacedBy(u * 0.6f)) {
        BodyText(title, u, weight = FontWeight.Bold)
        BodyText(body, u, soft = true)
    }

/** One of the exact fields the game asks for, pre-filled with this phone's value. */
@Composable
private fun ValueRow(label: String, value: String, known: Boolean, u: Dp) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    BodyText(label, u, Modifier.weight(1f).padding(end = u * 2), soft = true)
    FitText(value, u * 4.4f, if (known) Graphite.Text else Graphite.Red, Modifier.width(u * 38), align = TextAlign.End)
}
