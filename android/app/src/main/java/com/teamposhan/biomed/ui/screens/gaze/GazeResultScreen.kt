@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens.gaze

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.domain.attention.SessionReplay
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.StatusChip
import com.teamposhan.biomed.ui.stimulus.drawScene
import com.teamposhan.biomed.ui.theme.riskColors
import kotlin.math.PI
import kotlin.math.tan

@Composable
fun GazeResultScreen(result: AttentionResult, replay: SessionReplay?, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) {
            Outcome(result)
            SectionLabel(stringResource(R.string.gaze_saw))
            Seen(R.string.gaze_act_people, result.peopleShare?.let { stringResource(R.string.gaze_did_people, percent(it)) }, result.peopleShare, "PEOPLE" in result.standsOut)
            Seen(R.string.gaze_act_talk, result.speakerShare?.let { stringResource(R.string.gaze_did_talk, percent(it)) }, result.speakerShare, "TALKERS" in result.standsOut)
            Seen(
                R.string.gaze_act_follow, if (result.cuesSeen > 0) stringResource(R.string.gaze_did_follow, result.cuesFollowed, result.cuesSeen) else null,
                if (result.cuesSeen > 0) result.cuesFollowed.toFloat() / result.cuesSeen else null, "FOLLOWING" in result.standsOut,
            )
            if (result.namesCalled > 0) Seen(
                R.string.gaze_act_name, stringResource(R.string.gaze_did_name, result.namesAnswered, result.namesCalled),
                result.namesAnswered.toFloat() / result.namesCalled, "NAME" in result.standsOut,
            )
            if (replay != null && result.calibration != "NONE" && replay.path.isNotEmpty()) {
                SectionLabel(stringResource(R.string.gaze_replay))
                Replay(replay)
            }
            SectionLabel(stringResource(R.string.gaze_quality))
            HowWell(result)
            More(result)
            Text(stringResource(R.string.screening_not_diagnosis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
        }
        Box(Modifier.padding(20.dp)) { PoshanPrimaryButton(stringResource(R.string.gaze_next), icon = Icons.AutoMirrored.Filled.ArrowForward, onClick = onContinue) }
    }
}

private fun percent(x: Float) = (x * 100 + 0.5f).toInt()

