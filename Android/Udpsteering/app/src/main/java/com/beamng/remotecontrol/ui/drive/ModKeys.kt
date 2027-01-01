package com.beamng.remotecontrol.ui.drive

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.protocol.Receivepacket
import com.beamng.remotecontrol.settings.DriveKey
import com.beamng.remotecontrol.settings.DrivePart
import com.beamng.remotecontrol.settings.KeySlots
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.MainButton
import com.beamng.remotecontrol.ui.SecondButton
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.LightColorBlindPalette
import com.beamng.remotecontrol.ui.theme.LightPalette
import com.beamng.remotecontrol.ui.theme.asSp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The extra controls the RemoteControlPro mod makes possible. Null on the drive
 * screen means "connected to the stock game": none of these exist there.
 */
data class ModControls(
    val showShift: Boolean,
    val showHandbrake: Boolean,
    val showHorn: Boolean,
    val showLights: Boolean,
    // The second page of the key row (mod 2.1+), one switch per group.
    val showDriveMode: Boolean,
    val show4wd: Boolean,
    val showNitrous: Boolean,
    val showDoors: Boolean,
    val showLowRange: Boolean,
    val showDiffLock: Boolean,
    // The game page (mod 2.2+), one switch per key.
    val showCamera: Boolean,
    val showGearbox: Boolean,
    val showReset: Boolean,
    val showPause: Boolean,
    val showMap: Boolean,
    val showWalk: Boolean,
    val showInteract: Boolean,
    val showMenu: Boolean,
    val showSlowMo: Boolean = false,
    val showCruise: Boolean = false,
    val showClutch: Boolean = false,
    /** The start/stop button (mod 2.7+); it stays away while the car reports no engine. */
    val showStart: Boolean = false,
    val gameKeyOrder: List<String> = SettingsManager.DEFAULT_GAME_KEY_ORDER,
    /** The keys where the player put them, see [KeySlots]; null = never moved. */
    val slots: List<DriveKey?>? = null,
    /** On the arranging screen: the places at the wheel are all there, whatever stands in them. */
    val everySlot: Boolean = false,
    /** The MENU key was tapped: open the game's menu and the phone's menu pad. */
    val onMenuPad: () -> Unit,
    /** Handbrake key applies only while held, instead of tap on / tap off. */
    val handbrakeHold: Boolean,
    /** The wheel's hub is a horn button. */
    val hornOnHub: Boolean,
    /** ModProtocol.FEATURE_* the car has; null = the mod did not say, assume all. */
    val features: Int?,
    val handbrakeOn: Boolean,
    /** One of the ModProtocol.BUTTON_* bits went down or up. */
    val onButton: (bit: Int, pressed: Boolean) -> Unit,
    val onHandbrake: (Boolean) -> Unit,
    val onClutch: (Float) -> Unit = {},
    val onEngine: (EngineCommand) -> Unit = {},
) {
    private fun has(feature: Int) = features == null || features and feature != 0

    // Wanted in settings AND present on this car.
    val driveModeKey get() = showDriveMode && has(ModProtocol.FEATURE_DRIVE_MODE)
    val fourWdKey get() = show4wd && has(ModProtocol.FEATURE_4WD)
    val lowRangeKey get() = showLowRange && has(ModProtocol.FEATURE_4WD)
    val diffLockKey get() = showDiffLock && has(ModProtocol.FEATURE_4WD)
    val nitrousKey get() = showNitrous && has(ModProtocol.FEATURE_NITROUS)

    /** Does this car have what [key] is for? */
    fun carHas(key: DriveKey): Boolean = when (key) {
        DriveKey.ESC -> has(ModProtocol.FEATURE_DRIVE_MODE)
        DriveKey.FOUR_WD, DriveKey.LOW_RANGE, DriveKey.DIFF_LOCK -> has(ModProtocol.FEATURE_4WD)
        DriveKey.NITROUS -> has(ModProtocol.FEATURE_NITROUS)
        else -> true
    }

    /** Is [key] switched on, and does this car have it? */
    fun shows(key: DriveKey): Boolean = when (key) {
        DriveKey.HEADLIGHTS, DriveKey.FOG, DriveKey.SIGNAL_LEFT, DriveKey.HAZARD, DriveKey.SIGNAL_RIGHT, DriveKey.RECOVER -> showLights
        DriveKey.ESC -> driveModeKey
        DriveKey.FOUR_WD -> fourWdKey
        DriveKey.LOW_RANGE -> lowRangeKey
        DriveKey.DIFF_LOCK -> diffLockKey
        DriveKey.NITROUS -> nitrousKey
        DriveKey.DOORS -> showDoors
        DriveKey.MENU -> showMenu
        DriveKey.CAMERA -> showCamera
        DriveKey.GEARBOX -> showGearbox
        DriveKey.RESET -> showReset
        DriveKey.PAUSE -> showPause
        DriveKey.SLOW_MO -> showSlowMo
        DriveKey.CRUISE -> showCruise
        DriveKey.MAP -> showMap
        DriveKey.WALK -> showWalk
        DriveKey.INTERACT -> showInteract
        DriveKey.HORN -> showHorn
        DriveKey.HANDBRAKE -> showHandbrake
        DriveKey.CLUTCH -> showClutch
    }

    /** The pages of the key row. A key that is not shown leaves no hole, an empty page is not there. */
    val pages: List<List<DriveKey>> get() {
        val all = if (slots != null) {
            slots.take(KeySlots.WHEEL_START).chunked(KeySlots.PER_PAGE).map { page -> page.filterNotNull().filter(::shows) }
        } else {
            listOf(DriveKey.LIGHTS.filter(::shows), DriveKey.VEHICLE.filter(::shows)) +
                evenPages(gameKeyOrder.mapNotNull(DriveKey::fromId).filter(::shows))
        }
        return all.filter { it.isNotEmpty() }
    }

    /** What stands at the wheel, with the number of its place there. */
    val wheelKeys: List<Pair<Int, DriveKey?>> get() {
        val keys = (slots?.drop(KeySlots.WHEEL_START) ?: DriveKey.WHEEL).mapIndexed { i, key -> i to key }
        return if (everySlot) keys else keys.filter { (_, key) -> key != null && shows(key) }
    }

    companion object {
        /** All that is switched on in the settings, whichever car or game version there is, to look at only. */
        fun wanted(s: SettingsManager) = ModControls(
            showShift = s.modShowShift, showHandbrake = s.modShowHandbrake, showHorn = s.modShowHorn && s.hornPlace != SettingsManager.HORN_HUB,
            showLights = s.modShowLights, showDriveMode = s.modShowDriveMode, show4wd = s.modShow4wd, showNitrous = s.modShowNitrous,
            showDoors = s.modShowDoors, showLowRange = s.modShowLowRange, showDiffLock = s.modShowDiffLock, showCamera = s.modShowCamera,
            showGearbox = s.modShowGearbox, showReset = s.modShowReset, showPause = s.modShowPause, showMap = s.modShowMap,
            showWalk = s.modShowWalk, showInteract = s.modShowInteract, showMenu = s.modShowMenu, showSlowMo = s.modShowSlowMo,
            showCruise = s.modShowCruise, showClutch = s.modShowClutch, showStart = s.modShowStart, onMenuPad = {}, handbrakeHold = false,
            hornOnHub = false, features = null, handbrakeOn = false, onButton = { _, _ -> }, onHandbrake = {},
        )
    }
}

