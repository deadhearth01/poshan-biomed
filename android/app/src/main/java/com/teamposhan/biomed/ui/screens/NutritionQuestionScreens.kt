@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.nutrition.NutritionQuestion
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import com.teamposhan.biomed.domain.nutrition.NutritionResult
import com.teamposhan.biomed.domain.nutrition.RiskPolarity
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Actions
import com.teamposhan.biomed.ui.components.Asked
import com.teamposhan.biomed.ui.components.Choices
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.GuideArt
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanProgress
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.components.QuestionPages
import com.teamposhan.biomed.ui.components.ResultHero
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.WhyButton
import com.teamposhan.biomed.ui.components.WhyContent
import com.teamposhan.biomed.ui.components.pageScroll
import com.teamposhan.biomed.ui.theme.riskColors

/** Feeding questions for the child's age, on the same page as every other question. */
@Composable
fun NutritionQuestionScreen(
    questions: List<NutritionQuestion>,
    answers: Map<String, ResponseType>,
    onAnswer: (NutritionQuestion, ResponseType) -> Unit,
    onFinish: () -> Unit,
) {
    QuestionPages(
        questions = remember(questions) {
            questions.map { q ->
                Asked(q.id, tr(q.text), hint = q.rationale?.let { tr(it) }, art = NutritionArt.forQuestion(q.id), yesIsGood = q.polarity == RiskPolarity.PRACTICE)
            }
        },
        answerTo = { answers[it] },
        onAnswer = { id, response -> questions.firstOrNull { it.id == id }?.let { onAnswer(it, response) } },
        onFinish = onFinish,
    ) { WhyButton(whyNutrition, label = tr("Why these questions?")) }
}

/**
 * Background and risk factors, asked once per child rather than at every visit.
 *
 * Presented as a scrolling form grouped by theme rather than one question at a time: these
 * are quick factual answers about circumstances the caregiver already knows, and paging
 * through nineteen of them individually would be tedious where paging through feeding
 * questions is not.
 */
@Composable
fun NutritionBackgroundScreen(
    answers: Map<String, ResponseType>,
    known: Set<String> = emptySet(),
    onAnswer: (NutritionQuestion, ResponseType) -> Unit,
    onFinish: () -> Unit,
) {
    val sections = remember(known) { NutritionQuestionBank.background.map { part -> part.copy(questions = part.questions.filter { it.id !in known }) }.filter { it.questions.isNotEmpty() } }
    val answered = sections.flatMap { it.questions }.count { answers[it.id] != null }
    val total = sections.sumOf { it.questions.size }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).pageScroll(),
        ) {
            PoshanProgress(value = if (total == 0) 0f else answered.toFloat() / total, showPercent = false)
            Gap(8)
            InfoBanner(
                tr("These are about your household and circumstances, not about anything you have done. They help the health worker know what support to offer."),
            )
            Gap(16)

            sections.forEach { section ->
                SectionLabel(tr(section.title))
                Gap(8)
                section.questions.forEach { question ->
                    BackgroundRow(
                        question = question,
                        current = answers[question.id],
                        onAnswer = { onAnswer(question, it) },
                    )
                    Gap(8)
                }
                Gap(10)
            }

            WhyButton(whyBackground, label = tr("Why is this asked?"))
            Gap(20)
        }
        Box(Modifier.padding(20.dp)) {
            PoshanPrimaryButton(tr("Save"), onClick = onFinish)
        }
    }
}

/** What the feeding answers say, and the way on to the measurements that say more. */
@Composable
fun NutritionResultScreen(
    ageMonths: Float,
    answers: Map<String, ResponseType>,
    measured: Boolean,
    onMeasure: () -> Unit,
    onDone: () -> Unit,
) {
    val result = remember(ageMonths, answers) {
        NutritionResult.evaluate(NutritionQuestionBank.forAge(ageMonths), NutritionQuestionBank.backgroundQuestions, answers)
    }
    val c = riskColors
    val (icon, tint) = when (result.level) {
        NutritionResult.Level.ADEQUATE -> Icons.Filled.Check to c.low
        NutritionResult.Level.SOME_GAPS -> Icons.Filled.Visibility to c.monitor
        NutritionResult.Level.NEEDS_SUPPORT -> Icons.Filled.PriorityHigh to c.review
        NutritionResult.Level.NOT_ASSESSED -> Icons.AutoMirrored.Filled.HelpOutline to MaterialTheme.colorScheme.outline
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll()) {
            ResultHero(icon, tint, tr(result.level.label), tr(result.level.guidance), note = tr("{0} of {1} answered", result.practiceAnswered, result.practiceTotal))
            if (result.concerns.isNotEmpty()) {
                Gap(16)
                SectionLabel(tr("Talk about these with the health worker"))
                Gap(6)
                result.concerns.forEach { concern ->
                    PoshanCard(modifier = Modifier.padding(bottom = 8.dp), contentPadding = PaddingValues(16.dp)) {
                        Text(tr(concern), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Gap(14)
            InfoBanner(tr("Weight, height and the arm say how this child is growing. These answers say what to talk about."))
            Gap(20)
        }
        Actions {
            if (measured) PoshanPrimaryButton(tr("Done"), icon = Icons.Filled.Check, onClick = onDone)
            else {
                PoshanPrimaryButton(tr("Measure weight and height"), icon = Icons.AutoMirrored.Filled.ArrowForward, onClick = onMeasure)
                PoshanTonalButton(tr("Later"), onClick = onDone)
            }
        }
    }
}

/** A compact yes/no row, for the background form where paging would be tedious. */
@Composable
private fun BackgroundRow(
    question: NutritionQuestion,
    current: ResponseType?,
    onAnswer: (ResponseType) -> Unit,
) {
    PoshanCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Ids are NUT_BG_1..19 and the drawables are nut_bg_1..19, so the key is just
            // the id lowercased. Missing art collapses to nothing rather than a grey box —
            // these arrive in batches and a half-delivered set should not look broken.
            GuideArt(
                artKey = question.id.lowercase(),
                modifier = Modifier.width(72.dp),
                ratio = 1f,
                placeholderWhenMissing = false,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                tr(question.text),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
        Gap(12)
        Choices(
            listOf(ResponseType.YES_OBSERVED to tr("Yes"), ResponseType.NOT_YET to tr("No"), ResponseType.NOT_SURE to stringResource(R.string.response_not_sure)),
            selected = current, onChoose = onAnswer,
        )
    }
}

private val whyNutrition = WhyContent(
    title = "Why these feeding questions?",
    plain = "What a child should be eating changes completely across the first five years — " +
        "milk only at first, then soft foods from about six months, then family food. The " +
        "questions change with your child's age for that reason.",
    technical = "Question sets follow the WHO complementary-feeding guidance: complementary " +
        "foods from about 6 months alongside continued breastfeeding through 23 months, " +
        "3–4 meals a day for 9–23 month olds with nutritious snacks as needed, and " +
        "increasing variety and food consistency with age.",
    limitation = "Answers describe feeding practice. How your child is actually growing " +
        "comes from the weight, height and arm measurements, not from these questions.",
)

private val whyBackground = WhyContent(
    title = "Why ask about our household?",
    plain = "Things like water, cooking fuel and a mother's health are known to affect " +
        "children's nutrition across whole communities. Knowing them helps the health " +
        "worker offer the right support.",
    technical = "These factors are associated with undernutrition risk at population level. " +
        "They are asked once per child rather than at every visit, because they rarely " +
        "change between visits.",
    limitation = "These are not a prediction about your child. A household can have several " +
        "of these factors and a perfectly well-nourished child, and the reverse is also true.",
)
