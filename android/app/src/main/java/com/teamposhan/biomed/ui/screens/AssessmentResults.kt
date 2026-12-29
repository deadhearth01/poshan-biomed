package com.teamposhan.biomed.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.CategoryResult
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.DevelopmentalQuotient
import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.GrowthZ
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.attention.GazeSummary
import com.teamposhan.biomed.domain.progress.ModuleProgress
import com.teamposhan.biomed.domain.report.stored
import com.teamposhan.biomed.domain.risk.ProphylaxisStatus
import com.teamposhan.biomed.domain.skin.SkinType
import com.teamposhan.biomed.domain.skin.SunExposureFactor
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.text.epochDayOf
import com.teamposhan.biomed.text.today
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Actions
import com.teamposhan.biomed.ui.components.DomainChip
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.MicroArt
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanOutlinedButton
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.ResultHero
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.pageScroll
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.screens.gaze.GazeFindings
import com.teamposhan.biomed.ui.theme.riskColors
import kotlin.math.roundToInt

/**
 * What a caregiver sees when a visit is finished.
 *
 * Rewritten around one decision: **the front of this screen carries no raw numbers.** The
 * previous version led with a composite percentage, a DQ percentage and a z-score, which is
 * the wrong information for the person reading it — a parent cannot act on "engagement 43%"
 * and will read any percentage as a mark out of a hundred for their child.
 *
 * So each module gets one plain sentence and a status colour, and every number that produced
 * it lives one tap away in a drawer. Nothing is hidden: the drawers hold more detail than the
 * old screen ever showed, including the arithmetic. It is just not the first thing a worried
 * parent meets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssessmentResultsScreen(
    child: ChildProfile?,
    session: AssessmentSession?,
    liveDq: DevelopmentalQuotient?,
    liveCategories: List<CategoryResult>,
    onReport: () -> Unit,
    onDone: () -> Unit,
) {
    val dq = session?.dq ?: liveDq
    val categories = session?.categoryResults?.takeIf { it.isNotEmpty() } ?: liveCategories
    val composite = session?.composite
    val attention = session?.attention
    val growthZ = session?.growthZ
    val skinIta = session?.skinItaDegrees
    val prophylaxis = runCatching {
        ProphylaxisStatus.valueOf(session?.prophylaxisStatus ?: "NOT_ASKED")
    }.getOrDefault(ProphylaxisStatus.NOT_ASKED)

    var openSheet by remember { mutableStateOf<ResultSheet?>(null) }

    // The result announces itself with a weight matched to what it says. On-track is a light
    // settling; a referral is firmer. The page is often opened by someone anxious about what
    // it will say, and the hand reads it before the eye does.
    val haptics = rememberAppHaptics()
    val band = composite?.band ?: RiskBand.ON_TRACK
    LaunchedEffect(band) {
        haptics.severity(
            when (band) {
                RiskBand.ON_TRACK -> 0
                RiskBand.MONITOR -> 1
                RiskBand.REVIEW -> 2
                RiskBand.PRIORITY -> 3
            }
        )
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll()) {
            HeroVerdict(child, session)

            Gap(22)
            SectionLabel(tr("The three checks"))
            Gap(8)

            ModuleResultCard(
                artKey = "micro_module_milestones",
                name = tr("Growth and everyday skills"),
                verdict = milestoneSentence(dq, categories, growthZ),
                status = worstOf(categories),
                onOpen = { openSheet = ResultSheet.MILESTONES },
            )
            Gap(10)
            ModuleResultCard(
                artKey = "micro_module_attention",
                name = tr("Looking and attention"),
                verdict = attentionSentence(attention),
                status = attentionStatus(attention),
                onOpen = { openSheet = ResultSheet.ATTENTION },
            )
            Gap(10)
            ModuleResultCard(
                artKey = "micro_module_vitamind",
                name = tr("Sunlight and vitamin D"),
                verdict = vitaminDSentence(skinIta, prophylaxis, session),
                status = vitaminDStatus(session),
                onOpen = { openSheet = ResultSheet.VITAMIN_D },
            )

            composite?.takeIf { it.referrals.isNotEmpty() }?.let { comp ->
                Gap(22)
                SectionLabel(tr("Worth showing a doctor"))
                Gap(8)
                PoshanCard(
                    container = riskColors.reviewSoft,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    comp.referrals.forEach { r ->
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                            Text("•  ", color = MaterialTheme.colorScheme.primary)
                            Text(tr(r), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Gap(8)
                    Text(
                        tr("Take this to the Anganwadi centre or health centre. The checks needed there are free."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Gap(20)
            InfoBanner(
                tr("This is a check, not a diagnosis. It cannot name a condition. What it can do is tell you when it is worth having someone look more closely."),
            )
            Gap(16)
        }

        Actions {
            PoshanOutlinedButton(tr("Share the report"), onClick = onReport, icon = Icons.Filled.Share)
            PoshanPrimaryButton(tr("Done"), onClick = onDone, icon = Icons.Filled.Check)
        }
    }

    openSheet?.let { which ->
        ModalBottomSheet(
            onDismissRequest = { openSheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                when (which) {
                    ResultSheet.MILESTONES -> MilestoneDetail(dq, categories, growthZ, child)
                    ResultSheet.ATTENTION -> AttentionDetail(attention)
                    ResultSheet.VITAMIN_D -> VitaminDDetail(skinIta, prophylaxis, session)
                }
                Gap(40)
            }
        }
    }
}

internal enum class ResultSheet { MILESTONES, ATTENTION, VITAMIN_D }

// =========================================================================
// Front of the screen
// =========================================================================

/**
 * The one thing the reader should take away, said once and said plainly.
 *
 * No percentage. A band is a decision about what to do next, and that is what is written
 * here; the numbers behind it are in the drawers. Good news is only given for what was checked:
 * an empty visit used to open with "everything looks on track".
 */
