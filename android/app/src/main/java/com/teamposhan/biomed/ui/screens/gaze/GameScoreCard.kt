package com.teamposhan.biomed.ui.screens.gaze

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.domain.attention.GameScore
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.theme.riskColors

/** The points of the watching game: all together, then each part, as for the skills in part one. */
@Composable
fun GameScoreCard(result: AttentionResult, before: AttentionResult?) {
    val score = remember(result) { GameScore.of(result) } ?: return
    val last = remember(before) { before?.let(GameScore::of) }
    PoshanCard {
        Text(tr("Points for the watching game"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        PointsBar(tr("All together"), score.points, thick = true)
        if (last != null) Text(tr("Last time: {0}", last.points), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        for (part in score.parts) { Spacer(Modifier.height(10.dp)); PointsBar(part.name, part.points) }
        Spacer(Modifier.height(12.dp))
        Text(tr("Out of 100. Use it to compare with the next visit. It is not a diagnosis."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PointsBar(name: String, points: Int, thick: Boolean = false) {
    var grown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { grown = true }
    val share by animateFloatAsState(if (grown) points / 100f else 0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), label = "points")
    val c = riskColors
    val colour = when { points < 45 -> c.priority; points < 65 -> c.monitor; else -> c.low }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = if (thick) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
            Text("$points", style = if (thick) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        val height = if (thick) 14.dp else 8.dp
        Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(height).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(height).clip(CircleShape).background(colour))
        }
    }
}
