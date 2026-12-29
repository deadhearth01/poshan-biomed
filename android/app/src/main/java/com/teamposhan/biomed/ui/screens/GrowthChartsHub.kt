package com.teamposhan.biomed.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.growth.GrowthLog
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.growth.SampleGrowthData
import com.teamposhan.biomed.growth.GrowthPoint
import com.teamposhan.biomed.growth.growthHistoryFor
import com.teamposhan.biomed.growth.growthPages
import com.teamposhan.biomed.text.shortDate
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.pageScroll

/**
 * All four WHO charts for a child, reachable from home without finishing an assessment
 * first — growth is tracked across visits, so it should not be locked behind a report.
 */
@Composable
fun GrowthChartsHubScreen(
    child: ChildProfile?,
    sessions: List<AssessmentSession>,
    latest: AssessmentSession?,
    onOpenChart: (GrowthStandards.Metric, Boolean) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Long) -> Unit,
) {
    var sampleData by remember { mutableStateOf(false) }

    val sex = child?.sex ?: Sex.MALE
    val realAge = latest?.ageMonthsAtAssessment
        ?: child?.let { AgeCalculator.assessmentMonths(it) }
        ?: 0f
    val ageMonths = if (sampleData && realAge <= 0f) SampleGrowthData.FALLBACK_AGE_MONTHS else realAge
    val seed = child?.id?.hashCode() ?: 0

    Column(
        Modifier
            .fillMaxSize()
            .pageScroll(),
    ) {
        if (child == null) {
            InfoBanner(tr("Add a child first — the charts plot against that child's age and sex."))
            return@Column
        }

        if (sampleData) {
            InfoBanner(tr("These are made-up measurements, to show how the charts work. Nothing here is saved."))
            Gap(12)
        } else {
            PoshanPrimaryButton(tr("Add weight and height"), icon = Icons.Filled.Add, onClick = onAdd)
            Text(tr("From today, or from any day before."), Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Gap(14)
        }

        val real = GrowthStandards.Metric.entries.associateWith { growthHistoryFor(it, child, sessions) }
        // The arm has a chart only once it was measured, which few children need.
        for (metric in GrowthStandards.Metric.entries) {
            if (metric == GrowthStandards.Metric.MUAC_FOR_AGE && !sampleData && real.getValue(metric).isEmpty()) continue
            GrowthChartCard(
                metric = metric,
                sex = sex,
                ageMonths = ageMonths,
                history = if (sampleData) {
                    SampleGrowthData.history(metric, sex, ageMonths, seed)
                        .map { (month, value) -> GrowthPoint(month, value) }
                } else {
                    real.getValue(metric)
                },
                onOpen = { onOpenChart(metric, sampleData) },
                onOpenInfo = { onOpenChart(metric, sampleData) },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            )
        }
        val entries = remember(child, sessions) { GrowthLog.of(child, sessions).reversed() }
        if (!sampleData && entries.isNotEmpty()) { ShareChart(child, picture = false) { growthPages(child, sessions) }; Gap(16) }
        if (!sampleData && entries.isNotEmpty()) {
            SectionLabel(tr("Everything measured so far"))
            Gap(6)
            for (entry in entries) MeasuredRow(child, entry, onRemove)
            Gap(12)
        }
        PoshanCard(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Show an example"), style = MaterialTheme.typography.titleSmall)
                    Text(tr("Made-up measurements, to see how the charts work"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = sampleData, onCheckedChange = { sampleData = it })
            }
        }
        Gap(24)
    }
}

@Composable
private fun MeasuredRow(child: ChildProfile, entry: GrowthLog.Entry, onRemove: (Long) -> Unit) = PoshanCard(Modifier.padding(bottom = 8.dp), contentPadding = PaddingValues(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(listOfNotNull(entry.weightKg?.let { "%.1f kg".format(it) }, entry.heightCm?.let { "%.1f cm".format(it) }, entry.muacMm?.let { tr("Arm") + " %.1f cm".format(it / 10) }).joinToString("  ·  "), style = MaterialTheme.typography.titleMedium)
            Text(shortDate(entry.day) + "  ·  " + AgeCalculator.real(child, entry.day), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (entry.single) IconButton({ onRemove(entry.day) }) { Icon(Icons.Filled.Delete, tr("Remove"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
