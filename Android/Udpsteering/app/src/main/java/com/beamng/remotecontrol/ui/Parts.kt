package com.beamng.remotecontrol.ui

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The pictures: rendered parts (wheels, pedals, the cabin's gauge and leather) and the
 * menus' photos (docs/licenses/BeamNG-UI-MIT.txt), kept as WebP in drawable-nodpi. They are decoded off the main thread, at half
 * or a quarter of their size where they are shown small, and kept for the next screen.
 */
internal object Parts {
    private const val CACHE_BYTES = 24 * 1024 * 1024

    private val cache = object : LruCache<Pair<Int, Int>, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: Pair<Int, Int>, value: ImageBitmap) = value.asAndroidBitmap().byteCount
    }

    fun cached(@DrawableRes id: Int, sample: Int): ImageBitmap? = cache.get(id to sample)

    /** How far the picture can be decimated and still have a pixel for each of [widthPx]. */
    fun sampleFor(resources: Resources, @DrawableRes id: Int, widthPx: Int): Int {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, id, bounds)
        return sampleFor(bounds.outWidth, widthPx)
    }

    fun sampleFor(pictureWidth: Int, widthPx: Int): Int {
        var sample = 1
        while (widthPx > 0 && pictureWidth / (sample * 2) >= widthPx) sample *= 2
        return sample
    }

    fun load(resources: Resources, @DrawableRes id: Int, sample: Int): ImageBitmap? {
        cached(id, sample)?.let { return it }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inScaled = false
        }
        val bitmap = BitmapFactory.decodeResource(resources, id, options) ?: return null
        bitmap.setHasMipMap(true) // smooth when drawn at less than half its size
        return bitmap.asImageBitmap().also { cache.put(id to sample, it) }
    }
}

/** The part [id], sharp enough for [widthPx] pixels; null for the moment it takes to decode. */
@Composable
internal fun rememberPart(@DrawableRes id: Int, widthPx: Int): ImageBitmap? {
    val resources = LocalContext.current.resources
    val sample = remember(id, widthPx) { Parts.sampleFor(resources, id, widthPx) }
    val part by produceState(Parts.cached(id, sample), id, sample) {
        value = Parts.cached(id, sample) ?: withContext(Dispatchers.IO) { Parts.load(resources, id, sample) }
    }
    return part
}

/** Fills [modifier]'s area with the photo [id], cutting off what does not fit its shape. */
@Composable
internal fun CoverImage(@DrawableRes id: Int, modifier: Modifier = Modifier, alpha: Float = 1f) {
    BoxWithConstraints(modifier.clipToBounds()) {
        val photo = rememberPart(id, constraints.maxWidth)
        Canvas(Modifier.matchParentSize()) {
            if (photo != null) {
                val scale = maxOf(size.width / photo.width, size.height / photo.height)
                val shown = IntSize((photo.width * scale).roundToInt(), (photo.height * scale).roundToInt())
                val corner = IntOffset(((size.width - shown.width) / 2).roundToInt(), ((size.height - shown.height) / 2).roundToInt())
                drawImage(photo, dstOffset = corner, dstSize = shown, alpha = alpha, filterQuality = FilterQuality.Medium)
            }
        }
    }
}

/** Draws the part [id] over the whole of [modifier]'s area. [filter] is read in the draw phase. */
@Composable
internal fun PartImage(@DrawableRes id: Int, modifier: Modifier = Modifier, filter: () -> ColorFilter? = { null }) {
    BoxWithConstraints(modifier) {
        val part = rememberPart(id, constraints.maxWidth)
        Canvas(Modifier.matchParentSize()) {
            if (part != null) {
                drawImage(
                    part, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    colorFilter = filter(), filterQuality = FilterQuality.Medium,
                )
            }
        }
    }
}
