@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens.gaze

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.domain.attention.GazeSummary
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.StatusChip
import com.teamposhan.biomed.ui.theme.riskColors
import kotlin.math.PI
import kotlin.math.tan

/**
 * What a watching session showed, in the order a parent needs it: what it comes to, what was
 * seen, how the face answered, and how well any of it could be seen. The same whether it is
 * opened straight after the game or months later.
 *
 * @param before the last session worth comparing with
 * @param replay shown between what was seen and the rest, if there is one
 */
@Composable
fun ColumnScope.GazeFindings(result: AttentionResult, before: AttentionResult?, replay: @Composable () -> Unit = {}) {
    if (!result.calibrated) {
        Headline(Icons.AutoMirrored.Filled.HelpOutline, MaterialTheme.colorScheme.outline, stringResource(R.string.gaze_old), stringResource(R.string.gaze_old_body))
        return
    }
    Outcome(result)
    SectionLabel(stringResource(R.string.gaze_saw))
    Seen(
        R.string.gaze_act_people, result.peopleShare?.let { stringResource(R.string.gaze_did_people, percent(it)) }, result.peopleShare,
        "PEOPLE" in result.standsOut, before?.peopleShare?.let { "${percent(it)}%" },
    )
    Seen(
        R.string.gaze_act_talk, result.speakerShare?.let { stringResource(R.string.gaze_did_talk, percent(it)) }, result.speakerShare,
        "TALKERS" in result.standsOut, before?.speakerShare?.let { "${percent(it)}%" },
    )
    Seen(
        R.string.gaze_act_follow, if (result.cuesSeen > 0) stringResource(R.string.gaze_did_follow, result.cuesFollowed, result.cuesSeen) else null,
        share(result.cuesFollowed, result.cuesSeen), "FOLLOWING" in result.standsOut, before?.let { ofAll(it.cuesFollowed, it.cuesSeen) },
    )
    if (result.namesCalled > 0) Seen(
        R.string.gaze_act_name, stringResource(R.string.gaze_did_name, result.namesAnswered, result.namesCalled),
        share(result.namesAnswered, result.namesCalled), "NAME" in result.standsOut, before?.let { ofAll(it.namesAnswered, it.namesCalled) },
    )
    replay()
    Face(result, before)
    if (result.touchTargetsShown > 0 || result.butterflyTouching != null) {
        SectionLabel(stringResource(R.string.gaze_touch_title))
        if (result.touchTargetsShown > 0) Seen(
            R.string.gaze_act_bubbles, stringResource(R.string.gaze_did_bubbles, result.touchTargetsPopped, result.touchTargetsShown),
            share(result.touchTargetsPopped, result.touchTargetsShown), false, before?.let { ofAll(it.touchTargetsPopped, it.touchTargetsShown) },
        )
        if (result.butterflyTouching != null) Seen(
            R.string.gaze_act_butterfly, result.butterflyMissMm?.let { stringResource(R.string.gaze_did_butterfly, (it + 0.5f).toInt()) },
            null, false, before?.butterflyMissMm?.let { "${(it + 0.5f).toInt()} mm" },
        )
    }
    SectionLabel(stringResource(R.string.gaze_quality))
    HowWell(result)
    More(result)
}

private fun percent(x: Float) = (x * 100 + 0.5f).toInt()
private fun share(count: Int, of: Int) = if (of > 0) count.toFloat() / of else null
private fun ofAll(count: Int, of: Int) = if (of > 0) "$count / $of" else null

