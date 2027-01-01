package com.beamng.remotecontrol.ui.drive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.LapInfo
import com.beamng.remotecontrol.protocol.LapNews
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.asSp
import kotlin.math.abs
import kotlin.math.roundToInt

/** 84680 = "1:24.68". With one decimal nothing is rounded up: a running clock must not be ahead of itself. */
internal fun lapTime(ms: Int, decimals: Int = 2): String {
    val units = if (decimals == 1) ms / 100 else (ms + 5) / 10
    val perSecond = if (decimals == 1) 10 else 100
    val seconds = units / perSecond
    val rest = (units % perSecond).toString().padStart(decimals, '0')
    val minutes = seconds / 60
    val tail = "${(seconds % 60).toString().padStart(2, '0')}.$rest"
    return if (minutes < 60) "$minutes:$tail" else "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}:$tail"
}

/** -420 = "−0.42", with a real minus sign; from a minute on "+1:02.34". */
internal fun lapDifference(ms: Int): String {
    val off = (abs(ms) + 5) / 10
    val text = if (off < 6000) "${off / 100}.${(off % 100).toString().padStart(2, '0')}" else lapTime(off * 10)
    return if (off == 0) text else if (ms < 0) "−$text" else "+$text"
}

private fun ahead() = if (Graphite.colorBlind) Color(0xFF1766B4) else Color(0xFF14844A)
private fun behind() = if (Graphite.colorBlind) Color(0xFF7A5200) else Color(0xFFB3261C)

/** About how wide [text] is in ems, rather too much. By its kind of letters only, so that a running clock does not breathe. */
private fun ems(text: String): Float = text.sumOf { c ->
    when {
        c in ":. !" -> 0.32
        c.code > 0x2E80 -> 1.05
        else -> 0.62
    }
}.toFloat()

/** What is said about the race at this moment. */
private class LapWords(
    val label: String?, val time: String, val diffMs: Int? = null, val best: String? = null, val record: Boolean = false,
)

@Composable
private fun LapInfo.words(news: LapNews?): LapWords {
    val best = bestMs?.takeIf { laps != 1 }?.let { lapTime(it) }
    return when {
        finished -> LapWords(stringResource(R.string.lap_finished), lapTime(totalMs), best = best)
        news != null -> LapWords(
            stringResource(R.string.lap_number, "${news.lap}"), lapTime(news.timeMs), news.diffMs, best.takeIf { news.diffMs != null }, news.record,
        )
        else -> LapWords(
            if (laps == 1) null else stringResource(R.string.lap_number, if (laps == 0) "$lap" else "$lap/$laps"), lapTime(timeMs, 1), diffMs, best,
        )
    }
}

