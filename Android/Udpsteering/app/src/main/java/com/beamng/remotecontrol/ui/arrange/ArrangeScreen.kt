package com.beamng.remotecontrol.ui.arrange

import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.ModProtocol
import com.beamng.remotecontrol.settings.DriveArrangement
import com.beamng.remotecontrol.settings.DriveKey
import com.beamng.remotecontrol.settings.DrivePart
import com.beamng.remotecontrol.settings.KeySlots
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.ButtonLook
import com.beamng.remotecontrol.ui.DangerButton
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.GameButton
import com.beamng.remotecontrol.ui.MainButton
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.dash.sampleDashState
import com.beamng.remotecontrol.ui.drive.Arranging
import com.beamng.remotecontrol.ui.drive.DriveScreen
import com.beamng.remotecontrol.ui.drive.KeyFace
import com.beamng.remotecontrol.ui.drive.KeyMark
import com.beamng.remotecontrol.ui.drive.ModControls
import com.beamng.remotecontrol.ui.drive.Pedal
import com.beamng.remotecontrol.ui.drive.PedalPlate
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.PEDAL_NAME_UNITS
import com.beamng.remotecontrol.ui.drive.ArrowButtons
import com.beamng.remotecontrol.ui.drive.ShiftStyle
import com.beamng.remotecontrol.ui.drive.Shifter
import com.beamng.remotecontrol.ui.drive.StartKey
import com.beamng.remotecontrol.ui.drive.SteeringWheel
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.drive.driveParts
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.roundToInt

/** How the drive screen looks at the moment; the arranging screen shows it the same. [mod] null = the mod was never met. */
class ArrangeLook(
    val controlType: Int, val splitPedals: Boolean, val layout: DashLayout, val wheel: WheelStyle, val pedals: PedalStyle,
    val shifter: ShiftStyle, val metric: Boolean, val gForce: Boolean, val mod: ModControls?,
) {
    val thumbs get() = controlType == SettingsManager.CONTROL_GYROSCOPE && splitPedals

    /** The fixed layout shows every place at the wheel, also one with nothing in it. */
    internal fun modWith(a: DriveArrangement) = mod?.copy(slots = a.slots, gameKeyOrder = a.gameOrder, everySlot = !a.free)

    internal fun parts(a: DriveArrangement): List<DrivePart> = driveParts(modWith(a), thumbs)
}

/**
 * The drive screen with everything on it taken in hand instead of used. Two ways: fixed places,
 * where a drag trades two keys or parts, and free, where a part stands wherever there is room.
 * [onChange] gets every change; there is nothing to save at the end.
 */
@Composable
fun ArrangeScreen(start: DriveArrangement, look: ArrangeLook, onChange: (DriveArrangement) -> Unit, onDone: () -> Unit) {
    val arranger = remember {
        Arranger(start, look.thumbs, look.controlType == SettingsManager.CONTROL_BUTTONS, look::parts)
    }
    ArrangeScreen(arranger, look, onChange, onDone)
}

@Composable
internal fun ArrangeScreen(arranger: Arranger, look: ArrangeLook, onChange: (DriveArrangement) -> Unit, onDone: () -> Unit) {
    val now = arranger.now
    val mod = look.modWith(now)
    LaunchedEffect(Unit) {
        snapshotFlow { arranger.now to arranger.grab }.collect { (arrangement, grab) -> if (grab == null) onChange(arrangement) }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { Triple(arranger.parts.toMap(), arranger.content, arranger.now) }.collect { arranger.settle() }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize()) {
            Below(arranger, look, mod)
            // Lies over the drive screen, so nothing on it can be pressed.
            Box(
                Modifier.fillMaxSize().pointerInput(arranger) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        if (!arranger.take(down.position)) return@awaitEachGesture
                        var lifted = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    // A cancelled gesture ends in a release that is already consumed.
                                    lifted = !change.isConsumed
                                    break
                                }
                                arranger.move(change.position)
                                change.consume()
                            }
                        } finally {
                            if (lifted) arranger.drop() else arranger.letGo()
                        }
                    }
                },
            )
            Marks(arranger)
            Page(arranger, mod, onDone)
            Lifted(arranger, look, mod)
        }
    }
}

