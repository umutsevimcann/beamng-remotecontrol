package com.beamng.remotecontrol.ui.settings

import androidx.annotation.StringRes
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.WheelStyle

/**
 * Everything a preset decides. Each preset has to name all of it, so choosing another
 * one leaves nothing of the last behind. What is not here (steering type, analog pedals,
 * language, theme, ...) is the player's own and no preset touches it.
 */
data class PresetSetup(
    val dash: DashLayout,
    val wheel: WheelStyle,
    val pedals: PedalStyle,
    val shifter: ShiftStyle,
    val selfAlign: Boolean,
    val wheelReturnPercent: Int,
    val handbrakeHold: Boolean,
    val perfTimer: Boolean,
    val gForce: Boolean,
)

/**
 * One-tap driving presets: the gauges, wheel and feel that belong together, plus the
 * keys ([keys], SettingsManager.KEY_MOD_*) this kind of driving cannot do without.
 */
enum class DrivePreset(
    @StringRes val titleRes: Int,
    @StringRes val subRes: Int,
    val setup: PresetSetup,
    val keys: Set<String> = emptySet(),
) {
    DAILY(
        R.string.preset_daily, R.string.preset_daily_sub,
        PresetSetup(
            DashLayout.MODERN, WheelStyle.SPORT, PedalStyle.SPORT, ShiftStyle.LEVER, selfAlign = true, wheelReturnPercent = 100,
            handbrakeHold = false, perfTimer = false, gForce = false,
        ),
    ),
    DRIFT(
        R.string.preset_drift, R.string.preset_drift_sub,
        PresetSetup(
            DashLayout.DRIFT, WheelStyle.DRIFT, PedalStyle.DRIFT, ShiftStyle.DRIFT, selfAlign = true, wheelReturnPercent = 130,
            handbrakeHold = true, perfTimer = false, gForce = true,
        ),
        setOf(SettingsManager.KEY_MOD_HANDBRAKE),
    ),
    RACE(
        R.string.preset_race, R.string.preset_race_sub,
        PresetSetup(
            DashLayout.RACE, WheelStyle.FORMULA, PedalStyle.FORMULA, ShiftStyle.CARBON, selfAlign = true, wheelReturnPercent = 110,
            handbrakeHold = false, perfTimer = true, gForce = true,
        ),
    ),
    OFFROAD(
        R.string.preset_offroad, R.string.preset_offroad_sub,
        PresetSetup(
            DashLayout.CLASSIC, WheelStyle.TRUCK, PedalStyle.TRUCK, ShiftStyle.TRUCK, selfAlign = true, wheelReturnPercent = 90,
            handbrakeHold = false, perfTimer = false, gForce = false,
        ),
        setOf(SettingsManager.KEY_MOD_4WD, SettingsManager.KEY_MOD_LOW_RANGE, SettingsManager.KEY_MOD_DIFF_LOCK),
    );

    fun apply(settings: SettingsManager) {
        settings.presetSetup = setup
        val plan = planKeys(keys, settings.presetShownKeys, settings::isModKeyShown)
        for (key in plan.hide) settings.setModKeyShown(key, false)
        for (key in plan.show) settings.setModKeyShown(key, true)
        settings.presetShownKeys = plan.shownByPreset
    }

    /** Key switches to flip, and the ones that are then on only because of the preset. */
    data class KeyPlan(val hide: Set<String>, val show: Set<String>, val shownByPreset: Set<String>)

    companion object {
        /** The preset the settings amount to right now; null once the player has changed one of them. */
        fun active(setup: PresetSetup): DrivePreset? = entries.firstOrNull { it.setup == setup }

        /**
         * [wanted]: the keys the new preset needs. [borrowed]: the keys the last preset had
         * to switch on. A key the player had hidden is only lent to a preset, so it is
         * hidden again when the next one does not need it.
         */
        fun planKeys(wanted: Set<String>, borrowed: Set<String>, isShown: (String) -> Boolean): KeyPlan {
            val show = wanted.filterNot(isShown).toSet()
            val stillBorrowed = borrowed.filter { it in wanted && isShown(it) }
            return KeyPlan(hide = borrowed - wanted, show = show, shownByPreset = show + stillBorrowed)
        }
    }
}
