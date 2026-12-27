package com.beamng.remotecontrol.ui.arrange

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.beamng.remotecontrol.settings.DriveArrangement
import com.beamng.remotecontrol.settings.DrivePart
import com.beamng.remotecontrol.settings.FreeLayout
import com.beamng.remotecontrol.settings.KeySlots
import com.beamng.remotecontrol.settings.Place
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.ui.drive.PEDAL_NAME_UNITS
import com.beamng.remotecontrol.ui.drive.keptFree
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** What the finger has hold of. */
internal sealed interface Grab {
    data class Key(val slot: Int) : Grab
    data class Part(val part: DrivePart) : Grab
    data class Size(val part: DrivePart) : Grab
}

/**
 * The rules of the arranging screen: what a touch takes, where it may go and what it changes.
 * All places are in px of the window; the screen tells them through [content], [parts] and [slots].
 *
 * [thumbs]: tilt with a pedal for each thumb. [arrows]: arrow keys stand in the wheel's place,
 * and the fixed layout has no sizes for those. [partsOf]: the parts the screen has when it is
 * arranged like that; a key switched off in the settings has no place among them.
 */
internal class Arranger(start: DriveArrangement, val thumbs: Boolean, val arrows: Boolean, private val partsOf: (DriveArrangement) -> List<DrivePart>) {

    var now by mutableStateOf(start)
        private set

    val wanted: List<DrivePart> get() = partsOf(now)

    /** Goes up when the drive screen has to be built anew, so that all of it tells its places again. */
    var round by mutableStateOf(0)
        private set

    /** What "first layout" replaced, until something else changes. */
    var undo by mutableStateOf<DriveArrangement?>(null)
        private set

    var content by mutableStateOf(Rect.Zero)
    val parts = mutableStateMapOf<DrivePart, Rect>()
    val slots = mutableStateMapOf<Int, Rect>()

    var grab by mutableStateOf<Grab?>(null)
        private set
    var finger by mutableStateOf(Offset.Zero)
        private set

    /** How far the part under the finger stands from its place. */
    var shift by mutableStateOf(Offset.Zero)
        private set

    /** The part whose size can be changed besides those that always show it. */
    var chosen by mutableStateOf<DrivePart?>(null)
        private set

    /** The part in hand is over another one or where none may stand. */
    var taken by mutableStateOf(false)
        private set
    /** Lines the part in hand has snapped to: x of an upright one, y of a level one. */
    var lineX by mutableStateOf<Float?>(null)
        private set
    var lineY by mutableStateOf<Float?>(null)
        private set

    private var from = Offset.Zero
    private var before = start
    private var rect = Rect.Zero

    /** 1% of the screen's height. */
    val u get() = content.height / 100f

    /** The free places are still to be read off the fixed layout, which has to be on the screen for that. */
    val measuring get() = now.free && now.places.isEmpty()

    fun showFree(free: Boolean) {
        if (free == now.free) return
        letGo()
        chosen = null
        now = now.copy(free = free)
        again()
    }

    private fun again() {
        parts.clear()
        round++
    }

    /**
     * Gives every part its free place: at first the one it has in the fixed layout, later, for a
     * key switched on since, the same spot the drive screen gives it.
     */
    fun settle() {
        if (!now.free || content.width <= 0f) return
        val wanted = wanted
        if (measuring) {
            if (wanted.all { it in parts }) now = now.copy(places = wanted.associateWith { place(parts.getValue(it)) })
        } else if (wanted.any { it !in now.places }) {
            now = now.copy(places = now.places + FreeLayout.fill(now.places, wanted, keptFree(content.width / u)))
        }
    }

    fun reset() {
        letGo()
        chosen = null
        undo = now
        now = DriveArrangement(free = now.free)
        again()
    }

    fun takeBack() {
        undo?.let { now = it }
        undo = null
        again()
    }

    private fun place(r: Rect) = Place(
        (r.left - content.left) / content.width, (r.top - content.top) / content.height, r.width / content.width, r.height / content.height,
    )

    fun rectOf(part: DrivePart): Rect? {
        if (!now.free || measuring) return parts[part]
        return now.places[part]?.let(::rect) ?: parts[part]
    }

    private fun rect(p: Place): Rect {
        val left = content.left + p.x * content.width
        val top = content.top + p.y * content.height
        return Rect(left, top, left + p.w * content.width, top + p.h * content.height)
    }

    private fun isPedal(part: DrivePart) = part == DrivePart.BRAKE || part == DrivePart.GAS

    /** The parts that can be taken in hand; in the fixed layout the middle belongs to the pages of keys. */
    val movable: List<DrivePart> get() =
        if (now.free) wanted else wanted.filter { it != DrivePart.GAUGES && it != DrivePart.KEYS && it !in DrivePart.SLOTS }

