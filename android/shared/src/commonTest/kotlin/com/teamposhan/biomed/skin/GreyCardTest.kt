package com.teamposhan.biomed.skin

import com.teamposhan.biomed.domain.skin.SkinMeasurement
import com.teamposhan.biomed.domain.skin.SkinPatchSampler
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the grey card does for a reading: the same arm reads the same in every light. */
class GreyCardTest {
    private fun patch(r: Int, g: Int, b: Int, seed: Int) = Random(seed).let { any ->
        fun near(v: Int) = (v + any.nextInt(-6, 7)).coerceIn(0, 255)
        SkinPatchSampler.Patch(IntArray(2_500) { near(r) shl 16 or (near(g) shl 8) or near(b) }, null, 50, 50)
    }

    private fun shown(light: Double) = ((if (light <= 0.0031308) 12.92 * light else 1.055 * light.coerceAtMost(1.0).pow(1 / 2.4) - 0.055) * 255).roundToInt()
    private fun seen(share: List<Double>, by: List<Double>) = SkinPatchSampler.Patch(IntArray(400) { val (r, g, b) = share.zip(by) { a, l -> shown(a * l) }; r shl 16 or (g shl 8) or b }, null, 20, 20)

    @Test fun `half a stop and a yellow bulb change nothing`() {
        for (arm in listOf(listOf(0.42, 0.22, 0.15), listOf(0.25, 0.13, 0.08), listOf(0.11, 0.055, 0.035))) {
            fun read(by: List<Double>) = SkinMeasurement.from(seen(arm, by), seen(listOf(0.18, 0.18, 0.18), by).pixels).also { assertTrue(it.trustworthy, "$arm $by") }.reading.itaDegrees
            val real = read(listOf(1.0, 1.0, 1.0))
            for (strength in listOf(0.7, 0.85, 1.2, 1.4)) for (lamp in listOf(listOf(1.0, 1.0, 1.0), listOf(1.25, 1.0, 0.55), listOf(0.85, 1.0, 1.25)))
                // What is left comes from the 256 steps of a picture, which are coarse for dark skin.
                assertEquals(real, read(lamp.map { it * strength }), 3.0, "$arm $strength $lamp")
        }
    }

    @Test fun `without a card nothing is trusted`() {
        val arm = patch(176, 126, 98, 1)
        for ((r, g, b) in listOf(Triple(170, 120, 92), Triple(180, 40, 40), Triple(252, 252, 252), Triple(10, 10, 10)))
            assertFalse(SkinMeasurement.from(arm, patch(r, g, b, 2).pixels).trustworthy, "$r $g $b")
    }

    /** In good daylight the card is exactly grey. That used to count as no card at all. */
    @Test fun `a perfectly grey card is a card`() {
        val grey = SkinPatchSampler.Patch(IntArray(2_500) { 0x808080 }, null, 50, 50)
        assertTrue(SkinMeasurement.from(patch(176, 126, 98, 1), grey.pixels).trustworthy)
        assertTrue(SkinMeasurement.from(patch(110, 74, 56, 1), grey.pixels).trustworthy)
    }
}
