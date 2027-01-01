package com.beamng.remotecontrol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.beamng.remotecontrol.ui.settings.WheelTurnControls
import org.robolectric.shadows.ShadowSensor
import org.robolectric.Shadows.shadowOf
import android.hardware.SensorManager
import android.hardware.Sensor
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.network.News
import com.beamng.remotecontrol.network.UdpDiscovery.SweepPhase
import com.beamng.remotecontrol.protocol.CarLamp
import com.beamng.remotecontrol.protocol.CarLive
import com.beamng.remotecontrol.protocol.CarPictureInfo
import com.beamng.remotecontrol.protocol.DamageReport
import com.beamng.remotecontrol.protocol.CarPlaceOnMap
import com.beamng.remotecontrol.protocol.BrakeHeat
import com.beamng.remotecontrol.protocol.LapInfo
import com.beamng.remotecontrol.protocol.LapNews
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.settings.MountKey
import com.beamng.remotecontrol.ui.settings.MountKeysScreen
import com.beamng.remotecontrol.protocol.RoadShape
import com.beamng.remotecontrol.protocol.RouteInfo
import com.beamng.remotecontrol.protocol.Receivepacket
import com.beamng.remotecontrol.settings.DriveArrangement
import com.beamng.remotecontrol.settings.DrivePart
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.settings.ArrangeRow
import com.beamng.remotecontrol.ui.GuideChapter
import com.beamng.remotecontrol.ui.ManualCodeCard
import com.beamng.remotecontrol.ui.SetupGuideScreen
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.dash.CarView
import com.beamng.remotecontrol.ui.dash.DashArea
import com.beamng.remotecontrol.ui.arrange.ArrangeLook
import com.beamng.remotecontrol.ui.arrange.ArrangeScreen
import com.beamng.remotecontrol.ui.arrange.Arranger
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.dash.RpmScale
import com.beamng.remotecontrol.ui.dash.sampleDashState
import com.beamng.remotecontrol.ui.drive.DriveScreen
import com.beamng.remotecontrol.ui.drive.MenuPad
import com.beamng.remotecontrol.ui.drive.ModControls
import com.beamng.remotecontrol.ui.drive.StartKey
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.WalkScreen
import com.beamng.remotecontrol.input.BoardEnds
import com.beamng.remotecontrol.input.PedalRocker
import com.beamng.remotecontrol.ui.settings.BoardWizard
import com.beamng.remotecontrol.ui.drive.BoardPedals
import com.beamng.remotecontrol.ui.drive.HandPedals
import com.beamng.remotecontrol.ui.settings.PedalPhoneControls
import com.beamng.remotecontrol.ui.drive.MountedLook
import com.beamng.remotecontrol.ui.drive.MountedScreen
import com.beamng.remotecontrol.ui.drive.TurnFrame
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.menu.MainMenuScreen
import com.beamng.remotecontrol.ui.menu.SearchUi
import com.beamng.remotecontrol.ui.menu.UpdateUi
import com.beamng.remotecontrol.ui.settings.ControlPage
import com.beamng.remotecontrol.ui.settings.PedalsPage
import com.beamng.remotecontrol.ui.settings.SettingsPage
import com.beamng.remotecontrol.ui.settings.WalkLookPage
import com.beamng.remotecontrol.ui.settings.WheelPage
import com.beamng.remotecontrol.ui.settings.ResetCard
import com.beamng.remotecontrol.ui.settings.SettingsScreen
import com.beamng.remotecontrol.ui.settings.DashboardSection
import com.beamng.remotecontrol.ui.settings.VoiceCard
import com.beamng.remotecontrol.ui.settings.SettingsSection
import androidx.compose.foundation.layout.wrapContentHeight
import com.beamng.remotecontrol.ui.settings.TiltIntroCard
import com.beamng.remotecontrol.ui.settings.TiltWizard
import com.beamng.remotecontrol.ui.theme.RemoteTheme
import com.beamng.remotecontrol.ui.theme.ThemeMode
import com.beamng.remotecontrol.ui.theme.ThemeState
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.screenBackground
import java.io.File
import java.util.Locale
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Not a check but a camera: draws the screens to app/build/screens/<language>/ for a
 * person to look at (design work, translations that no longer fit). Skipped unless
 * asked for, see testOptions in app/build.gradle.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land-xhdpi", application = android.app.Application::class)
class ScreenshotTest {

    private val languages = System.getProperty("screens").orEmpty().split(',').filter { it.isNotBlank() }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var shown by mutableStateOf<Pair<String, @Composable () -> Unit>?>(null)
    private var started = false

    /** One activity per test; screens and languages are swapped inside it, which is far quicker than new ones. */
    private fun shoot(name: String, rounds: Int = 4, before: () -> Unit = {}, content: @Composable () -> Unit) {
        assumeTrue("only with -Pscreens=<languages>", languages.isNotEmpty())
        // The drive screen redraws every frame and would never count as idle.
        compose.mainClock.autoAdvance = false
        if (!started) {
            started = true
            shown = languages.first() to content
            compose.setContent { shown?.let { (language, screen) -> key(language, screen) { InLanguage(language, screen) } } }
        }
        for (language in languages) {
            compose.runOnUiThread { shown = language to content }
            repeat(rounds) { round ->
                if (round == rounds - 2) before()
                compose.mainClock.advanceTimeBy(200)
                compose.waitForIdle()
                Thread.sleep(60) // real time: the rendered parts are decoded on a background thread
            }
            compose.runOnUiThread { save(compose.activity.window.decorView, File("build/screens/$language/$name.png")) }
        }
    }

