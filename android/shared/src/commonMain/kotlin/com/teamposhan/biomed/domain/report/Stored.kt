package com.teamposhan.biomed.domain.report

import com.teamposhan.biomed.text.tr

private val SKIN_TYPE = Regex("Skin type (\\w+) \\((.+)\\)")

/** A phrase that was kept in the record, in the language on screen. One kind carries the skin type. */
fun stored(phrase: String): String {
    val skin = SKIN_TYPE.matchEntire(phrase) ?: return tr(phrase)
    return tr("Skin type {0} ({1})", skin.groupValues[1], tr(skin.groupValues[2]))
}