@Composable
private fun Outcome(result: AttentionResult) {
    val c = riskColors
    val quiet = MaterialTheme.colorScheme.primary
    if (result.advancedView) {
        Headline(Icons.Filled.Visibility, quiet, stringResource(R.string.gaze_out_advanced), stringResource(R.string.gaze_out_advanced_body))
        return
    }
    when (GazeSummary.outcome(result)) {
        Reading.Outcome.NOTHING_NOTED -> Headline(Icons.Filled.Check, c.low, stringResource(R.string.gaze_out_nothing), stringResource(R.string.gaze_out_nothing_body))
        Reading.Outcome.WATCH -> Headline(Icons.Filled.Visibility, c.monitor, stringResource(R.string.gaze_out_watch), stringResource(R.string.gaze_out_watch_body))
        Reading.Outcome.ASK -> Headline(Icons.Filled.PriorityHigh, c.review, stringResource(R.string.gaze_out_ask), stringResource(R.string.gaze_out_ask_body))
        Reading.Outcome.NOT_ENOUGH ->
            Headline(Icons.AutoMirrored.Filled.HelpOutline, MaterialTheme.colorScheme.outline, stringResource(R.string.gaze_out_little), stringResource(R.string.gaze_out_little_body))
        Reading.Outcome.RECORD_ONLY -> Headline(Icons.Filled.Save, quiet, stringResource(R.string.gaze_out_record), stringResource(R.string.gaze_out_record_body))
    }
}

@Composable
private fun Headline(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, body: String) =
    PoshanCard(container = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(64.dp).background(tint, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(icon, null, Modifier.size(32.dp), Color.White) }
            Text(title, style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(12.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge)
    }

@Composable
private fun Seen(title: Int, said: String?, share: Float?, standsOut: Boolean, before: String?) = PoshanCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (standsOut) StatusChip(stringResource(R.string.gaze_stands_out), riskColors.monitor)
    }
    Spacer(Modifier.height(4.dp))
    Text(said ?: stringResource(R.string.gaze_not_seen), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (share != null) {
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { share }, modifier = Modifier.fillMaxWidth().height(8.dp),
            color = if (standsOut) riskColors.monitor else riskColors.low, drawStopIndicator = {},
        )
    }
    if (said != null && before != null) LastTime(before)
}

@Composable
private fun LastTime(value: String) {
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.gaze_last_time, value), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

/** How the face answered people and things. Described and compared, because no phone has normal ranges for it. */
@Composable
private fun ColumnScope.Face(result: AttentionResult, before: AttentionResult?) {
    val people = result.facingPeople ?: return
    val things = result.facingThings ?: return
    SectionLabel(stringResource(R.string.gaze_res_face))
    PoshanCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.gaze_act_facing), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if ("FACING" in result.standsOut) StatusChip(stringResource(R.string.gaze_stands_out), riskColors.monitor)
            }
            Bar(stringResource(R.string.gaze_res_people), people)
            Bar(stringResource(R.string.gaze_res_things), things)
            before?.facingPeople?.let { LastTime("${percent(it)}% / ${before.facingThings?.let { t -> "${percent(t)}%" } ?: "-"}") }
            result.smilingPeople?.let { Text(stringResource(R.string.gaze_res_smiled, percent(it)), style = MaterialTheme.typography.bodyLarge) }
            result.interestedPeople?.let { Text(stringResource(R.string.gaze_res_interest, percent(it)), style = MaterialTheme.typography.bodyLarge) }
            Text(stringResource(R.string.gaze_no_guide), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Bar(name: String, share: Float) = Column {
    Row {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text("${percent(share)}%", style = MaterialTheme.typography.titleSmall)
    }
    Spacer(Modifier.height(4.dp))
    LinearProgressIndicator(progress = { share }, modifier = Modifier.fillMaxWidth().height(8.dp), drawStopIndicator = {})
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

/** Every number, for a health worker who asks. Folded away, because most have no agreed normal range. */
@Composable
private fun More(result: AttentionResult) {
    var open by rememberSaveable { mutableStateOf(false) }
    PoshanCard(onClick = { open = !open }) {
        Text(stringResource(R.string.gaze_more), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (open) for ((group, rows) in GazeSummary.groups(result)) {
            Spacer(Modifier.height(12.dp))
            Text(group, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for ((name, value) in rows) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(12.dp)) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(value, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
