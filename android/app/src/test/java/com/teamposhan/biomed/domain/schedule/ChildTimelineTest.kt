package com.teamposhan.biomed.domain.schedule

import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChildTimelineTest {
    private fun visit(id: String, age: Float, done: Boolean = true) =
        AssessmentSession(id = id, childId = "c", startedAt = (age * 1000).toLong(), ageMonthsAtAssessment = age, status = if (done) SessionStatus.COMPLETED else SessionStatus.DRAFT)
    private fun ChildTimeline.states() = checks.associate { it.months to it.state }

    @Test fun `twelve checks from two months to five years`() =
        assertEquals(listOf(2, 4, 6, 9, 12, 15, 18, 24, 30, 36, 48, 60), ChildTimeline.of(0f, emptyList()).checks.map { it.months })

    @Test fun `a child who comes late has one thing to do, not five`() {
        val line = ChildTimeline.of(14f, emptyList())
        assertEquals(12, line.now?.months)
        assertEquals(listOf(2, 4, 6, 9), line.checks.filter { it.state == CheckState.WITH_NOW }.map { it.months })
        assertEquals(15, line.next?.months)
        assertEquals(0, line.settled)
    }

    @Test fun `one visit makes up for the ones before`() {
        val line = ChildTimeline.of(14f, listOf(visit("a", 14f)))
        assertNull(line.now)
        assertEquals(5, line.settled)
        // It belongs to none of the twelve, and is shown all the same.
        assertEquals(listOf("a"), line.extra.map { it.id })
        assertEquals(CheckState.AHEAD, line.states()[15])
        // A month later the next one is due.
        assertEquals(15, ChildTimeline.of(14.6f, listOf(visit("a", 14f))).now?.months)
    }

    @Test fun `a visit at the right age is that check`() {
        val line = ChildTimeline.of(13f, listOf(visit("a", 9f), visit("b", 12f)))
        assertEquals(mapOf(2 to CheckState.CAUGHT_UP, 4 to CheckState.CAUGHT_UP, 6 to CheckState.CAUGHT_UP, 9 to CheckState.DONE, 12 to CheckState.DONE), line.states().filterKeys { it <= 12 })
        assertEquals(listOf("a", "b"), line.checks.mapNotNull { it.visit?.id })
        assertEquals(0, line.extra.size)
    }

    @Test fun `every visit is shown exactly once`() {
        val visits = listOf(visit("a", 4.2f), visit("b", 6f), visit("c", 6.3f), visit("d", 14f), visit("e", 18f), visit("f", 20f), visit("g", 24.5f, done = false))
        for (age in 2..60) {
            val line = ChildTimeline.of(age.toFloat(), visits.filter { it.ageMonthsAtAssessment <= age })
            val shown = line.checks.mapNotNull { it.visit?.id } + line.extra.map { it.id }
            assertEquals("at $age months", visits.filter { it.ageMonthsAtAssessment <= age }.map { it.id }.sorted(), shown.sorted())
        }
    }

    @Test fun `something begun is gone on with`() {
        val line = ChildTimeline.of(9.2f, listOf(visit("a", 9f, done = false)))
        assertEquals(CheckState.STARTED, line.now?.state)
        assertEquals(9, line.now?.months)
    }

    @Test fun `never more than one to do`() {
        for (tenths in 0..700) for (visits in listOf(emptyList(), listOf(visit("a", 5f)), listOf(visit("a", 9f, done = false)))) {
            val line = ChildTimeline.of(tenths / 10f, visits.filter { it.ageMonthsAtAssessment <= tenths / 10f })
            assertEquals(true, line.checks.count { it.state == CheckState.NOW || it.state == CheckState.STARTED } <= 1)
        }
    }
}
