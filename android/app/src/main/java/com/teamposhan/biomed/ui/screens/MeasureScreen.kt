@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import com.teamposhan.biomed.growth.growthHistoryFor
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Measured
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.growth.GrowthLog
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.growth.MeasurementInput
import com.teamposhan.biomed.domain.growth.MuacTrigger
import com.teamposhan.biomed.text.shortDate
import com.teamposhan.biomed.text.today
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.PleaseAnswer
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.SceneArt
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.riskColors
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** One of the three numbers: how it is asked, shown and stepped. */
internal enum class Measure(val unit: String, val step: Float, val metric: GrowthStandards.Metric) {
    WEIGHT("kg", 0.1f, GrowthStandards.Metric.WEIGHT_FOR_AGE),
    LENGTH("cm", 0.5f, GrowthStandards.Metric.LENGTH_FOR_AGE),
    ARM("cm", 0.1f, GrowthStandards.Metric.MUAC_FOR_AGE);

    fun number(text: String): Float? = MeasurementInput.number(text)
    fun problem(text: String, age: Float, sex: Sex): MeasurementInput.Problem? = when (this) {
        WEIGHT -> MeasurementInput.weightProblem(number(text), age, sex)
        LENGTH -> MeasurementInput.heightProblem(number(text), age, sex)
        ARM -> MeasurementInput.muacProblem(MeasurementInput.muacMm(text))
    }
}

internal fun written(value: Float?): String = value?.let { String.format(Locale.ROOT, "%.1f", it) }.orEmpty()

/** Lying down until two years, standing after that. */
private fun lying(ageMonths: Float) = ageMonths < 24f

@DrawableRes
private fun picture(what: Measure, ageMonths: Float): Int = when (what) {
    Measure.WEIGHT -> if (lying(ageMonths)) R.drawable.guide_measure_weight else R.drawable.guide_measure_weight_standing
    Measure.LENGTH -> if (lying(ageMonths)) R.drawable.guide_measure_length else R.drawable.guide_measure_height
    Measure.ARM -> R.drawable.guide_measure_muac
}

@Composable
private fun question(what: Measure, name: String, ageMonths: Float): String = when (what) {
    Measure.WEIGHT -> tr("How much does {0} weigh?", name)
    Measure.LENGTH -> if (lying(ageMonths)) tr("How long is {0}?", name) else tr("How tall is {0}?", name)
    Measure.ARM -> tr("How thick is the arm?")
}

@Composable
private fun how(what: Measure, ageMonths: Float): List<String> = when (what) {
    Measure.WEIGHT -> if (lying(ageMonths)) listOf(tr("Take off shoes, cap and heavy clothes."), tr("Lay the baby on the scale. Hands close, but not touching."), tr("Read the number when it stops changing."))
    else listOf(tr("Take off shoes, cap and heavy clothes."), tr("Let the child stand still in the middle, holding on to nobody."), tr("Read the number when it stops changing."))
    Measure.LENGTH -> if (lying(ageMonths)) listOf(tr("Lay the baby flat on the board."), tr("One person holds the head gently against the top."), tr("Keep the knees straight, slide the board to the feet and read."))
    else listOf(tr("Bare feet, back against the board or a wall."), tr("Feet flat, eyes looking straight ahead."), tr("Lower the top piece until it touches the head, and read."))
    Measure.ARM -> listOf(tr("Left arm, hanging loose."), tr("Find the middle between shoulder and elbow."), tr("Lay the tape round it, not too tight, and read."))
}

/**
 * One number on a page of its own: a large picture of how it is done, a large field with what the
 * number means for this age, and three short steps that light up one after the other. The field
 * comes before the steps, so that it is in sight on every phone.
 *
 * @param realAge says whether the child lies or stands
 * @param ageMonths what the number is compared with; for a child born early not the same
 */
