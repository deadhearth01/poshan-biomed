package com.teamposhan.biomed.gaze

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Where the corners of this person's eyes sit on their own head, learned while they are watched.
 *
 * Gaze is read from where the iris is between the two corners of the eye, so a corner that is
 * found half a pixel off moves the answer by a degree or more. A corner cannot really move on
 * the head, though. This keeps the average shape of the face, lays it over each picture using
 * some ninety points that expressions do not move, and so knows where the corners must be.
 *
 * That knowledge and the points found in the picture make different mistakes, so their average
 * beats either: on 15 real people it cut the sideways error from 3.35° to 3.09° before
 * calibration and from 2.49° to 2.34° after nine looks (tools/gaze-validation).
 */
class FaceShape {

    private val mean = Array(POINTS.size) { DoubleArray(3) }
    private var learned = 0

    /** Call when the face was lost or jumped: it may be someone else's now. */
    fun forget() {
        learned = 0
    }

    /**
     * Takes in one more picture.
     *
     * @param z depth from the face mesh, in the same units as [x]; smaller is nearer
     * @param matrix the pose from MediaPipe, packed column by column
     */
    fun learn(x: FloatArray, y: FloatArray, z: FloatArray, matrix: FloatArray) {
        if (x.size < 478 || z.size < 478 || matrix.size != 16) return
        var cx = 0.0
        var cy = 0.0
        var cz = 0.0
        for (i in RIGID) {
            cx += x[i]; cy += y[i]; cz += z[i]
        }
        cx /= RIGID.size; cy /= RIGID.size; cz /= RIGID.size
        var size = 0.0
        for (i in RIGID) {
            val dx = x[i] - cx
            val dy = y[i] - cy
            val dz = z[i] - cz
            size += dx * dx + dy * dy + dz * dz
        }
        size = sqrt(size)
        if (size < 1) return
        val scale = sqrt((matrix[0] * matrix[0] + matrix[1] * matrix[1] + matrix[2] * matrix[2]).toDouble())
        if (scale < 1e-6) return
        learned++
        // Older pictures fade, so a wrong start or a slow change is outgrown within seconds.
        val rate = max(1.0 / learned, 1.0 / MEMORY)
        for (k in POINTS.indices) {
            val i = POINTS[k]
            // Into the pose's axes, where up is positive and depth points at the viewer.
            val px = (x[i] - cx) / size
            val py = -(y[i] - cy) / size
            val pz = -(z[i] - cz) / size
            for (axis in 0..2) {
                val v = (px * matrix[axis * 4] + py * matrix[axis * 4 + 1] + pz * matrix[axis * 4 + 2]) / scale
                mean[k][axis] += (v - mean[k][axis]) * rate
            }
        }
    }

    /**
     * The corners of both eyes in this picture: left x, left y, right x, right y for each eye
     * in image order. The plain points until enough has been learned.
     */
    fun corners(x: FloatArray, y: FloatArray): FloatArray {
        val plain = FloatArray(8)
        EyeFeatures.eyes.forEachIndexed { e, (left, right, _) ->
            plain[e * 4] = x[left]; plain[e * 4 + 1] = y[left]
            plain[e * 4 + 2] = x[right]; plain[e * 4 + 3] = y[right]
        }
        if (learned < ENOUGH) return plain
        val pose = lay(x, y) ?: return plain
        val out = FloatArray(8)
        for (c in 0..3) {
            val p = mean[RIGID.size + c]
            for (axis in 0..1) {
                val expected = p[0] * pose[0][axis] + p[1] * pose[1][axis] + p[2] * pose[2][axis] + pose[3][axis]
                out[c * 2 + axis] = ((expected + plain[c * 2 + axis]) / 2).toFloat()
            }
        }
        return out
    }

    /** The scaling, turning and moving that best lays the average face over this picture. */
    private fun lay(x: FloatArray, y: FloatArray): Array<DoubleArray>? {
        val weight = DoubleArray(RIGID.size) { 1.0 }
        val off = DoubleArray(RIGID.size)
        var pose: Array<DoubleArray>? = null
        repeat(ROUNDS) {
            val a = Array(4) { DoubleArray(4) }
            val b = Array(4) { DoubleArray(2) }
            val row = DoubleArray(4)
            for (k in RIGID.indices) {
                row[0] = mean[k][0]; row[1] = mean[k][1]; row[2] = mean[k][2]; row[3] = 1.0
                val w = weight[k] * weight[k]
                for (i in 0..3) {
                    for (j in 0..3) a[i][j] += w * row[i] * row[j]
                    b[i][0] += w * row[i] * x[RIGID[k]]
                    b[i][1] += w * row[i] * y[RIGID[k]]
                }
            }
            for (i in 0..3) a[i][i] += 1e-9
            val p = Linear.solveSpd(a, b)
            pose = p
            for (k in RIGID.indices) {
                val m = mean[k]
                val ex = m[0] * p[0][0] + m[1] * p[1][0] + m[2] * p[2][0] + p[3][0] - x[RIGID[k]]
                val ey = m[0] * p[0][1] + m[1] * p[1][1] + m[2] * p[2][1] + p[3][1] - y[RIGID[k]]
                off[k] = sqrt(ex * ex + ey * ey)
            }
            // Points that disagree with the rest, a hand over the cheek say, count for less.
            val usual = 1.5 * off.sorted()[off.size / 2] + 1e-9
            for (k in weight.indices) weight[k] = 1 / sqrt(1 + (off[k] / usual) * (off[k] / usual))
        }
        return pose
    }

    private companion object {
        const val ENOUGH = 20
        const val MEMORY = 300
        const val ROUNDS = 4

        /** Bridge of the nose, forehead, temples and cheekbones: smiling and blinking leave them be. */
        val RIGID = intArrayOf(
            1, 4, 5, 195, 197, 6, 168, 8, 9, 151, 10, 108, 337, 69, 299, 104, 333, 68, 298, 71, 301, 21, 251, 54, 284,
            103, 332, 67, 297, 109, 338, 127, 356, 162, 389, 234, 454, 93, 323, 227, 447, 116, 345, 117, 346, 118, 347,
            119, 348, 120, 349, 121, 350, 47, 277, 114, 343, 188, 412, 122, 351, 193, 417, 45, 275, 51, 281, 3, 248,
            134, 363, 220, 440, 48, 278, 64, 294,
        )
        val POINTS = RIGID + EyeFeatures.eyes.flatMap { listOf(it.first, it.second) }.toIntArray()
    }
}
