package com.beamng.remotecontrol

import android.content.Context
import android.content.res.Configuration
import android.util.DisplayMetrics
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.beamng.remotecontrol.network.News
import com.beamng.remotecontrol.network.UdpDiscovery.SweepPhase
import com.beamng.remotecontrol.protocol.DamageKind
import com.beamng.remotecontrol.protocol.DamageReport
import com.beamng.remotecontrol.protocol.LapInfo
import com.beamng.remotecontrol.protocol.LapNews
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.settings.MountKey
import com.beamng.remotecontrol.ui.settings.MountKeysScreen
import com.beamng.remotecontrol.protocol.RouteInfo
import com.beamng.remotecontrol.settings.DriveArrangement
import com.beamng.remotecontrol.input.BoardEnds
import com.beamng.remotecontrol.input.BoardLesson
import com.beamng.remotecontrol.input.PedalRocker
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.AppLanguage
import com.beamng.remotecontrol.ui.GuideChapter
import com.beamng.remotecontrol.ui.ManualCodeCard
import com.beamng.remotecontrol.ui.SetupGuideScreen
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.arrange.ArrangeLook
import com.beamng.remotecontrol.ui.arrange.ArrangeScreen
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.drive.DriveScreen
import com.beamng.remotecontrol.ui.drive.MenuPad
import com.beamng.remotecontrol.ui.drive.ModControls
import com.beamng.remotecontrol.ui.drive.BoardPedals
import com.beamng.remotecontrol.ui.drive.BoardReading
import com.beamng.remotecontrol.ui.drive.HandPedals
import com.beamng.remotecontrol.ui.drive.MountedLook
import com.beamng.remotecontrol.ui.drive.MountedScreen
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.TurnFrame
import com.beamng.remotecontrol.ui.drive.WalkScreen
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.menu.MainMenuScreen
import com.beamng.remotecontrol.ui.menu.SearchUi
import com.beamng.remotecontrol.ui.menu.UpdateUi
import com.beamng.remotecontrol.ui.settings.CheckState
import com.beamng.remotecontrol.ui.settings.ControlPage
import com.beamng.remotecontrol.ui.settings.NewsSection
import com.beamng.remotecontrol.ui.settings.ResetCard
import com.beamng.remotecontrol.ui.settings.SettingsScreen
import com.beamng.remotecontrol.ui.settings.SettingsSection
import com.beamng.remotecontrol.ui.settings.TiltIntroCard
import com.beamng.remotecontrol.ui.settings.TiltWizard
import com.beamng.remotecontrol.ui.settings.VoiceCard
import com.beamng.remotecontrol.ui.settings.WalkLookPage
import com.beamng.remotecontrol.ui.settings.BoardWizard
import com.beamng.remotecontrol.ui.settings.PedalPhoneControls
import com.beamng.remotecontrol.ui.settings.SettingsPage
import com.beamng.remotecontrol.ui.settings.WheelTurnControls
import com.beamng.remotecontrol.ui.TroubleChapter
import com.beamng.remotecontrol.ui.tearsWord
import com.beamng.remotecontrol.ui.theme.RemoteTheme
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * No text may leave its place: every menu, settings page, guide chapter and control screen is laid out in
 * every language and on every shape of screen, and each text on it is measured. A new
 * translation or label that does not fit fails here, with its words in the message.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1200dp-h800dp-land-mdpi", application = android.app.Application::class)
class OverflowTest(private val language: String) {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private data class Screen(val name: String, val width: Int, val height: Int, val content: @Composable () -> Unit)

    private var shown by mutableStateOf<Screen?>(null)

