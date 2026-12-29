package com.teamposhan.biomed.domain.risk

import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.VitaminDResult

/**
 * The questions of part 3: four, as the team chose them, and no advice with them.
 *
 * What used to be asked and advised besides (drops, calcium, smoke, the mother, six bone signs,
 * a count of risks) is archived in VitaminDModule.kt and VitaminDRiskModel.kt. It is not shown
 * anywhere. Answers of earlier visits stay in their records.
 *
 * @param hint the line of help under the question
 * @param fromMonths below this age it makes no sense: a baby on milk alone, a child who does not stand yet
 * @param sign whether "yes" is something seen on the body; otherwise "no" is what is noted
 */
enum class VitaminDQuestion(val id: String, val question: String, val hint: String, val fromMonths: Float, val sign: Boolean, val short: String) {
    FOOD(
        "v3_food", "Does your child eat foods like milk, curd, ragi, dal or green leafy vegetables on most days?",
        "Even one of these a day is good.", 6f, false, "Milk, curd, ragi, dal or greens on most days",
    ),
    OUTSIDE("v3_outside", "Does your child play outside on most days?", "In the yard, on the terrace, in a park or on a walk.", 0f, false, "Plays outside on most days"),

    // The same two signs were asked before in other words, so they keep their names in the records.
    WRISTS(
        "rs_wrist", "Do your child's wrists or ankles look swollen?",
        "Gently hold both hands, then both feet. Do the joints look wider than usual?", 0f, true, "Swollen wrists or ankles",
    ),
    LEGS(
        "rs_legs", "Do your child's legs look more bent than other children of the same age?",
        "Ask your child to stand straight, then look from the front. A small bend is common in little ones.", 12f, true, "Legs more bent than usual",
    );

    /** True when the answer is the one worth noting. Not knowing is not. */
    fun noted(answer: ResponseType?) = answer == if (sign) ResponseType.YES_OBSERVED else ResponseType.NOT_YET

    companion object {
        fun forAge(ageMonths: Float) = entries.filter { ageMonths >= it.fromMonths }

        /** What is kept of part 3 once it is finished: whether a sign was seen, and nothing else is judged. */
        fun result(answers: Map<String, ResponseType>): VitaminDResult {
            val seen = signsSeen(answers)
            return VitaminDResult(score = seen.size, band = if (seen.isEmpty()) RiskBand.ON_TRACK else RiskBand.REVIEW, factors = seen.map { it.short })
        }

        /** Signs that were asked about and could not be answered: neither seen nor ruled out. */
        fun unsure(answers: Map<String, ResponseType>, ageMonths: Float) =
            forAge(ageMonths).filter { it.sign && answers[it.id].let { a -> a != ResponseType.YES_OBSERVED && a != ResponseType.NOT_YET } }

        /** The signs that were seen on the body. */
        fun signsSeen(answers: Map<String, ResponseType>) = entries.filter { it.sign && it.noted(answers[it.id]) }
    }
}
