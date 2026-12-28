package com.teamposhan.biomed.gaze

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The size and shape of a child's eye, and what a camera would see of it.
 *
 * This is where gaze estimation starts for a child nothing is known about yet. It is worked
 * out from anatomy — a ball turning behind two eye corners that sit in front of it — and not
 * learned from anyone's photographs, so it carries no dataset's licence or bias. Checked
 * against 15 real people it predicts the two weights that matter as 161 and 39, where a
 * regression on the people themselves gives 186 and 44.
 */
class EyeGeometry(
    /** Between the pupils. */
    val ipd: Double,
    /** Corner to corner of one eye. */
    val eyeWidth: Double,
    /** From the point the eye turns around to the iris. */
    val turnRadius: Double,
    /** How far in front of that point the corners sit. */
    val cornerDepth: Double,
) {
    /** What the camera sees when an eye of this shape looks along [gazeX], [gazeY] (radians). */
    fun observe(gazeX: Double, gazeY: Double, head: HeadAngles, distance: Double): DoubleArray {
        val r = Rotation(-head.yaw, head.pitch)
        val gx = sin(gazeX) * cos(gazeY)
        val gy = sin(gazeY)
        val gz = -cos(gazeX) * cos(gazeY)
        // How far down the eye is turned within the head, which the eyelids follow.
        val down = asin(r.inverseY(gx, gy, gz).coerceIn(-1.0, 1.0))
        val sum = DoubleArray(4)
        for (side in intArrayOf(-1, 1)) {
            val cx = side * ipd / 2
            fun seen(px: Double, py: Double, pz: Double): DoubleArray {
                val p = r.apply(px, py, pz)
                val z = p[2] + distance
                return doubleArrayOf(p[0] / z, p[1] / z)
            }
            val a = seen(cx - eyeWidth / 2, 0.0, -cornerDepth)
            val b = seen(cx + eyeWidth / 2, 0.0, -cornerDepth)
            val c = r.apply(cx, 0.0, 0.0)
            val iz = c[2] + distance + turnRadius * gz
            val iris = doubleArrayOf((c[0] + turnRadius * gx) / iz, (c[1] + turnRadius * gy) / iz)
            val scale = eyeWidth / ADULT_WIDTH
            val up = seen(cx, -4.6 * scale + turnRadius * sin(down) * 0.85, -cornerDepth - 1.5 * scale)
            val low = seen(cx, 5.0 * scale + turnRadius * sin(down) * 0.35, -cornerDepth - 1.5 * scale)
            val ex = b[0] - a[0]
            val ey = b[1] - a[1]
            val w2 = ex * ex + ey * ey
            val mx = (a[0] + b[0]) / 2
            val my = (a[1] + b[1]) / 2
            fun along(p: DoubleArray) = ((p[0] - mx) * ex + (p[1] - my) * ey) / w2
            fun across(p: DoubleArray) = ((p[1] - my) * ex - (p[0] - mx) * ey) / w2
            sum[0] += along(iris) / 2
            sum[1] += across(iris) / 2
            sum[2] += across(up) / 2
            sum[3] += (across(low) - across(up)) / 2
        }
        return doubleArrayOf(sum[0], sum[1], sum[2], sum[3], head.yaw, head.pitch)
    }

    /**
     * The starting model: the straight-line rule that best turns [EyeFeatures] into an angle,
     * over gaze and head directions a child in front of a phone could have, given how noisy
     * the measurements are. Rows are a constant and then the features; columns are the angle
     * across and down, in degrees.
     */
    fun startingModel(): Array<DoubleArray> {
        val random = Random(7)
        val p = EyeFeatures.COUNT + 1
        val xtx = Array(p) { DoubleArray(p) }
        val xty = Array(p) { DoubleArray(2) }
        repeat(SAMPLES) {
            val gazeX = random.gaussian() * GAZE_SPREAD
            val gazeY = random.gaussian() * GAZE_SPREAD
            val head = HeadAngles(random.gaussian() * HEAD_SPREAD, random.gaussian() * HEAD_SPREAD, 0.0)
            val seen = observe(gazeX, gazeY, head, distance = 400.0)
            val row = DoubleArray(p) { i -> if (i == 0) 1.0 else seen[i - 1] + random.gaussian() * NOISE[i - 1] }
            for (i in 0 until p) {
                for (j in 0 until p) xtx[i][j] += row[i] * row[j]
                xty[i][0] += row[i] * gazeX * 180 / PI
                xty[i][1] += row[i] * gazeY * 180 / PI
            }
        }
        return Linear.solveSpd(xtx, xty)
    }

    private class Rotation(yaw: Double, pitch: Double) {
        private val cy = cos(yaw)
        private val sy = sin(yaw)
        private val cp = cos(pitch)
        private val sp = sin(pitch)
        fun apply(x: Double, y: Double, z: Double): DoubleArray {
            val y1 = cp * y - sp * z
            val z1 = sp * y + cp * z
            return doubleArrayOf(cy * x + sy * z1, y1, -sy * x + cy * z1)
        }

        /** The vertical part of a direction, seen from inside the head. */
        fun inverseY(x: Double, y: Double, z: Double): Double = cp * y + sp * (sy * x + cy * z)
    }

    companion object {
        private const val ADULT_WIDTH = 30.0
        private const val SAMPLES = 4000
        private const val GAZE_SPREAD = 12 * PI / 180
        private const val HEAD_SPREAD = 9 * PI / 180

        /** Frame-to-frame uncertainty of each feature, which decides how far each is trusted. */
        private val NOISE = doubleArrayOf(0.012, 0.016, 0.014, 0.02, 0.035, 0.12)

        val adult = EyeGeometry(ipd = 62.0, eyeWidth = 30.0, turnRadius = 10.5, cornerDepth = 8.0)

        // months, gap between pupils (MacLachlan & Howland 2002), eye width, turning radius
        // (scaled from the eye's length, which is most of its adult size by two).
        private val growth = arrayOf(
            doubleArrayOf(0.0, 40.0, 18.5, 7.5),
            doubleArrayOf(6.0, 43.5, 21.5, 8.5),
            doubleArrayOf(12.0, 46.5, 23.5, 9.0),
            doubleArrayOf(24.0, 47.5, 24.3, 9.4),
            doubleArrayOf(36.0, 49.5, 25.0, 9.6),
            doubleArrayOf(60.0, 52.5, 26.5, 9.9),
        )

        fun forAge(ageMonths: Double): EyeGeometry {
            val a = ageMonths.coerceIn(0.0, 60.0)
            val i = growth.indexOfLast { it[0] <= a }.coerceAtMost(growth.size - 2)
            val t = (a - growth[i][0]) / (growth[i + 1][0] - growth[i][0])
            fun at(k: Int) = growth[i][k] + t * (growth[i + 1][k] - growth[i][k])
            return EyeGeometry(at(1), at(2), at(3), cornerDepth = adult.cornerDepth * at(3) / adult.turnRadius)
        }
    }
}

internal fun Random.gaussian(): Double {
    var u: Double
    var v: Double
    var s: Double
    do {
        u = nextDouble() * 2 - 1
        v = nextDouble() * 2 - 1
        s = hypot(u, v)
    } while (s >= 1.0 || s == 0.0)
    val q = s * s
    return u * sqrt(-2 * ln(q) / q)
}
