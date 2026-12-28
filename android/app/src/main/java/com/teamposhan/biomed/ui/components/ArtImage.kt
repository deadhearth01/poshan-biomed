package com.teamposhan.biomed.ui.components

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    private val cache = object : LruCache<Key, ImageBitmap>(
        (Runtime.getRuntime().maxMemory() / 8 / 1024).toInt(),
    ) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }

    fun cached(@DrawableRes res: Int, sample: Int = 1): ImageBitmap? = cache.get(Key(res, sample))

    /** Null when the resource is not a bitmap (a vector, say), which callers must handle. */
    suspend fun load(resources: Resources, @DrawableRes res: Int, sample: Int = 1): ImageBitmap? =
        cached(res, sample) ?: withContext(Dispatchers.IO) {
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inSampleSize = sample
            }
            BitmapFactory.decodeResource(resources, res, options)?.asImageBitmap()
                ?.also { cache.put(Key(res, sample), it) }
        }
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
fun rememberArtPainter(@DrawableRes res: Int, displaySize: Dp? = null): Painter {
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
    var bitmap by remember(res, sample) { mutableStateOf(ArtCache.cached(res, sample)) }
    var notABitmap by remember(res) { mutableStateOf(false) }
    LaunchedEffect(res, sample) {
        if (bitmap == null) {
            bitmap = ArtCache.load(resources, res, sample)
            notABitmap = bitmap == null
        }
    }
    val ready = bitmap
    return when {
        ready != null -> remember(ready) { BitmapPainter(ready) }
        notABitmap -> painterResource(res)
        else -> remember { ColorPainter(Color.Transparent) }
    }
}

/** Decodes artwork the next step will need, while the current one is on screen. */
@Composable
fun PrefetchArt(vararg res: Int?) {
    val resources = LocalContext.current.resources
    LaunchedEffect(res.toList()) { res.forEach { if (it != null) ArtCache.load(resources, it) } }
}
