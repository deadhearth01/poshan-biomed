@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AssessmentAnswer
import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.CategoryResult
import com.teamposhan.biomed.data.model.DevelopmentalQuotient
import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.GrowthZ
import com.teamposhan.biomed.data.model.NutritionData
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.growth.GrowthInterpretation
import com.teamposhan.biomed.domain.growth.MeasurementInput
import com.teamposhan.biomed.domain.growth.MuacTrigger
import com.teamposhan.biomed.domain.milestones.AgeBand
import com.teamposhan.biomed.domain.milestones.MilestoneQuestion
import com.teamposhan.biomed.domain.nutrition.NutritionResult
import com.teamposhan.biomed.domain.nutrition.NutritionStatus
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.ArtFrame
import com.teamposhan.biomed.ui.components.Asked
import com.teamposhan.biomed.ui.components.DomainChip
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.GuidedStepsScreen
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanProgress
import com.teamposhan.biomed.ui.components.PoshanTextField
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.components.QuestionPages
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.StatTile
import com.teamposhan.biomed.ui.components.WhyButton
import com.teamposhan.biomed.ui.components.WhyLibrary
import com.teamposhan.biomed.ui.components.pageScroll
import com.teamposhan.biomed.ui.theme.riskColors

@Composable
fun categoryName(category: AssessmentCategory): String = when (category) {
    AssessmentCategory.GROSS_MOTOR -> stringResource(R.string.cat_gross_motor)
    AssessmentCategory.FINE_MOTOR -> stringResource(R.string.cat_fine_motor)
    AssessmentCategory.COMMUNICATION -> stringResource(R.string.cat_communication)
    AssessmentCategory.SOCIAL_EMOTIONAL -> stringResource(R.string.cat_social_emotional)
    AssessmentCategory.NUTRITION -> stringResource(R.string.cat_nutrition)
}

@Composable
fun categoryDesc(category: AssessmentCategory): String = when (category) {
    AssessmentCategory.GROSS_MOTOR -> stringResource(R.string.cat_gross_motor_desc)
    AssessmentCategory.FINE_MOTOR -> stringResource(R.string.cat_fine_motor_desc)
    AssessmentCategory.COMMUNICATION -> stringResource(R.string.cat_communication_desc)
    AssessmentCategory.SOCIAL_EMOTIONAL -> stringResource(R.string.cat_social_emotional_desc)
    AssessmentCategory.NUTRITION -> stringResource(R.string.cat_nutrition_desc)
}

// ---------------------------------------------------------------------------

