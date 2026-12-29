package com.teamposhan.biomed.domain.report

import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.domain.milestones.AgeBand
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.nutrition.NutritionQuestion
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import com.teamposhan.biomed.domain.risk.RicketsSign
import com.teamposhan.biomed.domain.risk.VitaminDCounselling
import com.teamposhan.biomed.text.tr

/**
 * Every question a child was asked, paired with what was answered.
 *
 * The report previously showed only aggregates — a domain status, a count of concerns. That
 * is enough to triage and not nearly enough to act on or to check: a health worker reading
 * "Communication: some concern" cannot tell which behaviours the parent actually reported,
 * and a parent cannot tell what they said three months ago.
 *
 * Nothing here computes a score. It is a transcript.
 */
object AnswerTranscript {

    /** One question and its answer. */
    data class Entry(
        val questionId: String,
        val text: String,
        val response: ResponseType?,
        /**
         * Whether this answer warrants attention.
         *
         * Told by the question, never by the word "yes". For a skill, "no" is the worry; for
         * hand-flapping or bowed legs it is "yes". Marking every answer short of "yes" put the
         * red mark on the reassuring answers of three questionnaires out of four, and left the
         * worrying ones bare.
         *
         * "Not sure" does not: it says nothing about the child, and is counted on its own.
         */
        val flagged: Boolean,
        /** Extra note shown under the question, such as what to look for. */
        val hint: String? = null,
        /** A skill can be on its way: "Not yet" there, "No" elsewhere. Only skills have points. */
        val skill: Boolean = false,
    ) {
        val answered: Boolean get() = response != null

        /** Distinguished from other concerns because it means "unobserved", not "absent". */
        val notSure: Boolean get() = response == ResponseType.NOT_SURE

        /** 1, 0.5 or 0; nothing for "Not sure", which is left out of the score. */
        val points: String? get() = response?.takeIf { skill }?.let { if (!it.counts) "-" else if (it == ResponseType.MAYBE) "0.5" else "${it.score.toInt()}" }

        val answerLabel: String
            get() = when (response) {
                ResponseType.YES_OBSERVED -> tr("Yes")
                ResponseType.MAYBE -> tr("Sometimes")
                ResponseType.NOT_YET -> if (skill) tr("Not yet") else tr("No")
                ResponseType.NOT_SURE -> tr("Parent not sure")
                null -> tr("Not answered")
            }
    }

    /** A titled run of questions — one milestone domain, one age band, one sign check. */
    data class Section(
        val title: String,
        val subtitle: String? = null,
        val entries: List<Entry>,
    ) {
        val answered: Int get() = entries.count { it.answered }
        val flagged: Int get() = entries.count { it.flagged }
        val notSure: Int get() = entries.count { it.notSure }
        val hasAnything: Boolean get() = answered > 0
    }

    // ---------------------------------------------------------------- module 1

    /**
     * Milestones, grouped by age band.
     *
     * By band rather than by domain because catch-up questions span several bands in one
     * visit, and "which band is this child missing things from" is the question a reviewer
     * actually asks — a skill missed from a band already passed is the delay signal.
     */
    fun milestones(session: AssessmentSession, ageMonths: Float): List<Section> {
        val answers = session.answers.associateBy { it.questionId }
        return MilestoneBank.asked(ageMonths)
            .groupBy { it.band }
            .entries.sortedBy { it.key.minMonths }
            .map { (band, questions) ->
                Section(
                    title = tr(band.label),
                    subtitle = null,
                    entries = questions.map { q ->
                        val response = answers[q.id]?.response
                        Entry(q.id, tr(q.text), response, flagged = response?.isConcern == true, hint = skillName(q.category), skill = true)
                    },
                )
            }
            .filter { it.hasAnything }
    }

    /** @param background the household answers, which are kept on the child and asked once */
    fun nutrition(session: AssessmentSession, ageMonths: Float, background: Map<String, ResponseType>): List<Section> {
        val answers = session.nutritionAnswers + background
        fun entries(questions: List<NutritionQuestion>) = questions.map { q -> Entry(q.id, tr(q.text), answers[q.id], q.isConcerning(answers[q.id])) }
        return listOf(
            Section(tr("Feeding"), null, entries(NutritionQuestionBank.forAge(ageMonths))),
            Section(tr("Home and family"), null, entries(NutritionQuestionBank.backgroundQuestions)),
        ).filter { it.hasAnything }
    }

    // ---------------------------------------------------------------- module 2

    fun markers(session: AssessmentSession, ageMonths: Float): List<Section> {
        val questions = EarlyMarkerBank.forAge(ageMonths)
        val answers = EarlyMarkerBank.answers(session)
        return listOf(
            Section(
                title = tr("What the family has noticed"),
                subtitle = tr(AgeBand.forAge(ageMonths).label),
                entries = questions.map { q -> Entry(q.id, tr(q.text), answers[q.id], q.isConcerning(answers[q.id]), tr(q.rationale)) },
            ),
        ).filter { it.hasAnything }
    }

    // ---------------------------------------------------------------- module 3

    fun vitaminD(session: AssessmentSession, ageMonths: Float): List<Section> {
        val answers = session.vitaminDAnswers
        return listOf(
            Section(
                title = tr("Signs of weak bones"),
                subtitle = tr("From India's national child health screening list"),
                entries = RicketsSign.forAge(ageMonths).map { Entry(it.id, tr(it.question), answers[it.id], worrying(answers[it.id]), tr(it.whatToLookFor)) },
            ),
            Section(
                title = tr("Sun, food and drops"),
                subtitle = null,
                entries = VitaminDCounselling.forAge(ageMonths).map { Entry(it.id, tr(it.question), answers[it.id], worrying(answers[it.id])) },
            ),
        ).filter { it.hasAnything }
    }

    /** For the questions of part 3, where every "yes" is a sign or a risk. */
    private fun worrying(response: ResponseType?) = response != null && response != ResponseType.NOT_YET

    /** Everything that was asked and answered, by part, for the printed report and the table file. */
    fun all(child: ChildProfile, session: AssessmentSession): List<Pair<String, List<Section>>> {
        val age = session.ageMonthsAtAssessment
        return listOf(
            tr("Growth and everyday skills") to milestones(session, age),
            tr("Feeding") to nutrition(session, age, child.nutritionBackground),
            tr("Looking and attention") to markers(session, age),
            tr("Sunlight and vitamin D") to vitaminD(session, age),
        ).filter { it.second.isNotEmpty() }
    }
}
