@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.domain.immunization.DoseState
import com.teamposhan.biomed.domain.immunization.DoseStatus
import com.teamposhan.biomed.domain.immunization.ImmunizationSchedule
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.ConnectedTabs
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.components.TextLink
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.riskColors
import java.time.LocalDate

/** The doses of one visit to the centre: that is how the card is written, and how they are given. */
private class Together(val key: String, val title: String, val note: String, val icon: ImageVector, val ground: Color, val ink: Color, val noteInk: Color, val doses: List<DoseState>, val all: Boolean = false)

/**
 * The vaccination card.
 *
 * Three views: what is to be given, what has been, and what comes later, each by the visit it
 * belongs to with its date. Until something has been entered nothing is called late, because the
 * app does not know.
 */
@Composable
fun ImmunizationScreen(born: LocalDate, today: LocalDate, given: Set<String>, onToggle: (String) -> Unit, onGiveAll: (List<String>) -> Unit, onNone: () -> Unit) {
    val ageDays = (today.toEpochDay() - born.toEpochDay()).toInt().coerceAtLeast(0)
    val states = remember(ageDays, given) { ImmunizationSchedule.statusFor(ageDays, given, includeIap = true) }
    val (optional, national) = states.partition { it.dose.iapOnly && it.status != DoseStatus.GIVEN }
    fun having(vararg status: DoseStatus) = national.filter { it.status in status }
    val entered = given.isNotEmpty()
    val now = having(DoseStatus.OVERDUE, DoseStatus.DUE_SOON)
    val taken = having(DoseStatus.GIVEN)
    val later = having(DoseStatus.UPCOMING)
    val passed = having(DoseStatus.PASSED)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val haptics = rememberAppHaptics()
    val c = MaterialTheme.colorScheme
    val r = riskColors

    @Composable
    fun byVisit(doses: List<DoseState>, make: @Composable (String, List<DoseState>) -> Together) = doses.groupBy { it.dose.dueAgeDays to it.dose.group }.map { (visit, of) -> make(visit.second, of) }

    val groups: List<Together> = when (tab) {
        0 -> byVisit(now) { name, of ->
            val due = born.plusDays(of.first().dose.dueAgeDays.toLong())
            val late = entered && of.any { it.status == DoseStatus.OVERDUE }
            Together(
                "now-$name", tr(name), when {
                    late -> tr("Was due on {0}", date(due)) + " · " + latenessLabel(ageDays - of.first().dose.dueAgeDays)
                    of.any { it.status == DoseStatus.DUE_SOON } -> tr("Due now")
                    else -> tr("Usually given by now")
                },
                if (late) Icons.Filled.PriorityHigh else Icons.Filled.Vaccines, if (late) r.priority else c.primary, if (late) Color.White else c.onPrimary, if (late) r.priority else c.onSurfaceVariant, of, all = true,
            )
        } + if (entered || passed.isEmpty()) emptyList() else listOf(passedOnes(passed))
        1 -> byVisit(taken) { name, of -> Together("had-$name", tr(name), tr("{0} recorded. Touch one to correct a mistake.", of.size), Icons.Filled.Check, r.low, Color.White, c.onSurfaceVariant, of) }
        else -> byVisit(later) { name, of -> Together("later-$name", tr(name), tr("From {0}", date(born.plusDays(of.first().dose.dueAgeDays.toLong()))), Icons.Filled.Schedule, c.secondaryContainer, c.onSecondaryContainer, c.onSurfaceVariant, of) } +
            listOfNotNull(
                if (entered && passed.isNotEmpty()) passedOnes(passed) else null,
                optional.takeIf { it.isNotEmpty() }?.let { Together("optional", tr("Optional extras"), tr("From the Indian Academy of Paediatrics. Usually given privately, on top of the national schedule."), Icons.Filled.Vaccines, c.surfaceContainerHighest, c.onSurfaceVariant, c.onSurfaceVariant, it) },
            )
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        item(key = "standing") { Standing(entered, taken.size, now, later.minByOrNull { it.dose.dueAgeDays }?.let { it.dose.group to born.plusDays(it.dose.dueAgeDays.toLong()) }, onNone) }
        item(key = "tabs") {
            ConnectedTabs(listOf("${tr("To give")}  ${now.size}", "${tr("Taken")}  ${taken.size}", "${tr("Later")}  ${later.size}"), tab, Modifier.padding(top = 14.dp)) { tab = it }
        }
        if (groups.isEmpty()) item(key = "none-$tab") { Nothing(if (tab == 0) tr("Nothing to give now") else if (tab == 1) tr("Nothing recorded yet") else tr("Nothing more to come")) }
        for (group in groups) {
            item(key = group.key) {
                GroupHead(group, Modifier.animateItem()) { haptics.confirm(); onGiveAll(group.doses.map { it.dose.id }) }
            }
            itemsIndexed(group.doses, key = { _, state -> group.key + state.dose.id }) { i, state ->
                Dose(state, i, group.doses.size, Modifier.animateItem()) { haptics.confirm(); onToggle(state.dose.id) }
            }
        }
    }
}

