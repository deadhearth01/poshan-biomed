@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.teamposhan.biomed.ui.dev

import android.bluetooth.BluetoothManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.BuildConfig
import com.teamposhan.biomed.photometer.Link
import com.teamposhan.biomed.photometer.Trace
import com.teamposhan.biomed.photometer.Traced
import kotlinx.coroutines.delay

// English only, and not through tr(): nobody but the people who build the app sees this.

/** Everything about the connection to the photometer, and each step of it to be done by hand. */
@Composable
internal fun DeviceDebugSheet(device: Traced, onClose: () -> Unit) = ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) { DeviceDebug(device) }
}

@Composable
internal fun DeviceDebug(device: Traced) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val context = LocalContext.current
    val link by device.link.collectAsState()
    val trace by device.trace.collectAsState()
    val on = link as? Link.On
    var said by remember { mutableStateOf<String?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { device.connect() }
    LaunchedEffect(on != null) { while (on != null) { device.readSignal(); delay(2_000) } }

    Text("Photometer connection", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Column { for ((name, value) in facts(context, device, link, trace)) Fact(name, value) }

    Part("Connection")
    Chips(
        "Connect" to { val missing = device.missingPermissions(context); if (missing.isEmpty()) device.connect() else ask.launch(missing) },
        "Disconnect" to { device.disconnect() },
        "Connect afresh" to { device.connectAfresh() },
        "Cut it, to test" to { device.drop() },
    )
    Part("Send a command")
    Chips(*COMMANDS.map { (command, what) -> "$command  $what" to { said = if (device.send(command)) null else if (on == null) "Not connected." else "A measurement is running. Wait until it is done." } }.toTypedArray())
    Text(said ?: "i0 and r end the calibration of the app.", style = MaterialTheme.typography.bodySmall, color = if (said == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)

    Part("Nearby")
    Chips((if (trace.looking) "Looking…" else "Look around") to { device.lookAround() })
    for (it in trace.nearby.take(12)) Fact(if (it.ours) "${it.name}  ✓" else it.name, "${it.signal} dBm")

    Part("Log")
    Chips(
        "Copy" to { (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Photometer", report(context, device, link, trace))); said = null },
        "Share" to { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report(context, device, link, trace)), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        "Clear" to { device.clearLog() },
    )
    SelectionContainer {
        // The newest at the top, where one looks.
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp)) {
            if (trace.log.isEmpty()) item { Text("Nothing yet.", style = MaterialTheme.typography.bodySmall) }
            items(trace.log.asReversed()) { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
        }
    }
}

private val COMMANDS = listOf("1" to "green lamp", "2" to "yellow lamp", "i0" to "clear tube", "i" to "sample", "r" to "forget readings")

@Composable
private fun Part(name: String) { HorizontalDivider(); Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

@Composable
private fun Chips(vararg chips: Pair<String, () -> Unit>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((name, act) in chips) AssistChip(onClick = act, label = { Text(name) }) }

@Composable
private fun Fact(name: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.spacedBy(12.dp)) {
    Text(name, Modifier.weight(0.8f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
}

internal fun facts(context: Context, device: Traced, link: Link, trace: Trace): List<Pair<String, String>> = buildList {
    val on = link as? Link.On
    add("State" to when (link) { is Link.On -> if (link.work != null) "Connected, ${link.work!!.task.name.lowercase()} ${link.work!!.step + 1}/${link.work!!.steps}" else "Connected"; Link.Searching -> "Looking for it"; is Link.Off -> "Not connected" + (link.problem?.let { " ($it)" } ?: "") })
    val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    add("Bluetooth" to when { adapter == null -> "none in this phone"; adapter.isEnabled -> "on"; else -> "off" })
    add("Permission" to if (device.missingPermissions(context).isEmpty()) "given" else "missing")
    add("Signal" to (trace.signal?.let { "$it dBm, " + when { it > -60 -> "strong"; it > -80 -> "fair"; else -> "weak" } } ?: "–"))
    if (on != null) {
        add("Device code" to if (on.state.outdated) "OLD: ${on.state.nm.joinToString("/")} nm" else "current: ${on.state.nm.joinToString("/")} nm")
        add("Sensor" to if (on.state.sensorOk) "answers" else "missing")
        add("Lamp" to (on.state.lamp?.let { "${it.channel}, ${it.name.lowercase()}" } ?: "none chosen"))
        add("I₀ / I / OD" to listOf(on.state.clear, on.state.sample, on.state.density).joinToString(" / ") { it?.toString() ?: "–" })
        add("Gain, error" to "${on.state.gain}, ${on.state.error}")
        add("Calibrated" to if (on.calibrated) "yes" else "no")
    }
    add("Last command" to trace.lastCommand.ifEmpty { "–" } + (trace.tookMs?.let { ", answered in $it ms" } ?: ""))
    add("Messages, times lost" to "${trace.messages}, ${trace.lost}")
    if (trace.lastMessage.isNotEmpty()) add("Last message" to trace.lastMessage)
}

/** For sending to whoever looks into it: the device and the phone, nothing about a child or other devices nearby. */
internal fun report(context: Context, device: Traced, link: Link, trace: Trace) = buildString {
    appendLine("Poshan ${BuildConfig.VERSION_NAME}, ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
    facts(context, device, link, trace).forEach { (name, value) -> appendLine("$name: $value") }
    appendLine()
    trace.log.forEach(::appendLine)
}
