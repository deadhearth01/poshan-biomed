@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.SessionStatus
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.attention.GazeSummary
import com.teamposhan.biomed.domain.growth.GrowthLog
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.schedule.Check
import com.teamposhan.biomed.domain.schedule.CheckState
import com.teamposhan.biomed.domain.schedule.ChildTimeline
import com.teamposhan.biomed.locale.AppLocale
import com.teamposhan.biomed.text.epochDayOf
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.DomainChip
import com.teamposhan.biomed.ui.components.LinkGroup
import com.teamposhan.biomed.ui.components.LinkRow
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.components.RiskChip
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** From when a check can be made. For a child born early it is counted from the day the child was expected. */
internal fun dayOf(child: ChildProfile, months: Int): LocalDate {
    val early = AgeCalculator.chronologicalMonths(child) - AgeCalculator.assessmentMonths(child)
    return LocalDate.ofEpochDay(child.dateOfBirthEpochDay).plusMonths(months.toLong()).plusDays((early * 30.4375f).toLong())
}

@Composable
internal fun date(day: LocalDate): String {
    val language = AppLocale.current()
    return remember(day, language) { day.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag(language))) }
}

internal fun dayOf(visit: AssessmentSession): LocalDate = Instant.ofEpochMilli(visit.completedAt ?: visit.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()

/** One line of the road: one of the twelve checks, or a visit in between. */
private class Stage(val age: Float, val check: Check?, val visit: AssessmentSession?)

/**
 * One child's whole road: the check to do now, every visit so far with its results, and what is
 * still to come, from two months to five years.
 */
@Composable
fun TimelineScreen(
    child: ChildProfile?,
    sessions: List<AssessmentSession>,
    onStart: () -> Unit,
    onOpenReport: (AssessmentSession) -> Unit,
    onOpenCharts: () -> Unit,
    onMeasure: () -> Unit,
    onAddChild: () -> Unit,
) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
    if (child == null) {
        Spacer(Modifier.height(24.dp))
        Text(tr("Here you see every check of your child, from two months to five years."), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(20.dp))
        PoshanPrimaryButton(tr("Add a child"), onClick = onAddChild)
        return@Column
    }
    val age = AgeCalculator.assessmentMonths(child)
    val timeline = remember(age, sessions) { ChildTimeline.of(age, sessions) }

    Spacer(Modifier.height(8.dp))
    Now(child, timeline, onStart)
    Spacer(Modifier.height(12.dp))
    Size(remember(child, sessions) { GrowthLog.latest(child, sessions) }, child, onOpenCharts, onMeasure)

    val past = remember(timeline) {
        (timeline.checks.filter { it.state in PAST }.map { Stage(it.months.toFloat(), it, it.visit) } + timeline.extra.map { Stage(it.ageMonthsAtAssessment, null, it) })
            .sortedByDescending { it.age }
    }
    if (past.isNotEmpty()) {
        Heading(tr("So far"))
        past.forEachIndexed { i, stage -> StageRow(child, stage, last = i == past.lastIndex, onOpenReport) }
    }
    val ahead = timeline.checks.filter { it.state == CheckState.AHEAD }
    if (ahead.isNotEmpty()) {
        Heading(tr("Coming up"))
        ahead.forEachIndexed { i, check -> StageRow(child, Stage(check.months.toFloat(), check, null), last = i == ahead.lastIndex, onOpenReport) }
    }
    Spacer(Modifier.height(20.dp))
    LinkGroup(listOf(LinkRow(Icons.Filled.BarChart, tr("Growth charts"), onClick = onOpenCharts)))
    Spacer(Modifier.height(32.dp))
}

/** The last weight and height, and the plus that adds another one. */
@Composable
private fun Size(last: GrowthLog.Entry?, child: ChildProfile, onOpen: () -> Unit, onAdd: () -> Unit) = PoshanCard(onClick = onOpen, contentPadding = PaddingValues(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), shape = MaterialTheme.shapes.extraLarge) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr("Weight and height"), style = MaterialTheme.typography.titleMedium)
            Text(
                if (last == null) tr("Not measured yet") else listOfNotNull(last.weightKg?.let { "%.1f kg".format(it) }, last.heightCm?.let { "%.1f cm".format(it) }).joinToString("  ·  "),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
            )
            if (last != null) Text(tr("At {0}", AgeCalculator.real(child, last.day)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledIconButton(onAdd, Modifier.size(56.dp), shape = MaterialShapes.Cookie9Sided.toShape()) { Icon(Icons.Filled.Add, tr("Add weight and height"), Modifier.size(28.dp)) }
    }
}

private val PAST = setOf(CheckState.DONE, CheckState.CAUGHT_UP, CheckState.WITH_NOW)

