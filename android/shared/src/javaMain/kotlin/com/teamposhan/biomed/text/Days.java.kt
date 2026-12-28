package com.teamposhan.biomed.text

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale
import java.util.TimeZone

actual fun localOffsetMillis(atMillis: Long): Long = TimeZone.getDefault().getOffset(atMillis).toLong()

actual fun shortDate(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale(Words.language, "IN")).withDecimalStyle(DecimalStyle.STANDARD))
