package com.beamng.remotecontrol.ui.drive

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.beamng.remotecontrol.R
import kotlin.math.abs
import kotlin.math.ln

/** The shapes a pedal comes in. [aspect] = height / width of the plate, the same in every style. */
enum class PedalPlate(val aspect: Float) {
    BRAKE(1.724f),
    GAS(3.962f),
    /** The gas with a thumb of its own: as wide as the brake, but longer. */
    GAS_WIDE(2.302f);

    companion object {
        /** The shape that has to be stretched least for a plate of this [aspect]. */
        fun nearest(aspect: Float): PedalPlate = entries.minBy { abs(ln(it.aspect / aspect.coerceIn(0.1f, 10f))) }
    }
}

/** The selectable pedal sets. [key] is what gets persisted. */
enum class PedalStyle(
    val key: String, @StringRes val nameRes: Int,
    @DrawableRes private val brake: Int, @DrawableRes private val gas: Int, @DrawableRes private val wide: Int,
) {
    SPORT("sport", R.string.wheel_sport, R.drawable.pedal_brake, R.drawable.pedal_gas, R.drawable.pedal_wide),
    RACE("race", R.string.dash_race, R.drawable.pedal_brake_race, R.drawable.pedal_gas_race, R.drawable.pedal_wide_race),
    FORMULA("formula", R.string.wheel_formula, R.drawable.pedal_brake_formula, R.drawable.pedal_gas_formula, R.drawable.pedal_wide_formula),
    CLASSIC("classic", R.string.wheel_classic, R.drawable.pedal_brake_classic, R.drawable.pedal_gas_classic, R.drawable.pedal_wide_classic),
    DRIFT("drift", R.string.wheel_drift, R.drawable.pedal_brake_drift, R.drawable.pedal_gas_drift, R.drawable.pedal_wide_drift),
    TRUCK("truck", R.string.wheel_truck, R.drawable.pedal_brake_truck, R.drawable.pedal_gas_truck, R.drawable.pedal_wide_truck);

    @DrawableRes
    fun picture(plate: PedalPlate): Int = when (plate) {
        PedalPlate.BRAKE -> brake
        PedalPlate.GAS -> gas
        PedalPlate.GAS_WIDE -> wide
    }

    companion object {
        /** Unknown or missing keys (downgrade, future style) fall back to Sport. */
        fun fromKey(key: String?): PedalStyle = entries.firstOrNull { it.key == key } ?: SPORT
    }
}