@Composable
private fun HeroVerdict(child: ChildProfile?, session: AssessmentSession?) {
    val c = riskColors
    val age = session?.ageMonthsAtAssessment ?: 0f
    val done = ModuleProgress.Module.entries.count { ModuleProgress.of(session, age, it).complete }
    val started = ModuleProgress.Module.entries.any { ModuleProgress.of(session, age, it).started } || session?.growthZ != null
    val note = child?.let { "${it.name} · ${AgeCalculator.real(it, session?.let { visit -> epochDayOf(visit.startedAt) } ?: today())}" }
    when (session?.composite?.band) {
        RiskBand.PRIORITY -> ResultHero(
            Icons.Filled.PriorityHigh, c.priority, tr("Please see a health worker soon"),
            tr("Some of today's answers should be checked by someone who can examine your child properly."), note = note,
        )
        RiskBand.REVIEW -> ResultHero(
            Icons.Filled.Search, c.review, tr("Worth a closer look"),
            tr("Some answers are worth showing to a health worker. This does not mean something is wrong."), note = note,
        )
        RiskBand.MONITOR -> ResultHero(
            Icons.Filled.Visibility, c.monitor, tr("A few things to keep an eye on"),
            tr("Nothing urgent. Keep doing what you are doing and check again at the next visit."), note = note,
        )
        else -> when {
            !started -> ResultHero(
                Icons.AutoMirrored.Filled.HelpOutline, MaterialTheme.colorScheme.outline, tr("Nothing has been checked yet"),
                tr("Start with the first part on the home page. You can stop at any time and carry on later."), note = note,
            )
            done < ModuleProgress.Module.entries.size -> ResultHero(
                Icons.Filled.Check, c.low, tr("Nothing stands out so far"),
                tr("{0} of {1} parts are finished. Finish the others for the whole picture.", done, ModuleProgress.Module.entries.size), note = note,
            )
            else -> ResultHero(
                Icons.Filled.Check, c.low, tr("Everything looks on track"),
                tr("Nothing here needs acting on today. Come back for the next check when the app reminds you."), note = note,
            )
        }
    }
}

