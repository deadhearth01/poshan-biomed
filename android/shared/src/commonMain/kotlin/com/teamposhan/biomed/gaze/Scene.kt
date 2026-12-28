package com.teamposhan.biomed.gaze

import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.PI
import kotlin.random.Random

enum class Side { LEFT, RIGHT;
    val other get() = if (this == LEFT) RIGHT else LEFT
}

/**
 * Something the child is shown. The drawing and the scoring both read their timing and
 * positions from here, so what was on screen and what is scored cannot drift apart.
 */
sealed interface Scene {
    val durationMs: Long

    /** Whether looking behaviour during it is measured, and so whether it is worth repeating. */
    val scored: Boolean get() = false

    /** A lively thing at one place, to learn how this child's eyes look at a known point. */
    data class Point(val id: Int, val at: ScreenPoint, override val durationMs: Long = 2_200) : Scene

    /** The same, gliding across the screen: dozens of known points, and a test of following. */
    data class Glide(override val durationMs: Long = 9_000) : Scene {
        /** There and back at a steady speed; a changing speed cannot be told from poor following. */
        fun at(tMs: Long): ScreenPoint {
            val phase = (tMs.toDouble() / durationMs * SWEEPS).coerceIn(0.0, SWEEPS)
            val leg = phase % 1.0
            val out = if (phase.toInt() % 2 == 0) leg else 1 - leg
            // A gentle bob keeps it alive without spoiling the steady sideways speed.
            return ScreenPoint(0.1 + 0.8 * out, 0.5 + 0.16 * sin(phase * 2 * PI))
        }

        companion object { const val SWEEPS = 3.0 }
    }

    /** Between trials: calls the child back to the middle. Ends once they are looking. */
    data class Getter(val look: Int, override val durationMs: Long = 7_000) : Scene

    enum class Company { ONE_CHILD, TOGETHER }

    /** Children on one side, moving patterns on the other, matched in colour and movement. */
    data class Choice(val company: Company, val peopleOn: Side, override val durationMs: Long = 10_000) : Scene {
        override val scored get() = true
    }

    /** Two friends taking turns to talk, one on each side. */
    data class Talk(val first: Side, val turns: Int = 6) : Scene {
        override val scored get() = true
        override val durationMs get() = LEAD_MS + turns * TURN_MS
        fun speakerAt(tMs: Long): Side? {
            val turn = ((tMs - LEAD_MS) / TURN_MS).toInt()
            return if (tMs < LEAD_MS || turn >= turns) null else if (turn % 2 == 0) first else first.other
        }

        companion object {
            const val LEAD_MS = 1_200L
            const val TURN_MS = 3_000L
        }
    }

    /** A friend looks at the child, then turns to one of two toys. Do the child's eyes follow? */
    data class Cue(val towards: Side, val toy: Int) : Scene {
        override val scored get() = true
        override val durationMs get() = 6_600L

        companion object {
            const val TURN_AT_MS = 2_400L
            const val TURN_TAKES_MS = 600L

            /** The toy comes alive only after scoring has ended, as a reward for looking. */
            const val REWARD_AT_MS = 5_400L
        }
    }

    /** Something moves in the middle, then something new appears at one edge. */
    data class Shift(val to: Side) : Scene {
        override val scored get() = true
        override val durationMs get() = 4_600L

        companion object { const val APPEARS_AT_MS = 1_800L }
    }

    /** A quiet picture while someone standing behind calls the child's name. */
    data class NameCall(val index: Int) : Scene {
        override val scored get() = true
        override val durationMs get() = 7_500L

        companion object {
            /** The adult is prompted here, silently, by a sign at the edge of the screen. */
            const val PROMPT_AT_MS = 1_800L
        }
    }

    /** Pure fun, never scored: keeps a small child willing to carry on. */
    data class Dance(override val durationMs: Long = 6_000) : Scene

