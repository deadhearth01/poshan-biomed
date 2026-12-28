package com.teamposhan.biomed.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Decoded artwork, shared by every screen.
 *
 * `painterResource` decodes a PNG on the main thread each time it enters composition. The
 * app's artwork runs to 1024×1792, so that froze the screen on each new question and each
 * return to the home page. Here artwork is decoded once, off the main thread, at the size it
 * is shown, and kept while there is room.
 */
object ArtCache {

    private data class Key(val res: Int, val sample: Int)

    /** An eighth of the heap: enough for the current screen and the next one. */
    private val cache = object : LruCache<Key, Art>(
        (Runtime.getRuntime().maxMemory() / 8 / 1024).toInt(),
    ) {
        override fun sizeOf(key: Key, value: Art) = value.bitmap.width * value.bitmap.height * 4 / 1024
    }

    fun cached(@DrawableRes res: Int, sample: Int = 1): Art? = cache.get(Key(res, sample))

    /** Null when the resource is not a bitmap (a vector, say), which callers must handle. */
    suspend fun load(resources: Resources, @DrawableRes res: Int, sample: Int = 1): Art? =
        cached(res, sample) ?: withContext(Dispatchers.IO) {
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inSampleSize = sample
            }
            BitmapFactory.decodeResource(resources, res, options)
                ?.let { Art(it.asImageBitmap(), groundOf(it)) }
                ?.also { cache.put(Key(res, sample), it) }
        }
}

/** A decoded picture and the colour it is painted on, or null when it is cut out. */
class Art(val bitmap: ImageBitmap, val ground: Color?)

/** The plain colour around a painted picture. Null for a cut-out, or when the corners disagree. */
internal fun groundOf(bitmap: Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 8 || h < 8) return null
    val corners = listOf(2 to 2, w - 3 to 2, 2 to h - 3, w - 3 to h - 3).map { (x, y) -> bitmap.getPixel(x, y) }
    if (corners.any { it ushr 24 < 250 }) return null
    fun channel(shift: Int) = corners.map { it shr shift and 0xFF }
    val channels = listOf(16, 8, 0).map(::channel)
    if (channels.any { it.max() - it.min() > 24 }) return null
    val (r, g, b) = channels.map { it.average().toInt() }
    return Color(r, g, b)
}

/**
 * Largest power-of-two reduction that still leaves at least [targetPx] pixels, for artwork
 * [sourcePx] wide.
 */
internal fun sampleSizeFor(sourcePx: Int, targetPx: Int): Int {
    if (sourcePx <= 0 || targetPx <= 0) return 1
    var sample = 1
    while (sourcePx / (sample * 2) >= targetPx) sample *= 2
    return sample
}

/**
 * Artwork for an [androidx.compose.foundation.Image] whose size is fixed by its modifier.
 *
 * Draws nothing for the moment it takes to decode, so the caller's modifier must set the
 * size or the layout would jump when the picture arrives.
 *
 * @param displaySize the size it is shown at, for small icons cut from large artwork
 */
@Composable
fun rememberArtPainter(@DrawableRes res: Int, displaySize: Dp? = null): Painter = rememberArt(res, displaySize).painter(res)

@Composable
private fun Loaded.painter(@DrawableRes res: Int): Painter = when (this) {
    is Loaded.Ready -> remember(art) { BitmapPainter(art.bitmap) }
    Loaded.NotABitmap -> painterResource(res)
    Loaded.Waiting -> remember { ColorPainter(Color.Transparent) }
}

private sealed interface Loaded {
    data object Waiting : Loaded
    data object NotABitmap : Loaded
    class Ready(val art: Art) : Loaded
}

@Composable
private fun rememberArt(@DrawableRes res: Int, displaySize: Dp?): Loaded {
    val resources = LocalContext.current.resources
    val targetPx = displaySize?.let { with(LocalDensity.current) { it.roundToPx() } }
    val sample = remember(res, targetPx) {
        if (targetPx == null) 1 else {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
                inScaled = false
            }
            BitmapFactory.decodeResource(resources, res, bounds)
            sampleSizeFor(minOf(bounds.outWidth, bounds.outHeight), targetPx)
        }
    }
    var loaded by remember(res, sample) {
        mutableStateOf<Loaded>(ArtCache.cached(res, sample)?.let { Loaded.Ready(it) } ?: Loaded.Waiting)
    }
    LaunchedEffect(res, sample) {
        if (loaded == Loaded.Waiting) {
            loaded = ArtCache.load(resources, res, sample)?.let { Loaded.Ready(it) } ?: Loaded.NotABitmap
        }
    }
    return loaded
}

/**
 * A whole picture in a frame of any shape.
 *
 * The artwork comes in two kinds, cut out and painted on cream. Cropped to fill a frame, the
 * first lose their heads; placed as they are, the second show as a pale box on the card. So
 * nothing is cropped, and the frame takes the colour the picture was painted on.
 */
@Composable
fun ArtFrame(@DrawableRes res: Int, modifier: Modifier = Modifier, displaySize: Dp? = null) {
    val loaded = rememberArt(res, displaySize)
    val ground = (loaded as? Loaded.Ready)?.art?.ground ?: Color.Transparent
    Image(loaded.painter(res), contentDescription = null, modifier = modifier.background(ground))
}

/** Decodes artwork the next step will need, while the current one is on screen. */
@Composable
fun PrefetchArt(vararg res: Int?) {
    val resources = LocalContext.current.resources
    LaunchedEffect(res.toList()) { res.forEach { if (it != null) ArtCache.load(resources, it) } }
}
