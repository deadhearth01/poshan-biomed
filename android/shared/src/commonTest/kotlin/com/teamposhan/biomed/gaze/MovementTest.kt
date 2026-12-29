package com.teamposhan.biomed.gaze

import com.teamposhan.biomed.data.model.MovementTrack
import com.teamposhan.biomed.domain.attention.GameScore
import com.teamposhan.biomed.domain.attention.Games
import com.teamposhan.biomed.domain.attention.toResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What is recorded of the eyes, the head and the lips, the points, and calling a child back. */
class MovementTest {
    @Test fun `the track follows the whole game second by second`() {
        val (director, _) = VirtualChild.play(VirtualChild(3, babbles = 0.3))
        val m = assertNotNull(Movement.track(director.played, director.frames, Analysis.path(director.frames, director.model, VirtualChild.phone)))
        val seconds = ((director.played.last().endMs - director.played.first().startMs) / 1_000).toInt()
        assertEquals(seconds, m.seconds)
        for (l in listOf(m.headTurn, m.headNod, m.lipsOpen, m.smile)) assertEquals(seconds, l.size)
        assertEquals(MovementTrack.LEARNING, m.scenes.first().kind)
        assertEquals(1, m.scenes.takeWhile { it.kind == MovementTrack.LEARNING }.size, "seven targets are one thing to the family")
        assertTrue(m.scenes.zipWithNext().all { (a, b) -> a.at <= b.at })
        // While two friends talk the eyes go from one side to the other.
        val talk = director.played.first { it.scene is Scene.Talk }
        val from = ((talk.startMs - director.played.first().startMs) / 1_000).toInt()
        val during = m.eyesAcross.subList(from + 2, from + 18).filter { it != MovementTrack.UNSEEN }
        assertTrue(during.any { it < 40 } && during.any { it > 60 }, "$during")
    }

    @Test fun `a hidden face leaves a gap and not a nought`() {
        val (director, _) = VirtualChild.play(VirtualChild(3, hiddenDuring = setOf(10)))
        val m = assertNotNull(Movement.track(director.played, director.frames, emptyList()))
        assertTrue(m.eyesAcross.all { it == MovementTrack.UNSEEN }, "no eyes without a calibration")
        assertTrue(m.headTurn.any { it == MovementTrack.UNSEEN } && m.headTurn.any { it != MovementTrack.UNSEEN })
    }

    @Test fun `a face that is hidden at any moment never ends the game with a crash`() {
        // Seen on a real phone: no picture of the eyes during a whole target.
        for (hidden in listOf(setOf(0), setOf(1), setOf(3, 4), (0..7).toSet(), (0..200).toSet(), (0..200 step 2).toSet(), setOf(8, 9, 10, 11, 12))) {
            val (director, f) = VirtualChild.play(VirtualChild(2, hiddenDuring = hidden), knowsName = true)
            assertTrue(director.finished, "$hidden")
            Movement.track(director.played, director.frames, Analysis.path(director.frames, director.model, VirtualChild.phone))
            GameScore.of(f.toResult(Reading.of(f, 28.0), Games(), false))
        }
    }

    @Test fun `moving lips are told from still ones`() {
        fun moving(share: Double) = (1..4).map { VirtualChild.play(VirtualChild(it, babbles = share)).second.face.people!!.lipsMoving!! }.average()
        assertTrue(moving(0.0) < 0.05, "${moving(0.0)}")
        // A little over four tenths: a second in which the lips stop counts as one in which they moved.
        assertTrue(moving(0.4) in 0.35..0.65, "${moving(0.4)}")
    }

    @Test fun `eyes that stay put are told from eyes that wander`() {
        val still = VirtualChild.play(VirtualChild(2, staresAt = ScreenPoint(0.5, 0.5))).second.looksPerMinute
        val lively = assertNotNull(VirtualChild.play(VirtualChild(2)).second.looksPerMinute)
        assertTrue(lively > 12, "$lively")
        assertTrue(still == null || still < lively / 2, "still $still lively $lively")
    }

    @Test fun `coming back to the name is told from coming back to other sounds`() {
        val name = VirtualChild.play(VirtualChild(4, comesBackTo = "name"), knowsName = true).second
        assertTrue(name.backToName.of >= 5 && name.backToName.share > 0.8, "${name.backToName}")
        assertTrue(name.backToSound.of >= 5 && name.backToSound.share < 0.2, "${name.backToSound}")
        val sound = VirtualChild.play(VirtualChild(4, comesBackTo = "sound"), knowsName = true).second
        assertTrue(sound.backToName.share < 0.2 && sound.backToSound.share > 0.8, "${sound.backToName} ${sound.backToSound}")
        val watching = VirtualChild.play(VirtualChild(4), knowsName = true).second
        assertEquals(0, watching.backToName.of, "a child who is looking is not called")
        assertEquals(0, VirtualChild.play(VirtualChild(4, comesBackTo = "sound")).second.backToName.of, "no voice, no name")
    }