    /** Popping bubbles with a finger. */
    data class Bubbles(override val durationMs: Long = 25_000) : Scene
}

/** The order of a session for a child of a given age. */
object SessionPlan {
    /** Below this the camera is not used at all: the tasks rest on skills not yet there. */
    const val MIN_MONTHS = 9.0
    private const val NAME_FROM = 12.0
    private const val BUBBLES_FROM = 16.0
    private const val MORE_FROM = 18.0

    val points: List<ScreenPoint> = listOf(
        ScreenPoint(0.5, 0.5), ScreenPoint(0.08, 0.5), ScreenPoint(0.92, 0.5),
        ScreenPoint(0.5, 0.14), ScreenPoint(0.5, 0.86), ScreenPoint(0.24, 0.3), ScreenPoint(0.76, 0.7),
    )

    fun calibration(): List<Scene> =
        points.mapIndexed { i, p -> Scene.Point(i, p) } + Scene.Glide()

    /** Sides are shuffled but always balanced, so favouring one side cannot look like a preference. */
    fun tasks(ageMonths: Double, seed: Int): List<Scene> {
        val random = Random(seed)
        fun sides(pairs: Int): List<Side> = List(pairs) { listOf(Side.LEFT, Side.RIGHT).shuffled(random) }.flatten()
        val one = sides(2)
        val both = sides(2)
        val cues = sides(2)
        val shifts = sides(2)
        val names = ageMonths >= NAME_FROM
        return buildList {
            add(Scene.Choice(Scene.Company.ONE_CHILD, one[0]))
            add(Scene.Choice(Scene.Company.TOGETHER, both[0]))
            if (names) add(Scene.NameCall(0))
            add(Scene.Talk(if (random.nextBoolean()) Side.LEFT else Side.RIGHT))
            add(Scene.Cue(cues[0], 0))
            add(Scene.Shift(shifts[0]))
            add(Scene.Cue(cues[1], 1))
            add(Scene.Dance())
            add(Scene.Choice(Scene.Company.TOGETHER, both[1]))
            add(Scene.Choice(Scene.Company.ONE_CHILD, one[1]))
            if (names) add(Scene.NameCall(1))
            add(Scene.Shift(shifts[1]))
            add(Scene.Cue(cues[2], 2))
            add(Scene.Cue(cues[3], 3))
            if (names) add(Scene.NameCall(2))
            if (ageMonths >= MORE_FROM) {
                add(Scene.Choice(Scene.Company.ONE_CHILD, one[2]))
                add(Scene.Choice(Scene.Company.TOGETHER, both[2]))
                add(Scene.Shift(shifts[2]))
                add(Scene.Shift(shifts[3]))
            }
            if (ageMonths >= BUBBLES_FROM) add(Scene.Bubbles())
        }
    }
}

/** One camera frame, reduced to what scoring needs. Nothing in it could show a face. */
class GazeFrame(
    val tMs: Long,
    val face: Boolean,
    /** Null when the eyes were shut, hidden or turned too far to measure. */
    val features: DoubleArray? = null,
    val eyes: EyePosition? = null,
    val head: HeadAngles? = null,
    val eyesOpen: Boolean = false,
) {
    val usable get() = features != null && eyes != null
}

/** A scene as it was actually shown. */
data class Played(val scene: Scene, val startMs: Long, val endMs: Long)

/**
 * Runs the session: decides what is on screen from what the child is doing.
 *
 * A fixed timetable wastes a small child's few minutes. Trials here begin only once the child
 * is looking at the screen, which is standard in infant laboratories, and one spoiled by
 * fidgeting is shown again at the end.
 */
