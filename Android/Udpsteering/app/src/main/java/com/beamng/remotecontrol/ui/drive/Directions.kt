package com.beamng.remotecontrol.ui.drive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.core.os.ConfigurationCompat
import com.beamng.remotecontrol.R
import com.beamng.remotecontrol.protocol.CarPlaceOnMap
import com.beamng.remotecontrol.protocol.RoadShape
import com.beamng.remotecontrol.protocol.RouteInfo
import com.beamng.remotecontrol.protocol.Turn
import com.beamng.remotecontrol.ui.FitText
import com.beamng.remotecontrol.ui.TelemetryUiState
import com.beamng.remotecontrol.ui.theme.Graphite
import com.beamng.remotecontrol.ui.theme.asSp
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A turn farther away than this is no news yet. */
private const val FAR_METRES = 1000
/** The turn after the next one is shown when it follows this soon. */
private const val SOON_METRES = 400
/** Without another turn the target itself is announced from here on. */
private const val TARGET_METRES = 500

private val Near = Color(0xFF1763C9)
private val Way = Color(0xFF3B9BFF)

private enum class Sign(data: String, val filled: Boolean = false) {
    LEFT("M40 52V30Q40 20 30 20H14M23 9L11 20L23 31"),
    RIGHT("M20 52V30Q20 20 30 20H46M37 9L49 20L37 31"),
    SLIGHT_LEFT("M38 53V37Q38 30 32 25L17 13M31 11H15V27"),
    SLIGHT_RIGHT("M22 53V37Q22 30 28 25L43 13M29 11H45V27"),
    BACK("M42 53V24Q42 11 30 11Q18 11 18 24V44M7 33L18 45L29 33"),
    STRAIGHT("M30 53V12M17 24L30 11L43 24"),
    TARGET("M10 6H17V56H10ZM17 8H52L42 20L52 32H17Z", filled = true);

    val path: Path by lazy { PathParser().parsePathString(data).toPath() }

    companion object {
        fun of(turn: Turn) = when (turn) {
            Turn.LEFT -> LEFT
            Turn.RIGHT -> RIGHT
            Turn.SLIGHT_LEFT -> SLIGHT_LEFT
            Turn.SLIGHT_RIGHT -> SLIGHT_RIGHT
            Turn.BACK -> BACK
        }
    }
}

@Composable
private fun SignIcon(sign: Sign, color: Color, size: Dp) = Canvas(Modifier.size(size)) {
    scale(this.size.width / 60f, Offset.Zero) { drawPath(sign.path, color, style = if (sign.filled) Fill else Stroke(8f, join = StrokeJoin.Round)) }
}

/** The number a distance is shown as and its unit, rounded so that it does not flicker. */
internal fun distance(metres: Int, metric: Boolean): Pair<String, Int> {
    fun tenth(v: Float) = (v * 10).roundToInt().let { "${it / 10}.${it % 10}" }
    fun step(v: Float, step: Int) = ((v / step).roundToInt() * step).coerceAtLeast(step).toString()
    if (metric) return if (metres >= 995) tenth(metres / 1000f) to R.string.unit_km else step(metres.toFloat(), 10) to R.string.unit_m
    val miles = metres / 1609.344f
    return if (miles >= 0.2f) tenth(miles) to R.string.unit_mi else step(metres * 3.2808f, 50) to R.string.unit_ft
}

@Composable
private fun distanceText(metres: Int, metric: Boolean): String {
    val (number, unit) = distance(metres, metric)
   
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.ENGLISH
    return stringResource(unit, number.replace('.', if (DecimalFormatSymbols.getInstance(locale).decimalSeparator == ',') ',' else '.'))
}

private class Words(val sign: Sign, val text: String, val then: Sign? = null, val left: String? = null, val ground: Color? = null)

@Composable
private fun RouteInfo.words(metric: Boolean, speedMs: Float): Words {
    val far = distanceText(left, metric)
    return when {
        arrived -> Words(Sign.TARGET, stringResource(R.string.nav_arrived), ground = Color(0xFF14844A))
        wrongWay -> Words(Sign.BACK, stringResource(R.string.nav_back), left = far, ground = if (Graphite.colorBlind) Color(0xFF7A5200) else Color(0xFFB3261C))
        turn != null && turnIn <= FAR_METRES -> Words(
            Sign.of(turn), distanceText(turnIn, metric), then?.takeIf { thenIn - turnIn <= SOON_METRES }?.let { Sign.of(it) }, far, if (isNear(speedMs)) Near else null,
        )
        left <= TARGET_METRES -> Words(Sign.TARGET, stringResource(R.string.nav_target, far))
        else -> Words(Sign.STRAIGHT, stringResource(R.string.nav_straight), left = far)
    }
}

