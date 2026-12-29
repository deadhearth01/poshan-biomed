@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.markers.EarlyMarkerQuestion
import com.teamposhan.biomed.domain.markers.EarlyMarkerResult
import com.teamposhan.biomed.domain.markers.MarkerWeight
import com.teamposhan.biomed.domain.markers.Observer
import com.teamposhan.biomed.domain.markers.Polarity
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Asked
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.QuestionPages
import com.teamposhan.biomed.ui.components.ResultHero
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.StatusChip
import com.teamposhan.biomed.ui.components.WhyButton
import com.teamposhan.biomed.ui.components.WhyContent
import com.teamposhan.biomed.ui.components.pageScroll
import com.teamposhan.biomed.ui.theme.riskColors

/** Before the questions about what the family has noticed: the half of part 2 a camera cannot see. */
@Composable
fun EarlyMarkerIntroScreen(questions: List<EarlyMarkerQuestion>, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll()) {
            PoshanCard {
                Text(
                    tr("A camera cannot hear how your child sounds, feel how they react to touch, or know whether anything has changed. You can."),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Gap(12)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip(tr("{0} questions", questions.size), MaterialTheme.colorScheme.primary)
                    StatusChip(tr("About 3 minutes"), MaterialTheme.colorScheme.primary)
                }
            }
            Gap(14)
            InfoBanner(tr("Answer for what usually happens, not for one bad day. \"Not sure\" is a real answer, and better than guessing."))
            Gap(18)
            SectionLabel(tr("Who should answer"))
            Gap(6)
            Observer.entries.filter { obs -> questions.any { it.observer == obs } }.forEach { obs ->
                PoshanCard(modifier = Modifier.padding(bottom = 8.dp), contentPadding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(obs.label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("${questions.count { it.observer == obs }}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Gap(4)
            Text(
                tr("A parent sees the home; an Anganwadi worker sees the child in a group. Different answers from the two are useful, not a contradiction."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Gap(20)
        }
        Box(Modifier.padding(20.dp)) { PoshanPrimaryButton(tr("Start"), icon = Icons.AutoMirrored.Filled.ArrowForward, onClick = onStart) }
    }
}

/**
 * The same page and the same four answers as every other question. What "yes" means differs: for
 * a skill it is reassuring, for hand-flapping it is the worry. That is handled in scoring and in
 * the colours, never by changing the answers under the caregiver.
 */
@Composable
fun EarlyMarkerQuestionScreen(
    questions: List<EarlyMarkerQuestion>,
    answers: Map<String, ResponseType>,
    onAnswer: (EarlyMarkerQuestion, ResponseType) -> Unit,
    onFinish: () -> Unit,
) {
    QuestionPages(
        questions = remember(questions) {
            questions.map { q ->
                val important = q.weight == MarkerWeight.REGRESSION || q.weight == MarkerWeight.CRITICAL
                Asked(
                    q.id, tr(q.text), hint = tr(q.rationale),
                    tag = when {
                        important -> tr("Important")
                        q.observer != Observer.ANY -> tr("Best answered by: {0}", tr(q.observer.label))
                        else -> null
                    },
                    tagStandsOut = important, yesIsGood = q.polarity == Polarity.SKILL,
                )
            }
        },
        answerTo = { answers[it] },
        onAnswer = { id, response -> questions.firstOrNull { it.id == id }?.let { onAnswer(it, response) } },
        onFinish = onFinish,
    ) { WhyButton(whyEarlyMarkers, label = tr("Why these questions?")) }
}

/** Outcome of the marker questionnaire — a referral signal, never a probability. */
@Composable
fun EarlyMarkerResultScreen(session: AssessmentSession, onDone: () -> Unit) {
    val result = remember(session.markerAnswers, session.answers) { EarlyMarkerResult.of(session) }
    val c = riskColors
    val (icon, tint) = when (result.signal) {
        EarlyMarkerResult.Signal.REFER -> Icons.Filled.PriorityHigh to c.priority
        EarlyMarkerResult.Signal.SEVERAL -> Icons.Filled.PriorityHigh to c.review
        EarlyMarkerResult.Signal.SOME -> Icons.Filled.Visibility to c.monitor
        else -> if (result.answered == 0) Icons.AutoMirrored.Filled.HelpOutline to MaterialTheme.colorScheme.outline else Icons.Filled.Check to c.low
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll()) {
            ResultHero(icon, tint, tr(result.signal.label), tr(result.signal.guidance), note = tr("{0} of {1} answered", result.answered, result.total))
            if (result.regressionReported) {
                Gap(14)
                PoshanCard(container = c.prioritySoft, contentPadding = PaddingValues(18.dp)) {
                    Text(tr("A lost skill was reported"), style = MaterialTheme.typography.titleMedium)
                    Gap(6)
                    Text(
                        tr("Losing words, gestures or social skills a child once had is not a phase, and should not be waited on. Arrange a developmental assessment now."),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (result.criticalMarkers.isNotEmpty()) {
                Gap(16)
                SectionLabel(tr("Points to raise"))
                Gap(6)
                result.criticalMarkers.forEach { marker ->
                    PoshanCard(modifier = Modifier.padding(bottom = 8.dp), contentPadding = PaddingValues(16.dp)) {
                        Text(tr(marker), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            if (result.notSure.isNotEmpty()) {
                Gap(16)
                SectionLabel(tr("You were not sure of these"))
                Text(tr("They are left out of the result. Watch for them in the next days."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(6)
                result.notSure.forEach { PoshanCard(modifier = Modifier.padding(bottom = 8.dp), contentPadding = PaddingValues(16.dp)) { Text(tr(it), style = MaterialTheme.typography.bodyLarge) } }
            }
            Gap(14)
            InfoBanner(tr("This is not a diagnosis and does not say your child has autism. It says whether some things are worth a closer look by someone qualified."))
            Gap(6)
            WhyButton(whyEarlyMarkers, label = tr("How this is worked out"))
            Gap(20)
        }
        Box(Modifier.padding(20.dp)) { PoshanPrimaryButton(tr("Done"), icon = Icons.Filled.Check, onClick = onDone) }
    }
}

private val whyEarlyMarkers = WhyContent(
    title = "Why these questions?",
    plain = "The camera can measure where your child looks, but it cannot hear how they cry, " +
        "feel how they react to being held, or know what they could do last month. You can. " +
        "These questions cover exactly that.",
    technical = "Markers are counted rather than scored. A reported loss of a previously " +
        "held skill, or two or more key markers together, raises a referral signal on its " +
        "own instead of being averaged in.",
    evidence = "Comprehensive Developmental Guide for Early Autism Identification in the " +
        "Indian Population, including its parent, Anganwadi worker and health worker " +
        "monitoring tables.",
    limitation = "This is a first-stage screen. Most children with a marker or two will not " +
        "have autism. It exists to decide who should be looked at more closely, by someone " +
        "qualified to do so.",
)
