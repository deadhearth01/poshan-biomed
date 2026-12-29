@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cake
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.growth.MeasurementInput
import com.teamposhan.biomed.text.shortDate
import com.teamposhan.biomed.text.today
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.ChildAvatarImage
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTextField
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import java.time.LocalDate
import java.util.UUID

private enum class Step { WHO, BIRTH, WEIGHT, LENGTH, HOME }

/**
 * A child, in a few short steps: who, how the birth was, weight and height, and for somebody who
 * looks after other people's children, whose child it is. What is needed and missing is said in
 * red when "Next" is pressed. The button is never grey, which would not say what it waits for.
 */
@Composable
fun ChildFormScreen(
    existing: ChildProfile?,
    createdBy: UserRole = UserRole.PARENT,
    parentName: String = "",
    parentMobile: String = "",
    village: String = "",
    /** A birthday that is there from the start; only tests give one. */
    birthday: Long? = null,
    onBack: () -> Unit = {},
    onSave: (ChildProfile) -> Unit,
) {
    // A parent has written these about themselves already.
    // A child who is there already is measured with the plus button, which keeps every number.
    val steps = remember { Step.entries.filter { when (it) { Step.WEIGHT, Step.LENGTH -> existing == null; Step.HOME -> existing != null || createdBy != UserRole.PARENT; else -> true } } }
    var at by rememberSaveable { mutableIntStateOf(0) }
    var asked by rememberSaveable { mutableIntStateOf(-1) }

    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    // Unset until chosen. A pre-filled date is easy to miss, and a wrong birth date silently
    // changes the questions, the growth scores and the vaccine schedule. The same goes for the rest.
    var born by rememberSaveable { mutableStateOf(existing?.dateOfBirthEpochDay ?: birthday) }
    var sex by rememberSaveable { mutableStateOf(existing?.sex) }
    var early by rememberSaveable { mutableStateOf(existing?.bornPremature) }
    var weeks by rememberSaveable { mutableStateOf(existing?.gestationalAgeWeeks) }
    var weight by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var parent by rememberSaveable { mutableStateOf(existing?.parentName ?: parentName) }
    var mobile by rememberSaveable { mutableStateOf(existing?.parentMobile ?: parentMobile) }
    var place by rememberSaveable { mutableStateOf(existing?.village ?: village) }

    val day = born ?: today()
    // A child born early is as big as its due date says, not as its birthday says. Compared by
    // the birthday, a healthy one was called very unusual.
    val months = (AgeCalculator.correctionState(early == true, weeks, day) as? AgeCalculator.CorrectionState.Applied)?.correctedMonths ?: AgeCalculator.chronologicalMonths(day)
    val curve = sex ?: Sex.OTHER

    val step = steps[at]
    val missing = when (step) {
        Step.WHO -> name.isBlank() || born == null
        Step.BIRTH -> sex == null || early == null || (early == true && weeks == null)
        Step.WEIGHT -> weight.isBlank() || Measure.WEIGHT.problem(weight, months, curve)?.blocking == true
        Step.LENGTH -> height.isBlank() || Measure.LENGTH.problem(height, months, curve)?.blocking == true
        Step.HOME -> false
    }
    val red = asked == at && missing
    val haptics = rememberAppHaptics()

    fun save() = onSave(
        // Copied from the existing record, so an edit keeps what this form does not show.
        // Building a new one erased the household answers on every edit.
        (existing ?: ChildProfile(id = UUID.randomUUID().toString(), name = "", dateOfBirthEpochDay = 0, sex = curve, createdByRole = createdBy)).copy(
            name = name.trim(), dateOfBirthEpochDay = day, sex = curve,
            bornPremature = early == true, gestationalAgeWeeks = weeks.takeIf { early == true },
            parentName = parent.trim(), parentMobile = mobile, village = place.trim(),
            baselineWeightKg = if (existing == null) MeasurementInput.number(weight) else existing.baselineWeightKg,
            baselineHeightCm = if (existing == null) MeasurementInput.number(height) else existing.baselineHeightCm,
        ),
    )
    fun next(later: Boolean = false) {
        asked = at
        if (missing && !later) haptics.reject() else if (at < steps.lastIndex) at++ else save()
    }
    fun back() { if (at > 0) at-- else onBack() }
    BackHandler(at > 0) { back() }

    FormPage(::back, footer = {
        val last = at == steps.lastIndex
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PoshanPrimaryButton(if (last) stringResource(R.string.save) else tr("Next"), icon = if (last) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward) { next() }
            if ((step == Step.WEIGHT && weight.isBlank()) || (step == Step.LENGTH && height.isBlank())) QuietButton(tr("I cannot measure now")) { next(later = true) }
        }
    }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Capsules(steps.size, at)
            Gap(18)
            AnimatedContent(step, transitionSpec = {
                val way = if (targetState > initialState) 1 else -1
                (slideInHorizontally { way * it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -way * it / 4 } + fadeOut())
            }, label = "step") { shown ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    when (shown) {
                        Step.WHO -> Who(name, { name = it }, born, { born = it }, sex, red)
                        Step.BIRTH -> Birth(name.trim(), sex, { sex = it }, early, { early = it; if (!it) weeks = null }, weeks, { weeks = it }, day, red)
                        Step.WEIGHT -> MeasureStep(Measure.WEIGHT, name.trim(), AgeCalculator.chronologicalMonths(day), months, curve, weight, { weight = it }, red && weight.isBlank())
                        Step.LENGTH -> MeasureStep(Measure.LENGTH, name.trim(), AgeCalculator.chronologicalMonths(day), months, curve, height, { height = it }, red && height.isBlank())
                        Step.HOME -> {
                            Title(tr("Whose child is {0}?", name.trim()))
                            Under(tr("So that you find the family again. You can leave this out."))
                            Gap(20)
                            PoshanTextField(parent, { parent = it }, stringResource(R.string.parent_caregiver))
                            Gap(14)
                            PoshanTextField(mobile, { mobile = it }, stringResource(R.string.mobile_number), prefix = "+91 ", keyboardType = KeyboardType.Phone, filter = ::digitsOfNumber)
                            Gap(14)
                            PoshanTextField(place, { place = it }, stringResource(R.string.village_area))
                            Gap(12)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Capsules(count: Int, at: Int) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    repeat(count) { i ->
        val width by animateDpAsState(if (i == at) 36.dp else 10.dp, label = "step")
        val colour by animateColorAsState(if (i <= at) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "step colour")
        Box(Modifier.width(width).height(10.dp).background(colour, CircleShape))
    }
}

// ------------------------------------------------------------------- name and birthday

@Composable
private fun Who(name: String, onName: (String) -> Unit, born: Long?, onBorn: (Long) -> Unit, sex: Sex?, red: Boolean) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    People(R.drawable.home_empty, ground(0xFFFFE2B0, 0xFF4A3510), emptyList(), Modifier.fillMaxWidth().height(190.dp))
    Gap(12)
    Title(tr("Who is the child?"))
    Gap(20)
    val noName = red && name.isBlank()
    PoshanTextField(name, onName, stringResource(R.string.child_name), isError = noName, supportingText = if (noName) tr("Please write the child's name.") else null)
    Gap(16)
    val noDay = red && born == null
    PoshanCard(
        onClick = { picking = true },
        modifier = if (noDay) Modifier.border(2.dp, c.error, MaterialTheme.shapes.large) else Modifier,
        container = if (born != null) c.primaryContainer else c.surfaceContainerHigh,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).background(Marigold, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.Cake, contentDescription = null, Modifier.size(26.dp), MarigoldInk) }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.date_of_birth), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                Text(if (born == null) tr("Tap to choose") else shortDate(born), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (born != null) Text(AgeCalculator.say(AgeCalculator.ageOn(born)), style = MaterialTheme.typography.titleMedium, color = c.primary)
            }
        }
    }
    if (noDay) Wrong(tr("Please choose the birthday."))
    Gap(12)
    if (picking) BirthDatePicker(born?.let(LocalDate::ofEpochDay), onDismiss = { picking = false }) { onBorn(it.toEpochDay()); picking = false }
}

