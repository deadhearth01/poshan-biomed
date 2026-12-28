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
        val f = Analysis.run(director.played, frames, emptyList(), director.model, VirtualChild.phone)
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
        assertTrue(baby.none { it is Scene.NameCall || it is Scene.Bubbles })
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
    private fun read(child: VirtualChild, age: Double = 28.0) = Reading.of(VirtualChild.play(child, age).second, age)

    @Test fun `ordinary children are not flagged`() {
        val outcomes = (1..20).map { read(VirtualChild(it)).outcome }
        assertTrue(outcomes.none { it == Reading.Outcome.ASK }, "$outcomes")
        assertTrue(outcomes.count { it == Reading.Outcome.NOTHING_NOTED } >= 18, "$outcomes")
    }

    @Test fun `several things together ask for a check`() {
        val outcomes = (1..10).map { read(VirtualChild(it, people = 0.12, followsCue = 0.05, answersName = 0)).outcome }
        assertTrue(outcomes.count { it == Reading.Outcome.ASK } >= 9, "$outcomes")
    }

    @Test fun `too little seen is never read as fine`() {
        val r = read(VirtualChild(3, ignoresCalibration = true))
        assertEquals(Reading.Outcome.NOT_ENOUGH, r.outcome)
    }

    @Test fun `no judgement outside the ages that were studied`() {
        assertEquals(Reading.Outcome.RECORD_ONLY, read(VirtualChild(1, ageMonths = 55.0, people = 0.1), 55.0).outcome)
    }
}
