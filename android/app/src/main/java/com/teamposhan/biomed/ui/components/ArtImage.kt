package com.teamposhan.biomed.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

/**
 * A picture that shows something: a step to take, or what to look for. People cut out stand on a
 * slowly turning shape and breathe a little; an older picture with a ground of its own is framed.
 *
 * @param turn which shape and colour, so that one picture after another does not look the same
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SceneArt(@DrawableRes res: Int, turn: Int, modifier: Modifier = Modifier) {
    val loaded = rememberArt(res, null)
    val art = (loaded as? Loaded.Ready)?.art
    // Nothing for the moment it takes to load. Showing the framed one first made it jump.
    if (loaded is Loaded.Waiting) { Box(modifier); return }
    if (art == null || art.ground != null) { ArtFrame(res, modifier); return }
    val arrive = remember(res) { Animatable(0f) }
    LaunchedEffect(res) { arrive.animateTo(1f, spring(0.6f, Spring.StiffnessLow)) }
    val breath by rememberInfiniteTransition(label = "breath").animateFloat(0f, 1f, infiniteRepeatable(tween(2_400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val spin = rememberTurn()
    val night = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val (light, dark) = GROUNDS[turn.mod(GROUNDS.size)]
    BoxWithConstraints(modifier, Alignment.Center) {
        val side = minOf(maxWidth * 0.92f, maxHeight * 1.02f)
        Box(
            Modifier.size(side).graphicsLayer { rotationZ = spin.value; val s = 0.8f + 0.2f * arrive.value; scaleX = s; scaleY = s }
                .background(if (night) dark else light, SHAPES[turn.mod(SHAPES.size)].toShape()),
        )
        Image(
            loaded.painter(res), contentDescription = null,
            Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp).graphicsLayer {
                // From the feet up, so that nobody floats.
                transformOrigin = TransformOrigin(0.5f, 1f)
                val s = 0.9f + 0.1f * arrive.value
                scaleX = s; scaleY = s * (1f + 0.012f * breath); alpha = arrive.value.coerceIn(0f, 1f)
            },
        )
    }
}

private val GROUNDS = listOf(
    Color(0xFFBFE9DF) to Color(0xFF0B4438), Color(0xFFDDD8FA) to Color(0xFF2F2A5E), Color(0xFFFFE2B0) to Color(0xFF4A3510),
    Color(0xFFCDE6F7) to Color(0xFF143C54), Color(0xFFFFD9CC) to Color(0xFF54291C),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val SHAPES by lazy { listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided, MaterialShapes.Clover8Leaf, MaterialShapes.Cookie7Sided) }

/** Decodes artwork the next step will need, while the current one is on screen. */
@Composable
fun PrefetchArt(vararg res: Int?) {
    val resources = LocalContext.current.resources
    LaunchedEffect(res.toList()) { res.forEach { if (it != null) ArtCache.load(resources, it) } }
}
