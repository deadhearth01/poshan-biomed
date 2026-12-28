package com.teamposhan.biomed.domain.growth

import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.GrowthZ
import com.teamposhan.biomed.data.model.MuacBand
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.growth.GrowthStandards.Metric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrowthTest {

    /** SD values as printed (to 0.1) in the WHO weight- and length-for-age tables. */
    @Test fun `matches the published WHO tables`() {
        fun check(metric: Metric, sex: Sex, age: Float, z: Float, printed: Float) =
            assertEquals(
                "$metric $sex $age z=$z", printed,
                GrowthStandards.valueAt(GrowthStandards.lmsAt(metric, sex, age), z), 0.051f,
            )
        check(Metric.WEIGHT_FOR_AGE, Sex.MALE, 12f, -3f, 6.9f)
        check(Metric.WEIGHT_FOR_AGE, Sex.MALE, 12f, -2f, 7.7f)
        check(Metric.WEIGHT_FOR_AGE, Sex.MALE, 12f, 0f, 9.6f)
        check(Metric.WEIGHT_FOR_AGE, Sex.MALE, 12f, 2f, 12.0f)
        check(Metric.WEIGHT_FOR_AGE, Sex.FEMALE, 12f, -3f, 6.3f)
        check(Metric.WEIGHT_FOR_AGE, Sex.FEMALE, 12f, -2f, 7.0f)
        check(Metric.WEIGHT_FOR_AGE, Sex.FEMALE, 12f, 2f, 11.5f)
        check(Metric.LENGTH_FOR_AGE, Sex.MALE, 12f, -2f, 71.0f)
        check(Metric.LENGTH_FOR_AGE, Sex.FEMALE, 12f, -2f, 68.9f)
        check(Metric.LENGTH_FOR_AGE, Sex.MALE, 60f, 0f, 110.0f)
    }

    @Test fun `z and value are inverses for every indicator`() {
        for (metric in Metric.entries) for (sex in listOf(Sex.MALE, Sex.FEMALE)) {
            var age = GrowthStandards.firstMonth(metric)
            while (age <= 60f) {
                for (z in listOf(-3f, -2f, 0f, 2f)) {
                    val row = GrowthStandards.lmsAt(metric, sex, age)
                    assertEquals("$metric $sex $age", z, GrowthStandards.zFrom(row, GrowthStandards.valueAt(row, z)), 0.01f)
                }
                age += 0.5f
            }
        }
    }

    @Test fun `tables have one row per month in order`() {
        listOf(
            WhoLms.weightBoys, WhoLms.weightGirls, WhoLms.heightBoys, WhoLms.heightGirls,
            WhoLms.bmiBoys, WhoLms.bmiGirls,
        ).forEach { t -> assertEquals((0..60).map { it.toFloat() }, t.map { it.month }) }
        listOf(WhoLms.muacBoys, WhoLms.muacGirls).forEach { t ->
            assertEquals((3..60).map { it.toFloat() }, t.map { it.month })
        }
    }

    @Test fun `missing measurements stay missing`() {
        val z = GrowthStandards.z(Sex.MALE, 12f, 9.6f, null)
        assertEquals(0f, z.weightForAge!!, 0.05f)
        assertNull(z.heightForAge)
        assertNull(z.bmiForAge)
        assertNull(GrowthStandards.z(Sex.MALE, 2f, null, null, 120f).muacForAge)
    }

    @Test fun `muac cut-offs`() {
        fun band(mm: Float, age: Float = 24f) = GrowthInterpretation.muacBand(mm, age)
        assertEquals(MuacBand.SAM, band(114.9f))
        assertEquals(MuacBand.MAM, band(115f))
        assertEquals(MuacBand.MAM, band(124.9f))
        assertEquals(MuacBand.NORMAL, band(125f))
        assertEquals(MuacBand.NOT_APPLICABLE, band(110f, 5.9f))
    }

    @Test fun `muac covers the whole of the fifty-ninth month`() {
        assertEquals(MuacBand.SAM, GrowthInterpretation.muacBand(110f, 59.6f))
        assertEquals(MuacBand.NOT_APPLICABLE, GrowthInterpretation.muacBand(110f, 60f))
        assertTrue(MuacTrigger.evaluate(Sex.MALE, 59.6f, 10f, 90f) is MuacTrigger.Decision.Required)
        assertEquals(MuacTrigger.Decision.OutOfAgeRange, MuacTrigger.evaluate(Sex.MALE, 60f, 10f, 90f))
    }

    @Test fun `arm tape is prompted by either low measurement and cleared only by both`() {
        assertTrue(MuacTrigger.evaluate(Sex.MALE, 12f, 7f, null) is MuacTrigger.Decision.Required)
        assertEquals(MuacTrigger.Decision.NeedsWeightAndHeight, MuacTrigger.evaluate(Sex.MALE, 12f, 9.6f, null))
        assertTrue(MuacTrigger.evaluate(Sex.MALE, 12f, 9.6f, 75.7f) is MuacTrigger.Decision.NotNeeded)
    }

    @Test fun `findings are ordered worst first`() {
        val f = GrowthInterpretation.findings(GrowthZ(-3.5f, -2.5f, 0f), 120f, 4f)
        assertEquals(DomainStatus.DELAYED, f.first().severity)
        assertEquals(DomainStatus.NOT_ASSESSED, f.last().severity)
    }

    @Test fun `percentiles`() {
        assertEquals(50f, GrowthStandards.percentile(0f), 0.01f)
        assertEquals(2.28f, GrowthStandards.percentile(-2f), 0.01f)
        assertEquals(97.72f, GrowthStandards.percentile(2f), 0.01f)
    }
}
