package com.teamposhan.biomed.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.photometer.Calibration
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.Link
import com.teamposhan.biomed.photometer.Photometer
import com.teamposhan.biomed.photometer.Task
import com.teamposhan.biomed.photometer.Trouble
import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.photometer.UrineTest
import com.teamposhan.biomed.photometer.Work
import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.ConnectButton
import com.teamposhan.biomed.ui.components.ConnectByItself
import com.teamposhan.biomed.ui.components.OldCode
import com.teamposhan.biomed.ui.components.Practice
import com.teamposhan.biomed.ui.components.DeviceLight
import com.teamposhan.biomed.ui.components.DeviceSheet
import com.teamposhan.biomed.ui.components.DeviceStanding
import com.teamposhan.biomed.ui.components.GuideArt
import com.teamposhan.biomed.ui.components.PermissionHint
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.components.TextLink
import com.teamposhan.biomed.ui.components.deviceArt
import com.teamposhan.biomed.ui.components.deviceSaid
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.riskColors

internal fun lampName(lamp: Lamp) = when (lamp) { Lamp.GREEN -> tr("Green light"); Lamp.YELLOW -> tr("Yellow light") }
internal val Lamp.colour get() = when (this) { Lamp.GREEN -> Color(0xFF00A56A); Lamp.YELLOW -> Color(0xFFFFC800) }
private val Lamp.ink get() = when (this) { Lamp.GREEN -> Color.White; Lamp.YELLOW -> Color(0xFF1D1700) }

/** Where the family stands in the test. */
private enum class Phase { AWAY, ZERO, WORKING, SAMPLE }

/**
 * The urine test with the photometer, led step by step: connect, calibrate with the clear tube,
 * measure the sample. The device goes through both of its lights by itself each time, so each
 * tube is put in once. The result has a tab for each light.
 *
 * @param test what was measured for this child at this visit
 */
