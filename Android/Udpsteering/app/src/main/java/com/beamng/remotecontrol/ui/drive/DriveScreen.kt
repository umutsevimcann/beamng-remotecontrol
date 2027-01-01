package com.beamng.remotecontrol.ui.drive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.key
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import com.beamng.remotecontrol.settings.DriveArrangement
import com.beamng.remotecontrol.settings.DrivePart
import com.beamng.remotecontrol.settings.FreeLayout
import com.beamng.remotecontrol.settings.Place
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.GearButton
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.dash.CabinLeather
import com.beamng.remotecontrol.ui.dash.DamageArea
import com.beamng.remotecontrol.ui.dash.DashArea
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.dash.DashState
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.asSp
import com.beamng.remotecontrol.ui.theme.screenBackground

/**
 * The drive screen frame: steering control on one side, brake + gas on the other,
 * the chosen dash layout in the centre.
 *
 * The three parts sit in one Row and the centre takes what the two sides leave, so
 * they cannot overlap on any aspect ratio. Heights come from u = 1% of the screen
 * height; the controls use cu, which shrinks on narrow screens (tablets, foldables)
 * so the dash keeps a usable width.
 *
 *  - [controlType] decides the steering slot: Tilt shows the wheel as a display fed
 *    by [steering]; Steering wheel makes it draggable ([onWheel]/[onWheelRelease]);
 *    Arrow buttons replaces it with two hold buttons.
 *  - [mirrored] swaps the two sides (left-handed players). Brake stays left of gas.
 *  - [dashboardOnly] removes both sides; the phone is then a pure display.
 *  - [mod] non-null = linked to the RemoteControlPro mod: two shift paddles stacked
 *    above the brake (the space a short pedal leaves, a thumb's move from the gas),
 *    horn and handbrake under the wheel, and a row of light keys under the gauges. [wheelLockDeg] is the car's steering lock when the mod knows it.
 *  - [arrangement]: what the player moved or resized. With free places every part stands in a
 *    rectangle of its own instead of the Row.
 *  - [arranging] non-null = this is the picture under the arranging screen.
 */
