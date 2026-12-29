package com.teamposhan.biomed.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.photometer.DeviceCommand
import com.teamposhan.biomed.photometer.DeviceError
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.Link
import com.teamposhan.biomed.photometer.Photometer
import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.photometer.UrineTest
import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.ConnectButton
import com.teamposhan.biomed.ui.components.DevicePicture
import com.teamposhan.biomed.ui.components.DeviceStanding
import com.teamposhan.biomed.ui.components.PermissionHint
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.components.TextLink

internal fun lampName(lamp: Lamp) = when (lamp) { Lamp.GREEN -> tr("Green light"); Lamp.YELLOW -> tr("Yellow light") }
private val Lamp.colour get() = when (this) { Lamp.GREEN -> Color(0xFF00A56A); Lamp.YELLOW -> Color(0xFFFFC800) }
private val Lamp.ink get() = when (this) { Lamp.GREEN -> Color.White; Lamp.YELLOW -> Color(0xFF1D1700) }

/**
 * The urine test with the photometer: one tab for each of its two lights. For each, the clear
 * tube is measured first and then the sample; the device works out how much light was held back.
 *
 * @param test what was measured for this child at this visit
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UrineTestSection(photometer: Photometer, test: UrineTest?, onReading: (UrineReading) -> Unit, onForget: () -> Unit) {
    val link by photometer.link.collectAsState()
    LaunchedEffect(photometer) { photometer.finished.collect(onReading) }
    val on = link as? Link.On
    // Outlives a lost connection, so that it comes back to where it was.
    var tab by rememberSaveable { mutableIntStateOf(0) }

    PoshanCard {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (on == null) DevicePicture(link)
            DeviceStanding(link)
            if (on == null) {
                Text(tr("The photometer shines light through a small tube of the baby's urine and measures how much comes through."), style = MaterialTheme.typography.bodyLarge)
                if (link is Link.Off) PermissionHint(photometer)
                ConnectButton(photometer, Modifier.fillMaxWidth())
            }
        }
    }
    if (on == null && test?.readings.isNullOrEmpty()) return

    val lamp = Lamp.entries[tab]
    // The device measures with the lamp that is chosen there, so the tab chooses it, and again
    // whenever the device is found on the other one: after a new connection it goes through both.
    LaunchedEffect(tab, on?.state?.lamp, on?.state?.busy) { if (on != null && !on.state.busy && on.state.lamp != lamp) photometer.ask(lamp.select) }

    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
        PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            Lamp.entries.forEachIndexed { i, l ->
                Tab(
                    selected = tab == i, onClick = { if (on?.state?.busy != true) tab = i },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(12.dp).background(l.colour, CircleShape))
                            Text(lampName(l), style = MaterialTheme.typography.titleSmall)
                        }
                    },
                )
            }
        }
        AnimatedContent(lamp, label = "lamp") { l -> LampPage(l, on, test?.of(l), photometer, onForget) }
        Text(
            tr("These numbers are kept as measured. What they mean for vitamin D has to be read from your laboratory's table."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LampPage(lamp: Lamp, on: Link.On?, kept: UrineReading?, photometer: Photometer, onForget: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Until the device has switched to this lamp, what it last said about it still holds.
    val state = on?.state?.takeIf { it.lamp == lamp } ?: on?.lamps?.get(lamp)
    val chosen = on?.state?.lamp == lamp
    val busy = on?.state?.busy == true
    val clear = if (on != null) state?.clear else kept?.clear
    // Only a sample measured for this child is shown; the device may still remember another's.
    val mine = kept?.takeIf { on == null || clear == null || it.clear == clear }

    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(lamp.colour).padding(20.dp).heightIn(min = 150.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        when {
            busy && chosen -> {
                CircularWavyProgressIndicator(Modifier.size(64.dp), color = lamp.ink, trackColor = lamp.ink.copy(alpha = 0.25f))
                Text(tr("Measuring. Keep the lid closed."), Modifier.padding(top = 14.dp), color = lamp.ink, style = MaterialTheme.typography.titleMedium)
            }
            mine != null -> {
                Text(tr("Light held back (OD)"), color = lamp.ink, style = MaterialTheme.typography.titleSmall)
                Text(mine.density.fixed(3), color = lamp.ink, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
                Text(tr("{0} of the light comes through", "${mine.through.fixed(1)}%"), color = lamp.ink, style = MaterialTheme.typography.titleMedium)
            }
            else -> Text(
                if (clear == null) tr("Step 1: put in the clear tube, close the lid and measure it.") else tr("Step 2: put in the tube with the baby's urine, close the lid and measure it."),
                color = lamp.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            )
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Value(tr("Clear tube"), "I₀", clear, Modifier.weight(1f))
        Value(tr("Sample"), "I", mine?.sample, Modifier.weight(1f))
        Value(tr("Wavelength"), "nm", (state?.nmOf(lamp) ?: kept?.nm ?: lamp.nm).toFloat(), Modifier.weight(1f))
    }
    if (on == null) return@Column

    val error = on.state.error
    if (chosen && !busy && error != DeviceError.NONE) Text(error.said, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
    else if (!on.state.sensorOk) Text(DeviceError.SENSOR.said, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
    val ready = chosen && !busy && on.state.sensorOk
    if (clear == null) PoshanPrimaryButton(tr("Measure the clear tube"), Modifier.fillMaxWidth(), enabled = ready) { photometer.ask(DeviceCommand.CLEAR_TUBE) } else {
        PoshanPrimaryButton(if (mine == null) tr("Measure the sample") else tr("Measure the sample again"), Modifier.fillMaxWidth(), enabled = ready) { photometer.ask(DeviceCommand.SAMPLE) }
        PoshanTonalButton(tr("Measure the clear tube again"), Modifier.fillMaxWidth(), enabled = ready) { photometer.ask(DeviceCommand.CLEAR_TUBE) }
        TextLink(tr("Clear all readings")) { if (!busy) { photometer.ask(DeviceCommand.FORGET); onForget() } }
    }
}

@Composable
private fun Value(name: String, sign: String, value: Float?, modifier: Modifier) = Column(modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp)) {
    Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value?.fixed(0) ?: "–", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Text(sign, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
