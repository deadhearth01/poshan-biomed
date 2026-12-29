@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiPeople
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.SessionStatus
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.report.Report
import com.teamposhan.biomed.domain.report.ReportBuilder
import com.teamposhan.biomed.locale.AppLocale
import com.teamposhan.biomed.text.epochDayOf
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.ConnectedTabs
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.growth.growthHistoryFor
import com.teamposhan.biomed.ui.components.LinkGroup
import com.teamposhan.biomed.ui.components.LinkRow
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.components.ResultHero
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.WhyButton
import com.teamposhan.biomed.ui.components.WhyLibrary
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.riskColors
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The reports of one child: the current one, and every earlier one, month by month.
 *
 * An earlier report is shown as it was: worked out from that visit and the ones before it, with
 * its own answers, and sent in the same way as the current one.
 *
 * @param visits every visit of this child, in any order
 * @param openAt the visit whose report is wanted, when one comes from the timeline
 */
@Composable
fun ReportScreen(
    child: ChildProfile?,
    visits: List<AssessmentSession>,
    openAt: String? = null,
    onOpenChart: (GrowthStandards.Metric, Boolean) -> Unit = { _, _ -> },
    onOpenModule: (ModuleDetail, AssessmentSession) -> Unit = { _, _ -> },
    doctorName: String = "",
    doctorPhone: String = "",
) {
    if (child == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) { Text(tr("Add a child first. Their report appears here."), textAlign = TextAlign.Center) }
        return
    }
    val all = remember(visits) { visits.distinctBy { it.id }.sortedByDescending { it.startedAt } }
    val current = all.firstOrNull()
    val earlier = all.drop(1)
    val wanted = openAt?.takeIf { id -> earlier.any { it.id == id } }
    var past by rememberSaveable(child.id) { mutableStateOf(wanted != null) }
    var opened by rememberSaveable(child.id) { mutableStateOf(wanted) }
    val shown = if (!past) current else earlier.firstOrNull { it.id == opened }
    // From the list one goes back to the list; from the timeline straight back to the timeline.
    BackHandler(past && opened != null && opened != wanted) { opened = null }
    BackHandler(past && opened == null && wanted == null) { past = false }

    Column(Modifier.fillMaxSize()) {
        ConnectedTabs(
            listOf(tr("Current report"), if (earlier.isEmpty()) tr("Earlier reports") else "${tr("Earlier reports")}  ${earlier.size}"),
            if (past) 1 else 0, Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
        ) { past = it == 1; opened = null }

        if (past && shown == null) EarlierList(child, earlier) { opened = it.id }
        else key(shown?.id) {
            val at = all.indexOf(shown)
            Box(Modifier.fillMaxSize()) {
                OneReport(child, shown, all.drop(at.coerceAtLeast(0)), onOpenChart, onOpenModule) {
                    if (past && shown != null) Which(shown, number = all.size - at, of = all.size, onList = { opened = null }, onOlder = all.getOrNull(at + 1)?.let { { opened = it.id } }, onNewer = { if (at == 1) { past = false; opened = null } else opened = all[at - 1].id })
                }
                SendMenu(child, shown, all.drop(at.coerceAtLeast(0)), doctorName, doctorPhone, Modifier.align(Alignment.BottomEnd))
            }
        }
    }
}

// ---------------------------------------------------------------- the earlier ones

