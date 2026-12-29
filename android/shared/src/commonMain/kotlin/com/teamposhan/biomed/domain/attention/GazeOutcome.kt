package com.teamposhan.biomed.domain.attention

import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.MovementTrack
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.gaze.BubbleTouch
import com.teamposhan.biomed.gaze.Findings
import com.teamposhan.biomed.gaze.Following
import com.teamposhan.biomed.gaze.GazeFrame
import com.teamposhan.biomed.gaze.Played
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.gaze.ReplayPoint

/** A finished session, kept in memory only so it can be played back to the adult afterwards. */
class SessionReplay(val played: List<Played>, val path: List<ReplayPoint>, val frames: List<GazeFrame>)

/** What the finger games gave. */
class Games(val touches: List<BubbleTouch> = emptyList(), val following: Following? = null)

/** What stood out in an earlier session, for telling once from twice running. */
fun AttentionResult?.stoodOut(): Set<Reading.Topic> =
    if (this == null || !calibrated || inconclusive) emptySet()
    else standsOut.mapNotNull { name -> Reading.Topic.entries.firstOrNull { it.name == name } }.toSet()

/** The record that is stored for a session. */
fun Findings.toResult(reading: Reading, games: Games, advancedView: Boolean, movement: MovementTrack? = null): AttentionResult {
    // The advanced view moves and shines, and children look at it. What was measured with it
    // open shows that the tracking works, not what the child prefers.
    val outcome = if (advancedView) Reading.Outcome.RECORD_ONLY else reading.outcome
    return AttentionResult(
        engine = 1,
        validFrameRatio = quality.usableShare.toFloat(),
        onScreenRatio = watching?.toFloat() ?: 0f,
        socialAttentionRatio = peopleShare?.toFloat() ?: 0f,
        geometricPreference = peopleShare?.let { 1 - it.toFloat() } ?: 0f,
        blinkRatePerMin = face.people?.blinksPerMinute?.toFloat() ?: 0f,
        engagementIndex = watching?.toFloat() ?: 0f,
        band = when (outcome) {
            Reading.Outcome.ASK -> RiskBand.REVIEW
            Reading.Outcome.WATCH -> RiskBand.MONITOR
            else -> RiskBand.ON_TRACK
        },
        // Outside the studied ages the numbers are kept for comparison and never judged.
        inconclusive = outcome == Reading.Outcome.NOT_ENOUGH || outcome == Reading.Outcome.RECORD_ONLY,
        durationMs = (seconds * 1000).toLong(),
        gazeFollowRatio = cueFollowed.takeIf { it.of > 0 }?.share?.toFloat(),
        gazeFollowLatencyMs = cueDelayMs?.toFloat(),
        responseToNameRatio = nameAnswered.takeIf { it.of > 0 }?.share?.toFloat(),
        responseToNameLatencyMs = nameDelayMs?.toFloat(),
        disengagementRatio = shifted.takeIf { it.of > 0 }?.share?.toFloat(),
        disengagementLatencyMs = shiftDelayMs?.toFloat(),
        pursuitCorrelation = glideMatch?.toFloat(),
        confidence = quality.usableShare.toFloat(),
        validTrialCount = choiceTrials.count,
        seenTrialCount = choiceTrials.of,
        touchTargetsShown = games.touches.size,
        touchTargetsPopped = games.touches.count { it.hit },
        meanTouchLatencyMs = games.touches.filter { it.hit }.takeIf { it.isNotEmpty() }?.map { it.waitedMs }?.average()?.toLong(),
        peopleShare = peopleShare?.toFloat(),
        speakerShare = speakerShare?.toFloat(),
        cuesFollowed = cueFollowed.count,
        cuesSeen = cueFollowed.of,
        namesAnswered = nameAnswered.count,
        namesCalled = nameAnswered.of,
        shiftDelayMs = shiftDelayMs?.toFloat(),
        glideMatch = glideMatch?.toFloat(),
        outcome = outcome.name,
        standsOut = if (advancedView) emptyList() else reading.notes.filter { it.standsOut }.map { it.topic.name },
        calibration = quality.calibration.level.name,
        errorDegrees = quality.calibration.errorX?.toFloat(),
        framesPerSecond = quality.framesPerSecond.toFloat(),
        distanceCm = quality.distanceCm?.toFloat(),
        facingPeople = face.people?.facing?.toFloat(),
        facingThings = face.things?.facing?.toFloat(),
        blinksPeople = face.people?.blinksPerMinute?.toFloat(),
        blinksThings = face.things?.blinksPerMinute?.toFloat(),
        headMovePeople = face.people?.headMovement?.toFloat(),
        headMoveThings = face.things?.headMovement?.toFloat(),
        smilingPeople = face.people?.smiling?.toFloat(),
        interestedPeople = face.people?.interested?.toFloat(),
        bubbleMissMm = games.touches.filter { it.hit }.takeIf { it.isNotEmpty() }?.map { it.missMm }?.average()?.toFloat(),
        butterflyMissMm = games.following?.missMm?.toFloat(),
        butterflyTouching = games.following?.touching?.toFloat(),
        advancedView = advancedView,
        looksPerMinute = looksPerMinute?.toFloat(),
        headSpeed = headSpeed?.toFloat(),
        lipsMovingPeople = face.people?.lipsMoving?.toFloat(),
        lipsMovingThings = face.things?.lipsMoving?.toFloat(),
        backToName = backToName.count,
        nameCalls = backToName.of,
        backToSound = backToSound.count,
        soundCalls = backToSound.of,
        movement = movement,
    )
}