@Composable
private fun Number(text: String, size: Dp, color: Color, modifier: Modifier = Modifier) = Text(
    text, modifier, color, fontSize = size.asSp(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
)

@Composable
private fun Difference(ms: Int, size: Dp) = Number(
    lapDifference(ms), size, Color.White,
    Modifier.background(if (ms <= 0) ahead() else behind(), RoundedCornerShape(size * 0.28f)).padding(horizontal = size * 0.44f, vertical = size * 0.06f),
)

/** The running lap, above the gauges. A tap opens the list of laps, or closes it. */
@Composable
internal fun LapStrip(telemetry: TelemetryUiState, open: Boolean, cabin: Boolean, u: Dp, modifier: Modifier, onTap: () -> Unit) {
    val laps = telemetry.laps ?: return
    val words = laps.words(telemetry.lapNews)
    val dark = cabin || words.record
    val ink = if (dark) Color.White else Graphite.Text
    val soft = if (words.record) Color(0xFFDFF5E7) else if (dark) Color(0xFFC4CADA) else Graphite.Soft
    BoxWithConstraints(
        modifier.clip(RoundedCornerShape(u * 1.9f)).background(if (words.record) ahead() else if (cabin) Color(0xFF2C2F3A) else keyGround())
            .clickable(role = Role.Button, onClickLabel = stringResource(if (open) R.string.nav_close_road else R.string.lap_open), onClick = onTap),
        contentAlignment = Alignment.CenterStart,
    ) {
        val record = stringResource(R.string.lap_record)
        val bestLabel = stringResource(R.string.lap_best)
        val label = words.label?.let { minOf(ems(it) * 4, 17f) + 2.4f } ?: 0f
        val difference = words.diffMs?.let { ems(lapDifference(it)) * 5 + 7 } ?: 0f
        val needed = 8.4f + label + ems(words.time) * 7 + difference + if (words.record) minOf(ems(record) * 4, 30f) else 0f
        val withBest = needed + (words.best?.let { ems(it) * 4.3f + minOf(ems(bestLabel) * 3.7f, 16f) + 1.4f } ?: 0f)
        // Narrow screens and hour-long races: first the best lap goes, then everything gets smaller.
        val showsBest = words.best != null && !words.record && maxWidth >= u * withBest * 0.85f
        @Suppress("NAME_SHADOWING")
        val u = minOf(u, maxWidth / if (showsBest) withBest else needed)
        Row(Modifier.padding(horizontal = u * 3.2f), verticalAlignment = Alignment.CenterVertically) {
            if (words.label != null) {
                FitText(words.label, u * 4, soft, Modifier.widthIn(max = u * 17), maxLines = 1, weight = FontWeight.SemiBold)
                Spacer(Modifier.width(u * 2.4f))
            }
            Number(words.time, u * 7, ink)
            if (words.diffMs != null && !words.record) {
                Spacer(Modifier.width(u * 2.6f))
                Difference(words.diffMs, u * 5)
            }
            Spacer(Modifier.width(u * 2))
            if (words.record) {
                FitText(record, u * 4, soft, Modifier.weight(1f), maxLines = 1, align = TextAlign.End)
                Spacer(Modifier.width(u * 1.6f))
                Number(lapDifference(words.diffMs ?: 0), u * 5, ink)
            } else if (showsBest) {
                FitText(bestLabel, u * 3.7f, soft, Modifier.weight(1f), maxLines = 1, weight = FontWeight.SemiBold, align = TextAlign.End)
                Spacer(Modifier.width(u * 1.4f))
                Number(words.best.orEmpty(), u * 4.3f, ink)
            }
        }
    }
}

/** The same in the middle of a round dial, in the place of its count of turns. */
@Composable
internal fun LapLines(telemetry: TelemetryUiState, u: Dp, modifier: Modifier) {
    val laps = telemetry.laps ?: return
    val words = laps.words(telemetry.lapNews)
    Column(modifier, Arrangement.spacedBy(u * 0.3f), Alignment.CenterHorizontally) {
        // The time keeps its place when there is nothing to compare with yet.
        Box(Modifier.height(u * 6.4f), contentAlignment = Alignment.Center) {
            if (words.diffMs != null) Difference(words.diffMs, u * 4)
            else if (words.label != null) FitText(words.label, u * 3.8f, Graphite.Muted, Modifier.widthIn(max = u * 30), maxLines = 1)
        }
        Number(words.time, u * 5.8f, if (words.record) Graphite.Green else Graphite.Text)
    }
}

/** All laps in the place of the gauges, with speed and gear beside them. */
@Composable
internal fun LapList(telemetry: TelemetryUiState, metric: Boolean, u: Dp, modifier: Modifier) {
    val laps = telemetry.laps ?: return
    BoxWithConstraints(modifier.clip(RoundedCornerShape(u * 1.9f)).background(Graphite.Inset)) {
        val best = stringResource(R.string.lap_best)
        val times = laps.times.map { ems(lapTime(it)) } + ems(lapTime(laps.timeMs, 1))
        val notes = laps.times.map { ems(lapDifference(it - (laps.bestMs ?: it))) } + ems(lapDifference(laps.diffMs ?: 0)) + minOf(ems(best), 4f)
        @Suppress("NAME_SHADOWING")
        val u = minOf(u, maxWidth / maxOf(92f, 54f + times.max() * 5.3f + notes.max() * 4.4f), maxHeight / 50)
        Row(Modifier.fillMaxSize().padding(u * 2.5f), horizontalArrangement = Arrangement.spacedBy(u * 2)) {
            Column(Modifier.width(u * 24).fillMaxHeight().padding(start = u * 1.4f)) {
                val speed = (telemetry.speedMs * if (metric) 3.6f else 2.23694f).let { if (it.isFinite()) abs(it).coerceAtMost(999f).roundToInt() else 0 }
                FitText(stringResource(R.string.lap_speed), u * 3.7f, Graphite.Muted, Modifier.fillMaxWidth(), maxLines = 1, weight = FontWeight.SemiBold)
                Number("$speed", u * 13, Graphite.Text)
                Number(stringResource(if (metric) R.string.unit_kmh else R.string.unit_mph), u * 3.7f, Graphite.Muted)
                Spacer(Modifier.weight(1f))
                Number(telemetry.gear, u * 13, Graphite.Orange)
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                val scroll = rememberScrollState()
                // The newest lap is the one to see; the older ones are a swipe away.
                LaunchedEffect(laps.done, laps.finished, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), Arrangement.spacedBy(u * 1.3f)) {
                    laps.times.forEachIndexed { i, time ->
                        val lap = laps.first + i
                        LapRow(
                            lap, lapTime(time), if (lap == laps.bestLap) best else laps.bestMs?.let { lapDifference(time - it) },
                            if (lap == laps.bestLap) Graphite.Amber else Graphite.Red, false, u,
                        )
                    }
                    if (!laps.finished) {
                        LapRow(laps.lap, lapTime(laps.timeMs, 1), laps.diffMs?.let(::lapDifference), if ((laps.diffMs ?: 0) <= 0) Graphite.Green else Graphite.Red, true, u)
                    }
                }
                Row(Modifier.fillMaxWidth().height(u * 9).padding(horizontal = u * 2.8f), verticalAlignment = Alignment.CenterVertically) {
                    FitText(stringResource(R.string.lap_total), u * 3.7f, Graphite.Muted, Modifier.weight(1f), maxLines = 1, weight = FontWeight.SemiBold)
                    Number(lapTime(laps.totalMs, if (laps.finished) 2 else 1), u * 5, Graphite.Text)
                }
            }
        }
    }
}

@Composable
private fun LapRow(lap: Int, time: String, note: String?, noteColor: Color, now: Boolean, u: Dp) = Row(
    Modifier.fillMaxWidth().height(u * 10.5f).clip(RoundedCornerShape(u * 1.4f)).background(if (now) Graphite.Track else Graphite.Row).padding(horizontal = u * 2.8f),
    Arrangement.spacedBy(u * 1.6f), Alignment.CenterVertically,
) {
    FitText(stringResource(R.string.lap_number, "$lap"), u * 3.9f, Graphite.Muted, Modifier.width(u * 14), maxLines = 1, weight = FontWeight.SemiBold)
    Number(time, u * 5.3f, Graphite.Text)
    if (note != null) FitText(note, u * 4.4f, noteColor, Modifier.weight(1f), maxLines = 1, align = TextAlign.End)
}