/** The symbols on the keys: the ones a car's own switches carry, so no language is needed. */
enum class KeyGlyph {
    HEADLIGHTS, FOG, SIGNAL_LEFT, SIGNAL_RIGHT, HAZARD, RECOVER, HANDBRAKE, HORN, CLUTCH, SHIFT_UP, SHIFT_DOWN, MORE,
    STABILITY, FOUR_WD, LOW_RANGE, DIFF_LOCK, NITROUS, DOORS,
    CAMERA, GEARBOX, RESET, PAUSE, SLOW_MO, CRUISE, MAP, WALK,
    INTERACT, MENU, ABS, OIL, BATTERY,
}

/**
 * A key that is "down" for as long as it is held. Releases on lift and on a cancelled
 * gesture. [lit] lights it from outside too (a turn signal that is blinking in the game).
 */
@Composable
fun HoldKey(
    u: Dp,
    modifier: Modifier,
    accent: Color = Graphite.Orange,
    lit: Boolean = false,
    onPress: (Boolean) -> Unit,
    content: @Composable (tint: Color) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnPress by rememberUpdatedState(onPress)
    KeyFace(pressed || lit, pressed, accent, u, modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            try {
                pressed = true
                currentOnPress(true)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                }
            } finally {
                pressed = false
                currentOnPress(false)
            }
        }
    }, content)
}

/** A key that latches: one tap on, one tap off (the handbrake). */
@Composable
fun LatchKey(
    on: Boolean,
    u: Dp,
    modifier: Modifier,
    accent: Color = Graphite.Red,
    onChange: (Boolean) -> Unit,
    content: @Composable (tint: Color) -> Unit,
) {
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOn by rememberUpdatedState(on)
    KeyFace(on, on, accent, u, modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            currentOnChange(!currentOn)
        }
    }, content)
}

/** True on the cabin dashboard: keys are moulded buttons standing in the leather. */
internal val LocalPhysicalKeys = staticCompositionLocalOf { false }

@Composable
internal fun KeyFace(lit: Boolean, sunk: Boolean, accent: Color, u: Dp, modifier: Modifier, content: @Composable (Color) -> Unit) {
    if (LocalPhysicalKeys.current) {
        Box(modifier.drawBehind { drawMouldedKey(sunk, u.toPx()) }, contentAlignment = Alignment.Center) {
            Box(Modifier.offset(y = if (sunk) u * 0.45f else 0.dp)) { content(if (lit) accent else Color(0xFFE9EAEC)) }
        }
        return
    }
    // Flat like the game's own buttons; what is on, or held, is filled with its colour.
    Box(
        modifier.background(if (lit) keyFill(accent) else if (sunk) Graphite.Track else Graphite.Row, RoundedCornerShape(u * 1.1f)),
        contentAlignment = Alignment.Center,
    ) {
        content(if (lit) Color.White else Graphite.Text)
    }
}

/** The shade of [accent] white stands on: the data colours themselves are too light for that at night. */
internal fun keyFill(accent: Color): Color {
    val day = if (Graphite.colorBlind) LightColorBlindPalette else LightPalette
    return when (accent) {
        Graphite.Blue -> day.blue
        Graphite.Green -> day.green
        Graphite.Red -> day.red
        Graphite.Amber -> day.amber
        else -> MainButton
    }
}

/** A moulded button: the slot it stands in, the cap with light on its upper edge, lower and darker while pressed. */
private fun DrawScope.drawMouldedKey(sunk: Boolean, u: Float) {
    val r = CornerRadius(u * 1.8f)
    drawRoundRect(Color(0xFF060708), cornerRadius = r)
    val rim = u * 0.5f
    val drop = if (sunk) u * 0.45f else 0f
    val cap = Size(size.width - rim * 2f, size.height - rim * 2f - u * 0.6f)
    val at = Offset(rim, rim + drop)
    val inner = CornerRadius(u * 1.4f)
    // The skirt below the cap: what shows of its side.
    drawRoundRect(Color(0xFF0C0D0F), at + Offset(0f, u * 0.6f - drop), cap, inner)
    val face = if (sunk) listOf(Color(0xFF1B1D1F), Color(0xFF222427)) else listOf(Color(0xFF3A3D41), Color(0xFF242629), Color(0xFF191B1D))
    drawRoundRect(Brush.verticalGradient(face, at.y, at.y + cap.height), at, cap, inner)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = if (sunk) 0.08f else 0.28f), Color.Transparent), at.y, at.y + u * 3f),
        at, cap, inner, style = Stroke(u * 0.22f),
    )
}

/** A glyph with an optional caption beside it. */
@Composable
fun KeyLabel(glyph: KeyGlyph, tint: Color, u: Dp, glyphSize: Dp, caption: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(glyphSize)) { drawGlyph(glyph, tint) }
        if (caption != null) {
            Spacer(Modifier.width(u * 1.4f))
            Text(
                caption, color = tint, fontSize = (u * 2.9f).asSp(), fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false,
            )
        }
    }
}

/** The most keys one page may hold: what the lights page has, the width a thumb is used to. */
private const val MAX_KEYS_PER_PAGE = 6

/** The page key's share of the row, against 1 for an ordinary key. */
private const val PAGE_KEY_WEIGHT = 0.8f

/** Splits [keys] into as few pages as [MAX_KEYS_PER_PAGE] allows, as evenly as possible (8 = 4 + 4, not 6 + 2). */
private fun <T> evenPages(keys: List<T>): List<List<T>> {
    if (keys.isEmpty()) return emptyList()
    val pages = (keys.size + MAX_KEYS_PER_PAGE - 1) / MAX_KEYS_PER_PAGE
    return keys.chunked((keys.size + pages - 1) / pages)
}