@Composable
private fun Wrong(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(start = 16.dp, top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
)

// ------------------------------------------------------------------- the birth

/** Months of pregnancy are what families remember; the rules need weeks. */
private val EARLY = listOf(26 to "In the 6th month", 30 to "In the 7th month", 34 to "In the 8th month", 36 to "Early in the 9th month")

@Composable
private fun Birth(
    name: String, sex: Sex?, onSex: (Sex) -> Unit, early: Boolean?, onEarly: (Boolean) -> Unit, weeks: Int?, onWeeks: (Int) -> Unit, born: Long, red: Boolean,
) {
    Title(tr("About {0}", name))
    Gap(20)
    Question(tr("Is it a girl or a boy?"), red && sex == null)
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(12.dp)) {
        SexCard(Sex.FEMALE, stringResource(R.string.female), name, sex, Modifier.weight(1f), onSex)
        SexCard(Sex.MALE, stringResource(R.string.male), name, sex, Modifier.weight(1f), onSex)
    }
    Gap(10)
    Pick(stringResource(R.string.other), sex == Sex.OTHER) { onSex(Sex.OTHER) }

    Gap(26)
    Question(tr("Was {0} born early?", name), red && early == null)
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(12.dp)) {
        Pick(tr("No, on time"), early == false, Modifier.weight(1f)) { onEarly(false) }
        Pick(tr("Yes, early"), early == true, Modifier.weight(1f)) { onEarly(true) }
    }
    AnimatedVisibility(early == true) {
        Column {
            Gap(22)
            Question(tr("When was {0} born?", name), red && weeks == null)
            Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
                // The nearest one is shown as chosen, also after the weeks were set exactly.
                val near = weeks?.let { w -> EARLY.minByOrNull { kotlin.math.abs(it.first - w) }?.first }
                for ((w, text) in EARLY) Pick(tr(text), near == w) { onWeeks(w) }
            }
            if (weeks != null) {
                Gap(14)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("{0} weeks of pregnancy", weeks), style = MaterialTheme.typography.titleMedium)
                        Text(tr("Change it if you know it exactly."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalIconButton({ onWeeks((weeks - 1).coerceAtLeast(22)) }, Modifier.size(48.dp)) { Icon(Icons.Filled.Remove, tr("One week less")) }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalIconButton({ onWeeks((weeks + 1).coerceAtMost(AgeCalculator.PRETERM_THRESHOLD_WEEKS - 1)) }, Modifier.size(48.dp)) { Icon(Icons.Filled.Add, tr("One week more")) }
                }
                val shown = ChildProfile("", name, born, Sex.OTHER, bornPremature = true, gestationalAgeWeeks = weeks)
                Gap(12)
                PoshanCard(container = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        AgeCalculator.counted(shown)?.let { tr("{0} is {1} old. Because of the early birth, we compare with children of {2}.", name, AgeCalculator.real(shown), it) }
                            ?: tr("{0} is over two years old. From then on the early birth no longer changes anything.", name),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
    Gap(16)
}

@Composable
private fun Question(text: String, wrong: Boolean) = Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    if (wrong) Text(tr("Please choose one."), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun SexCard(value: Sex, label: String, name: String, chosen: Sex?, modifier: Modifier, onChoose: (Sex) -> Unit) {
    val c = MaterialTheme.colorScheme
    val on = chosen == value
    val haptics = rememberAppHaptics()
    val ground by animateColorAsState(if (on) c.primaryContainer else c.surfaceContainerHigh, label = "ground")
    Column(
        modifier.clip(MaterialTheme.shapes.extraLarge).background(ground).border(if (on) 3.dp else 0.dp, if (on) c.primary else Color.Transparent, MaterialTheme.shapes.extraLarge)
            .selectable(on, role = Role.RadioButton) { haptics.click(); onChoose(value) }.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ChildAvatarImage(childId = "", name = name, sex = value.name, ageMonths = 24f, size = 92)
        Text(label, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

/** One of a few answers, large enough for any finger. */
@Composable
internal fun Pick(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    val ground by animateColorAsState(if (on) c.primary else c.surfaceContainerHigh, label = "ground")
    Row(
        modifier.fillMaxWidth().clip(CircleShape).background(ground).selectable(on, role = Role.RadioButton) { haptics.click(); onClick() }.padding(horizontal = 20.dp, vertical = 16.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (on) { Icon(Icons.Filled.Check, contentDescription = null, Modifier.size(20.dp), c.onPrimary); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium, color = if (on) c.onPrimary else c.onSurface, textAlign = TextAlign.Center)
    }
}
