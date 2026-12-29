package com.teamposhan.biomed.gaze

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
    data class Getter(
        val look: Int,
        /** The name comes first, and the other sound after; otherwise the other way round, if the name is known. */
        val callsName: Boolean = false,
        val knowsName: Boolean = false,
        override val durationMs: Long = 7_000,
    ) : Scene {
        companion object {
            /** A child who has still not looked by now hears their name, or in turn another sound. */
            const val CALLS_AT_MS = 1_700L

            /** And after this long the other of the two. */
            const val AGAIN_AT_MS = 4_300L
        }
    }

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

    /** Pure fun: keeps a small child willing to carry on, and shows the face watching people. */
    data class Dance(override val durationMs: Long = 6_000) : Scene
}

/** The order of a session for a child of a given age. */
object SessionPlan {
    /**
     * From two years the child plays the watching game. Before that the family answers questions
     * instead: each task rests on a skill that has to be there first (following another's look
     * comes at about nine months, answering to a name nearer twelve), and a child under two
     * seldom sits still in front of a phone for as long as the game takes.
     */
    const val MIN_MONTHS = 24.0
    private const val NAME_FROM = 12.0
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
    val expression: Expression? = null,
    val place: HeadPlace? = null,
    val lips: Lips? = null,
) {
    val usable get() = features != null && eyes != null
}

/** A scene as it was actually shown. */
data class Played(val scene: Scene, val startMs: Long, val endMs: Long)

/**
 * Runs the session: decides what is on screen from what the child is doing.
 *
 * A fixed timetable wastes a small child's few minutes. Here
 *  - a trial begins only once the child is looking at the screen, as in infant laboratories;
 *  - one that could not be scored, because they fidgeted or were looking elsewhere at the
 *    moment that mattered, is shown again;
 *  - the attention-getters that have worked best on this child are the ones used most;
 *  - where the answer so far is a worrying or a close one, it is asked again before the end,
 *    so that nobody is flagged on the strength of a few seconds.
 */