/**
 * The key row under the gauges, one page at a time: the lights, the car's optional systems,
 * the keys you would otherwise reach for the keyboard for, or whatever the player put there.
 * The signal keys light up with the car's own indicators, so the row doubles as a repeater.
 *
 * The last key steps through the pages and shows where you are: one dot per page,
 * the current one lit.
 */
@Composable
fun ModKeyRow(mod: ModControls, telemetry: TelemetryUiState, page: Int, onPage: (Int) -> Unit, u: Dp, modifier: Modifier) {
    val pages = mod.pages
    if (pages.isEmpty()) return
    // A page can vanish under us (another car, a setting): fall back to the first.
    val index = if (page in pages.indices) page else 0
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(u * 0.9f)) {
        // Keyed by page: a key still held when the page turns is released as itself,
        // not as whichever key takes its place.
        key(index) {
            val keys = pages[index]
            for (driveKey in keys) key(driveKey) {
                // On the car's own page the doors are wider while there is room.
                val wide = driveKey == DriveKey.DOORS && mod.slots == null && keys.size < MAX_KEYS_PER_PAGE
                ModKey(driveKey, mod, telemetry, u, Modifier.weight(if (wide) 1.5f else 1f).fillMaxHeight())
            }
        }
        if (pages.size > 1) PageKey(pages.size, index, onPage, u, Modifier.weight(PAGE_KEY_WEIGHT).fillMaxHeight())
    }
}

/**
 * Steps through the pages of the key row. A tap goes to the next page (and round
 * to the first); dragging the thumb off it to the right goes back one instead.
 * It acts on release, so the drag can be told from the tap.
 */
@Composable
private fun PageKey(count: Int, index: Int, onPage: (Int) -> Unit, u: Dp, modifier: Modifier) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnPage by rememberUpdatedState(onPage)
    val currentCount by rememberUpdatedState(count)
    val currentIndex by rememberUpdatedState(index)
    KeyFace(false, pressed, Graphite.Orange, u, modifier.pointerInput(u) {
        val backDrag = (u * 5).toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var dx = 0f
            var lifted = false
            try {
                pressed = true
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    dx = change.position.x - down.position.x
                    if (!change.pressed) {
                        // A cancelled gesture ends in a release too, one that is already consumed.
                        lifted = !change.isConsumed
                        break
                    }
                }
            } finally {
                pressed = false
            }
            // A cancelled gesture turns no page.
            if (lifted) currentOnPage((currentIndex + if (dx > backDrag) -1 else 1).mod(currentCount))
        }
    }) { tint ->
        val here = Graphite.Orange
        val elsewhere = Graphite.Muted
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // A chevron: there is more this way.
            val cy = h * 0.37f
            val k = h * 0.13f
            val chevron = Path().apply {
                moveTo(w / 2f - k * 0.5f, cy - k)
                lineTo(w / 2f + k * 0.5f, cy)
                lineTo(w / 2f - k * 0.5f, cy + k)
            }
            drawPath(chevron, tint, style = Stroke(h * 0.05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // One dot per page, the current one bigger and lit.
            val step = minOf(h * 0.2f, w * 0.8f / count)
            val dot = minOf(h * 0.04f, step * 0.3f)
            for (i in 0 until count) {
                val x = w / 2f + (i - (count - 1) / 2f) * step
                drawCircle(if (i == index) here else elsewhere, if (i == index) dot * 1.5f else dot, Offset(x, h * 0.72f))
            }
        }
    }
}

/** What stands on a key. ESC, 4WD, LO, DIFF and N₂O are the legends a car's own switches carry, so they are not translated. */
private class KeyArt(val glyph: KeyGlyph, @StringRes val label: Int = 0, val word: String? = null, val accent: @Composable () -> Color = { Graphite.Orange })

private val KEY_ART = mapOf(
    DriveKey.HEADLIGHTS to KeyArt(KeyGlyph.HEADLIGHTS) { Graphite.Blue },
    DriveKey.FOG to KeyArt(KeyGlyph.FOG) { Graphite.Blue },
    DriveKey.SIGNAL_LEFT to KeyArt(KeyGlyph.SIGNAL_LEFT) { Graphite.Green },
    DriveKey.HAZARD to KeyArt(KeyGlyph.HAZARD) { Graphite.Red },
    DriveKey.SIGNAL_RIGHT to KeyArt(KeyGlyph.SIGNAL_RIGHT) { Graphite.Green },
    DriveKey.RECOVER to KeyArt(KeyGlyph.RECOVER),
    DriveKey.ESC to KeyArt(KeyGlyph.STABILITY, word = "ESC"),
    DriveKey.FOUR_WD to KeyArt(KeyGlyph.FOUR_WD, word = "4WD"),
    DriveKey.LOW_RANGE to KeyArt(KeyGlyph.LOW_RANGE, word = "LO"),
    DriveKey.DIFF_LOCK to KeyArt(KeyGlyph.DIFF_LOCK, word = "DIFF"),
    DriveKey.NITROUS to KeyArt(KeyGlyph.NITROUS, word = "N₂O") { Graphite.Red },
    DriveKey.DOORS to KeyArt(KeyGlyph.DOORS, R.string.mod_key_doors) { Graphite.Blue },
    DriveKey.MENU to KeyArt(KeyGlyph.MENU, R.string.mod_key_menu) { Graphite.Blue },
    DriveKey.CAMERA to KeyArt(KeyGlyph.CAMERA, R.string.mod_key_camera),
    DriveKey.GEARBOX to KeyArt(KeyGlyph.GEARBOX, R.string.mod_key_gearbox),
    DriveKey.RESET to KeyArt(KeyGlyph.RESET, R.string.mod_key_reset) { Graphite.Red },
    DriveKey.PAUSE to KeyArt(KeyGlyph.PAUSE, R.string.mod_key_pause),
    DriveKey.SLOW_MO to KeyArt(KeyGlyph.SLOW_MO, R.string.mod_key_slow_mo) { Graphite.Amber },
    DriveKey.CRUISE to KeyArt(KeyGlyph.CRUISE, R.string.mod_key_cruise) { Graphite.Green },
    DriveKey.MAP to KeyArt(KeyGlyph.MAP, R.string.mod_key_map),
    DriveKey.WALK to KeyArt(KeyGlyph.WALK, R.string.mod_key_walk),
    DriveKey.INTERACT to KeyArt(KeyGlyph.INTERACT, R.string.mod_key_interact),
    DriveKey.HORN to KeyArt(KeyGlyph.HORN, R.string.mod_key_horn),
    DriveKey.HANDBRAKE to KeyArt(KeyGlyph.HANDBRAKE, R.string.mod_key_handbrake) { Graphite.Red },
    DriveKey.CLUTCH to KeyArt(KeyGlyph.CLUTCH, R.string.drive_clutch) { Graphite.Blue },
)

