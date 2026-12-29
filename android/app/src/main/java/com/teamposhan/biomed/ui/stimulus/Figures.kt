package com.teamposhan.biomed.ui.stimulus

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.gaze.ScreenPoint
import com.teamposhan.biomed.gaze.Side
import kotlin.math.roundToInt

/** The loose figures, each a sheet of pictures that go round without a jump, and the still meadow behind them. */
class Figures(private val sheets: List<Sheet>, private val meadow: ImageBitmap) {
    class Sheet(val picture: ImageBitmap, val kind: Kind) {
        val cell get() = picture.width / kind.columns
    }

    /**
     * @param perSecond pictures a second; a ball that spun as fast as wings beat would be a blur
     * @param middle where in its picture the eyes rest on it
     */
    enum class Kind(val file: String, val columns: Int, val count: Int, val perSecond: Int, val middle: Offset) {
        BUTTERFLY("butterfly", 4, 16, 22, Offset(0.5f, 0.45f)),
        FISH("fish", 4, 16, 16, Offset(0.45f, 0.5f)),
        DUCK("duck", 4, 16, 15, Offset(0.45f, 0.47f)),
        BIRD("bird", 4, 16, 15, Offset(0.5f, 0.47f)),
        BALL("ball", 4, 16, 14, Offset(0.5f, 0.5f)),
        GAJU("gaju", 6, 24, 15, Offset(0.45f, 0.55f)),
    }

    fun DrawScope.meadow() {
        val s = maxOf(size.width / meadow.width, size.height / meadow.height)
        val w = (size.width / s).roundToInt().coerceAtMost(meadow.width)
        val h = (size.height / s).roundToInt().coerceAtMost(meadow.height)
        drawImage(meadow, IntOffset((meadow.width - w) / 2, (meadow.height - h) / 2), IntSize(w, h), dstSize = IntSize(size.width.roundToInt() + 1, size.height.roundToInt() + 1))
        // Paler than the figures, so that nothing in it calls the eye.
        drawRect(Color.White.copy(alpha = 0.30f))
    }

    /** @param height of the whole picture; the figure fills most of it */
    fun DrawScope.figure(which: Int, t: Float, at: Offset, height: Float, degrees: Float = 0f, mirrored: Boolean = false) {
        val sheet = sheets[which.mod(sheets.size)]
        val n = (t * sheet.kind.perSecond).toInt().mod(sheet.kind.count)
        val c = sheet.cell
        val m = sheet.kind.middle
        withTransform({
            translate(at.x, at.y)
            rotate(degrees, Offset.Zero)
            scale(if (mirrored) -1f else 1f, 1f, Offset.Zero)
        }) {
            drawImage(
                sheet.picture, IntOffset(n % sheet.kind.columns * c, n / sheet.kind.columns * c), IntSize(c, c),
                IntOffset((-m.x * height).roundToInt(), (-m.y * height).roundToInt()), IntSize(height.roundToInt(), height.roundToInt()),
            )
        }
    }

    /** Draws a scene that has no film; true if it did. */
    fun DrawScope.scene(scene: Scene, tMs: Long): Boolean {
        val t = tMs / 1_000f
        val h = size.height
        fun place(p: ScreenPoint) = Offset(p.x.toFloat() * size.width, p.y.toFloat() * h)
        when (scene) {
            // Comes large, to be noticed, and then draws together, so that the eyes end on one small place.
            is Scene.Point -> { meadow(); figure(scene.id, t, place(scene.at), h * (0.12f + 0.36f * spring(t, 0f, 0.5f)) * (1f - 0.48f * ease(t, 0.7f, 1.7f)) * (1f + 0.05f * wave(t, 2f)), 5f * wave(t, 1.3f)) }
            is Scene.Getter -> { meadow(); figure(scene.look + 2, t, center + Offset(0f, h * 0.02f * wave(t, 1.7f)), h * (0.2f + 0.56f * spring(t, 0f, 0.45f)) * (1f + 0.09f * wave(t, 1.6f)), 9f * wave(t, 1.1f)) }
            is Scene.Glide -> {
                meadow()
                val ahead = scene.at(tMs + 60).x - scene.at(tMs).x
                figure(Kind.BUTTERFLY.ordinal, t, place(scene.at(tMs)), h * 0.34f, if (ahead >= 0) 10f else -10f)
            }
            is Scene.Shift -> {
                meadow()
                figure(Kind.BALL.ordinal, t, center, h * (0.44f + 0.04f * wave(t, 0.8f)))
                val since = t - Scene.Shift.APPEARS_AT_MS / 1_000f
                if (since >= 0) {
                    val x = if (scene.to == Side.LEFT) 0.11f else 0.89f
                    figure(Kind.BIRD.ordinal, since, Offset(size.width * x, h * (0.5f + 0.05f * wave(since, 1.2f))), h * 0.46f * spring(since, 0f, 0.35f), 6f * wave(since, 1.2f), mirrored = scene.to == Side.RIGHT)
                }
            }
            else -> return false
        }
        return true
    }

    companion object {
        /** Null when a picture is missing or there is no room for it: the scenes are then drawn as before. */
        fun load(context: Context, small: Boolean): Figures? = runCatching {
            val options = BitmapFactory.Options().apply { inSampleSize = if (small) 2 else 1 }
            fun picture(name: String) = context.assets.open("figures/$name.webp").use { BitmapFactory.decodeStream(it, null, options) }!!.asImageBitmap()
            Figures(Kind.entries.map { Sheet(picture(it.file), it) }, picture("meadow"))
        }.getOrNull()
    }
}