@Composable
fun UrineTestSection(photometer: Photometer, test: UrineTest?, onReadings: (List<UrineReading>) -> Unit, onForget: () -> Unit) {
    val link by photometer.link.collectAsState()
    val keep by rememberUpdatedState(onReadings)
    LaunchedEffect(photometer) { photometer.finished.collect { keep(it) } }
    val on = link as? Link.On
    ConnectByItself(photometer)
    val done = !test?.readings.isNullOrEmpty()
    val phase = when { on == null -> Phase.AWAY; on.work != null -> Phase.WORKING; !on.calibrated -> Phase.ZERO; else -> Phase.SAMPLE }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (on != null) {
            var watching by remember { mutableStateOf(false) }
            Connected(on, photometer)
            OldCode(on)
            TextLink(tr("See the live graph")) { watching = true }
            Practice(photometer)
            if (watching) DeviceSheet(photometer) { watching = false }
        }
        // A result is what they came for: it stands first, and measuring again below it.
        AnimatedVisibility(done && phase != Phase.WORKING) { if (test != null) UrineResult(test, onForget) }
        PoshanCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (on != null) Stages(when { phase == Phase.ZERO || on.work?.task == Task.CALIBRATE -> 0; on.work?.task == Task.MEASURE || !done -> 1; else -> 2 })
                AnimatedContent(phase, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "phase") { p ->
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        when (p) {
                            Phase.AWAY -> Away(link, photometer)
                            Phase.ZERO -> Zero(on?.trouble, photometer)
                            Phase.WORKING -> Working(on?.work)
                            Phase.SAMPLE -> Sample(on, done, photometer)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the steps

@Composable
private fun Away(link: Link, photometer: Photometer) {
    GuideArt(deviceArt(link), ratio = 1.5f, turn = 1)
    DeviceStanding(link)
    if (link is Link.Off) {
        Text(tr("The photometer shines light through a small tube of the baby's urine and measures how much comes through. The app finds it by itself: nothing has to be paired in the phone's settings."), style = MaterialTheme.typography.bodyLarge)
        PermissionHint(photometer)
    } else Text(tr("Keep the device switched on and close to the phone."), style = MaterialTheme.typography.bodyLarge)
    ConnectButton(photometer, Modifier.fillMaxWidth())
    Practice(photometer)
}

@Composable
private fun Zero(trouble: Trouble?, photometer: Photometer) {
    Heading(tr("First, calibrate"), tr("The device has to learn how bright its lights are through a tube of clear liquid. Every sample is compared with this."))
    HowTo(
        listOf(
            "device_fill_clear" to tr("Fill a clean tube with the clear liquid, about three quarters. Hold it by the top edges and wipe it dry."),
            "device_put_clear" to tr("Put it straight into the device. No bubbles, no drops outside."),
            "device_close_lid" to tr("Close the lid fully, and do not move the device until it is ready."),
        ),
    )
    Troubled(trouble)
    PoshanPrimaryButton(tr("Calibrate with the clear tube"), icon = Icons.Filled.Tune) { photometer.start(Task.CALIBRATE) }
}

@Composable
private fun Sample(on: Link.On?, done: Boolean, photometer: Photometer) {
    Ready(on)
    // Someone who has just done it needs no pictures of it, unless they ask.
    var steps by rememberSaveable(done) { mutableStateOf(!done) }
    if (steps) Heading(tr("Now the baby's sample"), tr("Take the clear tube out and put the sample in. Use the same kind of tube, the same way round."))
    if (steps) HowTo(
        listOf(
            "device_fill_sample" to tr("Fill the second tube with the urine sample, prepared as your laboratory says. Wipe the tube dry, and wash your hands afterwards."),
            "device_put_sample" to tr("Put it straight into the device, the same way round as the clear tube."),
            "device_close_lid" to tr("Close the lid fully, and do not move the device until it is ready."),
        ),
    )
    Troubled(on?.trouble)
    PoshanPrimaryButton(if (done) tr("Measure the sample again") else tr("Measure the sample"), icon = Icons.Filled.Science) { photometer.start(Task.MEASURE) }
    PoshanTonalButton(tr("Calibrate again")) { photometer.start(Task.CALIBRATE) }
    if (!steps) TextLink(tr("Show the steps")) { steps = true }
}

/** What the device is doing right now, in the colour of the light it is doing it with. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Working(work: Work?) {
    // Kept while the page fades to the next, so that it does not empty first.
    var last by remember { mutableStateOf(work) }
    if (work != null) last = work
    val w = last ?: return
    val ground by animateColorAsState(w.lamp.colour, label = "ground")
    val ink by animateColorAsState(w.lamp.ink, label = "ink")
    val share by animateFloatAsState((w.step + 0.6f) / w.steps, spring(stiffness = Spring.StiffnessVeryLow), label = "share")
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(ground).padding(horizontal = 24.dp, vertical = 28.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
    ) {
        LoadingIndicator(Modifier.size(96.dp), color = ink)
        Text(if (w.task == Task.CALIBRATE) tr("Calibrating") else tr("Measuring the sample"), color = ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(lampName(w.lamp) + ": " + when (w.doing) { Work.Doing.DARK -> tr("measuring the dark"); Work.Doing.LIGHT -> tr("measuring the light"); Work.Doing.CHECK -> tr("checking the zero") }, color = ink, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        LinearWavyProgressIndicator({ share }, Modifier.fillMaxWidth(), color = ink, trackColor = ink.copy(alpha = 0.25f))
    }
    Text(tr("Keep the lid closed and the device still. It takes about fifteen seconds."), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
}

// ---------------------------------------------------------------- the pieces

@Composable
private fun Heading(title: String, body: String) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The connected device in one line, and the way to let it go. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Connected(on: Link.On, photometer: Photometer) = Row(
    Modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.Science, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
    Text(deviceSaid(on), Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
    DeviceLight(on, size = 12)
    val letGo = tr("Disconnect")
    IconButton(onClick = { photometer.disconnect() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.semantics { contentDescription = letGo }) { Icon(Icons.Filled.LinkOff, null, tint = MaterialTheme.colorScheme.primary) }
}

/** Calibrate, measure, result: which is done and which comes. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Stages(now: Int) {
    val names = listOf(tr("Calibrate"), tr("Measure"), tr("Result"))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        names.forEachIndexed { i, name ->
            val ground by animateColorAsState(if (i <= now) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, label = "stage")
            val ink = if (i <= now) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (side in 0..1) {
                        if (side == 1) Box(Modifier.size(40.dp).background(ground, (if (i == now) MaterialShapes.Cookie9Sided else MaterialShapes.Circle).toShape()), Alignment.Center) {
                            if (i < now || now == 2 && i == 2) Icon(Icons.Filled.Check, null, Modifier.size(22.dp), ink) else Text("${i + 1}", color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        val shows = if (side == 0) i > 0 else i < names.lastIndex
                        val reached = if (side == 0) i <= now else i < now
                        Box(Modifier.weight(1f).height(4.dp).background(if (!shows) Color.Transparent else if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest))
                    }
                }
                Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = if (i == now) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
            }
        }
    }
}

/** The steps as pictures to swipe through, each with one sentence. */
@Composable
private fun HowTo(steps: List<Pair<String, String>>) {
    val pager = rememberPagerState { steps.size }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalPager(pager, pageSpacing = 12.dp, verticalAlignment = Alignment.Top) { i ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GuideArt(steps[i].first, ratio = 1.5f, turn = i)
                Text("${i + 1}. ${steps[i].second}", style = MaterialTheme.typography.titleMedium, minLines = 3)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in steps.indices) {
                val w by animateFloatAsState(if (i == pager.currentPage) 26f else 9f, label = "dot")
                Box(Modifier.size(w.dp, 9.dp).background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Troubled(trouble: Trouble?) {
    if (trouble == null) return
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.errorContainer).padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(c.error, MaterialShapes.Cookie7Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.PriorityHigh, null, Modifier.size(22.dp), c.onError) }
        Column {
            trouble.lamp?.let { Text(lampName(it), style = MaterialTheme.typography.labelLarge, color = c.onErrorContainer) }
            Text(trouble.said, style = MaterialTheme.typography.bodyLarge, color = c.onErrorContainer)
        }
    }
}

/** The zero is set: how bright each light is, and whether that is enough. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Ready(on: Link.On?) {
    val calibrations = on?.calibrations.orEmpty()
    val weak = calibrations.values.any { it.light == Calibration.Light.WEAK }
    val good = riskColors.low
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(good.copy(alpha = 0.12f)).padding(14.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(36.dp).background(good, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.Check, null, Modifier.size(20.dp), MaterialTheme.colorScheme.surface) }
            Text(tr("Calibrated. Good for the next half hour."), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        for (lamp in Lamp.entries) calibrations[lamp]?.let { Fact(lampName(it.lamp), "I₀ ${it.clear.fixed(0)}", lamp.colour) }
        if (weak) Text(tr("Little light comes through the clear tube, so the numbers will be less exact. Clean the tube and calibrate again."), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Fact(name: String, value: String, dot: Color? = null) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    if (dot != null) Box(Modifier.padding(end = 10.dp).size(12.dp).background(dot, CircleShape))
    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

// ---------------------------------------------------------------- the result

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UrineResult(test: UrineTest, onForget: (() -> Unit)? = null) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val haptics = rememberAppHaptics()
    PoshanCard {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(tr("Result of the urine test"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                Lamp.entries.forEachIndexed { i, lamp ->
                    ToggleButton(
                        checked = tab == i, onCheckedChange = { haptics.click(); tab = i }, modifier = Modifier.weight(1f).semantics { role = Role.Tab },
                        shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    ) {
                        Box(Modifier.padding(end = 8.dp).size(12.dp).background(lamp.colour, CircleShape))
                        Text(lampName(lamp), textAlign = TextAlign.Center)
                    }
                }
            }
            AnimatedContent(Lamp.entries[tab], transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lamp") { lamp ->
                val r = test.of(lamp)
                if (r == null) Text(tr("Not measured with this light."), style = MaterialTheme.typography.bodyLarge) else ReadingPage(r)
            }
            Text(tr("These numbers are kept as measured. What they mean for vitamin D has to be read from your laboratory's table."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (onForget != null) TextLink(tr("Delete this result"), onClick = onForget)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReadingPage(r: UrineReading) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    var grown by remember(r) { mutableStateOf(false) }
    LaunchedEffect(r) { grown = true }
    val share by animateFloatAsState(if (grown) (r.through / 100).coerceIn(0f, 1f) else 0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessVeryLow), label = "through")
    val ink = r.lamp.ink
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(r.lamp.colour).padding(20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(132.dp), Alignment.Center) {
            val stroke = with(LocalDensity.current) { Stroke(10.dp.toPx(), cap = StrokeCap.Round) }
            CircularWavyProgressIndicator({ share }, Modifier.size(132.dp), color = ink, trackColor = ink.copy(alpha = 0.22f), stroke = stroke, trackStroke = stroke, wavelength = 44.dp)
            Text("${r.through.fixed(0)}%", color = ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(tr("Light held back"), color = ink, style = MaterialTheme.typography.titleSmall)
            Text(r.density.fixed(3), color = ink, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
            Text("OD, ${r.nm} nm", color = ink, style = MaterialTheme.typography.titleSmall)
        }
    }
    Text(tr("{0} of the light comes through the sample. The clear tube is 100%.", "${r.through.fixed(1)}%"), style = MaterialTheme.typography.bodyLarge)
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 6.dp)) {
        val rows = listOf(tr("Clear tube") + " (I₀)" to r.clear.fixed(0), tr("Sample") + " (I)" to r.sample.fixed(0), tr("Wavelength") to "${r.nm} nm", tr("Amplification") to amplification(r.gain))
        rows.forEachIndexed { i, (name, value) ->
            Box(Modifier.padding(vertical = 10.dp)) { Fact(name, value) }
            if (i < rows.lastIndex) HorizontalDivider(Modifier.width(1000.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** The sensor numbers its gains from 0 for a half up to 10 for 512 times, doubling each time. */
internal fun amplification(gain: Int): String = if (gain <= 0) "× 0.5" else "× ${1 shl (gain - 1)}"