/** What the way does next, above the gauges. A tap opens the road ahead, or closes it. */
@Composable
internal fun DirectionStrip(route: RouteInfo, speedMs: Float, metric: Boolean, open: Boolean, cabin: Boolean, u: Dp, modifier: Modifier, onTap: () -> Unit) {
    val words = route.words(metric, speedMs)
    val dark = cabin || words.ground != null
    val ink = if (dark) Color.White else Graphite.Text
    val soft = if (dark) Color(0xFFDCE3F0) else Graphite.Soft
    val spoken = stringResource(if (open) R.string.nav_close_road else R.string.nav_open_road)
    BoxWithConstraints(
        modifier.clip(RoundedCornerShape(u * 1.9f)).background(words.ground ?: if (cabin) Color(0xFF2C2F3A) else keyGround())
            .clickable(role = Role.Button, onClickLabel = spoken, onClick = onTap),
        contentAlignment = Alignment.CenterStart,
    ) {
        val wide = maxWidth > u * 78
        val narrow = maxWidth < u * 62
        // On squarish screens the middle is narrow for its height: everything shrinks with the width.
        @Suppress("NAME_SHADOWING")
        val u = minOf(u, maxWidth / 62)
        Row(Modifier.padding(start = u * 2, end = u * 3), verticalAlignment = Alignment.CenterVertically) {
            SignIcon(words.sign, ink, u * 8.2f)
            Row(Modifier.weight(1f).padding(horizontal = u * 1.8f), Arrangement.spacedBy(u * 2.2f), Alignment.CenterVertically) {
                // Words may take two lines there, a distance never leaves its unit behind.
                FitText(words.text, u * 6.6f, ink, Modifier.weight(1f, fill = false), maxLines = if (narrow && words.text.none(Char::isDigit)) 2 else 1)
                if (words.then != null && wide) {
                    FitText(stringResource(R.string.nav_then), u * 3.6f, soft, Modifier.widthIn(max = u * 15), maxLines = 1, weight = FontWeight.SemiBold)
                    SignIcon(words.then, soft, u * 4.6f)
                }
            }
            if (words.left != null) {
                SignIcon(Sign.TARGET, ink, u * 3.8f)
                Spacer(Modifier.width(u * 1.2f))
                FitText(words.left, u * 4.2f, ink, Modifier.widthIn(max = u * 18), maxLines = 1)
            }
        }
    }
}

/** What a strip above the gauges lies on. */
@Composable
internal fun keyGround() = if (Graphite.isDark) Color(0xFF2C2F3A) else Graphite.Track

/** The same in the middle of a round dial, in the place of its count of turns. */
@Composable
internal fun DirectionLine(route: RouteInfo, speedMs: Float, metric: Boolean, size: Dp, modifier: Modifier) {
    val words = route.words(metric, speedMs)
    val ink = when (words.ground) {
        null -> Graphite.Text
        Near -> Graphite.Blue
        else -> if (route.arrived) Graphite.Green else Graphite.Red
    }
    Row(modifier, Arrangement.spacedBy(size * 0.25f), Alignment.CenterVertically) {
        SignIcon(words.sign, ink, size * 1.25f)
        FitText(words.text, size, ink, Modifier.widthIn(max = size * 6), maxLines = 1)
    }
}

/** Where the car is drawn: between two messages it glides on towards the newest place. */
private class Glide {
    var x = 0f
    var y = 0f
    var dirX = 0f
    var dirY = 1f
    private var started = false

    fun follow(to: CarPlaceOnMap, seconds: Float) {
        // Another place altogether: the car was reset or moved.
        val k = if (!started || hypot(to.x - x, to.y - y) > 60f) 1f else 1f - exp(-seconds * 12f)
        started = true
        x += (to.x - x) * k
        y += (to.y - y) * k
        val dx = dirX + (to.dirX - dirX) * k
        val dy = dirY + (to.dirY - dirY) * k
        val length = hypot(dx, dy)
        if (length > 0.05f) {
            dirX = dx / length
            dirY = dy / length
        } else {
            dirX = to.dirX
            dirY = to.dirY
        }
    }
}

