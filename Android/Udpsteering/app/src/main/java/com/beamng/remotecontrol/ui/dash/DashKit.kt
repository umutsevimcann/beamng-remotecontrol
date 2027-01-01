package com.beamng.remotecontrol.ui.dash

import android.content.res.Resources
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.ui.theme.Graphite
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/*
 * What the dashes share: sanitised values, the words, and a drawing field of 140 x 100
 * units that is fitted into whatever area a dash gets.
 */

private const val LOW_FUEL = 0.15f
private const val HOT_ENGINE_C = 110f
private const val BLINK_MS = 110L

internal const val FIELD_W = 140f
internal const val FIELD_H = 100f

/** Shown where the game has sent no value yet. */
internal const val NO_VALUE = "--"

// ==================== Values ====================

/**
 * What the dashes read, already sanitised: nothing here is NaN or out of range. Every
 * property is read from the telemetry on access, so a layer redraws only for the values
 * it draws.
 */
internal class Reading(
    private val state: DashState,
    private val shownRpm: State<Float>,
    private val shownSpeed: State<Float>,
    private val blink: State<Boolean>,
) {
    private val t = state.telemetry
    val metric = state.metricUnits
    val scale = state.rpmScale
    /** Eased towards the last packet's value, for needles and bars. */
    val rpm get() = shownRpm.value
    val needleSpeed get() = shownSpeed.value
    val blinkOn get() = blink.value
    val speed get() = state.safeSpeed()
    val connected get() = t.connected
    val gear: String get() = t.gear
    val fuel get() = t.fuel.within(0f, 1f)
    val temp get() = t.engTemp.within(-50f, 300f)
    val turbo get() = t.turbo.within(-1f, 9f)
    val hasTurbo get() = t.hasTurbo
    val throttle get() = t.throttleEcho.within(0f, 1f)
    val brake get() = t.brakeEcho.within(0f, 1f)
    /** Slip angle with its sign: positive = the car travels to the right of its nose. */
    val driftSigned: Float? get() = t.driftDeg?.takeIf { it.isFinite() }?.coerceIn(-180f, 180f)
    val drift: Float? get() = driftSigned?.let { abs(it) }
    val driftBest: Float? get() = t.driftMaxDeg?.takeIf { it.isFinite() }?.coerceIn(0f, 180f)
    /** The player's own car, once the mod has sent its picture. */
    val car get() = t.car
    val carLive get() = t.carLive
    val brakes get() = t.brakes
    val timerOn = state.perfTimerEnabled
    /** Seconds of the running 0-100 run, else of the last one. */
    val timerNow: Float? get() = seconds(t.timerLiveSec) ?: seconds(t.timerLastSec)
    val timerBest: Float? get() = seconds(t.timerBestSec)
    /** Seconds of the 0-100 run to show where there is room for one number. */
    val timer: Float? get() = if (timerOn) timerNow ?: timerBest else null
    val overRev get() = rpm >= scale.redline
    // Before the first packet fuel reads 0: that is "no data", not an empty tank.
    val lowFuel get() = connected && fuel < LOW_FUEL
    val hot get() = temp > HOT_ENGINE_C
    val rpmFraction get() = (rpm / scale.max).within(0f, 1f)
    val redFraction = (scale.redline / scale.max).within(0f, 1f)
    /** 0..1 across the temperature gauge, 50 °C to 130 °C. */
    val tempFraction get() = tempAt(temp)
    val hotFraction = tempAt(HOT_ENGINE_C)
    val lowFuelFraction = LOW_FUEL
    /** 0..1 up to 2 bar. */
    val turboFraction get() = (turbo / 2f).coerceIn(0f, 1f)
    val rpmText get() = "${(rpm / 10f).roundToInt() * 10}"
    val speedText get() = "${speed.roundToInt()}"
    val tempText get() = if (connected) "${temp.roundToInt()}°" else NO_VALUE
    /** 0° while the car goes straight, no value when the game sends no motion data. */
    val driftText get() = if (drift == null && driftBest == null && !t.hasMotion) NO_VALUE else "${(drift ?: 0f).roundToInt()}°"

    private fun seconds(value: Float?) = value?.takeIf { it.isFinite() }?.coerceIn(0f, 999f)
    private fun tempAt(celsius: Float) = ((celsius - 50f) / 80f).coerceIn(0f, 1f)
}

