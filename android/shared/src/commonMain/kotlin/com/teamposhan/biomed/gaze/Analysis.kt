package com.teamposhan.biomed.gaze

import kotlin.math.abs
import kotlin.math.hypot

/** How well the session was seen. Read before any result. */
data class Quality(
    val framesPerSecond: Double,
    val faceShare: Double,
    val usableShare: Double,
    val distanceCm: Double?,
    val calibration: GazeModel.Calibration,
)

/** A result that was measured [of] times and seen [count] times. */
data class Tally(val count: Int, val of: Int) {
    val share: Double get() = if (of == 0) 0.0 else count.toDouble() / of
}

/** Everything measured. Null means not measured, which is never the same as a low score. */
data class Findings(
    val quality: Quality,
    /** Share of the shows spent facing the screen with eyes open. */
    val watching: Double?,
    /** Looking time on the children, as a share of children and patterns together. */
    val peopleShare: Double?,
    val peopleShareOneChild: Double?,
    val peopleShareTogether: Double?,
    val choiceTrials: Tally,
    /** True when one side was watched whatever was on it, so [peopleShare] means nothing. */
    val stuckOnOneSide: Boolean,
    /** Looking time on whoever was talking, as a share of both friends. A coin toss is 0.5. */
    val speakerShare: Double?,
    val cueFollowed: Tally,
    val cueDelayMs: Double?,
    val nameAnswered: Tally,
    val nameDelayMs: Double?,
    /** How closely the eyes went with a gliding target, 0..1, and how far behind they were. */
    val glideMatch: Double?,
    val glideLagMs: Long?,
    val shifted: Tally,
    val shiftDelayMs: Double?,
    /** The face while watching people, and while watching things. */
    val face: FaceFindings,
    val seconds: Double,
    /** Of the times the child had looked away and the phone called: how often the name, or another sound, brought them back. */
    val backToName: Tally = Tally(0, 0),
    val backToSound: Tally = Tally(0, 0),
    val looksPerMinute: Double? = null,
    val headSpeed: Double? = null,
)

/** Where the child was looking, for playing the session back to the health worker. */
data class ReplayPoint(val tMs: Long, val at: ScreenPoint)

object Analysis {
    /** Under half the frames usable and a clip does not count, as in SenseToKnow. */
    const val ENOUGH_FRAMES = 0.5

    /** The eyes need this long to arrive after something appears (Valliappan et al. 2020). */
    private const val ARRIVE_MS = 800L

    /** How far the eyes trail a gliding target at this speed. */
    private const val GLIDE_LAG_MS = 160L
    private const val HOLD_MS = 160L
    private const val MOVE = 0.16
    private const val MIDDLE = 0.08

    /** Every moment the child should have been looking at a known place. */
    fun looks(played: List<Played>, frames: List<GazeFrame>, screen: ScreenGeometry): List<CalibrationLook> = buildList {
        for (p in played) when (val scene = p.scene) {
            is Scene.Point -> {
                val seen = frames.within(p.startMs + ARRIVE_MS, p.endMs).filter { it.usable }
                // Halved, so a child who arrives late still gives one clean look. Nothing seen is no look,
                // and pieces of no size are an error.
                for (half in seen.chunked(maxOf(1, (seen.size + 1) / 2)).filter { it.size >= 5 }) add(look(half, scene.at, scene.id, screen))
            }
            is Scene.Glide -> {
                val step = 300L
                var t = p.startMs + ARRIVE_MS
                while (t + step <= p.endMs) {
                    val seen = frames.within(t, t + step).filter { it.usable }
                    val at = scene.at(t + step / 2 - p.startMs - GLIDE_LAG_MS)
                    // Grouped by place, so checking the fit never tests on a neighbour of what it learned from.
                    if (seen.size >= 4) add(look(seen, at, 100 + (at.x * 6).toInt(), screen))
                    t += step
                }
            }
            else -> Unit
        }
    }

