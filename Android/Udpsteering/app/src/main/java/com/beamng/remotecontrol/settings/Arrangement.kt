package com.beamng.remotecontrol.settings

import kotlin.math.roundToInt

/** Every key the mod adds that can be moved. [id] is what gets persisted. */
enum class DriveKey(val id: String) {
    HEADLIGHTS("headlights"), FOG("fog"), SIGNAL_LEFT("signal_left"), HAZARD("hazard"), SIGNAL_RIGHT("signal_right"), RECOVER("recover"),
    ESC("esc"), FOUR_WD("4wd"), LOW_RANGE("low_range"), DIFF_LOCK("diff_lock"), NITROUS("nitrous"), DOORS("doors"),
    MENU(SettingsManager.GAME_KEY_MENU), CAMERA(SettingsManager.GAME_KEY_CAMERA), GEARBOX(SettingsManager.GAME_KEY_GEARBOX),
    RESET(SettingsManager.GAME_KEY_RESET), PAUSE(SettingsManager.GAME_KEY_PAUSE), SLOW_MO(SettingsManager.GAME_KEY_SLOW_MO),
    CRUISE(SettingsManager.GAME_KEY_CRUISE), MAP(SettingsManager.GAME_KEY_MAP), WALK(SettingsManager.GAME_KEY_WALK),
    INTERACT(SettingsManager.GAME_KEY_INTERACT),
    HORN("horn"), HANDBRAKE("handbrake"), CLUTCH("clutch");

    companion object {
        fun fromId(id: String): DriveKey? = entries.firstOrNull { it.id == id }
        val LIGHTS = listOf(HEADLIGHTS, FOG, SIGNAL_LEFT, HAZARD, SIGNAL_RIGHT, RECOVER)
        val VEHICLE = listOf(ESC, FOUR_WD, LOW_RANGE, DIFF_LOCK, NITROUS, DOORS)
        val WHEEL = listOf(HORN, HANDBRAKE, CLUTCH)
    }
}

/** The places a key can stand in: [PAGES] pages of [PER_PAGE], then the [WHEEL] places at the wheel. A place may be empty. */
object KeySlots {
    const val PAGES = 4
    const val PER_PAGE = 6
    const val WHEEL = 3
    const val WHEEL_START = PAGES * PER_PAGE
    const val SIZE = WHEEL_START + WHEEL

    fun default(gameOrder: List<String>): List<DriveKey?> {
        val game = gameOrder.mapNotNull(DriveKey::fromId)
        val half = (game.size + 1) / 2
        fun page(keys: List<DriveKey>) = List(PER_PAGE) { keys.getOrNull(it) }
        return page(DriveKey.LIGHTS) + page(DriveKey.VEHICLE) + page(game.take(half)) + page(game.drop(half)) + DriveKey.WHEEL
    }

    /** Null = never arranged. A key the text does not know goes to the first empty place, one it names twice stays once. */
    fun parse(text: String?): List<DriveKey?>? {
        if (text.isNullOrBlank()) return null
        val seen = HashSet<DriveKey>()
        val words = text.split(',')
        val slots = MutableList(SIZE) { i -> words.getOrNull(i)?.let { DriveKey.fromId(it.trim()) }?.takeIf(seen::add) }
        if (seen.isEmpty()) return null
        for (key in DriveKey.entries) if (key !in seen) slots[slots.indexOf(null)] = key
        return slots
    }

    fun write(slots: List<DriveKey?>): String = slots.joinToString(",") { it?.id.orEmpty() }

    fun swap(slots: List<DriveKey?>, a: Int, b: Int): List<DriveKey?> =
        slots.toMutableList().apply { this[a] = slots[b]; this[b] = slots[a] }
}

/** What stands on the drive screen as one piece. */
enum class DrivePart(val id: String) {
    STEER("steer"), GAUGES("gauges"), KEYS("keys"), SHIFTER("shifter"), START("start"), BRAKE("brake"), GAS("gas"),
    SLOT_1("slot1"), SLOT_2("slot2"), SLOT_3("slot3");

    companion object {
        val SLOTS = listOf(SLOT_1, SLOT_2, SLOT_3)
    }
}

/** Where a part stands, in shares of the screen's width and height, so it fits any other screen too. */
data class Place(val x: Float, val y: Float, val w: Float, val h: Float) {
    val right get() = x + w
    val bottom get() = y + h

    /** Parts that only just touch do not count: [slackX] and [slackY] are how deep they may reach. */
    fun hits(other: Place, slackX: Float = SLACK, slackY: Float = SLACK) =
        minOf(right, other.right) - maxOf(x, other.x) > slackX && minOf(bottom, other.bottom) - maxOf(y, other.y) > slackY