@Composable
internal fun MeasureStep(what: Measure, name: String, realAge: Float, ageMonths: Float, sex: Sex, text: String, onText: (String) -> Unit, missing: Boolean = false, note: String? = null) =
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SceneArt(picture(what, realAge), what.ordinal + 1, Modifier.fillMaxWidth().height(270.dp))
        Gap(14)
        Title(question(what, name, realAge))
        note?.let { Under(it) }
        Gap(16)
        NumberField(what, question(what, name, realAge), text, onText)
        val problem = what.problem(text, ageMonths, sex)
        when {
            missing -> { Gap(12); PleaseAnswer(tr("Please write the number, or choose \"I cannot measure now\".")) }
            problem != null -> { Gap(12); PleaseAnswer(problem.message) }
            else -> Meaning(what, text, ageMonths, sex)
        }
        Gap(20)
        Steps(how(what, realAge))
        Gap(12)
    }

@Composable
private fun Steps(steps: List<String>) {
    var lit by remember { mutableIntStateOf(0) }
    LaunchedEffect(steps) { while (true) { delay(2_600); lit = (lit + 1) % steps.size } }
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        steps.forEachIndexed { i, step ->
            val ground by animateColorAsState(if (i == lit) c.primaryContainer else c.surfaceContainerLow, label = "step")
            val size by animateFloatAsState(if (i == lit) 1.12f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "number")
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(ground).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp * size).background(if (i == lit) c.primary else c.surfaceContainerHighest, MaterialShapes.Cookie7Sided.toShape()), Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (i == lit) c.onPrimary else c.onSurfaceVariant)
                }
                Spacer(Modifier.width(14.dp))
                Text(step, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Typed, or corrected by a finger: a step less, a step more. */
@Composable
private fun NumberField(what: Measure, label: String, text: String, onText: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    val value = what.number(text)
    // As wide as what is in it, so that the unit stands right behind the number.
    val big = MaterialTheme.typography.displayMedium.copy(color = c.onSurface, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val wide = with(LocalDensity.current) { measurer.measure(text.ifEmpty { "0.0" }, big, maxLines = 1).size.width.toDp() } + 6.dp
    fun move(by: Float) { value?.let { haptics.tick(); onText(written((((it + by) / 0.1f).roundToInt() * 0.1f).coerceAtLeast(0.1f))) } }
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.surfaceContainerHigh).border(2.dp, if (value == null) c.outlineVariant else c.primary, MaterialTheme.shapes.extraLarge).padding(14.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        // Without a number there is nothing to change. Starting from an average would be an
        // answer nobody measured.
        FilledTonalIconButton({ move(-what.step) }, Modifier.size(56.dp), enabled = value != null) { Icon(Icons.Filled.Remove, tr("A little less"), Modifier.size(28.dp)) }
        Row(Modifier.weight(1f), Arrangement.Center, Alignment.Bottom) {
            BasicTextField(
                text, { typed -> onText(typed.filter { it.isDigit() || it == '.' || it == ',' }.take(5)) },
                Modifier.width(wide).semantics { contentDescription = label },
                textStyle = big,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), singleLine = true, cursorBrush = SolidColor(c.primary),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.Center) {
                        if (text.isEmpty()) Text("0.0", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, color = c.outlineVariant)
                        field()
                    }
                },
            )
            Text(what.unit, Modifier.padding(start = 6.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, color = c.onSurfaceVariant)
        }
        FilledTonalIconButton({ move(what.step) }, Modifier.size(56.dp), enabled = value != null) { Icon(Icons.Filled.Add, tr("A little more"), Modifier.size(28.dp)) }
    }
}

