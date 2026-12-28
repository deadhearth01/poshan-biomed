package com.teamposhan.biomed.gaze

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.tan

/** Direction of gaze from the camera's viewpoint, in degrees: right and down are positive. */
data class GazeAngles(val x: Double, val y: Double)

/** A place on the screen; (0,0) is the top left corner and (1,1) the bottom right. */
data class ScreenPoint(val x: Double, val y: Double)

/** The screen's real size and where its camera is, measured from the top left corner in mm. */
data class ScreenGeometry(val widthMm: Double, val heightMm: Double, val cameraX: Double, val cameraY: Double) {

    /** The direction from [eyes] to a place on the screen. */
    fun angleTo(point: ScreenPoint, eyes: EyePosition) = GazeAngles(
        atan2(point.x * widthMm - cameraX - eyes.x, eyes.distance) * 180 / PI,
        atan2(point.y * heightMm - cameraY - eyes.y, eyes.distance) * 180 / PI,
    )

    /** Where a line of sight from [eyes] meets the screen. May lie outside 0..1. */
    fun pointAt(angles: GazeAngles, eyes: EyePosition) = ScreenPoint(
        (cameraX + eyes.x + eyes.distance * tan(angles.x.coerceIn(-70.0, 70.0) * PI / 180)) / widthMm,
        (cameraY + eyes.y + eyes.distance * tan(angles.y.coerceIn(-70.0, 70.0) * PI / 180)) / heightMm,
    )
}

/** One look at something whose place was known: what the camera saw, and the true direction. */
class CalibrationLook(val features: DoubleArray, val target: GazeAngles, val targetId: Int)

/**
 * Turns eye features into a direction, for one child.
 *
 * Starts as [EyeGeometry.startingModel] and is adjusted to the child by [calibrate]. Google's
 * phone study found that this step matters more than anything else: about 30 seconds of it
 * cut the error from 1.92 cm to 0.46 cm (Valliappan et al., Nature Communications 2020).
 */
