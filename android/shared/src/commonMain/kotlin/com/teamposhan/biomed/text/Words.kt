package com.teamposhan.biomed.text

/**
 * The app's words in the language on screen.
 *
 * English stays in the code and is the key, so a question reads as itself where it is defined
 * and can never show as a missing name. Each other language is one table of two columns, English
 * and translation, which someone who speaks it can correct in a spreadsheet.
 */
object Words {

    private var table: Map<String, String> = emptyMap()

    /** The code of the language on screen: en, hi or te. */
    var language: String = "en"
        private set

    /** Called for a phrase the table lacks. English is shown; tests use this to find gaps. */
    var onMissing: (String) -> Unit = {}

    /** @param lines the table for [language], or null for English */
    fun use(language: String, lines: Sequence<String>?) {
        table = lines?.let(::read).orEmpty()
        this.language = language
    }

    /** Puts something together in English, whatever the screen shows: a report for a doctor, say. */
    fun <T> inEnglish(make: () -> T): T {
        val (shown, code) = table to language
        table = emptyMap()
        language = "en"
        try { return make() } finally { table = shown; language = code }
    }

    fun find(english: String): String =
        table[english] ?: english.also { if (language != "en" && it.any(Char::isLetter)) onMissing(it) }

    /** Tab between the columns; `\n` for a line break; blank lines and lines starting with # are skipped. */
    fun read(lines: Sequence<String>): Map<String, String> = buildMap {
        for (line in lines) {
            if (line.isBlank() || line.startsWith("#")) continue
            val tab = line.indexOf('\t')
            if (tab <= 0 || tab == line.lastIndex) continue
            put(line.substring(0, tab).replace("\\n", "\n"), line.substring(tab + 1).trim().replace("\\n", "\n"))
        }
    }
}

/** [english] in the language on screen, with {0}, {1}… replaced by [with]. */
fun tr(english: String, vararg with: Any?): String {
    var text = Words.find(english)
    with.forEachIndexed { i, value -> text = text.replace("{$i}", value.toString()) }
    return text
}
