package com.beamng.remotecontrol.ui.dash

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.beamng.remotecontrol.protocol.CarLive
import com.beamng.remotecontrol.protocol.CarPictureInfo
import com.beamng.remotecontrol.protocol.CarPoint
import com.beamng.remotecontrol.ui.theme.Graphite
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.flow.collectLatest

/*
 * The player's own car on the Drift dashboard: a picture the game took of it from above
 * (mod 2.6+). Its lamps, tyre smoke and rubber are drawn here, where the car has them.
 */

/** The car's picture, with where its wheels and lamps are. */
class CarView(val image: ImageBitmap, val info: CarPictureInfo) {
    /** Field units the side of the picture takes: a city car a little less than a saloon, a bus more. */
    internal val side = 36f + (info.sideM - 3.7f).coerceIn(0f, 9f) * 1.3f
    internal val unitsPerMetre = side / info.sideM
    /** Half the car's width, for the light it stands in. */
    internal val halfWidth = ((info.wheels.maxOfOrNull { abs(it.x) } ?: (info.sideM * 0.18f)) + 0.2f) * unitsPerMetre
    internal val halfLength = side * 0.47f

    /** Lamps that shine, with the colour they glow in. */
    internal val glows = info.lamps.map { lamp ->
        val color = Color(0xFF000000.toInt() or lamp.rgb)
        // A bulb looks nearly white; red, amber and blue lenses keep their colour.
        if (lamp.rgb and 0xFF > 0x50 && lamp.rgb shr 16 > 0x50) lerp(color, Color.White, 0.6f) else color
    }
    internal val tints = glows.map { ColorFilter.tint(it) }
    internal val cores = glows.map { ColorFilter.tint(lerp(it, Color.White, 0.55f)) }
    /** Long rows of marker lights (trucks, buses) glow smaller than a lamp that stands alone. */
    internal val small = info.lamps.groupingBy { it.value }.eachCount().let { n -> info.lamps.map { !it.beam && n.getValue(it.value) > 8 } }

    companion object {
        private const val MAX_PIXELS = 1024

        /** Null for anything that is not a picture of a sensible size. */
        fun decode(info: CarPictureInfo, data: ByteArray): CarView? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, options)
            if (options.outWidth !in 16..MAX_PIXELS || options.outHeight != options.outWidth) return null
            val picture = BitmapFactory.decodeByteArray(data, 0, data.size) ?: return null
            val size = picture.width
            val pixels = IntArray(size * size)
            picture.getPixels(pixels, 0, size, 0, 0, size, size)
            for (i in pixels.indices) pixels[i] = shown(pixels[i])
            return CarView(Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap(), info)
        }

        /** The game saves linear light (measured: twice the exposure, twice the value). Shown as it is, orange looks red. */
        private val SRGB = IntArray(256) {
            val v = it / 255f
            ((if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1 / 2.4f) - 0.055f) * 255f).roundToInt()
        }

        internal fun shown(pixel: Int): Int =
            (pixel and 0xFF000000.toInt()) or (SRGB[pixel shr 16 and 255] shl 16) or (SRGB[pixel shr 8 and 255] shl 8) or SRGB[pixel and 255]
    }
}

/** Where a point of the car lies beside its middle, in field units, with the car turned by [sin] and [cos]. */
private inline fun CarView.placed(p: CarPoint, sin: Float, cos: Float, use: (Float, Float) -> Unit) {
    val x = p.x * unitsPerMetre
    val y = -p.y * unitsPerMetre
    use(x * cos - y * sin, x * sin + y * cos)
}

/**
 * The car at ([x], [y]) of the field with everything around it, from the road up: rubber,
 * smoke, the car, its lights. [turn] is where its nose points.
 */
@Composable
internal fun RealCar(car: CarView, live: () -> CarLive?, x: Float, y: Float, turn: State<Float>, turned: Modifier) {
    val type = rememberType()
    val tyres = remember(car) { Tyres(car, x, y) }
    // Runs only while a tyre slides or its smoke still hangs in the air.
    LaunchedEffect(tyres) {
        snapshotFlow { live()?.smoke?.any { it > 0f } == true }.collectLatest { sliding ->
            if (!sliding && !tyres.visible) return@collectLatest
            var last = withFrameNanos { it }
            do {
                withFrameNanos { now ->
                    tyres.step(((now - last) / 1e9f).coerceIn(0f, 0.05f), live(), turn.value)
                    last = now
                }
            } while (sliding || tyres.visible)
        }
    }
    Canvas(Modifier.fillMaxSize()) { onField(type) { clipRect(0f, 26f, FIELD_W, FIELD_H) { with(tyres) { draw() } } } }
    fun lamps() = live()?.takeIf { it.id == car.info.id }?.lamps
    // Light falls on the road, so it lies under the car and never colours its body.
    Canvas(Modifier.fillMaxSize().then(turned)) {
        onField(type) {
            translate(x, y) {
                withTransform({ scale(car.halfWidth * 1.9f, car.halfLength * 1.35f, Offset.Zero) }) {
                    drawCircle(if (Graphite.isDark) NightGround else DayGround, 1f, Offset.Zero)
                }
                lamps()?.let { roadLight(car, it) }
            }
        }
    }
    // Recorded once per picture; a slide only turns the layer.
    Canvas(Modifier.fillMaxSize().then(turned)) {
        onField(type) { translate(x, y) { picture(car.image, -car.side / 2f, -car.side / 2f, car.side) } }
    }
    Canvas(Modifier.fillMaxSize().then(turned)) {
        val lamps = lamps() ?: return@Canvas
        onField(type) { translate(x, y) { lenses(car, lamps) } }
    }
}

