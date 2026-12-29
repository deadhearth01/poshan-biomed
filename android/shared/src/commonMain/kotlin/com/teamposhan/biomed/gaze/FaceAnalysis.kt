package com.teamposhan.biomed.gaze

import kotlin.math.abs
import kotlin.math.hypot

/** What the face is doing in one frame. Each is 0 to 1, as the face model reports it. */
class Expression(val smile: Float, val brows: Float, val mouth: Float)

/**
 * The lips, from their inner edge: how far they are apart, and how far the corners are, in gaps
 * between the eyes. Measured against the eyes, so coming closer does not look like a wider mouth.
 */
class Lips(val open: Float, val wide: Float)

/** Where the head is in the picture: the tip of the nose, with the gap between the eyes as a ruler. */
class HeadPlace(val x: Float, val y: Float, val eyeGap: Float)

/** The face over all scenes of one kind. Null means too little was seen, which is not a low score. */
data class FaceMeasures(
    /** How long the scenes lasted. */
    val seconds: Double,
    /** Share of that time spent facing the screen. */
    val facing: Double,
    val blinksPerMinute: Double?,
    /** How far the head moved while facing the screen, in gaps between the eyes per second. */
    val headMovement: Double?,
    /** Share of facing time with a smile. */
    val smiling: Double?,
    /** Share of facing time with raised brows or an open mouth: the look of interest. */
    val interested: Double?,
    /** Share of facing time in which the lips moved: talking, babbling, chewing or smiling. */
    val lipsMoving: Double? = null,
)

/** The same child watching people and watching things, each the yardstick for the other. */
data class FaceFindings(val people: FaceMeasures?, val things: FaceMeasures?)

/**
 * Measures the face through the whole session, apart from where the eyes point.
 *
 * Each measure has been shown to differ between toddlers with and without autism, using an
 * ordinary front camera:
 *  - **Facing the screen and blinking** (Krishnappa Babu et al. 2023, 474 toddlers). Most
 *    toddlers face people more than things, and blink less when they watch people.
 *  - **Moving the head** (Krishnappa Babu et al. 2022, 457 toddlers).
 *  - **Raised brows and an open mouth**, a sign of interest (Carpenter et al. 2021, 104 toddlers).
 *
 * None has a normal range for a phone, so they are recorded and compared within the child:
 * people against things, and this visit against the last.
 */
object FaceAnalysis {
    /** Turned less than this is facing the screen, as in Krishnappa Babu et al. 2023. */
    const val FACING_DEG = 25.0
    private const val NODDING_DEG = 30.0

    /** Longer than this is closed eyes, not a blink. */
    private const val BLINK_MS = 500L
    private const val ENOUGH_MS = 8_000L

    // On 2,698 photographs of people quietly watching a screen, fewer than one in a hundred
    // passes any of these three.
    private const val SMILE = 0.4f
    private const val BROWS_UP = 0.35f
    private const val MOUTH_OPEN = 0.15f

    /** Head towards the screen, whether or not the eyes happen to be shut in this frame. */
    fun headForward(f: GazeFrame): Boolean {
        val head = f.head ?: return false
        return f.face && abs(head.yawDeg) < FACING_DEG && abs(head.pitchDeg) < NODDING_DEG
    }

    fun facing(f: GazeFrame): Boolean = headForward(f) && f.eyesOpen

    fun showsPeople(scene: Scene) = scene is Scene.Talk || scene is Scene.Cue || scene is Scene.Dance

    /** Scenes with both, and those in which the child is meant to turn away, belong to neither. */
    fun showsThings(scene: Scene) =
        scene is Scene.Point || scene is Scene.Glide || scene is Scene.Getter || scene is Scene.Shift

    fun of(played: List<Played>, frames: List<GazeFrame>): FaceFindings {
        val seen = frames.mapNotNull { it.expression }
        val usual = if (seen.size < 60) null else Expression(
            seen.map { it.smile }.middle(), seen.map { it.brows }.middle(), seen.map { it.mouth }.middle(),
        )
        fun during(pick: (Scene) -> Boolean) = measure(
            played.filter { pick(it.scene) }.map { p -> frames.filter { it.tMs in p.startMs..p.endMs } }, usual,
        )
        return FaceFindings(during(::showsPeople), during(::showsThings))
    }

    private fun List<Float>.middle(): Float = sorted()[size / 2]

    private fun measure(scenes: List<List<GazeFrame>>, usual: Expression?): FaceMeasures? {
        var all = 0L
        var forward = 0L
        var smile = 0L
        var interest = 0L
        var expressive = 0L
        var blinks = 0
        val steps = ArrayList<Double>()
        for (frames in scenes) {
            var shutSince = -1L
            for (i in 1 until frames.size) {
                val f = frames[i]
                val dt = f.tMs - frames[i - 1].tMs
                if (dt !in 1..250) { shutSince = -1; continue }
                all += dt
                if (!headForward(f)) { shutSince = -1; continue }
                if (!f.eyesOpen) {
                    if (shutSince < 0) shutSince = f.tMs
                    if (f.tMs - shutSince > BLINK_MS) continue
                } else {
                    if (shutSince >= 0 && f.tMs - shutSince <= BLINK_MS) blinks++
                    shutSince = -1
                }
                forward += dt
                val e = f.expression ?: continue
                expressive += dt
                if (e.smile > SMILE) smile += dt
                if (usual != null && (e.brows - usual.brows > BROWS_UP || e.mouth - usual.mouth > MOUTH_OPEN)) interest += dt
            }
            steps += headSteps(frames)
        }
        if (all < ENOUGH_MS) return null
        val enough = forward >= ENOUGH_MS
        return FaceMeasures(
            seconds = all / 1000.0,
            facing = forward.toDouble() / all,
            blinksPerMinute = if (enough) blinks * 60_000.0 / forward else null,
            headMovement = steps.takeIf { it.size >= 20 }?.average(),
            lipsMoving = Movement.lipsMoving(scenes),
            smiling = if (expressive >= ENOUGH_MS) smile.toDouble() / expressive else null,
            interested = if (expressive >= ENOUGH_MS && usual != null) interest.toDouble() / expressive else null,
        )
    }

    /** From quarter second to quarter second, so trembling landmarks do not add up to movement. */
    private fun headSteps(frames: List<GazeFrame>): List<Double> {
        val quarters = frames.filter { it.place != null && headForward(it) }.groupBy { it.tMs / 250 }.toList().sortedBy { it.first }
            .map { (k, f) ->
                val p = f.map { it.place!! }
                Triple(k, p.map { it.x }.middle() to p.map { it.y }.middle(), p.map { it.eyeGap }.middle())
            }
        return quarters.zipWithNext().filter { (a, b) -> b.first == a.first + 1 && a.third > 0 }
            .map { (a, b) -> hypot((b.second.first - a.second.first).toDouble(), (b.second.second - a.second.second).toDouble()) / a.third * 4 }
    }
}
