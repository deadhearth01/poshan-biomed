package com.teamposhan.biomed.text

import kotlin.math.abs
import kotlin.math.floor

/** With so many decimals, in the digits every report and chart uses, whatever the phone's language. */
fun Number.fixed(decimals: Int): String {
    val value = toDouble()
    if (value.isNaN() || value.isInfinite()) return "-"
    var unit = 1L
    repeat(decimals) { unit *= 10 }
    val scaled = floor(abs(value) * unit + 0.5 + 1e-9).toLong()
    val whole = "${scaled / unit}" + if (decimals > 0) "." + "${scaled % unit}".padStart(decimals, '0') else ""
    return if (value < 0 && scaled > 0) "-$whole" else whole
}

/** As [fixed], with a plus where there is no minus: how far something is from the usual. */
fun Number.signed(decimals: Int): String = fixed(decimals).let { if (it.startsWith("-")) it else "+$it" }

fun radians(degrees: Double): Double = degrees * kotlin.math.PI / 180

fun degrees(radians: Double): Double = radians * 180 / kotlin.math.PI
