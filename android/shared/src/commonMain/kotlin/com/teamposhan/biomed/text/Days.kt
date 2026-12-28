package com.teamposhan.biomed.text

import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Days are counted from 1 January 1970, as `LocalDate.toEpochDay` does. */
const val DAY_MS = 86_400_000L

@OptIn(ExperimentalTime::class)
fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** The day it was here at [millis]. */
fun epochDayOf(millis: Long): Long = (millis + localOffsetMillis(millis)).floorDiv(DAY_MS)

fun today(): Long = epochDayOf(nowMillis())

/** How far this place's clock is from UTC at [atMillis]. */
expect fun localOffsetMillis(atMillis: Long): Long

/** "14 Oct 2025", with the month in the language on screen. */
expect fun shortDate(epochDay: Long): String
