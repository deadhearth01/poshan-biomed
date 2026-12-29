package com.teamposhan.biomed.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.Link
import com.teamposhan.biomed.photometer.Photometer
import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.photometer.UrineTest
import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.ConnectButton
import com.teamposhan.biomed.ui.components.ConnectByItself
import com.teamposhan.biomed.ui.components.LiveView
import com.teamposhan.biomed.ui.components.OldCode
import com.teamposhan.biomed.ui.components.Practice
import com.teamposhan.biomed.ui.components.DeviceLight
import com.teamposhan.biomed.ui.components.DeviceStanding
import com.teamposhan.biomed.ui.components.GuideArt
import com.teamposhan.biomed.ui.components.PermissionHint
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.TextLink
import com.teamposhan.biomed.ui.components.deviceArt
import com.teamposhan.biomed.ui.components.deviceSaid
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics

internal fun lampName(lamp: Lamp) = when (lamp) { Lamp.GREEN -> tr("Green light"); Lamp.YELLOW -> tr("Yellow light") }
internal val Lamp.colour get() = when (this) { Lamp.GREEN -> Color(0xFF00A56A); Lamp.YELLOW -> Color(0xFFFFC800) }
private val Lamp.ink get() = when (this) { Lamp.GREEN -> Color.White; Lamp.YELLOW -> Color(0xFF1D1700) }

/**
 * The urine test with the photometer, laid out like the drawer at the top: a tab for each light,
 * graph or numbers, a value measured anew when its row is touched, and one button for all of them.
 * The pictures of the steps are one touch away. What was measured stands below, with a tab for
 * each light.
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (on == null) PoshanCard { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { Away(link, photometer) } }
        else {
            Connected(on, photometer)
            OldCode(on)
            LiveView(on, photometer, test = true, saved = { test?.of(it) })
            Steps()
            Practice(photometer)
        }
        AnimatedVisibility(!test?.readings.isNullOrEmpty()) { if (test != null) UrineResult(test, onForget) }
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

/** How the tubes are filled and put in, for whoever does it for the first time. */
@Composable
private fun Steps() {
    var open by rememberSaveable { mutableStateOf(false) }
    PoshanCard(onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Show the steps"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 14.dp)) {
                HowTo(
                    listOf(
                        "device_fill_clear" to tr("Fill a clean tube with the clear liquid, about three quarters. Hold it by the top edges and wipe it dry."),
                        "device_put_clear" to tr("Put it straight into the device. No bubbles, no drops outside."),
                        "device_close_lid" to tr("Close the lid fully, and do not move the device until it is ready.") + " " + tr("Then touch I₀, with each light."),
                        "device_fill_sample" to tr("Fill the second tube with the urine sample, prepared as your laboratory says. Wipe the tube dry, and wash your hands afterwards."),
                        "device_put_sample" to tr("Put it straight into the device, the same way round as the clear tube.") + " " + tr("Then touch I, with each light."),
                    ),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- the pieces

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