    private fun look(frames: List<GazeFrame>, at: ScreenPoint, id: Int, screen: ScreenGeometry): CalibrationLook {
        val features = DoubleArray(EyeFeatures.COUNT) { i -> median(frames.map { it.features!![i] }) }
        val eyes = EyePosition(
            median(frames.map { it.eyes!!.x }), median(frames.map { it.eyes!!.y }), median(frames.map { it.eyes!!.distance }),
        )
        return CalibrationLook(features, screen.angleTo(at, eyes), id)
    }

    /** Smoothed points of gaze. A median ignores single bad frames without blurring real jumps. */
    fun path(frames: List<GazeFrame>, model: GazeModel, screen: ScreenGeometry): List<ReplayPoint> {
        val raw = frames.filter { it.usable }.map { ReplayPoint(it.tMs, screen.pointAt(model.angles(it.features!!), it.eyes!!)) }
        return raw.indices.map { i ->
            val near = (maxOf(0, i - 2)..minOf(raw.lastIndex, i + 2)).map { raw[it] }.filter { abs(it.tMs - raw[i].tMs) <= 150 }
            ReplayPoint(raw[i].tMs, ScreenPoint(median(near.map { it.at.x }), median(near.map { it.at.y })))
        }
    }

    /**
     * Whether a trial just shown can be scored: the child was seen, and was watching at the
     * moment that mattered. If not, it is worth showing again.
     */
    fun answers(p: Played, frames: List<GazeFrame>, model: GazeModel, screen: ScreenGeometry): Boolean {
        if (p.scene is Scene.NameCall) return nameAnswer(p, frames) != null
        if (!usable(p, frames)) return false
        // Without a calibration nothing would be gained by a repeat.
        if (model.calibration.level == GazeModel.Level.NONE) return true
        val path = path(frames, model, screen)
        return when (p.scene) {
            is Scene.Choice -> choiceTime(p, path) != null
            is Scene.Talk -> turnShares(p, path).size * 2 >= p.scene.turns
            is Scene.Cue -> cueing(p, path) != null
            is Scene.Shift -> shifting(p, path) != null
            else -> true
        }
    }

    fun run(played: List<Played>, frames: List<GazeFrame>, model: GazeModel, screen: ScreenGeometry): Findings {
        val path = steadied(path(frames, model, screen), played)
        val gazeKnown = model.calibration.level != GazeModel.Level.NONE
        fun trials(pick: (Scene) -> Boolean) = if (!gazeKnown) emptyList() else played.filter { pick(it.scene) && usable(it, frames) }

        // ---- children or patterns ----
        val choices = trials { it is Scene.Choice }.mapNotNull { choiceTime(it, path) }
        fun people(of: List<ChoiceTime>): Double? = of.takeIf { it.isNotEmpty() }?.let { l -> l.sumOf { it.people }.toDouble() / l.sumOf { it.both } }
        val leftShare = choices.takeIf { it.isNotEmpty() }?.let { l -> l.sumOf { it.left }.toDouble() / l.sumOf { it.both } }
        val bothSidesShown = choices.map { it.scene.peopleOn }.distinct().size == 2
        val stuck = leftShare != null && bothSidesShown && (leftShare > 0.85 || leftShare < 0.15)

        val turns = trials { it is Scene.Talk }.flatMap { turnShares(it, path) }
        val cues = trials { it is Scene.Cue }.mapNotNull { cueing(it, path) }
        val shifts = trials { it is Scene.Shift }.mapNotNull { shifting(it, path) }
        // Answering to a name is a turn of the head, so it needs no calibration.
        val names = played.filter { it.scene is Scene.NameCall }.mapNotNull { nameAnswer(it, frames) }
        val glide = played.filter { it.scene is Scene.Glide && usable(it, frames) }
            .mapNotNull { glideMatch(it, path) }.maxByOrNull { it.first }

        val showFrames = played.filter { it.scene.scored && it.scene !is Scene.NameCall }.flatMap { frames.within(it.startMs, it.endMs) }
        val watching = showFrames.takeIf { it.size > 30 }?.let { l -> l.count { FaceAnalysis.facing(it) }.toDouble() / l.size }

        return Findings(
            quality = quality(frames, model),
            watching = watching,
            peopleShare = if (choices.size >= 2 && bothSidesShown && !stuck) people(choices) else null,
            peopleShareOneChild = people(choices.filter { it.scene.company == Scene.Company.ONE_CHILD }),
            peopleShareTogether = people(choices.filter { it.scene.company == Scene.Company.TOGETHER }),
            choiceTrials = Tally(choices.size, played.count { it.scene is Scene.Choice }),
            stuckOnOneSide = stuck,
            speakerShare = turns.takeIf { it.size >= 4 }?.average(),
            cueFollowed = Tally(cues.count { it.right }, cues.size),
            cueDelayMs = cues.filter { it.right }.mapNotNull { it.delay?.toDouble() }.averageOrNull(),
            nameAnswered = Tally(names.count { it.right }, names.size),
            nameDelayMs = names.filter { it.right }.mapNotNull { it.delay?.toDouble() }.averageOrNull(),
            glideMatch = glide?.first,
            glideLagMs = glide?.second,
            shifted = Tally(shifts.count { it.right }, shifts.size),
            shiftDelayMs = shifts.filter { it.right }.mapNotNull { it.delay?.toDouble() }.takeIf { it.isNotEmpty() }?.let(::median),
            face = FaceAnalysis.of(played, frames),
            backToName = calledBack(played, frames, byName = true),
            backToSound = calledBack(played, frames, byName = false),
            looksPerMinute = if (gazeKnown) Movement.looksPerMinute(path) else null,
            headSpeed = Movement.headSpeed(frames),
            seconds = if (played.isEmpty()) 0.0 else (played.last().endMs - played.first().startMs) / 1000.0,
        )
    }