@Composable
fun DriveScreen(
    telemetry: TelemetryUiState,
    metricUnits: Boolean,
    controlType: Int,
    dashboardOnly: Boolean,
    perfTimerEnabled: Boolean,
    showGForce: Boolean = false,
    analogPedals: Boolean,
    splitPedals: Boolean,
    layout: DashLayout,
    mirrored: Boolean,
    mod: ModControls?,
    wheelLockDeg: Float,
    wheelStyle: WheelStyle,
    pedalStyle: PedalStyle,
    shiftStyle: ShiftStyle,
    /** 0.6..1: the on-screen wheel's size against the largest that fits. */
    wheelScale: Float,
    wheelRest: (() -> Float)?,
    wheelRestStrength: () -> Float,
    wheelGameAngle: () -> Float?,
    /** The game is about to send, or sends, the angles of a released wheel. */
    wheelGameTurnsIt: () -> Boolean = { false },
    onWheelHeld: (Boolean) -> Unit,
    /** Non-null: dragging the gauges turns the camera (mod 2.3+), in dp. */
    onLookDrag: ((Float, Float) -> Unit)?,
    steering: () -> Float,
    onThrottle: (Float) -> Unit,
    onBrake: (Float) -> Unit,
    onSteerLeft: (Boolean) -> Unit,
    onSteerRight: (Boolean) -> Unit,
    onWheel: (Float) -> Unit,
    onWheelRelease: () -> Unit,
    /** Offer the damage screen while something on the car is broken (mod 2.7+). */
    showDamage: Boolean = false,
    damageOpen: Boolean = false,
    onDamageOpen: (Boolean) -> Unit = {},
    /** The road ahead covers the gauges while there is a route. */
    roadOpen: Boolean = false,
    onRoadOpen: (Boolean) -> Unit = {},
    /** The list of laps covers the gauges while there is a race. */
    lapsOpen: Boolean = false,
    onLapsOpen: (Boolean) -> Unit = {},
    arrangement: DriveArrangement = DriveArrangement(),
    arranging: Arranging? = null,
    onNextDash: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit = {},
) {
    // Keep the physical driving layout left-to-right even in RTL locales (Arabic),
    // so steering and brake/gas positions remain predictable; mirrored handles left-handedness.
    val cabin = layout == DashLayout.CABIN
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, LocalPhysicalKeys provides cabin) {
    if (cabin) CabinLeather(Modifier.fillMaxSize())
    // Background runs under the display cutout; content stays clear of it.
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .then(if (cabin) Modifier else Modifier.background(screenBackground()))
            .windowInsetsPadding(WindowInsets.displayCutout)
            .then(if (arranging == null) Modifier else Modifier.onGloballyPositioned { arranging.onContent(it.inRoot()) }),
    ) {
        val w = maxWidth
        val h = maxHeight
        val u = h / 100
        // Controls are designed for ~2:1 phones (w ≈ 200u). Narrower: scale them down.
        val cu = minOf(u, w / 190)

        val isTilt = controlType == SettingsManager.CONTROL_GYROSCOPE
        // Tilt: mirror the sensor every frame. Touch modes: the control's own state.
        val tiltState = produceState(0f, isTilt) {
            while (isTilt) {
                withFrameNanos { }
                value = steering()
            }
        }
        var touchValue by remember(controlType) { mutableFloatStateOf(0f) }
        // Which page of the mod's key row is showing, as an index into the pages it has.
        var keyPage by rememberSaveable { mutableIntStateOf(0) }
        // Both arrows can be down at once; the bar shows their sum.
        var leftDown by remember(controlType) { mutableStateOf(false) }
        var rightDown by remember(controlType) { mutableStateOf(false) }
        // Read lazily (draw phase) so tilt, which changes every frame, doesn't recompose the screen.
        val steerValue = { if (isTilt) tiltState.value else touchValue }

        val damage = telemetry.damage?.takeIf { showDamage && it.rows.isNotEmpty() }
        // Where the centre begins and where the button in the corner ends, in px: on narrow
        // sides the warning lights make room for it.
        var centreStart by remember { mutableFloatStateOf(0f) }
        var cornerEnd by remember { mutableFloatStateOf(0f) }
        val lampInset = if (damage == null) 0.dp else with(LocalDensity.current) { (cornerEnd - centreStart).toDp() }.coerceIn(0.dp, w * 0.4f)

        val density = LocalDensity.current.density
        fun placed(part: DrivePart, blank: Dp = 0.dp): Modifier = if (arranging == null) Modifier else {
            Modifier.onGloballyPositioned {
                val room = it.inRoot()
                arranging.onPlaced(part, room.copy(top = room.top + blank.value * density))
            }.graphicsLayer {
                if (arranging.hidden() == part) alpha = 0f
                if (arranging.moving() == part) arranging.shift().let { translationX = it.x; translationY = it.y }
            }
        }

        // The parts themselves, each for whatever room it is given.
        val racing by remember(telemetry) { derivedStateOf { telemetry.laps != null } }
        val gauges: @Composable (Modifier, Dp) -> Unit = { modifier, gu ->
            // There is room for one strip, and in a race it belongs to the clock.
            val route = if (racing) null else telemetry.route
            val strip = Modifier.widthIn(max = gu * 98).fillMaxWidth().height(gu * 11.6f)
            Column(modifier.then(placed(DrivePart.GAUGES)), Arrangement.spacedBy(gu * 1.4f), Alignment.CenterHorizontally) {
            if (racing) {
                LapStrip(telemetry, lapsOpen, cabin, gu, strip) { onLapsOpen(!lapsOpen) }
            } else if (route != null) {
                DirectionStrip(route, telemetry.speedMs, metricUnits, roadOpen, cabin, gu, strip) { onRoadOpen(!roadOpen) }
            }
            // The gauges measure their fixed sizes in it: with the strip above they have less height.
            @Suppress("NAME_SHADOWING")
            val gu = if (racing || route != null) gu * 0.84f else gu
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gu * 2f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val state = DashState(telemetry, metricUnits, perfTimerEnabled, telemetry.rpmScale)
                val road = route != null && roadOpen
                val lapList = racing && lapsOpen
                val open = lapList || road || damage != null && damageOpen
                if (lapList) {
                    LapList(telemetry, metricUnits, gu, Modifier.weight(1f).fillMaxHeight().gaugeTouch(onLookDrag, null))
                } else if (road) {
                    RoadView(telemetry, metricUnits, gu, Modifier.weight(1f).fillMaxHeight().gaugeTouch(onLookDrag, null))
                } else if (damage != null && open) {
                    DamageArea(damage, state, Modifier.weight(1f).fillMaxHeight().gaugeTouch(onLookDrag, null))
                } else {
                    DashArea(layout, state, gu, Modifier.weight(1f).fillMaxHeight().gaugeTouch(onLookDrag, onNextDash))
                }
                if (!open && showGForce && telemetry.hasMotion) {
                    GForceMeter(telemetry.gLat, telemetry.gLong, telemetry.gPeak, gu) { telemetry.gPeak = 0f }
                }
            }
            }
        }
        val hasKeyRow = mod != null && mod.pages.isNotEmpty()
        val keyRow: @Composable (Modifier, Dp) -> Unit = { modifier, ku ->
            Column(modifier.then(placed(DrivePart.KEYS)), verticalArrangement = Arrangement.spacedBy(ku * 2.2f)) {
                if (mod != null && hasKeyRow) ModKeyRow(mod, telemetry, keyPage, { keyPage = it }, ku, Modifier.fillMaxWidth().height(ku * 11))
                SteerBar(steerValue, Modifier.fillMaxWidth().height(ku * 5))
            }
        }
        val steerControl: @Composable (Dp) -> Unit = { size ->
            Box(placed(DrivePart.STEER)) {
                if (controlType == SettingsManager.CONTROL_BUTTONS) {
                    ArrowButtons(
                        size = size, u = u,
                        onLeft = { pressed ->
                            leftDown = pressed
                            touchValue = (if (rightDown) 1f else 0f) - (if (leftDown) 1f else 0f)
                            onSteerLeft(pressed)
                        },
                        onRight = { pressed ->
                            rightDown = pressed
                            touchValue = (if (rightDown) 1f else 0f) - (if (leftDown) 1f else 0f)
                            onSteerRight(pressed)
                        },
                    )
                } else {
                    SteeringWheel(
                        size = size,
                        draggable = !isTilt,
                        displayValue = { tiltState.value },
                        lockDeg = wheelLockDeg,
                        style = wheelStyle,
                        restValue = wheelRest,
                        restStrength = wheelRestStrength,
                        gameAngle = wheelGameAngle,
                        gameTurnsIt = wheelGameTurnsIt,
                        onHeld = onWheelHeld,
                        onHub = if (mod != null && mod.hornOnHub) {
                            { pressed -> mod.onButton(ModProtocol.BUTTON_HORN, pressed) }
                        } else {
                            null
                        },
                        onValue = { v ->
                            touchValue = v
                            onWheel(v)
                        },
                        onRelease = {
                            touchValue = 0f
                            onWheelRelease()
                        },
                    )
                }
            }
        }
        val shifter: @Composable (Dp, Dp) -> Unit = { width, height ->
            if (mod != null && mod.showShift) Shifter(shiftStyle, mod, telemetry.gear, u, placed(DrivePart.SHIFTER).width(width).height(height))
        }
        val start = mod?.takeIf { it.showStart }
        val startKey: @Composable (Dp) -> Unit = { size ->
            if (start != null) StartKey(telemetry, size, start.onEngine, placed(DrivePart.START))
        }
        // [plateHeight] is what one sees of a pedal; above it, up to [height], it can be touched as well.
        val pedal: @Composable (Boolean, Dp, Dp, PedalPlate, Dp, Dp) -> Unit = { gas, width, height, plate, plateHeight, pu ->
            Box(placed(if (gas) DrivePart.GAS else DrivePart.BRAKE, height - plateHeight)) {
                Pedal(
                    stringResource(if (gas) R.string.drive_gas else R.string.drive_brake), if (gas) Graphite.Orange else Graphite.Red,
                    width, height, plate, pedalStyle, analog = analogPedals, u = pu, plateHeight = plateHeight,
                    onValue = if (gas) onThrottle else onBrake,
                )
            }
        }
        // In the fixed layout: [natural] is the plate for this place, the player's size changes its height.
        val sizedPedal: @Composable (Boolean, Dp, Dp, PedalPlate) -> Unit = { gas, width, height, natural ->
            val percent = if (gas) arrangement.gasPercent else arrangement.brakePercent
            val usual = minOf(width * natural.aspect, height)
            if (percent == 100) {
                pedal(gas, width, height, natural, usual, cu)
            } else {
                val touch = height * (minOf(percent, 100) / 100f)
                val seen = minOf(usual * (percent / 100f), touch)
                pedal(gas, width, touch, PedalPlate.nearest(seen / width), seen, cu)
            }
        }

        val centre: @Composable RowScope.() -> Unit = {
            Column(
                modifier = Modifier.onGloballyPositioned { centreStart = it.positionInRoot().x }
                    .weight(1f).fillMaxHeight().padding(top = u * 3.5f, bottom = u * 4),
                verticalArrangement = Arrangement.spacedBy(u * 2.2f),
            ) {
                if (arranging != null && !arranging.showGauges) {
                    // The arranging screen puts its own page here.
                    Spacer(Modifier.fillMaxSize().onGloballyPositioned { arranging.onPlaced(DrivePart.GAUGES, it.inRoot()) })
                } else {
                    WarningRow(telemetry, u, Modifier.fillMaxWidth().padding(start = lampInset).height(u * 7))
                    gauges(Modifier.fillMaxWidth().weight(1f), u)
                    if (!dashboardOnly) keyRow(Modifier.fillMaxWidth(), u)
                }
            }
        }
        // Without a wheel each thumb has a pedal and the parts above it.
        val thumbs = isTilt && splitPedals

        if (dashboardOnly) {
            // Nobody steers from this phone: the gauges take the whole width, with
            // what the game is applying alongside.
            Row(Modifier.fillMaxSize().padding(horizontal = u * 6), horizontalArrangement = Arrangement.spacedBy(u * 6)) {
                centre()
                EchoBars(telemetry, u, Modifier.align(Alignment.Bottom).padding(bottom = u * 4))
            }
        } else if (arrangement.free && arrangement.places.isNotEmpty()) {
            val lampStart = maxOf(w * 0.3f, with(LocalDensity.current) { cornerEnd.toDp() } + u * 2)
            if (arranging == null) {
                WarningRow(telemetry, u, Modifier.padding(top = u * 3.5f).offset(x = lampStart).width(w * 0.7f - lampStart).height(u * 7))
            }
            val wanted = driveParts(mod, thumbs)
            val places = remember(arrangement.places, wanted, w, h) {
                FreeLayout.fill(arrangement.places, wanted, keptFree(w / u))
            }
            for (part in wanted) key(part) {
                val place = places.getValue(part)
                val pw = w * place.w
                val ph = h * place.h
                Box(Modifier.offset(w * place.x, h * place.y).size(pw, ph), contentAlignment = Alignment.Center) {
                    when (part) {
                        DrivePart.STEER -> steerControl(minOf(pw, ph))
                        DrivePart.GAUGES -> gauges(Modifier.fillMaxSize(), ph / GAUGE_UNITS)
                        DrivePart.KEYS -> keyRow(Modifier.fillMaxWidth(), ph / if (hasKeyRow) KEY_ROW_UNITS else STEER_BAR_UNITS)
                        DrivePart.SHIFTER -> shifter(pw, ph)
                        DrivePart.START -> startKey(minOf(pw, ph))
                        DrivePart.BRAKE, DrivePart.GAS -> {
                            val pu = minOf(cu, pw / 19)
                            val width = pw - pu * 3
                            val height = ph - pu * PEDAL_NAME_UNITS
                            pedal(part == DrivePart.GAS, width, height, PedalPlate.nearest(height / width), height, pu)
                        }
                        DrivePart.SLOT_1, DrivePart.SLOT_2, DrivePart.SLOT_3 -> {
                            val driveKey = mod?.wheelKeys?.firstOrNull { it.first == DrivePart.SLOTS.indexOf(part) }?.second
                            if (mod != null && driveKey != null) {
                                ModKey(driveKey, mod, telemetry, minOf(ph / 12, pw / 13), Modifier.fillMaxSize().then(placed(part)))
                            }
                        }
                    }
                }
            }
        } else {
            val swapped = arrangement.swapped
            // In the left corner the status chip is in the way.
            val chipRoom = if (mirrored) u * 2 else 0.dp
            val steerSide: @Composable RowScope.() -> Unit = {
                val wheelKeys = mod?.wheelKeys?.size ?: 0
                val wheelSize = minOf(h * (if (wheelKeys > 0) 0.62f else 0.74f), cu * 60)
                Column(
                    Modifier.fillMaxHeight().padding(top = u * 8, bottom = u * 2),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    steerControl(if (controlType == SettingsManager.CONTROL_BUTTONS) wheelSize else wheelSize * wheelScale.coerceIn(0.6f, 1f))
                    if (mod != null && wheelKeys > 0) {
                        Spacer(Modifier.height(u * 2.5f))
                        ModWheelKeys(
                            mod, telemetry, u, Modifier.width(if (wheelKeys >= 2) wheelSize * 1.12f else wheelSize * 0.6f).height(u * 12),
                            place = { placed(it) },
                        )
                    }
                }
            }
            val pedalSide: @Composable RowScope.() -> Unit = {
                // Brake left of gas, like a real pedal box — also when mirrored.
                Row(
                    modifier = Modifier.align(Alignment.Bottom).padding(bottom = u * 2),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(cu * 3),
                ) {
                    // Under the start button a pedal's touch area ends where its plate does.
                    val underStart = if (start != null) u * 64 - chipRoom else u * 72
                    Column(
                        horizontalAlignment = if (swapped) Alignment.CenterHorizontally else Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(if (swapped) u * 1.5f else u * 2),
                    ) {
                        if (swapped) {
                            startKey(cu * 17)
                            sizedPedal(false, cu * 21, underStart, PedalPlate.GAS_WIDE)
                        } else {
                            shifter(cu * 21, u * 36 - chipRoom * 1.5f)
                            sizedPedal(false, cu * 21, u * 46, PedalPlate.BRAKE)
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 1.5f)) {
                        if (swapped && mod != null && mod.showShift) {
                            shifter(cu * 17, u * 28 - chipRoom)
                            sizedPedal(true, cu * 16, u * 54, PedalPlate.GAS)
                        } else {
                            if (!swapped) startKey(cu * 17)
                            sizedPedal(true, cu * 16, if (swapped) u * 72 else underStart, PedalPlate.GAS)
                        }
                    }
                }
            }
            // Split pedals (tilt only, the phone steers itself): one thumb per pedal,
            // the brake with the shift paddles above it, the gas with horn, handbrake & clutch, or the other way round.
            val thumbSide: @Composable RowScope.(Boolean) -> Unit = { gas ->
                val withShifter = gas == swapped
                Column(
                    Modifier.align(Alignment.Bottom).padding(bottom = u * 2),
                    verticalArrangement = Arrangement.spacedBy(u * 2),
                    horizontalAlignment = if (withShifter) Alignment.Start else Alignment.CenterHorizontally,
                ) {
                    if (withShifter) {
                        shifter(cu * 24, u * 32)
                        sizedPedal(gas, cu * 24, u * 46, PedalPlate.BRAKE)
                        return@Column
                    }
                    val keys = mod?.wheelKeys?.size ?: 0
                    // Three keys side by side are too narrow for a thumb here: the third gets its own row.
                    val rows = if (keys >= 3 || start != null && keys == 2) 2 else 1
                    // With the button beside it the third needs the whole width, meter included, for its name.
                    val rowHeight = if (start != null) 14 else 12
                    if (mod != null && (keys > 0 || start != null)) {
                        ModWheelKeys(
                            mod, telemetry, u, Modifier.width(if (start != null) cu * 27 else cu * 24).height(u * (rowHeight * rows + 2 * (rows - 1))),
                            thirdBelow = keys >= 3, last = if (start == null) null else ({ startKey(minOf(u * 14, cu * 14)) }), place = { placed(it) },
                        )
                    }
                    // With keys above it the pedal is shorter, so the keys start well below
                    // the settings gear in the corner and a thumb cannot catch both.
                    sizedPedal(
                        gas, cu * 24,
                        if (keys == 0 && start == null) u * 72 else if (rows == 2) u * (70 - 2 * rowHeight) else u * (70 - rowHeight),
                        if (rows == 2) PedalPlate.BRAKE else PedalPlate.GAS_WIDE,
                    )
                }
            }
            Row(
                Modifier.fillMaxSize().padding(horizontal = cu * 3),
                horizontalArrangement = Arrangement.spacedBy(cu * 3),
            ) {
                if (thumbs) {
                    // Mirrored puts the gas under the left thumb.
                    thumbSide(mirrored)
                    centre()
                    thumbSide(!mirrored)
                } else {
                    if (mirrored) pedalSide() else steerSide()
                    centre()
                    if (mirrored) steerSide() else pedalSide()
                }
            }
        }

        // Drawn last so they stay tappable above everything. While arranging they only show their place.
        val pale = if (arranging == null) Modifier else Modifier.alpha(0.35f)
        Row(
            pale.padding(start = u * 4, top = u * 4).onGloballyPositioned { cornerEnd = it.positionInRoot().x + it.size.width },
            horizontalArrangement = Arrangement.spacedBy(u * 1.5f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusChip(telemetry.connected, mod != null, u, onHelp = onOpenGuide)
            // With the long "no data" chip beside it, or on a squarish screen, the number has to do.
            if (damage != null) DamageButton(damage.rows.size, damageOpen, short = !telemetry.connected || w < u * 160, u) { onDamageOpen(!damageOpen) }
        }
        SettingsGear(u, onOpenSettings, pale.align(Alignment.TopEnd))
    }
    }
}