/** The drive screen itself, with standing sample values. */
@Composable
private fun Below(arranger: Arranger, look: ArrangeLook, mod: ModControls?) {
    val telemetry = remember { sampleDashState(look.metric).telemetry.apply { connected = true; engine = ModProtocol.EngineState.RUNNING } }
    val now = arranger.now
    key(arranger.round) {
        Box(Modifier.clearAndSetSemantics { }) {
            DriveScreen(
                telemetry = telemetry, metricUnits = look.metric, controlType = look.controlType, dashboardOnly = false, perfTimerEnabled = false,
                showGForce = look.gForce, analogPedals = true, splitPedals = look.splitPedals, layout = look.layout, mirrored = now.mirrored, mod = mod,
                wheelLockDeg = 450f, wheelStyle = look.wheel, pedalStyle = look.pedals, shiftStyle = look.shifter,
                wheelScale = now.wheelPercent / 100f, wheelRest = null, wheelRestStrength = { 1f }, wheelGameAngle = { null }, onWheelHeld = {},
                onLookDrag = null, steering = { 0f }, onThrottle = {}, onBrake = {}, onSteerLeft = {}, onSteerRight = {}, onWheel = {},
                onWheelRelease = {}, arrangement = now, onOpenSettings = {},
                arranging = remember {
                    Arranging(
                        showGauges = now.free,
                        onContent = { arranger.content = it },
                        onPlaced = { part, at ->
                            arranger.parts[part] = at
                            val slot = DrivePart.SLOTS.indexOf(part)
                            if (slot >= 0) arranger.slots[KeySlots.WHEEL_START + slot] = at
                        },
                        hidden = { if (arranger.now.free) null else (arranger.grab as? Grab.Part)?.part },
                        moving = { if (arranger.now.free) (arranger.grab as? Grab.Part)?.part else null },
                        shift = { arranger.shift },
                    )
                },
            )
        }
    }
}

/** A rectangle of the window, for what is laid over the drive screen. */
@Composable
private fun At(r: Rect, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    Box(
        Modifier.offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }.size(with(d) { r.width.toDp() }, with(d) { r.height.toDp() }),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The page in the middle: how it is done and, with fixed places, every key there is. */
@Composable
private fun Page(arranger: Arranger, mod: ModControls?, onDone: () -> Unit) {
    val content = arranger.content
    if (content.width <= 0f) return
    val now = arranger.now
    val density = LocalDensity.current
    if (now.free) {
        val top = content.top + arranger.u * 2.2f
        At(Rect(content.left + content.width * 0.28f, top, content.right - content.width * 0.235f, top + arranger.u * 9)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val u = minOf(maxHeight / 9, maxWidth / 98)
                Row(Modifier.fillMaxSize(), Arrangement.spacedBy(u * 1.6f), Alignment.CenterVertically) {
                    Ways(arranger, u, Modifier.weight(1.45f).fillMaxHeight())
                    ResetAndDone(arranger, u, Modifier.weight(0.75f).fillMaxHeight(), Modifier.weight(0.8f).fillMaxHeight(), onDone)
                }
            }
        }
        return
    }
    val middle = arranger.parts[DrivePart.GAUGES] ?: return
    At(Rect(middle.left, content.top, middle.right, content.bottom)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Graphite.PanelBottom)) {
            val u = minOf(maxHeight / 100, maxWidth / 86)
            Column(Modifier.fillMaxSize().padding(horizontal = u * 1.6f, vertical = u * 2.4f), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                Ways(arranger, u, Modifier.fillMaxWidth(0.8f).height(u * 8.4f))
                // The screen is laid out left to right in every language, its sentences are not.
                val rtl = LocalConfiguration.current.layoutDirection == View.LAYOUT_DIRECTION_RTL
                CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FitText(stringResource(R.string.arrange_hint), u * 3.5f, Graphite.Text, Modifier.fillMaxWidth(), maxLines = 1, align = TextAlign.Center)
                        FitText(
                            stringResource(R.string.arrange_hint_size), u * 3.2f, Graphite.Soft, Modifier.fillMaxWidth(), maxLines = 1,
                            weight = FontWeight.SemiBold, align = TextAlign.Center,
                        )
                    }
                }
                if (mod != null) {
                    for (page in 0 until KeySlots.PAGES) KeyPage(arranger, mod, page, u)
                }
                Row(Modifier.fillMaxWidth().height(u * 9.4f), Arrangement.spacedBy(u * 1.6f)) {
                    ResetAndDone(arranger, u, Modifier.weight(1f).fillMaxHeight(), Modifier.weight(2f).fillMaxHeight(), onDone)
                }
            }
        }
    }
}