/** The bit a key holds down in the game; null = the key does something of its own. */
private fun buttonOf(key: DriveKey): Int? = when (key) {
    DriveKey.HEADLIGHTS -> ModProtocol.BUTTON_HEADLIGHTS
    DriveKey.FOG -> ModProtocol.BUTTON_FOG
    DriveKey.SIGNAL_LEFT -> ModProtocol.BUTTON_SIGNAL_LEFT
    DriveKey.HAZARD -> ModProtocol.BUTTON_HAZARD
    DriveKey.SIGNAL_RIGHT -> ModProtocol.BUTTON_SIGNAL_RIGHT
    DriveKey.RECOVER -> ModProtocol.BUTTON_RECOVER
    DriveKey.ESC -> ModProtocol.BUTTON_DRIVE_MODE
    DriveKey.FOUR_WD -> ModProtocol.BUTTON_4WD
    DriveKey.LOW_RANGE -> ModProtocol.BUTTON_LOW_RANGE
    DriveKey.DIFF_LOCK -> ModProtocol.BUTTON_DIFF
    DriveKey.NITROUS -> ModProtocol.BUTTON_NITROUS
    DriveKey.CAMERA -> ModProtocol.BUTTON_CAMERA
    DriveKey.GEARBOX -> ModProtocol.BUTTON_GEARBOX_MODE
    DriveKey.RESET -> ModProtocol.BUTTON_RESET
    DriveKey.PAUSE -> ModProtocol.BUTTON_PAUSE
    DriveKey.SLOW_MO -> ModProtocol.BUTTON_SLOW_MO
    DriveKey.CRUISE -> ModProtocol.BUTTON_CRUISE
    DriveKey.MAP -> ModProtocol.BUTTON_MAP
    DriveKey.WALK -> ModProtocol.BUTTON_WALK
    DriveKey.INTERACT -> ModProtocol.BUTTON_INTERACT
    DriveKey.HORN -> ModProtocol.BUTTON_HORN
    DriveKey.DOORS, DriveKey.MENU, DriveKey.HANDBRAKE, DriveKey.CLUTCH -> null
}

/** The symbol and the legend of [key], without the key itself. */
@Composable
internal fun KeyMark(key: DriveKey, tint: Color, u: Dp) {
    val face = KEY_ART.getValue(key)
    val label = face.word ?: if (face.label != 0) stringResource(face.label) else null
    if (label == null) KeyLabel(face.glyph, tint, u, u * 6.4f) else KeyStack(face.glyph, label, tint, u)
}

internal fun glyphOf(key: DriveKey): KeyGlyph = KEY_ART.getValue(key).glyph

/** Any of the mod's keys, working the same wherever it stands. */
@Composable
internal fun ModKey(
    key: DriveKey, mod: ModControls, telemetry: TelemetryUiState, u: Dp, modifier: Modifier,
    mark: @Composable (Color) -> Unit = { tint -> KeyMark(key, tint, u) },
) {
    val accent = KEY_ART.getValue(key).accent()
    when (key) {
        DriveKey.HANDBRAKE ->
            // Held: pulled for as long as the thumb stays on it, like a drift handbrake.
            if (mod.handbrakeHold) HoldKey(u, modifier, accent, onPress = mod.onHandbrake, content = mark)
            else LatchKey(mod.handbrakeOn, u, modifier, accent, mod.onHandbrake, mark)
        DriveKey.CLUTCH -> HoldKey(u, modifier, accent, onPress = { pressed -> mod.onClutch(if (pressed) 1f else 0f) }, content = mark)
        // Sends nothing itself: on release it opens the game's menu and the phone's menu pad.
        DriveKey.MENU -> HoldKey(u, modifier, accent, onPress = { pressed -> if (!pressed) mod.onMenuPad() }, content = mark)
        DriveKey.DOORS -> {
            // The game has separate "open" and "close" actions; one key alternates.
            var open by remember { mutableStateOf(false) }
            HoldKey(u, modifier, accent, lit = open, onPress = { pressed ->
                mod.onButton(if (open) ModProtocol.BUTTON_DOORS_CLOSE else ModProtocol.BUTTON_DOORS_OPEN, pressed)
                if (!pressed) open = !open
            }, content = mark)
        }
        else -> {
            val bit = buttonOf(key) ?: return
            val left = telemetry.lights[Receivepacket.INDEX_SIGNAL_L]
            val right = telemetry.lights[Receivepacket.INDEX_SIGNAL_R]
            val lit = when (key) {
                DriveKey.SIGNAL_LEFT -> left && !right
                DriveKey.SIGNAL_RIGHT -> right && !left
                DriveKey.HAZARD -> left && right
                DriveKey.CRUISE -> telemetry.cruiseOn
                else -> false
            }
            HoldKey(u, modifier, accent, lit, { pressed -> mod.onButton(bit, pressed) }, mark)
        }
    }
}

/** A symbol with its legend underneath, the way a car's own switch is marked. */
@Composable
private fun KeyStack(glyph: KeyGlyph, label: String, tint: Color, u: Dp) {
    Column(Modifier.padding(horizontal = u * 0.5f), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(u * 5.8f)) { drawGlyph(glyph, tint) }
        FitText(label, u * 2.6f, tint, maxLines = 1, align = TextAlign.Center, optional = true)
    }
}

/**
 * The keys at the wheel, side by side: horn, handbrake and clutch, or what the player put there.
 * [thirdBelow] puts the third in a second row, where three do not fit in one.
 * [last] stands at the end of the last row, in a row of its own from two keys on.
 * [place] is added to each key by the number of its place.
 */
@Composable
internal fun ModWheelKeys(
    mod: ModControls, telemetry: TelemetryUiState, u: Dp, modifier: Modifier, thirdBelow: Boolean = false,
    last: (@Composable () -> Unit)? = null, place: (DrivePart) -> Modifier = { Modifier },
) {
    val keys = mod.wheelKeys
    val row: @Composable RowScope.(List<Pair<Int, DriveKey?>>) -> Unit = { some ->
        for ((slot, key) in some) key(slot, key) {
            val box = place(DrivePart.SLOTS[slot]).weight(1f).fillMaxHeight()
            if (key == null) Spacer(box) else ModKey(key, mod, telemetry, u, box)
        }
    }
    val below = if (thirdBelow) keys.drop(2) else emptyList()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(u * 2)) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(u * 0.9f, Alignment.CenterHorizontally)) {
            row(if (thirdBelow) keys.take(2) else keys)
            if (last != null && keys.size < 2) last()
        }
        if (below.isNotEmpty() || last != null && keys.size >= 2) {
            Row(
                Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(u * 0.9f, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                row(below)
                if (last != null && keys.size >= 2) last()
            }
        }
    }
}

