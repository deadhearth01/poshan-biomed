package com.teamposhan.biomed.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.risk.VitaminDQuestion
import com.teamposhan.biomed.domain.skin.SkinMeasurement
import com.teamposhan.biomed.domain.skin.SkinType
import com.teamposhan.biomed.photometer.Photometer
import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.photometer.UrineTest
import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Actions
import com.teamposhan.biomed.ui.components.Asked
import com.teamposhan.biomed.ui.components.GuidedStepsScreen
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.components.QuestionPages
import com.teamposhan.biomed.ui.components.ResultHero
import com.teamposhan.biomed.ui.components.pageScroll
import com.teamposhan.biomed.ui.components.rememberArtRes
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.accentColors
import com.teamposhan.biomed.ui.theme.riskColors

/** Where in part 3 one is. Back always leads to the start page of the part, and from there out of it. */
private enum class Stop { START, QUESTIONS, SKIN, SKIN_STEPS, SKIN_CAMERA, URINE, RESULT }

/**
 * Part 3: four questions, the skin tone and the urine test, each on a page of its own, and the
 * result. It says what was answered, seen and measured, and gives no advice.
 *
 * It used to be one long page with everything on it, where nobody could tell what was done.
 *
 * @param onTitle the name of the page that is open, for the bar at the top
 */
@Composable
fun VitaminDScreen(
    photometer: Photometer,
    urineTest: UrineTest?,
    onUrineReadings: (List<UrineReading>) -> Unit,
    onForgetUrine: () -> Unit,
    ageMonths: Float,
    answers: Map<String, ResponseType>,
    skinIta: Double?,
    onSkinIta: (Double) -> Unit,
    onAnswer: (String, ResponseType) -> Unit,
    onSave: () -> Unit,
    onTitle: (String) -> Unit,
    onDone: () -> Unit,
) {
    var stop by rememberSaveable { mutableStateOf(Stop.START) }
    // The pixels of the last reading, to show how it was worked out. Never stored.
    var measured by remember { mutableStateOf<SkinMeasurement?>(null) }
    val questions = remember(ageMonths) { VitaminDQuestion.forAge(ageMonths) }
    val title = when (stop) {
        Stop.START -> tr("Sunlight and vitamin D")
        Stop.QUESTIONS -> tr("Food, play and bones")
        Stop.SKIN, Stop.SKIN_STEPS, Stop.SKIN_CAMERA -> tr("Skin tone")
        Stop.URINE -> tr("Urine test")
        Stop.RESULT -> tr("Result")
    }
    LaunchedEffect(title) { onTitle(title) }
    BackHandler(enabled = stop != Stop.START) { stop = if (stop == Stop.SKIN_CAMERA) Stop.SKIN_STEPS else if (stop == Stop.SKIN_STEPS && skinIta != null) Stop.SKIN else Stop.START }

    when (stop) {
        Stop.START -> Start(questions, answers, skinIta, urineTest, { stop = it }) { onSave(); stop = Stop.RESULT }
        Stop.QUESTIONS -> QuestionPages(
            questions = questions.map { Asked(it.id, tr(it.question), tr(it.hint), rememberArtRes(art(it)), yesIsGood = !it.sign) },
            answerTo = { answers[it] }, onAnswer = onAnswer, onFinish = { stop = Stop.START },
        )
        Stop.SKIN -> SkinPage(skinIta, measured, { stop = Stop.SKIN_STEPS }) { stop = Stop.START }
        // Shown each time the camera is opened: read earlier in the visit it has been forgotten by then.
        Stop.SKIN_STEPS -> GuidedStepsScreen(
            title = tr("Skin tone"), steps = GuideContent.module3Capture, why = whySkinTone, finishLabel = tr("Open the camera"),
            onFinish = { stop = Stop.SKIN_CAMERA }, onExit = { stop = Stop.SKIN_CAMERA },
        )
        Stop.SKIN_CAMERA -> SkinCaptureScreen(
            onDone = { measured = it; onSkinIta(it.reading.itaDegrees); stop = Stop.SKIN },
            onCancel = { stop = Stop.START },
        )
        Stop.URINE -> Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).pageScroll()) { UrineTestSection(photometer, urineTest, onUrineReadings, onForgetUrine) }
            Actions { if (urineTest != null) PoshanPrimaryButton(tr("Done"), icon = Icons.Filled.Check) { stop = Stop.START } else PoshanTonalButton(tr("Back to the overview")) { stop = Stop.START } }
        }
        Stop.RESULT -> ResultPage(questions, answers, skinIta, urineTest, { stop = Stop.START }, onDone)
    }
}

private fun art(question: VitaminDQuestion) = when (question) {
    VitaminDQuestion.FOOD -> "vd_bg_calcium"
    VitaminDQuestion.OUTSIDE -> "ms_25_36_plays_children"
    VitaminDQuestion.WRISTS -> "vd_sign_wrist"
    VitaminDQuestion.LEGS -> "vd_sign_legs"
}

// ---------------------------------------------------------------- the start page

private class Part(val stop: Stop, val name: String, val said: String, val done: Boolean, val share: Float, val icon: ImageVector, val accent: Color)

