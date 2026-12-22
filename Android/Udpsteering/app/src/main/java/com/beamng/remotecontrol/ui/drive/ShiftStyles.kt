package com.beamng.remotecontrol.ui.drive

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.beamng.remotecontrol.R

/** The empty top of a lever's knob, where the gear number goes: its centre's [y] and [radius], as shares of the picture's height and width. */
class Knob(val y: Float, val radius: Float)

/** What a shifter is made of. */
sealed interface ShiftLook {
    /** Pictures of a lever from fully up to fully down, at rest in the middle one, and where its knob is in each. */
    class Lever(val frames: List<Int>, val knobs: List<Knob>, val inkIsLight: Boolean) : ShiftLook
    class Paddles(@DrawableRes val up: Int, @DrawableRes val down: Int) : ShiftLook
    data object Keys : ShiftLook
}

/** The selectable shifters. All stand in the same place and send the same two buttons. [key] is what gets persisted. */
enum class ShiftStyle(val key: String, @StringRes val nameRes: Int, val look: ShiftLook) {
    LEVER(
        "lever", R.string.wheel_sport,
        ShiftLook.Lever(
            listOf(R.drawable.shift_lever_0, R.drawable.shift_lever_1, R.drawable.shift_lever_2, R.drawable.shift_lever_3, R.drawable.shift_lever_4),
            listOf(Knob(0.3153f, 0.2017f), Knob(0.3854f, 0.2017f), Knob(0.4593f, 0.2017f), Knob(0.5357f, 0.2017f), Knob(0.6131f, 0.2017f)), inkIsLight = true,
        ),
    ),
    CLASSIC(
        "classic", R.string.wheel_classic,
        ShiftLook.Lever(
            listOf(R.drawable.shift_classic_0, R.drawable.shift_classic_1, R.drawable.shift_classic_2, R.drawable.shift_classic_3, R.drawable.shift_classic_4),
            listOf(Knob(0.3253f, 0.1872f), Knob(0.402f, 0.1872f), Knob(0.4831f, 0.1872f), Knob(0.5672f, 0.1872f), Knob(0.6523f, 0.1872f)), inkIsLight = false,
        ),
    ),
    DRIFT(
        "drift", R.string.wheel_drift,
        ShiftLook.Lever(
            listOf(R.drawable.shift_drift_0, R.drawable.shift_drift_1, R.drawable.shift_drift_2, R.drawable.shift_drift_3, R.drawable.shift_drift_4),
            listOf(Knob(0.3358f, 0.1909f), Knob(0.4051f, 0.1909f), Knob(0.4781f, 0.1909f), Knob(0.5535f, 0.1909f), Knob(0.63f, 0.1909f)), inkIsLight = true,
        ),
    ),
    TRUCK(
        "truck", R.string.wheel_truck,
        ShiftLook.Lever(
            listOf(R.drawable.shift_truck_0, R.drawable.shift_truck_1, R.drawable.shift_truck_2, R.drawable.shift_truck_3, R.drawable.shift_truck_4),
            listOf(Knob(0.3563f, 0.1939f), Knob(0.4183f, 0.1939f), Knob(0.4833f, 0.1939f), Knob(0.5502f, 0.1939f), Knob(0.618f, 0.1939f)), inkIsLight = true,
        ),
    ),
    PADDLES("paddles", R.string.shift_paddles, ShiftLook.Paddles(R.drawable.shift_paddle_up, R.drawable.shift_paddle_down)),
    CARBON("carbon", R.string.shift_carbon, ShiftLook.Paddles(R.drawable.shift_carbon_up, R.drawable.shift_carbon_down)),
    KEYS("keys", R.string.shift_keys, ShiftLook.Keys);

    companion object {
        /** Unknown or missing keys (downgrade, future style) fall back to the lever. */
        fun fromKey(key: String?): ShiftStyle = entries.firstOrNull { it.key == key } ?: LEVER
    }
}