    /** Null when the child hardly looked at either side. */
    private fun choiceTime(p: Played, path: List<ReplayPoint>): ChoiceTime? {
        val scene = p.scene as Scene.Choice
        val time = sideTime(path, p.startMs + 300, p.endMs)
        val both = time.values.sum()
        return if (both < 2_500) null else ChoiceTime(scene, time.getValue(scene.peopleOn), both, time.getValue(Side.LEFT))
    }

    /** For each turn that was watched, the share of looking that went to whoever was talking. */
    private fun turnShares(p: Played, path: List<ReplayPoint>): List<Double> {
        val scene = p.scene as Scene.Talk
        return (0 until scene.turns).mapNotNull { n ->
            val from = p.startMs + Scene.Talk.LEAD_MS + n * Scene.Talk.TURN_MS
            val time = sideTime(path, from + 500, minOf(from + Scene.Talk.TURN_MS + 200, p.endMs))
            val both = time.values.sum()
            if (both < 600) null else time.getValue(scene.speakerAt(from - p.startMs + 1)!!).toDouble() / both
        }
    }

    /** Null unless the child was watching the face when it turned: only then is it a fair question. */
    private fun cueing(p: Played, path: List<ReplayPoint>): Cueing? {
        val from = p.startMs + Scene.Cue.TURN_AT_MS
        if (!inMiddle(path, from - 700, from + 200)) return null
        val first = firstMove(path, from - 700, from + 200, p.startMs + Scene.Cue.REWARD_AT_MS)
        return Cueing(first?.first == (p.scene as Scene.Cue).towards, first?.second?.minus(from))
    }

    private fun shifting(p: Played, path: List<ReplayPoint>): Cueing? {
        val from = p.startMs + Scene.Shift.APPEARS_AT_MS
        if (!inMiddle(path, from - 600, from + 100)) return null
        val first = firstMove(path, from - 600, from + 80, p.endMs)
        return Cueing(first?.first == (p.scene as Scene.Shift).to, first?.second?.minus(from))
    }

    private class ChoiceTime(val scene: Scene.Choice, val people: Long, val both: Long, val left: Long)
    private class Cueing(val right: Boolean, val delay: Long?)

    private fun List<Double>.averageOrNull() = if (isEmpty()) null else average()

