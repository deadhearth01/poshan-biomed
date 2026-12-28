package com.teamposhan.biomed.domain.attention

import android.app.Application
import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The eyes are read straight from the camera's picture, and the face from a turned copy of it.
 * If the two disagreed about which way is up, the iris would be looked for in the wrong place
 * on some phones and not on others.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UprightPictureTest {

    /** Blocks of four pixels, so that a copy made with smoothing can still be compared. */
    private fun picture(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until h) for (x in 0 until w) {
            val v = ((x / 4) * 53 + (y / 4) * 97) % 211 + 20
            setPixel(x, y, (255 shl 24) or (v shl 16) or (v shl 8) or v)
        }
    }

    @Test fun `the brightness read directly matches the turned copy, for every way a camera can be mounted`() {
        for (degrees in listOf(0, 90, 180, 270)) {
            val upright = UprightPicture(picture(64, 48), degrees)
            assertEquals(if (degrees % 180 == 0) 64 else 48, upright.width)
            val copy = upright.shrunk(longest = 64, reuse = null)
            val w = 20
            val h = 13
            val read = IntArray(w * h)
            upright.brightness(9, 17, w, h, read)
            var off = 0
            for (y in 0 until h) for (x in 0 until w) off += abs(read[y * w + x] - (copy.getPixel(9 + x, 17 + y) and 255))
            assertEquals("turned by $degrees", 0.0, off.toDouble() / (w * h), 1.0)
        }
    }

    @Test fun `right in the picture is right on the screen`() {
        // Something bright to the camera's left is on the child's right, as in a mirror.
        val source = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888)
        for (y in 0 until 30) for (x in 0 until 40) source.setPixel(x, y, if (x < 10) -1 else 0xFF000000.toInt())
        val copy = UprightPicture(source, 0).shrunk(40, null)
        assertEquals(255, copy.getPixel(36, 15) and 255)
        assertEquals(0, copy.getPixel(4, 15) and 255)
    }

    @Test fun `an enlargement is centred where it was asked for`() {
        val source = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        for (y in 0 until 100) for (x in 0 until 200) source.setPixel(x, y, 0xFF000000.toInt())
        for (y in 38..42) for (x in 58..62) source.setPixel(x, y, -1)
        // Mirrored, so x = 60 is now at 139.
        val eye = UprightPicture(source, 0).enlarged(139.5f, 40.5f, half = 20f, w = 80, h = 40)
        assertEquals(255, eye.getPixel(40, 20) and 255)
        assertEquals(0, eye.getPixel(20, 20) and 255)
    }
}
