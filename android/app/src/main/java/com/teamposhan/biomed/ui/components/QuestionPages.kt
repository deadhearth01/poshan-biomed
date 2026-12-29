@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.riskColors

/** A question as any of the questionnaires shows it. */
class Asked(
    val id: String,
    val text: String,
    val hint: String? = null,
    @param:DrawableRes val art: Int? = null,
    /** The age it belongs to, or why it matters. */
    val tag: String? = null,
    val tagStandsOut: Boolean = false,
    /** A skill, which may still come: "Not yet" and not "No". */
    val skill: Boolean = false,
    /** False when "yes" means a worry is present. */
    val yesIsGood: Boolean = true,
)

/**
 * One question at a time, the same for every questionnaire.
 *
 * The answers are always on screen and always in the same place: the picture gives up its
 * height first, then the question scrolls. Each questionnaire used to lay this out for itself
 * around a picture of fixed size, so on most phones the last answers were below the edge.
 *
 * @param only when set, that one question is shown and answering it finishes: used to correct a
 *   single answer without going through the rest again
 */
@Composable
fun QuestionPages(
    questions: List<Asked>,
    answerTo: (String) -> ResponseType?,
    onAnswer: (String, ResponseType) -> Unit,
    onFinish: () -> Unit,
    only: String? = null,
    help: @Composable (Asked) -> Unit = {},
) {
    if (questions.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) { Text(tr("There are no questions for this age.")) }
        return
    }
    // Opens at the first unanswered question, so a break in a set of forty does not mean tapping
    // back through all of it. Saveable, so turning the phone does not either.
    var at by rememberSaveable(only) {
        mutableIntStateOf(questions.indexOfFirst { if (only != null) it.id == only else answerTo(it.id) == null }.coerceAtLeast(0))
    }
    val index = at.coerceIn(0, questions.lastIndex)
    val question = questions[index]
    val answer = answerTo(question.id)
    val last = only != null || index == questions.lastIndex
    // "Next" without an answer. Not knowing is an answer too, so nobody is held up by this.
    var missed by rememberSaveable { mutableIntStateOf(-1) }
    val haptics = rememberAppHaptics()
    fun next() {
        val open = questions.indexOfFirst { answerTo(it.id) == null }
        when {
            answer == null && only == null -> { missed = index; haptics.reject() }
            !last -> at = index + 1
            only == null && open >= 0 -> { at = open; missed = open; haptics.reject() }
            else -> onFinish()
        }
    }

    // The next picture is ready before the answer is tapped, so moving on does not wait.
    PrefetchArt(questions.getOrNull(index + 1)?.art)

    val card: @Composable (Modifier) -> Unit = { modifier ->
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = index,
            modifier = modifier,
            transitionSpec = {
                val way = if (targetState >= initialState) 1 else -1
                (slideInHorizontally(motion.defaultSpatialSpec()) { way * it / 5 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                    (slideOutHorizontally(motion.fastSpatialSpec()) { -way * it / 8 } + fadeOut(motion.fastEffectsSpec()))
            },
            label = "question",
        ) { QuestionCard(questions[it.coerceIn(0, questions.lastIndex)], help) }
    }
    val answers: @Composable () -> Unit = {
        AnimatedVisibility(missed == index && answer == null) { PleaseAnswer() }
        AnswerChoices(answer, yesIsGood = question.yesIsGood, skill = question.skill) { chosen ->
            onAnswer(question.id, chosen)
            missed = -1
            // The answers before this one are looked at again: one could have been left out.
            val open = if (only != null) -1 else questions.indices.firstOrNull { it != index && answerTo(questions[it].id) == null } ?: -1
            when {
                !last -> at = index + 1
                open >= 0 -> { at = open; missed = open }
                else -> onFinish()
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween) {
            if (only == null) {
                TextLink(tr("Previous"), enabled = index > 0) { at = index - 1 }
                TextLink(if (last) tr("Finish") else tr("Next"), onClick = ::next)
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        val sideBySide = maxWidth > maxHeight && maxWidth >= 520.dp
        Column(Modifier.fillMaxSize()) {
            if (only == null) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PoshanProgress((index + 1f) / questions.size, Modifier.weight(1f), showPercent = false)
                    Text(
                        "${index + 1} / ${questions.size}", Modifier.padding(start = 14.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (sideBySide) {
                Row(Modifier.weight(1f), Arrangement.spacedBy(20.dp)) {
                    card(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.Center) { answers() }
                }
            } else {
                card(Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                answers()
            }
        }
    }
}

/** In red, above the answers, and read aloud by the phone's own reader when it appears. */
@Composable
internal fun PleaseAnswer(text: String = tr("Please choose an answer first. If you have not seen it, choose \"Not sure\"."), modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().padding(bottom = 10.dp).background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.large).padding(horizontal = 16.dp, vertical = 12.dp)
        .semantics { liveRegion = LiveRegionMode.Assertive },
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(Icons.Filled.Error, contentDescription = null, Modifier.size(24.dp), MaterialTheme.colorScheme.error)
    Text(text, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
}

@Composable
private fun QuestionCard(question: Asked, help: @Composable (Asked) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = constraints.maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                PictureOverWords(room, question.art?.let { art -> { SceneArt(art, question.id.hashCode(), Modifier.fillMaxSize()) } }) {
                    Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)) {
                        if (question.tag != null) {
                            StatusChip(question.tag, if (question.tagStandsOut) riskColors.monitor else MaterialTheme.colorScheme.primary)
                            Gap(8)
                        }
                        Row {
                            Text(question.text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            ReadAloudAction({ listOfNotNull(question.text, question.hint).joinToString(". ") })
                        }
                        if (question.hint != null) {
                            Text(question.hint, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        help(question)
                    }
                }
            }
        }
    }
}

/** The words take what they need; the picture takes what is left, down to a size still worth seeing. */
@Composable
private fun PictureOverWords(room: Int, picture: (@Composable () -> Unit)?, words: @Composable () -> Unit) {
    val smallest = with(LocalDensity.current) { 120.dp.roundToPx() }
    Layout(contents = listOf(picture ?: {}, words)) { (pictures, texts), given ->
        val width = given.maxWidth
        val text = texts.first().measure(Constraints(minWidth = width, maxWidth = width))
        val tallest = (width * 0.74f).toInt()
        val art = pictures.firstOrNull()?.measure(Constraints.fixed(width, (room - text.height).coerceIn(minOf(smallest, tallest), tallest)))
        val height = art?.height ?: 0
        layout(width, height + text.height) {
            art?.place(0, 0)
            text.place(0, height)
        }
    }
}
