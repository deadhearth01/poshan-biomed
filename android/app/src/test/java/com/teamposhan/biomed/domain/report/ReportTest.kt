package com.teamposhan.biomed.domain.report

import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.DevelopmentalQuotient
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.VitaminDResult
import com.teamposhan.biomed.domain.growth.GrowthInterpretation
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.domain.markers.Polarity
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import com.teamposhan.biomed.domain.nutrition.RiskPolarity
import com.teamposhan.biomed.domain.risk.CompositeRiskEngine
import com.teamposhan.biomed.domain.risk.VitaminDQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** What a doctor is handed. A mark on the wrong answer here is worse than no mark at all. */
class ReportTest {
    private val age = 14f
    private val child = ChildProfile("c", "Asha", LocalDate.now().minusDays(430).toEpochDay(), Sex.FEMALE)
    private val visit = AssessmentSession("s", "c", ageMonthsAtAssessment = age)

    private fun flagged(sections: List<AnswerTranscript.Section>) = sections.flatMap { it.entries }.filter { it.flagged }.map { it.questionId }.toSet()

    @Test fun `a yes is marked where yes is the worry, and only there`() {
        val questions = EarlyMarkerBank.forAge(age)
        val worrying = questions.filter { it.polarity == Polarity.CONCERN }.map { it.id }.toSet()
        assertTrue(worrying.isNotEmpty() && worrying.size < questions.size)
        val yes = visit.copy(markerAnswers = questions.associate { it.id to ResponseType.YES_OBSERVED })
        val no = visit.copy(markerAnswers = questions.associate { it.id to ResponseType.NOT_YET })
        assertEquals(worrying, flagged(AnswerTranscript.markers(yes, age)))
        assertEquals(questions.map { it.id }.toSet() - worrying, flagged(AnswerTranscript.markers(no, age)))
    }

    @Test fun `feeding answers are marked by what they mean`() {
        val questions = NutritionQuestionBank.forAge(age)
        val yes = visit.copy(nutritionAnswers = questions.associate { it.id to ResponseType.YES_OBSERVED })
        assertEquals(
            questions.filter { it.polarity == RiskPolarity.RISK }.map { it.id }.toSet(),
            flagged(AnswerTranscript.nutrition(yes, age, emptyMap())),
        )
    }

    @Test fun `the answers about the home are in the report`() {
        val home = NutritionQuestionBank.backgroundQuestions.associate { it.id to ResponseType.YES_OBSERVED }
        val sections = AnswerTranscript.all(child.copy(nutritionBackground = home), visit).flatMap { it.second }
        assertEquals(home.keys, sections.single { it.title == "Home and family" }.entries.map { it.questionId }.toSet())
    }

    @Test fun `part 3 marks a yes about bones and a no about food and play`() {
        val all = VitaminDQuestion.forAge(age)
        assertEquals(4, all.size)
        fun marked(answer: ResponseType) = flagged(AnswerTranscript.vitaminD(visit.copy(vitaminDAnswers = all.associate { it.id to answer }), age))
        assertEquals(setOf("rs_wrist", "rs_legs"), marked(ResponseType.YES_OBSERVED))
        assertEquals(setOf("v3_food", "v3_outside"), marked(ResponseType.NOT_YET))
        assertEquals(emptySet<String>(), marked(ResponseType.NOT_SURE))
    }

    @Test fun `questions nobody asked are not reported as answered`() {
        val text = ReportBuilder.build(child, visit.copy(vitaminDAnswers = mapOf("rs_wrist" to ResponseType.NOT_YET)))
        assertTrue("Plays outside on most days: Sometimes" in ReportBuilder.build(child, visit.copy(vitaminDAnswers = mapOf("v3_outside") { ResponseType.MAYBE })))
        assertTrue(text, "Swollen wrists or ankles: No" in text && "Legs more bent than usual: not asked" in text)
    }