/** The three parts, what is done of each, and the way on. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Start(questions: List<VitaminDQuestion>, answers: Map<String, ResponseType>, skinIta: Double?, urine: UrineTest?, onOpen: (Stop) -> Unit, onFinish: () -> Unit) {
    val haptics = rememberAppHaptics()
    val answered = questions.count { it.id in answers }
    val type = SkinType.fromIta(skinIta)
    val accents = accentColors
    val parts = listOf(
        Part(
            Stop.QUESTIONS, if (questions.size == 1) tr("One question") else tr("{0} short questions", questions.size), if (answered == questions.size) tr("All answered") else tr("{0} of {1} answered", answered, questions.size),
            answered == questions.size, answered.toFloat() / questions.size, Icons.Filled.QuestionAnswer, accents.amber,
        ),
        Part(if (type == null) Stop.SKIN_STEPS else Stop.SKIN, tr("Skin tone"), type?.let { tr("Skin type {0}", it.roman) } ?: tr("With the camera and the grey card"), type != null, 0f, Icons.Filled.Colorize, accents.amber),
        Part(
            Stop.URINE, tr("Urine test"), urine?.readings?.takeIf { it.isNotEmpty() }?.sortedBy { it.lamp }?.joinToString(" · ") { "${lampName(it.lamp)} ${it.density.fixed(3)}" } ?: tr("With the photometer"),
            !urine?.readings.isNullOrEmpty(), 0f, Icons.Filled.Science, accents.amber,
        ),
    )
    val next = parts.indexOfFirst { !it.done }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll(), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            parts.forEachIndexed { i, part ->
                SegmentedListItem(
                    onClick = { haptics.click(); onOpen(part.stop) },
                    shapes = ListItemDefaults.segmentedShapes(i, parts.size),
                    modifier = Modifier.heightIn(min = 104.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    leadingContent = {
                        Box(Modifier.size(64.dp), Alignment.Center) {
                            if (part.share > 0f && !part.done) CircularWavyProgressIndicator({ part.share }, Modifier.matchParentSize())
                            Box(
                                Modifier.size(50.dp).background(if (part.done) riskColors.low else if (i == next) MaterialTheme.colorScheme.primary else part.accent, listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny)[i].toShape()),
                                Alignment.Center,
                            ) { Icon(if (part.done) Icons.Filled.Check else part.icon, null, Modifier.size(26.dp), if (part.done || i == next) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
                        }
                    },
                    trailingContent = { Icon(if (i == next) Icons.AutoMirrored.Filled.ArrowForward else Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = if (i == next) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline) },
                    supportingContent = { Text(part.said, style = MaterialTheme.typography.bodyLarge) },
                    colors = ListItemDefaults.segmentedColors(containerColor = if (i == next) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow),
                ) { Text(part.name, style = MaterialTheme.typography.titleLarge) }
            }
        }
        Actions {
            // The skin and the urine test need a card and a device that not everybody has.
            PoshanPrimaryButton(tr("See the result"), enabled = answered == questions.size, icon = Icons.AutoMirrored.Filled.ArrowForward, onClick = onFinish)
        }
    }
}

// ---------------------------------------------------------------- the skin

@Composable
private fun SkinPage(ita: Double?, measured: SkinMeasurement?, onAgain: () -> Unit, onDone: () -> Unit) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).pageScroll(), Arrangement.spacedBy(14.dp)) {
        val type = SkinType.fromIta(ita)
        if (ita != null && type != null) {
            SkinTypeCard(ita, type)
            SkinCalculationSection(ita, measured)
        }
    }
    Actions {
        PoshanTonalButton(tr("Measure again"), onClick = onAgain)
        PoshanPrimaryButton(tr("Done"), icon = Icons.Filled.Check, onClick = onDone)
    }
}

// ---------------------------------------------------------------- the result

@Composable
private fun ResultPage(questions: List<VitaminDQuestion>, answers: Map<String, ResponseType>, ita: Double?, urine: UrineTest?, onChange: () -> Unit, onDone: () -> Unit) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).pageScroll(), Arrangement.spacedBy(14.dp)) { VitaminDFindings(questions, answers, ita, urine) }
    Actions {
        PoshanTonalButton(tr("Change something"), onClick = onChange)
        PoshanPrimaryButton(tr("Done"), icon = Icons.Filled.Check, onClick = onDone)
    }
}

/** What part 3 found, the same here and in the result of the whole visit. */
@Composable
internal fun VitaminDFindings(questions: List<VitaminDQuestion>, answers: Map<String, ResponseType>, ita: Double?, urine: UrineTest?) {
    val seen = VitaminDQuestion.signsSeen(answers).filter { it in questions }
    val c = riskColors
    val unsure = questions.filter { it.sign && answers[it.id] != ResponseType.YES_OBSERVED && answers[it.id] != ResponseType.NOT_YET }
    when {
        seen.isNotEmpty() -> ResultHero(Icons.Filled.PriorityHigh, c.review, tr("Something was seen on the bones"), seen.joinToString("\n") { tr(it.short) })
        // Not known is not the same as nothing seen.
        unsure.isNotEmpty() -> ResultHero(Icons.Filled.QuestionMark, c.monitor, tr("Not sure about the bones"), unsure.joinToString("\n") { tr(it.short) })
        VitaminDQuestion.LEGS in questions -> ResultHero(Icons.Filled.Check, c.low, tr("No signs seen on the bones"), tr("Wrists, ankles and legs look as usual."))
        else -> ResultHero(Icons.Filled.Check, c.low, tr("No signs seen on the bones"), tr("Wrists and ankles look as usual."))
    }
    PoshanCard {
        Column {
            Text(tr("Your answers"), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            questions.forEachIndexed { i, q ->
                val a = answers[q.id]
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Text(tr(q.short), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        when (a) { ResponseType.YES_OBSERVED -> tr("Yes"); ResponseType.NOT_YET -> tr("No"); ResponseType.MAYBE -> tr("Sometimes"); null -> "–"; else -> tr("Not sure") },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (q.sign && q.noted(a)) c.review else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (i < questions.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    val type = SkinType.fromIta(ita)
    if (ita != null && type != null) SkinTypeCard(ita, type)
    if (!urine?.readings.isNullOrEmpty()) UrineResult(urine!!)
}