    @Test fun everyTextStaysInItsPlace() {
        val settings = SettingsManager.getInstance(ApplicationProvider.getApplicationContext<Context>())
        settings.lastModVersion = "2.6.0"
        settings.controlType = SettingsManager.CONTROL_GYROSCOPE
        settings.isTiltIntroSeen = true
        settings.isSteeringSpeedLimited = true
        settings.isWalkGyroAim = true
        settings.isRouteShown = true
        settings.isRouteSpoken = true
        val pages = buildList<Pair<String, @Composable () -> Unit>> {
            add("menu, first run" to { Menu(null, null) })
            add("menu, first run, USB" to { Menu(null, null, usb = true) })
            add("menu, saved PC" to { Menu("192.168.100.100", "DESKTOP-9K2LQ7X") })
            add("menu, saved PC, USB" to { Menu("192.168.100.100", null, usb = true, control = SettingsManager.CONTROL_BUTTONS) })
            add("menu, trying the PC" to { Menu("192.168.1.2", null, search = SearchUi(SweepPhase.SAVED_PC, 0.5f)) })
            add("menu, searching" to { Menu(null, null, search = SearchUi(SweepPhase.FULL_SEARCH, 0.5f), control = SettingsManager.CONTROL_GYROSCOPE) })
            add("menu, new version" to { Menu("192.168.1.2", "DESKTOP-9K2LQ7X", usb = true, update = UpdateUi("3.10.10", "3.0.10")) })
            add("code card" to { ManualCodeCard({}, {}, {}) })
            for (section in SettingsSection.entries) add("settings, $section" to { SettingsScreen(settings, {}, {}, section) })
            for (page in SettingsPage.entries) add("settings, $page" to { SettingsScreen(settings, {}, {}, initialPage = page) })
            for (state in CheckState.entries) for (found in listOf("", "99.10.10")) add("news, $state $found" to {
                settings.latestVersion = found
                settings.newsFile = News.bundled(LocalContext.current).replace("3.0.10", "99.10.10")
                val u = minOf(LocalConfiguration.current.screenHeightDp / 100f, LocalConfiguration.current.screenWidthDp / 165f).dp
                Column(Modifier.width(u * 101).verticalScroll(rememberScrollState())) { NewsSection(settings, u, state) }
            })
            add("reset question" to { ResetCard({}, {}) })
            add("tilt question" to { TiltIntroCard({}, {}) })
            add("tilt settings without a gyroscope" to {
                val u = minOf(LocalConfiguration.current.screenHeightDp / 100f, LocalConfiguration.current.screenWidthDp / 165f).dp
                Column(Modifier.width(u * 101).verticalScroll(rememberScrollState())) {
                    ControlPage(settings, u, noGyroscope = true, {}, startOpen = true)
                    WalkLookPage(settings, u, noGyroscope = true)
                    TroubleChapter(u, noGyroscope = true)
                }
            })
            add("wheel turn settings" to {
                settings.isWheelTurns = true
                settings.isWheelMounted = true
                settings.isLapsShown = true
                val u = minOf(LocalConfiguration.current.screenHeightDp / 100f, LocalConfiguration.current.screenWidthDp / 165f).dp
                Column(Modifier.width(u * 101).verticalScroll(rememberScrollState())) { WheelTurnControls(settings, u) }
            })
            add("pedal phone settings" to {
                settings.pedalPhone = SettingsManager.PEDAL_PHONE_FOOT
                settings.boardEnds = BoardEnds(0f, 24f, -17f)
                val u = minOf(LocalConfiguration.current.screenHeightDp / 100f, LocalConfiguration.current.screenWidthDp / 165f).dp
                Column(Modifier.width(u * 101).verticalScroll(rememberScrollState())) { PedalPhoneControls(settings, u) }
            })
            for (mode in listOf(SettingsManager.PEDAL_PHONE_HAND, SettingsManager.PEDAL_PHONE_FOOT)) add("menu, pedal phone $mode" to {
                Menu("192.168.1.2", "DESKTOP-9K2LQ7X", pedalPhone = mode)
            })
            for (linked in listOf(false, true)) add("pedals by hand, mod $linked" to { HandPedals(linked, linked, PedalStyle.SPORT, {}, {}, {}, {}) })
            for (state in PedalRocker.State.entries) for (level in listOf(-1f, 0f, 0.62f)) add("pedals by foot, $state $level" to {
                BoardPedals(true, true, Board(state, level), {}, {}, {})
            })
            add("pedals by foot, no link" to { BoardPedals(false, false, Board(PedalRocker.State.NOT_TAUGHT, 0f), {}, {}, {}) })
            add("pedal phone settings, by hand" to {
                settings.pedalPhone = SettingsManager.PEDAL_PHONE_HAND
                val u = minOf(LocalConfiguration.current.screenHeightDp / 100f, LocalConfiguration.current.screenWidthDp / 165f).dp
                Column(Modifier.width(u * 101).verticalScroll(rememberScrollState())) { PedalPhoneControls(settings, u) }
            })
            add("board lesson, before" to { BoardWizard(settings, live = false) {} })
            add("board lesson, counting" to { BoardWizard(settings, live = false, startSeconds = 5) {} })
            for ((name, lesson) in boardLessons()) add("board lesson, $name" to { BoardWizard(settings, lesson, live = false, startSeconds = 0) {} })
            for (moment in tiltMoments()) add("tilt wizard, ${moment.step} ${moment.hint}" to { TiltWizard(settings, moment, live = false) {} })
            for (chapter in GuideChapter.entries) add("guide, $chapter" to { SetupGuideScreen("192.168.100.100", {}, chapter) })
            add("guide, two addresses" to { SetupGuideScreen("192.168.100.100\n192.168.42.129", {}) })
            add("guide, no address" to { SetupGuideScreen(null, {}) })
            add("drive, light keys" to { Drive() })
            add("drive, vehicle keys" to { Drive(mod = MOD.copy(showLights = false), gForce = true) })
            add("drive, game keys" to { Drive(mod = GAME_KEYS) })
            add("drive, tilt" to { Drive(mod = GAME_KEYS, control = SettingsManager.CONTROL_GYROSCOPE, split = true) })
            add("drive, wheel turns" to {
                TurnFrame({ 90f }, 450f, TelemetryUiState(), true, MOD, PedalStyle.SPORT, true, false, {}, {}, {}) { _, _ -> Drive() }
            })
            for (set in listOf(false, true)) add("drive, on a wheel, straight set $set" to {
                MountedScreen({ 0f }, { 0f }, 450f, set, MountedLook(), TelemetryUiState(), true, MOD, {}, {})
            })
            add("spoken directions, with and without a voice" to {
                val u = minOf(LocalConfiguration.current.screenHeightDp / 100f, LocalConfiguration.current.screenWidthDp / 165f).dp
                Column(Modifier.width(u * 101)) { for (missing in listOf(false, true)) VoiceCard(missing, u, {}, {}) }
            })
            for (route in ROUTES) {
                add("directions, $route" to { Drive(route = route) })
                add("directions, dial, $route" to {
                    MountedScreen({ 0f }, { 0f }, 450f, true, MountedLook(), TelemetryUiState().apply { this.route = RouteInfo.parse(route)!!.route }, true, MOD, {}, {})
                })
            }
            for (layout in DashLayout.entries) add("directions, $layout" to { Drive(layout = layout, route = ROUTES[0]) })
            add("directions, damage" to { Drive(route = ROUTES[0], damage = DamageKind.entries) })
            add("directions, road" to { Drive(route = ROUTES[0], road = true) })
            for (laps in LAPS) for (news in listOf(null, LapNews(12, 1284680, -420, true), LapNews(12, 1284680, 1340, false))) {
                add("laps, $laps $news" to { Drive(laps = laps, news = news) })
                add("laps, dial, $laps $news" to {
                    MountedScreen({ 0f }, { 0f }, 450f, true, MountedLook(), TelemetryUiState().apply { this.laps = LapInfo.parse(laps)!!.laps; lapNews = news }, true, MOD, {}, {})
                })
            }
            for (laps in LAPS) add("laps, list, $laps" to { Drive(laps = laps, lapList = true) })
            add("laps, list, tilt" to { Drive(laps = LAPS[1], lapList = true, control = SettingsManager.CONTROL_GYROSCOPE, split = true) })
            for (place in listOf(0, 1, 5)) add("mounted keys, $place" to {
                settings.mountKeys = listOf(MountKey.SIGNAL_LEFT, MountKey.SIGNAL_RIGHT, MountKey.ESC, null, MountKey.CRUISE, MountKey.GEARBOX)
                MountKeysScreen(settings, place) {}
            })
            add("drive, arrows" to { Drive(control = SettingsManager.CONTROL_BUTTONS) })
            add("drive, cabin" to { Drive(layout = DashLayout.CABIN) })
            for (part in DamageKind.entries.chunked(5)) add("damage, ${part.first()}" to { Drive(damage = part) })
            for (free in listOf(false, true)) {
                val a = DriveArrangement(free = free)
                add("arranging, free $free" to { ArrangeScreen(a, arrangeLook(), {}, {}) })
                add("arranging, tilt, free $free" to { ArrangeScreen(a, arrangeLook(SettingsManager.CONTROL_GYROSCOPE), {}, {}) })
            }
            add("arranging, no mod" to { ArrangeScreen(DriveArrangement(mirrored = true), arrangeLook(mod = null), {}, {}) })
            add("damage, tilt" to { Drive(control = SettingsManager.CONTROL_GYROSCOPE, split = true, damage = DamageKind.entries) })
            add("damage button, tilt" to { Drive(control = SettingsManager.CONTROL_GYROSCOPE, split = true, damage = DamageKind.entries, open = false) })
            add("walking" to { WalkScreen(true, false, false, true, true, true, true, { _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}) })
            add("walking, left-handed" to { WalkScreen(true, true, true, true, false, false, true, { _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}) })
            add("menu pad" to { MenuPad(connected = true, onMenu = { _, _ -> }, onClose = {}) })
        }
        val faults = mutableListOf<String>()
        compose.mainClock.autoAdvance = false
        compose.setContent { shown?.let { key(it) { OnScreen(it) } } }
        for ((shape, size) in SHAPES) {
            for ((name, page) in pages) {
                compose.runOnUiThread { shown = Screen(name, size.first, size.second, page) }
                repeat(2) {
                    compose.waitForIdle()
                    compose.mainClock.advanceTimeByFrame()
                }
                compose.waitForIdle()
                val root = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()
                val whole = Rect(0f, 0f, size.first.toFloat(), size.second.toFloat())
                var texts = 0
                visit(root, whole, scrolls = name == "code card" || name.endsWith("question")) { fault, text ->
                    texts++
                    if (fault != null) faults += "$name, $shape: $fault: \"$text\""
                }
                assertTrue("$name shows no text", texts > 1)
            }
        }
        assertTrue("$language: ${faults.size} texts do not fit\n" + faults.distinct().take(40).joinToString("\n"), faults.isEmpty())
    }

