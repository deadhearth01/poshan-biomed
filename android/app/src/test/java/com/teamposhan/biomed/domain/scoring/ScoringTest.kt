package com.teamposhan.biomed.domain.scoring

import com.teamposhan.biomed.data.model.AssessmentAnswer
import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoringTest {

    /** Every question asked at [age] answered [default], except for [overrides]. */
    private fun answers(
        age: Float,
        default: ResponseType = ResponseType.YES_OBSERVED,
        vararg overrides: Pair<String, ResponseType?>,
    ): List<AssessmentAnswer> {
        val byId = overrides.toMap()
        byId.keys.forEach { id -> check(MilestoneBank.byId(id) != null) { "no such question: $id" } }
        return MilestoneBank.upTo(age).map {
            AssessmentAnswer(it.id, it.category, if (it.id in byId) byId[it.id] else default)
        }
    }

    private fun score(age: Float, answers: List<AssessmentAnswer>, chrono: Float = age) =
        Scoring.evaluate(age, chrono, answers)

    private fun ScoringOutput.of(category: AssessmentCategory) = categories.first { it.category == category }

    // ---- developmental quotient ----

    @Test fun `a child with every milestone scores 100 at every age`() {
        var age = 0.5f
        while (age <= 60f) {
            assertEquals("age $age", 100f, score(age, answers(age)).dq.dq, 0.5f)
            age += 0.5f
        }
    }

    @Test fun `half credit throughout gives half the quotient`() {
        listOf(2f, 9f, 12f, 24f, 47f, 60f).forEach { age ->
            assertEquals("age $age", 50f, score(age, answers(age, ResponseType.MAYBE)).dq.dq, 0.5f)
        }
    }

    @Test fun `a preterm child is measured against the corrected age they were screened at`() {
        val dq = score(7.7f, answers(7.7f), chrono = 10f).dq
        assertEquals(100f, dq.dq, 0.5f)
        assertEquals(10f, dq.chronologicalAgeMonths, 0f)
    }

    @Test fun `no milestones achieved scores zero`() =
        assertEquals(0f, score(24f, answers(24f, ResponseType.NOT_YET)).dq.dq, 0f)

    @Test fun `no answers scores zero and is not assessed`() {
        val out = score(12f, emptyList())
        assertEquals(DomainStatus.NOT_ASSESSED, Scoring.dqBand(out.dq.dq))
        assertTrue(out.categories.all { it.status == DomainStatus.NOT_ASSESSED })
        assertTrue(out.redFlags.isEmpty())
    }

    @Test fun `more milestones never lowers the quotient`() {
        val age = 20f
        var previous = -1f
        val questions = MilestoneBank.upTo(age)
        for (n in 0..questions.size) {
            val given = questions.mapIndexed { i, q ->
                AssessmentAnswer(q.id, q.category, if (i < n) ResponseType.YES_OBSERVED else ResponseType.NOT_YET)
            }
            val dq = score(age, given).dq.dq
            assertTrue("$n achieved: $dq < $previous", dq >= previous - 0.001f)
            previous = dq
        }
    }

    @Test fun `quotient bands`() {
        assertEquals(DomainStatus.ON_TRACK, Scoring.dqBand(85f))
        assertEquals(DomainStatus.CONCERN, Scoring.dqBand(84.9f))
        assertEquals(DomainStatus.CONCERN, Scoring.dqBand(70f))
        assertEquals(DomainStatus.DELAYED, Scoring.dqBand(69.9f))
    }

    // ---- domain status ----

    @Test fun `all achieved is on track with no flags`() {
        val out = score(18f, answers(18f))
        assertTrue(out.categories.all { it.status == DomainStatus.ON_TRACK && it.concerns == 0 })
        assertTrue(out.redFlags.isEmpty())
    }

    @Test fun `one miss in the current band is a concern`() {
        val out = score(14f, answers(14f, overrides = arrayOf("M13_18_GROSS_MOTOR_4" to ResponseType.NOT_YET)))
        assertEquals(DomainStatus.CONCERN, out.of(AssessmentCategory.GROSS_MOTOR).status)
        assertEquals(DomainStatus.ON_TRACK, out.of(AssessmentCategory.COMMUNICATION).status)
    }

    @Test fun `half the current band missed is a delay`() {
        val out = score(
            14f,
            answers(
                14f,
                overrides = arrayOf(
                    "M13_18_GROSS_MOTOR_3" to ResponseType.NOT_YET,
                    "M13_18_GROSS_MOTOR_4" to ResponseType.MAYBE,
                ),
            ),
        )
        assertEquals(DomainStatus.DELAYED, out.of(AssessmentCategory.GROSS_MOTOR).status)
    }

    @Test fun `a miss from an earlier band is a delay and names the band`() {
        val r = score(14f, answers(14f, overrides = arrayOf("M4_6_FINE_MOTOR_3" to ResponseType.NOT_YET)))
            .of(AssessmentCategory.FINE_MOTOR)
        assertEquals(DomainStatus.DELAYED, r.status)
        assertEquals(1, r.missedEarlier.size)
        assertEquals("4–6 months", r.earliestMissBand)
    }

    @Test fun `not sure changes nothing in any result`() {
        val all = answers(14f)
        val one = answers(14f, overrides = arrayOf("M13_18_SOCIAL_EMOTIONAL_1" to ResponseType.NOT_SURE))
        val r = score(14f, one).of(AssessmentCategory.SOCIAL_EMOTIONAL)
        assertEquals(DomainStatus.ON_TRACK, r.status)
        assertEquals(0, r.concerns)
        assertEquals(score(14f, all).dq.dq, score(14f, one).dq.dq, 0.01f)
        // Sure of nothing at all is not "on track", it is not known.
        val none = score(14f, all.map { it.copy(response = ResponseType.NOT_SURE) })
        assertTrue(none.categories.all { it.status == DomainStatus.NOT_ASSESSED && it.redFlags.isEmpty() })
        // A whole age left open: the rest decides.
        val open = score(14f, all.map { if (it.questionId.startsWith("M4_6")) it.copy(response = ResponseType.NOT_SURE) else it })
        assertEquals(100f, open.dq.dq, 0.01f)
        assertEquals(14f, open.dq.developmentalAgeMonths, 0.01f)
    }

    @Test fun `points are added up by kind, by age and together`() {
        val asked = MilestoneBank.asked(14f)
        val given = asked.mapIndexed { i, q -> AssessmentAnswer(q.id, q.category, listOf(ResponseType.YES_OBSERVED, ResponseType.MAYBE, ResponseType.NOT_YET, ResponseType.NOT_SURE)[i % 4]) }
        val r = MilestoneScores.of(given, 14f)
        fun count(type: ResponseType) = given.count { it.response == type }
        assertEquals(count(ResponseType.YES_OBSERVED) + count(ResponseType.MAYBE) * 0.5f, r.all.points, 0f)
        assertEquals(asked.size - count(ResponseType.NOT_SURE), r.all.outOf)
        assertEquals(count(ResponseType.NOT_SURE), r.notSure.size)
        for (sum in listOf(r.areas.map { it.score }, r.byAge.values.toList(), r.areas.flatMap { it.byAge.values })) {
            assertEquals(r.all.points, sum.map { it.points }.sum(), 0f)
            assertEquals(r.all.outOf, sum.sumOf { it.outOf })
        }
        assertEquals("7.5 / 9", MilestoneScores.Score(7, 1, 1, 3).label)
        assertEquals("-", MilestoneScores.Score(0, 0, 0, 3).label)
    }

    @Test fun `no skill is asked twice, and one answer goes to every age it belongs to`() {
        for (age in listOf(1f, 5f, 8f, 11f, 14f, 20f, 30f, 40f, 59f)) {
            val asked = MilestoneBank.asked(age)
            assertEquals("$age", asked.size, asked.map { MilestoneBank.skillOf(it.id) }.distinct().size)
            // Nothing is lost by it: every question up to this age has its answer.
            assertEquals("$age", MilestoneBank.upTo(age).map { it.id }.toSet(), asked.flatMap { MilestoneBank.answeredBy(it.id, age) }.map { it.id }.toSet())
        }
        assertEquals(listOf("Does your child respond to their name?"), MilestoneBank.asked(11f).map { it.text }.filter { "name?" in it })
        assertEquals(123 - 12, MilestoneBank.asked(59f).size)
    }

    // ---- red flags ----

    @Test fun `every red flag points at a real question in its own domain, already asked at that age`() {
        MilestoneBank.redFlags.forEach { flag ->
            val q = MilestoneBank.byId(flag.questionId)
            assertTrue("${flag.label}: missing question", q != null)
            assertEquals(flag.label, flag.category, q!!.category)
            assertTrue(flag.label, q.band.minMonths <= flag.ageMonths - 0.5f)
        }
    }

    @Test fun `every red flag fires on not yet, and on nothing else`() {
        MilestoneBank.redFlags.forEach { flag ->
            val age = flag.ageMonths.toFloat()
            fun labels(r: ResponseType) =
                score(age, answers(age, overrides = arrayOf(flag.questionId to r))).redFlags.map { it.label }
            assertTrue(flag.label, flag.label in labels(ResponseType.NOT_YET))
            assertTrue(flag.label, flag.label !in labels(ResponseType.NOT_SURE))
            assertTrue(flag.label, flag.label !in labels(ResponseType.MAYBE))
            assertTrue(flag.label, flag.label !in labels(ResponseType.YES_OBSERVED))
        }
    }

    @Test fun `a red flag waits for its age`() {
        val walk = arrayOf("M13_18_GROSS_MOTOR_2" to ResponseType.NOT_YET)
        assertTrue(score(14f, answers(14f, overrides = walk)).redFlags.isEmpty())
        assertEquals(DomainStatus.DELAYED, score(18f, answers(18f, overrides = walk)).of(AssessmentCategory.GROSS_MOTOR).status)
    }

    @Test fun `question ids are unique and the bank is complete`() {
        val all = MilestoneBank.all()
        assertEquals(123, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        all.forEach { assertEquals(it, MilestoneBank.byId(it.id)) }
    }
}
