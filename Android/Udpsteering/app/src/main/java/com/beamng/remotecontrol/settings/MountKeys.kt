package com.beamng.remotecontrol.settings

/** A key for the screen of a phone that is fixed to a wheel, in the order the settings offer them. [id] is what gets persisted. */
enum class MountKey(val id: String, /** Null = one of the shift keys. */ val drive: DriveKey? = null) {
    HORN(DriveKey.HORN), HANDBRAKE(DriveKey.HANDBRAKE), SHIFT_UP("shift_up"), SHIFT_DOWN("shift_down"),
    HEADLIGHTS(DriveKey.HEADLIGHTS), FOG(DriveKey.FOG), SIGNAL_LEFT(DriveKey.SIGNAL_LEFT), SIGNAL_RIGHT(DriveKey.SIGNAL_RIGHT),
    HAZARD(DriveKey.HAZARD), CAMERA(DriveKey.CAMERA), RECOVER(DriveKey.RECOVER),
    RESET(DriveKey.RESET), CLUTCH(DriveKey.CLUTCH), GEARBOX(DriveKey.GEARBOX), ESC(DriveKey.ESC), FOUR_WD(DriveKey.FOUR_WD),
    LOW_RANGE(DriveKey.LOW_RANGE), DIFF_LOCK(DriveKey.DIFF_LOCK), NITROUS(DriveKey.NITROUS), DOORS(DriveKey.DOORS),
    CRUISE(DriveKey.CRUISE), SLOW_MO(DriveKey.SLOW_MO), PAUSE(DriveKey.PAUSE), MENU(DriveKey.MENU), MAP(DriveKey.MAP),
    WALK(DriveKey.WALK), INTERACT(DriveKey.INTERACT);

    constructor(drive: DriveKey) : this(drive.id, drive)
}

/** The places of that screen: top, middle and bottom left of the dial, then the same on the right. */
object MountKeys {
    const val PLACES = 6
    const val LEFT_MIDDLE = 1
    const val RIGHT_MIDDLE = 4

    val DEFAULT: List<MountKey?> = listOf(MountKey.HORN, null, MountKey.HANDBRAKE, MountKey.SHIFT_UP, null, MountKey.SHIFT_DOWN)

    /** Null = never chosen. A word it does not know leaves its place empty, a key named twice stays once. */
    fun parse(text: String?): List<MountKey?>? {
        val words = text?.split(',') ?: return null
        if (words.size != PLACES) return null
        val seen = HashSet<MountKey>()
        return words.map { word -> MountKey.entries.firstOrNull { it.id == word.trim() }?.takeIf(seen::add) }
    }

    fun write(keys: List<MountKey?>): String = keys.joinToString(",") { it?.id.orEmpty() }

    /** [key] comes to [place]; standing somewhere else already, it trades places with what was here. */
    fun put(keys: List<MountKey?>, place: Int, key: MountKey?): List<MountKey?> {
        val from = if (key == null) -1 else keys.indexOf(key)
        return keys.mapIndexed { i, old -> if (i == place) key else if (i == from) keys[place] else old }
    }
}