    /** What the team had taken out must not come back through the record of an older visit. */
    @Test fun `no advice and nothing archived is in any report`() {
        val old = mapOf("vd_calcium", "vd_mother", "vd_cover", "vd_sun", "rs_rosary", "rs_walk", "rs_wrist", "rs_legs") { ResponseType.YES_OBSERVED }
        val before = visit.copy(
            vitaminDAnswers = old, prophylaxisStatus = "NOT_GIVING", skinItaDegrees = 20.0,
            vitaminD = VitaminDResult(9, RiskBand.PRIORITY, listOf("Little calcium in the diet", "No daily vitamin D drops")),
        )
        val session = Judge.judged(child, before).let { it.copy(composite = it.composite!!.copy(referrals = listOf(CompositeRiskEngine.ARCHIVED_REFERRAL))) }
        val report = ReportBuilder.report(child, session)
        for (text in listOf(report.asText(), report.asMarkdown(AnswerTranscript.all(child, session)), ReportBuilder.message(child, session)))
            for (word in listOf("calcium", "drops", "midday", "minutes of", "25(OH)D", "mother", "ribs", "low vitamin D")) assertFalse("$word in\n$text", text.contains(word, ignoreCase = true))
    }

    private fun mapOf(vararg ids: String, answer: () -> ResponseType) = ids.associateWith { answer() }

    @Test fun `every kind of report says the same about a thin child`() {
        val z = GrowthStandards.z(child.sex, age, 6.2f, 74f)
        val session = visit.copy(growth = GrowthMeasurement(weightKg = 6.2f, heightCm = 74f, muacMm = 112f), growthZ = z)
        val report = ReportBuilder.report(child, session)
        listOf(report.asText(), report.asMarkdown(emptyList())).forEach { text ->
            assertTrue(text, "Severe acute malnutrition, by the arm" in text)
            assertTrue(text, "This is a screening report, not a diagnosis" in text)
        }
    }

    @Test fun `a report without a visit says so instead of failing`() {
        assertTrue("No assessment has been recorded" in ReportBuilder.build(child, null))
        assertTrue(ReportBuilder.message(child, null).isNotBlank())
    }

    /** A pipe or a line break in a name must not break the table a spreadsheet reads. */
    @Test fun `the table file keeps its columns`() {
        val odd = child.copy(name = "A | B\nC")
        ReportBuilder.report(odd, visit).asMarkdown(AnswerTranscript.all(odd, visit)).lines().filter { it.startsWith("|") && "---" !in it }
            .forEach { row -> assertTrue(row, row.endsWith("|")) }
    }

    /**
     * Whatever the visit holds, the first line and what follows it have to agree. Every kind of
     * finding is tried on its own, since that is where one was forgotten.
     */
    @Test fun `see a health worker is always followed by why`() {
        val vm = Judge
        val visits = mapOf(
            "thin" to visit.copy(growth = GrowthMeasurement(weightKg = 6.4f), growthZ = GrowthStandards.z(Sex.FEMALE, age, 6.4f, null)),
            "arm" to visit.copy(growth = GrowthMeasurement(muacMm = 120f)),
            "game" to visit.copy(attention = AttentionResult(engine = 1, inconclusive = false, band = RiskBand.REVIEW, outcome = "ASK", standsOut = listOf("PEOPLE", "NAME"))),
            "bones" to visit.copy(vitaminDAnswers = mapOf("rs_legs" to ResponseType.YES_OBSERVED), vitaminD = VitaminDQuestion.result(mapOf("rs_legs" to ResponseType.YES_OBSERVED))),
        )
        for ((name, v) in visits) {
            val judged = vm.judged(child, v)
            assertTrue("$name: ${judged.composite!!.band}", judged.composite!!.band >= RiskBand.REVIEW)
            val summary = ReportBuilder.report(child, judged).sections.first().lines
            assertTrue("$name says nothing of why", summary.any { it is Report.Point && it.worry })
            assertFalse(name, summary.any { it is Report.Say && "Nothing" in it.text })
        }
        val fine = vm.judged(child, visit.copy(growth = GrowthMeasurement(weightKg = 9.4f, heightCm = 77f), growthZ = GrowthStandards.z(Sex.FEMALE, age, 9.4f, 77f)))
        assertEquals(RiskBand.ON_TRACK, fine.composite!!.band)
        assertTrue(ReportBuilder.report(child, fine).sections.first().lines.any { it is Report.Say && "Nothing" in it.text })
    }

    private object Judge {
        fun judged(child: ChildProfile, v: AssessmentSession) = v.copy(
            composite = CompositeRiskEngine.compute(
                emptyList(), emptyList(), DevelopmentalQuotient(), v.growthZ, v.attention, v.vitaminD, 0f,
                GrowthInterpretation.muacBand(v.growth?.muacMm, v.ageMonthsAtAssessment),
            ),
        )
    }
}