/** Where the number lies among children of this age: a strip from low to high with a marker on it. */
@Composable
private fun Meaning(what: Measure, text: String, ageMonths: Float, sex: Sex) {
    val value = (if (what == Measure.ARM) MeasurementInput.muacMm(text) else what.number(text)) ?: return
    if (ageMonths < GrowthStandards.firstMonth(what.metric)) return
    val z = GrowthStandards.zFor(what.metric, sex, ageMonths, value)
    val c = riskColors
    val words = when {
        z < -3f -> tr("Much less than other children of this age")
        z < -2f -> tr("Less than most children of this age")
        z > 2f -> tr("More than most children of this age")
        else -> tr("Like most children of this age")
    }
    val at by animateFloatAsState(((z + 4f) / 8f).coerceIn(0.02f, 0.98f), spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "place")
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(34.dp), Alignment.CenterStart) {
            Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape)) {
                for ((part, colour) in listOf(1f to c.priority, 1f to c.monitor, 4f to c.low, 1f to c.monitor, 1f to c.review)) Box(Modifier.weight(part).height(14.dp).background(colour))
            }
            Box(Modifier.offset(x = maxWidth * at - 15.dp).size(30.dp).background(MaterialTheme.colorScheme.surface, CircleShape).border(6.dp, zColor(z), CircleShape))
        }
        Text(words, Modifier.fillMaxWidth().padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

private enum class Page { DAY, WEIGHT, LENGTH, ARM, CHART }

/**
 * Weight and height, one page each, and at the end where the child is on the growth charts. The
 * arm comes up only when the first two say that it has to.
 *
 * @param askDay true for the plus button, where the measurement may be from any day so far
 * @param start what is known already, so that it is confirmed and not asked again
 */
@Composable
fun MeasureScreen(child: ChildProfile, sessions: List<AssessmentSession>, askDay: Boolean, start: GrowthLog.Entry? = null, onBack: () -> Unit, onSave: (Measured) -> Unit) {
    var day by rememberSaveable { mutableStateOf(if (askDay) null else start?.day ?: today()) }
    var weight by rememberSaveable { mutableStateOf(written(start?.weightKg)) }
    var length by rememberSaveable { mutableStateOf(written(start?.heightCm)) }
    var arm by rememberSaveable { mutableStateOf(written(start?.muacMm?.div(10))) }
    var page by rememberSaveable { mutableStateOf(if (askDay) Page.DAY else Page.WEIGHT) }
    var asked by rememberSaveable { mutableStateOf<Page?>(null) }
    val haptics = rememberAppHaptics()

    val on = day ?: today()
    val age = AgeCalculator.assessmentMonths(child, on)
    val real = AgeCalculator.chronologicalMonths(child, on)
    val reason = MuacTrigger.reason(child.sex, age, Measure.WEIGHT.number(weight), Measure.LENGTH.number(length))
    val pages = listOfNotNull(Page.DAY.takeIf { askDay }, Page.WEIGHT, Page.LENGTH, Page.ARM.takeIf { reason != null }, Page.CHART)
    val at = pages.indexOf(page).coerceAtLeast(0)
    val early = day?.let { it < child.dateOfBirthEpochDay } == true
    val (missing, wrong) = when (page) {
        Page.DAY -> (day == null) to early
        Page.WEIGHT -> weight.isBlank() to (Measure.WEIGHT.problem(weight, age, child.sex)?.blocking == true)
        Page.LENGTH -> length.isBlank() to (Measure.LENGTH.problem(length, age, child.sex)?.blocking == true)
        Page.ARM -> arm.isBlank() to (Measure.ARM.problem(arm, age, child.sex)?.blocking == true)
        Page.CHART -> false to false
    }

    fun onward(skip: Boolean) {
        asked = page
        when {
            (missing && !skip) || wrong -> haptics.reject()
            page != Page.CHART -> {
                // Everything left out: there is nothing to show or to keep.
                val next = pages[at + 1]
                if (next == Page.CHART && weight.isBlank() && length.isBlank()) onBack() else page = next
            }
            else -> { haptics.success(); onSave(Measured(on, Measure.WEIGHT.number(weight), Measure.LENGTH.number(length), if (reason != null) MeasurementInput.muacMm(arm) else null)) }
        }
    }
    fun back() { if (at > 0) page = pages[at - 1] else onBack() }
    BackHandler(at > 0) { back() }

    FormPage(::back, footer = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PoshanPrimaryButton(if (page == Page.CHART) stringResource(R.string.save) else tr("Next"), icon = if (page == Page.CHART) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward) { onward(false) }
            if (missing && page != Page.DAY) QuietButton(tr("I cannot measure now")) { onward(true) }
        }
    }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Capsules(pages.size, at)
            Gap(14)
            AnimatedContent(page, transitionSpec = {
                val way = if (targetState > initialState) 1 else -1
                (slideInHorizontally { way * it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -way * it / 4 } + fadeOut())
            }, label = "page") { shown ->
                val red = asked == shown && missing
                when (shown) {
                    Page.DAY -> Day(child, day, { day = it }, red, early)
                    Page.WEIGHT -> MeasureStep(Measure.WEIGHT, child.name, real, age, child.sex, weight, { weight = it }, red, start?.takeIf { it.weightKg != null }?.let { tr("Measured on {0}. Change it if it is different now.", shortDate(it.day)) })
                    Page.LENGTH -> MeasureStep(Measure.LENGTH, child.name, real, age, child.sex, length, { length = it }, red)
                    Page.ARM -> MeasureStep(Measure.ARM, child.name, real, age, child.sex, arm, { arm = it }, red, why(reason))
                    Page.CHART -> Charts(child, sessions, on, age, Measure.WEIGHT.number(weight), Measure.LENGTH.number(length))
                }
            }
        }
    }
}

