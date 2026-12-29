package com.teamposhan.biomed.gaze

import com.teamposhan.biomed.data.model.MovementTrack
import kotlin.math.abs
import kotlin.math.hypot

/**
 * How the eyes, the head and the lips moved, second by second, so that it can be seen afterwards.
 *
 * Recorded and shown, not judged: how much a child's eyes, head or mouth move in front of a
 * phone has no agreed normal range. What is known from studies is judged in [Reading].
 */
object Movement {
    private const val STEP_MS = 1_000L

    /** The lips have moved when their opening or their width changes by this within a second: about four millimetres. */
    private const val LIPS_OPEN = 0.07f
    private const val LIPS_WIDE = 0.11f

    /** A look somewhere else: a sixth of the screen's width, more than the measurement trembles. */
    private const val JUMP = 0.16

    fun track(played: List<Played>, frames: List<GazeFrame>, path: List<ReplayPoint>): MovementTrack? {
        if (played.isEmpty() || frames.size < 60) return null
        val from = played.first().startMs
        val steps = ((played.last().endMs - from) / STEP_MS).toInt().coerceAtMost(900)
        val seen = frames.filter { it.tMs >= from }.groupBy { ((it.tMs - from) / STEP_MS).toInt() }
        val looks = path.filter { it.tMs >= from }.groupBy { ((it.tMs - from) / STEP_MS).toInt() }
        fun line(value: (Int) -> Double?) = (0 until steps).map { value(it)?.let { v -> (v + if (v < 0) -0.5 else 0.5).toInt() } ?: MovementTrack.UNSEEN }
        fun face(i: Int, value: (GazeFrame) -> Double?) = seen[i].orEmpty().mapNotNull(value).takeIf { it.size >= 3 }?.let(::median)
        return MovementTrack(
            eyesAcross = line { i -> looks[i]?.takeIf { it.size >= 3 }?.let { l -> median(l.map { it.at.x }).coerceIn(-0.2, 1.2) * 100 } },
            headTurn = line { i -> face(i) { f -> f.head?.takeIf { f.face }?.yawDeg }?.coerceIn(-90.0, 90.0) },
            headNod = line { i -> face(i) { f -> f.head?.takeIf { f.face }?.pitchDeg }?.coerceIn(-90.0, 90.0) },
            // The widest of the second and not the middle: a word opens the mouth for an instant.
            lipsOpen = line { i -> seen[i].orEmpty().mapNotNull { it.lips?.open?.toDouble() }.takeIf { it.size >= 3 }?.let { l -> l.sorted()[(l.size * 9) / 10] * 100 } },
            smile = line { i -> face(i) { it.expression?.smile?.toDouble() }?.times(100) },
            scenes = played.filter { it.scene !is Scene.Getter }.map { MovementTrack.Mark(kind(it.scene), ((it.startMs - from) / STEP_MS).toInt()) }
                .let { l -> l.filterIndexed { i, m -> i == 0 || l[i - 1].kind != m.kind || m.kind != MovementTrack.LEARNING } },
        )
    }

    private fun kind(scene: Scene) = when (scene) {
        is Scene.Point, is Scene.Glide, is Scene.Getter -> MovementTrack.LEARNING
        is Scene.Choice -> "PEOPLE"
        is Scene.Talk -> "TALK"
        is Scene.Cue -> "FOLLOW"
        is Scene.Shift -> "NEW"
        is Scene.NameCall -> "NAME"
        is Scene.Dance -> "DANCE"
    }

    /** Looks from one place to another, a minute, while the eyes could be seen. */
    fun looksPerMinute(path: List<ReplayPoint>): Double? {
        var jumps = 0
        var time = 0L
        var home = path.firstOrNull()?.at?.x ?: return null
        var goingSince = -1L
        for (i in 1 until path.size) {
            val dt = path[i].tMs - path[i - 1].tMs
            if (dt > 250) { home = path[i].at.x; goingSince = -1; continue }
            time += dt
            val x = path[i].at.x
            if (abs(x - home) > JUMP) {
                if (goingSince < 0) goingSince = path[i].tMs
                // Held for a moment, so one bad picture is not a look.
                if (path[i].tMs - goingSince >= 120) { jumps++; home = x; goingSince = -1 }
            } else {
                goingSince = -1
                home += (x - home) * 0.08
            }
        }
        return if (time < 20_000) null else jumps * 60_000.0 / time
    }

    /** How fast the head turned and nodded, in degrees a second, from quarter to quarter. */
    fun headSpeed(frames: List<GazeFrame>): Double? {
        val quarters = frames.filter { it.face && it.head != null }.groupBy { it.tMs / 250 }.toList().sortedBy { it.first }
            .map { (k, f) -> Triple(k, median(f.map { it.head!!.yawDeg }), median(f.map { it.head!!.pitchDeg })) }
        return quarters.zipWithNext().filter { (a, b) -> b.first == a.first + 1 }
            .map { (a, b) -> hypot(b.second - a.second, b.third - a.third) * 4 }.takeIf { it.size >= 40 }?.average()
    }

    /** Share of the time in which the lips moved, over stretches of one second. */
    fun lipsMoving(scenes: List<List<GazeFrame>>): Double? {
        var all = 0
        var moving = 0
        for (frames in scenes) for ((_, second) in frames.filter { it.lips != null && FaceAnalysis.headForward(it) }.groupBy { it.tMs / STEP_MS }) {
            val quarters = second.groupBy { it.tMs / 200 }.values.filter { it.size >= 2 }
            if (quarters.size < 3) continue
            val open = quarters.map { q -> median(q.map { it.lips!!.open.toDouble() }) }
            val wide = quarters.map { q -> median(q.map { it.lips!!.wide.toDouble() }) }
            all++
            if (open.max() - open.min() > LIPS_OPEN || wide.max() - wide.min() > LIPS_WIDE) moving++
        }
        return if (all < 8) null else moving.toDouble() / all
    }
}
