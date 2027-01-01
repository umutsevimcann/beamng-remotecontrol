package com.beamng.remotecontrol.protocol

/** The race or time trial the car is in (mod 2.10+). Times in milliseconds. */
data class LapInfo(
    val finished: Boolean,
    /** The lap being driven; [finished]: the last one. */
    val lap: Int,
    /** 0 = no end (hotlapping), 1 = from one point to another. */
    val laps: Int,
    val timeMs: Int,
    /** Against the best lap, as of the last checkpoint; negative = ahead. */
    val diffMs: Int?,
    val totalMs: Int,
    val bestMs: Int?,
    /** 0 = no best lap yet. */
    val bestLap: Int,
    /** Number of the first lap in [times]: a long race lists only its last laps. */
    val first: Int,
    val times: List<Int>,
) {
    /** How many laps are done. */
    val done: Int get() = if (times.isEmpty()) 0 else first + times.size - 1

    /** What the mod said; null [laps] = there is no race. */
    class Message(val laps: LapInfo?)

    companion object {
        private const val MAX_MS = 24 * 3600 * 1000
        private const val MAX_LAP = 100_000
        private const val MAX_LISTED = 40

        /** "RCPT|..", described in the mod's main.lua. Null for anything malformed. */
        fun parse(message: String): Message? {
            val f = message.trim().split('|')
            if (f[0] != "RCPT") return null
            if (f.size == 2 && f[1] == "off") return Message(null)
            if (f.size != 11 || f[1] != "r" && f[1] != "f") return null
            fun time(text: String) = text.toIntOrNull()?.takeIf { it in 0..MAX_MS }
            fun count(text: String, from: Int) = text.toIntOrNull()?.takeIf { it in from..MAX_LAP }
            val times = if (f[10].isEmpty()) emptyList() else f[10].split(',').map { time(it) ?: return null }
            if (times.size > MAX_LISTED) return null
            return Message(
                LapInfo(
                    finished = f[1] == "f", lap = count(f[2], 0) ?: return null, laps = count(f[3], 0) ?: return null,
                    timeMs = time(f[4]) ?: return null,
                    diffMs = if (f[5].isEmpty()) null else f[5].toIntOrNull()?.takeIf { it in -MAX_MS..MAX_MS } ?: return null,
                    totalMs = time(f[6]) ?: return null,
                    bestMs = if (f[7].isEmpty()) null else time(f[7]) ?: return null,
                    bestLap = count(f[8], 0) ?: return null, first = count(f[9], 1) ?: return null, times = times,
                ),
            )
        }
    }
}

/** A lap that was just finished. [diffMs]: against the best one before it, null for the first lap. */
data class LapNews(val lap: Int, val timeMs: Int, val diffMs: Int?, val record: Boolean)

/** Notices that a lap is done. */
class LapWatch {
    private var last: LapInfo? = null
    private var news: LapNews? = null
    private var newsAt = 0L

    /** True right after an [update] that brought a new best lap. */
    var isRecord = false
        private set

    /** The news for the next [NEWS_MS], or null. */
    fun update(now: LapInfo?, nowMs: Long): LapNews? {
        val before = last
        last = now
        isRecord = false
        // Joined in the middle of a race: its laps are no news.
        if (now == null || before == null || now.done < before.done) {
            news = null
            return null
        }
        if (now.done > before.done) {
            val diff = before.bestMs?.let { now.times.last() - it }
            isRecord = diff != null && now.bestLap == now.done
            news = LapNews(now.done, now.times.last(), diff, isRecord)
            newsAt = nowMs
        }
        if (nowMs - newsAt >= NEWS_MS) news = null
        return news
    }

    companion object {
        const val NEWS_MS = 4000L
    }
}