private fun Float.within(low: Float, high: Float) = if (isFinite()) coerceIn(low, high) else low.coerceAtLeast(0f)

private fun DashState.safeSpeed() = speed().within(0f, 999f)

/** The colour of a level: [normal], or blinking red while [alarm]. */
internal fun Reading.alarm(alarm: Boolean, normal: Color) = if (!alarm) normal else if (blinkOn) Graphite.Red else Graphite.Red.copy(alpha = 0.25f)

/** The thousands to print along a rev scale and where each sits on it, 0..1. */
internal inline fun RpmScale.eachThousand(mark: (thousand: Int, at: Float) -> Unit) {
    // A long scale prints every other number, or they collide.
    val step = if (max > 12000f) 2 else 1
    for (k in 0..(max / 1000f).toInt().coerceIn(0, 30) step step) mark(k, k * 1000f / max)
}

/** [value] with [places] decimals and the language's decimal sign, in the plain digits every other number here has. */
internal fun decimal(value: Float, places: Int, sign: Char): String {
    val factor = if (places == 1) 10 else 100
    val whole = (abs(value) * factor).roundToInt()
    val minus = if (value < 0f && whole > 0) "-" else ""
    return "$minus${whole / factor}$sign${"${whole % factor}".padStart(places, '0')}"
}

/** [text] with the digits of any script, and the Arabic decimal sign, as 0-9 and a point. */
internal fun plainDigits(text: String): String = buildString(text.length) {
    for (c in text) append(if (c == '\u066B') '.' else if (c.isDigit()) '0' + c.digitToInt() else c)
}

// ==================== Words ====================

/** The strings the dashes print, looked up once per language. */
internal class Words(private val resources: Resources, metric: Boolean, locale: Locale) {
    val unit: String = resources.getString(if (metric) R.string.speed_kmh else R.string.speed_mph)
    /** The unit as it is written after a number. */
    val unitSmall: String = resources.getString(if (metric) R.string.unit_kmh else R.string.unit_mph)
    val gear: String = resources.getString(R.string.drive_gear)
    val rpm: String = resources.getString(R.string.drive_rpm)
    val rpmX1000: String = resources.getString(R.string.drive_rpm_x1000)
    val fuel: String = resources.getString(R.string.drive_fuel)
    val temp: String = resources.getString(R.string.drive_temp)
    val boost: String = resources.getString(R.string.drive_boost)
    val drift: String = resources.getString(R.string.drive_drift)
    val timer: String = resources.getString(R.string.drive_timer_label)
    val ready: String = resources.getString(R.string.drive_timer_ready)
    val gas: String = resources.getString(R.string.drive_gas).uppercase(locale)
    val brake: String = resources.getString(R.string.drive_brake).uppercase(locale)
    /** The language formats numbers in digits of its own (Arabic). */
    private val ownDigits = DecimalFormatSymbols.getInstance(locale).zeroDigit != '0'
    private val sign = if (ownDigits) '.' else DecimalFormatSymbols.getInstance(locale).decimalSeparator

    // Speed, revs and the scales are printed in plain digits; one gauge must not mix two kinds.
    private fun format(id: Int, value: Any): String = plainDigits(resources.getString(id, value))

    /** The sign goes before the number in some languages. */
    fun percent(value: Int): String = format(R.string.percent_value, value)
    fun fuelText(v: Reading) = if (v.connected) percent((v.fuel * 100).roundToInt()) else NO_VALUE
    fun turboText(v: Reading) = decimal(v.turbo, 1, sign)
    fun oneDecimal(value: Float) = decimal(value, 1, sign)
    fun twoDecimals(value: Float) = decimal(value, 2, sign)
    fun seconds(value: Float): String = format(R.string.drive_timer_value, value)
    fun bestSeconds(value: Float): String = format(R.string.drive_timer_best_value, value)
    fun bestDrift(degrees: Float): String = format(R.string.drive_drift_best, degrees.roundToInt())
}

@Composable
private fun rememberWords(metric: Boolean): Words {
    val resources = LocalContext.current.resources
    val configuration = LocalConfiguration.current
    return remember(resources, configuration, metric) { Words(resources, metric, configuration.locales()) }
}

@Suppress("DEPRECATION") // getLocales() needs API 24
private fun android.content.res.Configuration.locales(): Locale = locale ?: Locale.ROOT