class GazeModel private constructor(
    private val constant: DoubleArray,
    private val weights: Array<DoubleArray>,
    val calibration: Calibration,
) {
    /** How far this child's calibration can be trusted. */
    data class Calibration(
        val level: Level,
        /** Average miss, sideways and vertically, on looks the fit had not seen. Degrees. */
        val errorX: Double?,
        val errorY: Double?,
        /** How closely the eyes went with the targets before any fitting; 1 is perfectly. */
        val followed: Double?,
        val looksUsed: Int,
        val looksRejected: Int,
    )

    enum class Level {
        /** Good enough to say which part of the screen was looked at. */
        FULL,

        /** Good enough for left against right only. */
        SIDES,

        /** The child did not look at the targets, or could not be seen well enough. */
        NONE,
    }

    fun angles(features: DoubleArray): GazeAngles {
        var x = constant[0]
        var y = constant[1]
        for (i in features.indices) {
            x += features[i] * weights[i][0]
            y += features[i] * weights[i][1]
        }
        return GazeAngles(x, y)
    }

    fun angles(features: EyeFeatures) = angles(features.toArray())

    /**
     * Adjusts this model to one child.
     *
     * Anatomy says roughly how each feature turns into an angle; the looks say how this child
     * differs. The fit weighs the two, so five looks nudge the model where a plain regression
     * would swing wildly, and fifty reshape it.
     */
    fun calibrate(looks: List<CalibrationLook>): GazeModel {
        val followed = correlation(looks.map { angles(it.features).x }, looks.map { it.target.x })
        val kept = withoutStrayLooks(looks)
        val rejected = looks.size - kept.size
        val sides = kept.count { it.target.x < centre(kept) - 2 } to kept.count { it.target.x > centre(kept) + 2 }
        val seenBothSides = sides.first > 0 && sides.second > 0
        if (kept.size < MIN_LOOKS || !seenBothSides || followed == null || followed < FOLLOWED) {
            return GazeModel(constant, weights, Calibration(Level.NONE, null, null, followed, 0, looks.size))
        }
        val fitted = fit(kept)
        // Judged on looks at targets the fit had not been shown, never on its own homework.
        val misses = kept.map { it.targetId }.distinct().flatMap { id ->
            val rest = kept.filter { it.targetId != id }
            if (rest.size < MIN_LOOKS - 1) return@flatMap emptyList()
            val trial = GazeModel(rest.let(::fit).first, rest.let(::fit).second, calibration)
            kept.filter { it.targetId == id }.map { look ->
                val a = trial.angles(look.features)
                GazeAngles(abs(a.x - look.target.x), abs(a.y - look.target.y))
            }
        }
        val errorX = misses.map { it.x }.average().takeIf { !it.isNaN() }
        val errorY = misses.map { it.y }.average().takeIf { !it.isNaN() }
        val level = when {
            errorX == null -> Level.NONE
            followed >= 0.7 && errorX <= FULL_ERROR -> Level.FULL
            errorX <= SIDES_ERROR -> Level.SIDES
            else -> Level.NONE
        }
        return GazeModel(
            if (level == Level.NONE) constant else fitted.first,
            if (level == Level.NONE) weights else fitted.second,
            Calibration(level, errorX, errorY, followed, kept.size, rejected),
        )
    }

    private fun centre(looks: List<CalibrationLook>) = looks.map { it.target.x }.let { (it.min() + it.max()) / 2 }

    /** Children glance away. A look far from where all the others agree is not a look at the target. */
    private fun withoutStrayLooks(looks: List<CalibrationLook>): List<CalibrationLook> {
        if (looks.size < 4) return looks
        val gapX = looks.map { it.target.x - angles(it.features).x }
        val gapY = looks.map { it.target.y - angles(it.features).y }
        val mx = median(gapX)
        val my = median(gapY)
        val spreadX = max(2.0, 1.4826 * median(gapX.map { abs(it - mx) }))
        val spreadY = max(3.0, 1.4826 * median(gapY.map { abs(it - my) }))
        return looks.filterIndexed { i, _ -> abs(gapX[i] - mx) <= 2.5 * spreadX && abs(gapY[i] - my) <= 3 * spreadY }
    }

    private fun fit(looks: List<CalibrationLook>): Pair<DoubleArray, Array<DoubleArray>> {
        val p = EyeFeatures.COUNT
        val mean = DoubleArray(p) { i -> looks.sumOf { it.features[i] } / looks.size }
        val a = Array(p) { DoubleArray(p) }
        val b = Array(p) { DoubleArray(2) }
        // What the starting model leaves unexplained, once its constant is free to move.
        val left = looks.map { look ->
            var x = look.target.x
            var y = look.target.y
            for (i in 0 until p) {
                x -= (look.features[i] - mean[i]) * weights[i][0]
                y -= (look.features[i] - mean[i]) * weights[i][1]
            }
            doubleArrayOf(x, y)
        }
        val base = DoubleArray(2) { c -> left.sumOf { it[c] } / left.size }
        looks.forEachIndexed { n, look ->
            for (i in 0 until p) {
                val di = look.features[i] - mean[i]
                for (j in 0 until p) a[i][j] += di * (look.features[j] - mean[j]) / NOISE2
                for (c in 0..1) b[i][c] += di * (left[n][c] - base[c]) / NOISE2
            }
        }
        for (i in 0 until p) a[i][i] += 1 / (FREEDOM[i] * FREEDOM[i])
        val change = Linear.solveSpd(a, b)
        val w = Array(p) { i -> DoubleArray(2) { c -> weights[i][c] + change[i][c] } }
        val k = DoubleArray(2) { c -> base[c] - (0 until p).sumOf { mean[it] * w[it][c] } }
        return k to w
    }

    companion object {
        /** Uncertainty of one look, degrees squared. */
        private const val NOISE2 = 9.0

        /** How far each weight may sensibly differ between children, in degrees per unit. */
        private val FREEDOM = doubleArrayOf(60.0, 40.0, 40.0, 25.0, 15.0, 15.0)
        private const val MIN_LOOKS = 4

        /** Half the gap between the screen's halves at arm's length is about ten degrees. */
        private const val FULL_ERROR = 3.5
        private const val SIDES_ERROR = 5.0

        /**
         * How closely the eyes must have gone with the targets. In simulation, children who watch
         * them reach 0.92 and children who ignore them stay under 0.60, 99 times in 100 each.
         */
        private const val FOLLOWED = 0.6

        fun startingFor(geometry: EyeGeometry): GazeModel {
            val m = geometry.startingModel()
            return GazeModel(
                m[0], Array(EyeFeatures.COUNT) { m[it + 1] },
                Calibration(Level.NONE, null, null, null, 0, 0),
            )
        }

        fun forAge(ageMonths: Double) = startingFor(EyeGeometry.forAge(ageMonths))
    }
}