private val NightGround = Brush.radialGradient(0f to Color(0x4D96A5C3), 0.45f to Color(0x2696A5C3), 1f to Color.Transparent, center = Offset.Zero, radius = 1f)
private val DayGround = Brush.radialGradient(0f to Color(0x73000000), 0.45f to Color(0x33000000), 1f to Color.Transparent, center = Offset.Zero, radius = 1f)

/** The image is placed in whole pixels, so the field's scale goes into the drawing and not into its size. */
private fun DrawScope.picture(image: ImageBitmap, left: Float, top: Float, side: Float) =
    withTransform({
        translate(left, top)
        scale(side / image.width, side / image.height, Offset.Zero)
    }) {
        drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), IntOffset.Zero, filterQuality = FilterQuality.Medium)
    }

private const val DOT = 64

/** A soft white dot, tinted for every lamp and puff: building a gradient for each in every frame costs far more. */
private val SoftDot by lazy {
    ImageBitmap(DOT, DOT).also { image ->
        val r = DOT / 2f
        val paint = Paint().apply {
            shader = RadialGradientShader(
                Offset(r, r), r, listOf(Color.White, Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0f)), listOf(0f, 0.35f, 1f),
            )
        }
        androidx.compose.ui.graphics.Canvas(image).drawCircle(Offset(r, r), r, paint)
    }
}

private fun DrawScope.glow(x: Float, y: Float, r: Float, tint: ColorFilter, alpha: Float) {
    if (alpha <= 0.01f) return
    withTransform({
        translate(x - r, y - r)
        scale(2f * r / DOT, 2f * r / DOT, Offset.Zero)
    }) { drawImage(SoftDot, alpha = alpha.coerceAtMost(1f), colorFilter = tint) }
}

private val BeamByDay = ColorFilter.tint(Color(0xFFFFC94D))
private val SmokeAtNight = ColorFilter.tint(Color(0xFFD6DCE6))
private val SmokeByDay = ColorFilter.tint(Color(0xFF787D87))
private val DustAtNight = ColorFilter.tint(Color(0xFFB79A72))
private val DustByDay = ColorFilter.tint(Color(0xFF9A7B4F))

private const val BEAM_LENGTH = 30f
private const val BEAM_SPREAD = 11f

