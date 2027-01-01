package com.beamng.remotecontrol.protocol

/** What the heat does to a brake, as the mod reads it from the game's own grip curve. */
enum class BrakeState(val letter: String) {
    /** A racing brake that does not hold well yet. */
    COLD("c"),
    NORMAL("n"), WARM("w"), HOT("h"),
    /** Holds badly. */
    TOO_HOT("x"),
    /** Gone: this wheel does not brake any more. */
    MELTED("m"),
    /** The wheel has no brake. */
    NONE("-"),
}

/** The brake of one wheel (mod 2.10+), in the order of the wheels in [CarPictureInfo]. */
data class BrakeHeat(val wheel: String, val state: BrakeState, val celsius: Int) {
    companion object {
        private const val MAX_WHEELS = 64

        /** "RCPK|<name>,<state>,<°C>;..". Null for anything malformed. */
        fun parse(message: String): List<BrakeHeat>? {
            val f = message.trim().split('|')
            if (f.size != 2 || f[0] != "RCPK") return null
            if (f[1].isEmpty()) return emptyList()
            val wheels = f[1].split(';')
            if (wheels.size > MAX_WHEELS) return null
            return wheels.map { wheel ->
                val p = wheel.split(',')
                if (p.size != 3 || p[0].length > 32) return null
                BrakeHeat(
                    p[0], BrakeState.entries.firstOrNull { it.letter == p[1] } ?: return null,
                    p[2].toIntOrNull()?.takeIf { it in -100..5000 } ?: return null,
                )
            }
        }
    }
}