/** The one optional readout: the drift angle while sliding, else the 0-100 run, else boost. */
internal fun extraReadout(v: Reading, words: Words): Triple<String, String, Color>? {
    val drift = v.drift
    val timer = v.timer
    return when {
        drift != null -> Triple(words.drift, "${drift.roundToInt()}°", Graphite.Amber)
        timer != null -> Triple(words.timer, words.twoDecimals(timer), Graphite.Green)
        v.hasTurbo -> Triple(words.boost, words.turboText(v), Graphite.Amber)
        else -> null
    }
}

// ==================== Canvas ====================

/** The Paint a canvas writes with; made once per composition. */
internal class Ink {
    val paint = Paint().apply { isAntiAlias = true }
}

/** Text centred vertically on [y]; [x] is the left, centre or right edge according to [align]. */
internal fun DrawScope.write(
    ink: Ink, text: String, x: Float, y: Float, px: Float, color: Color, face: Typeface, align: Paint.Align = Paint.Align.CENTER,
) {
    val p = ink.paint
    p.typeface = face
    p.textSize = px
    p.color = color.toArgb()
    p.textAlign = align
    drawContext.canvas.nativeCanvas.drawText(text, x, y - (p.descent() + p.ascent()) / 2f, p)
}

internal fun polar(c: Offset, r: Float, degrees: Float): Offset {
    val a = Math.toRadians(degrees.toDouble())
    return Offset(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r)
}

/** The value of [target], eased. It is read outside the composition, so a packet redraws and does not recompose. */
@Composable
private fun rememberEased(threshold: Float, target: () -> Float): State<Float> {
    val latest by rememberUpdatedState(target)
    val shown = remember { Animatable(target()) }
    LaunchedEffect(shown) {
        snapshotFlow { latest() }.collectLatest {
            shown.animateTo(it, spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = threshold))
        }
    }
    return shown.asState()
}

@Composable
private fun rememberReading(state: DashState): Reading {
    val rpm = rememberEased(1f) { state.safeRpm() }
    val speed = rememberEased(0.1f) { state.safeSpeed() }
    val blink = produceState(true) {
        while (true) {
            delay(BLINK_MS)
            value = !value
        }
    }
    return remember(state, rpm, speed, blink) { Reading(state, rpm, speed, blink) }
}

/** One canvas over the whole area, for a dash that places itself (the cabin). */
@Composable
internal fun DashCanvas(state: DashState, modifier: Modifier, draw: DrawScope.(Reading, Words, Ink) -> Unit) {
    val v = rememberReading(state)
    val words = rememberWords(state.metricUnits)
    val ink = remember { Ink() }
    Canvas(modifier) { draw(v, words, ink) }
}

/** Draws on a [Board]; the board is the receiver, so shapes and text are written without a prefix. */
internal typealias Sketch = Board.(Reading, Words) -> Unit

/**
 * A dash on the 140 x 100 field: [face] is everything that stands still, kept as a
 * finished texture, and [live] is drawn over it at every change. [between] sits under
 * [live], for a part that moves as a layer of its own.
 */
@Composable
internal fun Instrument(
    state: DashState, modifier: Modifier, face: Sketch, live: Sketch, between: @Composable (Reading) -> Unit = {},
) {
    val v = rememberReading(state)
    val words = rememberWords(state.metricUnits)
    val type = rememberType()
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            onField(type) { face(v, words) }
        }
        between(v)
        Canvas(Modifier.fillMaxSize()) { onField(type) { live(v, words) } }
    }
}

/** Overpass, the app's typeface, in the two weights the dashes print with. */
internal class Type(val semiBold: Typeface, val heavy: Typeface) {
    val paint = Paint().apply { isAntiAlias = true }
}

@Composable
internal fun rememberType(): Type {
    val context = LocalContext.current
    return remember(context) {
        Type(
            ResourcesCompat.getFont(context, R.font.overpass_semibold) ?: Typeface.DEFAULT_BOLD,
            ResourcesCompat.getFont(context, R.font.overpass_extrabold) ?: Typeface.DEFAULT_BOLD,
        )
    }
}

/** Pixels per unit when the field fills [area] without being cropped or stretched. */
internal fun fieldScale(area: Size) = min(area.width / FIELD_W, area.height / FIELD_H)

/** Where the unit point ([x], [y]) of the centred field lies in [area]. */
internal fun fieldPoint(area: Size, x: Float, y: Float): Offset {
    val k = fieldScale(area)
    return Offset((area.width - FIELD_W * k) / 2f + x * k, (area.height - FIELD_H * k) / 2f + y * k)
}

