package com.teamposhan.biomed.domain.immunization

import org.junit.Assert.assertEquals
import org.junit.Test

class ImmunizationTest {
    @Test fun `overdue only after the grace period`() {
        assertEquals(0f, ImmunizationSchedule.overdueFraction(30, emptySet()), 0f)
        assertEquals(1f, ImmunizationSchedule.overdueFraction(31, emptySet()), 0f)
        assertEquals(0f, ImmunizationSchedule.overdueFraction(31, setOf("bcg", "opv0", "hepb0")), 0f)
        assertEquals(1, ImmunizationSchedule.overdueCount(31, setOf("bcg", "opv0")))
    }
    @Test fun `dose ids are unique`() =
        assertEquals(ImmunizationSchedule.doses.size, ImmunizationSchedule.doses.map { it.id }.toSet().size)
}
