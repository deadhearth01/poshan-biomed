package com.teamposhan.biomed.domain.attention

import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.gaze.Reading

/**
 * A watching session in words and numbers, for reports and lists. In one place, so that the
 * text report, the shared document and the child's timeline cannot disagree.
 */
object GazeSummary {

    const val OLD_ENGINE = "Measured by an earlier version of the app, which could not tell left from right. " +
        "Its looking results are left out. Please repeat the watching game."

    fun outcome(a: AttentionResult): Reading.Outcome =
        Reading.Outcome.entries.firstOrNull { it.name == a.outcome } ?: Reading.Outcome.NOT_ENOUGH

    /** What it comes to, in a sentence. Never a diagnosis, and never "fine" when little was seen. */
    fun conclusion(a: AttentionResult): String = when {
        !a.calibrated -> OLD_ENGINE
        a.advancedView -> "Run with the advanced view open, to check the tracking. Not judged."
        else -> when (outcome(a)) {
            Reading.Outcome.NOTHING_NOTED -> "Nothing to follow up from the watching game."
            Reading.Outcome.WATCH -> "One activity stood out (${standing(a)}). Common on a single day. Repeat at the next visit."
            Reading.Outcome.ASK -> "Stood out: ${standing(a)}. Not a diagnosis. A developmental check is advised."
            Reading.Outcome.NOT_ENOUGH -> "Not enough was seen to say anything. This is not a low result."
            Reading.Outcome.RECORD_ONLY -> "Recorded to compare with later visits. There is no published guide at this age."
        }
    }

    /** What stood out, as a list of plain statements. */
    fun standing(a: AttentionResult) = a.standsOut.joinToString(", ") {
        when (it) {
            "PEOPLE" -> "looked at patterns more than at children"
            "TALKERS" -> "did not look at whoever was talking"
            "FOLLOWING" -> "did not follow another's look"
            "NAME" -> "did not turn when called"
            "FACING" -> "turned away from people more than from things"
            else -> it.lowercase()
        }
    }

    /** For a list of visits. */
    fun line(a: AttentionResult): String = when {
        !a.calibrated -> "Earlier version, please repeat"
        a.advancedView -> "Tracking check only"
        else -> listOfNotNull(
            a.peopleShare?.let { "children ${percent(it)}" },
            if (a.cuesSeen > 0) "followed ${a.cuesFollowed} of ${a.cuesSeen} looks" else null,
            if (a.namesCalled > 0) "turned ${a.namesAnswered} of ${a.namesCalled} calls" else null,
        ).joinToString(" · ").ifEmpty { "Not enough was seen" }
    }

    /** Everything that was measured and only that, in groups. */
    fun groups(a: AttentionResult): List<Pair<String, List<Pair<String, String>>>> = listOf(
        "Looking" to listOfNotNull(
            a.peopleShare?.let { "Time on children, not patterns" to percent(it) },
            a.speakerShare?.let { "Time on whoever was talking" to percent(it) },
            if (a.cuesSeen > 0) "Followed another's look" to "${a.cuesFollowed} of ${a.cuesSeen}" else null,
            a.gazeFollowLatencyMs?.let { "Time to follow a look" to seconds(it) },
            if (a.namesCalled > 0) "Turned when called" to "${a.namesAnswered} of ${a.namesCalled}" else null,
            a.responseToNameLatencyMs?.let { "Time to turn, from the sign to call" to seconds(it) },
            a.shiftDelayMs?.let { "Time to look at something new" to seconds(it) },
            a.glideMatch?.let { "Following a moving target (1 is exactly)" to "%.2f".format(it) },
        ),
        "Face, with people shown and with things shown" to listOfNotNull(
            pair("Facing the screen", a.facingPeople, a.facingThings, ::percent),
            pair("Blinks a minute", a.blinksPeople, a.blinksThings) { "%.0f".format(it) },
            pair("Head movement (eye gaps a second)", a.headMovePeople, a.headMoveThings) { "%.2f".format(it) },
            a.smilingPeople?.let { "Smiling at people" to percent(it) },
            a.interestedPeople?.let { "Raised brows or open mouth at people" to percent(it) },
        ),
        "Finger games" to listOfNotNull(
            if (a.touchTargetsShown > 0) "Bubbles popped" to "${a.touchTargetsPopped} in ${a.touchTargetsShown} touches" else null,
            a.bubbleMissMm?.let { "Distance from the bubble's middle" to "%.0f mm".format(it) },
            a.butterflyMissMm?.let { "Distance from the butterfly" to "%.0f mm".format(it) },
            a.butterflyTouching?.let { "Finger on the screen while following" to percent(it) },
        ),
        "How well it could be seen" to listOfNotNull(
            "Clear views of both eyes" to percent(a.validFrameRatio),
            "Eye position" to when (a.calibration) {
                "FULL" -> "right to within ${"%.1f".format(a.errorDegrees ?: 0f)}°"
                "SIDES" -> "left from right only"
                else -> "could not be set for this child"
            },
            "Pictures a second" to "%.0f".format(a.framesPerSecond),
            a.distanceCm?.let { "Distance" to "%.0f cm".format(it) },
            "Length" to "${a.durationMs / 1000} s",
        ),
    ).filter { it.second.isNotEmpty() }

    private fun pair(name: String, people: Float?, things: Float?, show: (Float) -> String) =
        if (people == null && things == null) null else name to "${people?.let(show) ?: "-"} / ${things?.let(show) ?: "-"}"

    fun percent(x: Float) = "${(x * 100 + 0.5f).toInt()}%"
    private fun seconds(ms: Float) = "%.1f s".format(ms / 1000)
}