@Composable
private fun passedOnes(doses: List<DoseState>) = MaterialTheme.colorScheme.let { c ->
    Together("passed", tr("Too late to give now"), tr("Tick one if it is on the card. If not, nothing needs doing."), Icons.Filled.Schedule, c.surfaceContainerHighest, c.onSurfaceVariant, c.onSurfaceVariant, doses)
}

/** The first thing one wants to know: is anything missing, and when is the next visit. */
@Composable
private fun Standing(entered: Boolean, had: Int, now: List<DoseState>, next: Pair<String, LocalDate>?, onNone: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    val late = now.count { it.status == DoseStatus.OVERDUE }
    val ground by animateColorAsState(if (!entered || now.isEmpty()) c.primaryContainer else c.surfaceContainerHigh, label = "standing")
    val ink = if (!entered || now.isEmpty()) c.onPrimaryContainer else c.onSurface
    PoshanCard(container = ground, shape = MaterialTheme.shapes.extraLarge, contentPadding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            val due = had + now.size
            Box(Modifier.size(92.dp), Alignment.Center) {
                if (!entered) Box(Modifier.size(84.dp).background(c.primary, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.Vaccines, null, Modifier.size(42.dp), c.onPrimary) }
                else {
                    CircularWavyProgressIndicator({ if (due == 0) 1f else had.toFloat() / due }, Modifier.matchParentSize(), color = if (late > 0) riskColors.priority else c.primary, trackColor = c.outlineVariant)
                    if (now.isEmpty()) Icon(Icons.Filled.DoneAll, null, Modifier.size(40.dp), c.primary)
                    else Text("$had/$due", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ink)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        !entered -> tr("Take out the vaccination card")
                        late == 1 -> tr("1 vaccine is late")
                        late > 0 -> tr("{0} vaccines are late", late)
                        now.isNotEmpty() -> tr("{0} to give now", now.size)
                        else -> tr("Everything up to now is given")
                    },
                    style = MaterialTheme.typography.headlineSmall, color = ink, fontWeight = FontWeight.Bold,
                )
                Text(
                    when {
                        !entered -> tr("Tick what has been given. After that the app can say what is due and remind you.")
                        now.isNotEmpty() -> tr("Visit your Anganwadi centre or health centre.")
                        next != null -> tr("Next: {0}, from {1}", tr(next.first), date(next.second))
                        else -> tr("Nothing more to come")
                    },
                    Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge, color = ink,
                )
            }
        }
        if (!entered) { Gap(14); PoshanTonalButton(tr("None have been given yet")) { haptics.click(); onNone() } }
    }
}

@Composable
private fun GroupHead(group: Together, modifier: Modifier, onAll: () -> Unit) = Row(modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Box(Modifier.size(44.dp).background(group.ground, MaterialShapes.Cookie7Sided.toShape()), Alignment.Center) { Icon(group.icon, null, Modifier.size(22.dp), group.ink) }
    Column(Modifier.weight(1f)) {
        Text(group.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(group.note, style = MaterialTheme.typography.bodyMedium, color = group.noteInk)
    }
    if (group.all && group.doses.size > 1) TextLink(tr("All given"), onClick = onAll)
}

/** One dose. The whole row records it, so ticking several does not mean hitting small boxes. */
@Composable
private fun Dose(state: DoseState, i: Int, of: Int, modifier: Modifier, onToggle: () -> Unit) {
    val had = state.status == DoseStatus.GIVEN
    SegmentedListItem(
        onClick = onToggle, shapes = ListItemDefaults.segmentedShapes(i, of),
        modifier = modifier.semantics { role = Role.Checkbox; toggleableState = if (had) ToggleableState.On else ToggleableState.Off },
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = {
            val shape = (if (had) MaterialShapes.Cookie9Sided else MaterialShapes.Circle).toShape()
            Box(Modifier.size(34.dp).background(if (had) riskColors.low else Color.Transparent, shape).border(2.dp, if (had) Color.Transparent else MaterialTheme.colorScheme.outline, shape), Alignment.Center) {
                if (had) Icon(Icons.Filled.Check, null, Modifier.size(20.dp), Color.White)
            }
        },
        supportingContent = { Text(tr(state.dose.against), style = MaterialTheme.typography.bodyMedium) },
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) { Text(tr(state.dose.name), style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun Nothing(text: String) = Column(Modifier.fillMaxWidth().padding(top = 44.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
    Box(Modifier.size(96.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie12Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.DoneAll, null, Modifier.size(44.dp), MaterialTheme.colorScheme.onSecondaryContainer) }
    Text(text, style = MaterialTheme.typography.titleLarge)
}

/** Turns a number of days late into something a caregiver reads without doing arithmetic. */
private fun latenessLabel(days: Int): String = when {
    days >= 730 -> tr("over 2 years late")
    days >= 365 -> tr("over a year late")
    days >= 60 -> tr("{0} months late", days / 30)
    days >= 30 -> tr("1 month late")
    days >= 14 -> tr("{0} weeks late", days / 7)
    days >= 7 -> tr("1 week late")
    else -> tr("{0} days late", days)
}