    private companion object {
        const val SLACK = 0.008f
    }
}

/** The places of a screen arranged freely. */
object FreeLayout {
    private const val STEPS = 10000f
    private const val SMALLEST = 0.03f

    /** On a 20:9 phone. Used for a part that has no place yet, such as a key switched on later. */
    private val USUAL = mapOf(
        DrivePart.STEER to Place(0.037f, 0.16f, 0.256f, 0.59f), DrivePart.GAUGES to Place(0.32f, 0.15f, 0.452f, 0.6f),
        DrivePart.KEYS to Place(0.33f, 0.778f, 0.435f, 0.182f), DrivePart.SHIFTER to Place(0.778f, 0.115f, 0.094f, 0.36f),
        DrivePart.START to Place(0.907f, 0.105f, 0.07f, 0.156f), DrivePart.BRAKE to Place(0.778f, 0.56f, 0.108f, 0.42f),
        DrivePart.GAS to Place(0.9f, 0.29f, 0.086f, 0.69f), DrivePart.SLOT_1 to Place(0.0137f, 0.783f, 0.099f, 0.12f),
        DrivePart.SLOT_2 to Place(0.116f, 0.783f, 0.099f, 0.12f), DrivePart.SLOT_3 to Place(0.218f, 0.783f, 0.099f, 0.12f),
    )

    fun parse(text: String?): Map<DrivePart, Place> {
        if (text.isNullOrBlank()) return emptyMap()
        val places = LinkedHashMap<DrivePart, Place>()
        for (word in text.split(',')) {
            val bits = word.trim().split(':')
            val part = DrivePart.entries.firstOrNull { it.id == bits[0] } ?: continue
            val n = bits.drop(1).mapNotNull { it.toIntOrNull() }.map { it / STEPS }
            if (n.size != 4) continue
            val place = Place(n[0], n[1], n[2], n[3])
            val fits = n.all { it in 0f..1f } && place.w >= SMALLEST && place.h >= SMALLEST && place.right <= 1.001f && place.bottom <= 1.001f
            if (fits && places.values.none { it.hits(place, 0.03f, 0.03f) }) places[part] = place
        }
        return places
    }

    fun write(places: Map<DrivePart, Place>): String = places.entries.joinToString(",") { (part, p) ->
        (listOf(part.id) + listOf(p.x, p.y, p.w, p.h).map { (it.coerceIn(0f, 1f) * STEPS).roundToInt() }).joinToString(":")
    }

    /**
     * [saved] for the parts in [wanted]. One without a place gets its usual one or, where that is
     * taken, the free spot nearest to it, smaller if need be.
     */
    fun fill(saved: Map<DrivePart, Place>, wanted: List<DrivePart>, blocked: List<Place> = emptyList()): Map<DrivePart, Place> {
        val places = LinkedHashMap<DrivePart, Place>()
        for (part in wanted) saved[part]?.let { places[part] = it }
        for (part in wanted) if (part !in places) places[part] = spot(USUAL.getValue(part), places.values + blocked)
        return places
    }

    private fun spot(usual: Place, taken: List<Place>): Place {
        for (size in listOf(1f, 0.8f, 0.6f)) {
            val w = usual.w * size
            val h = usual.h * size
            var best: Place? = null
            var bestWay = Float.MAX_VALUE
            for (row in 0..40) for (column in 0..80) {
                val place = if (row == 0 && column == 0) usual.copy(w = w, h = h) else Place(column / 80f * (1f - w), row / 40f * (1f - h), w, h)
                val way = (place.x - usual.x) * (place.x - usual.x) * 4f + (place.y - usual.y) * (place.y - usual.y)
                if (way < bestWay && taken.none { it.hits(place) }) {
                    best = place
                    bestWay = way
                }
            }
            if (best != null) return best
        }
        return usual
    }
}

/**
 * Where everything on the drive screen stands. [free] = the parts stand in [places] (empty: not
 * arranged yet for this way of steering, the fixed layout shows); else the fixed layout, with
 * its few choices. [slots] null = the keys were never moved and follow [gameOrder].
 */
data class DriveArrangement(
    val slots: List<DriveKey?>? = null,
    val gameOrder: List<String> = SettingsManager.DEFAULT_GAME_KEY_ORDER,
    val mirrored: Boolean = false,
    /** The shifter stands above the gas, and what stood there above the brake. */
    val swapped: Boolean = false,
    val wheelPercent: Int = SettingsManager.WHEEL_SIZE_MAX,
    val brakePercent: Int = 100,
    val gasPercent: Int = 100,
    val free: Boolean = false,
    val places: Map<DrivePart, Place> = emptyMap(),
) {
    val shownSlots: List<DriveKey?> get() = slots ?: KeySlots.default(gameOrder)
}