    private fun save(view: View, file: File) {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @Composable
    private fun InLanguage(tag: String, content: @Composable () -> Unit) {
        val base = LocalContext.current
        val configuration = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        val context = base.createConfigurationContext(configuration)
        CompositionLocalProvider(
            LocalContext provides context, LocalConfiguration provides configuration,
        ) { RemoteTheme(content = content) }
    }

    private var engine = ModProtocol.EngineState.RUNNING
    private val telemetry
        get() = TelemetryUiState().apply {
            connected = true
            speedMs = 96f / 3.6f
            rpm = 4600f
            rpmScale = RpmScale(8000f, 6500f)
            gear = "4"
            fuel = 0.71f
            engTemp = 91f
            hasMotion = true
            gLat = 0.7f
            gLong = -0.4f
            gPeak = 1.3f
            cruiseOn = true
            engine = this@ScreenshotTest.engine
            lights[Receivepacket.INDEX_TC] = true
            lights[Receivepacket.INDEX_SIGNAL_L] = true
        }

    private val mod = ModControls(
        showShift = true, showHandbrake = true, showHorn = true, showLights = true, showDriveMode = true,
        show4wd = true, showNitrous = true, showDoors = true, showLowRange = true, showDiffLock = true,
        showCamera = true, showGearbox = true, showReset = true, showPause = true, showMap = true, showWalk = true,
        showInteract = true, showMenu = true, showSlowMo = true, showCruise = true, showClutch = true, showStart = true,
        onMenuPad = {}, handbrakeHold = false, hornOnHub = false, features = 0b1111, handbrakeOn = false,
        onButton = { _, _ -> }, onHandbrake = {},
    )

    @Composable
    private fun Drive(
        layout: DashLayout = DashLayout.MODERN, mod: ModControls? = this.mod, gForce: Boolean = false,
        control: Int = SettingsManager.CONTROL_SLIDER, split: Boolean = false, dashOnly: Boolean = false,
        wheel: WheelStyle = WheelStyle.SPORT, pedals: PedalStyle = PedalStyle.SPORT, shifter: ShiftStyle = ShiftStyle.LEVER,
        mirrored: Boolean = false, damage: String? = null, open: Boolean = false, car: CarView? = null, steer: Float = 0.2f, route: String? = null, road: Boolean = false,
        laps: String? = null, news: LapNews? = null, lapList: Boolean = false, brakes: String? = null, drift: Float? = null,
    ) = DriveScreen(
        telemetry = telemetry.apply { this.damage = damage?.let { DamageReport.parse(it)!! }; this.car = car; route(route); this.laps = laps?.let { LapInfo.parse(it)!!.laps }; lapNews = news; this.brakes = brakes?.let { BrakeHeat.parse(it)!! }; driftDeg = drift }, lapsOpen = lapList, roadOpen = road, showDamage = true, damageOpen = open, metricUnits = true, controlType = control, dashboardOnly = dashOnly,
        perfTimerEnabled = false, showGForce = gForce, analogPedals = true, splitPedals = split, layout = layout,
        mirrored = mirrored, mod = mod, wheelLockDeg = 450f, wheelStyle = wheel, pedalStyle = pedals, shiftStyle = shifter, wheelScale = 1f, wheelRest = null,
        wheelRestStrength = { 1f }, wheelGameAngle = { null }, onWheelHeld = {}, onLookDrag = null, steering = { steer },
        onThrottle = {}, onBrake = {}, onSteerLeft = {}, onSteerRight = {}, onWheel = {}, onWheelRelease = {},
        onOpenSettings = {},
    )

    /** A real place: gridmap v2, asked from the running game. */
    private fun TelemetryUiState.route(message: String?) {
        route = message?.let { RouteInfo.parse(it)!!.route }
        road = RoadShape.parse(
            "RCPR|-122|-188|619,-900;619,5;619,23;626,282;644,368;720,422;712,1007;640,1015;564,1045;516,1113;505,1154;-507,1182;-509,1133;-521,1055|" +
                "619,23;622,-360;620,-620/720,422;780,433;1221,442;1551,444;2283,438/712,1007;776,997;1345,1000;1518,1009;1613,1018/505,1154;496,1191;486,1279;477,1456;476,1927;469,2495",
        )
        placeOnMap = CarPlaceOnMap(-60f, -230f, 0.02f, 1f)
    }

    @Test fun directions() {
        val next = "RCPN|1800|90|200|-90|300|0"
        for (l in listOf(false, true)) {
            ui(l, "nav-strip") { Drive(route = next) }
            ui(l, "nav-road") { Drive(route = next, road = true) }
            ui(l, "nav-near") { Drive(DashLayout.CABIN, route = "RCPN|1600|-90|40|30|900|0") }
            ui(l, "nav-tilt") { Drive(route = next, control = SettingsManager.CONTROL_GYROSCOPE, split = true) }
            ui(l, "nav-mirrored-road") { Drive(DashLayout.CABIN, route = next, road = true, mirrored = true) }
            ui(l, "nav-only") { Drive(DashLayout.DRIFT, route = next, dashOnly = true) }
            ui(l, "nav-wrong") { Drive(DashLayout.CLASSIC, route = "RCPN|2100|0|0|0|0|1") }
            ui(l, "nav-straight") { Drive(DashLayout.RACE, route = "RCPN|18800|0|0|0|0|0") }
            ui(l, "nav-target") { Drive(DashLayout.TELEMETRY, route = "RCPN|80|0|0|0|0|0") }
            ui(l, "nav-arrived") { Drive(DashLayout.RETRO, route = "RCPN|arrived") }
            ui(l, "nav-dial") { MountedScreen({ 0f }, { 0f }, 450f, true, MountedLook(), telemetry.apply { route(next) }, true, mod, {}, {}) }
        }
        telemetry.route(null)
    }

    @Test fun lapTimes() {
        val third = "RCPT|r|3|5|52849|-420|225200|85100|2|1|87340,85100"
        for (l in listOf(false, true)) {
            ui(l, "lap-strip") { Drive(laps = third) }
            ui(l, "lap-list") { Drive(laps = third, lapList = true) }
            ui(l, "lap-behind") { Drive(DashLayout.CLASSIC, laps = "RCPT|r|4|5|62500|610|225200|85100|2|1|87340,85100,86400") }
            ui(l, "lap-first") { Drive(DashLayout.RACE, laps = "RCPT|r|1|5|31400||31400||0|1|") }
            ui(l, "lap-record") { Drive(DashLayout.CABIN, laps = third, news = LapNews(3, 84680, -420, true)) }
            ui(l, "lap-slower") { Drive(DashLayout.RETRO, laps = third, news = LapNews(4, 86020, 1340, false)) }
            ui(l, "lap-finished") { Drive(DashLayout.TELEMETRY, laps = "RCPT|f|5|5|0||428310|84680|3|1|87340,85100,84680,86020,85170") }
            ui(l, "lap-list-full") { Drive(DashLayout.CABIN, laps = "RCPT|r|8|0|12100|130|625200|84680|3|1|87340,85100,84680,86020,85170,86000,85900", lapList = true, mirrored = true) }
            ui(l, "lap-tilt") { Drive(laps = third, control = SettingsManager.CONTROL_GYROSCOPE, split = true) }
            ui(l, "lap-only") { Drive(DashLayout.MINIMAL, laps = third, dashOnly = true) }
            fun dial(name: String, laps: String, news: LapNews? = null) = ui(l, "lap-dial-$name") {
                MountedScreen({ 0f }, { 0f }, 450f, true, MountedLook(), telemetry.apply { this.laps = LapInfo.parse(laps)!!.laps; lapNews = news }, true, mod, {}, {})
            }
            dial("ahead", third)
            dial("first", "RCPT|r|1|5|31400||31400||0|1|")
            dial("record", third, LapNews(3, 84680, -420, true))
        }
        ThemeState.colorBlind = true
        for (l in listOf(false, true)) ui(l, "cb-lap-list") { Drive(laps = third, lapList = true) }
        ThemeState.colorBlind = false
    }

    /** With -PcarPicture=<folder> on a car of the game as well. */
    @Test fun brakes() {
        val folder = System.getProperty("carPicture").orEmpty()
        val own = if (folder.isEmpty()) null else CarView.decode(CarPictureInfo.parse(File(folder, "car.txt").readText())!!, File(folder, "car.png").readBytes())
        val some = "RCPK|FR,w,385;FL,h,412;RR,n,206;RL,n,214"
        val worst = "RCPK|FR,x,742;FL,m,1180;RR,c,96;RL,h,466"
        for (l in listOf(false, true)) {
            for (car in listOfNotNull(own).plus(null)) {
                val n = if (car == null) "" else "-own"
                ui(l, "brake-some$n") { Drive(DashLayout.DRIFT, brakes = some, car = car) }
                ui(l, "brake-turned$n") { Drive(DashLayout.DRIFT, brakes = worst, drift = 25f, dashOnly = true, car = car) }
                ui(l, "brake-side$n") { Drive(DashLayout.DRIFT, brakes = worst, drift = -80f, dashOnly = true, car = car) }
            }
        }
        ThemeState.colorBlind = true
        ui(false, "cb-brake") { Drive(DashLayout.DRIFT, brakes = worst) }
        ThemeState.colorBlind = false
    }

    @Composable
    private fun Menu(ip: String?, name: String?, usb: Boolean, layout: DashLayout = DashLayout.CABIN, search: SearchUi? = null) = MainMenuScreen(
        savedPcIp = ip, savedPcName = name, layout = layout,
        controlType = SettingsManager.CONTROL_SLIDER, wheel = WheelStyle.SPORT, search = search, usbCable = usb,
        onConnect = {}, onConnectUsb = {}, onNewPc = {}, onCancel = {}, onScanQr = {}, onEnterCode = {},
        onDashboard = {}, onControls = {}, onSetupGuide = {}, onSettings = {},
    )

    @Test fun menuFirstRun() = shoot("menu-first") { Menu(null, null, usb = false) }
    @Test fun menuSaved() = shoot("menu-saved") { Menu("192.168.1.10", "UMUT-PC", usb = false) }
    @Test fun menuUsb() = shoot("menu-usb") { Menu("192.168.1.10", "UMUT-PC", usb = true) }

    @Test fun newVersion() {
        val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
        settings.latestVersion = "3.0.11"
        settings.newsFile = News.bundled(ApplicationProvider.getApplicationContext<Context>()).replace("3.0.10", "3.0.11")
        for (l in listOf(false, true)) {
            ui(l, "menu-update") {
                MainMenuScreen(
                    savedPcIp = "192.168.1.10", savedPcName = "UMUT-PC", layout = DashLayout.CABIN,
                    controlType = SettingsManager.CONTROL_SLIDER, wheel = WheelStyle.SPORT, search = null, usbCable = false,
                    onConnect = {}, onConnectUsb = {}, onNewPc = {}, onCancel = {}, onScanQr = {}, onEnterCode = {},
                    onDashboard = {}, onControls = {}, onSetupGuide = {}, onSettings = {}, update = UpdateUi("3.0.10", "3.0.9"),
                )
            }
            ui(l, "news") { SettingsScreen(settings, onBack = {}, onSetupGuide = {}, initialSection = SettingsSection.NEWS) }
        }
    }

    /** With -PcarPicture=<folder> on a car of the game, else on the drawn one. */
    @Test fun damage() {
        val folder = System.getProperty("carPicture").orEmpty()
        val car = if (folder.isEmpty()) null else CarView.decode(CarPictureInfo.parse(File(folder, "car.txt").readText())!!, File(folder, "car.png").readBytes())
        val few = "RCPD|930010|FL1,FR0,RL0,RR8|radiator"
        val many = "RCPD|972020|FL1,FR1,RL9,RR9|locked,radiator,oilpan,hot,exhaust"
        for (blind in listOf(false, true)) {
            ThemeState.colorBlind = blind
            val n = if (blind) "cb-" else ""
            for (l in listOf(false, true)) {
                ui(l, n + "dmg-button") { Drive(damage = few) }
                ui(l, n + "dmg-few") { Drive(damage = few, open = true, car = car) }
                ui(l, n + "dmg-many") { Drive(damage = many, open = true, car = car) }
            }
        }
        ThemeState.colorBlind = false
        ui(false, "dmg-drawn") { Drive(damage = many, open = true) }
        ui(false, "dmg-tilt") { Drive(damage = many, control = SettingsManager.CONTROL_GYROSCOPE, split = true, car = car) }
        ui(false, "dmg-mirrored") { Drive(damage = many, mirrored = true, open = true, car = car) }
        ui(false, "dmg-only") { Drive(damage = many, dashOnly = true) }
        ui(false, "dmg-cabin") { Drive(DashLayout.CABIN, damage = many, open = true, car = car) }
    }

    /** The arranging screen, at rest and with something in hand. */
    @Test fun arranging() {
        fun look(layout: DashLayout = DashLayout.MODERN, control: Int = SettingsManager.CONTROL_SLIDER, mod: ModControls? = this.mod) = ArrangeLook(
            control, true, layout, WheelStyle.SPORT, PedalStyle.SPORT, ShiftStyle.LEVER, metric = true, gForce = false, mod = mod,
        )
        fun scene(light: Boolean, name: String, start: DriveArrangement, look: ArrangeLook = look(), act: Arranger.() -> Unit = {}) {
            lateinit var arranger: Arranger
            ui(light, name, before = { compose.runOnUiThread { arranger.act() } }) {
                arranger = remember { Arranger(start, look.thumbs, look.controlType == SettingsManager.CONTROL_BUTTONS, look::parts) }
                ArrangeScreen(arranger, look, {}, {})
            }
        }
        val fixed = DriveArrangement()
        val free = DriveArrangement(free = true)
        val tilt = SettingsManager.CONTROL_GYROSCOPE
        for (l in listOf(false, true)) {
            scene(l, "arr-fixed", fixed)
            scene(l, "arr-key", fixed) { take(slots.getValue(8).center); move(slots.getValue(1).center) }
            scene(l, "arr-shifter", fixed) { take(parts.getValue(DrivePart.SHIFTER).center); move(parts.getValue(DrivePart.START).center) }
            scene(l, "arr-wheel", fixed) { take(parts.getValue(DrivePart.STEER).center); move(parts.getValue(DrivePart.GAS).center) }
            scene(l, "arr-free", free)
            scene(l, "arr-free-move", free) { take(rectOf(DrivePart.START)!!.center); move(rectOf(DrivePart.START)!!.center + Offset(-u * 12, u * 3)) }
            scene(l, "arr-free-taken", free) { take(rectOf(DrivePart.SHIFTER)!!.center); move(rectOf(DrivePart.GAUGES)!!.center) }
        }
        scene(false, "arr-small", DriveArrangement(brakePercent = 75, gasPercent = 60, wheelPercent = 70, swapped = true))
        scene(false, "arr-mirrored", DriveArrangement(mirrored = true))
        scene(false, "arr-tilt", fixed, look(control = tilt))
        scene(false, "arr-tilt-free", free, look(control = tilt))
        scene(false, "arr-cabin", fixed, look(DashLayout.CABIN))
        scene(false, "arr-cabin-free", free, look(DashLayout.CABIN))
        scene(false, "arr-stock", fixed, look(mod = null))
        scene(false, "arr-arrows", fixed, look(control = SettingsManager.CONTROL_BUTTONS))
        ui(false, "arr-settings") { Column(Modifier.background(screenBackground())) { ArrangeRow(3.6.dp) {} } }
    }

    /** Red and green as yellow and blue, on every dashboard. */
    @Test fun colorBlind() {
        ThemeState.colorBlind = true
        for (l in listOf(false, true)) {
            for (k in DashLayout.entries) ui(l, "cb-" + k.key) { Drive(k) }
            ui(l, "cb-game") { Drive(mod = mod.copy(showLights = false, showDriveMode = false, show4wd = false, showLowRange = false, showDiffLock = false, showNitrous = false, showDoors = false, handbrakeOn = true)) }
        }
        ThemeState.colorBlind = false
    }

    @Test fun menuSearching() = shoot("menu-searching") { Menu(null, null, usb = false, search = SearchUi(SweepPhase.FULL_SEARCH, 0.4f)) }
    @Test fun codeCard() = shoot("code-card") { ManualCodeCard({}, {}, {}) }

    @Test fun driveMod() = shoot("drive-mod") { Drive() }
    @Test fun driveStock() = shoot("drive-stock") { Drive(mod = null) }
    @Test fun driveGForce() = shoot("drive-gforce") { Drive(DashLayout.RACE, gForce = true, wheel = WheelStyle.FORMULA) }
    @Test fun driveGameKeys() = shoot("drive-gamekeys") { Drive(mod = mod.copy(showLights = false, showDriveMode = false, show4wd = false, showLowRange = false, showDiffLock = false, showNitrous = false, showDoors = false)) }
    @Test fun driveTilt() = shoot("drive-tilt-split") { Drive(control = SettingsManager.CONTROL_GYROSCOPE, split = true) }
    /** A second phone as pedals: by hand, on a board in each of its states, and where it is switched on. */
    @Test fun pedals() {
        val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
        settings.pedalPhone = SettingsManager.PEDAL_PHONE_FOOT
        for (light in listOf(false, true)) {
            ui(light, "pedal-hand") { HandPedals(true, true, PedalStyle.SPORT, {}, {}, {}, {}) }
            fun board(name: String, state: PedalRocker.State, level: Float = 0f, right: Boolean = true) =
                ui(light, "pedal-foot-$name") { BoardPedals(true, true, Board(state, level, right), {}, {}, {}) }
            board("gas", PedalRocker.State.READY, 0.62f)
            board("brake-swapped", PedalRocker.State.READY, -0.3f, right = false)
            board("rest", PedalRocker.State.READY)
            board("first", PedalRocker.State.NOT_TAUGHT)
            board("lifted", PedalRocker.State.LIFTED)
            ui(light, "lesson-before") { BoardWizard(settings, live = false) {} }
            ui(light, "lesson-count") { BoardWizard(settings, live = false, startSeconds = 5) {} }
            for ((name, lesson) in boardLessons()) ui(light, "lesson-$name") { BoardWizard(settings, lesson, live = false, startSeconds = 0) {} }
            settings.boardEnds = BoardEnds(0f, 24f, -17f)
            ui(light, "pedal-settings") { Column(Modifier.fillMaxSize().background(Graphite.Bg1).padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { PedalPhoneControls(settings, 2.3.dp) } }
        }
        settings.resetAll()
    }

    /** A phone fixed to a wheel: driving, at the rev limit, crooked before the first use, without keys. */
    @Test fun mounted() {
        val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
        settings.controlType = SettingsManager.CONTROL_GYROSCOPE
        settings.isWheelTurns = true
        settings.isWheelMounted = true
        for (light in listOf(false, true)) {
            settings.wheelTurnDeg = 270
            fun screen(name: String, angle: Float, phone: Float = angle, set: Boolean = true, speed: Float = 26.7f, rpm: Float = 4600f, look: MountedLook = MountedLook(), lock: Float = 450f) = ui(light, "mount-$name") {
                val state = remember {
                    TelemetryUiState().apply {
                        speedMs = speed
                        this.rpm = rpm
                        gear = if (speed > 0f) "4" else "N"
                    }
                }
                MountedScreen({ angle }, { phone }, lock, set, look, state, true, mod, {}, {})
            }
            screen("drive", 0f)
            screen("270", 270f, speed = 9.2f, lock = 270f)
            screen("limit", 80f, rpm = 6450f)
            screen("plain", 180f, rpm = 6450f, look = MountedLook(List(6) { null }))
            val six = listOf(MountKey.HORN, MountKey.HEADLIGHTS, MountKey.HANDBRAKE, MountKey.SHIFT_UP, MountKey.CAMERA, MountKey.SHIFT_DOWN)
            screen("six", 0f, look = MountedLook(six))
            screen("six-turned", 60f, look = MountedLook(six))
            screen("six-standing", 0f, speed = 0f, rpm = 800f, look = MountedLook(listOf(MountKey.SIGNAL_LEFT, MountKey.HAZARD, MountKey.ESC, MountKey.SIGNAL_RIGHT, MountKey.DIFF_LOCK, MountKey.RECOVER)))
            screen("two", 0f, look = MountedLook(listOf(null, MountKey.HORN, null, null, MountKey.HANDBRAKE, null)))
            settings.mountKeys = six
            ui(light, "mount-keys") { MountKeysScreen(settings) {} }
            screen("first", 9f, set = false, speed = 0f, rpm = 800f)
            ui(light, "mount-settings") { Column(Modifier.fillMaxSize().background(Graphite.Bg1).padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { WheelTurnControls(settings, 2.3.dp) } }
        }
        settings.resetAll()
    }

    /** The simple screen of the wheel turns at a quarter, a half and one and a quarter turns. */
    @Test fun wheelTurns() {
        for ((name, angle) in listOf("straight" to 0f, "quarter" to 90f, "half" to 180f, "full" to 450f, "left" to -200f)) for (light in listOf(false, true)) {
            ui(light, "turn-$name") {
                TurnFrame({ angle }, 450f, telemetry, true, mod, PedalStyle.SPORT, true, false, {}, {}, {}) { _, _ ->
                    Drive(control = SettingsManager.CONTROL_GYROSCOPE, split = true, steer = angle / 450f)
                }
            }
        }
    }

    @Test fun driveDashOnly() = shoot("drive-dash-only") { Drive(DashLayout.CLASSIC, dashOnly = true) }
    @Test fun driveCabin() = shoot("drive-cabin") { Drive(DashLayout.CABIN) }
    @Test fun driveCabinTilt() = shoot("drive-cabin-tilt") { Drive(DashLayout.CABIN, control = SettingsManager.CONTROL_GYROSCOPE, split = true, wheel = WheelStyle.CLASSIC) }
    @Test fun driveCabinStock() = shoot("drive-cabin-stock") { Drive(DashLayout.CABIN, mod = null, wheel = WheelStyle.YOKE) }
    @Test fun driveCabinOnly() = shoot("drive-cabin-only") { Drive(DashLayout.CABIN, dashOnly = true) }
    private fun ui(light: Boolean, name: String, before: () -> Unit = {}, content: @Composable () -> Unit) {
        ThemeState.mode = if (light) ThemeMode.LIGHT else ThemeMode.DARK
        ThemeState.loaded = true
        shoot((if (light) "light-" else "dark-") + name, before = before, content = content)
        ThemeState.mode = ThemeMode.DARK
    }

    @Test fun dashboardSettings() {
        val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
        settings.isLapsShown = true
        val u = 2.1.dp
        ui(false, "dash-settings") { Column(Modifier.fillMaxSize().background(Graphite.Bg1), verticalArrangement = Arrangement.Bottom) { Column(Modifier.wrapContentHeight(Alignment.Bottom, unbounded = true)) { DashboardSection(settings, u) } } }
        settings.resetAll()
    }

    /** Every pedal set and every shifter on the drive screen, and the pages where they are chosen. */
    @Test fun partSets() {
        for (l in listOf(false, true)) {
            for (p in PedalStyle.entries) { ui(l, "warmup") { Drive(pedals = p) }; ui(l, "p-" + p.key) { Drive(pedals = p) } }
            for (v in ShiftStyle.entries) { ui(l, "warmup") { Drive(shifter = v) }; ui(l, "v-" + v.key) { Drive(shifter = v) } }
        }
    }
    @Test fun presetSets() {
        for (l in listOf(false, true)) {
            for (p in com.beamng.remotecontrol.ui.settings.DrivePreset.entries) {
                val s = p.setup
                ui(l, "warmup") { Drive(s.dash, wheel = s.wheel, pedals = s.pedals, shifter = s.shifter, gForce = s.gForce) }
                ui(l, "t-" + p.name.lowercase()) { Drive(s.dash, wheel = s.wheel, pedals = s.pedals, shifter = s.shifter, gForce = s.gForce) }
            }
            ui(l, "t-cabin") { Drive(DashLayout.CABIN, wheel = WheelStyle.CLASSIC, pedals = PedalStyle.CLASSIC, shifter = ShiftStyle.CLASSIC) }
        }
    }
    @Test @Config(qualifiers = "w800dp-h1900dp-xhdpi") fun partChoice() {
        val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
        settings.controlType = SettingsManager.CONTROL_SLIDER
        for (l in listOf(false, true)) repeat(2) { ui(l, "secim") {
            RemoteTheme { Column(Modifier.background(com.beamng.remotecontrol.ui.theme.Graphite.Bg1).padding(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
                WheelPage(settings, 3.6.dp)
                PedalsPage(settings, 3.6.dp)
            } }
        } }
    }
    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi") fun smallPhone() { ui(false, "mod-169") { Drive() }; ui(false, "tilt-169") { Drive(control = SettingsManager.CONTROL_GYROSCOPE, split = true) } }
    @Test @Config(qualifiers = "w1024dp-h640dp-land-hdpi") fun tablet() { ui(false, "mod-tab") { Drive() }; ui(false, "tilt-tab") { Drive(control = SettingsManager.CONTROL_GYROSCOPE, split = true) }; ui(true, "mod-tab") { Drive() } }
    @Test @Config(qualifiers = "w800dp-h1300dp-xhdpi") fun directionsSettings() {
        for (l in listOf(false, true)) ui(l, "voice-missing") { Column(Modifier.fillMaxSize().background(Graphite.Bg1)) { VoiceCard(true, 3.6.dp, {}, {}); VoiceCard(false, 3.6.dp, {}, {}) } }
        shoot("nav-settings") { SettingsScreen(SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>()).also { it.isRouteShown = true; it.isRouteSpoken = true }, onBack = {}, onSetupGuide = {}, initialSection = SettingsSection.DASHBOARD) }
    }
    @Test @Config(qualifiers = "w840dp-h720dp-land-hdpi") fun directionsFoldable() {
        ui(false, "nav-fold") { Drive(route = "RCPN|18800|90|880|-90|990|0") }
        ui(false, "nav-fold-wrong") { Drive(route = "RCPN|2100|0|0|0|0|1") }
        ui(false, "nav-fold-road") { Drive(route = "RCPN|1800|90|200|-90|300|0", road = true) }
        telemetry.route(null)
    }
    @Test @Config(qualifiers = "w840dp-h720dp-land-hdpi") fun foldable() {
        ui(false, "pad-fold") { MenuPad(connected = true, onMenu = { _, _ -> }, onClose = {}) }
        ui(false, "walk-fold") { WalkScreen(true, false, false, true, true, true, true, { _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}) }
    }
    @Test fun gaugeLayouts() { for (l in listOf(false, true)) for (k in DashLayout.entries) ui(l, "k-" + k.key) { Drive(k) } }
    @Test fun languages() { for (l in listOf(false, true)) ui(l, "game") { Drive(mod = mod.copy(showLights = false, showDriveMode = false, show4wd = false, showLowRange = false, showDiffLock = false, showNitrous = false, showDoors = false, handbrakeOn = true)) } }

    /** The start/stop button in each state, and in each place it can stand. */
    @Test fun startKey() {
        val tilt = SettingsManager.CONTROL_GYROSCOPE
        for (l in listOf(false, true)) {
            for (state in listOf("warmup", "")) ui(l, state + "start-states") {
                Column(Modifier.fillMaxSize().background(screenBackground()), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
                    for (size in listOf(100.dp, 62.dp)) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                        for (s in ModProtocol.EngineState.entries.drop(1)) StartKey(TelemetryUiState().apply { engine = s }, size, {})
                        StartKey(TelemetryUiState().apply { engine = ModProtocol.EngineState.RUNNING; isElectric = true }, size, {})
                    }
                }
            }
            ui(l, "start-wheel") { Drive() }
            ui(l, "start-left-handed") { Drive(mirrored = true) }
            ui(l, "start-cabin") { Drive(DashLayout.CABIN) }
            for (keys in 0..3) ui(l, "start-tilt-$keys") {
                Drive(mod = mod.copy(showHorn = keys > 0, showHandbrake = keys > 1, showClutch = keys > 2), control = tilt, split = true)
            }
            ui(l, "start-tilt-left-handed") { Drive(control = tilt, split = true, mirrored = true) }
            ui(l, "start-tilt-cabin") { Drive(DashLayout.CABIN, control = tilt, split = true) }
        }
    }

    @Test fun walkingScreens() {
        for (l in listOf(false, true)) {
            for (n in listOf("warmup", "")) {
                ui(l, n + "pad") { MenuPad(connected = true, onMenu = { _, _ -> }, onClose = {}) }
                ui(l, n + "walk") { WalkScreen(true, true, false, true, false, true, true, { _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}) }
            }
            ui(l, "walk4") { WalkScreen(true, false, false, true, true, true, true, { _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}) }
            ui(l, "walk-left-handed") { WalkScreen(true, true, true, true, false, false, true, { _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}) }
        }
    }

    @Test fun driveScreens() {
        for (l in listOf(false, true)) {
            ui(l, "mod") { Drive() }
            ui(l, "game") { Drive(mod = mod.copy(showLights = false, showDriveMode = false, show4wd = false, showLowRange = false, showDiffLock = false, showNitrous = false, showDoors = false, handbrakeOn = true)) }
            ui(l, "vehicle") { Drive(mod = mod.copy(showLights = false), gForce = true) }
            ui(l, "tilt") { Drive(control = SettingsManager.CONTROL_GYROSCOPE, split = true) }
            ui(l, "arrows") { Drive(control = SettingsManager.CONTROL_BUTTONS) }
            ui(l, "cabin") { Drive(DashLayout.CABIN) }
            ui(l, "pad") { MenuPad(connected = true, onMenu = { _, _ -> }, onClose = {}) }
            ui(l, "walk") {
                WalkScreen(true, false, false, true, false, true, true, { _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {})
            }
        }
    }

    /** Each layout alone, in the shape it gets beside the wheel and the pedals. */
    @Test fun dashes() {
        for (layout in DashLayout.entries) shoot("dash-" + layout.key) {
            Box(Modifier.size(504.dp, 360.dp).background(screenBackground()).padding(12.dp)) {
                DashArea(layout, sampleDashState(), 336.dp / 66, Modifier.fillMaxSize())
            }
        }
    }

    /** The car from above, straight on and in slides to both sides; positive = it travels to the right of its nose. */
    @Test fun driftAngles() {
        for (slip in listOf(0f, 25f, -25f, 60f, -110f)) shoot("drift-" + slip.toInt()) {
            Box(Modifier.size(504.dp, 360.dp).background(screenBackground()).padding(12.dp)) {
                DashArea(DashLayout.DRIFT, sampleDashState().apply { telemetry.driftDeg = slip }, 336.dp / 66, Modifier.fillMaxSize())
            }
        }
    }

    /**
     * The player's own car. With -PcarPicture=<folder> a picture the game took (car.png and its
     * "RCPI|..." line in car.txt), else a plain block: game artwork is not part of this repository.
     */
    @Test fun ownCar() {
        val folder = System.getProperty("carPicture").orEmpty()
        val (line, data) = if (folder.isNotEmpty()) {
            File(folder, "car.txt").readText() to File(folder, "car.png").readBytes()
        } else {
            val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawRect(160f, 20f, 352f, 492f, android.graphics.Paint().apply { color = 0xFF7A8CA0.toInt() })
            val png = java.io.ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            "RCPI|1|${png.size}|460|-75,130;75,130;-75,-130;75,-130|0,-65,205,fff0dc,1;0,65,205,fff0dc,1;1,-70,-215,ff1000,0;1,70,-215,ff1000,0" to png
        }
        val info = CarPictureInfo.parse(line)!!
        val car = CarView.decode(info, data)!!
        val red = { l: CarLamp -> l.at.y < 0f && (l.rgb shr 8 and 0xFF) < 0x40 }
        val signal = { l: CarLamp -> l.at.x < 0f && (l.rgb shr 8 and 0xFF) in 0x40..0x68 }
        fun state(slip: Float, smoke: Float, loose: Boolean, lit: (CarLamp) -> Float) = sampleDashState().apply {
            telemetry.driftDeg = slip
            telemetry.car = car
            val lamps = FloatArray(1 + (info.lamps.maxOfOrNull { it.value } ?: 0))
            for (lamp in info.lamps) lamps[lamp.value] = lit(lamp)
            telemetry.carLive = CarLive(
                info.id, lamps,
                FloatArray(info.wheels.size) { if (info.wheels[it].y < 0f) smoke else 0f }, BooleanArray(info.wheels.size) { loose },
            )
        }
        for (mode in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) {
            ThemeState.mode = mode
            ThemeState.loaded = true
            for ((name, s) in listOf(
                "off" to state(0f, 0f, false) { 0f },
                "lit" to state(0f, 0f, false) { if (it.beam) 1f else if (red(it)) 0.3f else 0f },
                "brake" to state(0f, 0f, false) { if (it.beam || red(it) || signal(it)) 1f else 0f },
                "smoke" to state(38f, 1f, false) { if (it.beam) 1f else if (red(it)) 0.3f else 0f },
                "dust" to state(-60f, 1f, true) { 0f },
            )) {
                shoot("car-${mode.name.lowercase()}-$name", rounds = 9) { // long enough for the smoke to build up
                    Box(Modifier.size(504.dp, 360.dp).background(screenBackground()).padding(12.dp)) {
                        DashArea(DashLayout.DRIFT, s, 336.dp / 66, Modifier.fillMaxSize())
                    }
                }
            }
        }
        ThemeState.mode = ThemeMode.DARK
    }

    /** The daylight palette, where a colour made for the night shows itself. */
    @Test fun light() {
        ThemeState.mode = ThemeMode.LIGHT
        ThemeState.loaded = true
        shoot("light-drive") { Drive() }
        shoot("light-menu") { Menu("192.168.1.10", "UMUT-PC", usb = true) }
        shoot("light-menu-modern") { Menu("192.168.1.10", "UMUT-PC", usb = false, layout = DashLayout.MODERN) }
        shoot("light-settings") { SettingsScreen(SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>()), onBack = {}, onSetupGuide = {}) }
        shoot("light-guide") { SetupGuideScreen(phoneIp = "192.168.1.5", onBack = {}) }
        ThemeState.mode = ThemeMode.DARK
    }

    @Test fun menuPad() = shoot("menu-pad") { MenuPad(connected = true, onMenu = { _, _ -> }, onClose = {}) }

    @Test fun resetQuestion() {
        for (light in listOf(false, true)) ui(light, "reset") { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ResetCard({}, {}) } }
    }

    @Test fun settings() {
        val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
        settings.controlType = SettingsManager.CONTROL_SLIDER
        settings.lastModVersion = "2.6.0"
        for (section in SettingsSection.entries) {
            shoot("settings-" + section.name.lowercase()) { SettingsScreen(settings, onBack = {}, onSetupGuide = {}, initialSection = section) }
        }
        for (page in SettingsPage.entries) shoot("page-" + page.name.lowercase()) { SettingsScreen(settings, onBack = {}, onSetupGuide = {}, initialPage = page) }
    }

    /** What only a phone without a gyroscope shows. */
    @Test fun tiltLearning() {
        val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
        settings.controlType = SettingsManager.CONTROL_GYROSCOPE
        settings.isTiltIntroSeen = true
        shoot("tilt-question") { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TiltIntroCard({}, {}) } }
        for ((i, moment) in tiltMoments().withIndex()) shoot("tilt-$i") { TiltWizard(settings, moment, live = false) {} }
        settings.isWalkGyroAim = true
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        shadowOf(manager).addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER))
        shoot("tilt-guide") { SetupGuideScreen(phoneIp = "192.168.1.5", onBack = {}, initialChapter = GuideChapter.TROUBLE) }
        shoot("tilt-walk") { Column(Modifier.background(Color(0xFF151820)).verticalScroll(rememberScrollState(900))) { WalkLookPage(settings, 3.6.dp, noGyroscope = true) } }
        shoot("tilt-settings") { Column { ControlPage(settings, 3.6.dp, noGyroscope = true, {}, startOpen = true) } }
    }

    @Test fun guide() {
        for (chapter in GuideChapter.entries) {
            shoot("guide-" + chapter.name.lowercase()) { SetupGuideScreen(phoneIp = "192.168.1.5", onBack = {}, initialChapter = chapter) }
        }
    }
}
