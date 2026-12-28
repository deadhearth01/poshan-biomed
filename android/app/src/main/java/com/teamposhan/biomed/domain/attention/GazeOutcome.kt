package com.teamposhan.biomed.domain.attention

import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.gaze.Findings
import com.teamposhan.biomed.gaze.Played
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.gaze.ReplayPoint

/** A finished session, kept in memory only so it can be played back to the adult afterwards. */
class SessionReplay(val played: List<Played>, val path: List<ReplayPoint>)

/** The record that is stored for a session. */
fun Findings.toResult(reading: Reading): AttentionResult = AttentionResult(
    engine = 1,
    validFrameRatio = quality.usableShare.toFloat(),
    onScreenRatio = watching?.toFloat() ?: 0f,
    socialAttentionRatio = peopleShare?.toFloat() ?: 0f,
    geometricPreference = peopleShare?.let { 1 - it.toFloat() } ?: 0f,
    blinkRatePerMin = blinksPerMinute?.toFloat() ?: 0f,
    engagementIndex = watching?.toFloat() ?: 0f,
    band = when (reading.outcome) {
        Reading.Outcome.ASK -> RiskBand.REVIEW
        Reading.Outcome.WATCH -> RiskBand.MONITOR
        else -> RiskBand.ON_TRACK
    },
    // Outside the studied ages the numbers are kept for comparison and never judged.
    inconclusive = reading.outcome == Reading.Outcome.NOT_ENOUGH || reading.outcome == Reading.Outcome.RECORD_ONLY,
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
    headMovementRate = 0f,
    touchTargetsShown = bubbleTouches,
    touchTargetsPopped = bubblesPopped,
    meanTouchLatencyMs = bubbleWaitMs?.toLong(),
    peopleShare = peopleShare?.toFloat(),
    speakerShare = speakerShare?.toFloat(),
    cuesFollowed = cueFollowed.count,
    cuesSeen = cueFollowed.of,
    namesAnswered = nameAnswered.count,
    namesCalled = nameAnswered.of,
    shiftDelayMs = shiftDelayMs?.toFloat(),
    glideMatch = glideMatch?.toFloat(),
    headDegreesPerSecond = headSpeed?.toFloat(),
    outcome = reading.outcome.name,
    standsOut = reading.notes.filter { it.standsOut }.map { it.topic.name },
    calibration = quality.calibration.level.name,
    errorDegrees = quality.calibration.errorX?.toFloat(),
    framesPerSecond = quality.framesPerSecond.toFloat(),
    distanceCm = quality.distanceCm?.toFloat(),
)
