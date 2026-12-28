package com.teamposhan.biomed.text

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** The shared replacements give what Java's own functions gave before. */
class JavaAgrees {
    @Test fun onNumbers() {
        val random = Random(1)
        repeat(20_000) {
            val x = (random.nextDouble() - 0.5) * 300
            val d = random.nextInt(0, 3)
            assertEquals(String.format(Locale.ROOT, "%.${d}f", x).replace(Regex("^-(0(\\.0+)?)$"), "$1"), x.fixed(d), "$x")
        }
    }

    @Test fun onTheDayInEveryPlace() {
        val usual = TimeZone.getDefault()
        try {
            for (zone in listOf("Asia/Kolkata", "America/Los_Angeles", "Pacific/Auckland", "UTC")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                val random = Random(2)
                repeat(2_000) {
                    val t = random.nextLong(0, 2_000_000_000_000)
                    assertEquals(Instant.ofEpochMilli(t).atZone(ZoneId.of(zone)).toLocalDate().toEpochDay(), epochDayOf(t), "$zone $t")
                }
                assertEquals(LocalDate.now().toEpochDay(), today())
            }
        } finally { TimeZone.setDefault(usual) }
    }
}
