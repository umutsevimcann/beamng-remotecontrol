package com.beamng.remotecontrol.protocol

/** Where on the car, seen from the driver's seat. */
enum class CarPlace { FRONT_LEFT, FRONT_RIGHT, LEFT, RIGHT, REAR_LEFT, REAR_RIGHT, FRONT, REAR }

/**
 * What can be broken, the worst first: the order of the list on the damage screen. [word] is the
 * mod's name for it (lua/vehicle/extensions/remotecontrolpro/damage.lua); wheels and body have
 * fields of their own in the message.
 */
enum class DamageKind(val word: String?, val heavy: Boolean) {
    WHEEL_OFF(null, true),
    TIRE(null, true),
    ENGINE("engine", true),
    ENGINE_LOCKED("locked", true),
    ENGINE_WATER("water", true),
    ENGINE_MELTED("melted", true),
    GEARBOX("gearbox", true),
    CLUTCH("clutch", true),
    DRIVETRAIN("drivetrain", true),
    RADIATOR("radiator", true),
    OIL_PAN("oilpan", true),
    TANK("tank", true),
    BATTERY("battery", true),
    AIR("air", true),
    BRAKE(null, true),
    BODY_HEAVY(null, true),
    HOT("hot", false),
    OIL_LOW("oillow", false),
    BRAKE_HOT(null, false),
    GASKET("gasket", false),
    BEARINGS("bearings", false),
    RINGS("rings", false),
    WEAK("weak", false),
    TURBO("turbo", false),
    OIL_COOLER("oilcooler", false),
    EXHAUST("exhaust", false),
    BODY(null, false),
}

/** One line of the list. [place] when it is a single known spot, [count] when several of a kind share the line. */
data class DamageRow(val kind: DamageKind, val count: Int = 1, val place: CarPlace? = null)

/** A wheel's state, its place on the car known only for the usual four. */
data class WheelDamage(val place: CarPlace?, val flags: Int) {
    val heavy: Boolean get() = flags and (TIRE or OFF or BRAKE) != 0
    val any: Boolean get() = flags != 0

    companion object {
        const val TIRE = 1
        const val OFF = 2
        const val BRAKE = 4
        const val BRAKE_HOT = 8
    }
}

/**
 * "RCPD|<body>|<wheels>|<faults>" (mod 2.7): what is broken on the car. Its header in main.lua
 * describes the format. [body] holds front left, front right, left, right, rear left, rear right, 0..9.
 */
class DamageReport(val body: List<Int>, val wheels: List<WheelDamage>, faults: Set<DamageKind>) {

    /** Empty while the car is whole. */
    val rows: List<DamageRow> = buildList {
        fun wheels(kind: DamageKind, flag: Int) {
            val hit = wheels.filter { it.flags and flag != 0 }
            if (hit.isNotEmpty()) add(DamageRow(kind, hit.size, hit.singleOrNull()?.place))
        }
        fun body(kind: DamageKind, hit: (Int) -> Boolean) {
            val zones = ZONES.filterIndexed { i, _ -> hit(body[i]) }.toSet()
            if (zones.isNotEmpty()) add(DamageRow(kind, 1, together(zones)))
        }
        wheels(DamageKind.WHEEL_OFF, WheelDamage.OFF)
        wheels(DamageKind.TIRE, WheelDamage.TIRE)
        wheels(DamageKind.BRAKE, WheelDamage.BRAKE)
        wheels(DamageKind.BRAKE_HOT, WheelDamage.BRAKE_HOT)
        body(DamageKind.BODY_HEAVY) { it >= HEAVY }
        body(DamageKind.BODY) { it in 1 until HEAVY }
        for (fault in faults) add(DamageRow(fault))
    }.sortedBy { it.kind }

    companion object {
        /** From here on the game's own damage app paints a zone red. */
        const val HEAVY = 5
        private const val MAX_WHEELS = 12

        val ZONES = listOf(
            CarPlace.FRONT_LEFT, CarPlace.FRONT_RIGHT, CarPlace.LEFT, CarPlace.RIGHT, CarPlace.REAR_LEFT, CarPlace.REAR_RIGHT,
        )
        private val WORDS = DamageKind.entries.filter { it.word != null }.associateBy { it.word }
        private val WHEELS = mapOf(
            "FL" to CarPlace.FRONT_LEFT, "FR" to CarPlace.FRONT_RIGHT, "RL" to CarPlace.REAR_LEFT, "RR" to CarPlace.REAR_RIGHT,
        )

        /** One name for neighbouring zones; null when they have none in common. */
        private fun together(zones: Set<CarPlace>): CarPlace? = when {
            zones.size == 1 -> zones.first()
            zones == setOf(CarPlace.FRONT_LEFT, CarPlace.FRONT_RIGHT) -> CarPlace.FRONT
            zones == setOf(CarPlace.REAR_LEFT, CarPlace.REAR_RIGHT) -> CarPlace.REAR
            zones.all { it == CarPlace.FRONT_LEFT || it == CarPlace.LEFT || it == CarPlace.REAR_LEFT } -> CarPlace.LEFT
            zones.all { it == CarPlace.FRONT_RIGHT || it == CarPlace.RIGHT || it == CarPlace.REAR_RIGHT } -> CarPlace.RIGHT
            else -> null
        }

        /** Null for anything malformed. Words of a newer mod are left out. */
        fun parse(message: String): DamageReport? {
            val f = message.trim().split('|')
            if (f.size != 4 || f[0] != "RCPD") return null
            if (f[1].length != ZONES.size || f[1].any { it !in '0'..'9' }) return null
            val wheels = if (f[2].isEmpty()) emptyList() else f[2].split(',').map { w ->
                val flags = w.lastOrNull()?.takeIf { it in '0'..'9' || it in 'a'..'f' }?.digitToInt(16) ?: return null
                WheelDamage(WHEELS[w.dropLast(1)], flags)
            }
            if (wheels.size > MAX_WHEELS) return null
            return DamageReport(f[1].map { it - '0' }, wheels, f[3].split(',').mapNotNull { WORDS[it] }.toSet())
        }
    }
}
