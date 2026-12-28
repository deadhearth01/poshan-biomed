package com.teamposhan.biomed.gaze

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Conventions used everywhere in this package.
 *
 * Images are upright and mirrored, as the child sees themselves on screen, so **right in the
 * image is right on the screen**. x grows to the right and y grows downwards. Angles are
 * positive to the right and downwards. Lengths are millimetres unless a name says otherwise.
 */

/** Head rotation in radians: [yaw] positive to the screen's right, [pitch] positive downwards. */
data class HeadAngles(val yaw: Double, val pitch: Double, val roll: Double) {
    val yawDeg get() = yaw * 180 / PI
    val pitchDeg get() = pitch * 180 / PI

    companion object {
        /**
         * From MediaPipe's facial transformation matrix, which is packed column by column in a
         * space with y up and z towards the viewer. The third column is where the face points.
         */
        fun fromMediaPipe(m: FloatArray): HeadAngles? {
            if (m.size != 16) return null
            val down = (-m[9]).coerceIn(-1f, 1f)
            // Looking almost straight up or down, turning and tilting cannot be told apart.
            if (down > 0.99f || down < -0.99f) return null
            return HeadAngles(
                yaw = atan2(m[8], m[10]).toDouble(),
                pitch = asin(down).toDouble(),
                roll = atan2(m[1], m[5]).toDouble(),
            )
        }
    }
}

/**
 * What one camera frame says about the eyes, before anything is known about this child.
 *
 * The iris positions are measured in each eye's own frame — along the line between its
 * corners, as a share of that length — so a tilted head or a child who leans in does not look
 * like an eye movement.
 */
class EyeFeatures(
    /** Iris centre along and across the eye, averaged over both eyes; 0 is the middle. */
    val h: Double,
    val v: Double,
    /** Upper eyelid height. It follows the eye down, and is steadier than the iris vertically. */
    val lid: Double,
    val aperture: Double,
    val head: HeadAngles,
) {
    fun toArray(): DoubleArray = doubleArrayOf(h, v, lid, aperture, head.yaw, head.pitch)

    companion object {
        const val COUNT = 6
        private const val R_OUT = 33
        private const val R_IN = 133
        private const val R_IRIS = 468
        private const val R_UP = 159
        private const val R_LOW = 145
        private const val L_IN = 362
        private const val L_OUT = 263
        private const val L_IRIS = 473
        private const val L_UP = 386
        private const val L_LOW = 374

        /** The two eyes as (left corner, right corner, iris centre) landmark indices, in image order. */
        val eyes: List<Triple<Int, Int, Int>> = listOf(Triple(R_OUT, R_IN, R_IRIS), Triple(L_IN, L_OUT, L_IRIS))

        /**
         * @param x landmark positions in pixels, 478 points of the MediaPipe face mesh
         * @param edgeShift sideways correction of each iris centre in pixels, from [IrisEdge]
         * @param corners steadier eye corners, from [FaceShape.corners]
         * @return null when the eyes are too small or too squeezed to measure
         */
        fun from(
            x: FloatArray, y: FloatArray, head: HeadAngles, edgeShift: DoubleArray? = null, corners: FloatArray? = null,
        ): EyeFeatures? {
            if (x.size < 478 || y.size < 478) return null
            val at = corners ?: floatArrayOf(
                x[R_OUT], y[R_OUT], x[R_IN], y[R_IN], x[L_IN], y[L_IN], x[L_OUT], y[L_OUT],
            )
            val a = eye(x, y, at, 0, R_IRIS, R_UP, R_LOW, edgeShift?.get(0) ?: 0.0) ?: return null
            val b = eye(x, y, at, 4, L_IRIS, L_UP, L_LOW, edgeShift?.get(1) ?: 0.0) ?: return null
            return EyeFeatures(
                h = (a[0] + b[0]) / 2,
                v = (a[1] + b[1]) / 2,
                lid = (a[2] + b[2]) / 2,
                aperture = (a[3] + b[3]) / 2,
                head = head,
            )
        }

        private fun eye(
            x: FloatArray, y: FloatArray, corner: FloatArray, c: Int, iris: Int, up: Int, low: Int, shift: Double,
        ): DoubleArray? {
            val ex = (corner[c + 2] - corner[c]).toDouble()
            val ey = (corner[c + 3] - corner[c + 1]).toDouble()
            val w = hypot(ex, ey)
            if (w < MIN_EYE_PX) return null
            val mx = (corner[c] + corner[c + 2]) / 2.0
            val my = (corner[c + 1] + corner[c + 3]) / 2.0
            fun along(px: Double, py: Double) = ((px - mx) * ex + (py - my) * ey) / (w * w)
            fun across(px: Double, py: Double) = ((py - my) * ex - (px - mx) * ey) / (w * w)
            val ix = x[iris] + shift
            val lidUp = across(x[up].toDouble(), y[up].toDouble())
            return doubleArrayOf(
                along(ix, y[iris].toDouble()),
                across(ix, y[iris].toDouble()),
                lidUp,
                across(x[low].toDouble(), y[low].toDouble()) - lidUp,
            )
        }

        /** Below this an iris step is a fraction of a pixel and the numbers are noise. */
        private const val MIN_EYE_PX = 14.0
    }
}

/** Where the eyes are relative to the camera, in millimetres. */
data class EyePosition(val x: Double, val y: Double, val distance: Double) {
    companion object {
        /**
         * Distance from the size of the face: how many pixels the known gap between the eyes
         * covers. A turned head brings the eyes closer together in the picture, so that is undone.
         *
         * @param focalPx the camera's focal length in pixels of this image
         */
        fun from(
            x: FloatArray, y: FloatArray, width: Int, height: Int, head: HeadAngles, ipdMm: Double, focalPx: Double,
        ): EyePosition? {
            val (a, b) = EyeFeatures.eyes.map { it.third }
            val gap = hypot((x[a] - x[b]).toDouble(), (y[a] - y[b]).toDouble()) / cos(head.yaw).coerceAtLeast(0.5)
            if (gap < 10 || focalPx <= 0) return null
            val z = focalPx * ipdMm / gap
            if (z !in 120.0..1500.0) return null
            return EyePosition(
                x = ((x[a] + x[b]) / 2.0 - width / 2.0) / focalPx * z,
                y = ((y[a] + y[b]) / 2.0 - height / 2.0) / focalPx * z,
                distance = z,
            )
        }
    }
}