/** One of the two flat shift keys, which stand together as one block. */
@Composable
internal fun ShiftKey(up: Boolean, mod: ModControls, u: Dp, modifier: Modifier) {
    val bit = if (up) ModProtocol.BUTTON_SHIFT_UP else ModProtocol.BUTTON_SHIFT_DOWN
    if (LocalPhysicalKeys.current) {
        HoldKey(u, modifier, onPress = { pressed -> mod.onButton(bit, pressed) }) { tint ->
            Canvas(Modifier.fillMaxSize()) { drawShiftMark(up, tint, u.toPx()) }
        }
        return
    }
    var pressed by remember { mutableStateOf(false) }
    val currentOnButton by rememberUpdatedState(mod.onButton)
    ShiftKeyFace(up, pressed, u, modifier.pointerInput(bit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            try {
                pressed = true
                currentOnButton(bit, true)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                }
            } finally {
                pressed = false
                currentOnButton(bit, false)
            }
        }
    })
}

/** Blue like the game's second button, so the keys you hit most are found at a glance. */
@Composable
internal fun ShiftKeyFace(up: Boolean, pressed: Boolean, u: Dp, modifier: Modifier) {
    val outer = u * 2.2f
    val inner = u * 0.6f
    val shape = if (up) RoundedCornerShape(outer, outer, inner, inner) else RoundedCornerShape(inner, inner, outer, outer)
    Canvas(modifier.background(if (pressed) MainButton else SecondButton, shape)) { drawShiftMark(up, Color.White, u.toPx()) }
}

/** A plus or a minus, and the chevron the gear goes. */
private fun DrawScope.drawShiftMark(up: Boolean, tint: Color, u: Float) {
    val c = center
    val dir = if (up) -1f else 1f
    val y = c.y - dir * u * 2.2f
    val arm = u * 3.1f
    val w = u * 1.5f
    drawLine(tint, Offset(c.x - arm, y), Offset(c.x + arm, y), w)
    if (up) drawLine(tint, Offset(c.x, y - arm), Offset(c.x, y + arm), w)
    val tip = c.y + dir * u * 5.6f
    val base = tip - dir * u * 2f
    val head = Path().apply { moveTo(c.x - u * 3.4f, base); lineTo(c.x, tip); lineTo(c.x + u * 3.4f, base) }
    drawPath(head, tint.copy(alpha = 0.55f), style = Stroke(u * 0.9f))
}

// ==================== glyphs ====================

