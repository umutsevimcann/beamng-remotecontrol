package com.beamng.remotecontrol.settings

import com.beamng.remotecontrol.input.BoardEnds
import com.beamng.remotecontrol.input.PedalFeel
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.settings.PresetSetup
import com.beamng.remotecontrol.ui.theme.ThemeMode
import android.content.Context
import android.content.SharedPreferences

/**
 * Central settings store. All app settings are read/written through this class.
 * Kotlin port of the Java original (see Android/legacy-java) — behavior identical.
 */
class SettingsManager private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ==================== CONTROL TYPE ====================

    var controlType: Int
        get() = prefs.getInt(KEY_CONTROL_TYPE, DEFAULT_CONTROL_TYPE)
        set(type) = prefs.edit().putInt(KEY_CONTROL_TYPE, type).apply()

    // ==================== GYRO LOCK ANGLE ====================

    /** Phone tilt, in degrees, that gives full steering lock in gyro mode. */
    var steeringLockDeg: Float
        get() = prefs.getFloat(KEY_STEERING_LOCK, DEFAULT_STEERING_LOCK)
        set(value) = prefs.edit().putFloat(KEY_STEERING_LOCK, value.coerceIn(30f, 120f)).apply()

    /** Tilt steering turns no faster than [fullLockSeconds] allows. */
    var isSteeringSpeedLimited: Boolean
        get() = prefs.getBoolean(KEY_STEERING_SPEED_LIMIT, false)
        set(on) = prefs.edit().putBoolean(KEY_STEERING_SPEED_LIMIT, on).apply()

    /** Seconds from centre to full lock at the speed limit. */
    var fullLockSeconds: Float
        get() = prefs.getFloat(KEY_FULL_LOCK_SECONDS, DEFAULT_FULL_LOCK_SECONDS)
            .let { if (it.isFinite()) it.coerceIn(FULL_LOCK_SECONDS_MIN, FULL_LOCK_SECONDS_MAX) else DEFAULT_FULL_LOCK_SECONDS }
        set(v) = prefs.edit().putFloat(KEY_FULL_LOCK_SECONDS, v.coerceIn(FULL_LOCK_SECONDS_MIN, FULL_LOCK_SECONDS_MAX)).apply()

    /** Tilt steering turns the phone like a real wheel, more than once around if needed. */
    var isWheelTurns: Boolean
        get() = prefs.getBoolean(KEY_WHEEL_TURNS, false)
        set(on) = prefs.edit().putBoolean(KEY_WHEEL_TURNS, on).apply()

    /** Degrees from centre to full lock with [isWheelTurns], one of [WHEEL_TURN_CHOICES]; 0 = what the car has. */
    var wheelTurnDeg: Int
        get() = prefs.getInt(KEY_WHEEL_TURN_DEG, DEFAULT_WHEEL_TURN_DEG).takeIf { it in WHEEL_TURN_CHOICES } ?: DEFAULT_WHEEL_TURN_DEG
        set(degrees) = prefs.edit().putInt(KEY_WHEEL_TURN_DEG, degrees).apply()

    /** With [isWheelTurns]: the phone is fixed to a wheel, so its screen has no pedals. */
    var isWheelMounted: Boolean
        get() = prefs.getBoolean(KEY_WHEEL_MOUNTED, false)
        set(on) = prefs.edit().putBoolean(KEY_WHEEL_MOUNTED, on).apply()

    /** Where the fixed phone stands when the wheel is straight. */
    val isMountStraightSet: Boolean get() = prefs.contains(KEY_MOUNT_STRAIGHT)
    var mountStraightDeg: Float
        get() = prefs.getFloat(KEY_MOUNT_STRAIGHT, 0f).let { if (it.isFinite()) it.coerceIn(-180f, 180f) else 0f }
        set(degrees) = prefs.edit().putFloat(KEY_MOUNT_STRAIGHT, degrees).apply()

    /** What stands at the [MountKeys.PLACES] places round the dial of the fixed phone; null = an empty place. */
    var mountKeys: List<MountKey?>
        get() = MountKeys.parse(prefs.getString(KEY_MOUNT_KEYS, null)) ?: MountKeys.DEFAULT
        set(keys) = prefs.edit().putString(KEY_MOUNT_KEYS, MountKeys.write(keys)).apply()

    /** The sides of the fixed phone light up from [mountLightPercent] of the rev limit. */
    var isMountLight: Boolean
        get() = prefs.getBoolean(KEY_MOUNT_LIGHT, true)
        set(on) = prefs.edit().putBoolean(KEY_MOUNT_LIGHT, on).apply()
    var mountLightPercent: Int
        get() = prefs.getInt(KEY_MOUNT_LIGHT_PERCENT, 95).coerceIn(MOUNT_LIGHT_MIN, MOUNT_LIGHT_MAX)
        set(percent) = prefs.edit().putInt(KEY_MOUNT_LIGHT_PERCENT, percent.coerceIn(MOUNT_LIGHT_MIN, MOUNT_LIGHT_MAX)).apply()

    // ==================== PHONE AS PEDALS ====================

    /** A second phone that is only gas and brake: [PEDAL_PHONE_OFF], [PEDAL_PHONE_HAND] or [PEDAL_PHONE_FOOT]. */
    var pedalPhone: Int
        get() = prefs.getInt(KEY_PEDAL_PHONE, PEDAL_PHONE_OFF).takeIf { it in PEDAL_PHONE_OFF..PEDAL_PHONE_FOOT } ?: PEDAL_PHONE_OFF
        set(mode) = prefs.edit().putInt(KEY_PEDAL_PHONE, mode).apply()

    /** What the player has shown the board; null = nothing yet. */
    var boardEnds: BoardEnds?
        get() = if (!prefs.contains(KEY_BOARD_MIDDLE)) null
        else BoardEnds(prefs.getFloat(KEY_BOARD_MIDDLE, 0f), prefs.getFloat(KEY_BOARD_GAS, 0f), prefs.getFloat(KEY_BOARD_BRAKE, 0f)).takeIf { it.usable }
        set(ends) {
            if (ends != null) prefs.edit().putFloat(KEY_BOARD_MIDDLE, ends.middle).putFloat(KEY_BOARD_GAS, ends.gas).putFloat(KEY_BOARD_BRAKE, ends.brake).apply()
            else prefs.edit().remove(KEY_BOARD_MIDDLE).remove(KEY_BOARD_GAS).remove(KEY_BOARD_BRAKE).apply()
        }

    var boardGasFeel: PedalFeel
        get() = PedalFeel.entries.getOrElse(prefs.getInt(KEY_BOARD_GAS_FEEL, 0)) { PedalFeel.SOFT }
        set(feel) = prefs.edit().putInt(KEY_BOARD_GAS_FEEL, feel.ordinal).apply()
    var boardBrakeFeel: PedalFeel
        get() = PedalFeel.entries.getOrElse(prefs.getInt(KEY_BOARD_BRAKE_FEEL, 0)) { PedalFeel.SOFT }
        set(feel) = prefs.edit().putInt(KEY_BOARD_BRAKE_FEEL, feel.ordinal).apply()

    /** Part of the way of the board that presses nothing. */
    var boardRestPercent: Int
        get() = prefs.getInt(KEY_BOARD_REST, DEFAULT_BOARD_REST).coerceIn(BOARD_REST_MIN, BOARD_REST_MAX)
        set(percent) = prefs.edit().putInt(KEY_BOARD_REST, percent.coerceIn(BOARD_REST_MIN, BOARD_REST_MAX)).apply()

    // ==================== UNITS ====================

    fun useMetricUnits(): Boolean = prefs.getBoolean(KEY_USE_METRIC, DEFAULT_USE_METRIC)

    fun setUseMetricUnits(useMetric: Boolean) =
        prefs.edit().putBoolean(KEY_USE_METRIC, useMetric).apply()

    // ==================== HAPTIC ====================

    var isHapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC_ENABLED, DEFAULT_HAPTIC_ENABLED)
        set(enabled) = prefs.edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply()

    // ==================== DEAD ZONE ====================

    var deadZone: Float
        get() = prefs.getFloat(KEY_DEAD_ZONE, DEFAULT_DEAD_ZONE)
        set(degrees) = prefs.edit().putFloat(KEY_DEAD_ZONE, degrees.coerceIn(0f, 10f)).apply()

    /** Tilt steering low-pass smoothing: 0 = raw/instant, 0.5 = default, 0.9 = heaviest smoothing. */
    var steeringSmoothing: Float
        get() = prefs.getFloat(KEY_STEERING_SMOOTHING, DEFAULT_STEERING_SMOOTHING)
            .let { if (it.isFinite()) it.coerceIn(0f, 0.9f) else DEFAULT_STEERING_SMOOTHING }
        set(v) = prefs.edit().putFloat(KEY_STEERING_SMOOTHING, v.coerceIn(0f, 0.9f)).apply()

    /** Tilt in degrees that this phone's accelerometer hides, learned while driving; 0 = none. */
    var tiltSensorGap: Float
        get() = prefs.getFloat(KEY_TILT_SENSOR_GAP, 0f).let { if (it.isFinite()) it.coerceIn(0f, 12f) else 0f }
        set(v) = prefs.edit().putFloat(KEY_TILT_SENSOR_GAP, v).apply()

    /**
     * Phones without a gyroscope: fit [steeringSmoothing] to the sensor after each drive.
     * Off from the start for a player who already chose a smoothing by hand.
     */
    var isTiltAutoLearn: Boolean
        get() = prefs.getBoolean(KEY_TILT_AUTO_LEARN, !prefs.contains(KEY_STEERING_SMOOTHING))
        set(on) = prefs.edit().putBoolean(KEY_TILT_AUTO_LEARN, on).apply()

    /** A smoothing found by the app: unlike one set by hand it leaves [isTiltAutoLearn] on. */
    fun setLearnedSmoothing(value: Float) {
        val auto = isTiltAutoLearn
        steeringSmoothing = value
        isTiltAutoLearn = auto
    }

    /** The question how to set up a phone without a gyroscope was answered. */
    var isTiltIntroSeen: Boolean
        get() = prefs.getBoolean(KEY_TILT_INTRO_SEEN, false)
        set(seen) = prefs.edit().putBoolean(KEY_TILT_INTRO_SEEN, seen).apply()

    // ==================== G-FORCE METER ====================

    var showGForce: Boolean
        get() = prefs.getBoolean(KEY_SHOW_GFORCE, false)
        set(enabled) = prefs.edit().putBoolean(KEY_SHOW_GFORCE, enabled).apply()

    // ==================== DIRECTIONS (mod 2.9+) ====================

    /** The way to the target of the game's map, above the gauges. */
    var isRouteShown: Boolean
        get() = prefs.getBoolean(KEY_ROUTE, false)
        set(v) = prefs.edit().putBoolean(KEY_ROUTE, v).apply()
    /** A short vibration before each turn. */
    var isRouteBuzz: Boolean
        get() = prefs.getBoolean(KEY_ROUTE_BUZZ, false)
        set(v) = prefs.edit().putBoolean(KEY_ROUTE_BUZZ, v).apply()
    var isRouteWrongWay: Boolean
        get() = prefs.getBoolean(KEY_ROUTE_WRONG_WAY, false)
        set(v) = prefs.edit().putBoolean(KEY_ROUTE_WRONG_WAY, v).apply()
    /** The phone says the turns aloud. */
    var isRouteSpoken: Boolean
        get() = prefs.getBoolean(KEY_ROUTE_VOICE, false)
        set(v) = prefs.edit().putBoolean(KEY_ROUTE_VOICE, v).apply()

    // ==================== LAP TIMES AND BRAKES (mod 2.10+) ====================

    /** The lap times of a race or time trial, above the gauges. */
    var isLapsShown: Boolean
        get() = prefs.getBoolean(KEY_LAPS, false)
        set(v) = prefs.edit().putBoolean(KEY_LAPS, v).apply()
    /** A short vibration for a new best lap. */
    var isLapBuzz: Boolean
        get() = prefs.getBoolean(KEY_LAPS_BUZZ, false)
        set(v) = prefs.edit().putBoolean(KEY_LAPS_BUZZ, v).apply()
    /** How hot the brakes are, at the wheels of the car on the Drift layout. */
    var isBrakeHeatShown: Boolean
        get() = prefs.getBoolean(KEY_BRAKE_HEAT, false)
        set(v) = prefs.edit().putBoolean(KEY_BRAKE_HEAT, v).apply()

    // ==================== DASHBOARD-ONLY MODE ====================

    /** Controls hidden, phone acts as a pure telemetry dashboard. */
    var isDashboardOnly: Boolean
        get() = prefs.getBoolean(KEY_DASHBOARD_ONLY, DEFAULT_DASHBOARD_ONLY)
        set(enabled) = prefs.edit().putBoolean(KEY_DASHBOARD_ONLY, enabled).apply()

    // ==================== 0-100 PERFORMANCE TIMER ====================

    var isPerfTimerEnabled: Boolean
        get() = prefs.getBoolean(KEY_PERF_TIMER, DEFAULT_PERF_TIMER)
        set(enabled) = prefs.edit().putBoolean(KEY_PERF_TIMER, enabled).apply()

    // ==================== ANALOG PEDALS ====================

    /**
     * Pedal value follows finger position instead of on/off. Only useful with
     * the RemoteControlPro mod: the stock game reads each pedal as a button
     * (value > 0.5), so off by default.
     */
    var isAnalogPedals: Boolean
        get() = prefs.getBoolean(KEY_ANALOG_PEDALS, DEFAULT_ANALOG_PEDALS)
        set(enabled) = prefs.edit().putBoolean(KEY_ANALOG_PEDALS, enabled).apply()

    // ==================== DRIVE SCREEN LAYOUT ====================

    /** Which gauge layout the drive screen shows. */
    var dashLayout: DashLayout
        get() = DashLayout.fromKey(prefs.getString(KEY_DASH_LAYOUT, null))
        set(layout) = prefs.edit().putString(KEY_DASH_LAYOUT, layout.key).apply()

    /** Pedals: both on one side (the default), or brake on one side and gas on the other (tilt steering only). */
    var isSplitPedals: Boolean
        get() = prefs.getBoolean(KEY_SPLIT_PEDALS, false)
        set(v) = prefs.edit().putBoolean(KEY_SPLIT_PEDALS, v).apply()

    /** Handbrake key: false = tap on, tap off; true = applied only while held. */
    var isHandbrakeHold: Boolean
        get() = prefs.getBoolean(KEY_HANDBRAKE_HOLD, false)
        set(v) = prefs.edit().putBoolean(KEY_HANDBRAKE_HOLD, v).apply()

    /** Where the horn is: [HORN_KEY] under the wheel, [HORN_HUB] on the wheel's hub, or [HORN_BOTH]. */
    var hornPlace: Int
        get() = prefs.getInt(KEY_HORN_PLACE, HORN_KEY).coerceIn(HORN_KEY, HORN_BOTH)
        set(v) = prefs.edit().putInt(KEY_HORN_PLACE, v.coerceIn(HORN_KEY, HORN_BOTH)).apply()

    var modShowWalk: Boolean
        get() = prefs.getBoolean(KEY_MOD_WALK, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_WALK, v).apply()

    /** Walking screen: sprint by pushing the stick to its edge (default) or with its own key. */
    var isWalkSprintKey: Boolean
        get() = prefs.getBoolean(KEY_WALK_SPRINT_KEY, false)
        set(v) = prefs.edit().putBoolean(KEY_WALK_SPRINT_KEY, v).apply()

    /** Walking screen: the stick on the right, for left-handed players. */
    var isWalkStickRight: Boolean
        get() = prefs.getBoolean(KEY_WALK_STICK_RIGHT, false)
        set(v) = prefs.edit().putBoolean(KEY_WALK_STICK_RIGHT, v).apply()

    /** Walking screen: how far a drag turns the camera, 0.3..3 × the default. */
    var walkLookSpeed: Float
        get() = prefs.getFloat(KEY_WALK_LOOK, 1f).let { if (it.isFinite()) it.coerceIn(0.3f, 3f) else 1f }
        set(v) = prefs.edit().putFloat(KEY_WALK_LOOK, v.coerceIn(0.3f, 3f)).apply()

    var isWalkCrouchToggle: Boolean
        get() = prefs.getBoolean(KEY_WALK_CROUCH_TOGGLE, false)
        set(v) = prefs.edit().putBoolean(KEY_WALK_CROUCH_TOGGLE, v).apply()
    var isWalkInvertLook: Boolean
        get() = prefs.getBoolean(KEY_WALK_INVERT, false)
        set(v) = prefs.edit().putBoolean(KEY_WALK_INVERT, v).apply()
    var isWalkGyroAim: Boolean
        get() = prefs.getBoolean(KEY_WALK_GYRO, false)
        set(v) = prefs.edit().putBoolean(KEY_WALK_GYRO, v).apply()
    var walkShowInteract: Boolean
        get() = prefs.getBoolean(KEY_WALK_INTERACT, true)
        set(v) = prefs.edit().putBoolean(KEY_WALK_INTERACT, v).apply()
    var walkShowView: Boolean
        get() = prefs.getBoolean(KEY_WALK_VIEW, true)
        set(v) = prefs.edit().putBoolean(KEY_WALK_VIEW, v).apply()
    var modShowInteract: Boolean
        get() = prefs.getBoolean(KEY_MOD_INTERACT, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_INTERACT, v).apply()
    var isLookDrag: Boolean
        get() = prefs.getBoolean(KEY_LOOK_DRAG, false)
        set(v) = prefs.edit().putBoolean(KEY_LOOK_DRAG, v).apply()
    /** Turning the phone to aim on foot: 0.3..3 × the default. */
    var walkGyroSpeed: Float
        get() = prefs.getFloat(KEY_WALK_GYRO_SPEED, 1f).let { if (it.isFinite()) it.coerceIn(0.3f, 3f) else 1f }
        set(v) = prefs.edit().putFloat(KEY_WALK_GYRO_SPEED, v.coerceIn(0.3f, 3f)).apply()

    /** Gyro-look smoothing on foot: 0 = raw, 0.35 = default, 0.85 = smoothest. */
    var walkGyroSmoothing: Float
        get() = prefs.getFloat(KEY_WALK_GYRO_SMOOTHING, DEFAULT_WALK_GYRO_SMOOTHING)
            .let { if (it.isFinite()) it.coerceIn(0f, 0.85f) else DEFAULT_WALK_GYRO_SMOOTHING }
        set(v) = prefs.edit().putFloat(KEY_WALK_GYRO_SMOOTHING, v.coerceIn(0f, 0.85f)).apply()

    var modShowMenu: Boolean
        get() = prefs.getBoolean(KEY_MOD_MENU, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_MENU, v).apply()

    var modShowMap: Boolean
        get() = prefs.getBoolean(KEY_MOD_MAP, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_MAP, v).apply()

    /** Which steering wheel the drive screen draws. */
    var wheelStyle: WheelStyle
        get() = WheelStyle.fromKey(prefs.getString(KEY_WHEEL_STYLE, null))
        set(style) = prefs.edit().putString(KEY_WHEEL_STYLE, style.key).apply()

    /** Which pedals it draws. */
    var pedalStyle: PedalStyle
        get() = PedalStyle.fromKey(prefs.getString(KEY_PEDAL_STYLE, null))
        set(style) = prefs.edit().putString(KEY_PEDAL_STYLE, style.key).apply()

    /** Which shifter it draws (with the mod). */
    var shiftStyle: ShiftStyle
        get() = ShiftStyle.fromKey(prefs.getString(KEY_SHIFT_STYLE, null))
        set(style) = prefs.edit().putString(KEY_SHIFT_STYLE, style.key).apply()

    /** Wheel on the right, pedals on the left — for left-handed players. */
    var isMirrored: Boolean
        get() = prefs.getBoolean(KEY_MIRRORED, DEFAULT_MIRRORED)
        set(enabled) = prefs.edit().putBoolean(KEY_MIRRORED, enabled).apply()

    /** Released on-screen wheel follows the car (counter-steers in a slide) instead of snapping to the centre. */
    var isWheelSelfAlign: Boolean
        get() = prefs.getBoolean(KEY_WHEEL_SELF_ALIGN, true)
        set(enabled) = prefs.edit().putBoolean(KEY_WHEEL_SELF_ALIGN, enabled).apply()

    /** How hard the released wheel is pulled back, percent (the force-feedback strength of a wheel set). */
    var wheelReturnPercent: Int
        get() = prefs.getInt(KEY_WHEEL_RETURN, ModProtocol.WHEEL_RETURN_DEFAULT)
            .coerceIn(ModProtocol.WHEEL_RETURN_MIN, ModProtocol.WHEEL_RETURN_MAX)
        set(value) = prefs.edit().putInt(
            KEY_WHEEL_RETURN, value.coerceIn(ModProtocol.WHEEL_RETURN_MIN, ModProtocol.WHEEL_RETURN_MAX),
        ).apply()

    /** On-screen wheel size, percent of the largest that fits (a smaller wheel stays under the thumb). */
    var wheelSizePercent: Int
        get() = prefs.getInt(KEY_WHEEL_SIZE, WHEEL_SIZE_MAX).coerceIn(WHEEL_SIZE_MIN, WHEEL_SIZE_MAX)
        set(value) = prefs.edit().putInt(KEY_WHEEL_SIZE, value.coerceIn(WHEEL_SIZE_MIN, WHEEL_SIZE_MAX)).apply()

    /** Which events vibrate (each its own switch; [isHapticEnabled] turns them all off). */
    var hapticGear: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC_GEAR, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTIC_GEAR, v).apply()
    var hapticImpact: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC_IMPACT, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTIC_IMPACT, v).apply()
    var hapticLanding: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC_LANDING, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTIC_LANDING, v).apply()
    var hapticAbs: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC_ABS, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTIC_ABS, v).apply()
    var hapticTraction: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC_TRACTION, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTIC_TRACTION, v).apply()
    var hapticRedline: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC_REDLINE, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTIC_REDLINE, v).apply()

    // ==================== THEME ====================

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString(KEY_THEME, null))
        set(mode) = prefs.edit().putString(KEY_THEME, mode.key).apply()

    /** Red and green as yellow and blue. */
    var isColorBlind: Boolean
        get() = prefs.getBoolean(KEY_COLOR_BLIND, false)
        set(v) = prefs.edit().putBoolean(KEY_COLOR_BLIND, v).apply()

    // ==================== NEW VERSIONS ====================

    /** Look for a new version once a day and announce it on the main menu. */
    var isUpdateNotice: Boolean
        get() = prefs.getBoolean(KEY_UPDATE_NOTICE, true)
        set(v) = prefs.edit().putBoolean(KEY_UPDATE_NOTICE, v).apply()

    /** The last release seen on GitHub, "3.0.10"; empty = never asked. */
    var latestVersion: String
        get() = prefs.getString(KEY_LATEST_VERSION, "") ?: ""
        set(v) = prefs.edit().putString(KEY_LATEST_VERSION, v).apply()

    /** The list of what is new as GitHub last sent it (see network/News); empty = never. */
    var newsFile: String
        get() = prefs.getString(KEY_NEWS_FILE, "") ?: ""
        set(v) = prefs.edit().putString(KEY_NEWS_FILE, v).apply()

    /** When GitHub last answered, in wall clock milliseconds. */
    var lastUpdateCheck: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        set(v) = prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, v).apply()

    /** The version whose announcement the user closed; the next one is shown again. */
    var hiddenVersion: String
        get() = prefs.getString(KEY_HIDDEN_VERSION, "") ?: ""
        set(v) = prefs.edit().putString(KEY_HIDDEN_VERSION, v).apply()

    // ==================== MOD KEYS ====================

    /** Which RemoteControlPro keys the drive screen shows (they exist only with the mod). */
    var modShowShift: Boolean
        get() = prefs.getBoolean(KEY_MOD_SHIFT, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_SHIFT, v).apply()
    var modShowHandbrake: Boolean
        get() = prefs.getBoolean(KEY_MOD_HANDBRAKE, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_HANDBRAKE, v).apply()
    var modShowHorn: Boolean
        get() = prefs.getBoolean(KEY_MOD_HORN, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_HORN, v).apply()
    var modShowLights: Boolean
        get() = prefs.getBoolean(KEY_MOD_LIGHTS, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_LIGHTS, v).apply()

    var modShowDriveMode: Boolean
        get() = prefs.getBoolean(KEY_MOD_DRIVE_MODE, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_DRIVE_MODE, v).apply()
    var modShow4wd: Boolean
        get() = prefs.getBoolean(KEY_MOD_4WD, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_4WD, v).apply()
    var modShowNitrous: Boolean
        get() = prefs.getBoolean(KEY_MOD_NITROUS, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_NITROUS, v).apply()
    var modShowDoors: Boolean
        get() = prefs.getBoolean(KEY_MOD_DOORS, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_DOORS, v).apply()

    var modShowLowRange: Boolean
        get() = prefs.getBoolean(KEY_MOD_LOW_RANGE, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_LOW_RANGE, v).apply()
    var modShowDiffLock: Boolean
        get() = prefs.getBoolean(KEY_MOD_DIFF_LOCK, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_DIFF_LOCK, v).apply()
    var modShowCamera: Boolean
        get() = prefs.getBoolean(KEY_MOD_CAMERA, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_CAMERA, v).apply()
    var modShowGearbox: Boolean
        get() = prefs.getBoolean(KEY_MOD_GEARBOX, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_GEARBOX, v).apply()
    var modShowReset: Boolean
        get() = prefs.getBoolean(KEY_MOD_RESET, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_RESET, v).apply()
    var modShowPause: Boolean
        get() = prefs.getBoolean(KEY_MOD_PAUSE, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_PAUSE, v).apply()
    var modShowClutch: Boolean
        get() = prefs.getBoolean(KEY_MOD_CLUTCH, false)
        set(v) = prefs.edit().putBoolean(KEY_MOD_CLUTCH, v).apply()
    var modShowSlowMo: Boolean
        get() = prefs.getBoolean(KEY_MOD_SLOW_MO, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_SLOW_MO, v).apply()
    var modShowCruise: Boolean
        get() = prefs.getBoolean(KEY_MOD_CRUISE, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_CRUISE, v).apply()
    var modShowStart: Boolean
        get() = prefs.getBoolean(KEY_MOD_START, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_START, v).apply()

    /** The button that says how much of the car is broken and opens the damage screen. */
    var modShowDamage: Boolean
        get() = prefs.getBoolean(KEY_MOD_DAMAGE, true)
        set(v) = prefs.edit().putBoolean(KEY_MOD_DAMAGE, v).apply()

    /** The phone's volume keys shift up and down on the drive screen. */
    var isVolumeShift: Boolean
        get() = prefs.getBoolean(KEY_VOLUME_SHIFT, false)
        set(v) = prefs.edit().putBoolean(KEY_VOLUME_SHIFT, v).apply()

    fun isModKeyShown(key: String): Boolean = prefs.getBoolean(key, true)
    fun setModKeyShown(key: String, shown: Boolean) = prefs.edit().putBoolean(key, shown).apply()

    /** KEY_MOD_* switches that are on only because a driving preset needed them. */
    var presetShownKeys: Set<String>
        get() = prefs.getStringSet(KEY_PRESET_SHOWN_KEYS, null)?.toSet() ?: emptySet()
        set(keys) = prefs.edit().putStringSet(KEY_PRESET_SHOWN_KEYS, keys).apply()

    /** The settings a driving preset decides, as one value. */
    var presetSetup: PresetSetup
        get() = PresetSetup(
            dash = dashLayout, wheel = wheelStyle, pedals = pedalStyle, shifter = shiftStyle, selfAlign = isWheelSelfAlign, wheelReturnPercent = wheelReturnPercent,
            handbrakeHold = isHandbrakeHold, perfTimer = isPerfTimerEnabled, gForce = showGForce,
        )
        set(setup) {
            dashLayout = setup.dash
            wheelStyle = setup.wheel
            pedalStyle = setup.pedals
            shiftStyle = setup.shifter
            isWheelSelfAlign = setup.selfAlign
            wheelReturnPercent = setup.wheelReturnPercent
            isHandbrakeHold = setup.handbrakeHold
            isPerfTimerEnabled = setup.perfTimer
            showGForce = setup.gForce
        }

    /** [listener] is held weakly by Android: the caller keeps the reference and unregisters it. */
    fun addListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)
    fun removeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    /** Custom display order of game-page mod keys; unknown entries dropped, missing ones appended. */
    var gameKeyOrder: List<String>
        get() {
            val saved = prefs.getString(KEY_GAME_KEY_ORDER, null)
                ?.split(',')?.map { it.trim() }?.filter { it in DEFAULT_GAME_KEY_ORDER }
                ?: emptyList()
            val seen = LinkedHashSet(saved)
            seen.addAll(DEFAULT_GAME_KEY_ORDER)
            return seen.toList()
        }
        set(order) {
            val clean = order.filter { it in DEFAULT_GAME_KEY_ORDER }.distinct()
            prefs.edit().putString(KEY_GAME_KEY_ORDER, clean.joinToString(",")).apply()
        }

    /**
     * Where everything on the drive screen stands. The free places are kept twice, because with
     * [split] pedals there is no wheel on the screen and the pedals stand on both sides.
     */
    fun arrangement(split: Boolean) = DriveArrangement(
        slots = KeySlots.parse(prefs.getString(KEY_KEY_SLOTS, null)),
        gameOrder = gameKeyOrder,
        mirrored = isMirrored,
        swapped = prefs.getBoolean(KEY_PARTS_SWAPPED, false),
        wheelPercent = wheelSizePercent,
        brakePercent = prefs.getInt(KEY_BRAKE_SIZE, 100).coerceIn(PEDAL_SIZE_MIN, PEDAL_SIZE_MAX),
        gasPercent = prefs.getInt(KEY_GAS_SIZE, 100).coerceIn(PEDAL_SIZE_MIN, PEDAL_SIZE_MAX),
        free = isFreeLayout,
        places = FreeLayout.parse(prefs.getString(if (split) KEY_FREE_PLACES_SPLIT else KEY_FREE_PLACES, null)),
    )

    /** The parts stand where the player put them, so left-handed and the wheel's size mean nothing. */
    val isFreeLayout: Boolean get() = prefs.getBoolean(KEY_FREE_LAYOUT, false)

    fun saveArrangement(a: DriveArrangement, split: Boolean) {
        isMirrored = a.mirrored
        wheelSizePercent = a.wheelPercent
        gameKeyOrder = a.gameOrder
        prefs.edit()
            .putString(KEY_KEY_SLOTS, a.slots?.let(KeySlots::write))
            .putBoolean(KEY_PARTS_SWAPPED, a.swapped)
            .putInt(KEY_BRAKE_SIZE, a.brakePercent)
            .putInt(KEY_GAS_SIZE, a.gasPercent)
            .putBoolean(KEY_FREE_LAYOUT, a.free)
            .putString(if (split) KEY_FREE_PLACES_SPLIT else KEY_FREE_PLACES, a.places.takeIf { it.isNotEmpty() }?.let(FreeLayout::write))
            .apply()
    }

    /** Connect by itself when the USB cable network comes up on the main menu (needs the mod). */
    var isUsbAutoConnect: Boolean
        get() = prefs.getBoolean(KEY_USB_AUTO_CONNECT, true)
        set(v) = prefs.edit().putBoolean(KEY_USB_AUTO_CONNECT, v).apply()

    /** Name of the PC the mod reported last time (empty when we only know its IP). */
    var lastPcName: String
        get() = prefs.getString(KEY_LAST_PC_NAME, "") ?: ""
        set(name) = prefs.edit().putString(KEY_LAST_PC_NAME, name).apply()

    /** Version of the mod we last connected to; empty = never seen. */
    var lastModVersion: String
        get() = prefs.getString(KEY_LAST_MOD_VERSION, "") ?: ""
        set(v) = prefs.edit().putString(KEY_LAST_MOD_VERSION, v).apply()

    /** Forgets everything: each setting reads its default again and no PC is saved. */
    fun resetAll() = prefs.edit().clear().apply()

    fun backup(): String = SettingsBackup.write(prefs)
    fun restore(text: String): Boolean = SettingsBackup.read(text, prefs)

    // ==================== NETWORK ====================

    var lastIP: String
        get() = prefs.getString(KEY_LAST_IP, "") ?: ""
        set(ip) = prefs.edit().putString(KEY_LAST_IP, ip).apply()

    companion object {
        private const val PREFS_NAME = "BeamNGRemoteSettings"

        // Setting keys
        const val KEY_CONTROL_TYPE = "control_type"
        const val KEY_STEERING_LOCK = "steering_lock_deg"
        const val KEY_STEERING_SPEED_LIMIT = "steering_speed_limit"
        const val KEY_FULL_LOCK_SECONDS = "full_lock_seconds"
        const val KEY_WHEEL_TURNS = "wheel_turns"
        const val KEY_WHEEL_TURN_DEG = "wheel_turn_deg"
        const val KEY_WHEEL_MOUNTED = "wheel_mounted"
        const val KEY_PEDAL_PHONE = "pedal_phone"
        const val KEY_BOARD_MIDDLE = "board_middle_deg"
        const val KEY_BOARD_GAS = "board_gas_deg"
        const val KEY_BOARD_BRAKE = "board_brake_deg"
        const val KEY_BOARD_GAS_FEEL = "board_gas_feel"
        const val KEY_BOARD_BRAKE_FEEL = "board_brake_feel"
        const val KEY_BOARD_REST = "board_rest_percent"
        const val KEY_MOUNT_STRAIGHT = "mount_straight_deg"
        const val KEY_MOUNT_KEYS = "mount_keys"
        const val KEY_MOUNT_LIGHT = "mount_light"
        const val KEY_MOUNT_LIGHT_PERCENT = "mount_light_percent"
        const val KEY_USE_METRIC = "use_metric"
        const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        const val KEY_HAPTIC_GEAR = "haptic_gear"
        const val KEY_HAPTIC_IMPACT = "haptic_impact"
        const val KEY_HAPTIC_LANDING = "haptic_landing"
        const val KEY_HAPTIC_ABS = "haptic_abs"
        const val KEY_HAPTIC_TRACTION = "haptic_traction"
        const val KEY_HAPTIC_REDLINE = "haptic_redline"
        const val KEY_LAST_IP = "last_ip"
        const val KEY_USB_AUTO_CONNECT = "usb_auto_connect"
        const val KEY_DEAD_ZONE = "dead_zone"
        const val KEY_TILT_SENSOR_GAP = "tilt_sensor_gap"
        const val KEY_TILT_AUTO_LEARN = "tilt_auto_learn"
        const val KEY_TILT_INTRO_SEEN = "tilt_intro_seen"
        const val KEY_STEERING_SMOOTHING = "steering_smoothing"
        const val KEY_SHOW_GFORCE = "show_gforce"
        const val KEY_DASHBOARD_ONLY = "dashboard_only"
        const val KEY_PERF_TIMER = "perf_timer"
        const val KEY_ANALOG_PEDALS = "analog_pedals"
        const val KEY_DASH_LAYOUT = "dash_layout"
        const val KEY_MIRRORED = "mirrored_layout"
        const val KEY_WHEEL_SELF_ALIGN = "wheel_self_align"
        const val KEY_WHEEL_STYLE = "wheel_style"
        const val KEY_PEDAL_STYLE = "pedal_style"
        const val KEY_SHIFT_STYLE = "shift_style"
        const val KEY_WHEEL_SIZE = "wheel_size_percent"
        const val WHEEL_SIZE_MIN = 60
        const val WHEEL_SIZE_MAX = 100
        const val KEY_SPLIT_PEDALS = "split_pedals"
        const val KEY_HANDBRAKE_HOLD = "handbrake_hold"
        const val KEY_HORN_PLACE = "horn_place"
        const val KEY_MOD_MAP = "mod_show_map"
        const val KEY_MOD_WALK = "mod_show_walk"
        const val KEY_MOD_MENU = "mod_show_menu"
        const val KEY_WALK_SPRINT_KEY = "walk_sprint_key"
        const val KEY_WALK_LOOK = "walk_look_speed"
        const val KEY_WALK_STICK_RIGHT = "walk_stick_right"
        const val KEY_WALK_CROUCH_TOGGLE = "walk_crouch_toggle"
        const val KEY_WALK_INVERT = "walk_invert_look"
        const val KEY_WALK_GYRO = "walk_gyro_aim"
        const val KEY_WALK_INTERACT = "walk_show_interact"
        const val KEY_WALK_VIEW = "walk_show_view"
        const val KEY_MOD_INTERACT = "mod_show_interact"
        const val KEY_LOOK_DRAG = "look_drag_gauges"
        const val KEY_WALK_GYRO_SPEED = "walk_gyro_speed"
        const val KEY_WALK_GYRO_SMOOTHING = "walk_gyro_smoothing"
        const val HORN_KEY = 0
        const val HORN_HUB = 1
        const val HORN_BOTH = 2
        const val KEY_WHEEL_RETURN = "wheel_return_percent"
        const val KEY_THEME = "theme_mode"
        const val KEY_COLOR_BLIND = "color_blind"
        const val KEY_UPDATE_NOTICE = "update_notice"
        const val KEY_LATEST_VERSION = "latest_version"
        const val KEY_NEWS_FILE = "news_file"
        const val KEY_LAST_UPDATE_CHECK = "last_update_check"
        const val KEY_HIDDEN_VERSION = "hidden_version"
        const val KEY_VOLUME_SHIFT = "volume_key_shift"
        const val KEY_MOD_SHIFT = "mod_show_shift"
        const val KEY_MOD_HANDBRAKE = "mod_show_handbrake"
        const val KEY_MOD_HORN = "mod_show_horn"
        const val KEY_MOD_LIGHTS = "mod_show_lights"
        const val KEY_MOD_DRIVE_MODE = "mod_show_drive_mode"
        const val KEY_MOD_4WD = "mod_show_4wd"
        const val KEY_MOD_NITROUS = "mod_show_nitrous"
        const val KEY_MOD_DOORS = "mod_show_doors"
        const val KEY_MOD_LOW_RANGE = "mod_show_low_range"
        const val KEY_MOD_DIFF_LOCK = "mod_show_diff_lock"
        const val KEY_MOD_CAMERA = "mod_show_camera"
        const val KEY_MOD_GEARBOX = "mod_show_gearbox"
        const val KEY_MOD_RESET = "mod_show_reset"
        const val KEY_MOD_PAUSE = "mod_show_pause"
        const val KEY_MOD_CLUTCH = "mod_show_clutch"
        const val KEY_MOD_SLOW_MO = "mod_show_slow_mo"
        const val KEY_MOD_CRUISE = "mod_show_cruise"
        const val KEY_MOD_START = "mod_show_start"
        const val KEY_MOD_DAMAGE = "mod_show_damage"
        const val KEY_ROUTE = "route_shown"
        const val KEY_ROUTE_BUZZ = "route_buzz"
        const val KEY_ROUTE_WRONG_WAY = "route_wrong_way"
        const val KEY_ROUTE_VOICE = "route_voice"
        const val KEY_LAPS = "lap_times"
        const val KEY_LAPS_BUZZ = "lap_times_buzz"
        const val KEY_BRAKE_HEAT = "brake_heat"
        const val KEY_GAME_KEY_ORDER = "game_key_order"
        const val KEY_KEY_SLOTS = "key_slots"
        const val KEY_PARTS_SWAPPED = "parts_swapped"
        const val KEY_BRAKE_SIZE = "brake_size_percent"
        const val KEY_GAS_SIZE = "gas_size_percent"
        const val KEY_FREE_LAYOUT = "free_layout"
        const val KEY_FREE_PLACES = "free_places"
        const val KEY_FREE_PLACES_SPLIT = "free_places_split"
        const val PEDAL_SIZE_MIN = 60
        const val PEDAL_SIZE_MAX = 125
        const val KEY_PRESET_SHOWN_KEYS = "preset_shown_keys"

        // Stable IDs for reorderable game-page keys.
        const val GAME_KEY_MENU = "menu"
        const val GAME_KEY_CAMERA = "camera"
        const val GAME_KEY_GEARBOX = "gearbox"
        const val GAME_KEY_RESET = "reset"
        const val GAME_KEY_PAUSE = "pause"
        const val GAME_KEY_SLOW_MO = "slow_mo"
        const val GAME_KEY_CRUISE = "cruise"
        const val GAME_KEY_MAP = "map"
        const val GAME_KEY_WALK = "walk"
        const val GAME_KEY_INTERACT = "interact"

        val DEFAULT_GAME_KEY_ORDER = listOf(
            GAME_KEY_MENU, GAME_KEY_CAMERA, GAME_KEY_GEARBOX, GAME_KEY_RESET,
            GAME_KEY_PAUSE, GAME_KEY_SLOW_MO, GAME_KEY_CRUISE,
            GAME_KEY_MAP, GAME_KEY_WALK, GAME_KEY_INTERACT,
        )
        const val KEY_LAST_PC_NAME = "last_pc_name"
        const val KEY_LAST_MOD_VERSION = "last_mod_version"

        // Control types
        const val CONTROL_GYROSCOPE = 0
        const val CONTROL_BUTTONS = 1
        const val CONTROL_SLIDER = 2

        // Defaults
        private const val DEFAULT_CONTROL_TYPE = CONTROL_GYROSCOPE
        private const val DEFAULT_STEERING_LOCK = 70f
        val WHEEL_TURN_CHOICES = listOf(180, 270, 360, 450, 0)
        const val DEFAULT_WHEEL_TURN_DEG = 360
        const val MOUNT_LIGHT_MIN = 70
        const val MOUNT_LIGHT_MAX = 98

        const val PEDAL_PHONE_OFF = 0
        const val PEDAL_PHONE_HAND = 1
        const val PEDAL_PHONE_FOOT = 2
        const val BOARD_REST_MIN = 5
        const val BOARD_REST_MAX = 30
        const val DEFAULT_BOARD_REST = 15
        const val FULL_LOCK_SECONDS_MIN = 0.3f
        const val FULL_LOCK_SECONDS_MAX = 3f
        private const val DEFAULT_FULL_LOCK_SECONDS = 0.8f
        private const val DEFAULT_USE_METRIC = true
        private const val DEFAULT_HAPTIC_ENABLED = true
        private const val DEFAULT_ANALOG_PEDALS = false
        private const val DEFAULT_MIRRORED = false
        private const val DEFAULT_DEAD_ZONE = 3.0f
        private const val DEFAULT_STEERING_SMOOTHING = 0.5f
        private const val DEFAULT_WALK_GYRO_SMOOTHING = 0.35f
        private const val DEFAULT_DASHBOARD_ONLY = false
        private const val DEFAULT_PERF_TIMER = false

        @Volatile
        private var instance: SettingsManager? = null

        @JvmStatic
        @Synchronized
        fun getInstance(context: Context): SettingsManager =
            instance ?: SettingsManager(context).also { instance = it }
    }
}