    /** The parts with an arrow for their size. */
    val sizable: List<DrivePart> get() = when {
        !now.free -> wanted.filter { isPedal(it) || it == DrivePart.STEER && !arrows }
        else -> wanted.filter { isPedal(it) || it == DrivePart.STEER || it == DrivePart.GAUGES || it == DrivePart.KEYS || it == chosen }
    }

    /** Where the arrow of [part] stands: over a pedal, at the upper corner of the rest. */
    fun handle(part: DrivePart): Offset? = rectOf(part)?.let { if (isPedal(part)) it.topCenter else it.topRight }

    fun take(at: Offset): Boolean {
        letGo()
        val size = sizable.mapNotNull { part -> handle(part)?.let { part to (it - at).getDistance() } }.filter { it.second < u * 6 }.minByOrNull { it.second }
        val slot = if (now.free) null else slots.entries.firstOrNull { it.value.contains(at) && now.shownSlots[it.key] != null }?.key
        // Of two that overlap the smaller one: the larger can be taken elsewhere.
        val part = movable.filter { rectOf(it)?.contains(at) == true }.minByOrNull { rectOf(it)!!.let { r -> r.width * r.height } }
        grab = when {
            size != null -> Grab.Size(size.first)
            slot != null -> Grab.Key(slot)
            part != null -> Grab.Part(part)
            else -> null
        }
        finger = at
        from = at
        before = now
        if (now.free) chosen = size?.first ?: part
        rect = (size?.first ?: part)?.let(::rectOf) ?: Rect.Zero
        return grab != null
    }

    fun move(at: Offset) {
        finger = at
        val way = at - from
        when (val g = grab) {
            is Grab.Part -> if (now.free) slide(g.part, way) else shift = way
            is Grab.Size -> if (now.free) resize(g.part, way) else resizeFixed(g.part, way)
            is Grab.Key, null -> Unit
        }
    }

    fun drop() {
        val g = grab
        if (g is Grab.Key) keyTarget()?.let { change(now.copy(slots = KeySlots.swap(now.shownSlots, g.slot, it))) }
        if (g is Grab.Part) {
            if (!now.free) partTarget()?.let { change(it.second) }
            else if (!taken && shift != Offset.Zero) change(now.copy(places = with(g.part, place(rect.translate(shift)))))
        }
        if (g is Grab.Size && now != before) undo = null
        letGo()
    }

    fun letGo() {
        grab = null
        shift = Offset.Zero
        taken = false
        lineX = null
        lineY = null
    }

    private fun change(next: DriveArrangement) {
        undo = null
        now = next
    }

    /** The place the key in hand would go to. */
    fun keyTarget(): Int? {
        val from = (grab as? Grab.Key)?.slot ?: return null
        val near = slots.minByOrNull { distance(it.value, finger) } ?: return null
        return near.key.takeIf { it != from && distance(near.value, finger) < u * 6 }
    }

    private fun distance(r: Rect, p: Offset) = hypot(maxOf(r.left - p.x, p.x - r.right, 0f), maxOf(r.top - p.y, p.y - r.bottom, 0f))

    /**
     * In the fixed layout: the area the part in hand would go to, and what that changes. The
     * shifter and what stands over the other pedal trade places; anything else changes sides.
     */
    fun partTarget(): Pair<Rect, DriveArrangement>? {
        val part = (grab as? Grab.Part)?.part ?: return null
        val brake = parts[DrivePart.BRAKE] ?: return null
        val gas = parts[DrivePart.GAS] ?: return null
        if (part == DrivePart.SHIFTER || part == DrivePart.START) {
            val overBrake = (part == DrivePart.SHIFTER) == now.swapped
            val pedal = if (overBrake) brake else gas
            if (finger.x < pedal.left || finger.x > pedal.right) return null
            val other = parts[if (part == DrivePart.SHIFTER) DrivePart.START else DrivePart.SHIFTER]
            val top = content.top + u * 8
            val area = Rect(pedal.left, minOf(top, other?.top ?: top), pedal.right, maxOf(pedal.top - u * 2, content.top + u * 26))
            return area to now.copy(swapped = !now.swapped)
        }
        val pedals = Rect(minOf(brake.left, gas.left), content.top + u * 8, maxOf(brake.right, gas.right), maxOf(brake.bottom, gas.bottom))
        val target = when {
            thumbs -> if (part == DrivePart.BRAKE) gas else brake
            part == DrivePart.STEER -> pedals
            else -> parts[DrivePart.STEER] ?: return null
        }
        val home = rect.center.x
        // Past the middle of the screen counts as the other side.
        val across = (finger.x - content.center.x) * (home - content.center.x) < 0f
        return if (across) target to now.copy(mirrored = !now.mirrored) else null
    }