@Composable
fun AssessmentIntroScreen(onStart: () -> Unit) {
    // Same shape as modules 2 and 3: what this is, then how to do it, then start.
    var showGuide by rememberSaveable { mutableStateOf(false) }
    if (showGuide) {
        GuidedStepsScreen(
            title = tr("Before you start"),
            steps = GuideContent.module1,
            why = GuideContent.whyModule1,
            finishLabel = tr("Start"),
            onFinish = onStart,
            onExit = { showGuide = false },
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll()) {
            Text(stringResource(R.string.assessment_intro_body), style = MaterialTheme.typography.bodyLarge)
            Gap(12)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetaPill(tr("About 10 minutes"))
                MetaPill(tr("Works offline"))
            }
            Gap(20)
            SectionLabel(tr("What we check"))
            Gap(6)
            AssessmentCategory.entries.forEach { cat ->
                PoshanCard(contentPadding = PaddingValues(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryArt(cat, 72.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(categoryName(cat), style = MaterialTheme.typography.titleMedium)
                            Text(categoryDesc(cat), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Gap(10)
            }
            Gap(8)
            InfoBanner(stringResource(R.string.screening_not_diagnosis))
            Gap(8)
        }
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(10.dp)) {
            PoshanPrimaryButton(tr("Start"), icon = Icons.AutoMirrored.Filled.ArrowForward, onClick = onStart)
            PoshanTonalButton(tr("Show me how first"), onClick = { showGuide = true })
        }
    }
}

@Composable
private fun CategoryArt(category: AssessmentCategory, size: Dp) =
    ArtFrame(MilestoneArt.forCategory(category.name), Modifier.size(size).clip(MaterialTheme.shapes.large), size)

@Composable
private fun MetaPill(text: String) {
    Box(
        Modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/**
 * The parts of the first check.
 *
 * Feeding and measuring are listed on their own. They used to share one row that led to the
 * feeding questions and stayed "not assessed" after they were answered, while the page for
 * weight and height could only be found through the growth charts.
 */
@Composable
fun CategoryOverviewScreen(
    categories: List<CategoryResult>,
    session: AssessmentSession?,
    background: Map<String, ResponseType>,
    onOpenCategory: (AssessmentCategory) -> Unit,
    onFeeding: () -> Unit,
    onMeasure: () -> Unit,
    onReview: () -> Unit,
) {
    val feeding = session?.let { NutritionStatus.feeding(it, background) }
    val fed = feeding != null && feeding.practiceTotal > 0 && feeding.practiceAnswered >= feeding.practiceTotal
    val measured = session?.growthZ?.worst != null || session?.growth?.muacMm != null
    val done = categories.count { it.total > 0 && it.answered >= it.total } + listOf(fed, measured).count { it }
    val total = categories.size + 2
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll(), Arrangement.spacedBy(10.dp)) {
            PoshanProgress(value = done.toFloat() / total, label = tr("{0} of {1} done", done, total), showPercent = false)
            Gap(4)
            categories.forEach { result ->
                PartRow(
                    result.category, categoryName(result.category), tr("{0} of {1} answered", result.answered, result.total),
                    result.status.takeIf { result.answered > 0 },
                ) { onOpenCategory(result.category) }
            }
            PartRow(
                AssessmentCategory.NUTRITION, tr("Feeding"),
                if (feeding == null) tr("What the child eats and drinks") else tr("{0} of {1} answered", feeding.practiceAnswered, feeding.practiceTotal),
                feeding?.level?.status, onFeeding,
            )
            PartRow(
                null, tr("Weight and height"),
                session?.growth?.let { g -> listOfNotNull(g.weightKg?.let { "$it kg" }, g.heightCm?.let { "$it cm" }, g.muacMm?.let { "${it.toInt()} mm" }).joinToString(" · ") }?.takeIf { it.isNotEmpty() }
                    ?: tr("Not measured yet"),
                if (measured) GrowthInterpretation.findings(session?.growthZ, session?.growth?.muacMm, session?.ageMonthsAtAssessment ?: 0f).firstOrNull()?.severity else null,
                onMeasure,
            )
            Gap(4)
        }
        Box(Modifier.padding(20.dp)) {
            PoshanPrimaryButton(stringResource(R.string.assessment_review), onClick = onReview, icon = Icons.Filled.Check)
        }
    }
}

private val NutritionResult.Level.status: DomainStatus?
    get() = when (this) {
        NutritionResult.Level.ADEQUATE -> DomainStatus.ON_TRACK
        NutritionResult.Level.SOME_GAPS -> DomainStatus.CONCERN
        NutritionResult.Level.NEEDS_SUPPORT -> DomainStatus.DELAYED
        NutritionResult.Level.NOT_ASSESSED -> null
    }

@Composable
private fun PartRow(category: AssessmentCategory?, name: String, detail: String, status: DomainStatus?, onClick: () -> Unit) {
    PoshanCard(onClick = onClick, contentPadding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (category != null) CategoryArt(category, 60.dp)
            else ArtFrame(R.drawable.icon3d_weighing_scale, Modifier.size(60.dp).clip(MaterialTheme.shapes.large), 60.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (status != null) DomainChip(status)
            else Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
fun CategoryIntroScreen(category: AssessmentCategory, questionCount: Int, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll()) {
            Text(categoryDesc(category), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Gap(12)
            ArtFrame(MilestoneArt.forCategory(category.name), Modifier.fillMaxWidth().aspectRatio(1.5f).clip(MaterialTheme.shapes.extraLarge))
            Gap(14)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(tr("Questions"), "$questionCount", Modifier.weight(1f))
                StatTile(tr("Minutes"), "${questionCount / 4 + 1}", Modifier.weight(1f))
            }
            Gap(16)
            InfoBanner(tr("Try each thing with your child if you can. Bad day? Choose \"Not sure\" and ask again another time."))
            Gap(8)
        }
        Box(Modifier.padding(20.dp)) {
            PoshanPrimaryButton(stringResource(R.string.start_category), onClick = onStart)
        }
    }
}

@Composable
fun QuestionScreen(
    questions: List<MilestoneQuestion>,
    answersById: Map<String, AssessmentAnswer>,
    /** The child's own age band; anything younger than this is a catch-up question. */
    currentBand: AgeBand?,
    only: String?,
    onAnswer: (MilestoneQuestion, ResponseType) -> Unit,
    onFinish: () -> Unit,
) {
    val asked = remember(questions, currentBand) {
        questions.map { q ->
            // Earlier ages are marked, so the caregiver understands why they are being asked
            // about younger skills.
            val catchUp = currentBand != null && q.band.minMonths < currentBand.minMonths
            Asked(
                id = q.id, text = tr(q.text), art = MilestoneArt.forQuestion(q.id) ?: MilestoneArt.forCategory(q.category.name),
                tag = if (catchUp) tr("From an earlier age: {0}", tr(q.band.label)) else tr(q.band.label), tagStandsOut = catchUp,
            )
        }
    }
    QuestionPages(
        questions = asked,
        answerTo = { answersById[it]?.response },
        onAnswer = { id, response -> questions.firstOrNull { it.id == id }?.let { onAnswer(it, response) } },
        onFinish = onFinish,
        only = only,
    ) { WhyButton(if (it.tagStandsOut) WhyLibrary.catchUpQuestions else WhyLibrary.notSureIsFlagged, label = if (it.tagStandsOut) tr("Why this age?") else tr("About these answers")) }
}

/** What was answered in one part. Tapping an answer corrects that one alone. */
@Composable
fun CategoryReviewScreen(
    questions: List<MilestoneQuestion>,
    answersById: Map<String, AssessmentAnswer>,
    onEdit: (MilestoneQuestion) -> Unit,
    onContinue: () -> Unit,
) {
    val answered = questions.count { answersById[it.id]?.response != null }
    // Counted as the scoring does, so this page and the result agree: "maybe" is a concern too.
    val concerns = questions.count { answersById[it.id]?.response?.isConcern == true }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), contentPadding = PaddingValues(top = 10.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            item {
                Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
                    StatTile(tr("Answered"), "$answered / ${questions.size}", Modifier.weight(1f))
                    StatTile(tr("Worth a look"), "$concerns", Modifier.weight(1f), accent = if (concerns > 0) riskColors.monitor else riskColors.low)
                }
                Text(tr("Tap an answer to change it."), Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            itemsIndexed(questions, key = { _, q -> q.id }) { i, q ->
                val r = answersById[q.id]?.response
                SegmentedListItem(
                    onClick = { onEdit(q) },
                    shapes = ListItemDefaults.segmentedShapes(i, questions.size),
                    supportingContent = {
                        Text(
                            responseLabel(r),
                            style = MaterialTheme.typography.labelLarge,
                            color = when (r) {
                                ResponseType.YES_OBSERVED -> riskColors.low
                                ResponseType.MAYBE -> riskColors.monitor
                                ResponseType.NOT_YET -> riskColors.priority
                                ResponseType.NOT_SURE -> riskColors.review
                                null -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                    trailingContent = { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.change_answer), Modifier.size(20.dp), MaterialTheme.colorScheme.outline) },
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) { Text(tr(q.text), style = MaterialTheme.typography.bodyLarge) }
            }
        }
        Box(Modifier.padding(20.dp)) {
            PoshanPrimaryButton(stringResource(R.string.continue_label), onClick = onContinue)
        }
    }
}

@Composable
private fun responseLabel(r: ResponseType?): String = when (r) {
    ResponseType.YES_OBSERVED -> stringResource(R.string.response_achieved)
    ResponseType.NOT_YET -> stringResource(R.string.response_not_achieved)
    ResponseType.NOT_SURE -> stringResource(R.string.response_not_sure)
    ResponseType.MAYBE -> stringResource(R.string.response_maybe)
    null -> stringResource(R.string.response_not_observed)
}

// ---------------------------------------------------------------------------
// Nutrition
// ---------------------------------------------------------------------------

/**
 * The arm field when it has not been prompted.
 *
 * Present but quiet. MUAC is an independent criterion for severe acute malnutrition, so a
 * worker who wants to record it must always be able to — the growth trigger changes whether
 * the app *asks*, never whether it *accepts*.
 */
@Composable
private fun MuacOptionalField(value: String, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(value.isNotBlank()) }
    if (!expanded) {
        TextButton(onClick = { expanded = true }) {
            Text(tr("Record the arm measurement anyway"))
        }
    } else {
        MeasurementGuideCard(MeasurementHowTo.muac)
        Spacer(Modifier.height(10.dp))
        PoshanTextField(
            value, onChange, tr("Arm circumference"),
            suffix = "mm",
            keyboardType = KeyboardType.Number,
            supportingText = tr("Optional. Under 115 mm is severe, 115-125 mm is moderate"),
        )
    }
}

@Composable
fun NutritionScreen(
    ageMonths: Float,
    sex: com.teamposhan.biomed.data.model.Sex,
    initial: NutritionData?,
    measurement: GrowthMeasurement?,
    onSave: (NutritionData, GrowthMeasurement) -> Unit,
) {
    var weight by rememberSaveable { mutableStateOf(measurement?.weightKg?.toString() ?: "") }
    var height by rememberSaveable { mutableStateOf(measurement?.heightCm?.toString() ?: "") }
    var muac by rememberSaveable { mutableStateOf(measurement?.muacMm?.toString() ?: "") }
    val weightKg = MeasurementInput.number(weight)
    val heightCm = MeasurementInput.number(height)
    val muacMm = MeasurementInput.muacMm(muac)
    val weightProblem = MeasurementInput.weightProblem(weightKg, ageMonths, sex)
    val heightProblem = MeasurementInput.heightProblem(heightCm, ageMonths, sex)
    val muacProblem = MeasurementInput.muacProblem(muacMm)
    var meals by remember { mutableStateOf(initial?.mealsPerDay?.toString() ?: "") }
    var feedingStatus by remember { mutableStateOf(initial?.feedingStatus ?: "Breastfeeding") }
    var difficulty by remember { mutableStateOf(initial?.feedingDifficulty ?: false) }
    var illness by remember { mutableStateOf(initial?.recentIllness ?: false) }
    var access by remember { mutableStateOf(initial?.foodAccessConcern ?: false) }
    val groups = remember { mutableStateOf(initial?.foodGroups?.toSet() ?: emptySet()) }

    val lengthLabel = com.teamposhan.biomed.domain.growth.GrowthStandards.measurementLabel(ageMonths)
    val lengthHint = com.teamposhan.biomed.domain.growth.GrowthStandards.measurementHint(ageMonths)
    // The arm tape is prompted by the growth numbers, not asked for on every child. See
    // MuacTrigger for why, and for the sensitivity that trade costs.
    val muacDecision = remember(sex, ageMonths, weight, height) {
        MuacTrigger.evaluate(sex, ageMonths, weightKg, heightCm)
    }
    val muacApplicable = muacDecision !is MuacTrigger.Decision.OutOfAgeRange

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll()) {

            SectionLabel(stringResource(R.string.growth_measurements))

            // --- weight ---
            MeasurementGuideCard(MeasurementHowTo.weight)
            Spacer(Modifier.height(10.dp))
            PoshanTextField(
                weight, { weight = it }, stringResource(R.string.weight), suffix = "kg", keyboardType = KeyboardType.Decimal,
                supportingText = weightProblem?.message, isError = weightProblem != null,
            )

            Spacer(Modifier.height(18.dp))

            // --- length / height ---
            MeasurementGuideCard(MeasurementHowTo.length(ageMonths))
            Spacer(Modifier.height(10.dp))
            PoshanTextField(
                height, { height = it }, lengthLabel,
                suffix = "cm",
                keyboardType = KeyboardType.Decimal,
                supportingText = heightProblem?.message ?: lengthHint,
                isError = heightProblem != null,
            )

            Spacer(Modifier.height(18.dp))

            // --- arm circumference, prompted by the growth numbers ---
            when (val d = muacDecision) {
                is MuacTrigger.Decision.OutOfAgeRange -> Unit

                is MuacTrigger.Decision.NeedsWeightAndHeight -> {
                    InfoBanner(
                        tr("Enter weight and height first. If either is low for this age, the app will ask for the arm measurement as well."),
                    )
                    Spacer(Modifier.height(10.dp))
                    MuacOptionalField(muac) { muac = it }
                }

                is MuacTrigger.Decision.NotNeeded -> {
                    InfoBanner(
                        tr("Weight and height are both in the normal range (lowest {0} SD), so the arm need not be measured today.", "%+.1f".format(d.worstZ)),
                    )
                    Spacer(Modifier.height(10.dp))
                    MuacOptionalField(muac) { muac = it }
                }

                is MuacTrigger.Decision.Required -> {
                    PoshanCard(
                        container = riskColors.reviewSoft,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Text(
                            tr("Please measure the arm"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Gap(6)
                        Text(
                            tr("This child's {0} is {1} SD, below the normal range. The arm shows whether they are dangerously thin and need care today.", tr(d.trigger), "%+.1f".format(d.worstZ)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        WhyButton(WhyLibrary.muacCutoffs)
                    }
                    Spacer(Modifier.height(10.dp))
                    MeasurementGuideCard(MeasurementHowTo.muac)
                    Spacer(Modifier.height(10.dp))
                    PoshanTextField(
                        muac, { muac = it }, tr("Arm circumference"),
                        suffix = "mm",
                        keyboardType = KeyboardType.Number,
                        supportingText = muacProblem?.message ?: tr("Under 115 mm is severe, 115-125 mm is moderate"),
                        isError = muacProblem != null,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionLabel(stringResource(R.string.feeding_nutrition_questions))
            Text(tr("Feeding"), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Breastfeeding", "Mixed", "Family food").forEach { opt ->
                    FilterChip(selected = feedingStatus == opt, onClick = { feedingStatus = opt }, label = { Text(tr(opt)) })
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(tr("Food groups eaten yesterday"), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            val allGroups = listOf("Grains", "Dal/Legumes", "Milk", "Eggs", "Meat/Fish", "Vegetables", "Fruits", "Fats/Oil")
            allGroups.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { g ->
                        FilterChip(
                            selected = groups.value.contains(g),
                            onClick = {
                                groups.value = if (groups.value.contains(g)) groups.value - g else groups.value + g
                            },
                            label = { Text(tr(g)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(8.dp))
            PoshanTextField(meals, { meals = it }, tr("Meals per day"), keyboardType = KeyboardType.Number, filter = { input -> input.filter { c -> c.isDigit() }.take(2) })
            Spacer(Modifier.height(16.dp))
            ToggleRow(tr("Feeding difficulty"), difficulty) { difficulty = it }
            ToggleRow(tr("Illness in the last 2 weeks"), illness) { illness = it }
            ToggleRow(tr("Difficulty accessing food"), access) { access = it }
            Spacer(Modifier.height(16.dp))
            InfoBanner(stringResource(R.string.screening_not_diagnosis))
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.padding(20.dp)) {
            PoshanPrimaryButton(
                stringResource(R.string.save),
                enabled = listOf(weightProblem, heightProblem, muacProblem).none { it?.blocking == true },
            ) {
                onSave(
                    NutritionData(
                        feedingStatus = feedingStatus,
                        foodGroups = groups.value.toList(),
                        mealsPerDay = meals.toIntOrNull(),
                        feedingDifficulty = difficulty,
                        recentIllness = illness,
                        foodAccessConcern = access,
                        dietaryDiversityScore = groups.value.size,
                    ),
                    GrowthMeasurement(
                        weightKg = weightKg,
                        heightCm = heightCm,
                        muacMm = muacMm,
                    ),
                )
            }
        }
    }
}

/** Illustration + numbered steps for a measurement, so field workers get it right. */
@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun GrowthResultCard(z: GrowthZ?) {
    if (z == null) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile(tr("Weight/Age"), z.weightForAge?.let { "%.1f SD".format(it) } ?: "—", Modifier.weight(1f))
        StatTile(tr("Height/Age"), z.heightForAge?.let { "%.1f SD".format(it) } ?: "—", Modifier.weight(1f))
        StatTile(tr("BMI/Age"), z.bmiForAge?.let { "%.1f SD".format(it) } ?: "—", Modifier.weight(1f))
    }
}

@Composable
fun AssessmentReviewScreen(
    categories: List<CategoryResult>,
    session: AssessmentSession?,
    background: Map<String, ResponseType>,
    dq: DevelopmentalQuotient?,
    onSubmit: () -> Unit,
) {
    val feeding = session?.let { NutritionStatus.feeding(it, background) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll(), Arrangement.spacedBy(10.dp)) {
            categories.forEach { c ->
                ReviewRow(categoryName(c.category), tr("{0} of {1} answered", c.answered, c.total), c.concerns, c.status, c.redFlags.map { tr(it) })
            }
            ReviewRow(
                categoryName(AssessmentCategory.NUTRITION),
                if (feeding == null || feeding.practiceAnswered == 0) tr("Feeding questions not answered") else tr("{0} of {1} answered", feeding.practiceAnswered, feeding.practiceTotal),
                feeding?.concerns?.size ?: 0, NutritionStatus.of(session, background), emptyList(),
            )
            if (session?.growthZ != null) {
                Gap(4)
                SectionLabel(stringResource(R.string.growth_charts))
                GrowthResultCard(session.growthZ)
            } else InfoBanner(tr("Weight and height are missing. Without them the app cannot say how the child is growing."))
            dq?.let {
                PoshanCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.calculate_dq), style = MaterialTheme.typography.titleMedium)
                            Text(
                                tr("Skills of a child of {0}", AgeCalculator.format(it.developmentalAgeMonths)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("${it.dq.toInt()}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Gap(6)
        }
        Box(Modifier.padding(20.dp)) {
            PoshanPrimaryButton(stringResource(R.string.submit_assessment), onClick = onSubmit, icon = Icons.Filled.Check)
        }
    }
}

@Composable
private fun ReviewRow(name: String, detail: String, concerns: Int, status: DomainStatus, redFlags: List<String>) =
    PoshanCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (concerns > 0) detail + " · " + tr("{0} worth a look", concerns) else detail,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DomainChip(status)
        }
        if (redFlags.isNotEmpty()) {
            Gap(8)
            Text(tr("Show a doctor soon: {0}", redFlags.joinToString()), style = MaterialTheme.typography.bodyMedium, color = riskColors.priority)
        }
    }
