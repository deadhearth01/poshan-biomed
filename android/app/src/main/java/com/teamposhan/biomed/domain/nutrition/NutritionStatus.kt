package com.teamposhan.biomed.domain.nutrition

import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.growth.GrowthInterpretation

/**
 * What the feeding answers and the measurements say together.
 *
 * The review page used to call nutrition "on track" as soon as anything had been typed in,
 * also for a child whose arm measured under 115 mm.
 */
object NutritionStatus {

    fun of(session: AssessmentSession?, background: Map<String, ResponseType> = emptyMap()): DomainStatus {
        if (session == null) return DomainStatus.NOT_ASSESSED
        val age = session.ageMonthsAtAssessment
        val feeding = when (feeding(session, background).level) {
            NutritionResult.Level.ADEQUATE -> DomainStatus.ON_TRACK
            NutritionResult.Level.SOME_GAPS -> DomainStatus.CONCERN
            NutritionResult.Level.NEEDS_SUPPORT -> DomainStatus.DELAYED
            NutritionResult.Level.NOT_ASSESSED -> DomainStatus.NOT_ASSESSED
        }
        val measured = GrowthInterpretation.findings(session.growthZ, session.growth?.muacMm, age).map { it.severity }
        return (measured + feeding).filter { it != DomainStatus.NOT_ASSESSED }.maxByOrNull { it.ordinal } ?: DomainStatus.NOT_ASSESSED
    }

    fun feeding(session: AssessmentSession, background: Map<String, ResponseType> = emptyMap()): NutritionResult =
        NutritionResult.evaluate(
            NutritionQuestionBank.forAge(session.ageMonthsAtAssessment),
            NutritionQuestionBank.backgroundQuestions,
            session.nutritionAnswers + background,
        )
}