@Composable
private fun Heading(text: String) = Text(
    text, Modifier.padding(top = 28.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
)

/** The one thing to do, or when the next one is. */
@Composable
private fun Now(child: ChildProfile, timeline: ChildTimeline, onStart: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val now = timeline.now
    PoshanCard(container = if (now != null) c.primaryContainer else c.surfaceContainerHigh, contentPadding = PaddingValues(20.dp), shape = MaterialTheme.shapes.extraLarge) {
        val next = timeline.next
        val ink = if (now != null) c.onPrimaryContainer else c.onSurface
        Text(
            when {
                now != null -> tr("Check to do now: {0}", tr(now.label))
                next != null -> tr("Next check: {0}", tr(next.label))
                else -> tr("The last of the twelve checks is behind you")
            },
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = ink,
        )
        if (now != null || next != null) Text(
            if (now != null) tr(now.focus) else tr("From {0}", date(dayOf(child, next!!.months))),
            Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge, color = ink,
        )
        if (now != null && timeline.checks.any { it.state == CheckState.WITH_NOW }) {
            Text(tr("It also asks what the earlier checks would have asked. Nothing is lost."), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = ink)
        }
        Spacer(Modifier.height(16.dp))
        val said = tr("{0} of {1} checks covered", timeline.settled, timeline.checks.size)
        LinearWavyProgressIndicator({ timeline.settled / timeline.checks.size.toFloat() }, Modifier.fillMaxWidth().semantics { contentDescription = said })
        Text(said, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, color = ink)
        if (now != null) {
            Spacer(Modifier.height(16.dp))
            if (now.state == CheckState.STARTED) PoshanPrimaryButton(tr("Go on with the check"), icon = Icons.AutoMirrored.Filled.ArrowForward, onClick = onStart)
            else PoshanPrimaryButton(tr("Start the check"), icon = Icons.Filled.PlayArrow, onClick = onStart)
        }
    }
}

@Composable
private fun StageRow(child: ChildProfile, stage: Stage, last: Boolean, onOpenReport: (AssessmentSession) -> Unit) {
    val c = MaterialTheme.colorScheme
    val visit = stage.visit
    val state = stage.check?.state
    val (icon, shape, ground, ink) = when {
        visit?.status == SessionStatus.DRAFT -> Mark(Icons.Filled.Edit, MaterialShapes.Cookie7Sided, Marigold, MarigoldInk)
        visit != null -> Mark(Icons.Filled.Check, MaterialShapes.Cookie9Sided, c.primary, c.onPrimary)
        state == CheckState.AHEAD -> Mark(Icons.Filled.Schedule, MaterialShapes.Circle, c.surfaceContainerHighest, c.onSurfaceVariant)
        else -> Mark(Icons.Filled.DoneAll, MaterialShapes.Circle, c.secondaryContainer, c.onSecondaryContainer)
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(44.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp).background(ground, shape.toShape()), Alignment.Center) { Icon(icon, contentDescription = null, Modifier.size(20.dp), ink) }
            if (!last) Box(Modifier.width(3.dp).weight(1f).padding(vertical = 4.dp).background(c.outlineVariant, MaterialTheme.shapes.small))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 18.dp)) {
            if (visit != null) VisitCard(stage.check?.label?.let { tr(it) } ?: AgeCalculator.real(child, epochDayOf(visit.startedAt)), visit, onOpenReport)
            else {
                Text(tr(stage.check!!.label), style = MaterialTheme.typography.titleMedium)
                Text(
                    when (state) {
                        CheckState.AHEAD -> tr("From {0}", date(dayOf(child, stage.check.months)))
                        CheckState.WITH_NOW -> tr("Part of the check to do now")
                        else -> tr("Asked in a later check")
                    },
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                )
                if (state == CheckState.AHEAD) Text(tr(stage.check.focus), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
        }
    }
}

private data class Mark(val icon: ImageVector, val shape: RoundedPolygon, val ground: Color, val ink: Color)

/** A visit: when, how it came out, and touched, all its results and the way to the whole report. */
@Composable
private fun VisitCard(title: String, visit: AssessmentSession, onOpenReport: (AssessmentSession) -> Unit) {
    var open by rememberSaveable(visit.id) { mutableStateOf(false) }
    PoshanCard(onClick = { open = !open }, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (visit.status == SessionStatus.DRAFT) tr("Begun on {0}, not finished", date(dayOf(visit))) else date(dayOf(visit)),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = if (open) tr("Collapse") else tr("Expand"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        visit.composite?.band?.let { Spacer(Modifier.height(8.dp)); RiskChip(it) }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
                for (part in visit.categoryResults) Line(categoryName(part.category)) { DomainChip(part.status) }
                visit.dq?.let { Line(tr("Skills for this age")) { Value("${it.dq.toInt()}%") } }
                visit.growth?.let { g ->
                    val z = visit.growthZ
                    g.weightKg?.let { Measure(tr("Weight"), "%.1f kg".format(it), z?.weightForAge) }
                    g.heightCm?.let { Measure(GrowthStandards.measurementLabel(visit.ageMonthsAtAssessment), "%.1f cm".format(it), z?.heightForAge) }
                    g.muacMm?.let { Measure(tr("Arm"), "%.1f cm".format(it / 10), z?.muacForAge) }
                }
                visit.attention?.let { Line(tr("The watching game")) {}; Text(GazeSummary.line(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                visit.vitaminD?.let { Line(tr("Sunlight and vitamin D")) { RiskChip(it.band) } }
                Spacer(Modifier.height(4.dp))
                PoshanTonalButton(tr("Open the full report"), icon = Icons.AutoMirrored.Filled.ArrowForward) { onOpenReport(visit) }
            }
        }
    }
}

@Composable
private fun Line(name: String, value: @Composable () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f).padding(end = 10.dp), style = MaterialTheme.typography.bodyLarge)
    value()
}

@Composable
private fun Value(text: String, colour: Color = MaterialTheme.colorScheme.primary) = Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colour)

/** The colour says whether it is usual for the age, as on the growth charts. */
@Composable
private fun Measure(name: String, value: String, z: Float?) = Line(name) { Value(value, if (z == null) MaterialTheme.colorScheme.onSurface else zColor(z)) }