    /** Walks the tree; [room] is the nearest place around a node that clips or acts, [scrolls] lifts the limit downwards. */
    private fun visit(node: SemanticsNode, room: Rect, scrolls: Boolean, report: (fault: String?, text: String) -> Unit) {
        val here = Rect(node.positionInRoot.x, node.positionInRoot.y, node.positionInRoot.x + node.size.width, node.positionInRoot.y + node.size.height)
        val config = node.config
        config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.takeIf { it.isNotBlank() }?.let { text ->
            val results = mutableListOf<TextLayoutResult>()
            config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val laidOut = results.firstOrNull()
            report(
                when {
                    // A key's legend may be left out, but not on the phones most people have.
                    laidOut == null -> if (node.size.width == 0 && (shown?.height ?: 0) > PHONE_HEIGHT) null else "not laid out"
                    laidOut.isCut(node) -> "cut off"
                    // Korean running text breaks between syllables on every Android phone.
                    laidOut.tearsWord() && !(language == "ko" && laidOut.layoutInput.maxLines == Int.MAX_VALUE) -> "torn word"
                    here.left < room.left - 1 || here.right > room.right + 1 -> "outside its place sideways"
                    !scrolls && (here.top < room.top - 1 || here.bottom > room.bottom + 1) -> "outside its place"
                    else -> null
                },
                text,
            )
        }
        val scroller = SemanticsProperties.VerticalScrollAxisRange in config
        val button = SemanticsActions.OnClick in config
        for (child in node.children) {
            visit(child, if (scroller || button) here else room, if (button) false else scrolls || scroller, report)
        }
    }

