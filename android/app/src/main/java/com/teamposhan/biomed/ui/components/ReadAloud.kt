package com.teamposhan.biomed.ui.components

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import java.util.Locale

/**
 * Reads the app aloud.
 *
 * An accessibility feature with a specific person in mind rather than a generic screen reader:
 * many caregivers read slowly or not at all, and consent, instructions and results are things
 * they are expected to act on. TalkBack exists, but only for someone who knows it and turned it
 * on.
 *
 * One engine serves the whole app, and only starts when someone first asks: each page used to
 * start its own, which cost most of a second every time and delayed opening the app.
 *
 * ## Making it not sound like a machine
 *
 * The robotic quality of Android speech is usually three defaults nobody changes:
 *
 *  1. **The wrong language.** The voice follows the script of the text. A Telugu voice reading an
 *     English sentence is noise, and so is the reverse. English is Indian English, not British.
 *  2. **The wrong voice within it.** The default is often the smallest one. [pickVoice] asks for
 *     the best voice that needs no network, which matters twice in a village without signal.
 *  3. **One long breath.** Text is read sentence by sentence with a short silence between.
 */
class Speaker(private val context: Context) {

    /** Whoever is being read for, or null when silent. */
    var reader by mutableStateOf<Any?>(null)
        private set

    /** A language this phone has no voice for, once one has been asked for. */
    var missing by mutableStateOf<Locale?>(null)

    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null

    fun read(reader: Any, text: String) {
        if (text.isBlank()) return
        this.reader = reader
        val tts = engine
        if (tts != null && ready) return say(tts, text)
        waiting = text
        if (tts == null) engine = TextToSpeech(context) { status ->
            // Posted, because a phone with no engine calls back before the constructor returns.
            main.post {
                ready = status == TextToSpeech.SUCCESS
                val started = engine
                val next = waiting
                waiting = null
                if (!ready || started == null) {
                    engine = null
                    this.reader = null
                    missing = next?.let(::localeOf)
                } else {
                    started.setOnUtteranceProgressListener(progress)
                    if (next != null && this.reader != null) say(started, next)
                }
            }
        }
    }

    /** Stops, if it is reading for [reader]. */
    fun stop(reader: Any) {
        if (this.reader !== reader) return
        waiting = null
        engine?.stop()
        this.reader = null
    }

    fun release() {
        engine?.stop()
        engine?.shutdown()
        engine = null
        ready = false
        reader = null
    }

    private fun say(tts: TextToSpeech, text: String) {
        tts.stop()
        val sentences = sentencesOf(text)
        var speaking: Locale? = null
        sentences.forEachIndexed { i, sentence ->
            val locale = localeOf(sentence)
            if (locale != speaking) {
                if (!use(tts, locale)) {
                    tts.stop()
                    reader = null
                    missing = locale
                    return
                }
                speaking = locale
            }
            tts.speak(sentence, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, if (i == sentences.lastIndex) LAST else "s$i")
            if (i < sentences.lastIndex) tts.playSilentUtterance(PAUSE_MS, TextToSpeech.QUEUE_ADD, "gap$i")
        }
    }

    private fun use(tts: TextToSpeech, locale: Locale): Boolean {
        val found = listOf(locale, Locale(locale.language)).any { runCatching { tts.setLanguage(it) }.getOrDefault(-2) >= TextToSpeech.LANG_AVAILABLE }
        if (!found) return false
        pickVoice(tts, locale)?.let { runCatching { tts.voice = it } }
        // Slightly slow and low: it is read by someone following along on the screen.
        tts.setSpeechRate(0.92f)
        tts.setPitch(0.96f)
        return true
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(id: String?) = Unit
        override fun onDone(id: String?) {
            if (id == LAST) main.post { reader = null }
        }

        @Deprecated("Required by the platform interface")
        override fun onError(id: String?) {
            main.post { reader = null }
        }
    }

    private companion object {
        const val LAST = "last"

        /** Long enough to hear as a full stop, short enough not to sound like a fault. */
        const val PAUSE_MS = 260L
    }
}

/** Sentences with their full stop. Crude on purpose: an early split only costs a short pause. */
internal fun sentencesOf(text: String): List<String> =
    text.split(Regex("(?<=[.!?\u0964])\\s+|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }

/** The language a sentence is written in, told by its script. */
internal fun localeOf(text: String): Locale = when {
    text.any { it in '\u0C00'..'\u0C7F' } -> Locale("te", "IN")
    text.any { it in '\u0900'..'\u097F' } -> Locale("hi", "IN")
    else -> Locale("en", "IN")
}

/** The best voice that works without a network, or null to leave the engine's own choice. */
private fun pickVoice(tts: TextToSpeech, locale: Locale): Voice? = runCatching {
    tts.voices
        ?.filter { voice ->
            voice.locale.language == locale.language &&
                (voice.locale.country.isEmpty() || voice.locale.country == locale.country) &&
                !voice.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty()
        }
        ?.maxWithOrNull(compareBy<Voice> { it.quality }.thenBy { if (it.locale.country == locale.country) 1 else 0 })
}.getOrNull()

val LocalSpeaker = compositionLocalOf<Speaker?> { null }

/** Makes one [Speaker] available to every page inside, and offers the voice when it is missing. */
@Composable
fun ProvideSpeaker(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val speaker = remember { Speaker(context.applicationContext) }
    DisposableEffect(speaker) { onDispose { speaker.release() } }
    CompositionLocalProvider(LocalSpeaker provides speaker, content = content)
    if (speaker.missing != null) {
        AlertDialog(
            onDismissRequest = { speaker.missing = null },
            title = { Text(tr("This phone has no voice for this language yet")) },
            text = { Text(tr("Download it once while you have internet. After that, reading aloud works offline too.")) },
            confirmButton = {
                TextButton(onClick = {
                    speaker.missing = null
                    runCatching { context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text(tr("Get the voice")) }
            },
            dismissButton = { TextButton(onClick = { speaker.missing = null }) { Text(tr("Not now")) } },
        )
    }
}

/**
 * Speaker button.
 *
 * [text] is asked for only when pressed: reading a whole page means putting together words that
 * do not exist as one value anywhere on it.
 */
@Composable
fun ReadAloudAction(text: () -> String, modifier: Modifier = Modifier) {
    val speaker = LocalSpeaker.current ?: return
    val haptics = rememberAppHaptics()
    val me = remember { Any() }
    val reading = speaker.reader === me
    // Otherwise the voice follows the reader to the next page.
    DisposableEffect(me) { onDispose { speaker.stop(me) } }
    IconButton(onClick = { haptics.tick(); if (reading) speaker.stop(me) else speaker.read(me, text()) }, modifier = modifier) {
        Icon(
            if (reading) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = if (reading) tr("Stop reading") else tr("Read aloud"),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}
