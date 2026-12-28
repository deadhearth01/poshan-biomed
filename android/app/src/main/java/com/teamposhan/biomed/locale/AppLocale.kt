package com.teamposhan.biomed.locale

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/**
 * Per-app language using the official AndroidX API.
 *
 * `AppCompatDelegate.setApplicationLocales` applies the locale to the whole app,
 * recreates the running activities and — with the `autoStoreLocales` service declared in
 * the manifest — persists the choice on Android 12 and below. On Android 13+ the system
 * stores it and also exposes the choice in Settings → Apps → Poshan → Language.
 */
object AppLocale {

    const val ENGLISH = "en"
    const val HINDI = "hi"
    const val TELUGU = "te"

    val supported: List<Pair<String, String>> = listOf(
        ENGLISH to "English",
        HINDI to "हिन्दी",
        TELUGU to "తెలుగు",
    )

    fun apply(code: String) {
        val tag = code.ifBlank { ENGLISH }
        val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        if (current != tag) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
    }

    /** The language on screen: the one chosen here, else the phone's own when the app has it. */
    fun current(): String {
        val app = AppCompatDelegate.getApplicationLocales()
        val language = (if (app.isEmpty) LocaleListCompat.getAdjustedDefault() else app)[0]?.language
        return language.takeIf { code -> supported.any { it.first == code } } ?: ENGLISH
    }
}
