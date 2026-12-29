@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.remote.Update
import com.teamposhan.biomed.text.tr
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** "A new version is ready", what is new, and a button that fetches it. */
@Composable
fun UpdateDialog(update: Update, fetch: suspend (onShare: (Float) -> Unit) -> File, install: (File) -> Unit, onLater: () -> Unit) {
    var share by remember { mutableStateOf<Float?>(null) }
    var failed by remember { mutableStateOf(false) }
    var here by remember { mutableStateOf<File?>(null) }
    val scope = rememberCoroutineScope()
    fun get() {
        failed = false; share = 0f
        scope.launch {
            try { here = fetch { share = it }; share = null; here?.let(install) } catch (e: CancellationException) { throw e } catch (_: Exception) { share = null; failed = true }
        }
    }
    AlertDialog(
        onDismissRequest = { if (share == null) onLater() },
        icon = {
            Box(Modifier.size(72.dp).background(MaterialTheme.colorScheme.primary, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.SystemUpdate, contentDescription = null, Modifier.size(36.dp), MaterialTheme.colorScheme.onPrimary) }
        },
        title = { Text(tr("A new version of Poshan is ready"), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Text(tr("Version {0}. Your children and results stay as they are.", update.version), style = MaterialTheme.typography.bodyLarge)
                if (update.news.isNotEmpty()) Text(tr("What is new"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                for (line in update.news) Row { Text("•  "); Text(line, style = MaterialTheme.typography.bodyMedium) }
                share?.let { now ->
                    LinearWavyProgressIndicator({ now }, Modifier.fillMaxWidth().padding(top = 8.dp))
                    Text(tr("Downloading, {0}%", (now * 100).toInt()), style = MaterialTheme.typography.bodyMedium)
                }
                if (failed) Text(tr("That did not work. Please check the internet and try again."), color = MaterialTheme.colorScheme.error)
                if (here != null) Text(tr("Android now asks you whether to install it."), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { if (share == null) Button({ here?.let(install) ?: get() }) { Text(if (here != null) tr("Install") else if (failed) tr("Try again") else tr("Download"), style = MaterialTheme.typography.titleMedium) } },
        dismissButton = { if (share == null) TextButton(onLater) { Text(tr("Later"), style = MaterialTheme.typography.titleMedium) } },
    )
}
