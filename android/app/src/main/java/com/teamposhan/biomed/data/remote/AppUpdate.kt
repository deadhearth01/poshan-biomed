package com.teamposhan.biomed.data.remote

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.teamposhan.biomed.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A version on the project's public release page that is newer than this app. */
data class Update(val version: String, val news: List<String>, val url: String, val bytes: Long, val sha256: String?)

/**
 * Looks on the release page for a newer version, fetches it, and hands it to Android, which asks
 * the person before it installs anything and refuses an app that is not signed by the same key.
 * The question to the page says nothing about the person or the phone.
 */
object AppUpdate {
    private const val PAGE = "https://api.github.com/repos/deadhearth01/poshan-biomed/releases/latest"

    /** Null when this app is the newest, or the page cannot be reached. */
    suspend fun look(): Update? = withContext(Dispatchers.IO) {
        runCatching {
            val ask = open(PAGE).apply { setRequestProperty("Accept", "application/vnd.github+json") }
            try { if (ask.responseCode == 200) read(ask.inputStream.bufferedReader().readText(), BuildConfig.VERSION_NAME) else null } finally { ask.disconnect() }
        }.getOrNull()
    }

    internal fun read(json: String, installed: String): Update? {
        val release = Json.parseToJsonElement(json).jsonObject
        val version = release["tag_name"]?.jsonPrimitive?.content?.removePrefix("v") ?: return null
        if (!newer(version, installed)) return null
        val app = release["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true } ?: return null
        return Update(
            version, news(release["body"]?.jsonPrimitive?.content.orEmpty()), app.getValue("browser_download_url").jsonPrimitive.content,
            app["size"]?.jsonPrimitive?.longOrNull ?: 0, app["digest"]?.jsonPrimitive?.content?.substringAfter("sha256:", "")?.ifEmpty { null },
        )
    }

    /** 0.9.0 is older than 0.10.0, which a comparison of letters gets wrong. */
    internal fun newer(version: String, than: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(version); val b = parts(than)
        for (i in 0 until maxOf(a.size, b.size)) { val by = (a.getOrElse(i) { 0 }).compareTo(b.getOrElse(i) { 0 }); if (by != 0) return by > 0 }
        return false
    }

    /** The points of the release text, without its signs. */
    internal fun news(text: String): List<String> = text.lines().map { it.trim() }.filter { it.startsWith("- ") || it.startsWith("* ") }
        .map { it.drop(2).replace("**", "").replace("`", "").replace(Regex("\\[([^]]*)]\\([^)]*\\)"), "$1").trim() }.filter { it.isNotEmpty() }.take(6)

    /** @param onShare how much of it is here, from 0 to 1 */
    suspend fun fetch(context: Context, update: Update, onShare: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val part = File(dir, "part")
        val sum = MessageDigest.getInstance("SHA-256")
        val from = open(update.url)
        try {
            if (from.responseCode != 200) throw IOException("${from.responseCode}")
            var got = 0L
            from.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n); sum.update(buffer, 0, n); got += n
                        if (update.bytes > 0) onShare((got.toFloat() / update.bytes).coerceAtMost(1f))
                    }
                }
            }
        } finally { from.disconnect() }
        // Half a file, or one that was changed on the way.
        if (update.sha256 != null && sum.digest().joinToString("") { "%02x".format(it) } != update.sha256.lowercase()) { part.delete(); throw IOException("not the file that was published") }
        File(dir, "Poshan-${update.version}.apk").also { part.renameTo(it) }
    }

    fun install(context: Context, app: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", app)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000; setRequestProperty("User-Agent", "Poshan") }
}