@Composable
private fun why(reason: MuacTrigger.Reason?): String = when (reason) {
    MuacTrigger.Reason.BOTH_LOW -> tr("Weight and height are both low for this age. The arm shows whether the child needs care today.")
    MuacTrigger.Reason.HEIGHT -> tr("The height is very low for this age. The arm shows whether the child needs care today.")
    MuacTrigger.Reason.THIN -> tr("The weight is very low for this height. The arm shows whether the child needs care today.")
    else -> tr("The weight is very low for this age. The arm shows whether the child needs care today.")
}

@Composable
private fun Day(child: ChildProfile, day: Long?, onDay: (Long) -> Unit, missing: Boolean, early: Boolean) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    var picking by rememberSaveable { mutableStateOf(false) }
    SceneArt(R.drawable.guide_measure_height, 2, Modifier.fillMaxWidth().height(270.dp))
    Gap(14)
    Title(tr("When was {0} measured?", child.name))
    Gap(18)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Pick(tr("Today"), day == today()) { onDay(today()) }
        Pick(if (day == null || day == today()) tr("On an earlier day") else shortDate(day), day != null && day != today()) { picking = true }
    }
    if (missing) { Gap(14); PleaseAnswer(tr("Please choose one.")) }
    if (early) { Gap(14); PleaseAnswer(tr("That is before {0} was born. Please choose another day.", child.name)) }
    AnimatedVisibility(day != null && !early) {
        PoshanCard(Modifier.padding(top = 18.dp), container = MaterialTheme.colorScheme.primaryContainer) {
            Text(tr("{0} was {1} old on that day.", child.name, AgeCalculator.real(child, day ?: today())), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
    Gap(12)
    if (picking) BirthDatePicker(day?.let(LocalDate::ofEpochDay), onDismiss = { picking = false }) { onDay(it.toEpochDay()); picking = false }
}

/** The growth charts with everything measured so far and the new point on them. */
@Composable
private fun Charts(child: ChildProfile, sessions: List<AssessmentSession>, day: Long, age: Float, weight: Float?, length: Float?) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Title(tr("This is how {0} is growing", child.name))
    Under(AgeCalculator.real(child, day))
    Gap(18)
    val now = remember(child, day, weight, length) { child.copy(measurements = child.measurements + Measured(day, weight, length)) }
    for ((metric, value) in listOf(GrowthStandards.Metric.WEIGHT_FOR_AGE to weight, GrowthStandards.Metric.LENGTH_FOR_AGE to length, GrowthStandards.Metric.BMI_FOR_AGE to GrowthStandards.bmi(weight, length))) {
        if (value != null) GrowthChartCard(metric, child.sex, age, remember(now, sessions) { growthHistoryFor(metric, now, sessions) }, onOpen = {}, onOpenInfo = {}, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
    }
}
