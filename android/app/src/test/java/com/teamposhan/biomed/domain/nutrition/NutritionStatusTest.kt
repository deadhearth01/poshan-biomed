package com.teamposhan.biomed.domain.nutrition

import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.GrowthZ
import com.teamposhan.biomed.data.model.ResponseType
import org.junit.Assert.assertEquals
import org.junit.Test

class NutritionStatusTest {
    private val visit = AssessmentSession("s", "c", ageMonthsAtAssessment = 14f)
    private val goodFeeding = NutritionQuestionBank.forAge(14f).associate {
        it.id to if (it.polarity == RiskPolarity.RISK) ResponseType.NOT_YET else ResponseType.YES_OBSERVED
    }

    @Test fun `nothing entered is not checked`() {
        assertEquals(DomainStatus.NOT_ASSESSED, NutritionStatus.of(null))
        assertEquals(DomainStatus.NOT_ASSESSED, NutritionStatus.of(visit))
    }

    /** Good answers used to read "on track" beside an arm that needed a hospital the same day. */
    @Test fun `good feeding does not hide a dangerously thin arm`() {
        val session = visit.copy(nutritionAnswers = goodFeeding, growth = GrowthMeasurement(muacMm = 112f))
        assertEquals(DomainStatus.DELAYED, NutritionStatus.of(session))
    }

    @Test fun `good feeding and normal growth are on track`() {
        val session = visit.copy(nutritionAnswers = goodFeeding, growth = GrowthMeasurement(weightKg = 9.5f, heightCm = 77f), growthZ = GrowthZ(0f, 0f, 0f))
        assertEquals(DomainStatus.ON_TRACK, NutritionStatus.of(session))
    }
}