    @Test fun `the count of films goes up by one and ends at the last`() {
        for (seed in 1..4) {
            val seen = ArrayList<Pair<Int, Int>>()
            VirtualChild.play(VirtualChild(seed, answersName = if (seed == 1) 0 else 3)) { d -> (d.part to d.parts).let { if (seen.lastOrNull() != it) seen += it } }
            assertEquals(1, seen.first().first)
            assertTrue(seen.zipWithNext().all { (a, b) -> b.first - a.first in 0..1 && b.second >= a.second }, "$seen")
            assertEquals(seen.last().second, seen.last().first)
            assertTrue(seen.first().second in 14..24, "${seen.first()}")
        }
    }

    @Test fun `what comes next is known in time to get it ready`() {
        var ready = 0
        var all = 0
        var coming: Scene? = null
        VirtualChild.play(VirtualChild(1)) { d ->
            if (coming?.scored == true && d.coming !== coming) ready++
            coming = d.coming
            all = d.played.count { it.scene.scored }
        }
        assertTrue(ready >= all - 1, "$ready of $all")
    }

    /** How far the ring is from the target, in shares of the width, over all the moments when that is known. */
    private fun ringOff(child: VirtualChild, learns: Boolean): Double {
        val (d, _) = VirtualChild.play(child)
        val live = LiveGaze(VirtualChild.phone)
        val start = GazeModel.forAge(28.0)
        val far = ArrayList<Double>()
        for (p in d.played) for (f in d.frames.filter { it.tMs in p.startMs..p.endMs }) {
            val target = LiveGaze.target(p.scene, f.tMs - p.startMs)
            live.add(f, start, if (learns) target else null)
            if (p.scene is Scene.Getter && target != null) live.at?.let { far += kotlin.math.abs(it.x - target.x) }
        }
        return far.sorted()[far.size / 2]
    }

    @Test fun `the ring is near the target even before the eyes are calibrated`() {
        val seeds = 1..8
        val with = seeds.map { ringOff(VirtualChild(it, shiftMm = 30.0, turnDeg = 6.0), learns = true) }
        val without = seeds.map { ringOff(VirtualChild(it, shiftMm = 30.0, turnDeg = 6.0), learns = false) }
        assertTrue(with.average() < without.average() * 0.8, "with ${with.average()} without ${without.average()}")
        assertTrue(with.all { it < 0.1 }, "$with")
    }

    @Test fun `the ring rests through a blink and is gone when the child is`() {
        val (d, _) = VirtualChild.play(VirtualChild(1))
        val live = LiveGaze(VirtualChild.phone)
        val open = d.frames.filter { it.usable }.take(20)
        open.forEach { live.add(it, d.model) }
        val end = open.last().tMs
        for (t in 40L..400L step 40) live.add(GazeFrame(end + t, face = true), d.model)
        assertNotNull(live.at); assertTrue(!live.seen)
        for (t in 440L..1_400L step 40) live.add(GazeFrame(end + t, face = false), d.model)
        assertNull(live.at)
    }

    private fun result(child: VirtualChild, age: Double = 28.0) = VirtualChild.play(child, age).second.let { it.toResult(Reading.of(it, age), Games(), false) }

    @Test fun `an ordinary child has around eighty points and one who struggles far fewer`() {
        val ordinary = (1..8).map { assertNotNull(GameScore.of(result(VirtualChild(it)))).points }
        assertTrue(ordinary.all { it in 72..100 }, "$ordinary")
        val struggling = (1..8).map { assertNotNull(GameScore.of(result(VirtualChild(it, people = 0.15, followsTalk = 0.4, followsCue = 0.1, answersName = 0)))).points }
        assertTrue(struggling.all { it < 60 }, "$struggling")
        assertTrue(ordinary.min() - struggling.max() > 15, "$ordinary $struggling")
    }

    @Test fun `no points without enough to go by`() {
        assertNull(GameScore.of(com.teamposhan.biomed.data.model.AttentionResult()))
        val r = result(VirtualChild(1))
        assertNull(GameScore.of(r.copy(advancedView = true)))
        assertNull(GameScore.of(r.copy(speakerShare = null, cuesSeen = 0, namesCalled = 0, disengagementRatio = null)))
    }

    @Test fun `names are found however they are spelled`() {
        val lines = listOf("Asha,Aasha|आशा|ఆశ", "Karthik,Kartik|कार्तिक|కార్తీక్", "Pooja,Puja|पूजा|పూజ", "Lakshmi,Laxmi|लक्ष्मी|లక్ష్మి", "Fatima,Fathima|फ़ातिमा|ఫాతిమా")
        fun find(s: String) = NameKeys.find(s, lines.asSequence())
        for (s in listOf("Asha", "aasha", "ASHA DEVI", "Asha (sample)", "आशा", "ఆశ రెడ్డి", " Asha ")) assertEquals("asha", find(s), s)
        for (s in listOf("Karthik", "Kartik", "karthick")) assertEquals("karthik", find(s), s)
        assertEquals("pooja", find("Puja")); assertEquals("lakshmi", find("Laxmi")); assertEquals("fatima", find("Fathima"))
        for (s in listOf("Ash", "Bhuvan", "", "A", "Kart")) assertNull(find(s), s)
    }
}