/** One module, one sentence, one colour, and a way to the numbers. */
@Composable
private fun ModuleResultCard(
    artKey: String,
    name: String,
    verdict: String,
    status: DomainStatus,
    onOpen: () -> Unit,
) {
    PoshanCard(onClick = onOpen, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MicroArt(artKey, 56)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(verdict, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Gap(12)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            DomainChip(status)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("See the numbers"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// =========================================================================
// The drawers
// =========================================================================

@Composable
private fun MilestoneDetail(
    dq: DevelopmentalQuotient?,
    categories: List<CategoryResult>,
    growthZ: GrowthZ?,
    child: ChildProfile?,
) {
    Text(
        tr("Growth and everyday skills"),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Gap(14)

    if (dq != null && dq.referenceAgeMonths > 0f) {
        BigNumber(
            value = "${dq.dq.roundToInt()}",
            caption = tr("out of 100"),
            meaning = dqMeaning(dq.dq),
            tint = when {
                dq.dq >= 85f -> riskColors.low
                dq.dq >= 70f -> riskColors.monitor
                else -> riskColors.review
            },
        )
        Gap(8)
        Text(
            tr("This compares the skills your child shows now with what is usual at {0}. A child doing the skills usual for their age lands around 100.", AgeCalculator.format(dq.referenceAgeMonths)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Gap(18)
    }

    if (categories.any { it.status != DomainStatus.NOT_ASSESSED }) {
        SectionLabel(tr("Each kind of skill"))
        Gap(8)
        categories.forEach { c ->
            PoshanCard(
                modifier = Modifier.padding(bottom = 8.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(categoryName(c.category), style = MaterialTheme.typography.titleSmall)
                        Text(
                            tr("{0} of {1} answered", c.answered, c.total),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DomainChip(c.status)
                }
                if (c.missedEarlier.isNotEmpty()) {
                    Gap(8)
                    Text(
                        tr("Things most children can do by now:"),
                        style = MaterialTheme.typography.labelMedium,
                        color = riskColors.review,
                    )
                    c.missedEarlier.take(4).forEach {
                        Text(
                            "• " + tr(it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (c.missedEarlier.size > 4) {
                        Text(
                            tr("and {0} more", c.missedEarlier.size - 4),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Gap(10)
    }

    growthZ?.let { z ->
        SectionLabel(tr("Growth"))
        Gap(8)
        ZRow(tr("Weight for age"), z.weightForAge)
        ZRow(tr("Height for age"), z.heightForAge)
        ZRow(tr("Weight for height"), z.bmiForAge)
        ZRow(tr("Arm circumference"), z.muacForAge)
        Gap(6)
        Text(
            tr("Zero means exactly average for children of this age. Between −2 and +2 is the normal range that most healthy children sit in."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Gap(16)
    }

    SectionLabel(tr("How this was worked out"))
    Gap(8)
    CalcCard(
        title = tr("Scoring each answer"),
        formula = tr("Yes = 1    Sometimes = 0.5    Not yet = 0    Not sure = left out"),
        explanation = tr("\"Not sure\" says nothing about the child, so it is no part of the points. It is listed on its own, for the doctor to check."),
    )
    CalcCard(
        title = tr("The number out of 100"),
        formula = tr("score = (skill age ÷ real age) × 100"),
        explanation = tr("Skill age is built up band by band: for each age band, the share of credit earned is multiplied by how many months that band covers, and those are added together."),
    )
    CalcCard(
        title = tr("When a skill counts as late"),
        formula = tr("any red flag → late\nanything missed from an earlier age → late\nhalf or more of this age group missed → late\notherwise → some concern, or on track"),
        explanation = tr("A skill missed from an age the child has already passed outranks everything else. They are not approaching it — they are already past due for it."),
    )
    CalcCard(
        title = tr("Growth numbers"),
        formula = tr("z = ((measurement ÷ M)^L − 1) ÷ (L × S)"),
        explanation = tr("L, M and S are published values for every age and sex. The result says how far this child sits from the middle of healthy children of the same age, counted in standard steps."),
        source = tr("WHO Child Growth Standards, 2006."),
    )
}

@Composable
private fun ColumnScope.AttentionDetail(a: AttentionResult?) {
    Text(
        stringResource(R.string.gaze_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Gap(14)
    if (a == null) {
        Text(stringResource(R.string.gaze_not_done), style = MaterialTheme.typography.bodyLarge)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { GazeFindings(a, before = null) }
}

@Composable
private fun VitaminDDetail(
    skinIta: Double?,
    prophylaxis: ProphylaxisStatus,
    session: AssessmentSession?,
) {
    Text(
        tr("Sunlight and vitamin D"),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Gap(14)

    val ita = skinIta?.takeIf { !it.isNaN() }
    val type = SkinType.fromIta(ita)
    if (ita != null && type != null) {
        BigNumber(
            value = "${SunExposureFactor.suggestedMinutes(ita)}",
            caption = tr("minutes of midday sun"),
            meaning = tr("Skin type {0} — {1}", type.roman, tr(type.itaLabel)),
            tint = riskColors.low,
        )
        Gap(8)
        Text(
            SunExposureFactor.caregiverMessage(ita),
            style = MaterialTheme.typography.bodyMedium,
        )
        Gap(18)
    }

    if (prophylaxis != ProphylaxisStatus.NOT_ASKED) {
        SectionLabel(tr("The daily drops"))
        Gap(8)
        MetricRow(tr("Right now"), tr(prophylaxis.label))
        Gap(16)
    }

    session?.vitaminD?.factors?.takeIf { it.isNotEmpty() }?.let { notes ->
        SectionLabel(tr("Noted today"))
        Gap(8)
        notes.forEach {
            PoshanCard(
                modifier = Modifier.padding(bottom = 8.dp),
                contentPadding = PaddingValues(14.dp),
            ) { Text(stored(it), style = MaterialTheme.typography.bodyLarge) }
        }
        Gap(10)
    }

    if (ita != null) {
        // Passing a null measurement shows the formula and the limits without the
        // per-pixel stages, which belong to the moment of capture and are not stored.
        SkinCalculationSection(ita = ita, measurement = null)
    } else {
        SectionLabel(tr("How this works"))
        Gap(8)
        CalcCard(
            title = tr("No skin reading taken"),
            formula = tr("skin tone not measured this visit"),
            explanation = tr("Without it the app cannot suggest how long this child should be in the sun. Everything else in this module still applies: the daily drops are for every baby under one year, whatever their skin tone."),
        )
    }
}

// =========================================================================
// Small parts
// =========================================================================

/** One number, large, with what it means written underneath in words. */
@Composable
private fun BigNumber(value: String, caption: String, meaning: String, tint: Color) {
    val scale by animateFloatAsState(1f, tween(400), label = "big-number")
    PoshanCard(container = tint.copy(alpha = 0.12f), contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                caption,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp * scale),
            )
        }
        Gap(4)
        Text(meaning, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

/** A z-score as a small bar with the normal range marked, plus the number. */
@Composable
private fun ZRow(label: String, z: Float?) {
    if (z == null) return
    val tint = when {
        z <= -3f || z >= 3f -> riskColors.priority
        z <= -2f || z >= 2f -> riskColors.review
        z <= -1.5f -> riskColors.monitor
        else -> riskColors.low
    }
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                "%+.1f".format(z),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
        }
        Gap(4)
        // A plain scale from -4 to +4 with the healthy band shaded and a marker on it, so
        // the position is readable without understanding what a z-score is.
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .then(Modifier),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            val fraction = ((z + 4f) / 8f).coerceIn(0.02f, 0.98f)
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(10.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(tint))
            }
        }
    }
}

// =========================================================================
// Turning results into sentences
// =========================================================================

private fun worstOf(categories: List<CategoryResult>): DomainStatus = when {
    categories.isEmpty() -> DomainStatus.NOT_ASSESSED
    categories.any { it.status == DomainStatus.DELAYED } -> DomainStatus.DELAYED
    categories.any { it.status == DomainStatus.CONCERN } -> DomainStatus.CONCERN
    categories.any { it.status != DomainStatus.NOT_ASSESSED } -> DomainStatus.ON_TRACK
    else -> DomainStatus.NOT_ASSESSED
}

private fun milestoneSentence(
    dq: DevelopmentalQuotient?,
    categories: List<CategoryResult>,
    growthZ: GrowthZ?,
): String {
    if (categories.none { it.status != DomainStatus.NOT_ASSESSED }) return tr("Not done yet")
    val late = categories.filter { it.status == DomainStatus.DELAYED }
    val growthLow = (growthZ?.worst ?: 0f) <= -2f
    return when {
        late.isNotEmpty() && growthLow ->
            tr("Some skills and growth are worth checking")
        late.size == 1 -> tr("{0} is worth checking", categoryPlain(late.first()))
        late.size > 1 -> tr("A few kinds of skill are worth checking")
        growthLow -> tr("Skills look fine; growth is worth checking")
        categories.any { it.status == DomainStatus.CONCERN } ->
            tr("Mostly on track, a few to watch")
        else -> tr("Doing the things usual for this age")
    }
}

private fun categoryPlain(c: CategoryResult): String = when (c.category.name) {
    "GROSS_MOTOR" -> tr("Moving about")
    "FINE_MOTOR" -> tr("Using the hands")
    "COMMUNICATION" -> tr("Talking and understanding")
    "SOCIAL_EMOTIONAL" -> tr("Playing with people")
    "NUTRITION" -> tr("Eating")
    else -> tr("One kind of skill")
}

@Composable
private fun attentionSentence(a: AttentionResult?): String = stringResource(
    when {
        a == null -> R.string.gaze_not_done
        !a.calibrated -> R.string.gaze_old
        a.advancedView -> R.string.gaze_out_advanced
        else -> when (GazeSummary.outcome(a)) {
            Reading.Outcome.NOTHING_NOTED -> R.string.gaze_out_nothing
            Reading.Outcome.WATCH -> R.string.gaze_out_watch
            Reading.Outcome.ASK -> R.string.gaze_out_ask
            Reading.Outcome.NOT_ENOUGH -> R.string.gaze_out_little
            Reading.Outcome.RECORD_ONLY -> R.string.gaze_out_record
        }
    },
)

private fun attentionStatus(a: AttentionResult?): DomainStatus = when {
    a == null || !a.calibrated || a.inconclusive -> DomainStatus.NOT_ASSESSED
    a.band == RiskBand.ON_TRACK -> DomainStatus.ON_TRACK
    a.band == RiskBand.MONITOR -> DomainStatus.CONCERN
    else -> DomainStatus.DELAYED
}

private fun vitaminDSentence(
    ita: Double?,
    prophylaxis: ProphylaxisStatus,
    session: AssessmentSession?,
): String {
    val band = session?.vitaminD?.band
    val type = SkinType.fromIta(ita)
    val minutes = ita?.takeIf { !it.isNaN() }?.let { SunExposureFactor.suggestedMinutes(it) }
    return when {
        session?.vitaminD == null && ita == null -> tr("Not done yet")
        band == RiskBand.PRIORITY -> tr("Something should be looked at today")
        band == RiskBand.REVIEW -> tr("Higher risk of low vitamin D")
        prophylaxis == ProphylaxisStatus.NOT_GIVING -> tr("The daily drops have not been started")
        band == RiskBand.MONITOR -> tr("Some risk of low vitamin D")
        type != null && minutes != null ->
            tr("Skin type {0} · about {1} minutes of midday sun", type.roman, minutes)
        else -> tr("Daily drops and sunlight are on track")
    }
}

private fun vitaminDStatus(session: AssessmentSession?): DomainStatus =
    when (session?.vitaminD?.band) {
        null -> DomainStatus.NOT_ASSESSED
        RiskBand.ON_TRACK -> DomainStatus.ON_TRACK
        RiskBand.MONITOR -> DomainStatus.CONCERN
        else -> DomainStatus.DELAYED
    }

private fun dqMeaning(dq: Float): String = when {
    dq >= 85f -> tr("Doing the things usual for this age")
    dq >= 70f -> tr("A little behind — worth watching")
    else -> tr("Behind what is usual — worth a closer look")
}

@Composable
private fun bandColour(band: RiskBand): Color = when (band) {
    RiskBand.ON_TRACK -> riskColors.low
    RiskBand.MONITOR -> riskColors.monitor
    RiskBand.REVIEW -> riskColors.review
    RiskBand.PRIORITY -> riskColors.priority
}
