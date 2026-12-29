package com.teamposhan.biomed.gaze

/** Finds a child's name among the recorded ones, however it is spelled. */
object NameKeys {
    /** "Asha Devi" is called "Asha". */
    fun first(name: String): String = name.trim().split(Regex("[\\s(.,]+")).firstOrNull { it.length > 1 }.orEmpty()

    /**
     * Spellings of one name come down to one key: Aasha, Asha; Karthik, Kartik; Pooja, Puja.
     * Names in other letters are left as they are and compared whole.
     */
    fun key(name: String): String {
        val s = first(name).lowercase()
        if (s.any { it !in 'a'..'z' }) return s
        return s.replace("aa", "a").replace("ee", "i").replace("oo", "u").replace("ou", "au").replace("ow", "au").replace("ph", "f").replace("w", "v").replace("ck", "k")
            .replace(Regex("([tdkgbjc])h"), "$1").replace(Regex("(.)\\1"), "$1").let { if (it.length > 3) it.removeSuffix("h") else it }
            .let { if (it.length > 2 && it.endsWith("y")) it.dropLast(1) + "i" else it }
    }

    /** @param lines "Asha,Aasha|आशा|ఆశ"; the first spelling, in small letters, names the recordings */
    fun find(name: String, lines: Sequence<String>): String? {
        val wanted = key(name)
        if (wanted.length < 2) return null
        return lines.map { it.split("|") }.firstOrNull { it.size == 3 && (it[0].split(",").any { n -> key(n) == wanted } || it[1] == wanted || it[2] == wanted) }?.first()?.substringBefore(",")?.lowercase()
    }
}
