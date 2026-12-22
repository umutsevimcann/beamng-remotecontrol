package com.beamng.remotecontrol.ui.drive

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.beamng.remotecontrol.R

/**
 * The selectable steering wheels: the kinds you find on sim rigs and in cars.
 * [key] is what gets persisted; adding one means an entry here and its picture, upright,
 * with the rim (or the grips) reaching 94% of the way to the edge.
 */
enum class WheelStyle(
    val key: String, @StringRes val nameRes: Int, @DrawableRes val picture: Int,
    /** A closed ring casts a ring's shadow; the open ones sit lower and lighter. */
    val round: Boolean = true,
) {
    SPORT("sport", R.string.wheel_sport, R.drawable.wheel_sport),
    GT("gt", R.string.wheel_gt, R.drawable.wheel_gt),
    FORMULA("formula", R.string.wheel_formula, R.drawable.wheel_formula, round = false),
    CLASSIC("classic", R.string.wheel_classic, R.drawable.wheel_classic),
    DRIFT("drift", R.string.wheel_drift, R.drawable.wheel_drift),
    TRUCK("truck", R.string.wheel_truck, R.drawable.wheel_truck),
    YOKE("yoke", R.string.wheel_yoke, R.drawable.wheel_yoke, round = false),
    RETRO("retro", R.string.wheel_retro, R.drawable.wheel_retro);

    companion object {
        /** Unknown or missing keys (downgrade, future style) fall back to Sport. */
        fun fromKey(key: String?): WheelStyle = entries.firstOrNull { it.key == key } ?: SPORT
    }
}
