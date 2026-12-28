package com.teamposhan.biomed.domain.growth

import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.growth.GrowthStandards.Metric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GrowthInterpretationTest {
    /** Under five, the WHO calls a child overweight above +2 SD and obese above +3 (de Onis 2010). */
    @Test fun `overweight starts above two, not one`() {
        fun name(z: Float) = GrowthInterpretation.bmiForAge(z).label
        assertEquals("Weight for height normal", name(1f))
        assertEquals("Slightly heavy for height", name(2f))
        assertEquals(DomainStatus.ON_TRACK, GrowthInterpretation.bmiForAge(2f).severity)
        assertEquals("Overweight", name(3f))
        assertEquals("Obesity", name(3.1f))
        assertEquals("Weight for height normal", name(-2f))
        assertEquals("Wasting", name(-3f))
        assertEquals("Severe wasting", name(-3.1f))
    }

    @Test fun `the arm is judged in millimetres between six months and five years`() {
        fun status(mm: Float, age: Float = 20f) = GrowthInterpretation.muacFinding(mm, age).severity
        assertEquals(DomainStatus.DELAYED, status(114.9f))
        assertEquals(DomainStatus.CONCERN, status(115f))
        assertEquals(DomainStatus.CONCERN, status(124.9f))
        assertEquals(DomainStatus.ON_TRACK, status(125f))
        assertEquals(DomainStatus.NOT_ASSESSED, status(110f, age = 5.9f))
    }

    @Test fun `a child recorded as neither is measured against the middle, not as a boy`() {
        for (metric in Metric.entries) for (age in listOf(4f, 18.5f, 50f)) {
            val (boy, girl, other) = listOf(Sex.MALE, Sex.FEMALE, Sex.OTHER).map { GrowthStandards.lmsAt(metric, it, age).m }
            assertTrue("$metric $age", other in minOf(boy, girl)..maxOf(boy, girl))
            assertEquals((boy + girl) / 2, other, 1e-4f)
        }
    }
}
