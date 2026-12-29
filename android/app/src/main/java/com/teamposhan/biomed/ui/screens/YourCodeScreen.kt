@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.remote.KnownPhone
import com.teamposhan.biomed.text.epochDayOf
import com.teamposhan.biomed.text.shortDate
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Six digits that log the same person in on another phone. They are worked out here, so this
 * page is right without internet as well.
 *
 * @param ready whether this phone was logged in once; before that there is no code that opens anything
 * @param phones the person's phones, or null while there is no answer
 */
@Composable
fun YourCodeScreen(
    ready: Boolean,
    code: () -> String,
    secondsLeft: () -> Int,
    phones: suspend () -> List<KnownPhone>? = { null },
    onRemove: suspend (KnownPhone) -> Unit = {},
    onLogIn: () -> Unit = {},
    onBack: () -> Unit = {},
) = FormPage(onBack) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        People(R.drawable.login_code, ground(0xFFDDD8FA, 0xFF2F2A5E), emptyList(), Modifier.fillMaxWidth().height(200.dp))
        Spacer(Modifier.height(12.dp))
        Title(tr("Your code"))
        if (!ready) {
            Under(tr("Your code will be ready after you log in for the first time."))
            Spacer(Modifier.height(24.dp))
            PoshanPrimaryButton(tr("Log in"), icon = Icons.AutoMirrored.Filled.Login, onClick = onLogIn)
            return@Column
        }
        Under(tr("Use it to log in on another phone. It also works without internet."))
        Spacer(Modifier.height(24.dp))
        Digits(code, secondsLeft)
        Spacer(Modifier.height(20.dp))
        PoshanCard(container = MaterialTheme.colorScheme.errorContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, Modifier.size(26.dp), MaterialTheme.colorScheme.onErrorContainer)
                Spacer(Modifier.width(14.dp))
                Text(tr("Never tell it to anyone who calls you."), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
        Phones(phones, onRemove)
    }
}

@Composable
private fun Digits(code: () -> String, secondsLeft: () -> Int) {
    var shown by remember { mutableStateOf(code()) }
    var left by remember { mutableStateOf(secondsLeft()) }
    LaunchedEffect(Unit) { while (true) { shown = code(); left = secondsLeft(); delay(250) } }
    val c = MaterialTheme.colorScheme
    val share by animateFloatAsState(left / 30f, tween(400), label = "left")
    // Read out as six digits, not as a number in the hundreds of thousands, and not every second.
    val spoken = shown.toList().joinToString(" ")
    PoshanCard(Modifier.clearAndSetSemantics { contentDescription = spoken }, container = c.primaryContainer, shape = MaterialTheme.shapes.extraLarge) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            for (part in listOf(shown.take(3), shown.drop(3))) AnimatedContent(part, transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) }, label = "code") {
                Text(it, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
            }
            Box(Modifier.size(48.dp), Alignment.Center) {
                CircularWavyProgressIndicator({ share }, Modifier.size(48.dp))
                Text("$left", style = MaterialTheme.typography.labelLarge, color = c.onPrimaryContainer)
            }
        }
    }
}

@Composable
private fun Phones(load: suspend () -> List<KnownPhone>?, onRemove: suspend (KnownPhone) -> Unit) {
    var phones by remember { mutableStateOf<List<KnownPhone>?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { phones = load() }
    val list = phones ?: return
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp)) {
        Text(tr("My phones"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        for (phone in list) PoshanCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).background(Sky, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.PhoneAndroid, contentDescription = null, Modifier.size(24.dp), Color.White) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(phone.label.ifBlank { tr("A phone") }, style = MaterialTheme.typography.titleMedium)
                    Text(if (phone.isThis) tr("This phone") else tr("Last used on {0}", shortDate(epochDayOf(phone.lastSeen))), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!phone.isThis) TextButton({ scope.launch { onRemove(phone); phones = load() } }) { Text(tr("Remove"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