class SessionDirector(
    private val screen: ScreenGeometry,
    private val ageMonths: Double,
    seed: Int,
    private val start: GazeModel = GazeModel.forAge(ageMonths),
    /** Whether there is a voice to call this child by name when they look away. */
    private val knowsName: Boolean = false,
) {
    private sealed interface Step {
        class Show(val scene: Scene) : Step

        /** Work out the calibration from all the looks so far; go round again if it is poor. */
        data object Calibrate : Step

        /** Half-way: a child who hardly followed the first targets may be settled enough now. */
        data object TryAgain : Step
    }

    var model: GazeModel = start
        private set
    val played = ArrayList<Played>()
    val frames = ArrayList<GazeFrame>()

    private val random = Random(seed)
    private val queue = ArrayDeque<Step>()
    private var current: Scene? = null
    private var startedAt = 0L
    private var lookingSince = -1L
    private var calibrationsLeft = 2
    private var repeatsLeft = 4
    private var closerLooksLeft = 1
    private var stopped = false
    private var total: Int
    private var done = 0

    /** How long each kind of attention-getter took to bring this child's eyes back. */
    private val getterTimes = LinkedHashMap<Int, ArrayList<Long>>()
    private val recentGetters = ArrayDeque<Int>()
    private var getters = 0

    init {
        SessionPlan.calibration().forEach { queue += Step.Show(it) }
        queue += Step.Calibrate
        for (scene in SessionPlan.tasks(ageMonths, seed)) {
            queue += Step.Show(scene)
            if (scene is Scene.Dance) queue += Step.TryAgain
        }
        total = queue.count { it is Step.Show }
    }

    val scene: Scene? get() = current
    val finished: Boolean get() = current == null && queue.isEmpty() && played.isNotEmpty()

    /** Share of the session done, for the thin line the adult sees. */
    val progress: Float get() = (done.toFloat() / total).coerceIn(0f, 1f)

    /**
     * The films in this session and which of them is on, counted from 1. Learning how the eyes
     * look counts as one, however many targets it takes, because to the family it is one thing.
     */
    val part: Int get() = 1 + shows
    val parts: Int get() = 1 + shows + queue.count { it is Step.Show && !isLearning(it.scene) }

    /** Scenes begun that were not for learning the eyes. */
    private var shows = 0
    private fun isLearning(scene: Scene) = scene is Scene.Point || scene is Scene.Glide

    /** What comes after the scene that is on, so that it can be made ready; null when not decided yet. */
    val coming: Scene? get() = (queue.firstOrNull() as? Step.Show)?.scene

    fun timeInScene(nowMs: Long): Long = (nowMs - startedAt).coerceAtLeast(0)

    fun onFrame(frame: GazeFrame) {
        frames += frame
        lookingSince = if (FaceAnalysis.facing(frame)) (if (lookingSince < 0) frame.tMs else lookingSince) else -1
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
        current?.let { played += Played(it, startedAt, nowMs) }
        current = null
        stopped = true
        // The looks gathered so far may still be enough to calibrate on.
        if (model.calibration.level == GazeModel.Level.NONE) calibrate()
        queue.clear()
    }

    private fun close(scene: Scene, nowMs: Long) {
        val shown = Played(scene, startedAt, nowMs)
        played += shown
        current = null
        if (scene is Scene.Getter) {
            getterTimes.getOrPut(scene.look) { ArrayList() } += if (lookingSince >= 0) maxOf(0, lookingSince - startedAt) else scene.durationMs
            return
        }
        done++
        if (scene.scored && repeatsLeft > 0 && !Analysis.answers(shown, recent(), model, screen)) {
            repeatsLeft--
            total++
            queue += Step.Show(scene)
        }
    }

    /** The frames of the scene just shown, with a little of what came before. */
    private fun recent(): List<GazeFrame> {
        var i = frames.size
        while (i > 0 && frames[i - 1].tMs >= startedAt - 1_500) i--
        return frames.subList(i, frames.size)
    }

    /**
     * From all the looks together, or from one round of them where that fits better: a child
     * who ignored the first targets and then settled should not have the first held against them.
     */
    private fun calibrate() {
        val starts = played.indices.filter { (played[it].scene as? Scene.Point)?.id == 0 }
        val rounds = starts.mapIndexed { n, from -> played.subList(from, starts.getOrElse(n + 1) { played.size }) }
        model = (listOf(played) + rounds).distinct()
            .map { start.calibrate(Analysis.looks(it, frames, screen)) }
            .minWith(compareBy({ it.calibration.level }, { it.calibration.errorX ?: Double.MAX_VALUE }))
    }

    private fun calibrateAgain() {
        val round = SessionPlan.calibration()
        queue.addFirst(Step.Calibrate)
        round.asReversed().forEach { queue.addFirst(Step.Show(it)) }
        total += round.size
    }

    private fun next(nowMs: Long) {
        while (true) {
            when (val step = queue.firstOrNull()) {
                null -> {
                    if (stopped || closerLooksLeft == 0) return
                    closerLooksLeft--
                    val more = closerLook()
                    if (more.isEmpty()) return
                    total += more.size
                    more.forEach { queue += Step.Show(it) }
                }
                Step.Calibrate -> {
                    queue.removeFirst()
                    calibrationsLeft--
                    calibrate()
                    // The new looks are added to the old ones, not swapped for them.
                    if (model.calibration.level != GazeModel.Level.FULL && calibrationsLeft > 0) calibrateAgain()
                }
                Step.TryAgain -> {
                    queue.removeFirst()
                    // Worth it even this late: everything seen before is scored with it as well.
                    if (model.calibration.level != GazeModel.Level.FULL) calibrateAgain()
                }
                is Step.Show -> {
                    val needsGetter = step.scene.scored && played.lastOrNull()?.scene !is Scene.Getter
                    current = if (needsGetter) Scene.Getter(chooseGetter(), callsName = knowsName && getters++ % 2 == 0, knowsName = knowsName) else { queue.removeFirst(); if (!isLearning(step.scene)) shows++; step.scene }
                    startedAt = nowMs
                    lookingSince = -1
                    return
                }
            }
        }
    }

    /** All kinds once, then whichever has been quickest, but never one of the last two: repeats stop working. */
    private fun chooseGetter(): Int {
        val look = (0 until GETTERS).firstOrNull { it !in getterTimes && it !in recentGetters }
            ?: getterTimes.filterKeys { it !in recentGetters }.minByOrNull { it.value.average() }?.key ?: 0
        recentGetters += look
        if (recentGetters.size > 2) recentGetters.removeFirst()
        return look
    }

    /** More of whatever would otherwise count against the child on little evidence. */
    private fun closerLook(): List<Scene> = buildList {
        val f = Analysis.run(played, frames, model, screen)
        fun sides() = listOf(Side.LEFT, Side.RIGHT).shuffled(random)
        f.peopleShare?.let { if (1 - it > CLOSE_TO_LINE) sides().zip(Scene.Company.entries).forEach { (side, company) -> add(Scene.Choice(company, side)) } }
        if (f.cueFollowed.of >= 3 && f.cueFollowed.share < 0.34) sides().forEachIndexed { i, side -> add(Scene.Cue(side, i)) }
        if (f.nameAnswered.of >= 3 && f.nameAnswered.count == 0) add(Scene.NameCall(3))
    }

    private companion object {
        const val GETTER_MIN_MS = 1_300L
        const val LOOKING_MS = 500L
        const val GETTERS = 6

        /** Within reach of [Reading.PATTERN_SHARE], or over it. */
        const val CLOSE_TO_LINE = 0.55
    }
}