@Composable
private fun Outcome(result: AttentionResult) {
    val c = riskColors
    val outcome = runCatching { Reading.Outcome.valueOf(result.outcome) }.getOrDefault(Reading.Outcome.NOT_ENOUGH)
    val (title, body) = when (outcome) {
        Reading.Outcome.NOTHING_NOTED -> R.string.gaze_out_nothing to R.string.gaze_out_nothing_body
        Reading.Outcome.WATCH -> R.string.gaze_out_watch to R.string.gaze_out_watch_body
        Reading.Outcome.ASK -> R.string.gaze_out_ask to R.string.gaze_out_ask_body
        Reading.Outcome.NOT_ENOUGH -> R.string.gaze_out_little to R.string.gaze_out_little_body
        Reading.Outcome.RECORD_ONLY -> R.string.gaze_out_record to R.string.gaze_out_record_body
    }
    val (icon, tint) = when (outcome) {
        Reading.Outcome.NOTHING_NOTED -> Icons.Filled.Check to c.low
        Reading.Outcome.WATCH -> Icons.Filled.Visibility to c.monitor
        Reading.Outcome.ASK -> Icons.Filled.PriorityHigh to c.review
        Reading.Outcome.NOT_ENOUGH -> Icons.AutoMirrored.Filled.HelpOutline to MaterialTheme.colorScheme.outline
        Reading.Outcome.RECORD_ONLY -> Icons.Filled.Save to MaterialTheme.colorScheme.primary
    }
    PoshanCard(container = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(64.dp).background(tint, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(icon, null, Modifier.size(32.dp), Color.White) }
            Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(body), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Seen(title: Int, said: String?, share: Float?, standsOut: Boolean) = PoshanCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (standsOut) StatusChip(stringResource(R.string.gaze_stands_out), riskColors.monitor)
    }
    Spacer(Modifier.height(4.dp))
    Text(said ?: stringResource(R.string.gaze_not_seen), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (share != null) {
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(progress = { share }, modifier = Modifier.fillMaxWidth().height(8.dp), color = if (standsOut) riskColors.monitor else riskColors.low, drawStopIndicator = {})
    }
}

@Composable
private fun HowWell(result: AttentionResult) = PoshanCard {
    val error = result.errorDegrees
    val cm = result.distanceCm
    Text(
        when (result.calibration) {
            "FULL" -> stringResource(R.string.gaze_quality_full, if (error != null && cm != null) cm * tan(error * PI.toFloat() / 180) else 2f)
            "SIDES" -> stringResource(R.string.gaze_quality_sides)
            else -> stringResource(R.string.gaze_quality_none)
        },
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** For a health worker who asks. Folded away, because most of these have no agreed normal range. */
@Composable
private fun More(result: AttentionResult) {
    var open by remember { mutableStateOf(false) }
    PoshanCard(onClick = { open = !open }) {
        Text(stringResource(R.string.gaze_more), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (!open) return@PoshanCard
        Spacer(Modifier.height(8.dp))
        listOfNotNull(
            "Facing the screen" to "${percent(result.onScreenRatio)}%",
            result.glideMatch?.let { "Following a moving target (1 is exactly)" to "%.2f".format(it) },
            result.shiftDelayMs?.let { "Time to look at something new" to "%.1f s".format(it / 1000) },
            result.gazeFollowLatencyMs?.let { "Time to follow a look" to "%.1f s".format(it / 1000) },
            result.responseToNameLatencyMs?.let { "Time to turn round" to "%.1f s".format(it / 1000) },
            result.blinkRatePerMin.takeIf { it > 0 }?.let { "Blinks a minute" to "%.0f".format(it) },
            result.headDegreesPerSecond?.let { "Head movement" to "%.0f° a second".format(it) },
            result.touchTargetsShown.takeIf { it > 0 }?.let { "Bubbles popped" to "${result.touchTargetsPopped} of $it touches" },
            result.errorDegrees?.let { "Average miss" to "%.1f°".format(it) },
            "Usable pictures" to "${percent(result.validFrameRatio)}%",
            "Pictures a second" to "%.0f".format(result.framesPerSecond),
            result.distanceCm?.let { "Distance" to "%.0f cm".format(it) },
        ).forEach { (name, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(value, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/** Plays the cartoons again with a ring where the child was looking. Tap to pause. */
@Composable
private fun Replay(replay: SessionReplay) {
    val shows = remember(replay) { replay.played.filter { it.scene is Scene.Choice || it.scene is Scene.Talk || it.scene is Scene.Cue } }
    if (shows.isEmpty()) return
    var at by remember { mutableIntStateOf(0) }
    var going by remember { mutableStateOf(true) }
    val clock = remember { mutableLongStateOf(0L) }
    val show = shows[at]
    LaunchedEffect(at, going) {
        if (!going) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            clock.longValue += (now - last) / 1_000_000
            last = now
            if (clock.longValue > show.endMs - show.startMs) { clock.longValue = 0; at = (at + 1) % shows.size; break }
        }
    }
    val path = remember(show) { replay.path.filter { it.tMs in show.startMs..show.endMs } }
    Canvas(Modifier.fillMaxWidth().aspectRatio(2.1f).clip(MaterialTheme.shapes.extraLarge).clipToBounds().clickable { going = !going }) {
        val t = clock.longValue
        drawScene(show.scene, t)
        val now = show.startMs + t
        val i = path.binarySearchBy(now) { it.tMs }.let { if (it < 0) -it - 2 else it }
        for (k in 0..7) {
            val p = path.getOrNull(i - k) ?: continue
            if (now - p.tMs > 450) continue
            val c = Offset(p.at.x.toFloat().coerceIn(0.02f, 0.98f) * size.width, p.at.y.toFloat().coerceIn(0.05f, 0.95f) * size.height)
            val r = size.height * 0.085f
            if (k > 0) drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.32f - k * 0.04f), r * 0.55f, c) else {
                drawCircle(Color(0x55FFFFFF), r, c)
                drawCircle(Color(0xFF111111), r, c, style = Stroke(r * 0.3f))
                drawCircle(Color(0xFFFFE066), r, c, style = Stroke(r * 0.16f))
            }
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        shows.forEachIndexed { i, s ->
            FilterChip(
                selected = i == at, onClick = { at = i; clock.longValue = 0; going = true },
                label = {
                    Text(stringResource(when (s.scene) { is Scene.Talk -> R.string.gaze_act_talk; is Scene.Cue -> R.string.gaze_act_follow; else -> R.string.gaze_act_people }))
                },
            )
        }
    }
}
