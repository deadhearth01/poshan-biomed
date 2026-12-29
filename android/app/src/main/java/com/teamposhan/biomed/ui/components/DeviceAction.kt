package com.teamposhan.biomed.ui.components

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.photometer.DeviceError
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.Link
import com.teamposhan.biomed.photometer.Photometer
import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics

/** The one photometer of the app, so that every page shows the same connection. */
val LocalPhotometer = staticCompositionLocalOf<Photometer?> { null }

@Composable
fun WithPhotometer(photometer: Photometer, content: @Composable () -> Unit) = CompositionLocalProvider(LocalPhotometer provides photometer, content = content)

/** Red without the device, amber while looking for it, green with it. The same two colours in light and dark, because the device itself is the thing meant. */
private val Away = Color(0xFFD93A32)
private val Looking = Color(0xFFF2A100)
private val Here = Color(0xFF1FA35B)

internal fun deviceSaid(link: Link): String = when (link) {
    is Link.On -> if (link.state.sensorOk) tr("Device connected") else tr("Device connected, but its sensor does not answer")
    Link.Searching -> tr("Looking for the device")
    is Link.Off -> tr("Device not connected")
}

/** The picture of the device for how it stands. */
internal fun deviceArt(link: Link) = when (link) { is Link.On -> "device_ready"; Link.Searching -> "device_find"; is Link.Off -> "device_off" }

/** The light that tells how it stands with the device. */
@Composable
fun DeviceLight(link: Link, modifier: Modifier = Modifier, size: Int = 11) {
    val colour by animateColorAsState(when (link) { is Link.On -> if (link.state.sensorOk) Here else Looking; Link.Searching -> Looking; is Link.Off -> Away }, label = "device")
    val beat = rememberInfiniteTransition(label = "looking").animateFloat(0.35f, 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "beat")
    Box(modifier.size(size.dp).background(colour.copy(alpha = if (link is Link.Searching) beat.value else 1f), CircleShape))
}

/** At the top of the main pages: the photometer, and whether it is connected. */
@Composable
fun DeviceAction() {
    val photometer = LocalPhotometer.current ?: return
    val link by photometer.link.collectAsState()
    var open by remember { mutableStateOf(false) }
    val haptics = rememberAppHaptics()
    val said = deviceSaid(link)
    IconButton(onClick = { haptics.tick(); open = true }, Modifier.semantics { contentDescription = said }) {
        Box {
            Icon(Icons.Filled.Science, null)
            val edge = MaterialTheme.colorScheme.surface
            Box(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-3).dp).background(edge, CircleShape).border(2.dp, edge, CircleShape).padding(2.dp)) { DeviceLight(link) }
        }
    }
    if (open) DeviceSheet(photometer) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceSheet(photometer: Photometer, onClose: () -> Unit) = ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    val link by photometer.link.collectAsState()
    val on = link as? Link.On
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(), Arrangement.spacedBy(14.dp)) {
        GuideArt(deviceArt(link), ratio = 1.5f, turn = 1)
        DeviceStanding(link)
        if (on != null) LiveValues(on)
        else if (link is Link.Off) {
            for (step in listOf(tr("Switch the photometer on."), tr("Keep it within a few steps of the phone."), tr("Only one phone can use it at a time."))) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(top = 9.dp).size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                Text(step, style = MaterialTheme.typography.bodyLarge)
            }
            PermissionHint(photometer)
        }
        ConnectButton(photometer, Modifier.fillMaxWidth())
        Practice(photometer)
        if (link is Link.Off) Story(photometer)
    }
}

/** With sample data: a made-up device for when there is no real one, and always told apart from it. */
@Composable
fun Practice(photometer: Photometer) {
    if (!photometer.canPractise) return
    val practising by photometer.practising.collectAsState()
    if (practising) InfoBanner(tr("This is a practice device. Its numbers are made up."))
    TextLink(if (practising) tr("Use the real device") else tr("No device here? Try it with a practice one")) { photometer.practise(!practising) }
}

