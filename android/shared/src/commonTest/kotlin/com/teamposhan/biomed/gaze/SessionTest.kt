package com.teamposhan.biomed.gaze

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionTest {

    private fun play(child: VirtualChild, age: Double = 28.0) = VirtualChild.play(child, age)

    @Test fun `a child who watches is measured correctly`() {
        for (seed in 1..8) {
            val child = VirtualChild(seed)
            val (director, f) = play(child)
            val c = f.quality.calibration
            assertTrue(c.level != GazeModel.Level.NONE, "seed $seed: $c")
            assertTrue(c.errorX!! < 3.5, "seed $seed: error ${c.errorX}")
            assertEquals(child.truePeopleShare, assertNotNull(f.peopleShare), 0.07, "seed $seed")
            assertTrue(f.speakerShare!! > 0.68, "seed $seed speaker ${f.speakerShare}")
            assertEquals(4, f.cueFollowed.of, "seed $seed cues")
            assertEquals(child.trueCues, f.cueFollowed.count, "seed $seed cues")
            assertEquals(Tally(3, 3), f.nameAnswered, "seed $seed")
            assertEquals(1_300.0, f.nameDelayMs!!, 350.0, "seed $seed")
            assertTrue(f.shifted.count >= 3, "seed $seed shifts ${f.shifted}")
            assertTrue(f.shiftDelayMs!! in 250.0..700.0, "seed $seed shift delay ${f.shiftDelayMs}")
            assertTrue(f.glideMatch!! > 0.8, "seed $seed glide ${f.glideMatch}")
            assertTrue(f.watching!! > 0.8, "seed $seed watching ${f.watching}")
            assertTrue(f.seconds < 330, "session took ${f.seconds}s")
            assertTrue(director.played.none { it.scene is Scene.Getter && it.endMs - it.startMs > 3_000 }, "waited for a child who was already looking")
        }
    }

    @Test fun `preferring patterns is seen as that`() {
        for (seed in 1..6) {
            val child = VirtualChild(seed, people = 0.2)
            val (_, f) = play(child)
            assertEquals(child.truePeopleShare, assertNotNull(f.peopleShare, "seed $seed"), 0.07, "seed $seed")
        }
    }

    @Test fun `different children get different answers`() {
        val shares = listOf(0.15, 0.35, 0.55, 0.75, 0.9).map { p -> (1..5).map { play(VirtualChild(it, people = p)).second.peopleShare!! }.average() }
        assertTrue(shares.zipWithNext().all { (a, b) -> b > a + 0.08 }, "$shares")
    }

    @Test fun `not following a talker or a look is seen`() {
        val children = (1..6).map { VirtualChild(it, followsTalk = 0.5, followsCue = 0.1) }
        val f = children.map { play(it).second }
        assertEquals(0.5, f.map { it.speakerShare!! }.average(), 0.12)
        children.zip(f).forEach { (c, r) -> assertEquals(c.trueCues, r.cueFollowed.count) }
    }

    @Test fun `not answering to their name is seen and needs no calibration`() {
        val (_, f) = play(VirtualChild(3, answersName = 1, ignoresCalibration = true))
        assertEquals(GazeModel.Level.NONE, f.quality.calibration.level)
        assertEquals(Tally(1, 3), f.nameAnswered)
    }

    @Test fun `a child who ignored the targets gets no gaze result rather than a wrong one`() {
        for (seed in 1..8) {
            val (_, f) = play(VirtualChild(seed, ignoresCalibration = true))
            if (f.quality.calibration.level == GazeModel.Level.NONE) {
                assertNull(f.peopleShare); assertNull(f.speakerShare); assertEquals(0, f.cueFollowed.of)
            }
        }
        val refused = (1..20).count { play(VirtualChild(it, ignoresCalibration = true)).second.quality.calibration.level == GazeModel.Level.NONE }
        assertTrue(refused >= 18, "refused only $refused of 20")
    }

    @Test fun `staring at one side is not taken for a preference`() {
        val child = VirtualChild(2)
        val (director, _) = play(child)
        // The same child's calibration, followed by a session spent staring at the left edge.
        val starer = VirtualChild(2, staresAt = ScreenPoint(0.15, 0.5))
        val from = director.played.first { it.scene is Scene.Choice }.startMs
        val frames = director.frames.map { f ->
            val p = director.played.firstOrNull { f.tMs in it.startMs..it.endMs }
            if (f.tMs < from || p == null) f else starer.frame(f.tMs, p.scene, f.tMs - p.startMs, 0, VirtualChild.phone, false)
        }
        val f = Analysis.run(director.played, frames, director.model, VirtualChild.phone)
        assertTrue(f.stuckOnOneSide)
        assertNull(f.peopleShare)
    }

    @Test fun `moving and turning after calibration does not spoil it`() {
        for (seed in 1..6) {
            val child = VirtualChild(seed, shiftMm = 45.0, turnDeg = 9.0)
            val (_, f) = play(child)
            assertEquals(child.truePeopleShare, assertNotNull(f.peopleShare, "seed $seed"), 0.12, "seed $seed")
        }
    }

    @Test fun `a trial the camera missed is shown again`() {
        val plain = play(VirtualChild(4)).first
        val index = plain.played.indexOfFirst { it.scene is Scene.Choice }
        val (director, f) = play(VirtualChild(4, hiddenDuring = setOf(index)))
        assertEquals(plain.played.count { it.scene is Scene.Choice } + 1, director.played.count { it.scene is Scene.Choice })
        assertEquals(6, f.choiceTrials.count)
    }

    @Test fun `sides are always balanced and babies are spared what they cannot do`() {
        for (seed in 0..50) {
            val plan = SessionPlan.tasks(30.0, seed)
            fun even(l: List<Side>) = assertEquals(0, l.count { it == Side.LEFT } - l.count { it == Side.RIGHT }, "seed $seed")
            even(plan.filterIsInstance<Scene.Cue>().map { it.towards })
            even(plan.filterIsInstance<Scene.Shift>().map { it.to })
            assertTrue(abs(plan.filterIsInstance<Scene.Choice>().sumOf { if (it.peopleOn == Side.LEFT) 1L else -1L }) <= 2)
        }
        val baby = SessionPlan.tasks(10.0, 1)
        assertTrue(baby.none { it is Scene.NameCall })
        assertTrue(TouchGame.forAge(10.0).isEmpty())
        assertEquals(listOf(TouchGame.BUBBLES), TouchGame.forAge(18.0))
        assertEquals(TouchGame.entries, TouchGame.forAge(30.0))
    }

    @Test fun `a worrying answer is asked again before the end`() {
        for (seed in 1..6) {
            val (director, f) = play(VirtualChild(seed, people = 0.15, followsCue = 0.0, answersName = 0))
            assertEquals(4, director.played.count { it.scene is Scene.NameCall }, "seed $seed")
            assertEquals(8, director.played.count { it.scene is Scene.Choice }, "seed $seed")
            assertEquals(6, f.cueFollowed.of, "seed $seed")
        }
        val (director, _) = play(VirtualChild(1))
        assertEquals(3, director.played.count { it.scene is Scene.NameCall }, "an ordinary child is not kept longer")
        assertEquals(6, director.played.count { it.scene is Scene.Choice })
    }

    @Test fun `a child who settles late is still measured, from the beginning`() {
        for (seed in 1..6) {
            val child = VirtualChild(seed, settlesAfterMs = 75_000)
            val (director, f) = play(child)
            assertTrue(director.played.count { it.scene is Scene.Glide } >= 3, "seed $seed tried again")
            assertTrue(f.quality.calibration.level != GazeModel.Level.NONE, "seed $seed ${f.quality.calibration}")
            assertEquals(child.truePeopleShare, assertNotNull(f.peopleShare, "seed $seed"), 0.1, "seed $seed")
        }
    }

    @Test fun `the getters this child likes are used more, and never twice in a row`() {
        val (director, _) = play(VirtualChild(3, likesGetters = setOf(1, 3, 4)))
        val looks = director.played.mapNotNull { (it.scene as? Scene.Getter)?.look }
        assertTrue(looks.zipWithNext().all { (a, b) -> a != b }, "$looks")
        assertEquals((0..5).toSet(), looks.take(6).toSet(), "each is tried once")
        assertTrue(looks.drop(6).all { it in setOf(1, 3, 4) }, "$looks")
    }

    @Test fun `the face is measured for people and for things`() {
        val f = (1..6).map { play(VirtualChild(it, turnsFromPeople = 0.35, turnsFromThings = 0.05, smilesAtPeople = 0.4)).second.face }
        assertEquals(0.65, f.map { it.people!!.facing }.average(), 0.08)
        assertTrue(f.all { it.things!!.facing > 0.88 }, "${f.map { it.things?.facing }}")
        assertEquals(0.4, f.map { it.people!!.smiling!! }.average(), 0.12)
        assertTrue(f.all { it.things!!.smiling!! < 0.05 })
        assertTrue(f.all { it.people!!.blinksPerMinute!! in 4.0..25.0 }, "${f.map { it.people?.blinksPerMinute }}")
        assertTrue(f.all { it.things!!.headMovement!! in 0.02..0.6 }, "${f.map { it.things?.headMovement }}")
    }

    @Test fun `a butterfly followed well and badly`() {
        val flights = Flight.all(3)
        assertEquals(2, flights.count { it.toRight })
        for (f in flights) {
            val xs = (0..f.durationMs step 100).map { f.at(it).x }
            assertTrue(xs.zipWithNext().all { (a, b) -> if (f.toRight) b > a else b < a }, "never flies backwards")
            assertTrue((0..f.durationMs step 100).all { f.at(it).y in 0.15..0.9 }, "stays on the screen")
        }
        fun finger(lag: Long, offMm: Double, until: Long = 9_000) = flights.map { f ->
            f to (0..until step 16).map { t -> FingerPoint(t, f.at((t - lag).coerceAtLeast(0)).let { ScreenPoint(it.x, it.y + offMm / VirtualChild.phone.heightMm) }) } + FingerPoint(until + 1, null)
        }
        val good = Touch.following(finger(0, 3.0), VirtualChild.phone)!!
        assertEquals(3.0, good.missMm!!, 0.2)
        assertTrue(good.touching > 0.98)
        val slow = Touch.following(finger(400, 0.0), VirtualChild.phone)!!
        assertEquals(400.0, slow.lagMs!!.toDouble(), 60.0)
        assertNull(Touch.following(finger(0, 0.0, until = 1_500), VirtualChild.phone)!!.missMm, "hardly touched: no answer, not a bad one")
    }

    @Test fun `the whole face steadies the corners of the eyes`() {
        val random = kotlin.random.Random(4)
        val solid = Array(478) { doubleArrayOf((random.nextDouble() - 0.5) * 140, (random.nextDouble() - 0.5) * 180, random.nextDouble() * 60) }
        fun view(yaw: Double, noise: Double): Triple<FloatArray, FloatArray, Pair<FloatArray, FloatArray>> {
            val c = kotlin.math.cos(yaw); val s = kotlin.math.sin(yaw)
            val x = FloatArray(478); val y = FloatArray(478); val z = FloatArray(478)
            for (i in 0 until 478) {
                val (px, py, pz) = solid[i]
                x[i] = (300 + c * px + s * pz + random.gaussian() * noise).toFloat()
                y[i] = (220 - py + random.gaussian() * noise).toFloat()
                z[i] = (-(-s * px + c * pz) + random.gaussian() * noise).toFloat()
            }
            // Column by column, y up and z towards the viewer.
            return Triple(x, y, z to floatArrayOf(c.toFloat(), 0f, (-s).toFloat(), 0f, 0f, 1f, 0f, 0f, s.toFloat(), 0f, c.toFloat(), 0f, 0f, 0f, 0f, 1f))
        }
        val shape = FaceShape()
        assertTrue(shape.corners(view(0.0, 0.0).first, view(0.0, 0.0).second)[0] == view(0.0, 0.0).first[33], "nothing learned yet, so the plain points")
        repeat(120) { val (x, y, zm) = view(random.gaussian() * 0.15, 0.8); shape.learn(x, y, zm.first, zm.second) }
        var plain = 0.0
        var steady = 0.0
        repeat(80) {
            val yaw = random.gaussian() * 0.15
            val (tx, ty, _) = view(yaw, 0.0)
            val (x, y, _) = view(yaw, 0.8)
            val c = shape.corners(x, y)
            plain += abs(x[33] - tx[33]) + abs(y[263] - ty[263])
            steady += abs(c[0] - tx[33]) + abs(c[7] - ty[263])
        }
        assertTrue(steady < plain * 0.65, "steady $steady plain $plain")
    }

    @Test fun `an iris edge is found to a fraction of a pixel`() {
        for (trueShift in listOf(-1.4, -0.6, 0.0, 0.5, 1.7)) {
            val cx = 60 + trueShift
            val image = IrisEdge.Luma { x, y ->
                val d = kotlin.math.hypot(x - cx, y - 40.0)
                (60 + 130 / (1 + kotlin.math.exp(-(d - 9) * 2.2))).toInt()
            }
            // Halved by design: the answer is averaged with the landmark's.
            assertEquals(trueShift / 2, IrisEdge.shift(image, 120, 80, 60.0, 40.0, 9.0), 0.15)
        }
        assertEquals(0.0, IrisEdge.shift({ _, _ -> 128 }, 120, 80, 60.0, 40.0, 9.0), "no edge, no correction")
    }
}

