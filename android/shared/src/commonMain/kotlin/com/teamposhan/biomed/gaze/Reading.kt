package com.teamposhan.biomed.gaze

/**
 * What the findings mean, kept deliberately modest.
 *
 * Each line compares one measure with a published result and says only whether it is worth
 * asking someone about. There is no probability and no diagnosis: the published apps reach
 * theirs with models trained on hundreds of diagnosed children, no such data exists for this
 * app, and a number would claim a certainty nobody has.
 *
 * One thing standing out is common in ordinary children on an ordinary day, so on its own it
 * only asks for a repeat. It takes two together, or the same one again next time, to suggest
 * a check. A second look is what made the M-CHAT questionnaire useful too.
 */
data class Reading(val notes: List<Note>, val outcome: Outcome) {

    enum class Outcome {
        /** Nothing here to follow up. */
        NOTHING_NOTED,

        /** One thing stood out. Repeat at the next visit. */
        WATCH,

        /** Two things stood out, or one did twice running. Ask for a developmental check. */
        ASK,

        /** Too little was seen to say anything. Never to be read as "fine". */
        NOT_ENOUGH,

        /** Recorded for later comparison; no published guide exists for this age or way of playing. */
        RECORD_ONLY,
    }

    enum class Topic { PEOPLE, TALKERS, FOLLOWING, NAME, FACING }

    data class Note(val topic: Topic, val standsOut: Boolean)

    companion object {
        /** The span of the studies the comparisons rest on. Over four, Pierce et al. 2016 advise against it. */
        private val STUDIED_MONTHS = 12.0..48.0

        /**
         * Looking at patterns for more than this share. Of 334 toddlers, 98 in 100 without autism
         * stayed under it (Pierce et al. 2011 and 2016). It misses most autistic children, so
         * staying under it proves nothing.
         */
        const val PATTERN_SHARE = 0.69

        /** Of 416 typical toddlers 394 faced the screen for more than this share (Krishnappa Babu et al. 2023). */
        private const val FACING_SHARE = 0.8

        /** In simulation, restless children reach this gap by chance about once in fifty sessions. */
        private const val FACING_GAP = 0.25

        /** @param before what stood out at the child's last session, if there was one */
        fun of(f: Findings, ageMonths: Double, before: Set<Topic> = emptySet()): Reading {
            val notes = buildList {
                f.peopleShare?.let { add(Note(Topic.PEOPLE, 1 - it > PATTERN_SHARE)) }
                // A coin toss is half; under that the eyes went with whoever was silent.
                f.speakerShare?.let { add(Note(Topic.TALKERS, it < 0.5)) }
                if (f.cueFollowed.of >= 3) add(Note(Topic.FOLLOWING, f.cueFollowed.share < 0.34))
                // Not once. Answering fewer than two of three calls would flag 43 of every 100
                // typical toddlers (Perochon et al. 2021), so that is no reason for worry.
                if (f.nameAnswered.of >= 3) add(Note(Topic.NAME, f.nameAnswered.count == 0))
                // Turning away from people in particular. A tired or restless child turns away from
                // everything, so this asks for a child who watched the things well and a wide gap.
                val people = f.face.people?.facing
                val things = f.face.things?.facing
                if (people != null && things != null && things >= 0.7) {
                    add(Note(Topic.FACING, people < FACING_SHARE && things - people > FACING_GAP))
                }
            }
            val standing = notes.filter { it.standsOut }.map { it.topic }
            val measured = notes.count { it.topic != Topic.FACING }
            val outcome = when {
                ageMonths !in STUDIED_MONTHS -> if (measured < 2) Outcome.NOT_ENOUGH else Outcome.RECORD_ONLY
                standing.size >= 2 || standing.any { it in before } -> Outcome.ASK
                measured < 2 -> Outcome.NOT_ENOUGH
                standing.isNotEmpty() -> Outcome.WATCH
                else -> Outcome.NOTHING_NOTED
            }
            return Reading(notes, outcome)
        }
    }
}