/** The light of a headlight on the road: brightest near the car, with no edge anywhere. White, tinted when drawn. */
private val SoftBeam by lazy {
    val w = 48
    val h = 96
    val pixels = IntArray(w * h) { i ->
        val far = 1f - (i / w + 0.5f) / h // 0 at the lamp, 1 at the end
        val half = 0.1f + 0.9f * far
        val aside = ((i % w + 0.5f) / w * 2f - 1f) / half
        val near = (far / 0.06f).coerceAtMost(1f)
        val level = near * (1f - far) * (1f - far) * exp(-3.2f * aside * aside) * (1f - (aside * half) * (aside * half))
        ((level * 255).roundToInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
    }
    Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private inline fun CarView.forEachLit(values: FloatArray, use: (Int, Float, Float, Float) -> Unit) {
    info.lamps.forEachIndexed { i, lamp ->
        val level = values.getOrElse(lamp.value) { 0f }
        if (level > 0f) use(i, lamp.at.x * unitsPerMetre, -lamp.at.y * unitsPerMetre, level)
    }
}

/** What the lamps throw on the road: a beam from each headlight, a patch of colour beside every other lamp. */
private fun DrawScope.roadLight(car: CarView, values: FloatArray) = car.forEachLit(values) { i, x, y, level ->
    if (car.info.lamps[i].beam) {
        withTransform({
            translate(x - BEAM_SPREAD, y - BEAM_LENGTH)
            scale(2f * BEAM_SPREAD / SoftBeam.width, BEAM_LENGTH / SoftBeam.height, Offset.Zero)
        }) { drawImage(SoftBeam, alpha = 0.8f * level, colorFilter = if (Graphite.isDark) car.tints[i] else BeamByDay) }
    } else {
        // Away from the car: lamps at the ends shine to the front or back, the others to the side.
        val end = abs(y) > car.halfLength * 0.6f
        val r = if (car.small[i]) 1.8f else 4.2f
        val dx = if (end) 0f else if (x < 0f) -r * 0.3f else r * 0.3f
        val dy = if (!end) 0f else if (y < 0f) -r * 0.35f else r * 0.35f
        // A lamp in the middle of the car (third brake light) does not reach the road.
        if (end || abs(x) > car.halfWidth * 0.6f) glow(x + dx, y + dy, r, car.tints[i], 0.65f * level)
    }
}

/** The lamps themselves: a small lens, nearly white where it burns. */
private fun DrawScope.lenses(car: CarView, values: FloatArray) = car.forEachLit(values) { i, x, y, level ->
    val r = if (car.small[i]) 0.6f else 1.3f
    glow(x, y, r * 1.5f, car.tints[i], level)
    glow(x, y, r * 0.8f, car.cores[i], level)
}

/** Smoke and rubber of every wheel. The road runs down the field, against the way the car travels. */
private class Tyres(private val car: CarView, private val x: Float, private val y: Float) {
    private class Puff {
        var x = 0f; var y = 0f; var r = 0f; var age = LIFE; var down = 0f; var side = 0f; var strength = 0f; var dust = false
    }

    private val puffs = Array(PUFFS) { Puff() }
    private var nextPuff = 0
    private val wheels = car.info.wheels.size
    // Rubber: for each wheel the last MARKS places of the tyre, the newest at [head].
    private val markX = Array(wheels) { FloatArray(MARKS) }
    private val markY = Array(wheels) { FloatArray(MARKS) }
    private val mark = Array(wheels) { FloatArray(MARKS) }
    private var head = 0
    private var sinceMark = 0f
    private val due = FloatArray(wheels)
    /** Redraws the canvas; the arrays are no Compose state. */
    private var frame by mutableLongStateOf(0L)

    var visible = false
        private set

    fun step(dt: Float, live: CarLive?, turn: Float) {
        val now = live?.takeIf { it.id == car.info.id }
        val a = Math.toRadians(turn.toDouble())
        val sin = sin(a).toFloat()
        val cos = cos(a).toFloat()
        var any = false

        for (p in puffs) {
            if (p.age >= LIFE) continue
            p.age += dt
            p.x += p.side * dt
            p.y += p.down * dt
            p.r += GROW * dt
            any = true
        }
        sinceMark += dt
        val newMark = sinceMark >= MARK_EVERY
        if (newMark) {
            sinceMark = 0f
            head = (head + 1) % MARKS
        }
        for (w in 0 until wheels) {
            val smoke = now?.smoke?.getOrNull(w) ?: 0f
            val dust = now?.loose?.getOrNull(w) == true
            for (i in 0 until MARKS) {
                markY[w][i] += ROAD * dt
                if (mark[w][i] > 0f) any = true
            }
            car.placed(car.info.wheels[w], sin, cos) { wx, wy ->
                markX[w][head] = x + wx
                markY[w][head] = y + wy
                if (newMark) mark[w][head] = if (smoke > 0f) 0.35f + 0.65f * smoke else 0f
                due[w] = if (smoke > 0f) due[w] + dt * (8f + 26f * smoke) else 0f
                while (due[w] >= 1f) {
                    due[w] -= 1f
                    val p = puffs[nextPuff]
                    nextPuff = (nextPuff + 1) % PUFFS
                    p.x = x + wx + (Random.nextFloat() - 0.5f) * 2f
                    p.y = y + wy
                    p.r = 1.6f + Random.nextFloat()
                    p.age = 0f
                    p.down = 9f + Random.nextFloat() * 7f
                    p.side = (Random.nextFloat() - 0.5f) * 5f
                    p.strength = 0.12f + 0.28f * smoke
                    p.dust = dust
                    any = true
                }
            }
        }
        visible = any
        frame++
    }

    fun DrawScope.draw() {
        if (frame < 0L || !visible) return
        val rubber = if (Graphite.isDark) Color(0xFF050608) else Color(0xFF282A2E)
        for (w in 0 until wheels) {
            for (n in 0 until MARKS - 1) {
                val i = (head - n + MARKS) % MARKS
                val j = (i - 1 + MARKS) % MARKS
                if (mark[w][i] <= 0f || mark[w][j] <= 0f) continue
                val alpha = mark[w][i] * 0.8f * (1f - n / (MARKS - 1f))
                drawLine(rubber, Offset(markX[w][i], markY[w][i]), Offset(markX[w][j], markY[w][j]), 1.7f, alpha = alpha)
            }
        }
        for (p in puffs) {
            if (p.age >= LIFE) continue
            val tint = when {
                p.dust -> if (Graphite.isDark) DustAtNight else DustByDay
                Graphite.isDark -> SmokeAtNight
                else -> SmokeByDay
            }
            glow(p.x, p.y, p.r, tint, p.strength * (1f - p.age / LIFE))
        }
    }

    private companion object {
        /** Seconds a puff hangs in the air, and how much wider it gets in each. */
        const val LIFE = 1.4f
        const val GROW = 5.5f
        const val PUFFS = 72
        const val MARKS = 24
        const val MARK_EVERY = 0.04f
        /** How fast the road runs, in field units a second. */
        const val ROAD = 42f
    }
}