    /** Measured from the lines: hasVisualOverflow is also true for a plain Text narrower than its room. */
    private fun TextLayoutResult.isCut(node: SemanticsNode): Boolean =
        (0 until lineCount).any { isLineEllipsized(it) || getLineRight(it) - getLineLeft(it) > node.size.width + 1 } ||
            multiParagraph.didExceedMaxLines || multiParagraph.height > node.size.height + 1

    /** The screen in a corner of a larger one, with the configuration a phone of that shape would have. */
    @Composable
    private fun OnScreen(screen: Screen) {
        val base = LocalContext.current
        val configuration = Configuration(base.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(language))
            screenWidthDp = screen.width
            screenHeightDp = screen.height
            densityDpi = DisplayMetrics.DENSITY_MEDIUM
        }
        CompositionLocalProvider(
            LocalContext provides base.createConfigurationContext(configuration), LocalConfiguration provides configuration,
            LocalDensity provides Density(1f),
        ) {
            RemoteTheme { Box(Modifier.requiredSize(screen.width.dp, screen.height.dp)) { screen.content() } }
        }
    }

    @Composable
    private fun Menu(
        ip: String?, name: String?, usb: Boolean = false, search: SearchUi? = null, control: Int = SettingsManager.CONTROL_SLIDER,
        update: UpdateUi? = null, pedalPhone: Int = SettingsManager.PEDAL_PHONE_OFF,
    ) = MainMenuScreen(
        savedPcIp = ip, savedPcName = name, layout = DashLayout.TELEMETRY, controlType = control, wheel = WheelStyle.SPORT,
        search = search, usbCable = usb, onConnect = {}, onConnectUsb = {}, onNewPc = {}, onCancel = {}, onScanQr = {},
        onEnterCode = {}, onDashboard = {}, onControls = {}, onSetupGuide = {}, onSettings = {}, update = update, pedalPhone = pedalPhone,
    )

    @Composable
    private fun Drive(
        mod: ModControls = MOD, control: Int = SettingsManager.CONTROL_SLIDER, split: Boolean = false,
        gForce: Boolean = false, layout: DashLayout = DashLayout.MODERN,
        damage: List<DamageKind>? = null, open: Boolean = true, route: String? = null, road: Boolean = false,
        laps: String? = null, news: LapNews? = null, lapList: Boolean = false,
    ) = DriveScreen(
        telemetry = TelemetryUiState().apply { connected = true; engine = ModProtocol.EngineState.RUNNING; this.damage = damage?.let(::damageReport); this.route = route?.let { RouteInfo.parse(it)!!.route }; this.laps = laps?.let { LapInfo.parse(it)!!.laps }; lapNews = news }, metricUnits = true, controlType = control, dashboardOnly = false,
        perfTimerEnabled = false, showGForce = gForce, analogPedals = true, splitPedals = split, layout = layout, mirrored = false,
        mod = mod, wheelLockDeg = 450f, wheelStyle = WheelStyle.SPORT, pedalStyle = PedalStyle.SPORT, shiftStyle = ShiftStyle.LEVER,
        wheelScale = 1f, wheelRest = null, wheelRestStrength = { 1f }, wheelGameAngle = { null }, onWheelHeld = {}, onLookDrag = null,
        steering = { 0f }, onThrottle = {}, onBrake = {}, onSteerLeft = {}, onSteerRight = {}, onWheel = {}, onWheelRelease = {},
        onOpenSettings = {}, showDamage = true, damageOpen = open, roadOpen = road, lapsOpen = lapList,
    )

    private fun arrangeLook(control: Int = SettingsManager.CONTROL_SLIDER, mod: ModControls? = MOD) = ArrangeLook(
        control, true, DashLayout.MODERN, WheelStyle.SPORT, PedalStyle.SPORT, ShiftStyle.LEVER, metric = true, gForce = false, mod = mod,
    )

    /** Every one of [kinds], wheels and body at their longest names. */
    private fun damageReport(kinds: List<DamageKind>): DamageReport {
        val wheel = kinds.sumOf { when (it) { DamageKind.WHEEL_OFF -> 2; DamageKind.TIRE -> 1; DamageKind.BRAKE -> 4; DamageKind.BRAKE_HOT -> 8; else -> 0 }.toInt() }
        val body = (if (DamageKind.BODY_HEAVY in kinds) "9" else "0") + "000" + (if (DamageKind.BODY in kinds) "1" else "0") + "0"
        return DamageReport.parse("RCPD|$body|FL0,FR0,RL0,RR${wheel.toString(16)}|" + kinds.mapNotNull { it.word }.joinToString(","))!!
    }

    companion object {
        /** In dp: a taller screen is a tablet or an unfolded phone. */
        private const val PHONE_HEIGHT = 400

        private val ROUTES = listOf("RCPN|18800|90|880|-90|990|0", "RCPN|1800|0|0|0|0|0", "RCPN|2100|0|0|0|0|1", "RCPN|480|0|0|0|0|0", "RCPN|arrived")

        private val LAPS = listOf(
            "RCPT|r|1|5|31400||31400||0|1|", "RCPT|r|13|25|754800|-420|4205000|1284680|2|9|1290000,1284680,1284690,1346000", "RCPT|r|100|0|59900|62340|4205000|85000|97|97|85000,88000,90100",
            "RCPT|r|1|1|59900||59900||0|1|", "RCPT|f|12|12|0||4205000|1284680|12|10|1290000,1284690,1284680",
        )

        /** Every key there is. */
        private val MOD = ModControls(
            showShift = true, showHandbrake = true, showHorn = true, showLights = true, showDriveMode = true,
            show4wd = true, showNitrous = true, showDoors = true, showLowRange = true, showDiffLock = true,
            showCamera = true, showGearbox = true, showReset = true, showPause = true, showMap = true, showWalk = true,
            showInteract = true, showMenu = true, showSlowMo = true, showCruise = true, showClutch = true, showStart = true,
            onMenuPad = {}, handbrakeHold = false, hornOnHub = false, features = 0b1111, handbrakeOn = false,
            onButton = { _, _ -> }, onHandbrake = {},
        )

        /** Without the light and vehicle keys the first page shows the game's. */
        private val GAME_KEYS = MOD.copy(
            showLights = false, showDriveMode = false, show4wd = false, showLowRange = false, showDiffLock = false,
            showNitrous = false, showDoors = false,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = AppLanguage.entries.map { arrayOf(it.tag) }

        /** In dp: what is left of the screen beside a camera cutout counts, hence the narrow ones. */
        private val SHAPES = listOf(
            "phone 20:9" to (800 to 360), "small phone 16:9" to (640 to 360), "very long phone" to (915 to 375),
            "tablet 16:10" to (1200 to 752), "unfolded phone" to (841 to 701),
        )
    }
}