    private fun List<GazeFrame>.within(from: Long, to: Long) = filter { it.tMs in from..to }

    private fun usable(p: Played, frames: List<GazeFrame>): Boolean {
        val f = frames.within(p.startMs, p.endMs)
        return f.size >= 10 && f.count { it.usable } >= f.size * ENOUGH_FRAMES
    }

    /** Which side a point is on; null in the middle strip or well off the screen. */
    private fun side(p: ScreenPoint): Side? = when {
        p.x < -0.45 || p.x > 1.45 || p.y < -1.0 || p.y > 2.0 -> null
        p.x < 0.5 - MIDDLE -> Side.LEFT
        p.x > 0.5 + MIDDLE -> Side.RIGHT
        else -> null
    }

    private fun sideTime(path: List<ReplayPoint>, from: Long, to: Long): Map<Side, Long> {
        val time = mutableMapOf(Side.LEFT to 0L, Side.RIGHT to 0L)
        for (i in 1 until path.size) {
            val p = path[i]
            if (p.tMs !in from..to) continue
            // Time and not frames, so a phone that drops frames does not count looks short.
            val dt = p.tMs - path[i - 1].tMs
            val s = side(p.at)
            if (s != null && dt <= 200) time[s] = time.getValue(s) + dt
        }
        return time
    }

    private fun inMiddle(path: List<ReplayPoint>, from: Long, to: Long): Boolean {
        val p = path.filter { it.tMs in from..to }
        return p.size >= 4 && p.count { it.at.x in 0.26..0.74 } >= p.size * 0.5
    }

    /**
     * Cancels slow drift. An attention-getter is the only thing on the screen, so where the
     * eyes seem to be while it plays shows how far off the measurement has wandered since
     * calibration, for instance after the child has shifted on a lap. The middle of three
     * getters is used, because a child may look elsewhere during any one of them.
     */
    private fun steadied(path: List<ReplayPoint>, played: List<Played>): List<ReplayPoint> {
        val anchors = played.filter { it.scene is Scene.Getter }.mapNotNull { p ->
            val seen = path.filter { it.tMs in maxOf(p.startMs + 400, p.endMs - 900)..p.endMs }
            if (seen.size < 6) return@mapNotNull null
            val dx = median(seen.map { it.at.x }) - 0.5
            val dy = median(seen.map { it.at.y }) - 0.5
            // Further off than this is a child looking elsewhere, not drift.
            if (abs(dx) > 0.25 || abs(dy) > 0.6) null else Triple((p.startMs + p.endMs) / 2, dx, dy)
        }
        if (anchors.size < 3) return path
        return path.map { p ->
            val near = anchors.sortedBy { abs(it.first - p.tMs) }.take(3)
            ReplayPoint(p.tMs, ScreenPoint(p.at.x - median(near.map { it.second }), p.at.y - median(near.map { it.third })))
        }
    }

    /**
     * The first clear move away from where the child was looking between [before] and [from],
     * and when it began. Judged from that place and not from the exact middle, so a small
     * error in the measurement cannot pick the side.
     */
    private fun firstMove(path: List<ReplayPoint>, before: Long, from: Long, to: Long): Pair<Side, Long>? {
        val home = median(path.filter { it.tMs in before..from }.map { it.at.x })
        var side: Side? = null
        var since = 0L
        for (p in path) {
            if (p.tMs !in from..to) continue
            val now = if (p.at.x < home - MOVE) Side.LEFT else if (p.at.x > home + MOVE) Side.RIGHT else null
            if (now != side) {
                side = now
                since = p.tMs
            }
            if (now != null && p.tMs - since >= HOLD_MS) return now to since
        }
        return null
    }

