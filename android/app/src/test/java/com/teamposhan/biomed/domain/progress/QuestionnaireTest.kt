package com.teamposhan.biomed.domain.progress

import com.teamposhan.biomed.data.model.AssessmentAnswer
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.domain.markers.EarlyMarkerResult
import com.teamposhan.biomed.domain.markers.MarkerWeight
import com.teamposhan.biomed.domain.markers.Polarity
import com.teamposhan.biomed.domain.milestones.AgeBand
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import com.teamposhan.biomed.domain.nutrition.NutritionResult
import com.teamposhan.biomed.domain.nutrition.RiskPolarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionnaireTest {

    @Test fun `reassuring marker answers raise nothing in any band`() = AgeBand.entries.forEach { band ->
        val qs = EarlyMarkerBank.forBand(band)
        val good = qs.associate {
            it.id to if (it.polarity == Polarity.SKILL) ResponseType.YES_OBSERVED else ResponseType.NOT_YET
        }
        assertEquals(band.name, EarlyMarkerResult.Signal.NONE, EarlyMarkerResult.evaluate(qs, good).signal)
    }

    @Test fun `reported regression always refers`() {
        val regressions = EarlyMarkerBank.all().filter { it.weight == MarkerWeight.REGRESSION }
        assertTrue(regressions.isNotEmpty())
        regressions.forEach { q ->
            val bad = if (q.polarity == Polarity.CONCERN) ResponseType.YES_OBSERVED else ResponseType.NOT_YET
            val r = EarlyMarkerResult.evaluate(EarlyMarkerBank.forBand(q.band), mapOf(q.id to bad))
            assertEquals(q.id, EarlyMarkerResult.Signal.REFER, r.signal)
        }
    }

    @Test fun `answers to another band do not read as no markers`() {
        val other = mapOf(EarlyMarkerBank.forBand(AgeBand.M0_3).first().id to ResponseType.YES_OBSERVED)
        val r = EarlyMarkerResult.evaluate(EarlyMarkerBank.forBand(AgeBand.M13_18), other)
        assertEquals(EarlyMarkerResult.Signal.NOT_ASSESSED, r.signal)
    }

    @Test fun `nutrition levels`() {
        val qs = NutritionQuestionBank.forBand(AgeBand.M7_9)
        fun level(r: (Int) -> ResponseType) = NutritionResult.evaluate(
            qs, emptyList(),
            qs.mapIndexed { i, q ->
                val v = r(i)
                q.id to if (q.polarity == RiskPolarity.PRACTICE) v else if (v == ResponseType.YES_OBSERVED) ResponseType.NOT_YET else ResponseType.YES_OBSERVED
            }.toMap(),
        ).level
        assertEquals(NutritionResult.Level.ADEQUATE, level { ResponseType.YES_OBSERVED })
        assertEquals(NutritionResult.Level.SOME_GAPS, level { if (it == 0) ResponseType.NOT_YET else ResponseType.YES_OBSERVED })
        assertEquals(NutritionResult.Level.NEEDS_SUPPORT, level { ResponseType.NOT_YET })
        assertEquals(NutritionResult.Level.NOT_ASSESSED, NutritionResult.evaluate(qs, emptyList(), emptyMap()).level)
    }

    @Test fun `milestones are complete only when everything is answered`() {
        val age = 11f
        val answers = MilestoneBank.upTo(age).map { AssessmentAnswer(it.id, it.category, ResponseType.YES_OBSERVED) }
        val nutrition = NutritionQuestionBank.forAge(age).associate { it.id to ResponseType.YES_OBSERVED }
        fun progress(a: List<AssessmentAnswer>) = ModuleProgress.of(
            AssessmentSession("s", "c", answers = a, nutritionAnswers = nutrition), age, ModuleProgress.Module.MILESTONES,
        )
        assertTrue(progress(answers).complete)
        assertFalse(progress(answers.drop(1)).complete)
        assertTrue(progress(answers.drop(1)).resumable)
    }
}
