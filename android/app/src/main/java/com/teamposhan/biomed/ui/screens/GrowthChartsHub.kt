package com.teamposhan.biomed.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.growth.SampleGrowthData
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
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
    onRecordMeasurement: () -> Unit,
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
            // Always here: growth is a series, and the button used to vanish after the first time.
            PoshanPrimaryButton(tr("Record weight and height"), icon = Icons.Filled.Add, onClick = onRecordMeasurement)
            Gap(14)
        }

        GrowthStandards.Metric.entries.forEach { metric ->
            GrowthChartCard(
                metric = metric,
                sex = sex,
                ageMonths = ageMonths,
                history = if (sampleData) {
                    SampleGrowthData.history(metric, sex, ageMonths, seed)
                        .map { (month, value) -> GrowthPoint(month, value) }
                } else {
                    growthHistoryFor(metric, sessions, latest)
                },
                onOpen = { onOpenChart(metric, sampleData) },
                onOpenInfo = { onOpenChart(metric, sampleData) },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            )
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
