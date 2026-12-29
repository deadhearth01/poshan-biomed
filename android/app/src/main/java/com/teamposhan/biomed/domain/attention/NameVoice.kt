package com.teamposhan.biomed.domain.attention

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.teamposhan.biomed.gaze.NameKeys
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A voice that calls the child by name when they look away: a parent's own, if they recorded
 * it; else one of the natural voices in the app, for the names they know; else the phone's.
 */
sealed interface NameVoice {
    class Own(val file: File) : NameVoice
    class InApp(val path: String) : NameVoice
    class Phone(val file: File) : NameVoice

    companion object {
        /** Kept in the app's own folder, which no other app can read and the backup leaves out. */
        fun ownFile(context: Context, childId: String) = File(context.noBackupFilesDir, "names").apply { mkdirs() }.let { File(it, childId.filter(Char::isLetterOrDigit) + ".m4a") }

        suspend fun find(context: Context, childId: String, name: String, language: String): NameVoice? = withContext(Dispatchers.IO) {
            val own = ownFile(context, childId)
            if (own.length() > 500) return@withContext Own(own)
            // The Hindi voice says Indian names as they are said, whatever the screen is written in.
            val folder = if (language == "te") "te" else "hi"
            val known = runCatching { context.assets.open("names/names.txt").bufferedReader().useLines { NameKeys.find(name, it) } }.getOrNull()
            if (known != null) for (l in listOf(folder, "hi")) {
                val path = "names/$l/$known.ogg"
                if (runCatching { context.assets.openFd(path).close() }.isSuccess) return@withContext InApp(path)
            }
            spoken(context, NameKeys.first(name), language)?.let(::Phone)
        }

        /** By the phone's own voice; null where it has none for this language. */
        private suspend fun spoken(context: Context, name: String, language: String): File? {
            if (name.isBlank()) return null
            val file = File(File(context.cacheDir, "names").apply { mkdirs() }, "$language-${name.hashCode()}.wav")
            if (file.length() > 500) return file
            var voice: TextToSpeech? = null
            val done = runCatching {
                withTimeoutOrNull(6_000) {
                    suspendCancellableCoroutine { next ->
                        voice = TextToSpeech(context) { status ->
                            val v = voice
                            if (status != TextToSpeech.SUCCESS || v == null || v.setLanguage(Locale(language, "IN")) < TextToSpeech.LANG_AVAILABLE) { if (next.isActive) next.resume(false); return@TextToSpeech }
                            v.setSpeechRate(0.85f)
                            v.setPitch(1.1f)
                            v.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(id: String?) = Unit
                                override fun onDone(id: String?) { if (next.isActive) next.resume(true) }
                                @Deprecated("Deprecated in Java") override fun onError(id: String?) { if (next.isActive) next.resume(false) }
                            })
                            if (v.synthesizeToFile("$name!", Bundle(), file, "name") != TextToSpeech.SUCCESS && next.isActive) next.resume(false)
                        }
                    }
                }
            }.getOrNull() == true
            runCatching { voice?.shutdown() }
            return file.takeIf { done && it.length() > 500 }
        }
    }
}

/** Records a parent calling the name. Three seconds are plenty, and nothing else is ever recorded. */
class NameRecorder(private val context: Context, private val file: File) {
    private var recorder: MediaRecorder? = null
    private val fresh = File(file.path + ".new")

    fun start(onFull: () -> Unit): Boolean = runCatching {
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioSamplingRate(44_100)
        r.setAudioEncodingBitRate(96_000)
        r.setMaxDuration(3_000)
        r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onFull() }
        r.setOutputFile(fresh.path)
        r.prepare()
        r.start()
        recorder = r
    }.onFailure { recorder = null }.isSuccess

    /** True if there is now a recording. An earlier one is replaced only by one that worked. */
    fun stop(): Boolean {
        val r = recorder ?: return false
        recorder = null
        val kept = runCatching { r.stop() }.isSuccess && fresh.length() > 500
        runCatching { r.release() }
        return if (kept) { file.delete(); fresh.renameTo(file) } else { fresh.delete(); false }
    }
}