class SessionDirector(
    private val screen: ScreenGeometry,
    private val ageMonths: Double,
    seed: Int,
    private val start: GazeModel = GazeModel.forAge(ageMonths),
) {
    var model: GazeModel = start
        private set
    val played = ArrayList<Played>()
    val frames = ArrayList<GazeFrame>()

    private val queue = ArrayDeque<Scene>()
    private var current: Scene? = null
    private var startedAt = 0L
    private var lookingSince = -1L
    private var calibrating = true
    private var calibrationsLeft = 2
    private var repeatsLeft = 4
    private var getter = 0
    private val tasks = SessionPlan.tasks(ageMonths, seed)
    private val total: Int
    private var finishedTasks = 0

    init {
        queue.addAll(SessionPlan.calibration())
        total = queue.size + tasks.size
    }

    val scene: Scene? get() = current
    val finished: Boolean get() = current == null && queue.isEmpty() && !calibrating && played.isNotEmpty()

    /** Share of the session done, for the thin line the adult sees. */
    val progress: Float get() = (finishedTasks.toFloat() / total).coerceIn(0f, 1f)

    fun timeInScene(nowMs: Long): Long = (nowMs - startedAt).coerceAtLeast(0)

    fun onFrame(frame: GazeFrame) {
        frames += frame
        lookingSince = if (attentive(frame)) (if (lookingSince < 0) frame.tMs else lookingSince) else -1
    }

    private fun attentive(frame: GazeFrame): Boolean {
        val head = frame.head ?: return false
        return frame.face && frame.eyesOpen && abs(head.yawDeg) < 30 && abs(head.pitchDeg) < 30
    }

    /** Moves the session on. Call once per drawn frame; returns the scene to draw. */
    fun update(nowMs: Long): Scene? {
        val scene = current
        if (scene != null) {
            val t = nowMs - startedAt
            val captured = scene is Scene.Getter && t >= GETTER_MIN_MS && lookingSince in 0..(nowMs - LOOKING_MS)
            if (t < scene.durationMs && !captured) return scene
            close(scene, nowMs)
        }
        next(nowMs)
        return current
    }

    /** For a child who has had enough. What was gathered still counts. */
    fun stop(nowMs: Long) {
        current?.let { close(it, nowMs) }
        calibrating = false
        queue.clear()
    }

    private fun close(scene: Scene, nowMs: Long) {
        played += Played(scene, startedAt, nowMs)
        current = null
        if (scene !is Scene.Getter) finishedTasks++
        // Bubbles end the session, so a repeat goes before them.
        if (scene.scored && repeatsLeft > 0 && usableShare(startedAt, nowMs) < Analysis.ENOUGH_FRAMES) {
            repeatsLeft--
            finishedTasks--
            val at = queue.indexOfFirst { it is Scene.Bubbles }.let { if (it < 0) queue.size else it }
            queue.add(at, scene)
        }
    }

    private fun usableShare(from: Long, to: Long): Double {
        var all = 0
        var ok = 0
        for (i in frames.indices.reversed()) {
            val f = frames[i]
            if (f.tMs < from) break
            if (f.tMs <= to) { all++; if (f.usable) ok++ }
        }
        return if (all == 0) 0.0 else ok.toDouble() / all
    }

    private fun next(nowMs: Long) {
        if (calibrating && queue.isEmpty()) {
            calibrationsLeft--
            model = start.calibrate(Analysis.looks(played, frames, screen))
            if (model.calibration.level == GazeModel.Level.FULL || calibrationsLeft == 0) {
                calibrating = false
                queue.addAll(tasks)
            } else {
                // Not good enough yet. The new looks are added to the old ones, not swapped for them.
                queue.addAll(SessionPlan.calibration())
            }
        }
        val upcoming = queue.firstOrNull() ?: return
        val last = played.lastOrNull()?.scene
        val needsGetter = upcoming.scored && last !is Scene.Getter
        current = if (needsGetter) Scene.Getter(getter++) else queue.removeFirst()
        startedAt = nowMs
        lookingSince = -1
    }

    private companion object {
        const val GETTER_MIN_MS = 1_300L
        const val LOOKING_MS = 500L
    }
}
