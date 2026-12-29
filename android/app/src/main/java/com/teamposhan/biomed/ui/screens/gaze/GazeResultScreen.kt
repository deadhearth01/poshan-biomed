package com.teamposhan.biomed.ui.screens.gaze

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.domain.attention.GazeSummary
import com.teamposhan.biomed.domain.attention.SessionReplay
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.ui.components.Actions
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.pageScroll
import com.teamposhan.biomed.ui.stimulus.Cued
import com.teamposhan.biomed.ui.stimulus.WatchStage
import com.teamposhan.biomed.ui.stimulus.rememberFigures

/**
 * @param replay the session just finished; gone once the app is closed, as promised
 * @param earlierKept this visit already had a better result, which was not replaced
 */
@Composable
fun GazeResultScreen(
    result: AttentionResult, before: AttentionResult?, replay: SessionReplay?, earlierKept: Boolean, onAgain: () -> Unit, onContinue: () -> Unit,
) {
    val worthRepeating = !result.calibrated || result.advancedView || GazeSummary.outcome(result) == Reading.Outcome.NOT_ENOUGH
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll(), Arrangement.spacedBy(14.dp)) {
            if (earlierKept) InfoBanner(stringResource(R.string.gaze_kept))
            GazeFindings(result, before) {
                if (replay != null && result.calibration != "NONE" && replay.path.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.gaze_replay))
                    Replay(replay)
                }
            }
            Text(stringResource(R.string.screening_not_diagnosis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
        }
        Actions {
            if (worthRepeating) PoshanTonalButton(stringResource(R.string.gaze_again), icon = Icons.Filled.Replay, onClick = onAgain)
            PoshanPrimaryButton(stringResource(R.string.gaze_next), icon = Icons.AutoMirrored.Filled.ArrowForward, onClick = onContinue)
        }
    }
}

/** Plays the cartoons again with a ring where the child was looking. Tap to pause. */
@Composable
private fun Replay(replay: SessionReplay) {
    val shows = remember(replay) { replay.played.filter { it.scene is Scene.Choice || it.scene is Scene.Talk || it.scene is Scene.Cue || it.scene is Scene.Shift } }
    if (shows.isEmpty()) return
    var at by remember { mutableIntStateOf(0) }
    var going by remember { mutableStateOf(true) }
    var signals by rememberSaveable { mutableStateOf(false) }
    val clock = remember { mutableLongStateOf(0L) }
    val show = shows[at]
    // Counts the plays, so that a film begins afresh each time.
    var run by remember { mutableIntStateOf(0) }
    val figures by rememberFigures(small = true)
    LaunchedEffect(run, going) {
        if (!going) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            clock.longValue += (now - last) / 1_000_000
            last = now
            if (clock.longValue > show.endMs - show.startMs) { clock.longValue = 0; at = (at + 1) % shows.size; run++; break }
        }
    }
    val path = remember(show) { replay.path.filter { it.tMs in show.startMs..show.endMs }.map { it.tMs to it.at } }
    WatchStage(Cued(show.scene, run), null, figures, { clock.longValue }, Modifier.fillMaxWidth().aspectRatio(2.1f).clip(MaterialTheme.shapes.extraLarge).clickable { going = !going }) {
        drawGaze(path, show.startMs + clock.longValue)
    }
    if (signals) {
        val frames = remember(show) { replay.frames.filter { it.tMs in show.startMs..show.endMs } }
        Canvas(Modifier.fillMaxWidth().height(120.dp).clip(MaterialTheme.shapes.large).background(Color(0xFF101614)).clipToBounds()) {
            drawTraces(frames, show.startMs, show.endMs)
            val x = clock.longValue.toFloat() / (show.endMs - show.startMs) * size.width
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
        }
        Text(stringResource(R.string.gaze_signals_key), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = signals, onClick = { signals = !signals }, label = { Text(stringResource(R.string.gaze_advanced)) })
        shows.forEachIndexed { i, s ->
            FilterChip(
                selected = i == at, onClick = { at = i; clock.longValue = 0; going = true; run++ },
                label = {
                    Text(
                        stringResource(
                            when (s.scene) {
                                is Scene.Talk -> R.string.gaze_act_talk
                                is Scene.Cue -> R.string.gaze_act_follow
                                is Scene.Shift -> R.string.gaze_act_shift
                                else -> R.string.gaze_act_people
                            },
                        ),
                    )
                },
            )
        }
    }
}
