package com.beamng.remotecontrol.settings

import android.content.SharedPreferences
import com.beamng.remotecontrol.protocol.ModProtocol
import org.json.JSONObject

/**
 * The settings as a small JSON file, to keep or to take to another phone. The file may come
 * from anywhere, so only keys listed here are read, each in its own type and range: a wrong
 * type in the preferences would crash the app at every start.
 */
object SettingsBackup {

    const val FILE_NAME = "beamng-remote-settings.json"
    const val MAX_BYTES = 64 * 1024
    private const val MARK = "beamng-remote-settings"
    private const val MAX_TEXT = 600

    private sealed interface Kind
    private data object Switch : Kind
    private data object Words : Kind
    private data class Whole(val range: IntRange) : Kind
    private data class Number(val range: ClosedFloatingPointRange<Float>) : Kind

    private val KEYS: Map<String, Kind> = with(SettingsManager) {
        listOf(
            KEY_STEERING_SPEED_LIMIT, KEY_USE_METRIC, KEY_HAPTIC_ENABLED, KEY_HAPTIC_GEAR, KEY_HAPTIC_IMPACT, KEY_HAPTIC_LANDING,
            KEY_HAPTIC_ABS, KEY_HAPTIC_TRACTION, KEY_HAPTIC_REDLINE, KEY_USB_AUTO_CONNECT, KEY_TILT_AUTO_LEARN, KEY_SHOW_GFORCE,
            KEY_DASHBOARD_ONLY, KEY_PERF_TIMER, KEY_ANALOG_PEDALS, KEY_MIRRORED, KEY_WHEEL_SELF_ALIGN, KEY_SPLIT_PEDALS,
            KEY_HANDBRAKE_HOLD, KEY_MOD_MAP, KEY_MOD_WALK, KEY_MOD_MENU, KEY_WALK_SPRINT_KEY, KEY_WALK_STICK_RIGHT,
            KEY_WALK_CROUCH_TOGGLE, KEY_WALK_INVERT, KEY_WALK_GYRO, KEY_WALK_INTERACT, KEY_WALK_VIEW, KEY_MOD_INTERACT, KEY_LOOK_DRAG,
            KEY_COLOR_BLIND, KEY_UPDATE_NOTICE, KEY_VOLUME_SHIFT, KEY_MOD_SHIFT, KEY_MOD_HANDBRAKE, KEY_MOD_HORN, KEY_MOD_LIGHTS,
            KEY_MOD_DRIVE_MODE, KEY_MOD_4WD, KEY_MOD_NITROUS, KEY_MOD_DOORS, KEY_MOD_LOW_RANGE, KEY_MOD_DIFF_LOCK, KEY_MOD_CAMERA,
            KEY_MOD_GEARBOX, KEY_MOD_RESET, KEY_MOD_PAUSE, KEY_MOD_CLUTCH, KEY_MOD_SLOW_MO, KEY_MOD_CRUISE, KEY_MOD_START, KEY_MOD_DAMAGE,
            KEY_PARTS_SWAPPED, KEY_FREE_LAYOUT, KEY_WHEEL_TURNS, KEY_WHEEL_MOUNTED, KEY_MOUNT_LIGHT,
            KEY_ROUTE, KEY_ROUTE_BUZZ, KEY_ROUTE_WRONG_WAY, KEY_ROUTE_VOICE, KEY_LAPS, KEY_LAPS_BUZZ, KEY_BRAKE_HEAT,
        ).associateWith { Switch } +
            listOf(KEY_DASH_LAYOUT, KEY_WHEEL_STYLE, KEY_PEDAL_STYLE, KEY_SHIFT_STYLE, KEY_THEME, KEY_GAME_KEY_ORDER, KEY_KEY_SLOTS, KEY_MOUNT_KEYS, KEY_FREE_PLACES, KEY_FREE_PLACES_SPLIT).associateWith { Words } +
            mapOf(
                KEY_CONTROL_TYPE to Whole(CONTROL_GYROSCOPE..CONTROL_SLIDER),
                KEY_HORN_PLACE to Whole(HORN_KEY..HORN_BOTH),
                KEY_WHEEL_SIZE to Whole(WHEEL_SIZE_MIN..WHEEL_SIZE_MAX),
                KEY_BRAKE_SIZE to Whole(PEDAL_SIZE_MIN..PEDAL_SIZE_MAX),
                KEY_GAS_SIZE to Whole(PEDAL_SIZE_MIN..PEDAL_SIZE_MAX),
                KEY_WHEEL_RETURN to Whole(ModProtocol.WHEEL_RETURN_MIN..ModProtocol.WHEEL_RETURN_MAX),
                KEY_WHEEL_TURN_DEG to Whole(0..450),
                KEY_MOUNT_LIGHT_PERCENT to Whole(MOUNT_LIGHT_MIN..MOUNT_LIGHT_MAX),
                KEY_PEDAL_PHONE to Whole(PEDAL_PHONE_OFF..PEDAL_PHONE_FOOT),
                KEY_BOARD_GAS_FEEL to Whole(0..2),
                KEY_BOARD_BRAKE_FEEL to Whole(0..2),
                KEY_BOARD_REST to Whole(BOARD_REST_MIN..BOARD_REST_MAX),
                KEY_STEERING_LOCK to Number(30f..120f),
                KEY_FULL_LOCK_SECONDS to Number(FULL_LOCK_SECONDS_MIN..FULL_LOCK_SECONDS_MAX),
                KEY_DEAD_ZONE to Number(0f..10f),
                KEY_STEERING_SMOOTHING to Number(0f..0.9f),
                KEY_WALK_LOOK to Number(0.3f..3f),
                KEY_WALK_GYRO_SPEED to Number(0.3f..3f),
                KEY_WALK_GYRO_SMOOTHING to Number(0f..0.85f),
            )
    }

