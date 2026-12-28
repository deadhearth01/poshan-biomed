package com.teamposhan.biomed.locale

import android.content.Context
import com.teamposhan.biomed.R
import com.teamposhan.biomed.text.Words

/** Loads the words table for the language a screen is shown in. */
object Phrases {

    private var tables = mutableMapOf<String, List<String>>()

    /** @param context one that carries the chosen language, such as an activity */
    fun load(context: Context) = use(context, context.getString(R.string.language_code))

    private fun use(context: Context, language: String) {
        val lines = if (language == "en") null else tables.getOrPut(language) {
            context.assets.open("words/$language.tsv").bufferedReader().use { it.readLines() }
        }
        Words.use(language, lines?.asSequence())
    }
}

/** Runs [make] with the words in English when [english], then puts the language back. */
fun <T> inLanguage(english: Boolean, make: () -> T): T = if (english) Words.inEnglish(make) else make()
