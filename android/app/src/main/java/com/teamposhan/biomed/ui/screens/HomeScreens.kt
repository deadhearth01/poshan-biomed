@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiPeople
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.SessionStatus
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.progress.ModuleProgress
import com.teamposhan.biomed.gaze.SessionPlan
import com.teamposhan.biomed.text.today
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Badge
import com.teamposhan.biomed.ui.components.ChildAvatarImage
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.LinkGroup
import com.teamposhan.biomed.ui.components.LinkRow
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.RiskChip
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.accentColors
import com.teamposhan.biomed.ui.theme.riskColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun HomeScreen(
    role: UserRole,
    child: ChildProfile?,
    latest: AssessmentSession?,
    sessions: List<AssessmentSession>,
    login: LoginReminder? = null,
    backup: Backup?,
    onBackup: (Boolean) -> Unit,
    onSync: () -> Unit,
    onStartAssessment: () -> Unit,
    onAttention: () -> Unit,
    onImmunization: () -> Unit,
    onReport: () -> Unit,
    onAddChild: () -> Unit,
    onOpenChild: () -> Unit,
    onVitaminD: () -> Unit,
    onGrowthCharts: () -> Unit = {},
) {
    val accents = accentColors

    // Deliberately sparse. The previous version stacked a hero card, z-score chips, a
    // next-visit card, a progress bar, three module tiles, a continue button and a 2x2
    // action grid on one screen — every one of them justifiable, all of them together
    // unreadable. What survives: who this is, the one thing to do next, and a way to
    // everything else.
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(12.dp))

        if (child == null) {
            EmptyHome(onAddChild = onAddChild)
            return@Column
        }

        val ageMonths = AgeCalculator.assessmentMonths(child)

        // ---- who ------------------------------------------------------------
        if (login != null) {
            LoginCard(login)
            Spacer(Modifier.height(16.dp))
        }
        ChildHeader(child, ageMonths, band = latest?.composite?.band.takeIf { it != RiskBand.ON_TRACK || allDone(latest, ageMonths) }, onClick = onOpenChild)

        Spacer(Modifier.height(24.dp))

        // ---- the three modules, each with its own state ----------------------
        //
        // An earlier pass reduced this to a single "next step" card. That was too far: a
        // caregiver could not see what the screening consisted of, how far through it they
        // were, or go back to a finished part. All three are shown, with the next one
        // emphasised so there is still one obvious thing to do.
        // Counted from answers, not from whether a result exists: scoring runs on every
        // answer, so a result exists after the first tap. Babies under nine months have no
        // camera task, which left module 2 impossible to finish when it was judged by one.
        val visitAge = latest?.ageMonthsAtAssessment?.takeIf { it > 0f } ?: ageMonths
        val m1 = ModuleProgress.of(latest, visitAge, ModuleProgress.Module.MILESTONES)
        val m2 = ModuleProgress.of(latest, visitAge, ModuleProgress.Module.ATTENTION)
        val m3 = ModuleProgress.of(latest, visitAge, ModuleProgress.Module.VITAMIN_D)
        val m1Done = m1.complete
        val m2Done = m2.complete
        val m3Done = m3.complete
        val doneCount = listOf(m1Done, m2Done, m3Done).count { it }
        val currentStep = when {
            !m1Done -> 1
            !m2Done -> 2
            !m3Done -> 3
            else -> 0
        }

        ModuleList(
            listOf(
                ModuleItem(tr("Milestones"), moduleSubtitle(m1, tr("What your child can do")), m1, accents.mint, MaterialShapes.Cookie9Sided, Icons.Filled.EmojiPeople, onStartAssessment),
                ModuleItem(
                    tr("Attention & gaze"),
                    moduleSubtitle(m2, if (visitAge < SessionPlan.MIN_MONTHS) tr("A few questions") else tr("Watching game and questions")),
                    m2, accents.violet, MaterialShapes.Clover4Leaf, Icons.Filled.Visibility, onAttention,
                ),
                ModuleItem(tr("Nutrition & vitamin D"), moduleSubtitle(m3, tr("Questions, skin tone and urine test")), m3, accents.amber, MaterialShapes.Sunny, Icons.Filled.WbSunny, onVitaminD),
            ),
            next = currentStep - 1,
        )

        if (currentStep == 0) {
            Spacer(Modifier.height(18.dp))
            PoshanPrimaryButton(
                stringResource(R.string.view_report),
                onClick = onReport,
                icon = Icons.Filled.Assessment,
            )
        }

        Spacer(Modifier.height(32.dp))

        LinkGroup(
            listOf(
                LinkRow(Icons.Filled.BarChart, tr("Growth charts"), onClick = onGrowthCharts),
                LinkRow(Icons.Filled.Vaccines, stringResource(R.string.immunization), onClick = onImmunization),
                LinkRow(Icons.Filled.Assessment, tr("Report"), onClick = onReport),
            ),
        )

        if (latest?.status == SessionStatus.DRAFT) {
            Spacer(Modifier.height(20.dp))
            InfoBanner(stringResource(R.string.save_and_resume))
        }

        if (backup != null) {
            Spacer(Modifier.height(20.dp))
            BackupRow(backup, onBackup, onSync)
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun EmptyHome(onAddChild: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    val c = MaterialTheme.colorScheme
    val badges = listOf(
        Badge(Icons.Filled.Star, 0.05f, 0.12f, 50.dp, MaterialShapes.Sunny, Marigold, MarigoldInk),
        Badge(Icons.Filled.Favorite, 0.94f, 0.10f, 52.dp, MaterialShapes.Cookie7Sided, Coral, Color.White),
        Badge(Icons.Filled.EmojiPeople, 0.98f, 0.50f, 46.dp, MaterialShapes.Cookie9Sided, c.primary, c.onPrimary),
    )
    People(R.drawable.home_empty, ground(0xFFFFE2B0, 0xFF4A3510), badges, Modifier.fillMaxWidth().height(340.dp))
    Spacer(Modifier.height(12.dp))
    Title(tr("Let us begin with your child"))
    Under(tr("Write in the name and the birthday. It takes one minute."))
    Spacer(Modifier.height(24.dp))
    PoshanPrimaryButton(stringResource(R.string.add_child), onClick = onAddChild, icon = Icons.Filled.Add)
    Spacer(Modifier.height(24.dp))
}

/** "On track" is only said of a child in whom every part was checked. */
private fun allDone(session: AssessmentSession?, ageMonths: Float): Boolean {
    val age = session?.ageMonthsAtAssessment?.takeIf { it > 0f } ?: ageMonths
    return ModuleProgress.Module.entries.all { ModuleProgress.of(session, age, it).complete }
}

/** Name, age, and a risk chip only when there is one. Nothing else competes here. */
@Composable
private fun ChildHeader(
    child: ChildProfile,
    ageMonths: Float,
    band: RiskBand?,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable { haptics.tick(); onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChildAvatarImage(
            childId = child.id,
            name = child.name,
            sex = child.sex.name,
            ageMonths = ageMonths,
            size = 56,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                child.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                AgeCalculator.real(child),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Otherwise the questions seem to be for a younger child by mistake.
            AgeCalculator.counted(child)?.let {
                Text(tr("Born early, so compared as {0}", it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Under the name, which needs the whole width: beside it "Asha" broke in two.
            if (band != null) { Gap(6); RiskChip(band) }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}

private class ModuleItem(
    val title: String,
    val detail: String,
    val progress: ModuleProgress.Progress,
    val accent: Color,
    val shape: androidx.graphics.shapes.RoundedPolygon,
    val icon: ImageVector,
    val open: () -> Unit,
)

/** The three parts of a visit as one connected group, with the next one standing out. */
@Composable
private fun ModuleList(items: List<ModuleItem>, next: Int) {
    val haptics = rememberAppHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        items.forEachIndexed { i, item ->
            val done = item.progress.complete
            SegmentedListItem(
                onClick = { haptics.click(); item.open() },
                shapes = ListItemDefaults.segmentedShapes(i, items.size),
                modifier = Modifier.heightIn(min = 96.dp),
                verticalAlignment = Alignment.CenterVertically,
                leadingContent = {
                    Box(Modifier.size(60.dp), Alignment.Center) {
                        // The ring is this part's own progress, so half-finished work shows.
                        if (item.progress.started && !done) {
                            CircularWavyProgressIndicator(progress = { item.progress.fraction }, modifier = Modifier.matchParentSize())
                        }
                        Box(
                            Modifier.size(46.dp).background(if (done) riskColors.low else if (i == next) MaterialTheme.colorScheme.primary else item.accent, item.shape.toShape()),
                            Alignment.Center,
                        ) {
                            Icon(
                                if (done) Icons.Filled.Check else item.icon,
                                contentDescription = if (done) tr("Completed") else null,
                                tint = if (done || i == next) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                },
                trailingContent = {
                    Icon(
                        if (i == next) Icons.AutoMirrored.Filled.ArrowForward else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = if (i == next) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    )
                },
                supportingContent = { Text(item.detail) },
                colors = ListItemDefaults.segmentedColors(
                    containerColor = if (i == next) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) { Text(item.title, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

private fun moduleSubtitle(progress: ModuleProgress.Progress, untouched: String): String = when {
    progress.complete -> tr("Completed")
    progress.started -> tr("{0} of {1} done", progress.answered, progress.total)
    else -> untouched
}

/** There is internet, and nobody has logged in on this phone yet. */
class LoginReminder(val onLogIn: () -> Unit, val onLater: () -> Unit)

@Composable
private fun LoginCard(login: LoginReminder) = PoshanCard(container = MaterialTheme.colorScheme.tertiaryContainer, contentPadding = PaddingValues(18.dp)) {
    val ink = MaterialTheme.colorScheme.onTertiaryContainer
    Text(tr("You have internet now"), style = MaterialTheme.typography.titleLarge, color = ink)
    Gap(4)
    Text(tr("Log in with your mobile number, so that your records can be kept safe."), style = MaterialTheme.typography.bodyLarge, color = ink)
    Gap(14)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        PoshanPrimaryButton(tr("Log in"), Modifier.weight(1f), onClick = login.onLogIn)
        TextButton(onClick = login.onLater) { Text(tr("Later"), style = MaterialTheme.typography.titleMedium, color = ink) }
    }
}

/** Where the copy on the server stands. */
class Backup(val on: Boolean, val running: Boolean, val message: String?, val fine: Boolean)

/** The record is always safe on the phone; this is the extra copy, and the switch for it. */
@Composable
private fun BackupRow(backup: Backup, onChange: (Boolean) -> Unit, onNow: () -> Unit) {
    PoshanCard(onClick = if (backup.on) onNow else null, contentPadding = PaddingValues(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (backup.running) LoadingIndicator(Modifier.size(24.dp)) else Icon(
                if (!backup.on) Icons.Filled.CloudOff else if (backup.fine) Icons.Filled.CloudDone else Icons.Filled.CloudSync,
                contentDescription = null, Modifier.size(24.dp),
                if (backup.on && backup.fine) riskColors.low else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_cloud_backup), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (backup.on) backup.message ?: tr("Records are copied when you are online.") else tr("Off. Records stay on this phone only."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = backup.on, onCheckedChange = onChange)
        }
    }
}

@Composable
fun ChildListScreen(
    children: List<ChildProfile>,
    onOpen: (ChildProfile) -> Unit,
    onAdd: () -> Unit,
    onEdit: (ChildProfile) -> Unit = {},
    onDelete: (ChildProfile) -> Unit = {},
) {
    val accents = accentColors
    val haptics = rememberAppHaptics()
    // Held rather than acted on immediately: deleting a child destroys every assessment ever
    // recorded for them, and there is no undo.
    var pendingDelete by remember { mutableStateOf<ChildProfile?>(null) }

    pendingDelete?.let { child ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(tr("Delete {0}?", child.name)) },
            text = {
                Text(
                    tr("This removes the child and every assessment recorded for them. It cannot be undone."),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    haptics.reject()
                    onDelete(child)
                    pendingDelete = null
                }) {
                    Text(tr("Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(tr("Keep")) }
            },
        )
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(children, key = { it.id }) { child ->
                PoshanCard(onClick = { onOpen(child) }, contentPadding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ChildAvatarImage(
                            childId = child.id,
                            name = child.name,
                            sex = child.sex.name,
                            ageMonths = AgeCalculator.assessmentMonths(child),
                            size = 48,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(child.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${AgeCalculator.real(child)} · ${when (child.sex) { Sex.FEMALE -> tr("Girl"); Sex.MALE -> tr("Boy"); Sex.OTHER -> tr("Child") }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // Two children of the same name can only be told apart by it.
                            if (children.count { it.name == child.name } > 1) {
                                Text("ID ${child.id.take(8)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { haptics.click(); onEdit(child) }) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = tr("Edit {0}", child.name),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { haptics.click(); pendingDelete = child }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = tr("Delete {0}", child.name),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.padding(20.dp)) {
            PoshanPrimaryButton(stringResource(R.string.add_child), onClick = onAdd, icon = Icons.Filled.Add)
        }
    }
}

/**
 * Asks for a birth date, offering only ones a child in this programme can have. A date in the
 * future gave a negative age, which every calculation after it then used.
 */
@Composable
internal fun BirthDatePicker(chosen: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val today = remember { LocalDate.now() }
    fun LocalDate.utc() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = chosen?.utc(),
        initialDisplayedMonthMillis = (chosen ?: today).utc(),
        yearRange = today.year - 6..today.year,
        // The calendar needs a tall screen; on a phone lying on its side the date is typed.
        initialDisplayMode = if (LocalConfiguration.current.screenHeightDp < 560) DisplayMode.Input else DisplayMode.Picker,
        selectableDates = remember {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in today.minusYears(6).utc()..today.utc()
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
            ) { Text(tr("Choose")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    ) { DatePicker(state) }
}


/**
 * The child switcher for the Home app bar: the active child's initial, or a plain icon
 * when none is chosen yet. Switching child is a context change rather than a destination,
 * so it lives here instead of taking a third of the bottom bar.
 */
@Composable
fun ChildSwitcherAction(
    child: ChildProfile?,
    childCount: Int,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    IconButton(onClick = { haptics.tick(); onClick() }) {
        if (child != null) {
            Box(
                Modifier.size(36.dp).background(accentColors.mint, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    child.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            Icon(
                Icons.Filled.ChildCare,
                contentDescription = if (childCount > 0) tr("Choose a child") else tr("Add a child"),
            )
        }
    }
}

/**
 * App-bar entry to the calculations page.
 *
 * Kept visible rather than buried in a settings menu: a health worker asked "where did that
 * number come from?" should be one tap from the answer.
 */
/**
 * Opens the signed-in person's own details.
 *
 * In the top bar rather than buried in a menu: it is also where the doctor's number is set,
 * which is the thing a parent goes looking for when they want to send a report.
 */
@Composable
fun ProfileAction(onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    IconButton(onClick = { haptics.tick(); onClick() }) {
        Icon(
            Icons.Filled.AccountCircle,
            contentDescription = tr("Your profile"),
        )
    }
}

@Composable
fun AboutAction(onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    androidx.compose.material3.IconButton(onClick = { haptics.tick(); onClick() }) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = tr("How the app calculates"),
        )
    }
}