/** What happened while connecting, for whoever helps. Folded away. */
@Composable
private fun Story(photometer: Photometer) {
    val story by photometer.story.collectAsState()
    if (story.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    TextLink(tr("What happened while connecting")) { open = !open }
    if (open) Text(story.joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Looks for the device by itself where it is needed, if it has been connected before and nothing has to be asked. */
@Composable
fun ConnectByItself(photometer: Photometer) {
    val context = LocalContext.current
    LaunchedEffect(photometer) {
        if (photometer.known && photometer.missingPermissions(context).isEmpty() && (photometer.link.value as? Link.Off)?.let { it.problem == null } == true) photometer.connect()
    }
}

/** What Android is about to ask, before it asks. */
@Composable
fun PermissionHint(photometer: Photometer) {
    val context = LocalContext.current
    if (photometer.missingPermissions(context).isEmpty()) return
    InfoBanner(
        if (Build.VERSION.SDK_INT >= 31) tr("Your phone will ask to find nearby devices. Touch Allow. It is used only for the photometer.")
        else tr("Your phone will ask for your location. Touch Allow: this phone needs it to find a device nearby. Your place is not recorded for this."),
    )
}

/** The newest numbers of the device, light by light. They change whenever it measures. */
@Composable
private fun LiveValues(on: Link.On) = Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp), Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (on.state.busy) tr("Measuring now") else tr("Live from the device"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        for (head in listOf("I₀", "I", "OD")) Text(head, Modifier.width(58.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    for (lamp in Lamp.entries) {
        val s = on.lamps[lamp]
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(if (lamp == Lamp.GREEN) Color(0xFF00A56A) else Color(0xFFFFC800), CircleShape))
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(if (lamp == Lamp.GREEN) tr("Green light") else tr("Yellow light"), style = MaterialTheme.typography.bodyLarge)
                Text("${s?.nmOf(lamp) ?: lamp.nm} nm", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            for (v in listOf(s?.clear?.fixed(0), s?.sample?.fixed(0), s?.density?.fixed(3))) Text(v ?: "–", Modifier.width(58.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
    Text(if (on.calibrated) tr("Calibrated and ready for a sample") else tr("Not calibrated yet. The urine test in part 3 leads you through it."), style = MaterialTheme.typography.bodyMedium, color = if (on.calibrated) Here else MaterialTheme.colorScheme.onSurfaceVariant)
    if (on.state.error != DeviceError.NONE) Text(on.state.error.said, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun DeviceStanding(link: Link) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    DeviceLight(link, size = 16)
    Column {
        Text(deviceSaid(link), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        (link as? Link.Off)?.problem?.let { Text(it.said, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Connects, asking for whatever Android wants first; or lets go of the device. */
@Composable
fun ConnectButton(photometer: Photometer, modifier: Modifier = Modifier) {
    val link by photometer.link.collectAsState()
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val switchOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // The page for Location gives no answer, so it is simply tried again.
        if (it.resultCode == Activity.RESULT_OK || (photometer.link.value as? Link.Off)?.problem == Link.Problem.LOCATION_OFF) photometer.connect()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { given ->
        refused = given.values.any { !it }
        photometer.connect()
    }
    val off = link as? Link.Off
    when {
        link is Link.On -> PoshanOutlinedButton(tr("Disconnect"), modifier, onClick = photometer::disconnect)
        link is Link.Searching -> PoshanTonalButton(tr("Stop looking"), modifier, icon = Icons.Filled.BluetoothSearching, onClick = photometer::disconnect)
        // After two refusals Android no longer asks, and only its settings can change it.
        off?.problem == Link.Problem.NO_PERMISSION && refused -> PoshanPrimaryButton(tr("Open the phone's settings"), modifier) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).apply { if (context.activity() == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        }
        off?.problem == Link.Problem.LOCATION_OFF -> PoshanPrimaryButton(tr("Turn Location on"), modifier) { runCatching { switchOn.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } }
        off?.problem == Link.Problem.BLUETOOTH_OFF -> PoshanPrimaryButton(tr("Turn Bluetooth on"), modifier) { runCatching { switchOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } }
        else -> PoshanPrimaryButton(tr("Connect the device"), modifier, icon = Icons.Filled.BluetoothConnected) {
            val missing = photometer.missingPermissions(context)
            if (missing.isNotEmpty()) ask.launch(missing) else photometer.connect()
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
