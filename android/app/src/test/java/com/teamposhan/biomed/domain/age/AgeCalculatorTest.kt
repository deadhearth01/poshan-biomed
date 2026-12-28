package com.teamposhan.biomed.domain.age

import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Sex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class AgeCalculatorTest {
    private val today = LocalDate.of(2026, 6, 1)
    private fun child(days: Long, weeks: Int?) = ChildProfile(
        "c", "c", today.minusDays(days).toEpochDay(), Sex.FEMALE,
        bornPremature = weeks != null, gestationalAgeWeeks = weeks,
    )

    @Test fun `correction applies below 37 weeks and under 24 months only`() {
        assertEquals(300f / 30.4375f - 70f / 30.4375f, AgeCalculator.assessmentMonths(child(300, 30), today), 0.01f)
        assertNull(AgeCalculator.correctedMonths(child(300, 37), today))
        assertNull(AgeCalculator.correctedMonths(child(300, null), today))
        assertNull(AgeCalculator.correctedMonths(child(740, 30), today))
    }

    @Test fun `corrected age never goes below zero`() =
        assertEquals(0f, AgeCalculator.correctedMonths(child(10, 28), today)!!, 0f)
}
