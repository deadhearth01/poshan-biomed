package com.teamposhan.biomed.domain.growth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasurementInputTest {
    @Test fun `accepts commas and Hindi or Telugu digits`() {
        assertEquals(9.5f, MeasurementInput.number("9,5"))
        assertEquals(9.5f, MeasurementInput.number("९.५"))
        assertEquals(138f, MeasurementInput.number("౧౩౮"))
        assertEquals(7f, MeasurementInput.number(" 7 "))
        assertNull(MeasurementInput.number(""))
        assertNull(MeasurementInput.number("abc"))
    }

    @Test fun `arm circumference typed in centimetres is understood`() {
        assertEquals(138f, MeasurementInput.muacMm("13.8"))
        assertEquals(138f, MeasurementInput.muacMm("138"))
        assertEquals(110f, MeasurementInput.muacMm("11"))
    }

    @Test fun `slips of the keyboard are caught and real children are not`() {
        fun w(kg: Float, age: Float) = MeasurementInput.weightProblem(kg, age)
        fun h(cm: Float, age: Float) = MeasurementInput.heightProblem(cm, age)
        assertTrue(w(95f, 12f) != null); assertTrue(w(0.95f, 12f) != null)
        assertTrue(h(7.5f, 12f) != null); assertTrue(h(750f, 12f) != null)
        // Severely malnourished and very heavy children must still be recordable.
        assertNull(w(5.5f, 12f)); assertNull(w(14f, 12f)); assertNull(w(2.0f, 0f)); assertNull(w(30f, 60f))
        assertNull(h(62f, 12f)); assertNull(h(120f, 60f)); assertNull(h(44f, 0f))
        assertTrue(MeasurementInput.muacProblem(40f) != null); assertNull(MeasurementInput.muacProblem(90f))
    }
}
