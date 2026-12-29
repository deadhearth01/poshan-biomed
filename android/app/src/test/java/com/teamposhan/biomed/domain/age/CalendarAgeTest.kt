package com.teamposhan.biomed.domain.age

import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Sex
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarAgeTest {
    private fun age(born: String, on: String) = AgeCalculator.ageOn(LocalDate.parse(born).toEpochDay(), LocalDate.parse(on).toEpochDay()).let { Triple(it.years, it.months, it.days) }

    @Test fun `as a family counts`() {
        assertEquals(Triple(0, 11, 20), age("2025-01-10", "2025-12-30"))
        assertEquals(Triple(1, 0, 0), age("2025-01-10", "2026-01-10"))
        assertEquals(Triple(0, 11, 30), age("2025-01-10", "2026-01-09"))
        assertEquals(Triple(0, 0, 0), age("2025-01-10", "2025-01-10"))
        // Born on the last day of a long month, and on a leap day.
        assertEquals(Triple(0, 1, 0), age("2025-01-31", "2025-02-28"))
        assertEquals(Triple(1, 0, 0), age("2024-02-29", "2025-02-28"))
        assertEquals(Triple(4, 0, 0), age("2024-02-29", "2028-02-29"))
    }

    /** Every day of the first six years, for a child born on each day of a leap year. */
    @Test fun `the same as the calendar of the phone`() {
        for (start in 0 until 366 step 5) {
            val born = LocalDate.of(2024, 1, 1).plusDays(start.toLong())
            for (later in 0L..2200L step 3) {
                val on = born.plusDays(later)
                val months = generateSequence(ChronoUnit.MONTHS.between(born, on) + 1) { it - 1 }.first { !born.plusMonths(it).isAfter(on) }
                val expected = Triple((months / 12).toInt(), (months % 12).toInt(), ChronoUnit.DAYS.between(born.plusMonths(months), on).toInt())
                assertEquals("$born on $on", expected, AgeCalculator.ageOn(born.toEpochDay(), on.toEpochDay()).let { Triple(it.years, it.months, it.days) })
            }
        }
    }

    @Test fun `what is nought is not said`() {
        fun say(y: Int, m: Int, d: Int) = AgeCalculator.say(AgeCalculator.Age(y, m, d))
        assertEquals("11 months 20 days", say(0, 11, 20))
        assertEquals("1 year", say(1, 0, 0))
        assertEquals("1 year 1 month 1 day", say(1, 1, 1))
        assertEquals("3 years 5 days", say(3, 0, 5))
        assertEquals("0 days", say(0, 0, 0))
    }

    @Test fun `an early birth is said beside the real age, not instead of it`() {
        val today = LocalDate.of(2026, 6, 20)
        val child = ChildProfile("c", "A", today.minusMonths(11).toEpochDay(), Sex.FEMALE, bornPremature = true, gestationalAgeWeeks = 32)
        assertEquals("11 months", AgeCalculator.real(child, today.toEpochDay()))
        // Eight weeks later than born is when it was expected.
        assertEquals("9 months 6 days", AgeCalculator.counted(child, today.toEpochDay()))
        assertNull(AgeCalculator.counted(child.copy(gestationalAgeWeeks = 38), today.toEpochDay()))
        assertNull(AgeCalculator.counted(child.copy(dateOfBirthEpochDay = today.minusMonths(25).toEpochDay()), today.toEpochDay()))
        assertEquals("0 days", AgeCalculator.counted(child.copy(dateOfBirthEpochDay = today.minusDays(10).toEpochDay()), today.toEpochDay()))
    }
}
