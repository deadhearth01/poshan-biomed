package com.teamposhan.biomed.domain.risk

import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.skin.SkinType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VitaminDTest {

    private fun allYes(age: Float) =
        VitaminDCounselling.forAge(age).associate { it.id to ResponseType.YES_OBSERVED }

    private fun assess(
        age: Float,
        answers: Map<String, ResponseType>,
        skin: SkinType? = SkinType.VI,
        drops: ProphylaxisStatus = ProphylaxisStatus.NOT_GIVING,
        sun: Boolean? = false,
    ) = VitaminDRiskModel.assess(skin, answers, age, drops, sun)

    @Test fun `the worst case scores exactly its own maximum at every age`() {
        listOf(3f, 11.9f, 12f, 40f).forEach { age ->
            listOf(null, SkinType.VI).forEach { skin ->
                val r = assess(age, allYes(age), skin)
                assertEquals("age $age skin $skin", r.maxPoints, r.points)
                assertEquals(VitaminDRiskModel.Tier.HIGH, r.tier)
            }
        }
    }

    @Test fun `dark skin alone stays low when everything else is right`() =
        assertEquals(
            VitaminDRiskModel.Tier.LOW,
            assess(6f, emptyMap(), SkinType.VI, ProphylaxisStatus.GIVING_DAILY, true).tier,
        )

    @Test fun `drops only matter under one year`() {
        assertTrue(assess(6f, emptyMap()).present.any { it.id == "no_drops" })
        assertFalse(assess(13f, emptyMap()).present.any { it.id == "no_drops" })
        assertEquals(400, ProphylaxisAdvice.forAge(11.9f).dailyIu)
        assertNull(ProphylaxisAdvice.forAge(12f).dailyIu)
    }

    @Test fun `any rickets sign refers and a seizure is urgent`() {
        RicketsSign.entries.forEach { sign ->
            val r = RicketsScreenResult.evaluate(mapOf(sign.id to ResponseType.YES_OBSERVED))
            assertTrue(sign.name, r.refer)
            assertEquals(sign.name, sign == RicketsSign.SEIZURE, r.urgent)
        }
        assertFalse(RicketsScreenResult.evaluate(mapOf("rs_wrist" to ResponseType.NOT_YET)).refer)
    }

    @Test fun `skin type boundaries`() {
        assertEquals(SkinType.II, SkinType.fromIta(55.0))
        assertEquals(SkinType.I, SkinType.fromIta(55.1))
        assertEquals(SkinType.IV, SkinType.fromIta(10.1))
        assertEquals(SkinType.V, SkinType.fromIta(10.0))
        assertEquals(SkinType.VI, SkinType.fromIta(-30.0))
        assertNull(SkinType.fromIta(Double.NaN))
    }

    @Test fun `sun window depends on latitude and season`() {
        assertTrue(SunWindow.todayWindow(17.0, 172).available)
        assertFalse(SunWindow.todayWindow(34.0, 355).available)
    }
}