/**
 * What the arranging screen asks of the drive screen under it: to tell where everything stands
 * (in px of the window) and to move or hide the part under the finger. The three functions are
 * read while drawing, so a drag lays nothing out again.
 */
class Arranging(
    /** False: the middle stays empty and its place is told as that of the gauges. */
    val showGauges: Boolean,
    val onContent: (Rect) -> Unit,
    val onPlaced: (DrivePart, Rect) -> Unit,
    val hidden: () -> DrivePart?,
    val moving: () -> DrivePart?,
    val shift: () -> Offset,
)

/** Heights of the parts in the units they are drawn with: the gauges between lamps and keys, the key row with the steering bar. */
internal const val GAUGE_UNITS = 63f
private const val KEY_ROW_UNITS = 18.2f
private const val STEER_BAR_UNITS = 5f

/** The room for a pedal's name under its plate. */
internal const val PEDAL_NAME_UNITS = 6f

/** The parts on the screen. [thumbs]: tilt with a pedal for each thumb, which has no wheel. */
internal fun driveParts(mod: ModControls?, thumbs: Boolean): List<DrivePart> = buildList {
    if (!thumbs) add(DrivePart.STEER)
    add(DrivePart.BRAKE)
    add(DrivePart.GAS)
    add(DrivePart.GAUGES)
    add(DrivePart.KEYS)
    if (mod == null) return@buildList
    if (mod.showShift) add(DrivePart.SHIFTER)
    if (mod.showStart) add(DrivePart.START)
    for ((slot, _) in mod.wheelKeys) add(DrivePart.SLOTS[slot])
}

