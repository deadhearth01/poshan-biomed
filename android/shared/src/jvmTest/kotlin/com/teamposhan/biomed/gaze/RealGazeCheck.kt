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

    private class Raw(
        val who: String, val x: Double, val y: Double, val matrix: FloatArray,
        val lx: FloatArray, val ly: FloatArray, val lz: FloatArray, val shifts: DoubleArray,
    )

    private fun load(file: File): List<Raw> = DataInputStream(file.inputStream().buffered(1 shl 20)).use { d ->
        List(d.readInt()) {
            val who = d.readUTF()
            val x = d.readFloat().toDouble()
            val y = d.readFloat().toDouble()
            val matrix = FloatArray(16) { d.readFloat() }
            val lx = FloatArray(478)
            val ly = FloatArray(478)
            val lz = FloatArray(478)
            for (i in 0 until 478) { lx[i] = d.readFloat(); ly[i] = d.readFloat(); lz[i] = d.readFloat() }
            val w = d.readInt()
            val h = d.readInt()
            val pixels = ByteArray(w * h).also { d.readFully(it) }
            val shifts = DoubleArray(2) { e ->
                val iris = EyeFeatures.eyes[e].third
                val r = (1..4).map { kotlin.math.hypot((lx[iris + it] - lx[iris]).toDouble(), (ly[iris + it] - ly[iris]).toDouble()) }.average()
                IrisEdge.shift({ px, py -> pixels[py * w + px].toInt() and 255 }, w, h, lx[iris].toDouble(), ly[iris].toDouble(), r)
            }
            Raw(who, x, y, matrix, lx, ly, lz, shifts)
        }
    }

    private class Shot(val who: String, val features: DoubleArray, val x: Double, val y: Double)

    /** The ways of measuring that are compared, from the plainest to the one the app uses. */
    private enum class Way(val label: String, val edge: Boolean, val shape: Boolean) {
        POINTS("face points only", false, false),
        EDGE("+ iris edge", true, false),
        SHAPE("+ whole-face eye position", true, true),
    }

    private fun measure(raw: List<Raw>, way: Way): List<Shot> = raw.groupBy { it.who }.flatMap { (_, sitting) ->
        val shape = FaceShape().apply { sitting.forEach { learn(it.lx, it.ly, it.lz, it.matrix) } }
        sitting.map { q ->
            val corners = if (way.shape) shape.corners(q.lx, q.ly) else null
            val seen = EyeFeatures.from(q.lx, q.ly, HeadAngles.fromMediaPipe(q.matrix)!!, q.shifts.takeIf { way.edge }, corners)
            Shot(q.who, seen!!.toArray(), q.x, q.y)
        }
    }

    @Test fun `accuracy on real people`() {
        val path = System.getenv("POSHAN_GAZE_DATA") ?: return
        val raw = load(File(path))
        val start = GazeModel.startingFor(EyeGeometry.adult)
        println("GAZE ${raw.size} photographs, ${raw.map { it.who }.distinct().size} sittings")
        println("GAZE measured with               looks   sideways   up-down   right side of the middle: 4-6 deg   7-10 deg")
        for (way in Way.entries) for (k in listOf(0, 5, 9, 25)) {
            val shots = measure(raw, way)
            val random = Random(1)
            val ex = ArrayList<Double>(); val ey = ArrayList<Double>()
            val near = ArrayList<Boolean>(); val far = ArrayList<Boolean>(); var refused = 0; var tries = 0
            for ((_, group) in shots.groupBy { it.who }) repeat(6) {
                val s = group.shuffled(random)
                val model = if (k == 0) start else {
                    start.calibrate(s.take(k).mapIndexed { i, q -> CalibrationLook(q.features, GazeAngles(q.x, q.y), i) })
                }
                tries++
                if (k > 0 && model.calibration.level == GazeModel.Level.NONE) { refused++; return@repeat }
                for (q in s.drop(k)) {
                    val a = model.angles(q.features)
                    ex += abs(a.x - q.x); ey += abs(a.y - q.y)
                    if (abs(q.x) in 4.0..6.0) near += a.x.sign == q.x.sign
                    if (abs(q.x) in 7.0..10.0) far += a.x.sign == q.x.sign
                }
            }
            fun share(l: List<Boolean>) = 100.0 * l.count { it } / l.size
            println("GAZE %-28s %5d   %6.2f    %6.2f    %30.0f%%  %8.0f%%   refused %d of %d".format(way.label, k, ex.average(), ey.average(), share(near), share(far), refused, tries))
            if (way == Way.SHAPE && k == 9) assertTrue(ex.average() < 2.5, "error ${ex.average()}")
        }
    }
}
