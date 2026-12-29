package com.teamposhan.biomed.ui.stimulus

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.gaze.Side
import com.teamposhan.biomed.text.Words

/** One of the films in the app, made by tools/films, and whether it is shown the other way round. */
data class Film(val name: String, val mirrored: Boolean) {
    val path get() = "films/$name.mp4"
}

/** The film for [scene]; null for those made up of loose figures. The films are made with the people, and the look, on the left. */
fun filmOf(scene: Scene, language: String = Words.language): Film? = when (scene) {
    is Scene.Choice -> Film(if (scene.company == Scene.Company.ONE_CHILD) "choice_one" else "choice_two", mirrored = scene.peopleOn == Side.RIGHT)
    is Scene.Talk -> Film("talk_$language", mirrored = scene.first == Side.RIGHT)
    is Scene.Cue -> Film(if (scene.toy % 2 == 0) "cue_ball" else "cue_duck", mirrored = scene.towards == Side.RIGHT)
    is Scene.NameCall -> Film("quiet", mirrored = scene.index % 2 == 1)
    is Scene.Dance -> Film("dance", mirrored = false)
    is Scene.Point, is Scene.Glide, is Scene.Getter, is Scene.Shift -> null
}

/**
 * Shows, at every moment, the picture of the film that belongs to that moment of the scene.
 *
 * An ordinary player starts when it is ready and then keeps its own time. What the child did is
 * scored against the scene's clock, so here that clock leads: a picture is held until its moment
 * has come, and one that is late is dropped. Until [clock] is past nought the first picture waits.
 */
private class FilmThread(
    private val context: Context, private val film: Film, private val surface: Surface, private val clock: () -> Long, private val onShown: () -> Unit, private val onFailed: () -> Unit,
) : Thread("film ${film.name}") {
    @Volatile private var stopped = false

    fun finish() { stopped = true }

    override fun run() {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            context.assets.openFd(film.path).use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val track = (0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).apply { configure(format, surface, null, 0); start() }
            play(extractor, codec)
        } catch (_: Exception) {
            if (!stopped) onFailed()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
            surface.release()
        }
    }

    private fun play(extractor: MediaExtractor, codec: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        var given = false
        var shown = false
        while (!stopped) {
            if (!given) {
                val i = codec.dequeueInputBuffer(0)
                if (i >= 0) {
                    val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); given = true } else {
                        codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val i = codec.dequeueOutputBuffer(info, 6_000)
            if (i < 0) continue
            val at = info.presentationTimeUs / 1_000
            if (shown) while (!stopped && clock() < at - 6) sleep(3)
            val last = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            val late = shown && !last && clock() - at > LATE_MS
            codec.releaseOutputBuffer(i, info.size > 0 && !late)
            if (!shown && info.size > 0) { shown = true; onShown() }
            // The last picture stays until the scene is over.
            if (last) return
        }
    }

    private companion object { const val LATE_MS = 90L }
}

/**
 * @param clock milliseconds into the scene; under nought while the film is only being made ready
 * @param onFailed this phone cannot play it, so the scene has to be drawn instead
 */
@Composable
fun FilmView(film: Film, clock: () -> Long, modifier: Modifier, onShown: () -> Unit, onFailed: () -> Unit) {
    val now by rememberUpdatedState(clock)
    val shown by rememberUpdatedState(onShown)
    val failed by rememberUpdatedState(onFailed)
    val holder = remember(film) { arrayOfNulls<FilmThread>(1) }
    DisposableEffect(film) { onDispose { holder[0]?.finish(); holder[0] = null } }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            TextureView(context).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
                        fill(w, h)
                        holder[0] = FilmThread(context.applicationContext, film, Surface(texture), { now() }, { post { shown() } }, { post { failed() } }).also { it.start() }
                    }
                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) = fill(w, h)
                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { holder[0]?.finish(); return true }
                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                }
            }
        },
        update = { it.tag = film; if (it.width > 0) it.fill(it.width, it.height) },
    )
}

/** Fills the view from side to side and top to bottom, cutting off what is over, and turns the picture round if need be. */
private fun TextureView.fill(w: Int, h: Int) {
    val scale = fillScale(w.toFloat(), h.toFloat())
    setTransform(Matrix().apply { setScale(scale.first * if ((tag as? Film)?.mirrored == true) -1 else 1, scale.second, w / 2f, h / 2f) })
}

/** How much wider and higher than a [w] by [h] view the whole film is. */
internal fun fillScale(w: Float, h: Float): Pair<Float, Float> {
    val view = w / h
    return if (view < FILM_SHAPE) FILM_SHAPE / view to 1f else 1f to view / FILM_SHAPE
}

/** The films are 1600 by 720. Narrower than [NARROWEST] the toys at the sides would be cut off, so there the stage is made lower. */
const val FILM_SHAPE = 1600f / 720f
const val NARROWEST = 16f / 9f
