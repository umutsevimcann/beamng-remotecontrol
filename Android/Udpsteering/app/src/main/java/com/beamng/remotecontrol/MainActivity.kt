package com.beamng.remotecontrol

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.SystemClock
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.beamng.remotecontrol.input.ButtonInputHandler
import com.beamng.remotecontrol.input.GyroscopeInputHandler
import com.beamng.remotecontrol.input.InputHandlerFactory
import com.beamng.remotecontrol.input.PedalBoard
import com.beamng.remotecontrol.input.PedalRocker
import com.beamng.remotecontrol.input.SliderInputHandler
import com.beamng.remotecontrol.input.SteeringInputHandler
import com.beamng.remotecontrol.network.NetworkUtils
import com.beamng.remotecontrol.network.UdpDiscovery
import com.beamng.remotecontrol.protocol.BrakeHeat
import com.beamng.remotecontrol.protocol.CarLive
import com.beamng.remotecontrol.protocol.LapInfo
import com.beamng.remotecontrol.protocol.LapWatch
import com.beamng.remotecontrol.protocol.CarPictureInfo
import com.beamng.remotecontrol.protocol.CarPlaceOnMap
import com.beamng.remotecontrol.protocol.DamageReport
import com.beamng.remotecontrol.protocol.RoadShape
import com.beamng.remotecontrol.protocol.RouteInfo
import com.beamng.remotecontrol.protocol.RouteTalk
import com.beamng.remotecontrol.protocol.TurnAlert
import com.beamng.remotecontrol.protocol.CarPictureLoader
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.feedback.HapticEngine
import com.beamng.remotecontrol.feedback.RouteSpeaker
import com.beamng.remotecontrol.input.GyroLook
import com.beamng.remotecontrol.input.GyroLookSmoother
import com.beamng.remotecontrol.input.TiltLook
import com.beamng.remotecontrol.input.hasOnlyAccelerometer
import com.beamng.remotecontrol.input.sidewaysDegrees
import com.beamng.remotecontrol.protocol.MotionPacket
import com.beamng.remotecontrol.protocol.SelfAlign
import com.beamng.remotecontrol.protocol.Ports
import com.beamng.remotecontrol.protocol.Receivepacket
import com.beamng.remotecontrol.protocol.Sendpacket
import com.beamng.remotecontrol.protocol.SteeringCurve
import com.beamng.remotecontrol.settings.DriveArrangement
import com.beamng.remotecontrol.settings.MountKey
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.AppLanguage
import com.beamng.remotecontrol.ui.dash.CarView
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.dash.RpmScale
import com.beamng.remotecontrol.ui.dash.RpmScaleTracker
import com.beamng.remotecontrol.ui.drive.BoardPedals
import com.beamng.remotecontrol.ui.drive.BoardReading
import com.beamng.remotecontrol.ui.drive.ConnectionBanner
import com.beamng.remotecontrol.ui.drive.HandPedals
import com.beamng.remotecontrol.ui.drive.MenuPad
import com.beamng.remotecontrol.ui.drive.PlayerTagOverlay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.beamng.remotecontrol.ui.drive.WalkScreen
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.GuideChapter
import com.beamng.remotecontrol.ui.drive.DriveScreen
import com.beamng.remotecontrol.ui.drive.ModControls
import com.beamng.remotecontrol.ui.drive.MountedLook
import com.beamng.remotecontrol.ui.drive.MountedScreen
import com.beamng.remotecontrol.ui.drive.TurnFrame
import com.beamng.remotecontrol.ui.drive.WHEEL_LOCK_DEG
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.settings.BoardWizard
import com.beamng.remotecontrol.ui.theme.RemoteTheme

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    // Compose-observed state
    private val telemetry = TelemetryUiState()
    private var controlType by mutableIntStateOf(SettingsManager.CONTROL_GYROSCOPE)
    private var dashboardOnly by mutableStateOf(false)
    private var metricUnits by mutableStateOf(true)
    private var perfTimer by mutableStateOf(false)
    private var showGForce by mutableStateOf(false)
    private var analogPedals by mutableStateOf(false)
    private var dashLayout by mutableStateOf(DashLayout.MODERN)
    private var mirrored by mutableStateOf(false)
    private val rpmScaleTracker = RpmScaleTracker() // UI thread only

    // RemoteControlPro mod link (null modInfo = stock game, none of this is used)
    private var modLinked by mutableStateOf(false)
    private var modShowShift by mutableStateOf(true)
    private var modShowHandbrake by mutableStateOf(true)
    private var modShowHorn by mutableStateOf(true)
    private var modShowLights by mutableStateOf(true)
    private var modShowDriveMode by mutableStateOf(true)
    private var modShow4wd by mutableStateOf(true)
    private var modShowNitrous by mutableStateOf(true)
    private var modShowDoors by mutableStateOf(true)
    private var modShowLowRange by mutableStateOf(true)
    private var modShowDiffLock by mutableStateOf(true)
    private var modShowCamera by mutableStateOf(true)
    private var modShowGearbox by mutableStateOf(true)
    private var modShowReset by mutableStateOf(true)
    private var modShowPause by mutableStateOf(true)
    private var modShowMap by mutableStateOf(true)
    private var modShowWalk by mutableStateOf(true)
    private var modShowClutch by mutableStateOf(false)
    private var modShowSlowMo by mutableStateOf(true)
    private var modShowCruise by mutableStateOf(true)
    private var modShowStart by mutableStateOf(true)
    private var modShowDamage by mutableStateOf(true)
    private var damageOpen by mutableStateOf(false) // the damage screen covers the gauges
    private var routeShown by mutableStateOf(false)
    private var roadOpen by mutableStateOf(false) // the road ahead covers the gauges
    @Volatile private var lapsShown = false
    private var lapsOpen by mutableStateOf(false) // the list of laps covers the gauges
    private var lapBuzz = false
    private val lapWatch = LapWatch() // UI thread only
    @Volatile private var brakesShown = false
    private var routeBuzz = false
    private var routeWrongWay = false
    private val turnAlert = TurnAlert() // UI thread only
    private val routeTalk = RouteTalk() // UI thread only
    private var speaker: RouteSpeaker? = null
    private var volumeBits = 0 // shift bits held by the volume keys
    private var modHasStartKey = false // the linked mod is 2.7+
    private var modHasExtraKeys = false // the linked mod is 2.6+
    private var arrangement by mutableStateOf(DriveArrangement())
    private var modHasMapKey = false // the linked mod is 2.3+
    private var splitPedals by mutableStateOf(false)
    private var handbrakeHold by mutableStateOf(false)
    private var hornPlace by mutableIntStateOf(SettingsManager.HORN_KEY)
    private var modHasGameKeys = false // the linked mod is 2.2+
    private var modHasVehicleKeys = false // the linked mod is 2.1+
    private var modFeatures by mutableStateOf<Int?>(null)
    private var handbrakeOn by mutableStateOf(false)
    private var wheelLockDeg by mutableFloatStateOf(WHEEL_LOCK_DEG)

    /** The phone is turned like a real wheel, over whole turns, and this is its full lock. */
    private var wheelTurns by mutableStateOf(false)
    /** Non-null: the phone is fixed to a wheel and shows [MountedScreen]. */
    private var mountedLook by mutableStateOf<MountedLook?>(null)
    private var straightSet by mutableStateOf(false)
    private var turnLockDeg by mutableFloatStateOf(WHEEL_LOCK_DEG)

    /** Not off = this phone is only gas and brake; another device steers and has all the keys. */
    private var pedalPhone by mutableIntStateOf(SettingsManager.PEDAL_PHONE_OFF)
    @Volatile private var pedalBoard: PedalBoard? = null
    private var teachingBoard by mutableStateOf(false)
    private val boardReading = object : BoardReading {
        override val state get() = pedalBoard?.state ?: PedalRocker.State.LIFTED
        override val level get() = pedalBoard?.level ?: 0f
        override val gasOnRight get() = pedalBoard?.gasOnRight ?: true
    }

    // sensorLandscape would turn the picture round at half a turn of the wheel.
    private val holdScreen = Runnable { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED }
    private var wheelSelfAlign by mutableStateOf(true)
    private var wheelStyle by mutableStateOf(WheelStyle.SPORT)
    private var pedalStyle by mutableStateOf(PedalStyle.SPORT)
    private var shiftStyle by mutableStateOf(ShiftStyle.LEVER)
    private var wheelSizePercent by mutableIntStateOf(SettingsManager.WHEEL_SIZE_MAX)
    private var modRpmScale: RpmScale? = null // UI thread only
    // Written on the UI thread, read by the sender coroutine.
    @Volatile private var handbrakeValue = 0f
    @Volatile private var clutchValue = 0f
    @Volatile private var modButtons = 0
    // Real disconnect detection: shown as a small top banner after ~6 s without replies.
    private var linkLostBanner by mutableStateOf(false)
    @Volatile private var lastModReplyMs = 0L
    /** Without the mod: when the PC last sent anything. 0 = never, then its silence means nothing. */
    @Volatile private var lastGameReplyMs = 0L
    // Menu pad (mod 2.4+): the phone steers the game's menus.
    @Volatile private var menuButtons = 0
    private var menuPad by mutableStateOf(false)
    private var modHasMenuKeys = false
    private var modShowMenu by mutableStateOf(true)
    // Force-feedback wheel (mod 2.2+): the game turns the wheel while no finger holds it.
    @Volatile private var modHasWheelFeedback = false
    @Volatile private var wheelHeld = false
    @Volatile private var wheelReturnPercent = ModProtocol.WHEEL_RETURN_DEFAULT

    // On foot (mod 2.3+): the walking screen replaces the drive screen.
    private var walking by mutableStateOf(false)
    // Split screen (mod 2.5): the player this phone drives; null outside split screen.
    private var playerTag by mutableStateOf<ModProtocol.PlayerTag?>(null)
    @Volatile private var walkingNow = false
    @Volatile private var stickX = 0f
    @Volatile private var stickY = 0f
    @Volatile private var stickSprint = false
    @Volatile private var sprintKey = false
    private var walkSprintKey by mutableStateOf(false)
    private var walkStickRight by mutableStateOf(false)
    private var walkCrouchToggle by mutableStateOf(false)
    private var walkShowInteract by mutableStateOf(true)
    private var walkShowView by mutableStateOf(true)
    private var modShowInteract by mutableStateOf(true)
    private var lookDrag by mutableStateOf(false)
    private var walkInvertLook = false
    private var walkGyroAim = false
    private var walkGyroSpeed = 1f
    private var walkGyroSmoothing = 0.35f
    private val gyroSmoother = GyroLookSmoother()
    private val tiltLook = TiltLook()
    private var tiltGap = 0f
    // Aim by turning the phone on foot: gravity says which way is up.
    private val gravityNow = FloatArray(3)
    private var lastGyroNs = 0L
    private var gyroListening = false
    @Volatile private var walkLookSpeed = 1f
    // Look drag waiting for the next packet; written on the UI thread, taken by the sender.
    private val lookLock = Any()
    private var lookPendingX = 0f
    private var lookPendingY = 0f
    @Volatile private var wheelFeedbackWanted = false // on-screen wheel + the setting
    @Volatile private var gameWheelAngle = 0f
    @Volatile private var gameWheelAngleMs = 0L

    // 0-100 timer state machine (UI thread only)
    private var timerArmed = false
    private var timerStartMs = 0L

    // Thread-safe control values (written UI thread, read sender coroutine)
    @Volatile private var thrpushed = 0f
    @Volatile private var brpushed = 0f

    // Networking (coroutine jobs on lifecycleScope, IO dispatcher)
    private val sendingTimeout = 10L // 100Hz for responsive controls
    private var senderJob: Job? = null
    private var receiverJob: Job? = null
    // Written on IO (receiver coroutines), read on main (stopUdpTasks).
    @Volatile private var receiverSocket: DatagramSocket? = null
    private var hostAddress: InetAddress? = null

    // Modular Input System
    private lateinit var settingsManager: SettingsManager
    @Volatile private var steeringInputHandler: SteeringInputHandler? = null

    // Haptic Feedback
    private var vibrator: Vibrator? = null
    private val hapticEngine = HapticEngine()
    private var haptics: HapticEngine.Options? = null

    // Drift indicator (MotionSim protocol, optional second stream)
    private var motionJob: Job? = null
    @Volatile private var motionSocket: DatagramSocket? = null

    // The app language this instance was built with (see AppLanguage.apply).
    private var builtLanguage = ""

    /**
     * The volume keys as shift paddles. Off this screen, on foot, in the menu pad and on a
     * phone that only shows gauges they change the volume as always.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val bit = volumeKeyBit(keyCode)
        if (bit == 0 || !settingsManager.isVolumeShift || !modLinked || walking || menuPad || dashboardOnly || isPedals) return super.onKeyDown(keyCode, event)
        // A held key repeats; the game must see one press.
        if (event.repeatCount == 0) {
            volumeBits = volumeBits or bit
            modButtons = modButtons or bit
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val bit = volumeKeyBit(keyCode)
        if (volumeBits and bit == 0) return super.onKeyUp(keyCode, event)
        volumeBits = volumeBits and bit.inv()
        // On foot the same bits jump and crouch, and that screen has cleared them itself.
        if (!walking) modButtons = modButtons and bit.inv()
        return true
    }

    private fun volumeKeyBit(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP -> ModProtocol.BUTTON_SHIFT_UP
        KeyEvent.KEYCODE_VOLUME_DOWN -> ModProtocol.BUTTON_SHIFT_DOWN
        else -> 0
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus) {
            hideSystemUI()
        }
        super.onWindowFocusChanged(hasFocus)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as RemoteControlApplication).usbAutoHold = true
        builtLanguage = AppLanguage.requestedTags()
        volumeControlStream = AudioManager.STREAM_MUSIC // the spoken directions

        hideSystemUI()

        // Validate host address - must be set via QR scan before reaching here
        hostAddress = (application as RemoteControlApplication).hostAddress
        if (hostAddress == null) {
            Toast.makeText(this, getString(R.string.toast_no_connection), Toast.LENGTH_LONG).show()
            finish()
            return
        }

        settingsManager = SettingsManager.getInstance(this)
        val modInfo = (application as RemoteControlApplication).modInfo
        modLinked = modInfo != null
        modHasVehicleKeys = modInfo?.hasVehicleKeys == true
        modHasWheelFeedback = modInfo?.hasWheelFeedback == true
        modHasGameKeys = modInfo?.hasGameKeys == true
        modHasMapKey = modInfo?.hasMapKey == true
        modHasMenuKeys = modInfo?.hasMenuKeys == true
        modHasExtraKeys = modInfo?.hasExtraKeys == true
        modHasStartKey = modInfo?.hasStartKey == true
        // A latched handbrake survives the language rebuild (onResume drops it
        // again if the key was hidden or switched to hold meanwhile).
        if (modLinked && savedInstanceState?.getBoolean(STATE_HANDBRAKE_ON) == true) {
            handbrakeOn = true
            handbrakeValue = 1f
        }
        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            RemoteTheme(forceDark = dashLayout == DashLayout.CABIN) {
              Box(Modifier.fillMaxSize()) {
                val openSettings = { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
                val openGuide = {
                    startActivity(Intent(this@MainActivity, SetupGuideActivity::class.java).putExtra(SetupGuideActivity.EXTRA_CHAPTER, GuideChapter.DASHBOARD.name))
                }
                if (pedalPhone == SettingsManager.PEDAL_PHONE_HAND) {
                    // Getting in or out lets go of the pedals; a new screen then shows them released.
                    key(walking) {
                        HandPedals(telemetry.connected, modLinked, pedalStyle, { thrpushed = it }, { brpushed = it }, openSettings, openGuide)
                    }
                } else if (pedalPhone == SettingsManager.PEDAL_PHONE_FOOT) {
                    if (teachingBoard) BoardWizard(settingsManager) {
                        teachingBoard = false
                        pedalBoard?.start()
                    } else BoardPedals(
                        telemetry.connected, modLinked, boardReading,
                        onTeach = {
                            // Nothing may reach the car while the player tries how far the pedals go.
                            pedalBoard?.stop()
                            teachingBoard = true
                        },
                        openSettings, openGuide,
                    )
                } else if (modLinked && menuPad && !dashboardOnly) {
                    MenuPad(
                        connected = telemetry.connected,
                        onMenu = { bit, pressed ->
                            menuButtons = if (pressed) menuButtons or bit else menuButtons and bit.inv()
                        },
                        onClose = {
                            menuButtons = 0
                            menuPad = false
                        },
                    )
                } else if (modLinked && walking && !dashboardOnly) {
                    WalkScreen(
                        connected = telemetry.connected,
                        sprintOnEdge = !walkSprintKey,
                        stickOnRight = walkStickRight,
                        crouchToggle = walkCrouchToggle,
                        showInteract = walkShowInteract,
                        showView = walkShowView,
                        showMap = modShowMap && modHasMapKey,
                        onStick = { x, y, sprint ->
                            stickX = x
                            stickY = y
                            stickSprint = sprint
                        },
                        onLook = { dx, dy -> addLook(dx * LOOK_UNITS_PER_DP * walkLookSpeed, dy * LOOK_UNITS_PER_DP * walkLookSpeed) },
                        onButton = { bit, pressed ->
                            modButtons = if (pressed) modButtons or bit else modButtons and bit.inv()
                        },
                        onSprintKey = { pressed -> sprintKey = pressed },
                        onOpenSettings = {
                            startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                        },
                        onOpenGuide = {
                            startActivity(Intent(this@MainActivity, SetupGuideActivity::class.java).putExtra(SetupGuideActivity.EXTRA_CHAPTER, GuideChapter.DASHBOARD.name))
                        },
                    )
                } else {
                val modControls = if (modLinked) {
                    ModControls(
                        showShift = modShowShift, showHandbrake = modShowHandbrake,
                        showHorn = modShowHorn && hornPlace != SettingsManager.HORN_HUB, showLights = modShowLights,
                        showDriveMode = modShowDriveMode && modHasVehicleKeys,
                        show4wd = modShow4wd && modHasVehicleKeys,
                        showNitrous = modShowNitrous && modHasVehicleKeys,
                        showDoors = modShowDoors && modHasVehicleKeys,
                        showLowRange = modShowLowRange && modHasVehicleKeys,
                        showDiffLock = modShowDiffLock && modHasVehicleKeys,
                        showCamera = modShowCamera && modHasGameKeys,
                        showGearbox = modShowGearbox && modHasGameKeys,
                        // Reset has been in the mod's inputmap since 2.0.
                        showReset = modShowReset,
                        showPause = modShowPause && modHasGameKeys,
                        showMap = modShowMap && modHasMapKey,
                        // Walking mode came in the same mod release as the map key.
                        showWalk = modShowWalk && modHasMapKey,
                        showInteract = modShowInteract && modHasMapKey,
                        showMenu = modShowMenu && modHasMenuKeys,
                        showSlowMo = modShowSlowMo && modHasExtraKeys,
                        showCruise = modShowCruise && modHasExtraKeys,
                        showStart = modShowStart && modHasStartKey,
                        showClutch = modShowClutch,
                        gameKeyOrder = arrangement.gameOrder,
                        slots = arrangement.slots,
                        onMenuPad = { openMenuPad() },
                        handbrakeHold = handbrakeHold,
                        hornOnHub = modShowHorn && hornPlace != SettingsManager.HORN_KEY,
                        features = modFeatures,
                        handbrakeOn = handbrakeOn,
                        onButton = { bit, pressed ->
                            modButtons = if (pressed) modButtons or bit else modButtons and bit.inv()
                        },
                        onHandbrake = { on ->
                            handbrakeOn = on
                            handbrakeValue = if (on) 1f else 0f
                        },
                        onClutch = { value -> clutchValue = value },
                        onEngine = { command -> tapButton(command.bit) },
                    )
                } else {
                    null
                }
                val mounted = mountedLook
                if (wheelTurns && mounted != null) MountedScreen(
                    turned = { (steeringInputHandler as? GyroscopeInputHandler)?.turnedDegrees ?: 0f },
                    phone = { (steeringInputHandler as? GyroscopeInputHandler)?.phoneDegrees ?: 0f },
                    lockDegrees = turnLockDeg, straightSet = straightSet, look = mounted,
                    telemetry = telemetry, metricUnits = metricUnits, mod = modControls,
                    onStraight = {
                        (steeringInputHandler as? GyroscopeInputHandler)?.setStraight()
                        straightSet = true
                    },
                    onOpenSettings = { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) },
                ) else TurnFrame(
                    angle = if (wheelTurns) ({ (steeringInputHandler as? GyroscopeInputHandler)?.turnedDegrees ?: 0f }) else null,
                    lockDegrees = turnLockDeg, telemetry = telemetry, metricUnits = metricUnits, mod = modControls,
                    pedalStyle = pedalStyle, analogPedals = analogPedals, mirrored = mirrored,
                    onCentre = { (steeringInputHandler as? GyroscopeInputHandler)?.centreTurns() },
                    onThrottle = { value -> thrpushed = value },
                    onBrake = { value -> brpushed = value },
                ) { onThrottle, onBrake -> DriveScreen(
                    telemetry = telemetry,
                    metricUnits = metricUnits,
                    controlType = controlType,
                    dashboardOnly = dashboardOnly,
                    perfTimerEnabled = perfTimer,
                    showGForce = showGForce,
                    analogPedals = analogPedals,
                    splitPedals = splitPedals,
                    layout = dashLayout,
                    mirrored = mirrored,
                    mod = modControls,
                    wheelLockDeg = wheelLockDeg,
                    wheelStyle = wheelStyle,
                    pedalStyle = pedalStyle,
                    shiftStyle = shiftStyle,
                    wheelScale = wheelSizePercent / 100f,
                    // Null = plain centring. The slip angle is cleared when MotionSim goes
                    // quiet, so without that stream this is the centre as well.
                    wheelRest = if (wheelSelfAlign) {
                        { SelfAlign.restPosition(telemetry.driftDeg) }
                    } else {
                        null
                    },
                    steering = { steeringInputHandler?.getSteeringValue() ?: 0f },
                    wheelRestStrength = { SelfAlign.strength(telemetry.speedMs, wheelReturnPercent) },
                    // Fresh angle from the mod = the game is turning the wheel; stale or
                    // none = fall back to our own estimate above.
                    wheelGameAngle = {
                        if (SystemClock.elapsedRealtime() - gameWheelAngleMs < GAME_WHEEL_FRESH_MS) gameWheelAngle else null
                    },
                    wheelGameTurnsIt = { modHasWheelFeedback && wheelFeedbackWanted },
                    onLookDrag = if (lookDrag && modHasMapKey && !dashboardOnly) {
                        { dx, dy -> addLook(dx * LOOK_UNITS_PER_DP * walkLookSpeed, dy * LOOK_UNITS_PER_DP * walkLookSpeed) }
                    } else {
                        null
                    },
                    onWheelHeld = { held ->
                        wheelHeld = held
                        // An angle from before this grab says nothing about the next release.
                        gameWheelAngleMs = 0L
                    },
                    onThrottle = onThrottle,
                    onBrake = onBrake,
                    onSteerLeft = { pressed ->
                        (steeringInputHandler as? ButtonInputHandler)?.pressLeft(pressed)
                    },
                    onSteerRight = { pressed ->
                        (steeringInputHandler as? ButtonInputHandler)?.pressRight(pressed)
                    },
                    onWheel = { value ->
                        (steeringInputHandler as? SliderInputHandler)?.setValue(value)
                    },
                    onWheelRelease = {
                        (steeringInputHandler as? SliderInputHandler)?.release()
                    },
                    showDamage = modLinked && modShowDamage,
                    damageOpen = damageOpen,
                    onDamageOpen = {
                        damageOpen = it
                        if (it) {
                            roadOpen = false
                            lapsOpen = false
                        }
                    },
                    roadOpen = roadOpen,
                    onRoadOpen = {
                        roadOpen = it
                        if (it) damageOpen = false
                    },
                    lapsOpen = lapsOpen,
                    onLapsOpen = {
                        lapsOpen = it
                        if (it) damageOpen = false
                    },
                    arrangement = arrangement,
                    onNextDash = {
                        val all = DashLayout.entries
                        val next = all[(dashLayout.ordinal + 1) % all.size]
                        dashLayout = next
                        settingsManager.dashLayout = next
                    },
                    onOpenSettings = {
                        startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                    },
                    onOpenGuide = {
                        startActivity(Intent(this@MainActivity, SetupGuideActivity::class.java).putExtra(SetupGuideActivity.EXTRA_CHAPTER, GuideChapter.DASHBOARD.name))
                    },
                ) }
                }
                // Split screen (mod 2.5): which player this phone is, in the game's colour.
                playerTag?.let { PlayerTagOverlay(it) }
                // Non-intrusive banner when the game/mod stops replying for several seconds.
                if (linkLostBanner) ConnectionBanner(onDisconnect = { finish() })
              }
            }
        }
    }

    // ==================== LIFECYCLE ====================

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_HANDBRAKE_ON, handbrakeOn)
    }

    override fun onResume() {
        super.onResume()

        // The language was changed in Settings: rebuild instead of trusting the
        // in-place update. Nothing is started for the instance that is going away,
        // so the link comes up once, in the new one; the pedals were released and
        // the neutral state sent when Settings opened (onPause).
        if (AppLanguage.changedSince(builtLanguage)) {
            recreate()
            return
        }

        metricUnits = settingsManager.useMetricUnits()
        dashboardOnly = settingsManager.isDashboardOnly
        // A phone that only shows gauges must not press anything either.
        pedalPhone = if (dashboardOnly) SettingsManager.PEDAL_PHONE_OFF else settingsManager.pedalPhone
        if (isPedals) {
            menuPad = false
            menuButtons = 0
            damageOpen = false
        }
        if (dashboardOnly || isPedals) {
            // Or it would grab the car again when the controls come back.
            handbrakeOn = false
            handbrakeValue = 0f
        }
        controlType = settingsManager.controlType
        perfTimer = settingsManager.isPerfTimerEnabled
        showGForce = settingsManager.showGForce
        analogPedals = settingsManager.isAnalogPedals
        dashLayout = settingsManager.dashLayout
        mirrored = settingsManager.isMirrored
        wheelSelfAlign = settingsManager.isWheelSelfAlign
        haptics = hapticOptions()
        wheelStyle = settingsManager.wheelStyle
        pedalStyle = settingsManager.pedalStyle
        shiftStyle = settingsManager.shiftStyle
        wheelSizePercent = settingsManager.wheelSizePercent
        wheelReturnPercent = settingsManager.wheelReturnPercent
        walkSprintKey = settingsManager.isWalkSprintKey
        walkStickRight = settingsManager.isWalkStickRight
        walkCrouchToggle = settingsManager.isWalkCrouchToggle
        walkShowInteract = settingsManager.walkShowInteract
        walkShowView = settingsManager.walkShowView
        modShowInteract = settingsManager.modShowInteract
        lookDrag = settingsManager.isLookDrag
        walkInvertLook = settingsManager.isWalkInvertLook
        walkGyroAim = settingsManager.isWalkGyroAim
        walkGyroSpeed = settingsManager.walkGyroSpeed
        walkGyroSmoothing = settingsManager.walkGyroSmoothing
        gyroSmoother.reset()
        tiltLook.reset()
        tiltGap = settingsManager.tiltSensorGap
        setGyroAim(walkGyroAim && modLinked && !isPedals)
        walkLookSpeed = settingsManager.walkLookSpeed
        wheelFeedbackWanted = !isPedals && wheelSelfAlign && controlType == SettingsManager.CONTROL_SLIDER
        wheelHeld = false
        gameWheelAngleMs = 0L
        modShowShift = settingsManager.modShowShift
        modShowHandbrake = settingsManager.modShowHandbrake
        modShowHorn = settingsManager.modShowHorn
        modShowLights = settingsManager.modShowLights
        modShowDriveMode = settingsManager.modShowDriveMode
        modShow4wd = settingsManager.modShow4wd
        modShowNitrous = settingsManager.modShowNitrous
        modShowDoors = settingsManager.modShowDoors
        modShowLowRange = settingsManager.modShowLowRange
        modShowDiffLock = settingsManager.modShowDiffLock
        modShowCamera = settingsManager.modShowCamera
        modShowGearbox = settingsManager.modShowGearbox
        modShowReset = settingsManager.modShowReset
        modShowPause = settingsManager.modShowPause
        modShowMap = settingsManager.modShowMap
        modShowWalk = settingsManager.modShowWalk
        modShowMenu = settingsManager.modShowMenu
        modShowClutch = settingsManager.modShowClutch
        modShowSlowMo = settingsManager.modShowSlowMo
        modShowCruise = settingsManager.modShowCruise
        modShowStart = settingsManager.modShowStart
        modShowDamage = settingsManager.modShowDamage
        if (!modShowDamage) damageOpen = false
        routeShown = settingsManager.isRouteShown && !isPedals
        routeBuzz = settingsManager.isRouteBuzz && settingsManager.isHapticEnabled
        routeWrongWay = settingsManager.isRouteWrongWay
        speaker?.shutdown()
        speaker = if (routeShown && settingsManager.isRouteSpoken) RouteSpeaker(this) else null
        if (!routeShown) {
            roadOpen = false
            onRoute(null)
        }
        lapsShown = settingsManager.isLapsShown && !isPedals
        lapBuzz = settingsManager.isLapBuzz && settingsManager.isHapticEnabled
        if (!lapsShown) onLaps(null)
        brakesShown = settingsManager.isBrakeHeatShown && !isPedals
        if (!brakesShown) telemetry.brakes = null
        if (!modShowClutch || isPedals) clutchValue = 0f
        linkLostBanner = false
        lastModReplyMs = 0L
        splitPedals = settingsManager.isSplitPedals
        arrangement = settingsManager.arrangement(split = controlType == SettingsManager.CONTROL_GYROSCOPE && splitPedals)
        hornPlace = settingsManager.hornPlace
        // Switched to hold while the handbrake was latched on: let it off.
        val hold = settingsManager.isHandbrakeHold
        if (hold && !handbrakeHold) {
            handbrakeOn = false
            handbrakeValue = 0f
        }
        handbrakeHold = hold
        // A key hidden in settings must not stay applied with no way to release it.
        if (!modShowHandbrake && !(settingsManager.isWheelTurns && settingsManager.isWheelMounted)) {
            handbrakeOn = false
            handbrakeValue = 0f
        }

        setupInputHandler()
        wheelTurns = settingsManager.isWheelTurns && steeringInputHandler is GyroscopeInputHandler
        mountedLook = if (!settingsManager.isWheelMounted) null else MountedLook(
            settingsManager.mountKeys,
            if (settingsManager.isMountLight) settingsManager.mountLightPercent / 100f else 0f,
        )
        straightSet = settingsManager.isMountStraightSet
        // The handbrake key may be on another screen now, or on none.
        if (wheelTurns && mountedLook?.keys?.contains(MountKey.HANDBRAKE) == false) {
            handbrakeOn = false
            handbrakeValue = 0f
        }
        followCarLock()
        steeringInputHandler?.start()
        teachingBoard = false
        pedalBoard = if (pedalPhone == SettingsManager.PEDAL_PHONE_FOOT) PedalBoard(this).apply { start() } else null
        // Not at once: the screen may still be turning to the way the phone is held.
        if (wheelTurns) window.decorView.postDelayed(holdScreen, HOLD_SCREEN_AFTER_MS)

        startUdpTasks()
    }

    override fun onPause() {
        super.onPause()
        // Release the controls before the sender goes away: a pedal held while
        // the screen pauses must not stay pressed in the game. The sender's
        // finally block then transmits the neutral state.
        thrpushed = 0f
        brpushed = 0f
        clutchValue = 0f
        modButtons = 0
        stopUdpTasks()
        speaker?.shutdown()
        speaker = null
        steeringInputHandler?.stop()
        pedalBoard?.stop()
        setGyroAim(false)
        window.decorView.removeCallbacks(holdScreen)
        if (wheelTurns) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    override fun onDestroy() {
        super.onDestroy()
        stopUdpTasks()
    }

    private val isPedals get() = pedalPhone != SettingsManager.PEDAL_PHONE_OFF
    private val gasNow get() = pedalBoard?.gas ?: thrpushed
    private val brakeNow get() = pedalBoard?.brake ?: brpushed

    private fun setupInputHandler() {
        steeringInputHandler?.stop()
        // Dashboard-only or pedals: no steering input at all; the sender keeps sending a
        // centered wheel so the game keeps the device registered (10s timeout).
        steeringInputHandler = if (dashboardOnly || isPedals) {
            null
        } else {
            InputHandlerFactory.createHandler(this, controlType)
        }
        thrpushed = 0f
        brpushed = 0f
    }

    private fun hideSystemUI() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    // ==================== HAPTIC FEEDBACK ====================

    private fun doVibrate(ms: Long, amplitude: Int) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib.vibrate(VibrationEffect.createOneShot(ms, amplitude))
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(ms)
        }
    }

    /** What the player wants to feel, read in onResume; null = vibration off altogether. */
    private fun hapticOptions(): HapticEngine.Options? {
        val s = settingsManager
        if (!s.isHapticEnabled) return null
        return HapticEngine.Options(
            gear = s.hapticGear, impact = s.hapticImpact, landing = s.hapticLanding,
            abs = s.hapticAbs, traction = s.hapticTraction, redline = s.hapticRedline,
        )
    }

    private fun play(pulses: List<HapticEngine.Pulse>) {
        // Two in one packet (a gear change on the limiter): the stronger one.
        val p = pulses.maxByOrNull { it.amplitude * it.ms } ?: return
        doVibrate(p.ms, p.amplitude)
    }

    private fun processHapticFeedback(p: Receivepacket) {
        val options = haptics ?: return
        play(
            hapticEngine.onTelemetry(
                SystemClock.elapsedRealtime(), p.gear, p.speed * 3.6f,
                p.activeLightsArr[Receivepacket.INDEX_ABS], p.activeLightsArr[Receivepacket.INDEX_TC],
                p.rpm, telemetry.rpmScale.redline, options,
            ),
        )
    }

    // ==================== NETWORKING ====================

    private fun startUdpTasks() {
        stopUdpTasks()
        val host = hostAddress ?: return
        senderJob = lifecycleScope.launch(Dispatchers.IO) {
            if (modLinked) runModLink(host) else runSender(host)
        }
        receiverJob = lifecycleScope.launch(Dispatchers.IO) { runReceiver() }
        motionJob = lifecycleScope.launch(Dispatchers.IO) { runMotionReceiver() }
    }

    private fun stopUdpTasks() {
        senderJob?.cancel()
        senderJob = null
        receiverJob?.cancel()
        receiverJob = null
        motionJob?.cancel()
        motionJob = null
        playerTag = null // the mod repeats it within 2 s once the link is back
        // Closing the sockets unblocks a receive() that is mid-wait.
        receiverSocket?.let { if (!it.isClosed) it.close() }
        motionSocket?.let { if (!it.isClosed) it.close() }
    }

    /**
     * Sends control packets to BeamNG on port 4444 at ~100Hz.
     * BeamNG's remoteController.lua reverses the byte array before parsing as
     * {w, x, y, z} floats where z=steering, y=throttle, x=brake, w=id.
     */
    private suspend fun runSender(host: InetAddress) {
        try {
            DatagramSocket().use { socket ->
                // Same Wi-Fi pinning as discovery: otherwise, with mobile data on
                // and a LAN without internet, control packets leave via cellular.
                // A PC on the USB cable is reached unpinned.
                NetworkUtils.bindForHost(this, host, socket)
                val sendpacket = Sendpacket()
                // Reconnect heartbeat: the game deletes idle devices after 10s
                // (e.g. app backgrounded). Re-sending the discovery hello makes
                // remoteController.lua re-register us and is a no-op otherwise.
                val hello = (application as RemoteControlApplication).securityCode
                    ?.let { UdpDiscovery.buildHello(it) }
                var tick = 0
                var failing = false
                var failingSinceMs = 0L
                val linkStartMs = SystemClock.elapsedRealtime()
                var ticks = 0
                try {
                while (true) {
                    delay(sendingTimeout) // also our cancellation point

                    // Sending into the void succeeds with UDP, so a closed game shows only
                    // in what stops coming back: it answers every hello (see tick below).
                    if (hello != null && !failing && ticks++ % 50 == 0) {
                        val heardMs = lastGameReplyMs
                        val silent = heardMs > 0L &&
                            SystemClock.elapsedRealtime() - maxOf(heardMs, linkStartMs) >= GAME_SILENT_MS
                        if (silent != linkLostBanner) withContext(Dispatchers.Main) { linkLostBanner = silent }
                    }

                    // A send can fail transiently (Wi-Fi roam, band steering, AP
                    // blip). Never let that end the loop — the dashboard would keep
                    // updating while steering/pedals silently die.
                    try {
                        if (hello != null && tick++ % HEARTBEAT_EVERY_TICKS == 0) {
                            socket.send(DatagramPacket(hello, hello.size, host, Ports.GAME))
                        }

                        var steeringValue = 0.5f
                        val handler = steeringInputHandler
                        if (handler != null) {
                            // BeamNG protocol after byte-reverse: z maps to steering (0=right, 1=left)
                            steeringValue = ((1f - SteeringCurve.compensate(handler.getSteeringValue())) / 2f).coerceIn(0f, 1f)
                        }
                        sendpacket.setSteeringAngle(steeringValue)
                        sendpacket.setThrottle(gasNow)
                        sendpacket.setBreaks(brakeNow)
                        // Stock game never echoes the id (outgauge.lua: o.id = 0) — constant.
                        sendpacket.setID(0)

                        val buffer = sendpacket.sendingByteArray
                        socket.send(DatagramPacket(buffer, buffer.size, host, Ports.GAME))
                        if (failing) {
                            failing = false
                            failingSinceMs = 0L
                            withContext(Dispatchers.Main) { linkLostBanner = false }
                            Log.i(TAG, "UDP send recovered")
                        }
                    } catch (e: IOException) {
                        val nowMs = SystemClock.elapsedRealtime()
                        if (!failing) {
                            failing = true
                            failingSinceMs = nowMs
                            Log.w(TAG, "UDP send failed, retrying", e)
                        } else if (nowMs - failingSinceMs >= LINK_LOST_MS) {
                            withContext(Dispatchers.Main) { linkLostBanner = true }
                        }
                        // Re-send the hello first on recovery: the game may have
                        // dropped us (10s idle timeout) while the link was down.
                        tick = 0
                        delay(SEND_RETRY_DELAY_MS)
                    }
                }
                } finally {
                    // Leaving (pause, settings, screen off, incoming call): let go
                    // of everything on the game's side. Sent a few times because
                    // UDP is lossy, and non-cancellably because we are here
                    // precisely because the coroutine was cancelled.
                    withContext(NonCancellable) {
                        val neutral = Sendpacket.neutral()
                        repeat(NEUTRAL_PACKETS) {
                            try {
                                socket.send(DatagramPacket(neutral, neutral.size, host, Ports.GAME))
                            } catch (e: IOException) {
                                // Link is down; the game's 10 s timeout is the fallback.
                            }
                        }
                    }
                }
            }
        } catch (e: IOException) {
            // Only socket creation can land here now.
            if (coroutineContext.isActive) Log.e(TAG, "UDP sender could not start", e)
        }
    }

    /**
     * The RemoteControlPro link: one socket to the mod's port. Sends a hello every
     * ~3 s (the mod unplugs a silent phone after 10 s, and a restarted game has
     * forgotten us) and the control state at ~100 Hz; a child coroutine reads the
     * per-vehicle data the mod sends back on the same socket.
     */
    private suspend fun runModLink(host: InetAddress) {
        try {
            DatagramSocket().use { socket ->
                NetworkUtils.bindForHost(this, host, socket)
                socket.soTimeout = 500
                coroutineScope {
                    val reader = launch { readModReplies(socket, host) }
                    val linkStartMs = SystemClock.elapsedRealtime()
                    lastModReplyMs = 0L
                    var tick = 0
                    var askedForCar = false
                    var askedForRoute = ModProtocol.ROUTE_OFF
                    var askedForLaps = false
                    var askedForBrakes = false
                    var failing = false
                    try {
                        while (true) {
                            delay(sendingTimeout) // also our cancellation point
                            if (tick % 50 == 0) {
                                val nowMs = SystemClock.elapsedRealtime()
                                val refMs = if (lastModReplyMs > 0L) lastModReplyMs else linkStartMs
                                val stale = nowMs - refMs >= LINK_LOST_MS
                                if (stale != linkLostBanner) {
                                    withContext(Dispatchers.Main) { linkLostBanner = stale }
                                }
                            }
                            try {
                                val wantsCar = !isPedals && (dashLayout == DashLayout.DRIFT || damageOpen)
                                val route = if (!routeShown) ModProtocol.ROUTE_OFF else if (roadOpen) ModProtocol.ROUTE_ROAD else ModProtocol.ROUTE_TURNS
                                val laps = lapsShown
                                val brakes = brakesShown && dashLayout == DashLayout.DRIFT
                                if (tick++ % HEARTBEAT_EVERY_TICKS == 0 || wantsCar != askedForCar || route != askedForRoute ||
                                    laps != askedForLaps || brakes != askedForBrakes
                                ) {
                                    askedForCar = wantsCar
                                    askedForRoute = route
                                    askedForLaps = laps
                                    askedForBrakes = brakes
                                    val hello = ModProtocol.hello(UdpDiscovery.deviceName(), wheelReturnPercent, wantsCar, route, laps, brakes)
                                    socket.send(DatagramPacket(hello, hello.size, host, Ports.MOD))
                                }
                                // The mod's inputmap is linear (linearity 1): no SteeringCurve here.
                                // On foot the pedals would walk against the stick of the other phone.
                                val buffer = if (dashboardOnly || isPedals && walkingNow) {
                                    // A display only: whatever is touched here, the car, the camera
                                    // and the menus belong to the devices on the PC.
                                    ModProtocol.neutral()
                                } else if (walkingNow) {
                                    // On foot the stick walks; the mod reads it from the same axes.
                                    val w = ModProtocol.walkAxes(stickX, stickY, stickSprint || sprintKey)
                                    val look = synchronized(lookLock) {
                                        val l = lookPendingX to lookPendingY
                                        lookPendingX = 0f
                                        lookPendingY = 0f
                                        l
                                    }
                                    ModProtocol.control(
                                        steering = w.steering, throttle = w.throttle, brake = w.brake,
                                        clutch = 0f, handbrake = w.handbrake, buttons = modButtons,
                                        lookX = look.first, lookY = look.second, menuButtons = menuButtons,
                                    )
                                } else {
                                val steering = steeringInputHandler?.getSteeringValue() ?: 0f
                                val look = synchronized(lookLock) {
                                    val l = lookPendingX to lookPendingY
                                    lookPendingX = 0f
                                    lookPendingY = 0f
                                    l
                                }
                                ModProtocol.control(
                                    steering = steering, throttle = gasNow, brake = brakeNow,
                                    clutch = clutchValue, handbrake = handbrakeValue,
                                    buttons = if (modHasWheelFeedback && wheelFeedbackWanted && !wheelHeld) {
                                        modButtons or ModProtocol.FLAG_WHEEL_FREE
                                    } else {
                                        modButtons
                                    },
                                    lookX = look.first, lookY = look.second, menuButtons = menuButtons,
                                )
                                }
                                socket.send(DatagramPacket(buffer, buffer.size, host, Ports.MOD))
                                if (failing) {
                                    failing = false
                                    Log.i(TAG, "Mod link recovered")
                                }
                            } catch (e: IOException) {
                                if (!failing) {
                                    failing = true
                                    Log.w(TAG, "Mod send failed, retrying", e)
                                }
                                tick = 0 // hello first on recovery
                                delay(SEND_RETRY_DELAY_MS)
                            }
                        }
                    } finally {
                        reader.cancel()
                        withContext(NonCancellable) {
                            val neutral = ModProtocol.neutral()
                            repeat(NEUTRAL_PACKETS) {
                                try {
                                    socket.send(DatagramPacket(neutral, neutral.size, host, Ports.MOD))
                                } catch (e: IOException) {
                                    // Link is down; the mod's 10 s timeout is the fallback.
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: IOException) {
            if (coroutineContext.isActive) Log.e(TAG, "Mod link could not start", e)
        }
    }

    private suspend fun readModReplies(socket: DatagramSocket, host: InetAddress) {
        val buf = ByteArray(1500)
        val packet = DatagramPacket(buf, buf.size)
        val carPicture = CarPictureLoader { request ->
            try {
                socket.send(DatagramPacket(request, request.size, host, Ports.MOD))
            } catch (e: IOException) {
                // Asked again by the loader's own retry.
            }
        }
        var lastCarLiveMs = 0L
        var lastRouteMs = 0L
        var lastLapsMs = 0L
        var lastBrakesMs = 0L
        // From the link before this one: the car may be gone, and nobody would put out its lamps.
        withContext(Dispatchers.Main) {
            telemetry.carLive = null
            telemetry.damage = null
            telemetry.brakes = null
            onRoute(null)
            onLaps(null)
        }
        while (coroutineContext.isActive) {
            try {
                packet.length = buf.size
                socket.receive(packet)
            } catch (e: SocketTimeoutException) {
                carPicture.tick(SystemClock.elapsedRealtime())
                lastCarLiveMs = dropOldLamps(lastCarLiveMs)
                lastRouteMs = dropOld(lastRouteMs) { onRoute(null) }
                lastLapsMs = dropOld(lastLapsMs) { onLaps(null) }
                lastBrakesMs = dropOld(lastBrakesMs) { telemetry.brakes = null }
                continue
            } catch (e: IOException) {
                return // socket closed: the link is ending
            }
            if (packet.length > 4 && buf[0] == 'R'.code.toByte() && buf[1] == 'C'.code.toByte() &&
                buf[2] == 'P'.code.toByte() && buf[3] == 'B'.code.toByte()
            ) {
                if (packet.address != host) continue
                val (info, data) = carPicture.onPiece(buf, packet.length, SystemClock.elapsedRealtime()) ?: continue
                val view = CarView.decode(info, data)
                withContext(Dispatchers.Main) { telemetry.car = view }
                continue
            }
            carPicture.tick(SystemClock.elapsedRealtime())
            lastCarLiveMs = dropOldLamps(lastCarLiveMs)
            lastRouteMs = dropOld(lastRouteMs) { onRoute(null) }
            lastLapsMs = dropOld(lastLapsMs) { onLaps(null) }
            lastBrakesMs = dropOld(lastBrakesMs) { telemetry.brakes = null }
            val message = String(buf, 0, packet.length)
            if (message.startsWith("RCP")) {
                lastModReplyMs = SystemClock.elapsedRealtime()
                if (linkLostBanner) withContext(Dispatchers.Main) { linkLostBanner = false }
            }
            if (message.startsWith("RCPP|")) {
                val tag = ModProtocol.parsePlayer(message)
                withContext(Dispatchers.Main) { playerTag = tag }
                continue
            }
            val onFoot = ModProtocol.parseWalking(message)
            if (onFoot != null) {
                if (onFoot != walkingNow) withContext(Dispatchers.Main) { onWalkingChanged(onFoot) }
                continue
            }
            val angle = ModProtocol.parseWheelAngle(message)
            if (angle != null) {
                gameWheelAngle = angle
                gameWheelAngleMs = SystemClock.elapsedRealtime()
                continue
            }
            if (message.startsWith("RCPL|")) {
                if (packet.address != host) continue
                val live = CarLive.parse(message) ?: continue
                lastCarLiveMs = SystemClock.elapsedRealtime()
                withContext(Dispatchers.Main) { telemetry.carLive = live }
                continue
            }
            if (message.startsWith("RCPN|")) {
                if (packet.address != host) continue
                val said = RouteInfo.parse(message) ?: continue
                lastRouteMs = SystemClock.elapsedRealtime()
                withContext(Dispatchers.Main) { onRoute(said.route) }
                continue
            }
            if (message.startsWith("RCPT|")) {
                if (packet.address != host) continue
                val said = LapInfo.parse(message) ?: continue
                lastLapsMs = SystemClock.elapsedRealtime()
                withContext(Dispatchers.Main) { onLaps(said.laps) }
                continue
            }
            if (message.startsWith("RCPK|")) {
                if (packet.address != host) continue
                val brakes = BrakeHeat.parse(message) ?: continue
                lastBrakesMs = SystemClock.elapsedRealtime()
                withContext(Dispatchers.Main) { telemetry.brakes = brakes.takeIf { brakesShown } }
                continue
            }
            if (message.startsWith("RCPM|")) {
                if (packet.address != host) continue
                val place = CarPlaceOnMap.parse(message) ?: continue
                withContext(Dispatchers.Main) { telemetry.placeOnMap = place }
                continue
            }
            if (message.startsWith("RCPR|")) {
                if (packet.address != host) continue
                val road = RoadShape.parse(message) ?: continue
                withContext(Dispatchers.Main) { telemetry.road = road }
                continue
            }
            if (message.startsWith("RCPD|")) {
                if (packet.address != host) continue
                val damage = DamageReport.parse(message) ?: continue
                withContext(Dispatchers.Main) {
                    telemetry.damage = damage
                    // Repaired: back to the gauges.
                    if (damage.rows.isEmpty()) damageOpen = false
                }
                continue
            }
            if (message.startsWith("RCPI|")) {
                if (packet.address != host) continue
                if (message == "RCPI|0") {
                    carPicture.onNone()
                    withContext(Dispatchers.Main) { telemetry.car = null }
                } else {
                    CarPictureInfo.parse(message)?.let { carPicture.onInfo(it, SystemClock.elapsedRealtime()) }
                }
                continue
            }
            val info = ModProtocol.parseVehicleInfo(message) ?: continue
            withContext(Dispatchers.Main) { onVehicleInfo(info) }
        }
    }

    /** A car that went quiet has no lamps on and no smoking tyres. Returns when it was last heard, 0 = never. */
    private suspend fun dropOldLamps(lastMs: Long): Long {
        if (lastMs == 0L || SystemClock.elapsedRealtime() - lastMs < CAR_QUIET_MS) return lastMs
        withContext(Dispatchers.Main) { telemetry.carLive = null }
        return 0L
    }

    /** The mod repeats what is going on (route, laps, brakes); silence means that the game or the mod is gone. */
    private suspend fun dropOld(lastMs: Long, drop: () -> Unit): Long {
        if (lastMs == 0L || SystemClock.elapsedRealtime() - lastMs < MOD_QUIET_MS) return lastMs
        withContext(Dispatchers.Main) { drop() }
        return 0L
    }

    /** UI thread. */
    private fun onLaps(said: LapInfo?) {
        val laps = said?.takeIf { lapsShown }
        telemetry.lapNews = lapWatch.update(laps, SystemClock.elapsedRealtime())
        telemetry.laps = laps
        if (laps == null) lapsOpen = false
        if (lapWatch.isRecord && lapBuzz && !walkingNow) doVibrate(LAP_BUZZ_MS, 255)
    }

    /** UI thread. */
    private fun onRoute(said: RouteInfo?) {
        val route = said?.takeIf { routeShown }?.let { if (routeWrongWay) it else it.copy(wrongWay = false) }
        telemetry.route = route
        if (route == null) {
            telemetry.road = null
            telemetry.placeOnMap = null
        }
        if (turnAlert.update(route, telemetry.speedMs) && routeBuzz && !walkingNow) doVibrate(TURN_BUZZ_MS, 200)
        val say = routeTalk.update(route, telemetry.speedMs, SystemClock.elapsedRealtime()) ?: return
        // During a race the lap times stand where the directions were.
        if (!walkingNow && telemetry.laps == null) speaker?.speak(RouteSpeaker.sentence(resources, say, settingsManager.useMetricUnits()), say.urgent)
    }

    /** UI thread: look drag for the next packet; [y] is down-positive, flipped if the player inverted it. */
    private fun addLook(x: Float, y: Float) {
        if (!x.isFinite() || !y.isFinite()) return
        synchronized(lookLock) {
            lookPendingX += x
            lookPendingY += if (walkInvertLook) -y else y
        }
    }

    private val gyroAimListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_GRAVITY -> System.arraycopy(event.values, 0, gravityNow, 0, 3)
                Sensor.TYPE_GYROSCOPE -> {
                    val last = lastGyroNs
                    lastGyroNs = event.timestamp
                    // Only on foot; a stale timestamp after a pause would be one huge jump.
                    if (!walkingNow || last == 0L) return
                    val dt = (event.timestamp - last) / 1e9f
                    if (dt > 0.1f) return
                    @Suppress("DEPRECATION")
                    val rotation = windowManager.defaultDisplay.rotation
                    val (rawX, rawY) = GyroLook.delta(event.values, gravityNow, rotation, dt, walkGyroSpeed)
                    val (x, y) = gyroSmoother.filter(rawX, rawY, walkGyroSmoothing)
                    addLook(x, y)
                }
                // Only registered on a phone without a gyroscope.
                Sensor.TYPE_ACCELEROMETER -> {
                    if (!walkingNow) return tiltLook.reset()
                    @Suppress("DEPRECATION")
                    val rotation = windowManager.defaultDisplay.rotation
                    val degrees = sidewaysDegrees(rotation, event.values[0], event.values[1], event.values[2]) ?: return
                    addLook(tiltLook.turn(degrees, event.timestamp, tiltGap, walkGyroSpeed), 0f)
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun setGyroAim(on: Boolean) {
        val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        if (on && !gyroListening && hasOnlyAccelerometer(this)) {
            val accelerometer = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            sm.registerListener(gyroAimListener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
            gyroListening = true
        } else if (on && !gyroListening) {
            val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: return
            val gravity = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: return
            lastGyroNs = 0L
            sm.registerListener(gyroAimListener, gravity, SensorManager.SENSOR_DELAY_GAME)
            sm.registerListener(gyroAimListener, gyro, SensorManager.SENSOR_DELAY_GAME)
            gyroListening = true
        } else if (!on && gyroListening) {
            sm.unregisterListener(gyroAimListener)
            gyroListening = false
        }
    }

    /** UI thread: the player got out of the car or back in. Nothing held carries over. */
    /**
     * UI thread: the MENU key. Lets go of the pedals (they are off screen now) and
     * opens the game's menu with one tap of its menu key.
     */
    private fun openMenuPad() {
        thrpushed = 0f
        brpushed = 0f
        clutchValue = 0f
        modButtons = 0
        menuPad = true
        lifecycleScope.launch {
            menuButtons = ModProtocol.MENU_TOGGLE
            delay(MENU_TAP_MS)
            menuButtons = menuButtons and ModProtocol.MENU_TOGGLE.inv()
        }
    }

    /** Down for long enough that a few packets carry it: the command itself has no length. */
    private fun tapButton(bit: Int) {
        modButtons = modButtons or bit
        lifecycleScope.launch {
            delay(MENU_TAP_MS)
            modButtons = modButtons and bit.inv()
        }
    }

    private fun onWalkingChanged(onFoot: Boolean) {
        if (isFinishing || isDestroyed) return
        walkingNow = onFoot
        walking = onFoot
        stickX = 0f
        stickY = 0f
        stickSprint = false
        sprintKey = false
        modButtons = 0
        thrpushed = 0f
        brpushed = 0f
        synchronized(lookLock) {
            lookPendingX = 0f
            lookPendingY = 0f
        }
    }

    private fun followCarLock() {
        val handler = steeringInputHandler as? GyroscopeInputHandler ?: return
        handler.carLockDegrees = wheelLockDeg
        turnLockDeg = handler.turnLockDegrees
    }

    /** UI thread: the car the player sits in told us its rev limit and steering lock. */
    private fun onVehicleInfo(info: ModProtocol.VehicleInfo) {
        if (isFinishing || isDestroyed) return
        modRpmScale = info.maxRpm?.let { limit ->
            RpmScale(max = ceil(limit * 1.08f / 500f) * 500f, redline = limit)
        }
        wheelLockDeg = info.steeringLockDeg ?: WHEEL_LOCK_DEG
        followCarLock()
        modFeatures = info.features
        telemetry.cruiseOn = info.cruiseOn
        telemetry.engine = info.engine
        telemetry.isElectric = info.isElectric
        telemetry.inTopGear = info.inTopGear
    }

    /**
     * Receives OutGauge telemetry packets from BeamNG on port 4445 —
     * sent by the game's built-in OutGauge protocol (Options > Other).
     */
    private suspend fun runReceiver() {
        var sock: DatagramSocket? = null
        try {
            val s = DatagramSocket(null)
            sock = s
            receiverSocket = s
            s.reuseAddress = true
            s.bind(InetSocketAddress(Ports.APP))
            s.soTimeout = 1000

            val buf = ByteArray(128)
            // Staleness tracking stays local to this coroutine: "Connected" must
            // clear when the game closes / Wi-Fi drops, instead of latching green
            // over frozen gauges. Heartbeat replies also land on this port, so a
            // receive timeout alone isn't a reliable silence signal.
            // Starts as "live" so that gauges left over from before a pause are cleared too.
            var lastTelemetryMs = System.currentTimeMillis()
            var live = true
            while (coroutineContext.isActive) {
                try {
                    val dp = DatagramPacket(buf, buf.size)
                    s.receive(dp)
                    if (dp.address == hostAddress) lastGameReplyMs = SystemClock.elapsedRealtime()

                    if (dp.length >= Receivepacket.MIN_PACKET_LENGTH) {
                        val p = Receivepacket(buf, dp.length)
                        if (p.isValid) {
                            lastTelemetryMs = System.currentTimeMillis()
                            live = true
                            withContext(Dispatchers.Main) { onTelemetry(p) }
                        }
                    }
                } catch (e: SocketTimeoutException) {
                    // Normal, loop continues
                } catch (e: IOException) {
                    if (coroutineContext.isActive) Log.e(TAG, "Receive error: " + e.message)
                    break
                }
                if (live && System.currentTimeMillis() - lastTelemetryMs > TELEMETRY_STALE_MS) {
                    live = false
                    withContext(Dispatchers.Main) { telemetry.connected = false }
                }
            }
        } catch (e: IOException) {
            Log.e(TAG, "Cannot bind to port ${Ports.APP}", e)
        } finally {
            // Close our own socket, and clear the field only if a newer job
            // (fast pause/resume) hasn't already replaced it.
            sock?.let { if (!it.isClosed) it.close() }
            if (receiverSocket === sock) receiverSocket = null
        }
    }

    /**
     * Optional drift stream: the game's MotionSim protocol (Options > Other),
     * pointed at this phone on port 4446. Purely additive — when the user
     * hasn't enabled it, nothing arrives and the drift badge stays hidden.
     */
    private suspend fun runMotionReceiver() {
        var sock: DatagramSocket? = null
        try {
            val s = DatagramSocket(null)
            sock = s
            motionSocket = s
            s.reuseAddress = true
            s.bind(InetSocketAddress(Ports.MOTION))
            s.soTimeout = 1000

            // Same staleness rule as the gauges, kept here: when the whole game goes quiet,
            // no gauge packet comes to notice it either.
            var lastPacketMs = System.currentTimeMillis()
            var live = true
            val buf = ByteArray(160)
            while (coroutineContext.isActive) {
                try {
                    val dp = DatagramPacket(buf, buf.size)
                    s.receive(dp)
                    val p = MotionPacket(buf, dp.length)
                    if (p.isValid) {
                        lastPacketMs = System.currentTimeMillis()
                        live = true
                        withContext(Dispatchers.Main) { onMotion(p) }
                    }
                } catch (e: SocketTimeoutException) {
                    // Normal, loop continues
                } catch (e: IOException) {
                    if (coroutineContext.isActive) Log.e(TAG, "Motion receive error: " + e.message)
                    break
                }
                if (live && System.currentTimeMillis() - lastPacketMs > TELEMETRY_STALE_MS) {
                    live = false
                    withContext(Dispatchers.Main) {
                        telemetry.driftDeg = null
                        telemetry.hasMotion = false
                    }
                }
            }
        } catch (e: IOException) {
            Log.e(TAG, "Cannot bind to port ${Ports.MOTION}", e)
        } finally {
            sock?.let { if (!it.isClosed) it.close() }
            if (motionSocket === sock) motionSocket = null
        }
    }

    private fun onMotion(p: MotionPacket) {
        if (isFinishing || isDestroyed) return
        telemetry.hasMotion = true
        telemetry.gLat = p.gLat
        telemetry.gLong = p.gLong
        telemetry.gPeak = maxOf(telemetry.gPeak, hypot(p.gLat, p.gLong).coerceAtMost(MotionPacket.MAX_G))
        val slip = p.slipAngleDeg()
        telemetry.driftDeg = slip
        haptics?.let { play(hapticEngine.onMotion(SystemClock.elapsedRealtime(), p.accX, p.accY, p.accZ, it)) }
        if (slip != null) {
            val a = abs(slip)
            telemetry.driftMaxDeg = telemetry.driftMaxDeg?.let { maxOf(it, a) } ?: a
        }
    }

    /** UI-thread telemetry handler (called from the receiver coroutine). */
    private fun onTelemetry(p: Receivepacket) {
        if (isFinishing || isDestroyed) return

        telemetry.connected = true
        telemetry.speedMs = p.speed
        telemetry.rpm = p.rpm
        // The tracker keeps observing so a later stock session starts from a learned scale.
        val learned = rpmScaleTracker.observe(p.rpm)
        telemetry.rpmScale = modRpmScale ?: learned
        telemetry.gear = p.gear
        telemetry.fuel = p.fuel
        telemetry.engTemp = p.engineTemp
        telemetry.turbo = p.turbo
        telemetry.hasTurbo = p.hasTurbo
        telemetry.throttleEcho = p.throttle
        telemetry.brakeEcho = p.brake
        telemetry.clutchEcho = p.clutch

        if (perfTimer) updatePerfTimer(3.6f * p.speed)

        val lightsarray = p.activeLightsArr
        for (i in 0 until 11) {
            if (telemetry.lights[i] != lightsarray[i]) {
                telemetry.lights[i] = lightsarray[i]
            }
        }

        val newSpeed = if (metricUnits) {
            (3.6f * p.speed).roundToInt()
        } else {
            (2.23694f * p.speed).roundToInt()
        }
        processHapticFeedback(p)
    }

    /** 0-100 km/h stopwatch: arms at standstill, stops at 100, keeps session best. */
    private fun updatePerfTimer(kmh: Float) {
        val now = System.currentTimeMillis()
        when {
            kmh < 1f -> {
                timerArmed = true
                timerStartMs = 0L
                telemetry.timerLiveSec = null
            }
            timerArmed && timerStartMs == 0L && kmh >= 3f -> {
                timerStartMs = now
            }
            timerStartMs > 0L -> {
                val live = (now - timerStartMs) / 1000f
                telemetry.timerLiveSec = live
                if (kmh >= 100f) {
                    telemetry.timerLastSec = live
                    telemetry.timerBestSec =
                        telemetry.timerBestSec?.let { minOf(it, live) } ?: live
                    timerStartMs = 0L
                    timerArmed = false
                    telemetry.timerLiveSec = null
                }
            }
        }
    }

    companion object {
        private const val TAG = "BeamNG"
        private const val HOLD_SCREEN_AFTER_MS = 700L
        private const val STATE_HANDBRAKE_ON = "handbrake_on"
        private const val HEARTBEAT_EVERY_TICKS = 300 // ~3s at the 10ms send rate
        private const val SEND_RETRY_DELAY_MS = 250L
        private const val NEUTRAL_PACKETS = 3
        private const val MENU_TAP_MS = 120L // long enough for several packets
        // Look drag sent per dp of finger travel at speed 1: a 200 dp swipe turns about 80°.
        private const val LOOK_UNITS_PER_DP = 5f
        private const val GAME_WHEEL_FRESH_MS = 250L // the mod reports the free wheel ~60 times a second
        private const val TELEMETRY_STALE_MS = 2000L
        private const val LINK_LOST_MS = 6000L
        private const val CAR_QUIET_MS = 2000L // the car repeats its lamps every 0.25 s
        private const val MOD_QUIET_MS = 3000L
        private const val LAP_BUZZ_MS = 300L
        private const val TURN_BUZZ_MS = 120L
        /** Three unanswered hellos in a row (one every ~3 s): a single lost packet is not a lost link. */
        private const val GAME_SILENT_MS = 10_000L
    }
}
