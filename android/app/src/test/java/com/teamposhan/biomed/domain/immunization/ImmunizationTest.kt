package com.teamposhan.biomed.domain.immunization

import org.junit.Assert.assertEquals
import org.junit.Test

class ImmunizationTest {
    private fun status(id: String, ageDays: Int, given: Set<String> = emptySet()) =
        ImmunizationSchedule.statusFor(ageDays, given, includeIap = true).first { it.dose.id == id }.status

    /** An empty record means the card has not been entered, not that the child had nothing. */
    @Test fun `nothing is called overdue until the card has been entered`() {
        assertEquals(0, ImmunizationSchedule.overdueCount(700, emptySet()))
        assertEquals(0f, ImmunizationSchedule.overdueFraction(700, emptySet()), 0f)
    }

    @Test fun `a child who had none of them is overdue for all that can still be given`() {
        val none = setOf(ImmunizationSchedule.NONE_GIVEN)
        // At 31 days only BCG can still be caught up: the other two birth doses have passed.
        assertEquals(0, ImmunizationSchedule.overdueCount(30, none))
        assertEquals(1, ImmunizationSchedule.overdueCount(31, none))
        assertEquals(1f, ImmunizationSchedule.overdueFraction(31, none), 0f)
    }

    @Test fun `overdue only after the month of grace`() {
        assertEquals(DoseStatus.DUE_SOON, status("opv1", 42 + 30))
        assertEquals(DoseStatus.OVERDUE, status("opv1", 42 + 31))
        assertEquals(DoseStatus.UPCOMING, status("opv1", 42 - 16))
        assertEquals(DoseStatus.DUE_SOON, status("opv1", 42 - 15))
    }

    @Test fun `birth doses pass and are not chased`() {
        assertEquals(DoseStatus.PASSED, status("hepb0", 2))
        assertEquals(DoseStatus.DUE_SOON, status("opv0", 15))
        assertEquals(DoseStatus.PASSED, status("opv0", 16))
        assertEquals(DoseStatus.OVERDUE, status("bcg", 365))
        assertEquals(DoseStatus.PASSED, status("bcg", 366))
        assertEquals(DoseStatus.GIVEN, status("bcg", 900, setOf("bcg")))
    }

    @Test fun `the share overdue counts only what was due`() {
        // 100 days: the six week doses are late or given, the later ones are not counted.
        val given = setOf("bcg", "opv1", "penta1", "rvv1")
        assertEquals(2, ImmunizationSchedule.overdueCount(100, given))
        assertEquals(2f / 6f, ImmunizationSchedule.overdueFraction(100, given), 1e-6f)
    }

    @Test fun `dose ids are unique`() =
        assertEquals(ImmunizationSchedule.doses.size, ImmunizationSchedule.doses.map { it.id }.toSet().size)
}
