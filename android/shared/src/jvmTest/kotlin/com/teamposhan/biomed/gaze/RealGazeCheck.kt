package com.teamposhan.biomed.gaze

import java.io.DataInputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.sign
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Measures the engine on real people. Runs only when POSHAN_GAZE_DATA points at the file
 * written by tools/gaze-validation/extract.py; the data's licence does not allow it in this
 * repository.
 */
class RealGazeCheck {

    private class Shot(val who: String, val features: DoubleArray, val plain: DoubleArray, val x: Double, val y: Double)

    private fun load(file: File): List<Shot> = DataInputStream(file.inputStream().buffered(1 shl 20)).use { d ->
        List(d.readInt()) {
            val who = d.readUTF()
            val x = d.readFloat().toDouble()
            val y = d.readFloat().toDouble()
            val matrix = FloatArray(16) { d.readFloat() }
            val lx = FloatArray(478)
            val ly = FloatArray(478)
            for (i in 0 until 478) { lx[i] = d.readFloat(); ly[i] = d.readFloat() }
            val w = d.readInt()
            val h = d.readInt()
            val pixels = ByteArray(w * h).also { d.readFully(it) }
            val head = HeadAngles.fromMediaPipe(matrix)!!
            val shifts = DoubleArray(2) { e ->
                val iris = EyeFeatures.eyes[e].third
                val r = (1..4).map { kotlin.math.hypot((lx[iris + it] - lx[iris]).toDouble(), (ly[iris + it] - ly[iris]).toDouble()) }.average()
                IrisEdge.shift({ px, py -> pixels[py * w + px].toInt() and 255 }, w, h, lx[iris].toDouble(), ly[iris].toDouble(), r)
            }
            Shot(who, EyeFeatures.from(lx, ly, head, shifts)!!.toArray(), EyeFeatures.from(lx, ly, head)!!.toArray(), x, y)
        }
    }

    @Test fun `accuracy on real people`() {
        val path = System.getenv("POSHAN_GAZE_DATA") ?: return
        val shots = load(File(path))
        val start = GazeModel.startingFor(EyeGeometry.adult)
        val random = Random(1)
        println("GAZE looks  error-x error-y  side@4-6  side@7-10   (${shots.size} photos, ${shots.map { it.who }.distinct().size} sittings)")
        for (edge in listOf(false, true)) for (k in listOf(0, 5, 9, 15, 25)) {
            val ex = ArrayList<Double>(); val ey = ArrayList<Double>(); val near = ArrayList<Boolean>(); val far = ArrayList<Boolean>(); var none = 0; var all = 0
            for ((_, group) in shots.groupBy { it.who }) repeat(6) {
                val s = group.shuffled(random)
                fun f(q: Shot) = if (edge) q.features else q.plain
                val model = if (k == 0) start else start.calibrate(s.take(k).mapIndexed { i, q -> CalibrationLook(f(q), GazeAngles(q.x, q.y), i) })
                all++; if (k > 0 && model.calibration.level == GazeModel.Level.NONE) { none++; return@repeat }
                for (q in s.drop(k)) {
                    val a = model.angles(f(q)); ex += abs(a.x - q.x); ey += abs(a.y - q.y)
                    if (abs(q.x) in 4.0..6.0) near += a.x.sign == q.x.sign
                    if (abs(q.x) in 7.0..10.0) far += a.x.sign == q.x.sign
                }
            }
            println("GAZE %4d%s  %5.2f  %5.2f   %4.0f%%     %4.0f%%   calibration refused %d of %d".format(k, if (edge) " +edge" else "      ", ex.average(), ey.average(), 100.0 * near.count { it } / near.size, 100.0 * far.count { it } / far.size, none, all))
            if (edge && k == 25) assertTrue(ex.average() < 2.6, "error ${ex.average()}")
        }
    }
}