/** The road ahead seen from above and behind the car, with speed and gear in the corners. */
@Composable
internal fun RoadView(telemetry: TelemetryUiState, metric: Boolean, u: Dp, modifier: Modifier) {
    val shape = telemetry.road
    val place by rememberUpdatedState(telemetry.placeOnMap)
    val glide = remember { Glide() }
    var frame by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { now ->
            place?.let { glide.follow(it, ((now - last) / 1e9f).coerceIn(0f, 0.1f)) }
            last = now
            frame = now
        }
    }
    val spoken = stringResource(R.string.nav_open_road)
    BoxWithConstraints(modifier.clip(RoundedCornerShape(u * 1.9f)).background(Graphite.Inset).semantics { contentDescription = spoken }) {
        // Three digits and the unit stay clear of the car in the middle.
        @Suppress("NAME_SHADOWING")
        val u = minOf(u, maxWidth / 84)
        val paths = remember { Array(2) { Path() } }
        Canvas(Modifier.fillMaxSize()) {
            frame // read here: every frame draws again, nothing is laid out
            val now = place
            if (shape != null && now != null) {
                if (frame == 0L) glide.follow(now, 1f)
                road(shape, glide, paths)
            }
            carMark(roadScale())
        }
        val speed = (telemetry.speedMs * if (metric) 3.6f else 2.23694f).let { if (it.isFinite()) abs(it).coerceAtMost(999f).roundToInt() else 0 }
        Row(Modifier.align(Alignment.BottomStart).padding(horizontal = u * 3, vertical = u), Arrangement.spacedBy(u * 1.4f), Alignment.Bottom) {
            Text("$speed", color = Graphite.Text, fontSize = (u * 12).asSp(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text(
                stringResource(if (metric) R.string.unit_kmh else R.string.unit_mph), Modifier.padding(bottom = u * 2.4f), Graphite.Muted,
                fontSize = (u * 3.8f).asSp(), fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
            )
        }
        Text(
            telemetry.gear, Modifier.align(Alignment.BottomEnd).padding(horizontal = u * 3, vertical = u), Graphite.Orange,
            fontSize = (u * 11.5f).asSp(), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        )
    }
}

private const val EYE = 130f        // metres from the eye to the car: smaller = a stronger perspective
private const val BEHIND = -50f     // the road is cut off here, before it runs through the eye
private const val PIXELS = 3.6f     // per metre at the car, in a view 372 high
private const val HORIZON = 480f
private const val ROAD_HALF = 6f    // wider than the real ones, to be seen at a glance
private const val WAY_HALF = 3.2f

private fun DrawScope.roadScale() = minOf(size.height / 372f, size.width / 420f)

private fun DrawScope.road(shape: RoadShape, car: Glide, paths: Array<Path>) {
    val s = roadScale()
    val foot = size.height - 54f * s
    // To the right of the car and ahead of it, in metres.
    fun right(x: Float, y: Float) = (x - car.x) * car.dirY - (y - car.y) * car.dirX
    fun ahead(x: Float, y: Float) = (x - car.x) * car.dirX + (y - car.y) * car.dirY
    fun shrink(ahead: Float) = EYE / (ahead + EYE)
    fun screenX(right: Float, k: Float) = center.x + right * k * PIXELS * s
    fun screenY(k: Float) = foot - HORIZON * s * (1 - k)

    fun ribbon(path: Path, points: FloatArray, half: Float) {
        for (i in 0 until points.size / 2 - 1) {
            var x0 = right(points[i * 2], points[i * 2 + 1])
            var y0 = ahead(points[i * 2], points[i * 2 + 1])
            var x1 = right(points[i * 2 + 2], points[i * 2 + 3])
            var y1 = ahead(points[i * 2 + 2], points[i * 2 + 3])
            if (y0 < BEHIND && y1 < BEHIND) continue
            if (y0 < BEHIND) { x0 += (x1 - x0) * (BEHIND - y0) / (y1 - y0); y0 = BEHIND }
            if (y1 < BEHIND) { x1 += (x0 - x1) * (BEHIND - y1) / (y0 - y1); y1 = BEHIND }
            val length = hypot(x1 - x0, y1 - y0)
            if (length < 0.01f) continue
            val nx = (y1 - y0) / length * half
            val ny = -(x1 - x0) / length * half
            fun corner(x: Float, y: Float, first: Boolean) {
                val k = shrink(y.coerceAtLeast(BEHIND - half))
                if (first) path.moveTo(screenX(x, k), screenY(k)) else path.lineTo(screenX(x, k), screenY(k))
            }
            // Counter-clockwise like the ovals below: the other way round they would cut holes.
            corner(x0 + nx, y0 + ny, true)
            corner(x1 + nx, y1 + ny, false)
            corner(x1 - nx, y1 - ny, false)
            corner(x0 - nx, y0 - ny, false)
            path.close()
            // Round joints; a circle on the ground is seen flattened.
            val k = shrink(y1)
            val r = half * k * PIXELS * s
            val flat = half * k * k * HORIZON / EYE * s
            path.addOval(Rect(screenX(x1, k) - r, screenY(k) - flat, screenX(x1, k) + r, screenY(k) + flat))
        }
    }

    val (roads, way) = paths
    roads.reset()
    way.reset()
    for (side in shape.sides) ribbon(roads, side, ROAD_HALF)
    ribbon(roads, shape.way, ROAD_HALF)
    ribbon(way, shape.way, WAY_HALF)
    drawPath(roads, Graphite.Off)
    drawPath(way, Way)
}

/** The car, in the middle at the bottom. */
private fun DrawScope.carMark(s: Float) {
    val foot = size.height - 54f * s
    val mark = Path().apply {
        moveTo(center.x, foot - 40 * s)
        lineTo(center.x + 38 * s, foot + 28 * s)
        lineTo(center.x, foot + 12 * s)
        lineTo(center.x - 38 * s, foot + 28 * s)
        close()
    }
    drawPath(mark, Color.White)
    drawPath(mark, Color(0xFF12141B), style = Stroke(5 * s, join = StrokeJoin.Round))
}