@Composable
private fun EarlierList(child: ChildProfile, earlier: List<AssessmentSession>, onOpen: (AssessmentSession) -> Unit) {
    if (earlier.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Box(Modifier.size(108.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie12Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.History, null, Modifier.size(50.dp), MaterialTheme.colorScheme.onSecondaryContainer) }
            Text(tr("No earlier reports yet"), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(tr("After the next visit, the report you have now is kept here."), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val haptics = rememberAppHaptics()
    val language = AppLocale.current()
    val months = remember(earlier) { earlier.groupBy { YearMonth.from(dayOf(it)) }.toList() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        for ((month, of) in months) {
            item(key = month.toString()) {
                Text(remember(month, language) { month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag(language))) }, Modifier.padding(top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            itemsIndexed(of, key = { _, it -> it.id }) { i, visit ->
                val look = lookOf(visit.composite?.band)
                SegmentedListItem(
                    onClick = { haptics.click(); onOpen(visit) }, shapes = ListItemDefaults.segmentedShapes(i, of.size), modifier = Modifier.heightIn(min = 96.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    leadingContent = {
                        Box(Modifier.size(58.dp).background(look.colour, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Text("${dayOf(visit).dayOfMonth}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White) }
                    },
                    supportingContent = {
                        Column {
                            Text(look.said, style = MaterialTheme.typography.bodyLarge)
                            val size = listOfNotNull(visit.growth?.weightKg?.let { "%.1f kg".format(it) }, visit.growth?.heightCm?.let { "%.1f cm".format(it) })
                            val more = if (visit.status == SessionStatus.DRAFT) size + tr("Not finished") else size
                            if (more.isNotEmpty()) Text(more.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium)
                        }
                    },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) { Text(tr("At {0}", AgeCalculator.real(child, epochDayOf(visit.startedAt))), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

private class Look(val icon: ImageVector, val colour: Color, val said: String)

@Composable
private fun lookOf(band: RiskBand?): Look = when (band) {
    RiskBand.ON_TRACK -> Look(Icons.Filled.Check, riskColors.low, tr("On track"))
    RiskBand.MONITOR -> Look(Icons.Filled.Visibility, riskColors.monitor, tr("Keep an eye on it"))
    RiskBand.REVIEW -> Look(Icons.Filled.PriorityHigh, riskColors.review, tr("Worth a closer look"))
    RiskBand.PRIORITY -> Look(Icons.Filled.PriorityHigh, riskColors.priority, tr("Needs to be seen soon"))
    null -> Look(Icons.Filled.QuestionMark, MaterialTheme.colorScheme.outline, tr("Not enough has been checked yet"))
}

/** Which report this is, with the older and the newer one beside it. */
@Composable
private fun Which(visit: AssessmentSession, number: Int, of: Int, onList: () -> Unit, onOlder: (() -> Unit)?, onNewer: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    val haptics = rememberAppHaptics()
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val older = tr("Older report")
        val newer = tr("Newer report")
        FilledTonalIconButton({ haptics.click(); onOlder?.invoke() }, IconButtonDefaults.shapes(), Modifier.size(48.dp).semantics { contentDescription = older }, enabled = onOlder != null) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(date(dayOf(visit)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(tr("Report {0} of {1}", number, of), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalIconButton({ haptics.click(); onNewer() }, IconButtonDefaults.shapes(), Modifier.size(48.dp).semantics { contentDescription = newer }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
    }
    Box(Modifier.padding(top = 8.dp)) { PoshanTonalButton(tr("All earlier reports"), icon = Icons.AutoMirrored.Filled.List, onClick = onList) }
}

// ---------------------------------------------------------------- one report

/**
 * What was found comes first, then what changed, the charts, and every detail. The ways to send it
 * are behind one button: as four stacked buttons they covered half of a small phone.
 *
 * @param upTo this visit and the ones before it, newest first
 */
@Composable
private fun OneReport(child: ChildProfile, visit: AssessmentSession?, upTo: List<AssessmentSession>, onOpenChart: (GrowthStandards.Metric, Boolean) -> Unit, onOpenModule: (ModuleDetail, AssessmentSession) -> Unit, top: @Composable () -> Unit) {
    val language = AppLocale.current()
    val report = remember(child, visit, upTo, language) { ReportBuilder.report(child, visit, upTo) }
    val ageMonths = visit?.ageMonthsAtAssessment ?: AgeCalculator.assessmentMonths(child)
    val summary = report.sections.first()
    val overall = (summary.lines.firstOrNull() as? Report.Row)?.takeIf { visit != null }
    val before = upTo.drop(1).firstOrNull()

    // Room at the end so the button never covers the last line.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { top() }
        if (visit != null && overall != null) item {
            val look = lookOf(visit.composite?.band)
            ResultHero(look.icon, look.colour, overall.value, "${date(dayOf(visit))}  ·  ${tr("At {0}", AgeCalculator.real(child, epochDayOf(visit.startedAt)))}")
        }
        item { ReportSection(if (overall == null) summary else Report.Section(summary.title, summary.lines.drop(1)), open = true) }
        if (visit != null && before != null) {
            val changes = changesOf(before, visit)
            if (changes.isNotEmpty()) item { Changes(tr("Since the report of {0}", date(dayOf(before))), changes) }
        }
        item {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(tr("Growth charts"), Modifier.weight(1f))
                WhyButton(WhyLibrary.growthZScore, label = tr("What is SD?"))
            }
        }
        items(GrowthStandards.Metric.entries.filter { it != GrowthStandards.Metric.MUAC_FOR_AGE || visit?.growth?.muacMm != null }, key = { it.name }) { metric ->
            GrowthChartCard(
                metric = metric,
                sex = child.sex,
                ageMonths = ageMonths,
                history = remember(metric, upTo) { growthHistoryFor(metric, child, upTo) },
                onOpen = { onOpenChart(metric, false) },
                onOpenInfo = { onOpenChart(metric, false) },
            )
        }
        if (visit != null) {
            item { SectionLabel(tr("Everything in detail"), Modifier.padding(top = 8.dp)) }
            items(report.sections.drop(1)) { ReportSection(it) }
            item {
                SectionLabel(tr("Questions and answers"), Modifier.padding(top = 8.dp, bottom = 6.dp))
                LinkGroup(
                    listOf(
                        LinkRow(Icons.Filled.EmojiPeople, tr("Everyday skills")) { onOpenModule(ModuleDetail.MILESTONES, visit) },
                        LinkRow(Icons.Filled.Restaurant, tr("Feeding")) { onOpenModule(ModuleDetail.NUTRITION, visit) },
                        LinkRow(Icons.Filled.Visibility, tr("Looking and attention")) { onOpenModule(ModuleDetail.ATTENTION, visit) },
                        LinkRow(Icons.Filled.WbSunny, tr("Sunlight and vitamin D")) { onOpenModule(ModuleDetail.VITAMIN_D, visit) },
                    ),
                )
            }
        }
        item { InfoBanner(stringResource(R.string.screening_not_diagnosis)) }
    }
}

internal class Change(val name: String, val from: String, val to: String)

/** What was measured at both visits. Only the numbers: what they mean is said by the report itself. */
internal fun changesOf(before: AssessmentSession, now: AssessmentSession): List<Change> = buildList {
    fun add(name: String, a: Float?, b: Float?, unit: String, digits: Int) { if (a != null && b != null) add(Change(name, "%.${digits}f".format(a), "%.${digits}f$unit".format(b))) }
    add(tr("Weight"), before.growth?.weightKg, now.growth?.weightKg, " kg", 1)
    add(tr("Height"), before.growth?.heightCm, now.growth?.heightCm, " cm", 1)
    add(tr("Arm"), before.growth?.muacMm?.div(10), now.growth?.muacMm?.div(10), " cm", 1)
    add(tr("Skills for this age"), before.dq?.dq, now.dq?.dq, "%%", 0)
}

@Composable
private fun Changes(title: String, changes: List<Change>) = PoshanCard {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    for (change in changes) Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(change.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(change.from, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
        Text(change.to, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