@Composable
private fun ResetAndDone(arranger: Arranger, u: Dp, reset: Modifier, done: Modifier, onDone: () -> Unit) {
    if (arranger.undo == null) GameButton(stringResource(R.string.arrange_reset), u, reset, ButtonLook.SECOND) { arranger.reset() }
    else GameButton(stringResource(R.string.arrange_undo), u, reset, ButtonLook.SECOND) { arranger.takeBack() }
    GameButton(stringResource(R.string.arrange_done), u, done, ButtonLook.MAIN, onClick = onDone)
}

/** Fixed places or free. */
@Composable
private fun Ways(arranger: Arranger, u: Dp, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(u * 1.1f)).background(Graphite.Track)) {
        for ((free, label) in listOf(false to R.string.arrange_fixed, true to R.string.arrange_free)) {
            val on = arranger.now.free == free
            Box(
                Modifier.weight(1f).fillMaxHeight().background(if (on) MainButton else Color.Transparent)
                    .clickable(role = Role.Tab) { arranger.showFree(free) }.semantics { selected = on }.padding(horizontal = u),
                contentAlignment = Alignment.Center,
            ) { FitText(stringResource(label), u * 3.2f, if (on) Color.White else Graphite.Text, maxLines = 1, align = TextAlign.Center) }
        }
    }
}

@Composable
private fun KeyPage(arranger: Arranger, mod: ModControls, page: Int, u: Dp) {
    val keys = arranger.now.shownSlots
    val held = (arranger.grab as? Grab.Key)?.slot
    Row(Modifier.fillMaxWidth().height(u * 11.6f), Arrangement.spacedBy(u * 0.9f), Alignment.CenterVertically) {
        for (i in 0 until KeySlots.PER_PAGE) {
            val slot = page * KeySlots.PER_PAGE + i
            val driveKey = keys[slot]?.takeIf { slot != held }
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .onGloballyPositioned { arranger.slots[slot] = Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat())) },
                propagateMinConstraints = true,
            ) { if (driveKey != null) StillKey(driveKey, mod, u) }
        }
        Column(Modifier.weight(0.8f), horizontalAlignment = Alignment.CenterHorizontally) {
            FitText(stringResource(R.string.arrange_page), u * 2.4f, Graphite.Muted, maxLines = 1, align = TextAlign.Center)
            FitText("${page + 1}", u * 3.8f, Graphite.Text, maxLines = 1, heading = true)
        }
    }
}

/** A key to look at. Pale: switched off in the settings, so it takes no room while driving. */
@Composable
private fun StillKey(key: DriveKey, mod: ModControls, u: Dp, lit: Boolean = false) =
    KeyFace(lit, false, Graphite.Orange, u, Modifier.fillMaxSize().alpha(if (mod.shows(key)) 1f else 0.35f)) { KeyMark(key, it, u) }