    /** What stays on this phone: its computer, its sensor, and what the app noted for itself. */
    internal val LEFT_OUT = with(SettingsManager) {
        setOf(
            KEY_LAST_IP, KEY_LAST_PC_NAME, KEY_LAST_MOD_VERSION, KEY_TILT_SENSOR_GAP, KEY_MOUNT_STRAIGHT, KEY_BOARD_MIDDLE, KEY_BOARD_GAS, KEY_BOARD_BRAKE, KEY_TILT_INTRO_SEEN, KEY_PRESET_SHOWN_KEYS,
            KEY_LATEST_VERSION, KEY_NEWS_FILE, KEY_LAST_UPDATE_CHECK, KEY_HIDDEN_VERSION,
        )
    }

    internal val keys: Set<String> get() = KEYS.keys

    /** Only what the user changed; the rest follows the defaults of the app that reads the file. */
    fun write(prefs: SharedPreferences): String {
        val values = JSONObject()
        for ((key, value) in prefs.all) if (key in KEYS) values.put(key, if (value is Float) value.toDouble() else value)
        return JSONObject().put("file", MARK).put("settings", values).toString(2)
    }

    /** Replaces the settings with those of [text]; false = not such a file, and nothing was changed. */
    fun read(text: String, prefs: SharedPreferences): Boolean {
        val values = runCatching { JSONObject(text).takeIf { it.optString("file") == MARK }?.optJSONObject("settings") }.getOrNull() ?: return false
        val edit = prefs.edit()
        edit.remove(SettingsManager.KEY_PRESET_SHOWN_KEYS)
        for ((key, kind) in KEYS) {
            val value = values.opt(key)
            when {
                kind is Switch && value is Boolean -> edit.putBoolean(key, value)
                kind is Words && value is String && value.length <= MAX_TEXT -> edit.putString(key, value)
                kind is Whole && value is Int -> edit.putInt(key, value.coerceIn(kind.range))
                kind is Number && value is kotlin.Number && value.toFloat().isFinite() -> edit.putFloat(key, value.toFloat().coerceIn(kind.range))
                else -> edit.remove(key)
            }
        }
        edit.apply()
        return true
    }
}