    private fun resizeFixed(part: DrivePart, way: Offset) {
        if (part == DrivePart.STEER) {
            val full = rect.width / (before.wheelPercent / 100f)
            val percent = before.wheelPercent + 100f * (way.x - way.y) / full
            now = now.copy(wheelPercent = whole(percent, SettingsManager.WHEEL_SIZE_MIN, SettingsManager.WHEEL_SIZE_MAX))
            return
        }
        val old = if (part == DrivePart.GAS) before.gasPercent else before.brakePercent
        val natural = maxOf(rect.height - u * PEDAL_NAME_UNITS, u) / (old / 100f)
        // One place in twenty holds: it is the size the pedal's picture was made for.
        val percent = whole(old - 100f * way.y / natural, SettingsManager.PEDAL_SIZE_MIN, SettingsManager.PEDAL_SIZE_MAX).let { if (abs(it - 100) <= 2) 100 else it }
        now = if (part == DrivePart.GAS) now.copy(gasPercent = percent) else now.copy(brakePercent = percent)
    }

    private fun whole(value: Float, min: Int, max: Int) = if (value.isFinite()) value.roundToInt().coerceIn(min, max) else max

    private fun slide(part: DrivePart, way: Offset) {
        var x = way.x.coerceIn(content.left - rect.left, maxOf(content.right - rect.right, content.left - rect.left))
        var y = way.y.coerceIn(content.top - rect.top, maxOf(content.bottom - rect.bottom, content.top - rect.top))
        val others = wanted.filter { it != part }.mapNotNull(::rectOf)
        val here = rect.translate(Offset(x, y))
        val sx = snap(listOf(here.left, here.center.x, here.right), others.flatMap { listOf(it.left, it.center.x, it.right) } + content.center.x)
        val sy = snap(listOf(here.top, here.center.y, here.bottom), others.flatMap { listOf(it.top, it.center.y, it.bottom) })
        lineX = sx?.second
        lineY = sy?.second
        x += sx?.first ?: 0f
        y += sy?.first ?: 0f
        shift = Offset(x, y)
        taken = !fits(part, place(rect.translate(shift)))
    }

    /** The smallest step that puts one of [mine] on one of [lines], with that line. */
    private fun snap(mine: List<Float>, lines: List<Float>): Pair<Float, Float>? =
        mine.flatMap { m -> lines.map { it - m to it } }.minByOrNull { abs(it.first) }?.takeIf { abs(it.first) < u * 1.2f }

    /** The place of a key that is switched off is given up when something is put on it. */
    private fun with(part: DrivePart, place: Place): Map<DrivePart, Place> =
        now.places.filter { (other, at) -> other in wanted || !at.hits(place) } + (part to place)

    /** The areas for the status chip, the lamps and the settings gear that the part in hand reaches into. */
    fun keptUnder(r: Rect): List<Rect> = keptFree(content.width / u).filter { it.hits(place(r)) }.map(::rect)

    /** False only for a layout that stands wrong already. */
    internal fun canStay(part: DrivePart) = now.places[part]?.let { fits(part, it) } == true

    private fun fits(part: DrivePart, place: Place): Boolean {
        val edge = 0.002f
        if (place.x < -edge || place.y < -edge || place.right > 1f + edge || place.bottom > 1f + edge) return false
        val others = wanted.filter { it != part }.mapNotNull { now.places[it] }
        return (others + keptFree(content.width / u)).none { it.hits(place) }
    }

    /** The lower left corner stays where it is. A size that would touch another part is not taken. */
    private fun resize(part: DrivePart, way: Offset) {
        val w = rect.width
        val h = rect.height
        val both = (way.x - way.y) / 2f
        val (nw, nh) = when (part) {
            DrivePart.STEER, DrivePart.START -> maxOf(minOf(w, h) + both, least(part, h)).let { it to it }
            DrivePart.BRAKE, DrivePart.GAS -> w to maxOf(h - way.y, least(part, h))
            DrivePart.GAUGES, DrivePart.SHIFTER -> {
                val k = maxOf(1f + (way.x / w - way.y / h) / 2f, least(part, h) / h)
                w * k to h * k
            }
            else -> maxOf(w + way.x, least(part, h) * if (part == DrivePart.KEYS) 3.4f else 1f) to maxOf(h - way.y, least(part, h))
        }
        val next = place(Rect(rect.left, rect.bottom - nh, rect.left + nw, rect.bottom))
        if (fits(part, next)) now = now.copy(places = with(part, next))
    }

    /** The smallest height a thumb or an eye can use; a part that is smaller already may stay so. */
    private fun least(part: DrivePart, height: Float) = minOf(
        height,
        u * when (part) {
            DrivePart.STEER -> 34f
            DrivePart.GAUGES -> 30f
            DrivePart.KEYS -> 14f
            DrivePart.SHIFTER -> 24f
            DrivePart.START -> 13f
            DrivePart.BRAKE, DrivePart.GAS -> 32f
            DrivePart.SLOT_1, DrivePart.SLOT_2, DrivePart.SLOT_3 -> 11f
        },
    )
}
