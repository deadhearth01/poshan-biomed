package com.teamposhan.biomed.text

import kotlin.test.Test
import kotlin.test.assertEquals

class NumbersTest {
    @Test fun numbersAreWrittenAsReportsNeedThem() {
        assertEquals("8.1", 8.1f.fixed(1))
        assertEquals("8.05", 8.05.fixed(2))
        assertEquals("113", 112.5f.fixed(0))
        assertEquals("-2.4", (-2.41f).fixed(1))
        assertEquals("0.0", (-0.04f).fixed(1))
        assertEquals("+0.0", (-0.04f).signed(1))
        assertEquals("+1.3", 1.3f.signed(1))
        assertEquals("-3.0", (-2.97f).signed(1))
        assertEquals("-", Float.NaN.fixed(1))
    }

    @Test fun daysAreCountedFromMidnightHere() {
        val noon = 20_000 * DAY_MS + DAY_MS / 2 - localOffsetMillis(20_000 * DAY_MS)
        assertEquals(20_000, epochDayOf(noon))
        assertEquals(20_001, epochDayOf(noon + DAY_MS))
    }
}
