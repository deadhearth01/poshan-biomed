package com.teamposhan.biomed.ui.screens.gaze

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.teamposhan.biomed.domain.attention.NameRecorder
import com.teamposhan.biomed.domain.attention.NameVoice
import com.teamposhan.biomed.gaze.NameKeys
import com.teamposhan.biomed.text.Words
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanTonalButton

/** How the phone will call the child, to be heard beforehand, and a way for a parent to do it in their own voice. */
@Composable
fun NameVoiceCard(childId: String, childName: String) {
    val context = LocalContext.current.applicationContext
    val name = remember(childName) { NameKeys.first(childName) }
    var version by remember { mutableIntStateOf(0) }
    var voice by remember { mutableStateOf<NameVoice?>(null) }
    var looked by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    val recorder = remember(childId) { NameRecorder(context, NameVoice.ownFile(context, childId)) }
    val player = remember { arrayOfNulls<MediaPlayer>(1) }
    DisposableEffect(Unit) { onDispose { recorder.stop(); player[0]?.release() } }
    LaunchedEffect(childId, version) { voice = NameVoice.find(context, childId, childName, Words.language); looked = true }

    fun play() {
        val v = voice ?: return
        player[0]?.release()
        player[0] = runCatching {
            MediaPlayer().apply {
                when (v) {
                    is NameVoice.InApp -> context.assets.openFd(v.path).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                    is NameVoice.Own -> setDataSource(v.file.path)
                    is NameVoice.Phone -> setDataSource(v.file.path)
                }
                prepare()
                start()
            }
        }.getOrNull()
    }
    fun finish() { recording = false; recorder.stop(); version++ }
    fun begin() { player[0]?.release(); player[0] = null; recording = recorder.start(::finish) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) begin() else refused = true }

    PoshanCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Calling {0}", name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                when {
                    recording -> tr("Call {0} now, as you do at home. Then touch Stop.", name)
                    voice is NameVoice.Own -> tr("When {0} looks away, the phone calls with your voice.", name)
                    voice != null -> tr("When {0} looks away, the phone calls the name. Your own voice works even better.", name)
                    looked -> tr("Record your voice, so the phone can call {0} when they look away.", name)
                    else -> tr("When {0} looks away, the phone calls the name. Your own voice works even better.", name)
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (voice != null && !recording) PoshanTonalButton(tr("Listen"), Modifier.weight(1f), icon = Icons.AutoMirrored.Filled.VolumeUp, onClick = ::play)
                PoshanTonalButton(
                    if (recording) tr("Stop") else if (voice is NameVoice.Own) tr("Record again") else tr("Record my voice"), Modifier.weight(1f),
                    icon = if (recording) Icons.Filled.Stop else Icons.Filled.Mic,
                    onClick = {
                        if (recording) finish()
                        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
                        else ask.launch(Manifest.permission.RECORD_AUDIO)
                    },
                )
            }
            Text(
                if (refused) tr("The phone may not use the microphone. You can allow it in the phone's settings.") else tr("The recording stays on this phone."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
