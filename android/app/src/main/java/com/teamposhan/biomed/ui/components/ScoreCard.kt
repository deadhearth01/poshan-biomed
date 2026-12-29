package com.teamposhan.biomed.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.domain.report.skillName
import com.teamposhan.biomed.domain.scoring.MilestoneScores
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.theme.riskColors

/** The points for all skills together, and touched, for each kind of skill and each age in it. */
@Composable
fun ScoreCard(session: AssessmentSession?, modifier: Modifier = Modifier) {
    val result = remember(session?.answers, session?.ageMonthsAtAssessment) { session?.let { MilestoneScores.of(it.answers, it.ageMonthsAtAssessment) } } ?: return
    if (result.all.answered == 0) return
    PoshanCard(modifier) {
        Text(tr("Points for skills"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Gap(12)
        Bar(tr("All together"), result.all, thick = true)
        for (area in result.areas) {
            var open by rememberSaveable(area.category) { mutableStateOf(false) }
            Gap(6)
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).then(if (area.byAge.size > 1) Modifier.clickable { open = !open } else Modifier).padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Bar(skillName(area.category), area.score) }
                    if (area.byAge.size > 1) Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = if (open) tr("Collapse") else tr("Expand"), Modifier.padding(start = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AnimatedVisibility(open) {
                    Column(Modifier.padding(start = 14.dp, top = 8.dp), Arrangement.spacedBy(8.dp)) { for ((band, score) in area.byAge) Bar(tr(band.label), score) }
                }
            }
        }
        Gap(8)
        Text(tr("Yes is 1 point, Sometimes is half a point, Not yet is 0. What the parent is not sure of is left out of the points."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bar(name: String, score: MilestoneScores.Score, thick: Boolean = false) {
    var grown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { grown = true }
    val share by animateFloatAsState(if (grown) score.share ?: 0f else 0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), label = "points")
    val c = riskColors
    val colour = when { score.share == null -> MaterialTheme.colorScheme.outline; score.share!! < 0.5f -> c.priority; score.share!! < 0.75f -> c.monitor; else -> c.low }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = if (thick) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
            Text(score.label, style = if (thick) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        val height = if (thick) 14.dp else 8.dp
        Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(height).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(height).clip(CircleShape).background(colour))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for ((label, count) in listOf(tr("Yes") to score.yes, tr("Sometimes") to score.sometimes, tr("Not yet") to score.notYet, tr("Parent not sure") to score.notSure)) {
                if (count > 0) Text("$label $count", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
