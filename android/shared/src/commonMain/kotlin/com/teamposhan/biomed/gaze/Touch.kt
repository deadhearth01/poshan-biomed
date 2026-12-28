package com.teamposhan.biomed.gaze

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** The games played with a finger, after the watching is over and the phone lies flat. */
enum class TouchGame(val fromMonths: Double) {
    /** SenseToKnow used it from 16 months. */
    BUBBLES(16.0),

    /** Following a butterfly, from the Delhi study of two- to seven-year-olds. */
    BUTTERFLY(24.0);

    companion object {
        fun forAge(ageMonths: Double): List<TouchGame> = entries.filter { ageMonths >= it.fromMonths }
    }
}

/** One pop, or attempted pop, in the bubble game. Distances in mm on the screen. */
data class BubbleTouch(val tMs: Long, val hit: Boolean, val missMm: Double, val waitedMs: Long)

/**
 * One crossing of the screen by the butterfly the child follows with a finger.
 *
 * In Delhi this was the test that best told children with developmental conditions from others:
 * their finger was on average two to three times as far from the butterfly (Dubey et al. 2024).
 * As there, it wanders up and down and its speed keeps changing, and half the crossings go
 * each way.
 */
class Flight(val toRight: Boolean, seed: Int, val durationMs: Long = 9_000) {
    private val random = Random(seed)
    private val a = random.nextDouble() * 2 * PI
    private val b = random.nextDouble() * 2 * PI
    private val c = random.nextDouble() * 2 * PI

    fun at(tMs: Long): ScreenPoint {
        val u = (tMs.toDouble() / durationMs).coerceIn(0.0, 1.0)
        // Never backwards: the wobble in speed is smaller than the speed.
        val along = u + 0.07 * (sin(2 * PI * u + a) - sin(a)) + 0.02 * (sin(6 * PI * u + b) - sin(b))
        val x = 0.1 + 0.8 * along
        return ScreenPoint(if (toRight) x else 1 - x, 0.52 + 0.2 * sin(3.4 * PI * u + c) + 0.08 * sin(7 * PI * u + a))
    }

    companion object {
        const val CROSSINGS = 4
        fun all(seed: Int): List<Flight> = List(CROSSINGS) { Flight(toRight = it % 2 == 0, seed = seed + it) }
    }
}

/** Where the finger went; null [at] is the moment it was lifted. Times are from the start of the flight. */
class FingerPoint(val tMs: Long, val at: ScreenPoint?)

/** How well the butterfly was followed, over all crossings. */
data class Following(
    /** Typical distance between finger and butterfly while touching, in mm; the root mean square, as in Delhi. */
    val missMm: Double?,
    /** Share of the time the finger was on the screen. */
    val touching: Double,
    /** How long the finger ran behind. */
    val lagMs: Long?,
)

object Touch {
    private const val STEP_MS = 50L

    /** Less than this and the child was not playing, so there is nothing to measure. */
    private const val PLAYED = 0.4

    fun following(flights: List<Pair<Flight, List<FingerPoint>>>, screen: ScreenGeometry): Following? {
        if (flights.isEmpty()) return null
        // A still finger sends nothing, so its last place is carried on to the next step.
        class Step(val flight: Flight, val tMs: Long, val finger: ScreenPoint)
        val steps = ArrayList<Step>()
        var all = 0
        for ((flight, points) in flights) {
            var i = 0
            var now: ScreenPoint? = null
            for (t in 0..flight.durationMs step STEP_MS) {
                while (i < points.size && points[i].tMs <= t) now = points[i++].at
                all++
                now?.let { steps += Step(flight, t, it) }
            }
        }
        val touching = steps.size.toDouble() / all
        if (touching < PLAYED) return Following(null, touching, null)
        fun miss(lag: Long): Double = sqrt(steps.sumOf { s ->
            val p = s.flight.at((s.tMs - lag).coerceAtLeast(0))
            val d = hypot((s.finger.x - p.x) * screen.widthMm, (s.finger.y - p.y) * screen.heightMm)
            d * d
        } / steps.size)
        return Following(miss(0), touching, (0L..800L step STEP_MS).minByOrNull(::miss))
    }
}
