package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.gaze.ScreenPoint
import com.teamposhan.biomed.gaze.Side
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class StageTest {
    @Test fun `every scene can be drawn from beginning to end`() {
        val out = System.getenv("POSHAN_SHOTS")
        val scenes = listOf(
            Scene.Choice(Scene.Company.ONE_CHILD, Side.LEFT), Scene.Choice(Scene.Company.TOGETHER, Side.RIGHT), Scene.Talk(Side.LEFT),
            Scene.Cue(Side.RIGHT, 2), Scene.Cue(Side.LEFT, 1), Scene.Shift(Side.RIGHT), Scene.NameCall(0), Scene.Dance(), Scene.Glide(),
        ) + (0..5).map { Scene.Point(it, ScreenPoint(0.5, 0.5)) }
        for ((n, scene) in scenes.withIndex()) for (k in 0..3) {
            val t = scene.durationMs * (2 * k + 1) / 8
            val b = shootScene(scene, t, 600, 272)
            if (out != null) File(out, "s%02d_%d.png".format(n, k)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun `the loose figures are where the eyes are measured against`() {
        val out = System.getenv("POSHAN_SHOTS")
        val figures = com.teamposhan.biomed.ui.stimulus.Figures.load(org.robolectric.RuntimeEnvironment.getApplication(), small = false)!!
        val w = 800
        val h = 360
        fun pixels(scene: Scene, t: Long) = IntArray(w * h).also { shootFigures(figures, scene, t, w, h).getPixels(it, 0, w, 0, 0, w, h) }
        val meadow = pixels(Scene.Shift(Side.LEFT), 0) // changed below only where a figure is
        fun middle(scene: Scene, t: Long): Pair<Double, Double> {
            val p = pixels(scene, t)
            var x = 0.0; var y = 0.0; var n = 0
            val bare = pixels(Scene.Point(scene.let { (it as? Scene.Point)?.id ?: 0 }, ScreenPoint(-3.0, -3.0)), t)
            for (i in p.indices) if (p[i] != bare[i]) { x += i % w; y += i / w; n++ }
            org.junit.Assert.assertTrue("$scene is seen", n > 300)
            return x / n / w to y / n / h
        }
        org.junit.Assert.assertTrue(meadow.toSet().size > 100)
        for (p in com.teamposhan.biomed.gaze.SessionPlan.points.withIndex()) {
            val at = p.value
            if (at.x < 0.1 || at.x > 0.9 || at.y < 0.2 || at.y > 0.8) continue // partly off the edge, so its middle says nothing
            val (x, y) = middle(Scene.Point(p.index, at), 1_900)
            org.junit.Assert.assertEquals("point ${p.index} across", at.x, x, 0.03)
            org.junit.Assert.assertEquals("point ${p.index} down", at.y, y, 0.09)
        }
        val glide = Scene.Glide()
        for (t in listOf(1_500L, 4_000L, 7_000L)) org.junit.Assert.assertEquals(glide.at(t).x, middle(glide, t).first, 0.03)
        val shown = listOf(Scene.Point(1, ScreenPoint(0.24, 0.3)) to 300L, Scene.Point(4, ScreenPoint(0.76, 0.7)) to 1_900L) + (0..5).map { Scene.Getter(it) to 900L } +
            listOf(glide to 2_000L, Scene.Shift(Side.LEFT) to 1_000L, Scene.Shift(Side.LEFT) to 2_600L, Scene.Shift(Side.RIGHT) to 3_000L)
        if (out != null) shown.forEachIndexed { i, (s, t) -> File(out, "fig%02d.png".format(i)).outputStream().use { shootFigures(figures, s, t, w, h).compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun `a film fills the stage and keeps what matters in sight`() {
        assertScale(2.2222f, 1f, 1f); assertScale(2.4f, 1f, 1.08f); assertScale(1.7778f, 1.25f, 1f)
        // The toys stand 0.33 from the middle and are 0.07 wide; on the narrowest stage they must still be there.
        org.junit.Assert.assertTrue((0.33f + 0.03f) * com.teamposhan.biomed.ui.stimulus.fillScale(1.7778f, 1f).first < 0.5f)
    }

    private fun assertScale(shape: Float, across: Float, down: Float) {
        val (x, y) = com.teamposhan.biomed.ui.stimulus.fillScale(shape, 1f)
        org.junit.Assert.assertEquals(across, x, 0.01f); org.junit.Assert.assertEquals(down, y, 0.01f)
    }

    /** Average brightness and saturation, and how much changes from one instant to the next. */
    private fun measure(company: Scene.Company, people: Boolean): Triple<Double, Double, Double> {
        val w = 300
        val h = 136
        var light = 0.0; var colour = 0.0; var motion = 0.0; var n = 0
        var before: DoubleArray? = null
        for (side in Side.entries) {
            val scene = Scene.Choice(company, side)
            before = null
            var t = 200L
            while (t < scene.durationMs) {
                val b = shootScene(scene, t, w, h)
                val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
                val left = (side == Side.LEFT) == people
                val from = if (left) 0 else w - (w * 0.42).toInt()
                val lum = DoubleArray((w * 0.42).toInt() * h)
                var i = 0
                for (y in 0 until h) for (x in from until from + (w * 0.42).toInt()) {
                    val c = px[y * w + x]
                    val r = c shr 16 and 255; val g = c shr 8 and 255; val bl = c and 255
                    lum[i++] = 0.2126 * r + 0.7152 * g + 0.0722 * bl
                    colour += maxOf(r, g, bl) - minOf(r, g, bl)
                }
                light += lum.average(); n++
                before?.let { p -> var d = 0.0; for (k in lum.indices) d += kotlin.math.abs(lum[k] - p[k]); motion += d / lum.size }
                before = lum
                t += 100
            }
        }
        return Triple(light / n, colour / n / ((w * 0.42).toInt() * h), motion / n)
    }

    @Test fun `children and patterns are matched, so only their meaning differs`() {
        val wrong = ArrayList<String>()
        for (company in Scene.Company.entries) {
            val (l1, c1, m1) = measure(company, people = true)
            val (l2, c2, m2) = measure(company, people = false)
            println("MATCH $company brightness %.1f %.1f (%.3f)  colour %.1f %.1f (%.3f)  movement %.2f %.2f (%.3f)".format(l1, l2, l2 / l1, c1, c2, c2 / c1, m1, m2, m2 / m1))
            for ((what, ratio, limit) in listOf(Triple("brightness", l2 / l1, 0.03), Triple("colour", c2 / c1, 0.1), Triple("movement", m2 / m1, 0.1))) {
                if (kotlin.math.abs(ratio - 1) > limit) wrong += "$company $what %.3f".format(ratio)
            }
        }
        org.junit.Assert.assertTrue("not matched: $wrong", wrong.isEmpty())
    }
}
