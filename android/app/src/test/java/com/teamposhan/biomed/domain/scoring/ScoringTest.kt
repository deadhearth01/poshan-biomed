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

    @Test fun `not sure is a concern and is listed`() {
        val r = score(14f, answers(14f, overrides = arrayOf("M13_18_SOCIAL_EMOTIONAL_1" to ResponseType.NOT_SURE)))
            .of(AssessmentCategory.SOCIAL_EMOTIONAL)
        assertEquals(DomainStatus.CONCERN, r.status)
        assertTrue(r.redFlags.single().startsWith("Caregiver unsure"))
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

    @Test fun `every red flag fires on no and not sure, but not on yes or maybe`() {
        MilestoneBank.redFlags.forEach { flag ->
            val age = flag.ageMonths.toFloat()
            fun labels(r: ResponseType) =
                score(age, answers(age, overrides = arrayOf(flag.questionId to r))).redFlags.map { it.label }
            assertTrue(flag.label, flag.label in labels(ResponseType.NOT_YET))
            assertTrue(flag.label, flag.label in labels(ResponseType.NOT_SURE))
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
