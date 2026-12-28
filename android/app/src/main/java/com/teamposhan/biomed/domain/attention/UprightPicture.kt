package com.teamposhan.biomed.domain.attention

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.max

/**
 * The camera's picture seen the right way up and mirrored like a mirror, so that right in the
 * picture is right on the screen.
 *
 * The full picture is never turned as a whole, which would take longer than finding the face
 * in it. Only what is asked for is: a small copy for the face model, and the eyes at full size.
 */
internal class UprightPicture(private val source: Bitmap, degrees: Int) {
    private val turn = ((degrees % 360) + 360) % 360
    val width = if (turn % 180 == 0) source.width else source.height
    val height = if (turn % 180 == 0) source.height else source.width

    /** Moves the source so that the upright picture's [left], [top] lands at 0, 0, enlarged by [scale]. */
    private fun aim(left: Float, top: Float, scale: Float) = Matrix().apply {
        postTranslate(-source.width / 2f, -source.height / 2f)
        postRotate(turn.toFloat())
        postScale(-1f, 1f)
        postTranslate(width / 2f - left, height / 2f - top)
        postScale(scale, scale)
    }

    /** The whole picture, no longer than [longest] pixels on its longer side. Uses [reuse] if it fits. */
    fun shrunk(longest: Int, reuse: Bitmap?): Bitmap {
        val scale = (longest.toFloat() / max(width, height)).coerceAtMost(1f)
        val w = (width * scale).toInt()
        val h = (height * scale).toInt()
        val target = reuse?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(target).drawBitmap(source, aim(0f, 0f, scale), smooth)
        return target
    }

    /** A part of the picture around [cx], [cy], reaching [half] to each side, as a picture of its own. */
    fun enlarged(cx: Float, cy: Float, half: Float, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(source, aim(cx - half, cy - half * h / w, w / (2 * half)), smooth)
        return out
    }

    /**
     * Copies the brightness of a block into [into], row by row. Red counts most, because it is
     * in red light that a brown iris differs most from the white of the eye.
     */
    fun brightness(x0: Int, y0: Int, w: Int, h: Int, into: IntArray) {
        // A block stays a block under quarter turns, so one reading covers it, and one step
        // to the right in the upright picture is always the same step in the source.
        val ax = sourceX(x0, y0)
        val ay = sourceY(x0, y0)
        val bx = sourceX(x0 + w - 1, y0 + h - 1)
        val by = sourceY(x0 + w - 1, y0 + h - 1)
        val left = minOf(ax, bx)
        val top = minOf(ay, by)
        val across = abs(ax - bx) + 1
        if (block.size < w * h) block = IntArray(w * h)
        source.getPixels(block, 0, across, left, top, across, abs(ay - by) + 1)
        val start = (ay - top) * across + ax - left
        val stepX = (sourceY(x0 + 1, y0) - ay) * across + sourceX(x0 + 1, y0) - ax
        val stepY = (sourceY(x0, y0 + 1) - ay) * across + sourceX(x0, y0 + 1) - ax
        for (y in 0 until h) {
            var i = start + y * stepY
            for (x in 0 until w) {
                val c = block[i]
                into[y * w + x] = ((c shr 16 and 255) * 6 + (c shr 8 and 255) * 4) / 10
                i += stepX
            }
        }
    }

    private fun sourceX(x: Int, y: Int) = when (turn) {
        90 -> y
        180 -> x
        270 -> source.width - 1 - y
        else -> width - 1 - x
    }

    private fun sourceY(x: Int, y: Int) = when (turn) {
        90 -> x
        180 -> source.height - 1 - y
        270 -> source.height - 1 - x
        else -> y
    }

    private companion object {
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        /** Only the camera's own thread reads eyes. */
        var block = IntArray(0)
    }
}