/** The frames round what can be moved, the arrows for the sizes, the lines and the place aimed at. */
@Composable
private fun Marks(arranger: Arranger) {
    val orange = Graphite.Orange
    val red = Graphite.Red
    val line = Graphite.Blue
    val faint = Graphite.Muted
    Canvas(Modifier.fillMaxSize()) {
        val u = arranger.u
        if (u <= 0f || arranger.measuring) return@Canvas
        val dash = Stroke(u * 0.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * 1.3f, u * 1.1f)))
        val round = CornerRadius(u * 1.6f)
        fun frame(r: Rect, color: Color, style: Stroke, out: Float = u * 0.5f) =
            drawRoundRect(color, Offset(r.left - out, r.top - out), Size(r.width + out * 2, r.height + out * 2), round, style)
        fun aim(r: Rect, color: Color) {
            drawRoundRect(color.copy(alpha = 0.18f), r.topLeft, r.size, round)
            frame(r, color, Stroke(u * 0.7f))
        }

        val held = (arranger.grab as? Grab.Part)?.part
        for (part in arranger.movable) {
            val r = arranger.rectOf(part) ?: continue
            if (part != held) frame(r, orange.copy(alpha = 0.7f), dash)
            else if (!arranger.now.free) frame(r, faint, dash)
            else {
                val there = r.translate(arranger.shift)
                if (arranger.taken) {
                    aim(there, red)
                    arranger.keptUnder(there).forEach { aim(it, red) }
                    for (other in arranger.movable) if (other != part) arranger.rectOf(other)?.takeIf { it.overlaps(there) }?.let { aim(it, red) }
                } else {
                    frame(there, orange, Stroke(u * 0.7f))
                }
            }
        }
        arranger.partTarget()?.let { aim(it.first, orange) }
        arranger.lineX?.let { drawLine(line, Offset(it, arranger.content.top), Offset(it, arranger.content.bottom), u * 0.4f) }
        arranger.lineY?.let { drawLine(line, Offset(arranger.content.left, it), Offset(arranger.content.right, it), u * 0.4f) }
        if (held == null) {
            for (part in arranger.sizable) {
                val pedal = part == DrivePart.BRAKE || part == DrivePart.GAS
                arranger.handle(part)?.let { sizeArrow(it, u, if (pedal) 0f else 45f) }
            }
        }
    }
    // Over the page: the empty places and the one the key in hand would go to.
    if (arranger.now.free) return
    val keys = arranger.now.shownSlots
    val held = (arranger.grab as? Grab.Key)?.slot
    val aim = arranger.keyTarget()
    Canvas(Modifier.fillMaxSize()) {
        val u = arranger.u
        for (slot in KeySlots.WHEEL_START until KeySlots.SIZE) slotMark(arranger.slots[slot] ?: continue, keys[slot] == null || slot == held, slot == aim, u, faint, orange)
    }
}

private fun DrawScope.slotMark(r: Rect, empty: Boolean, aimed: Boolean, u: Float, faint: Color, orange: Color) {
    val round = CornerRadius(u * 1.1f)
    if (aimed) {
        drawRoundRect(orange, Offset(r.left - u * 0.6f, r.top - u * 0.6f), Size(r.width + u * 1.2f, r.height + u * 1.2f), round, Stroke(u * 0.6f))
    } else if (empty) {
        drawRoundRect(faint, r.topLeft, r.size, round, Stroke(u * 0.35f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * 0.9f, u * 0.8f))))
    }
}

/** The round button with a double arrow that changes a size. */
private fun DrawScope.sizeArrow(at: Offset, u: Float, turn: Float) {
    drawCircle(Color.Black.copy(alpha = 0.35f), u * 3.1f, at + Offset(0f, u * 0.4f))
    drawCircle(MainButton, u * 2.9f, at)
    rotate(turn, at) {
        val w = u * 0.45f
        val reach = u * 1.6f
        val head = u * 0.8f
        drawLine(Color.White, at - Offset(0f, reach), at + Offset(0f, reach), w, StrokeCap.Round)
        for (way in listOf(-1f, 1f)) for (side in listOf(-1f, 1f)) {
            drawLine(Color.White, at + Offset(0f, way * reach), at + Offset(side * head, way * (reach - head)), w, StrokeCap.Round)
        }
    }
}

