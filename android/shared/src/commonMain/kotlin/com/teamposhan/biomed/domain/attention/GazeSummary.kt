package com.teamposhan.biomed.domain.attention

import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.text.tr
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
        !a.calibrated -> tr(OLD_ENGINE)
        a.advancedView -> tr("Run with the advanced view open, to check the tracking. Not judged.")
        else -> when (outcome(a)) {
            Reading.Outcome.NOTHING_NOTED -> tr("Nothing to follow up from the watching game.")
            Reading.Outcome.WATCH -> tr("One activity stood out ({0}). Common on a single day. Repeat at the next visit.", standing(a))
            Reading.Outcome.ASK -> tr("Stood out: {0}. Not a diagnosis. A developmental check is advised.", standing(a))
            Reading.Outcome.NOT_ENOUGH -> tr("Not enough was seen to say anything. This is not a low result.")
            Reading.Outcome.RECORD_ONLY -> tr("Recorded to compare with later visits. There is no published guide at this age.")
        }
    }

    /** What stood out, as a list of plain statements. */
    fun standing(a: AttentionResult) = a.standsOut.joinToString(", ") {
        when (it) {
            "PEOPLE" -> tr("looked at patterns more than at children")
            "TALKERS" -> tr("did not look at whoever was talking")
            "FOLLOWING" -> tr("did not follow another's look")
            "NAME" -> tr("did not turn when called")
            "FACING" -> tr("turned away from people more than from things")
            else -> it.lowercase()
        }
    }

    /** For a list of visits. */
    fun line(a: AttentionResult): String = when {
        !a.calibrated -> tr("Earlier version, please repeat")
        a.advancedView -> tr("Tracking check only")
        else -> listOfNotNull(
            a.peopleShare?.let { "children ${percent(it)}" },
            if (a.cuesSeen > 0) tr("followed {0} of {1} looks", a.cuesFollowed, a.cuesSeen) else null,
            if (a.namesCalled > 0) tr("turned {0} of {1} calls", a.namesAnswered, a.namesCalled) else null,
        ).joinToString(" · ").ifEmpty { tr("Not enough was seen") }
    }

    /** Everything that was measured and only that, in groups. */
    fun groups(a: AttentionResult): List<Pair<String, List<Pair<String, String>>>> = listOf(
        tr("Looking") to listOfNotNull(
            a.peopleShare?.let { tr("Time on children, not patterns") to percent(it) },
            a.speakerShare?.let { tr("Time on whoever was talking") to percent(it) },
            if (a.cuesSeen > 0) tr("Followed another's look") to "${a.cuesFollowed} of ${a.cuesSeen}" else null,
            a.gazeFollowLatencyMs?.let { tr("Time to follow a look") to seconds(it) },
            if (a.namesCalled > 0) tr("Turned when called") to "${a.namesAnswered} of ${a.namesCalled}" else null,
            a.responseToNameLatencyMs?.let { tr("Time to turn, from the sign to call") to seconds(it) },
            a.shiftDelayMs?.let { tr("Time to look at something new") to seconds(it) },
            a.glideMatch?.let { tr("Following a moving target (1 is exactly)") to it.fixed(2) },
        ),
        tr("Face, with people shown and with things shown") to listOfNotNull(
            pair(tr("Facing the screen"), a.facingPeople, a.facingThings, ::percent),
            pair(tr("Blinks a minute"), a.blinksPeople, a.blinksThings) { it.fixed(0) },
            pair(tr("Head movement (eye gaps a second)"), a.headMovePeople, a.headMoveThings) { it.fixed(2) },
            a.smilingPeople?.let { tr("Smiling at people") to percent(it) },
            a.interestedPeople?.let { tr("Raised brows or open mouth at people") to percent(it) },
        ),
        tr("How the eyes, head and lips moved") to listOfNotNull(
            a.looksPerMinute?.let { tr("Looks from one place to another, a minute") to it.fixed(0) },
            a.headSpeed?.let { tr("Head movement, degrees a second") to it.fixed(0) },
            pair(tr("Time with the lips moving, people / things"), a.lipsMovingPeople, a.lipsMovingThings, ::percent),
            if (a.nameCalls > 0) tr("Looked back when the phone said the name") to tr("{0} of {1}", a.backToName, a.nameCalls) else null,
            if (a.soundCalls > 0) tr("Looked back at another sound") to tr("{0} of {1}", a.backToSound, a.soundCalls) else null,
        ),
        tr("Finger games") to listOfNotNull(
            if (a.touchTargetsShown > 0) tr("Bubbles popped") to tr("{0} in {1} touches", a.touchTargetsPopped, a.touchTargetsShown) else null,
            a.bubbleMissMm?.let { tr("Distance from the bubble's middle") to it.fixed(0) + " mm" },
            a.butterflyMissMm?.let { tr("Distance from the butterfly") to it.fixed(0) + " mm" },
            a.butterflyTouching?.let { tr("Finger on the screen while following") to percent(it) },
        ),
        tr("How well it could be seen") to listOfNotNull(
            tr("Clear views of both eyes") to percent(a.validFrameRatio),
            tr("Eye position") to when (a.calibration) {
                "FULL" -> tr("right to within {0}°", (a.errorDegrees ?: 0f).fixed(1))
                "SIDES" -> tr("left from right only")
                else -> tr("could not be set for this child")
            },
            tr("Pictures a second") to a.framesPerSecond.fixed(0),
            a.distanceCm?.let { tr("Distance") to it.fixed(0) + " cm" },
            tr("Length") to "${a.durationMs / 1000} s",
        ),
    ).filter { it.second.isNotEmpty() }

    private fun pair(name: String, people: Float?, things: Float?, show: (Float) -> String) =
        if (people == null && things == null) null else name to "${people?.let(show) ?: "-"} / ${things?.let(show) ?: "-"}"

    fun percent(x: Float) = "${(x * 100 + 0.5f).toInt()}%"
    private fun seconds(ms: Float) = (ms / 1000).fixed(1) + " s"
}