/** Runs [draw] in units of the field, fitted and centred. */
internal inline fun DrawScope.onField(type: Type, draw: Board.() -> Unit) {
    val k = fieldScale(size)
    if (k <= 0f) return
    val origin = fieldPoint(size, 0f, 0f)
    withTransform({
        translate(origin.x, origin.y)
        scale(k, k, Offset.Zero)
    }) { Board(this, type, k).draw() }
}

/** The 140 x 100 field, [k] pixels per unit. */
internal class Board(scope: DrawScope, private val type: Type, val k: Float) : DrawScope by scope {

    private fun paint(px: Float, heavy: Boolean): Paint {
        val p = type.paint
        p.typeface = if (heavy) type.heavy else type.semiBold
        p.textSize = px * k
        return p
    }

    fun width(text: String, px: Float, heavy: Boolean = false) = paint(px, heavy).measureText(text) / k

    /** Text of [px] units with its capitals centred on [y], printed smaller where it is wider than [room]. */
    fun text(
        text: String, x: Float, y: Float, px: Float, color: Color, heavy: Boolean = false,
        align: Paint.Align = Paint.Align.CENTER, room: Float = Float.POSITIVE_INFINITY,
    ) {
        val p = paint(px, heavy)
        var fitted = px
        if (room < Float.POSITIVE_INFINITY) {
            val wide = p.measureText(text) / k
            if (wide > room) {
                fitted = px * room / wide
                p.textSize = fitted * k
            }
        }
        p.color = color.toArgb()
        p.textAlign = align
        // Written in pixels: glyph widths are rounded at the small text sizes of the unit field.
        val canvas = drawContext.canvas.nativeCanvas
        canvas.save()
        canvas.scale(1f / k, 1f / k)
        canvas.drawText(text, x * k, (y + fitted * HALF_CAPITAL) * k, p)
        canvas.restore()
    }

    /** Text centred on [x], moved aside where it would leave [low]..[high] and shrunk where it is wider than that. */
    fun textWithin(text: String, x: Float, y: Float, px: Float, color: Color, low: Float, high: Float, heavy: Boolean = false) {
        val room = high - low
        val half = min(width(text, px, heavy), room) / 2f
        text(text, x.coerceIn(low + half, high - half), y, px, color, heavy, room = room)
    }

    fun line(x: Float, y: Float, toX: Float, toY: Float, width: Float, color: Color, round: Boolean = false) =
        drawLine(color, Offset(x, y), Offset(toX, toY), width, if (round) StrokeCap.Round else StrokeCap.Butt)

    /** Degrees run clockwise from three o'clock. */
    fun arc(x: Float, y: Float, r: Float, from: Float, to: Float, width: Float, color: Color) {
        if (to <= from) return
        drawArc(color, from, to - from, false, Offset(x - r, y - r), Size(r * 2f, r * 2f), style = Stroke(width))
    }

    fun rect(x: Float, y: Float, w: Float, h: Float, color: Color) = drawRect(color, Offset(x, y), Size(w, h))

    fun rect(x: Float, y: Float, w: Float, h: Float, brush: Brush) = drawRect(brush, Offset(x, y), Size(w, h))

    /** Two lines against the lower left or right corner of the field, for the 0-100 run and the drift angle. */
    fun corner(first: String, firstColor: Color, second: String?, right: Boolean, room: Float) {
        val x = if (right) FIELD_W - 2f else 2f
        val align = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        text(first, x, if (second == null) 94f else 88.8f, 5.6f, firstColor, heavy = true, align, room)
        if (second != null) text(second, x, 95.4f, 4.4f, Graphite.Muted, align = align, room = room)
    }

    /** The drift angle and its record, once the car has slid. */
    fun driftCorner(v: Reading, words: Words, room: Float) {
        val best = v.driftBest
        if (v.drift == null && best == null) return
        corner("${words.drift} ${v.driftText}", if (v.drift != null) Graphite.Amber else Graphite.Muted, best?.let { words.bestDrift(it) }, right = true, room)
    }

    fun timerText(v: Reading, words: Words) = "${words.timer}  ${v.timerNow?.let { words.seconds(it) } ?: words.ready}"

    private companion object {
        /** Half the height of Overpass's capitals and digits, in em. */
        const val HALF_CAPITAL = 0.36f
    }
}