/** The lesson at each of its positions and with each of its hints. */
internal fun boardLessons(): List<Pair<String, BoardLesson>> {
    fun lesson(vararg held: Float?) = BoardLesson().apply {
        var nanos = 1L
        for (angle in held) repeat(100) { add(angle, nanos); nanos += 20_000_000 }
    }
    return listOf(
        "lifted" to lesson(null), "gas" to lesson(0f, 1f), "brake" to lesson(0f, 24f), "holding" to BoardLesson().apply {
            for (i in 1..50) add(0f, i * 20_000_000L)
        }, "leaning" to lesson(0f, 12f), "gas done" to lesson(0f, 24f, 0f),
        "trial" to lesson(0f, 24f, -17f), "trial gas, calmed" to lesson(0f, 24f, -17f).also { lesson ->
            for (i in 1..650) lesson.trial!!.add(if (i < 100) 0f else 0.8f, true, i * 20_000_000L)
        },
        "trial done" to lesson(0f, 24f, -17f).also { lesson ->
            for (i in 1..400) lesson.trial!!.add(if (i < 100) 0f else if (i < 200) 0.5f else -0.5f, true, i * 20_000_000L)
        },
    )
}

/** A board that stays as it is. */
internal class Board(override val state: PedalRocker.State, override val level: Float, override val gasOnRight: Boolean = true) : BoardReading