internal fun DrawScope.drawGlyph(glyph: KeyGlyph, color: Color) {
    val s = size.minDimension
    val c = center
    val r = s * 0.42f
    val line = Stroke(width = s * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun lamp() {
        // A headlamp seen from the side: flat glass to the left, bowl to the right.
        drawArc(color, -90f, 180f, true, Offset(c.x - r * 0.55f, c.y - r * 0.8f), Size(r * 1.5f, r * 1.6f))
    }

    fun arrow(dir: Float) {
        val p = Path().apply {
            moveTo(c.x - dir * r, c.y)
            lineTo(c.x - dir * r * 0.05f, c.y - r * 0.85f)
            lineTo(c.x - dir * r * 0.05f, c.y - r * 0.36f)
            lineTo(c.x + dir * r, c.y - r * 0.36f)
            lineTo(c.x + dir * r, c.y + r * 0.36f)
            lineTo(c.x - dir * r * 0.05f, c.y + r * 0.36f)
            lineTo(c.x - dir * r * 0.05f, c.y + r * 0.85f)
            close()
        }
        drawPath(p, color)
    }

    when (glyph) {
        KeyGlyph.HEADLIGHTS -> {
            lamp()
            for (i in -1..1) {
                val y = c.y + i * r * 0.5f
                drawLine(color, Offset(c.x - r * 0.3f, y), Offset(c.x - r * 1.05f, y), line.width, StrokeCap.Round)
            }
        }
        KeyGlyph.FOG -> {
            lamp()
            for (i in -1..1) {
                val y = c.y + i * r * 0.5f
                drawLine(color, Offset(c.x - r * 0.3f, y), Offset(c.x - r * 1.05f, y), line.width, StrokeCap.Round)
            }
            // The wavy line through the beams that makes it the fog-lamp symbol.
            val wave = Path().apply {
                moveTo(c.x - r * 0.68f, c.y - r * 0.95f)
                cubicTo(c.x - r * 0.95f, c.y - r * 0.45f, c.x - r * 0.4f, c.y - r * 0.2f, c.x - r * 0.68f, c.y)
                cubicTo(c.x - r * 0.95f, c.y + r * 0.2f, c.x - r * 0.4f, c.y + r * 0.45f, c.x - r * 0.68f, c.y + r * 0.95f)
            }
            drawPath(wave, color, style = Stroke(width = line.width * 0.8f, cap = StrokeCap.Round))
        }
        KeyGlyph.SIGNAL_LEFT -> arrow(1f)
        KeyGlyph.SIGNAL_RIGHT -> arrow(-1f)
        KeyGlyph.HAZARD -> {
            fun triangle(k: Float) = Path().apply {
                moveTo(c.x, c.y - r * k)
                lineTo(c.x + r * k * 1.05f, c.y + r * k * 0.8f)
                lineTo(c.x - r * k * 1.05f, c.y + r * k * 0.8f)
                close()
            }
            drawPath(triangle(1f), color, style = line)
            drawPath(triangle(0.42f).apply { translate(Offset(0f, r * 0.14f)) }, color, style = Stroke(line.width * 0.8f, join = StrokeJoin.Round))
        }
        KeyGlyph.RECOVER -> {
            // A turning arrow: put the car back.
            val rr = r * 0.78f
            drawArc(color, 30f, 285f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = line)
            val a = (315.0 * PI / 180.0)
            val end = Offset(c.x + rr * cos(a).toFloat(), c.y + rr * sin(a).toFloat())
            val tangent = Offset(-sin(a).toFloat(), cos(a).toFloat())
            val radial = Offset(cos(a).toFloat(), sin(a).toFloat())
            val head = Path().apply {
                moveTo(end.x + tangent.x * r * 0.62f, end.y + tangent.y * r * 0.62f)
                lineTo(end.x + radial.x * r * 0.42f, end.y + radial.y * r * 0.42f)
                lineTo(end.x - radial.x * r * 0.42f, end.y - radial.y * r * 0.42f)
                close()
            }
            drawPath(head, color)
        }
        KeyGlyph.HANDBRAKE -> {
            // The dashboard parking-brake light: a disc, a brake shoe either side, a P.
            drawCircle(color, r * 0.66f, c, style = line)
            drawArc(color, 135f, 90f, false, Offset(c.x - r * 1.04f, c.y - r * 1.04f), Size(r * 2.08f, r * 2.08f), style = line)
            drawArc(color, -45f, 90f, false, Offset(c.x - r * 1.04f, c.y - r * 1.04f), Size(r * 2.08f, r * 2.08f), style = line)
            val p = Path().apply {
                moveTo(c.x - r * 0.17f, c.y + r * 0.36f)
                lineTo(c.x - r * 0.17f, c.y - r * 0.34f)
                lineTo(c.x + r * 0.05f, c.y - r * 0.34f)
                cubicTo(c.x + r * 0.36f, c.y - r * 0.34f, c.x + r * 0.36f, c.y + r * 0.04f, c.x + r * 0.05f, c.y + r * 0.04f)
                lineTo(c.x - r * 0.17f, c.y + r * 0.04f)
            }
            drawPath(p, color, style = Stroke(line.width * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        KeyGlyph.HORN -> {
            // A horn: mouthpiece, flared bell, sound waves.
            val bell = Path().apply {
                moveTo(c.x - r * 0.95f, c.y - r * 0.22f)
                lineTo(c.x - r * 0.45f, c.y - r * 0.22f)
                lineTo(c.x + r * 0.15f, c.y - r * 0.72f)
                lineTo(c.x + r * 0.15f, c.y + r * 0.72f)
                lineTo(c.x - r * 0.45f, c.y + r * 0.22f)
                lineTo(c.x - r * 0.95f, c.y + r * 0.22f)
                close()
            }
            drawPath(bell, color)
            drawArc(color, -40f, 80f, false, Offset(c.x - r * 0.35f, c.y - r * 0.55f), Size(r * 1.1f, r * 1.1f), style = line)
            drawArc(color, -40f, 80f, false, Offset(c.x - r * 0.55f, c.y - r * 0.95f), Size(r * 1.9f, r * 1.9f), style = line)
        }
        KeyGlyph.CLUTCH -> {
            // A foot pedal from the side: ribbed pad, arm, pivot. (A clutch disc, drawn this
            // small, reads as a steering wheel.)
            drawLine(color, Offset(c.x + r * 0.62f, c.y - r * 0.82f), Offset(c.x - r * 0.02f, c.y + r * 0.22f), line.width, StrokeCap.Round)
            drawCircle(color, r * 0.16f, Offset(c.x + r * 0.62f, c.y - r * 0.82f))
            rotate(-32f, Offset(c.x - r * 0.12f, c.y + r * 0.42f)) {
                val pad = Size(r * 1.36f, r * 0.62f)
                val corner = Offset(c.x - r * 0.12f - pad.width / 2f, c.y + r * 0.42f - pad.height / 2f)
                drawRoundRect(color, corner, pad, CornerRadius(r * 0.16f), style = line)
                for (k in 1..3) {
                    val x = corner.x + pad.width * k / 4f
                    drawLine(color, Offset(x, corner.y + pad.height * 0.28f), Offset(x, corner.y + pad.height * 0.72f), line.width * 0.8f, StrokeCap.Round)
                }
            }
        }
        KeyGlyph.STABILITY -> {
            // The ESC light: a car from behind with two snaking skid marks under it.
            val body = Path().apply {
                moveTo(c.x - r * 0.75f, c.y - r * 0.05f)
                lineTo(c.x - r * 0.5f, c.y - r * 0.8f)
                lineTo(c.x + r * 0.5f, c.y - r * 0.8f)
                lineTo(c.x + r * 0.75f, c.y - r * 0.05f)
                close()
            }
            drawPath(body, color, style = line)
            for (side in listOf(-1f, 1f)) {
                val x = c.x + side * r * 0.48f
                val skid = Path().apply {
                    moveTo(x, c.y + r * 0.15f)
                    cubicTo(x + r * 0.4f, c.y + r * 0.4f, x - r * 0.4f, c.y + r * 0.7f, x, c.y + r * 0.98f)
                }
                drawPath(skid, color, style = line)
            }
        }
        KeyGlyph.FOUR_WD, KeyGlyph.DIFF_LOCK -> {
            // The drivetrain from above: two axles, a prop shaft, four wheels.
            // 4WD: every wheel filled (all driven). Diff lock: a cross on the shaft.
            val ax = r * 0.62f
            val ay = r * 0.66f
            val thin = line.width * 0.8f
            drawLine(color, Offset(c.x - ax, c.y - ay), Offset(c.x + ax, c.y - ay), thin, StrokeCap.Round)
            drawLine(color, Offset(c.x - ax, c.y + ay), Offset(c.x + ax, c.y + ay), thin, StrokeCap.Round)
            drawLine(color, Offset(c.x, c.y - ay), Offset(c.x, c.y + ay), thin, StrokeCap.Round)
            val wheel = Size(r * 0.36f, r * 0.68f)
            for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
                val topLeft = Offset(c.x + sx * ax - wheel.width / 2f, c.y + sy * ay - wheel.height / 2f)
                val corner = androidx.compose.ui.geometry.CornerRadius(r * 0.1f)
                if (glyph == KeyGlyph.FOUR_WD) drawRoundRect(color, topLeft, wheel, corner)
                else drawRoundRect(color, topLeft, wheel, corner, style = Stroke(thin))
            }
            if (glyph == KeyGlyph.DIFF_LOCK) {
                val k = r * 0.3f
                drawLine(color, Offset(c.x - k, c.y - k), Offset(c.x + k, c.y + k), line.width, StrokeCap.Round)
                drawLine(color, Offset(c.x - k, c.y + k), Offset(c.x + k, c.y - k), line.width, StrokeCap.Round)
            }
        }
        KeyGlyph.LOW_RANGE -> {
            // A steep climb with a wheel on it: what low range is for.
            val hill = Path().apply {
                moveTo(c.x - r, c.y + r * 0.85f)
                lineTo(c.x + r, c.y + r * 0.85f)
                lineTo(c.x + r, c.y - r * 0.5f)
                close()
            }
            drawPath(hill, color, style = line)
            drawCircle(color, r * 0.3f, Offset(c.x - r * 0.28f, c.y - r * 0.38f))
        }
        KeyGlyph.NITROUS -> {
            // A gas bottle: body, shoulder, valve.
            val w = r * 0.6f
            drawRoundRect(
                color, Offset(c.x - w, c.y - r * 0.35f), Size(w * 2, r * 1.3f),
                androidx.compose.ui.geometry.CornerRadius(r * 0.3f), style = line,
            )
            drawLine(color, Offset(c.x, c.y - r * 0.35f), Offset(c.x, c.y - r * 0.75f), line.width * 1.6f, StrokeCap.Butt)
            drawLine(color, Offset(c.x - r * 0.45f, c.y - r * 0.85f), Offset(c.x + r * 0.45f, c.y - r * 0.85f), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x - w * 0.5f, c.y + r * 0.3f), Offset(c.x + w * 0.5f, c.y + r * 0.3f), line.width * 0.8f, StrokeCap.Round)
        }
        KeyGlyph.DOORS -> {
            // A car from above with both front doors swung open.
            val w = r * 0.42f
            drawRoundRect(
                color, Offset(c.x - w, c.y - r * 0.95f), Size(w * 2, r * 1.9f),
                androidx.compose.ui.geometry.CornerRadius(r * 0.32f), style = line,
            )
            for (side in listOf(-1f, 1f)) {
                drawLine(
                    color, Offset(c.x + side * w, c.y - r * 0.3f), Offset(c.x + side * r * 1.02f, c.y + r * 0.12f),
                    line.width, StrokeCap.Round,
                )
            }
            drawLine(color, Offset(c.x - w * 0.55f, c.y - r * 0.4f), Offset(c.x + w * 0.55f, c.y - r * 0.4f), line.width * 0.8f, StrokeCap.Round)
        }
        KeyGlyph.CAMERA -> {
            // A camera: body, viewfinder hump, lens.
            drawRoundRect(
                color, Offset(c.x - r, c.y - r * 0.5f), Size(r * 2, r * 1.3f),
                androidx.compose.ui.geometry.CornerRadius(r * 0.2f), style = line,
            )
            drawLine(color, Offset(c.x - r * 0.35f, c.y - r * 0.72f), Offset(c.x + r * 0.35f, c.y - r * 0.72f), line.width * 1.5f, StrokeCap.Round)
            drawCircle(color, r * 0.36f, Offset(c.x, c.y + r * 0.15f), style = line)
        }
        KeyGlyph.GEARBOX -> {
            // The H of a shift gate.
            val x = r * 0.7f
            val y = r * 0.75f
            for (i in -1..1) drawLine(color, Offset(c.x + i * x, c.y - y), Offset(c.x + i * x, c.y + if (i == 1) 0f else y), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x - x, c.y), Offset(c.x + x, c.y), line.width, StrokeCap.Round)
            for (i in -1..1) drawCircle(color, line.width * 1.15f, Offset(c.x + i * x, c.y - y))
        }
        KeyGlyph.RESET -> {
            // Back to the start: an arrow running anticlockwise into a dot.
            val rr = r * 0.8f
            drawArc(color, -140f, 290f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = line)
            val a = (-140.0 * PI / 180.0)
            val end = Offset(c.x + rr * cos(a).toFloat(), c.y + rr * sin(a).toFloat())
            val head = Path().apply {
                moveTo(end.x - r * 0.42f, end.y - r * 0.5f)
                lineTo(end.x + r * 0.42f, end.y - r * 0.2f)
                lineTo(end.x - r * 0.1f, end.y + r * 0.4f)
                close()
            }
            drawPath(head, color)
            drawCircle(color, r * 0.16f, c)
        }
        KeyGlyph.PAUSE -> {
            for (side in listOf(-1f, 1f)) {
                drawRoundRect(
                    color, Offset(c.x + side * r * 0.42f - r * 0.2f, c.y - r * 0.8f), Size(r * 0.4f, r * 1.6f),
                    androidx.compose.ui.geometry.CornerRadius(r * 0.1f),
                )
            }
        }
        KeyGlyph.SLOW_MO -> {
            // A stopwatch dial with a slow hand: slow motion.
            drawCircle(color, r * 0.78f, Offset(c.x, c.y + r * 0.1f), style = line)
            drawLine(color, Offset(c.x - r * 0.28f, c.y - r * 0.88f), Offset(c.x + r * 0.28f, c.y - r * 0.88f), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x, c.y + r * 0.1f), Offset(c.x, c.y - r * 0.38f), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x, c.y + r * 0.1f), Offset(c.x + r * 0.38f, c.y + r * 0.28f), line.width, StrokeCap.Round)
        }
        KeyGlyph.CRUISE -> {
            // A speedometer arc with a pointer and a target arrow on the rim: cruise control.
            val rr = r * 0.82f
            drawArc(color, 150f, 240f, false, Offset(c.x - rr, c.y - rr + r * 0.12f), Size(rr * 2, rr * 2), style = line)
            drawLine(color, Offset(c.x, c.y + r * 0.18f), Offset(c.x + r * 0.46f, c.y - r * 0.26f), line.width, StrokeCap.Round)
            drawCircle(color, r * 0.14f, Offset(c.x, c.y + r * 0.18f))
            // Small arrow pointing down onto the arc.
            val tip = Offset(c.x + r * 0.62f, c.y - r * 0.56f)
            val arrow = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(tip.x + r * 0.34f, tip.y - r * 0.32f)
                lineTo(tip.x + r * 0.04f, tip.y - r * 0.44f)
                close()
            }
            drawPath(arrow, color)
        }
        KeyGlyph.MAP -> {
            // A folded map: three panels in a zigzag, and a pin.
            val fold = Path().apply {
                moveTo(c.x - r, c.y - r * 0.62f)
                lineTo(c.x - r * 0.33f, c.y - r * 0.82f)
                lineTo(c.x + r * 0.33f, c.y - r * 0.62f)
                lineTo(c.x + r, c.y - r * 0.82f)
                lineTo(c.x + r, c.y + r * 0.62f)
                lineTo(c.x + r * 0.33f, c.y + r * 0.82f)
                lineTo(c.x - r * 0.33f, c.y + r * 0.62f)
                lineTo(c.x - r, c.y + r * 0.82f)
                close()
            }
            drawPath(fold, color, style = line)
            drawLine(color, Offset(c.x - r * 0.33f, c.y - r * 0.82f), Offset(c.x - r * 0.33f, c.y + r * 0.62f), line.width * 0.7f)
            drawLine(color, Offset(c.x + r * 0.33f, c.y - r * 0.62f), Offset(c.x + r * 0.33f, c.y + r * 0.82f), line.width * 0.7f)
            drawCircle(color, r * 0.2f, Offset(c.x, c.y - r * 0.05f))
        }
        KeyGlyph.WALK -> {
            // A walking figure: head, body, a leg forward and an arm swinging back.
            drawCircle(color, r * 0.18f, Offset(c.x + r * 0.08f, c.y - r * 0.78f))
            val hip = Offset(c.x - r * 0.02f, c.y + r * 0.15f)
            val neck = Offset(c.x + r * 0.10f, c.y - r * 0.50f)
            drawLine(color, neck, hip, line.width * 1.15f, StrokeCap.Round)
            drawLine(color, hip, Offset(c.x + r * 0.42f, c.y + r * 0.55f), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x + r * 0.42f, c.y + r * 0.55f), Offset(c.x + r * 0.40f, c.y + r * 0.95f), line.width, StrokeCap.Round)
            drawLine(color, hip, Offset(c.x - r * 0.30f, c.y + r * 0.60f), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x - r * 0.30f, c.y + r * 0.60f), Offset(c.x - r * 0.55f, c.y + r * 0.92f), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x + r * 0.07f, c.y - r * 0.38f), Offset(c.x + r * 0.50f, c.y - r * 0.05f), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x + r * 0.07f, c.y - r * 0.38f), Offset(c.x - r * 0.38f, c.y - r * 0.12f), line.width, StrokeCap.Round)
        }
        KeyGlyph.INTERACT -> {
            // A pointing tap: a ring, a dot, and short rays — "use this".
            drawCircle(color, r * 0.5f, c, style = line)
            drawCircle(color, r * 0.16f, c)
            for (k in 0 until 4) {
                val a = (k * 90.0 + 45.0) * PI / 180.0
                val dx = cos(a).toFloat()
                val dy = sin(a).toFloat()
                drawLine(color, Offset(c.x + dx * r * 0.72f, c.y + dy * r * 0.72f), Offset(c.x + dx * r * 1.0f, c.y + dy * r * 1.0f), line.width, StrokeCap.Round)
            }
        }
        KeyGlyph.MENU -> {
            // Three lines: a menu.
            for (k in -1..1) drawLine(color, Offset(c.x - r * 0.8f, c.y + k * r * 0.55f), Offset(c.x + r * 0.8f, c.y + k * r * 0.55f), line.width * 1.1f, StrokeCap.Round)
        }
        KeyGlyph.ABS -> {
            // The brake disc with its two shoes; the letters stand in it on a real dashboard too.
            drawCircle(color, r * 0.66f, c, style = line)
            drawArc(color, 135f, 90f, false, Offset(c.x - r * 1.04f, c.y - r * 1.04f), Size(r * 2.08f, r * 2.08f), style = line)
            drawArc(color, -45f, 90f, false, Offset(c.x - r * 1.04f, c.y - r * 1.04f), Size(r * 2.08f, r * 2.08f), style = line)
            drawLine(color, Offset(c.x, c.y - r * 0.3f), Offset(c.x, c.y + r * 0.06f), line.width * 1.1f, StrokeCap.Round)
            drawCircle(color, line.width * 0.62f, Offset(c.x, c.y + r * 0.32f))
        }
        KeyGlyph.OIL -> {
            // An oil can: body, spout with a drop, handle.
            val can = Path().apply {
                moveTo(c.x - r * 0.62f, c.y - r * 0.18f)
                lineTo(c.x + r * 0.22f, c.y - r * 0.18f)
                lineTo(c.x + r * 0.42f, c.y + r * 0.04f)
                lineTo(c.x + r * 0.94f, c.y - r * 0.26f)
                lineTo(c.x + r * 0.40f, c.y + r * 0.56f)
                lineTo(c.x - r * 0.62f, c.y + r * 0.56f)
                close()
            }
            drawPath(can, color, style = line)
            drawLine(color, Offset(c.x - r * 0.2f, c.y - r * 0.18f), Offset(c.x - r * 0.2f, c.y - r * 0.48f), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x - r * 0.46f, c.y - r * 0.5f), Offset(c.x + r * 0.06f, c.y - r * 0.5f), line.width, StrokeCap.Round)
            drawLine(color, Offset(c.x - r * 0.62f, c.y - r * 0.02f), Offset(c.x - r * 1.02f, c.y - r * 0.2f), line.width, StrokeCap.Round)
            drawCircle(color, r * 0.12f, Offset(c.x + r * 0.98f, c.y + r * 0.2f))
        }
        KeyGlyph.BATTERY -> {
            drawRoundRect(color, Offset(c.x - r * 0.98f, c.y - r * 0.46f), Size(r * 1.96f, r * 1.16f), CornerRadius(r * 0.1f), style = line)
            for (side in listOf(-1f, 1f)) drawLine(color, Offset(c.x + side * r * 0.72f, c.y - r * 0.62f), Offset(c.x + side * r * 0.42f, c.y - r * 0.62f), line.width * 1.4f)
            drawLine(color, Offset(c.x - r * 0.7f, c.y + r * 0.12f), Offset(c.x - r * 0.26f, c.y + r * 0.12f), line.width * 0.9f)
            drawLine(color, Offset(c.x + r * 0.26f, c.y + r * 0.12f), Offset(c.x + r * 0.7f, c.y + r * 0.12f), line.width * 0.9f)
            drawLine(color, Offset(c.x + r * 0.48f, c.y - r * 0.1f), Offset(c.x + r * 0.48f, c.y + r * 0.34f), line.width * 0.9f)
        }
        KeyGlyph.MORE -> {
            for (i in -1..1) drawCircle(color, s * 0.085f, Offset(c.x + i * r * 0.72f, c.y))
        }
        KeyGlyph.SHIFT_UP, KeyGlyph.SHIFT_DOWN -> {
            // A paddle-shifter mark: a bold + or - in a ring, and an arrowhead on the
            // side the gear goes (up above the ring, down below it).
            val up = glyph == KeyGlyph.SHIFT_UP
            val dir = if (up) -1f else 1f
            val ringR = r * 0.56f
            val ringC = Offset(c.x, c.y - dir * r * 0.30f)
            drawCircle(color, ringR, ringC, style = Stroke(s * 0.06f))
            val bar = ringR * 0.52f
            val thick = s * 0.085f
            drawLine(color, Offset(ringC.x - bar, ringC.y), Offset(ringC.x + bar, ringC.y), thick, StrokeCap.Round)
            if (up) drawLine(color, Offset(ringC.x, ringC.y - bar), Offset(ringC.x, ringC.y + bar), thick, StrokeCap.Round)
            val tipY = c.y + dir * r * 1.02f
            val baseY = c.y + dir * r * 0.52f
            val head = Path().apply {
                moveTo(c.x, tipY)
                lineTo(c.x + r * 0.50f, baseY)
                lineTo(c.x - r * 0.50f, baseY)
                close()
            }
            drawPath(head, color)
            drawPath(head, color, style = Stroke(s * 0.04f, join = StrokeJoin.Round))
        }
    }
}