class ReadingTest {
    private fun findings(child: VirtualChild, age: Double = 28.0) = VirtualChild.play(child, age).second
    private fun read(child: VirtualChild, age: Double = 28.0) = Reading.of(findings(child, age), age)

    @Test fun `ordinary children are not flagged`() {
        val outcomes = (1..20).map { read(VirtualChild(it)).outcome }
        assertTrue(outcomes.none { it == Reading.Outcome.ASK }, "$outcomes")
        assertTrue(outcomes.count { it == Reading.Outcome.NOTHING_NOTED } >= 18, "$outcomes")
    }

    @Test fun `several things together ask for a check`() {
        val outcomes = (1..10).map { read(VirtualChild(it, people = 0.12, followsCue = 0.05, answersName = 0)).outcome }
        assertTrue(outcomes.count { it == Reading.Outcome.ASK } >= 9, "$outcomes")
    }

    @Test fun `one thing asks for a repeat, and the same thing twice for a check`() {
        val f = findings(VirtualChild(2, people = 0.1))
        assertEquals(Reading.Outcome.WATCH, Reading.of(f, 28.0).outcome)
        assertEquals(Reading.Outcome.WATCH, Reading.of(f, 28.0, before = setOf(Reading.Topic.NAME)).outcome, "something else last time")
        assertEquals(Reading.Outcome.ASK, Reading.of(f, 28.0, before = setOf(Reading.Topic.PEOPLE)).outcome)
    }

