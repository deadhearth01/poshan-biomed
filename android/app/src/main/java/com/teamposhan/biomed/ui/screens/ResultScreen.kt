@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.CategoryResult
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.CompositeRisk
import com.teamposhan.biomed.data.model.DevelopmentalQuotient
import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.GrowthZ
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.VitaminDResult
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.report.AnswerTranscript
import com.teamposhan.biomed.domain.report.PdfReportWriter
import com.teamposhan.biomed.domain.report.Report
import com.teamposhan.biomed.domain.report.ReportBuilder
import com.teamposhan.biomed.domain.report.save
import com.teamposhan.biomed.growth.growthPages
import com.teamposhan.biomed.locale.inLanguage
import com.teamposhan.biomed.text.Words
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.DomainChip
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanOutlinedButton
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.RiskChip
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.StatTile
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.riskColors
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------
// Result
// ---------------------------------------------------------------------------

@Composable
fun ResultScreen(
    child: ChildProfile?,
    composite: CompositeRisk?,
    dq: DevelopmentalQuotient?,
    categories: List<CategoryResult>,
    attention: AttentionResult?,
    vitaminD: VitaminDResult?,
    growthZ: GrowthZ?,
    onReport: () -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text(stringResource(R.string.composite_risk_score), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            PoshanCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            bandLabel(composite?.band ?: RiskBand.ON_TRACK),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            child?.let { "${it.name} · ${AgeCalculator.format(AgeCalculator.assessmentMonths(it))}" } ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    RiskChip(composite?.band ?: RiskBand.ON_TRACK)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(stringResource(R.string.calculate_dq), "${dq?.dq?.toInt() ?: 0}%", Modifier.weight(1f))
                StatTile("Overall risk", "${((composite?.overall ?: 0f) * 100).toInt()}%", Modifier.weight(1f), accent = riskColors.monitor)
            }

            Spacer(Modifier.height(20.dp))
            SectionLabel("Domains")
            categories.forEach { c ->
                PoshanCard(modifier = Modifier.padding(bottom = 10.dp), contentPadding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(categoryName(c.category), style = MaterialTheme.typography.titleMedium)
                            if (c.redFlags.isNotEmpty()) {
                                Text("Red flags: " + c.redFlags.joinToString(), style = MaterialTheme.typography.bodySmall, color = riskColors.priority)
                            }
                            // Milestones the child is already late for carry the most weight,
                            // so they are named rather than folded into a count.
                            if (c.missedEarlier.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Delayed since ${c.earliestMissBand ?: "an earlier band"} · ${c.missedEarlier.size} earlier milestone(s) not yet reached",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = riskColors.review,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                c.missedEarlier.take(4).forEach { missed ->
                                    Text(
                                        "• $missed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (c.missedEarlier.size > 4) {
                                    Text(
                                        "and ${c.missedEarlier.size - 4} more",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        DomainChip(c.status)
                    }
                }
            }

            attention?.takeIf { !it.inconclusive }?.let {
                PoshanCard(modifier = Modifier.padding(bottom = 10.dp), contentPadding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.attention_module), style = MaterialTheme.typography.titleMedium)
                            Text("Engagement ${(it.engagementIndex * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        RiskChip(it.band)
                    }
                }
            }

            vitaminD?.let {
                PoshanCard(modifier = Modifier.padding(bottom = 10.dp), contentPadding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.vitamin_d_module), style = MaterialTheme.typography.titleMedium)
                            Text("Risk score ${it.score}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        RiskChip(it.band)
                    }
                }
            }

            growthZ?.worst?.let {
                PoshanCard(modifier = Modifier.padding(bottom = 10.dp), contentPadding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.growth), style = MaterialTheme.typography.titleMedium)
                            Text("Worst z-score ${"%.1f".format(it)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DomainChip(
                            when {
                                it <= -2f -> DomainStatus.DELAYED
                                it < -1.5f -> DomainStatus.CONCERN
                                else -> DomainStatus.ON_TRACK
                            }
                        )
                    }
                }
            }

            composite?.takeIf { it.referrals.isNotEmpty() }?.let { comp ->
                Spacer(Modifier.height(10.dp))
                SectionLabel(stringResource(R.string.doctor_review_recommended))
                PoshanCard {
                    comp.referrals.forEach { r ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text("•  ", color = MaterialTheme.colorScheme.primary)
                            Text(r, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            composite?.takeIf { it.reasons.isNotEmpty() }?.let { comp ->
                Spacer(Modifier.height(12.dp))
                PoshanCard(container = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text("Why this score", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    comp.reasons.forEach {
                        Text("•  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            InfoBanner(stringResource(R.string.screening_not_diagnosis))
        }
        Box(Modifier.padding(20.dp)) {
            Column {
                PoshanOutlinedButton(stringResource(R.string.report_generation), onClick = onReport, icon = Icons.Filled.Share)
                Gap(10)
                PoshanPrimaryButton(stringResource(R.string.done), onClick = onDone, icon = Icons.Filled.Check)
            }
        }
    }
}

@Composable
private fun bandLabel(band: RiskBand): String = when (band) {
    RiskBand.ON_TRACK -> stringResource(R.string.no_concern)
    RiskBand.MONITOR -> stringResource(R.string.needs_review)
    RiskBand.REVIEW -> stringResource(R.string.doctor_review_recommended)
    RiskBand.PRIORITY -> stringResource(R.string.priority_review)
}

// ---------------------------------------------------------------------------
// The parts of a report, and sending it
// ---------------------------------------------------------------------------

/** One part of the report. The first is open; the others open when asked. */
@Composable
internal fun ReportSection(section: Report.Section, open: Boolean = false) {
    var shown by rememberSaveable(section.title) { mutableStateOf(open) }
    PoshanCard(onClick = { shown = !shown }, contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(section.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(if (shown) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(shown) {
            Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { section.lines.forEach { ReportLine(it) } }
        }
    }
}

@Composable
private fun ReportLine(line: Report.Line) {
    val worry = riskColors.priority
    when (line) {
        is Report.Row -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Text(line.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                line.value, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End,
                color = if (line.worry) worry else MaterialTheme.colorScheme.onSurface,
            )
        }
        is Report.Point -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                if (line.worry) Icons.Filled.PriorityHigh else Icons.Filled.Remove, contentDescription = null,
                Modifier.padding(top = 2.dp).size(18.dp), if (line.worry) worry else MaterialTheme.colorScheme.outline,
            )
            Text(line.text, style = MaterialTheme.typography.bodyLarge)
        }
        is Report.Say -> Text(line.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // On a phone six columns do not fit side by side, so each row is a small block.
        is Report.Table -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            line.rows.forEachIndexed { n, row ->
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.first(), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        if (n in line.worry) Icon(Icons.Filled.PriorityHigh, contentDescription = null, Modifier.size(18.dp), worry)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.drop(1).forEachIndexed { i, value -> if (value != "-") Text("${line.columns[i + 1]} $value", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
        is Report.Heading -> Text(line.text, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
}

/** Every way of sending the report, behind one button. Nothing is ever sent without the person pressing send. */
@Composable
internal fun SendMenu(child: ChildProfile, session: AssessmentSession?, history: List<AssessmentSession>, doctorName: String, doctorPhone: String, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    var open by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    BackHandler(open) { open = false }

    /** Words are put together here, on the main thread; only the drawing and writing is moved off it. */
    fun file(type: String, mime: String, english: Boolean) {
        open = false
        busy = true
        val (report, answers, charts) = inLanguage(english) {
            Triple(ReportBuilder.report(child, session, history), session?.let { AnswerTranscript.all(child, it) }.orEmpty(), if (type == "pdf") growthPages(child, (history + listOfNotNull(session)).distinctBy { it.id }) else emptyList())
        }
        scope.launch {
            val made = withContext(Dispatchers.Default) {
                runCatching {
                    if (type == "pdf") PdfReportWriter.write(context, child.name, report, answers, charts)
                    else save(context, child.name, type) { it.write(report.asMarkdown(answers).toByteArray()) }
                }
            }
            busy = false
            made.onSuccess { share(context, it, mime, child.name) }.onFailure { Toast.makeText(context, tr("The file could not be made. Is the phone full?"), Toast.LENGTH_LONG).show() }
        }
    }

    FloatingActionButtonMenu(
        expanded = open,
        modifier = modifier.padding(end = 4.dp, bottom = 4.dp),
        button = {
            ToggleFloatingActionButton(checked = open, onCheckedChange = { haptics.click(); open = it && !busy }) {
                if (busy) LoadingIndicator(Modifier.size(32.dp))
                else Icon(if (open) Icons.Filled.Close else Icons.Filled.Share, contentDescription = tr("Send the report"), Modifier.animateIcon({ checkedProgress }))
            }
        },
    ) {
        FloatingActionButtonMenuItem(onClick = { file("pdf", "application/pdf", english = false) }, text = { Text(tr("PDF")) }, icon = { Icon(Icons.Filled.PictureAsPdf, contentDescription = null) })
        if (Words.language != "en") {
            FloatingActionButtonMenuItem(onClick = { file("pdf", "application/pdf", english = true) }, text = { Text(tr("PDF in English, for a doctor")) }, icon = { Icon(Icons.Filled.PictureAsPdf, contentDescription = null) })
        }
        FloatingActionButtonMenuItem(
            onClick = {
                open = false
                shareText(context, ReportBuilder.build(child, session, history))
            },
            text = { Text(tr("Message")) }, icon = { Icon(Icons.AutoMirrored.Filled.Message, contentDescription = null) },
        )
        if (doctorPhone.isNotBlank()) {
            FloatingActionButtonMenuItem(
                onClick = {
                    open = false
                    // Opens the messaging app with the number and a short text filled in, and
                    // stops there. A whole report would be dozens of paid messages.
                    val text = ReportBuilder.message(child, session)
                    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${doctorPhone.trim()}")).putExtra("sms_body", text)) }
                },
                text = { Text(tr("Short message to {0}", doctorName.ifBlank { tr("the doctor") })) }, icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null) },
            )
        }
        FloatingActionButtonMenuItem(onClick = { file("md", "text/markdown", english = false) }, text = { Text(tr("Table file for a computer")) }, icon = { Icon(Icons.Filled.Description, contentDescription = null) })
    }
}

internal fun share(context: Context, file: File, mime: String, name: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, tr("Child screening report") + ": $name")
        // Without this the receiving app gets an address it has no permission to open.
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, tr("Send the report")))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, tr("Child screening report"))
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, tr("Send the report")))
}
