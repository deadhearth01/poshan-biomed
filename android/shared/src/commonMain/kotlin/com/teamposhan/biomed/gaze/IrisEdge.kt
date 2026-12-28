package com.teamposhan.biomed.gaze

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Finds the sideways position of the iris from the picture itself.
 *
 * The face mesh gives an iris centre from a small neural network. This gives a second,
 * independent one from the pixels, by looking for the ring where dark iris turns to white of
 * the eye — the idea behind iris-recognition cameras (Daugman's integro-differential
 * operator). Only the left and right sides of the ring are used, because the eyelids hide the
 * top and bottom. The two estimates make different mistakes, so their average beats either:
 * on 15 real people it cut the error from 2.7° to 2.4° (tools/gaze-validation).
 *
 * It follows the iris and not the pupil. In ordinary light the pupil of a dark brown eye
 * cannot be seen by a phone camera, and its centre is the iris centre to within half a degree.
 */
object IrisEdge {

    /** Brightness of a pixel, 0–255. Red light separates brown iris from white best. */
    fun interface Luma {
        fun at(x: Int, y: Int): Int
    }

    private const val ARC = 11
    private val angles = DoubleArray(ARC * 2) { i ->
        val side = if (i < ARC) 0.0 else PI
        side + (-40.0 + 80.0 * (i % ARC) / (ARC - 1)) * PI / 180
    }
    private val cosA = DoubleArray(angles.size) { cos(angles[it]) }
    private val sinA = DoubleArray(angles.size) { sin(angles[it]) }
    private val scales = doubleArrayOf(0.85, 0.92, 1.0, 1.08, 1.16)
    private const val STEPS = 13

    /**
     * @param cx iris centre and [radius] in pixels, as the face mesh reports them
     * @return how far to move the centre sideways, in pixels; already halved, being the
     *   average of the two estimates
     */
    fun shift(image: Luma, width: Int, height: Int, cx: Double, cy: Double, radius: Double): Double {
        if (radius < 3) return 0.0
        val d = max(1.0, 0.12 * radius)
        val step = 0.05 * radius
        val scores = Array(STEPS) { DoubleArray(scales.size) }
        var best = Double.NEGATIVE_INFINITY
        var bi = STEPS / 2
        var bj = 2
        for (i in 0 until STEPS) for (j in scales.indices) {
            val x = cx + (i - STEPS / 2) * step
            val r = radius * scales[j]
            var left = 0.0
            var right = 0.0
            for (k in angles.indices) {
                val out = sample(image, width, height, x + (r + d) * cosA[k], cy + (r + d) * sinA[k])
                val inn = sample(image, width, height, x + (r - d) * cosA[k], cy + (r - d) * sinA[k])
                if (k < ARC) right += out - inn else left += out - inn
            }
            // The weaker side counts most: a real iris has an edge on both.
            val s = min(left, right) / ARC + 0.25 * (left + right) / ARC
            scores[i][j] = s
            if (s > best) {
                best = s
                bi = i
                bj = j
            }
        }
        // No visible edge — a closed or shaded eye. Leave the mesh's answer alone.
        if (best < 8) return 0.0
        var offset = (bi - STEPS / 2).toDouble()
        if (bi in 1 until STEPS - 1) {
            val a = scores[bi - 1][bj]
            val b = scores[bi][bj]
            val c = scores[bi + 1][bj]
            val den = a - 2 * b + c
            if (abs(den) > 1e-6) offset += (0.5 * (a - c) / den).coerceIn(-0.5, 0.5)
        }
        return offset * step / 2
    }

    private fun sample(image: Luma, w: Int, h: Int, x: Double, y: Double): Double {
        val px = x.coerceIn(0.0, w - 1.001)
        val py = y.coerceIn(0.0, h - 1.001)
        val x0 = px.toInt()
        val y0 = py.toInt()
        val fx = px - x0
        val fy = py - y0
        val top = image.at(x0, y0) * (1 - fx) + image.at(x0 + 1, y0) * fx
        val bottom = image.at(x0, y0 + 1) * (1 - fx) + image.at(x0 + 1, y0 + 1) * fx
        return top * (1 - fy) + bottom * fy
    }
}
