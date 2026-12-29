package com.teamposhan.biomed.domain.growth

import com.teamposhan.biomed.data.model.Measured
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.AssessmentSession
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
        assertEquals(MuacTrigger.Reason.BOTH_LOW, MuacTrigger.reason(Sex.MALE, 59.6f, 10f, 90f))
        assertNull(MuacTrigger.reason(Sex.MALE, 60f, 10f, 90f))
        assertNull(MuacTrigger.reason(Sex.MALE, 5.9f, 4f, 55f))
    }

    @Test fun `the arm is asked for only when the charts are badly low`() {
        fun reason(kg: Float?, cm: Float?) = MuacTrigger.reason(Sex.MALE, 12f, kg, cm)
        assertNull("usual", reason(9.6f, 75.7f))
        assertNull("nothing written", reason(null, null))
        // A little low in one of the two is not enough.
        assertNull("weight a little low", reason(7.6f, 74f))
        assertNull("height a little low", reason(9f, 70.5f))
        assertEquals(MuacTrigger.Reason.BOTH_LOW, reason(7.6f, 70.5f))
        assertEquals(MuacTrigger.Reason.WEIGHT, reason(6.6f, null))
        assertEquals(MuacTrigger.Reason.HEIGHT, reason(9f, 67f))
        // Tall enough and heavy enough for the age, and still far too thin for the height.
        assertEquals(MuacTrigger.Reason.THIN, reason(7.8f, 80f))
    }

    @Test fun `every weight and height is in one place`() {
        val day = java.time.LocalDate.now().toEpochDay()
        val noon = { d: Long -> java.time.LocalDate.ofEpochDay(d).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
        val child = ChildProfile("c", "A", day - 460, Sex.MALE, baselineWeightKg = 4f, createdAt = noon(day - 400), measurements = listOf(Measured(day - 30, 9f, 74f), Measured(day - 200, 7f, 67f)))
        val visit = AssessmentSession("s", "c", startedAt = noon(day - 30), growth = GrowthMeasurement(noon(day - 30), 8.8f, 73f, 131f))
        val log = GrowthLog.of(child, listOf(visit))
        assertEquals(listOf(day - 400, day - 200, day - 30), log.map { it.day })
        // Corrected with the plus button on the same day: that number counts, the arm stays.
        assertEquals(GrowthLog.Entry(day - 30, 9f, 74f, 131f, single = true), log.last())
        assertNull(GrowthLog.fresh(child, listOf(visit)))
        assertEquals(8f, GrowthLog.fresh(child.copy(measurements = listOf(Measured(day - 2, 8f))), emptyList())!!.weightKg)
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
