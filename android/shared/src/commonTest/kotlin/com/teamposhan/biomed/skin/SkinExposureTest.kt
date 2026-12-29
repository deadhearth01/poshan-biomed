package com.teamposhan.biomed.skin

import com.teamposhan.biomed.domain.skin.SkinExposure
import com.teamposhan.biomed.domain.skin.SkinExposure.Light
import com.teamposhan.biomed.domain.skin.SkinExposure.Order
import com.teamposhan.biomed.domain.skin.SkinMeasurement
import com.teamposhan.biomed.domain.skin.SkinPatchSampler
import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A camera whose brightness changes three pictures after it is asked to, over an arm and a grey card. */
class SkinExposureTest {
    private class Camera(val scene: Double, val reach: Int, val seed: Int = 1) {
        var step = 0
        private val coming = ArrayDeque(listOf(0, 0, 0))
        private val any = Random(seed)
        fun patch(r: Double, g: Double, b: Double): SkinPatchSampler.Patch {
            val light = scene * 2.0.pow(coming.first() * 0.5)
            fun shown(share: Double): Int { val v = (share * light).coerceIn(0.0, 1.0); val s = if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1 / 2.4) - 0.055; return (s * 255 + any.nextInt(-3, 4)).toInt().coerceIn(0, 255) }
            return SkinPatchSampler.Patch(IntArray(900) { shown(r) shl 16 or (shown(g) shl 8) or shown(b) }, null, 30, 30)
        }
        fun obey(o: Order) { if (o == Order.DARKER) step--; if (o == Order.BRIGHTER) step++; coming.removeFirst(); coming.addLast(step) }
    }

    /** Pictures until the brightness is held, and the last measurement. */
    private fun play(camera: Camera, pictures: Int = 200, arm: Triple<Double, Double, Double> = ARM, exposure: SkinExposure = SkinExposure()): Pair<SkinExposure, SkinMeasurement?> {
        var held: SkinMeasurement? = null
        repeat(pictures) {
            val skin = camera.patch(arm.first, arm.second, arm.third); val card = camera.patch(0.18, 0.18, 0.18)
            val m = SkinMeasurement.from(skin, card.pixels)
            camera.obey(exposure.next(m.cardPatch?.takeIf { m.usedCard }?.let { (it.r + it.g + it.b) / 3 }, m.skinPatch.usable, SkinExposure.glare(skin.pixels, card.pixels), camera.step > -camera.reach, camera.step < camera.reach))
            if (exposure.held) held = m
        }
        return exposure to held
    }

    private companion object {
        val ARM = Triple(0.42, 0.22, 0.15)
        val FAIR = Triple(0.68, 0.46, 0.36)
        val DARK = Triple(0.11, 0.055, 0.035)
    }

    @Test fun `a washed out picture is made darker until nothing is cut off`() {
        for (arm in listOf(ARM, FAIR, DARK)) for (scene in listOf(0.35, 0.7, 1.0, 1.8, 3.5)) {
            val (exposure, m) = play(Camera(scene, reach = 4), arm = arm)
            assertTrue(exposure.held && exposure.light == Light.GOOD, "scene $scene")
            assertTrue(m!!.cardPatch!!.g in SkinExposure.CARD_HELD && m.trustworthy, "scene $scene card ${m.cardPatch!!.g}")
        }
    }

    @Test fun `the same arm reads the same in dim and in strong light`() {
        for (arm in listOf(ARM, FAIR, DARK)) {
            val angles = listOf(0.4, 0.8, 1.0, 1.6, 3.0).map { play(Camera(it, reach = 4), arm = arm).second!!.reading.itaDegrees }
            assertTrue(angles.max() - angles.min() < 5.0, "$angles")
        }
    }

    @Test fun `where the camera can do no more it says so and holds nothing`() {
        val (bright, none) = play(Camera(12.0, reach = 1))
        assertEquals(Light.TOO_BRIGHT, bright.light); assertTrue(!bright.held && none == null)
        val (dark, _) = play(Camera(0.05, reach = 1)); assertEquals(Light.TOO_DARK, dark.light); assertTrue(!dark.held)
        // A camera without any steps still measures when the light is fair.
        assertTrue(play(Camera(1.25, reach = 0)).first.held)
    }

    @Test fun `held, a flicker changes nothing and new light begins anew`() {
        val exposure = SkinExposure()
        play(Camera(1.0, reach = 4), exposure = exposure); assertTrue(exposure.held)
        repeat(5) { assertEquals(Order.WAIT, exposure.next(230, true, 0.5f, true, true)) }
        assertEquals(Order.WAIT, exposure.next(118, true, 0f, true, true)); assertTrue(exposure.held)
        val orders = List(10) { exposure.next(230, true, 0.5f, true, true) }
        assertEquals(Order.RELEASE, orders.last()); assertTrue(!exposure.held)
        assertNotNull(play(Camera(2.5, reach = 4), exposure = exposure).second)
    }

    @Test fun `nothing is held before the arm and the card are there`() {
        val exposure = SkinExposure()
        repeat(60) { assertTrue(exposure.next(null, false, 0f, true, true) == Order.WAIT) }
        repeat(60) { assertTrue(exposure.next(118, false, 0f, true, true) == Order.WAIT) }
        assertTrue(!exposure.held && abs(SkinExposure.glare(IntArray(4) { 0xFFFFFF }, IntArray(4)) - 0.5f) < 1e-6f)
    }
}
