package com.teamposhan.biomed.skin

import com.teamposhan.biomed.domain.skin.SkinMeasurement
import com.teamposhan.biomed.domain.skin.SkinPatchSampler
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The phone does not have to be turned: the card is found in whichever box it lies. */
class EitherWayTest {
    private fun patch(r: Int, g: Int, b: Int, seed: Int) = Random(seed).let { any ->
        fun near(v: Int) = (v + any.nextInt(-6, 7)).coerceIn(0, 255)
        SkinPatchSampler.Patch(IntArray(2_500) { near(r) shl 16 or (near(g) shl 8) or near(b) }, null, 50, 50)
    }

    // Fair, brown and dark skin, in daylight, under a yellow bulb and under a bluish tube.
    private val skins = listOf(Triple(224, 180, 155), Triple(176, 126, 98), Triple(110, 74, 56))
    private val lights = listOf(Triple(1.0, 1.0, 1.0), Triple(1.1, 0.98, 0.74), Triple(0.9, 1.0, 1.1))

    @Test fun `card left or right gives the same angle`() {
        for ((s, skin) in skins.withIndex()) for ((l, light) in lights.withIndex()) {
            fun lit(c: Triple<Int, Int, Int>, seed: Int) = patch((c.first * light.first).toInt().coerceAtMost(250), (c.second * light.second).toInt(), (c.third * light.third).toInt(), seed)
            val arm = lit(skin, 10 * s + l)
            val card = lit(Triple(128, 128, 128), 100 + l)
            val cardRight = SkinMeasurement.eitherWay(arm, card)
            val cardLeft = SkinMeasurement.eitherWay(card, arm)
            val which = "skin $s light $l"
            assertFalse(cardRight.cardOnLeft, which); assertTrue(cardLeft.cardOnLeft, which)
            assertTrue(cardLeft.usedCard, which)
            assertEquals(cardRight.reading.itaDegrees, cardLeft.reading.itaDegrees, which)
        }
    }

    @Test fun `without a card nothing is trusted`() {
        val arm = patch(176, 126, 98, 1)
        for ((r, g, b) in listOf(Triple(170, 120, 92), Triple(180, 40, 40), Triple(252, 252, 252), Triple(10, 10, 10)))
            assertFalse(SkinMeasurement.eitherWay(arm, patch(r, g, b, 2)).trustworthy, "$r $g $b")
    }

    /** In good daylight the card is exactly grey. That used to count as no card at all. */
    @Test fun `a perfectly grey card is a card`() {
        val grey = SkinPatchSampler.Patch(IntArray(2_500) { 0x808080 }, null, 50, 50)
        assertTrue(SkinMeasurement.eitherWay(patch(176, 126, 98, 1), grey).trustworthy)
        assertTrue(SkinMeasurement.eitherWay(grey, patch(110, 74, 56, 1)).trustworthy)
    }
}
