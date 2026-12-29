package com.teamposhan.biomed.gaze

import kotlin.math.PI
import kotlin.random.Random

/**
 * A made-up child in front of a made-up phone, whose behaviour is known exactly.
 *
 * Eyes differ from the average in size and aim, the picture is noisy, the head sways, and
 * looks arrive a quarter of a second late, so the engine is given what it would really get.
 */
class VirtualChild(
    seed: Int,
    ageMonths: Double = 28.0,
    /** Share of looking spent on people rather than patterns. */
    val people: Double = 0.7,
    val followsTalk: Double = 0.85,
    val followsCue: Double = 0.9,
    val answersName: Int = 3,
    /** Where they look whatever is shown; null for a child who watches. */
    val staresAt: ScreenPoint? = null,
    val ignoresCalibration: Boolean = false,
    /** Scenes, by order of showing, during which the face cannot be seen. */
    val hiddenDuring: Set<Int> = emptySet(),
    /** Moves and turns this much after calibration. */
    val shiftMm: Double = 0.0,
    val turnDeg: Double = 0.0,
    /** Pays no attention to the first targets, then settles. */
    val settlesAfterMs: Long = 0,
    /** Share of the time turned away while people, or things, are shown. */
    val turnsFromPeople: Double = 0.0,
    val turnsFromThings: Double = 0.0,
    val smilesAtPeople: Double = 0.3,
    /** Which attention-getters this child cares for; the others are ignored for a while. */
    val likesGetters: Set<Int> = (0..5).toSet(),
    /** Looks away at every attention-getter and comes back only to the name, or only to other sounds. */
    val comesBackTo: String? = null,
    /** Share of the time the lips move, as in babbling. */
    val babbles: Double = 0.0,
) {
    private val random = Random(seed)

    /** The lips have dice of their own, so that adding them changed nothing else about these children. */
    private val lipDice = Random(seed + 1_000)
    private val average = EyeGeometry.forAge(ageMonths)
    private val eye = EyeGeometry(
        average.ipd * (0.94 + 0.12 * random.nextDouble()), average.eyeWidth * (0.92 + 0.16 * random.nextDouble()),
        average.turnRadius * (0.92 + 0.16 * random.nextDouble()), average.cornerDepth * (0.8 + 0.4 * random.nextDouble()),
    )
    private val aimX = random.gaussian() * 1.8
    private val aimY = random.gaussian() * 3.0
    private var swayX = 0.0
    private var swayYaw = 0.0
    private var swayPitch = 0.0
    private var look = ScreenPoint(0.5, 0.5)
    private var pending: Pair<Long, ScreenPoint>? = null
    private var choiceUntil = 0L
    private var choice = ScreenPoint(0.5, 0.5)
    private var called = 0
    private var sceneShown = -1
    private var blinkUntil = 0L
    private var awayUntil = 0L
    private var smileUntil = 0L
    private var babbleUntil = 0L
    private var began = -1L
    private var onPeople = 0
    private var onEither = 0

    private var driftX = 0.0
    private var driftY = 0.0
    private val cueLooks = LinkedHashMap<Int, Boolean>()

    /** How many cues were really followed. */
    val trueCues: Int get() = cueLooks.values.count { it }

    /** What this child really did, to hold the engine's answer against. */
    val truePeopleShare: Double get() = onPeople.toDouble() / onEither

    private fun at(side: Side) = ScreenPoint(if (side == Side.LEFT) 0.2 else 0.8, 0.5 + random.gaussian() * 0.08)

    private fun wanted(scene: Scene, t: Long, now: Long): ScreenPoint {
        staresAt?.let { return it }
        val ignoresCalibration = ignoresCalibration || now - began < settlesAfterMs
        fun hold(ms: Long, pick: () -> ScreenPoint): ScreenPoint {
            if (now >= choiceUntil) { choice = pick(); choiceUntil = now + ms }
            return choice
        }
        return when (scene) {
            is Scene.Point -> if (ignoresCalibration) hold(1_500) { ScreenPoint(random.nextDouble(), random.nextDouble()) } else scene.at
            is Scene.Glide -> if (ignoresCalibration) hold(1_500) { ScreenPoint(random.nextDouble(), random.nextDouble()) } else scene.at(maxOf(0, t - 160))
            is Scene.Choice -> hold(700 + random.nextLong(900)) { at(if (random.nextDouble() < people) scene.peopleOn else scene.peopleOn.other) }
            is Scene.Talk -> scene.speakerAt(maxOf(0, t - 350))?.let { s ->
                hold(500) { at(if (random.nextDouble() < followsTalk) s else s.other) }
            } ?: ScreenPoint(0.5, 0.5)
            is Scene.Cue -> if (t < Scene.Cue.TURN_AT_MS + 500) ScreenPoint(0.5, 0.45) else
                hold(9_000) { at(if (random.nextDouble() < followsCue) scene.towards else scene.towards.other) }
            is Scene.Shift -> if (t < Scene.Shift.APPEARS_AT_MS + 200) ScreenPoint(0.5, 0.5) else hold(9_000) { at(scene.to) }
            else -> ScreenPoint(0.5, 0.5)
        }
    }

    fun frame(now: Long, scene: Scene?, t: Long, shown: Int, screen: ScreenGeometry, calibrated: Boolean): GazeFrame {
        if (began < 0) began = now
        if (shown != sceneShown) { sceneShown = shown; choiceUntil = 0 }
        if (shown in hiddenDuring) return GazeFrame(now, face = false)
        val target = scene?.let { wanted(it, t, now) } ?: look
        // The smooth following of a glide has its own delay; a jump takes a quarter second.
        if (scene is Scene.Glide && !ignoresCalibration && staresAt == null) look = target else {
            if (target != look && pending?.second != target) pending = now + 230 to target
            pending?.let { if (now >= it.first) { look = it.second; pending = null } }
        }
        if (scene is Scene.Cue && t > 4_000) cueLooks[shown] = (look.x < 0.5) == (scene.towards == Side.LEFT)
        if (scene is Scene.Choice && t > 300) {
            onEither++
            if ((look.x < 0.5) == (scene.peopleOn == Side.LEFT)) onPeople++
        }
        swayX = swayX * 0.98 + random.gaussian() * 1.2
        swayYaw = swayYaw * 0.97 + random.gaussian() * 0.5
        swayPitch = swayPitch * 0.97 + random.gaussian() * 0.4
        var yaw = swayYaw + (look.x - 0.5) * 8 + if (calibrated) turnDeg else 0.0
        val pitch = swayPitch + 6
        if (scene is Scene.NameCall) {
            if (t < 40) called++
            val since = t - Scene.NameCall.PROMPT_AT_MS - 1_100
            if (since in 0..1_600 && called <= answersName) yaw += minOf(75.0, since * 0.15)
        }
        val people = scene != null && FaceAnalysis.showsPeople(scene)
        val turns = if (people) turnsFromPeople else if (scene != null && scene !is Scene.Getter && FaceAnalysis.showsThings(scene)) turnsFromThings else 0.0
        // One second at a time, often enough to make up the share.
        if (now >= awayUntil && random.nextDouble() < turns / (1 - turns) * 0.042) awayUntil = now + 1_000
        if (now < awayUntil) yaw += 42
        if (scene is Scene.Getter && scene.look !in likesGetters && t < 3_500) yaw += 42
        if (scene is Scene.Getter && comesBackTo != null) {
            val nameAt = if (scene.callsName) Scene.Getter.CALLS_AT_MS else Scene.Getter.AGAIN_AT_MS
            val soundAt = if (scene.callsName) Scene.Getter.AGAIN_AT_MS else Scene.Getter.CALLS_AT_MS
            if (t < (if (comesBackTo == "name") nameAt else soundAt) + 500) yaw += 42
        }
        if (kotlin.math.abs(yaw) > 55) return GazeFrame(now, face = false)
        if (now >= blinkUntil && random.nextDouble() < 0.01) blinkUntil = now + 130
        val head = HeadAngles(yaw * PI / 180, pitch * PI / 180, 0.0)
        val eyes = EyePosition(screen.widthMm / 2 - screen.cameraX + swayX + if (calibrated) shiftMm else 0.0, 25.0 - screen.cameraY + screen.heightMm / 2, 340.0)
        val gap = average.ipd / eyes.distance * 700
        val place = HeadPlace((eyes.x / eyes.distance * 700 + random.gaussian() * 0.6).toFloat(), (300 + random.gaussian() * 0.6).toFloat(), gap.toFloat())
        if (people && now >= smileUntil && random.nextDouble() < smilesAtPeople / (1 - smilesAtPeople) * 0.042) smileUntil = now + 1_000
        if (now >= babbleUntil && lipDice.nextDouble() < babbles / (1 - babbles) * 0.021) babbleUntil = now + 2_000
        val lips = Lips(if (now < babbleUntil) (0.12 + 0.12 * kotlin.math.sin(now / 90.0)).toFloat() else 0.02f + (lipDice.gaussian() * 0.008).toFloat(), 0.8f + (lipDice.gaussian() * 0.01).toFloat())
        val expression = Expression(if (now < smileUntil) 0.8f else 0.05f, 0.2f, 0.02f)
        if (now < blinkUntil) return GazeFrame(now, face = true, head = head, eyes = eyes, eyesOpen = false, expression = expression, place = place, lips = lips)
        val a = screen.angleTo(look, eyes)
        val seen = eye.observe((a.x + aimX) * PI / 180, (a.y + aimY) * PI / 180, head, eyes.distance)
        // Real landmarks are wrong in ways that last a second or so, not only frame by frame.
        // Sized to give the 2 to 2.5 degree error measured on real people.
        driftX = driftX * 0.96 + random.gaussian() * 0.0034
        driftY = driftY * 0.96 + random.gaussian() * 0.0045
        seen[0] += driftX
        seen[1] += driftY
        seen[2] += driftY
        val noise = doubleArrayOf(0.010, 0.012, 0.012, 0.016, 0.02, 0.03)
        return GazeFrame(now, true, DoubleArray(6) { seen[it] + random.gaussian() * noise[it] }, eyes, head, eyesOpen = true, expression = expression, place = place, lips = lips)
    }

    companion object {
        /** A 6.5 inch phone on its side, camera in the middle of the left edge. */
        val phone = ScreenGeometry(widthMm = 150.0, heightMm = 68.0, cameraX = 4.0, cameraY = 34.0)

        fun play(child: VirtualChild, ageMonths: Double = 28.0, seed: Int = 5, knowsName: Boolean = false, each: (SessionDirector) -> Unit = {}): Pair<SessionDirector, Findings> {
            val director = SessionDirector(phone, ageMonths, seed, knowsName = knowsName)
            var now = 1_000L
            var nextFrame = now
            while (now < 900_000) {
                val scene = director.update(now)
                each(director)
                if (director.finished) break
                if (now >= nextFrame) {
                    val calibrated = director.played.any { it.scene is Scene.Choice } || scene is Scene.Choice
                    director.onFrame(child.frame(now, scene, director.timeInScene(now), director.played.size, phone, calibrated))
                    nextFrame += 42
                }
                now += 14
            }
            return director to Analysis.run(director.played, director.frames, director.model, phone)
        }
    }
}