/** What the finger carries, over everything else, and the word for a place that is taken. */
@Composable
private fun Lifted(arranger: Arranger, look: ArrangeLook, mod: ModControls?) {
    val density = LocalDensity.current
    val px = arranger.u
    if (px <= 0f) return
    val u = with(density) { px.toDp() }
    val at = arranger.finger
    when (val grab = arranger.grab) {
        is Grab.Key -> {
            val key = arranger.now.shownSlots[grab.slot] ?: return
            // The slots of the page are marked here too: the page lies over the other marks.
            Canvas(Modifier.fillMaxSize()) {
                val aim = arranger.keyTarget()
                for (slot in listOfNotNull(grab.slot, aim)) if (slot < KeySlots.WHEEL_START) {
                    slotMark(arranger.slots[slot] ?: continue, true, slot == aim, px, Graphite.Muted, Graphite.Orange)
                }
            }
            // Above the finger, which would hide it.
            At(Rect(at.x - px * 8, at.y - px * 17, at.x + px * 8, at.y - px * 4)) { if (mod != null) StillKey(key, mod, u * 1.1f, lit = true) }
        }
        is Grab.Part -> {
            if (arranger.now.free) {
                val r = arranger.rectOf(grab.part)?.translate(arranger.shift) ?: return
                if (!arranger.taken) return
                val top = (r.top - px * 9).coerceAtLeast(arranger.content.top + px)
                val middle = r.center.x.coerceIn(arranger.content.left + px * 20, arranger.content.right - px * 20)
                At(Rect(middle - px * 20, top, middle + px * 20, top + px * 7)) {
                    Box(Modifier.background(DangerButton, RoundedCornerShape(u * 1.1f)).padding(horizontal = u * 2.4f, vertical = u * 1.2f)) {
                        FitText(stringResource(R.string.arrange_taken), u * 3.3f, Color.White, maxLines = 1)
                    }
                }
                return
            }
            val r = arranger.parts[grab.part]?.translate(arranger.shift) ?: return
            val w = with(density) { r.width.toDp() }
            val h = with(density) { r.height.toDp() }
            // The whole screen: a pale box cuts off what reaches out of it.
            Box(Modifier.fillMaxSize().clearAndSetSemantics { }.alpha(0.92f)) {
                At(r) {
                    when (grab.part) {
                        DrivePart.STEER ->
                            if (arranger.arrows) ArrowButtons(w, u, {}, {})
                            else SteeringWheel(w, draggable = false, displayValue = { 0f }, style = look.wheel, onValue = {}, onRelease = {})
                        DrivePart.SHIFTER -> if (mod != null) Shifter(look.shifter, mod, "4", u, Modifier.fillMaxSize())
                        DrivePart.START -> {
                            val telemetry = remember { sampleDashState(look.metric).telemetry.apply { engine = ModProtocol.EngineState.RUNNING } }
                            StartKey(telemetry, w, {})
                        }
                        DrivePart.BRAKE, DrivePart.GAS -> {
                            val gas = grab.part == DrivePart.GAS
                            val pu = minOf(u, w / 19)
                            val plate = h - pu * PEDAL_NAME_UNITS
                            Pedal(
                                stringResource(if (gas) R.string.drive_gas else R.string.drive_brake), Graphite.Orange, w - pu * 3, plate,
                                PedalPlate.nearest(plate / (w - pu * 3)), look.pedals, analog = true, u = pu, plateHeight = plate, onValue = {},
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }
        is Grab.Size, null -> Unit
    }
}