    @Test fun `answering one call in three is nothing to worry about`() {
        // 43 of every 100 typical toddlers answered fewer than two of three (Perochon et al. 2021).
        val r = read(VirtualChild(2, answersName = 1))
        assertEquals(false, r.notes.first { it.topic == Reading.Topic.NAME }.standsOut)
        assertEquals(Reading.Outcome.NOTHING_NOTED, r.outcome)
    }

    @Test fun `turning from people is noted, being restless is not`() {
        fun noted(vararg children: VirtualChild) = children.map { c ->
            val f = findings(c)
            Triple(Reading.of(f, 28.0).notes.firstOrNull { it.topic == Reading.Topic.FACING }?.standsOut, f.face.people?.facing, f.face.things?.facing)
        }
        val turning = noted(*Array(6) { VirtualChild(it + 1, turnsFromPeople = 0.45) })
        assertTrue(turning.all { it.first == true }, "$turning")
        val restless = noted(*Array(6) { VirtualChild(it + 1, turnsFromPeople = 0.35, turnsFromThings = 0.35) })
        assertTrue(restless.none { it.first == true }, "$restless")
        val ordinary = noted(*Array(10) { VirtualChild(it + 1) })
        assertTrue(ordinary.none { it.first == true }, "$ordinary")
    }

    @Test fun `too little seen is never read as fine`() {
        val r = read(VirtualChild(3, ignoresCalibration = true))
        assertEquals(Reading.Outcome.NOT_ENOUGH, r.outcome)
    }

    @Test fun `no judgement outside the ages that were studied`() {
        assertEquals(Reading.Outcome.RECORD_ONLY, read(VirtualChild(1, ageMonths = 55.0, people = 0.1), 55.0).outcome)
    }
}
