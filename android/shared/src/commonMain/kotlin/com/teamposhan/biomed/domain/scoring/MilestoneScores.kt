package com.teamposhan.biomed.domain.scoring

import com.teamposhan.biomed.data.model.AssessmentAnswer
import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.milestones.AgeBand
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.milestones.MilestoneQuestion

/**
 * The points a child got, for each kind of skill, for each age, and all together, so that a
 * doctor sees where the child is behind.
 *
 * Yes is 1, Sometimes 0.5, Not yet 0. "Not sure" is neither a point nor a missing point: it is
 * left out of the score and counted on its own.
 */
object MilestoneScores {

    data class Score(val yes: Int, val sometimes: Int, val notYet: Int, val notSure: Int) {
        val points: Float get() = yes + sometimes * 0.5f
        /** How many points there were to get. */
        val outOf: Int get() = yes + sometimes + notYet
        val answered: Int get() = outOf + notSure
        /** Null when there is nothing to count. */
        val share: Float? get() = if (outOf == 0) null else points / outOf

        /** "7.5 / 9" */
        val label: String get() = if (outOf == 0) "-" else "${if (points % 1f == 0f) points.toInt().toString() else "${points.toInt()}.5"} / $outOf"
    }

    data class Area(val category: AssessmentCategory, val score: Score, val byAge: Map<AgeBand, Score>)

    data class Result(val areas: List<Area>, val byAge: Map<AgeBand, Score>, val all: Score, val notSure: List<MilestoneQuestion>)

    fun of(answers: List<AssessmentAnswer>, ageMonths: Float): Result {
        val given = answers.associate { it.questionId to it.response }
        val asked = MilestoneBank.asked(ageMonths).filter { given[it.id] != null }
        fun score(questions: List<MilestoneQuestion>): Score {
            fun count(r: ResponseType) = questions.count { given[it.id] == r }
            return Score(count(ResponseType.YES_OBSERVED), count(ResponseType.MAYBE), count(ResponseType.NOT_YET), count(ResponseType.NOT_SURE))
        }
        fun byAge(questions: List<MilestoneQuestion>) = questions.groupBy { it.band }.toList().sortedBy { it.first }.associate { (band, list) -> band to score(list) }
        return Result(
            areas = asked.groupBy { it.category }.toList().sortedBy { it.first }.map { (category, list) -> Area(category, score(list), byAge(list)) },
            byAge = byAge(asked), all = score(asked), notSure = asked.filter { given[it.id] == ResponseType.NOT_SURE },
        )
    }
}
