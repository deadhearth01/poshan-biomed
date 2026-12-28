package com.teamposhan.biomed.domain.schedule

import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class AssessmentScheduleTest {
    private fun done(age: Float) =
        AssessmentSession("s$age", "c", ageMonthsAtAssessment = age, status = SessionStatus.COMPLETED)
    private fun status(at: Int, age: Float, vararg s: AssessmentSession) =
        AssessmentSchedule.timeline(age, s.toList()).first { it.ageMonths == at }.status

    @Test fun `a screen at six months satisfies the six month contact`() =
        assertEquals(VisitStatus.COMPLETED, status(6, 6.2f, done(6.2f)))

    @Test fun `a screen at four months does not satisfy the six month contact`() {
        assertEquals(VisitStatus.COMPLETED, status(4, 6.2f, done(4.2f)))
        assertEquals(VisitStatus.DUE, status(6, 6.2f, done(4.2f)))
    }

    @Test fun `contacts become due then overdue`() {
        assertEquals(VisitStatus.UPCOMING, status(9, 8f))
        assertEquals(VisitStatus.DUE, status(9, 9f))
        assertEquals(VisitStatus.OVERDUE, status(9, 10.6f))
    }
}
