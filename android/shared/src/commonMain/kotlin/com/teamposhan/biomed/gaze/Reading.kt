package com.teamposhan.biomed.gaze

/**
 * What the findings mean, kept deliberately modest.
 *
 * Each line compares one measure with a published result and says only whether it is worth
 * asking someone about. There is no probability and no diagnosis: the published apps reach
 * theirs with models trained on hundreds of diagnosed children, no such data exists for this
 * app or for India, and a number would claim a certainty nobody has.
 */
data class Reading(val notes: List<Note>, val outcome: Outcome) {

    enum class Outcome {
        /** Nothing here to follow up. */
        NOTHING_NOTED,

        /** One thing stood out. Repeat at the next visit. */
        WATCH,

        /** Several separate things stood out together. Ask for a developmental check. */
        ASK,

        /** Too little was seen to say anything. Never to be read as "fine". */
        NOT_ENOUGH,

        /** Recorded for later comparison; no published guide exists at this age. */
        RECORD_ONLY,
    }

    enum class Topic { PEOPLE, TALKERS, FOLLOWING, NAME }

    data class Note(val topic: Topic, val standsOut: Boolean)

    companion object {
        /** The span of the studies the comparisons rest on (Pierce 2011, 2018; Perochon 2021, 2023). */
        private val STUDIED_MONTHS = 12.0..48.0

        /** Toddlers over this share on patterns: Pierce et al. 2011, Archives of General Psychiatry. */
        private const val PATTERN_SHARE = 0.69

        fun of(f: Findings, ageMonths: Double): Reading {
            val notes = buildList {
                f.peopleShare?.let { add(Note(Topic.PEOPLE, 1 - it > PATTERN_SHARE)) }
                // A coin toss is half; under that the eyes went with whoever was silent.
                f.speakerShare?.let { add(Note(Topic.TALKERS, it < 0.5)) }
                if (f.cueFollowed.of >= 3) add(Note(Topic.FOLLOWING, f.cueFollowed.share < 0.34))
                if (f.nameAnswered.of >= 3) add(Note(Topic.NAME, f.nameAnswered.count <= 1))
            }
            val standing = notes.count { it.standsOut }
            val outcome = when {
                notes.size < 2 -> Outcome.NOT_ENOUGH
                ageMonths !in STUDIED_MONTHS -> Outcome.RECORD_ONLY
                standing >= 2 -> Outcome.ASK
                standing == 1 -> Outcome.WATCH
                else -> Outcome.NOTHING_NOTED
            }
            return Reading(notes, outcome)
        }
    }
}