/** Where no part may stand: under the status chip, the warning lamps and the settings gear. [aspect] = width / 1% of the height. */
internal fun keptFree(aspect: Float) = listOf(
    Place(0f, 0f, 30f / aspect, 0.104f), Place(0.3f, 0.035f, 0.4f, 0.07f), Place(1f - 11f / aspect, 0f, 11f / aspect, 0.095f),
)

private fun LayoutCoordinates.inRoot() = Rect(positionInRoot(), Size(size.width.toFloat(), size.height.toFloat()))

@Composable
internal fun SettingsGear(u: Dp, onClick: () -> Unit, modifier: Modifier) =
    GearButton(u * 11, onClick, modifier.padding(end = u * 1.5f, top = u * 0.8f))

/**
 * Touch on the gauges: a drag looks around ([onLook], in dp), a double tap shows the next
 * dashboard. Drags are watched even with nothing to look at: a tap counts wherever the finger
 * comes up, so two quick swipes would otherwise pass for a double tap.
 */
@Composable
internal fun Modifier.gaugeTouch(onLook: ((Float, Float) -> Unit)?, onDoubleTap: (() -> Unit)?): Modifier {
    val look by rememberUpdatedState(onLook)
    val next by rememberUpdatedState(onDoubleTap)
    return pointerInput(Unit) {
        val density = this.density
        detectDragGestures { change, drag ->
            change.consume()
            look?.invoke(drag.x / density, drag.y / density)
        }
    }.pointerInput(Unit) {
        detectTapGestures(onDoubleTap = { next?.invoke() })
    }
}