    /**
     * Whether the child turned round when called. The caller stands behind, so an answer is a
     * clear turn of the head, often so far that the face leaves the picture. The scene leaves
     * the five seconds for it that Perochon et al. 2021 allowed.
     *
     * Null when the child was already turned away, as there: then there was nothing to answer.
     */
    private fun nameAnswer(p: Played, frames: List<GazeFrame>): Cueing? {
        val call = p.startMs + Scene.NameCall.PROMPT_AT_MS
        val before = frames.within(call - 1_200, call).mapNotNull { it.head }
        if (before.size < 8) return null
        val yaw = median(before.map { it.yawDeg })
        if (abs(yaw) > FaceAnalysis.FACING_DEG) return null
        val pitch = median(before.map { it.pitchDeg })
        var turnedAt = -1L
        var lastTurn = 0.0
        var lastSeen = call
        var held = 0L
        var previous = call
        for (f in frames.within(call, p.endMs)) {
            val dt = (f.tMs - previous).coerceAtMost(200)
            previous = f.tMs
            val turn = f.head?.takeIf { f.face }?.let { hypot(it.yawDeg - yaw, (it.pitchDeg - pitch) * 0.6) }
            if (turn != null) { lastTurn = turn; lastSeen = f.tMs }
            val away = if (turn != null) turn >= TURN_DEG else lastTurn >= TURN_DEG / 2 && f.tMs - lastSeen < 3_000
            if (away) {
                if (turnedAt < 0) turnedAt = f.tMs
                held += dt
                if (held >= 250) return Cueing(true, turnedAt - call)
            } else {
                turnedAt = -1
                held = 0
            }
        }
        return Cueing(false, null)
    }

    private const val TURN_DEG = 22.0

    /**
     * A child who has looked away hears their name or another sound. Only a child who was
     * looking elsewhere just before counts; what is counted is whether they faced the screen
     * before the next sound. The other sounds are the yardstick: a child who comes back to
     * those and not to the name is telling more than one who comes back to nothing.
     */
    private fun calledBack(played: List<Played>, frames: List<GazeFrame>, byName: Boolean): Tally {
        var back = 0
        var calls = 0
        for (p in played) {
            val scene = p.scene as? Scene.Getter ?: continue
            for ((n, at) in listOf(Scene.Getter.CALLS_AT_MS, Scene.Getter.AGAIN_AT_MS).withIndex()) {
                if ((scene.callsName && n == 0 || !scene.callsName && scene.knowsName && n == 1) != byName) continue
                val from = p.startMs + at
                val until = minOf(p.endMs, from + if (n == 0) Scene.Getter.AGAIN_AT_MS - Scene.Getter.CALLS_AT_MS else scene.durationMs - Scene.Getter.AGAIN_AT_MS)
                if (until - from < 300) continue
                val before = frames.within(from - 400, from)
                if (before.size < 4 || before.any { FaceAnalysis.facing(it) }) continue
                calls++
                if (frames.within(from + 100, until).count { FaceAnalysis.facing(it) } >= 4) back++
            }
        }
        return Tally(back, calls)
    }

    private fun glideMatch(p: Played, path: List<ReplayPoint>): Pair<Double, Long>? {
        val scene = p.scene as Scene.Glide
        val points = path.filter { it.tMs in (p.startMs + ARRIVE_MS)..p.endMs }
        if (points.size < 40) return null
        return (0L..600L step 40).mapNotNull { lag ->
            correlation(points.map { it.at.x }, points.map { scene.at(it.tMs - p.startMs - lag).x })?.let { it to lag }
        }.maxByOrNull { it.first }?.let { it.first.coerceAtLeast(0.0) to it.second }
    }

    private fun quality(frames: List<GazeFrame>, model: GazeModel): Quality {
        val gaps = frames.zipWithNext { a, b -> (b.tMs - a.tMs).toDouble() }.filter { it > 0 }
        return Quality(
            framesPerSecond = if (gaps.isEmpty()) 0.0 else 1000 / median(gaps),
            faceShare = if (frames.isEmpty()) 0.0 else frames.count { it.face }.toDouble() / frames.size,
            usableShare = if (frames.isEmpty()) 0.0 else frames.count { it.usable }.toDouble() / frames.size,
            distanceCm = frames.mapNotNull { it.eyes?.distance }.takeIf { it.isNotEmpty() }?.let { median(it) / 10 },
            calibration = model.calibration,
        )
    }
}
