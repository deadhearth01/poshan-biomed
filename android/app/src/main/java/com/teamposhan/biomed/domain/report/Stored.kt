package com.teamposhan.biomed.domain.report

import com.teamposhan.biomed.text.Words
import com.teamposhan.biomed.text.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 14 Oct 2025, with the month in the language on screen and the digits as on every form. */
fun shortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale(Words.language, "IN")).withDecimalStyle(java.time.format.DecimalStyle.STANDARD))

private val SKIN_TYPE = Regex("Skin type (\\w+) \\((.+)\\)")

/** A phrase that was kept in the record, in the language on screen. One kind carries the skin type. */
fun stored(phrase: String): String {
    val skin = SKIN_TYPE.matchEntire(phrase) ?: return tr(phrase)
    return tr("Skin type {0} ({1})", skin.groupValues[1], tr(skin.groupValues[2]))
}
