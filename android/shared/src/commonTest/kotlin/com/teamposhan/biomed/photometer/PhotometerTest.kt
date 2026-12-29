package com.teamposhan.biomed.photometer

import kotlin.math.log10
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The device's messages, byte by byte as struct Packet in its code lays them out. */
class PhotometerTest {
    private fun packet(ok: Boolean = true, busy: Boolean = false, lamp: Int = 0, error: Int = 0, gain: Int = 0, i0: Float = Float.NaN, i: Float = Float.NaN, od: Float = Float.NaN, nm1: Int = 515, nm2: Int = 590): ByteArray {
        val b = ByteArray(20)
        b[0] = ((if (ok) 1 else 0) or (if (busy) 2 else 0)).toByte(); b[1] = lamp.toByte(); b[2] = error.toByte(); b[3] = gain.toByte()
        fun f32(at: Int, v: Float) { val n = v.toRawBits(); for (k in 0..3) b[at + k] = (n shr (8 * k)).toByte() }
        fun u16(at: Int, v: Int) { b[at] = v.toByte(); b[at + 1] = (v shr 8).toByte() }
        f32(4, i0); f32(8, i); f32(12, od); u16(16, nm1); u16(18, nm2)
        return b
    }

    @Test fun `a message is read as the device wrote it`() {
        val s = assertNotNull(DeviceState.decode(packet(lamp = 2, gain = 9, i0 = 20_480.5f, i = 5_120f, od = 0.602f)))
        assertTrue(s.sensorOk && !s.busy)
        assertEquals(Lamp.YELLOW, s.lamp); assertEquals(9, s.gain); assertEquals(DeviceError.NONE, s.error)
        assertEquals(20_480.5f, s.clear); assertEquals(5_120f, s.sample); assertEquals(0.602f, s.density)
        assertEquals(515, s.nmOf(Lamp.GREEN)); assertEquals(590, s.nmOf(Lamp.YELLOW))
        // Known bytes, so that a mistake made the same way in both directions shows.
        val known = byteArrayOf(3, 1, 4, 7, 0, 0, 0x7A, 0x44, 0, 0, 0xC0.toByte(), 0x7F, 0, 0, 0xC0.toByte(), 0x7F, 3, 2, 0x4E, 2)
        val k = assertNotNull(DeviceState.decode(known))
        assertEquals(DeviceState(true, true, Lamp.GREEN, DeviceError.NO_LIGHT, 7, 1_000f, null, null, listOf(515, 590)), k)
    }

    @Test fun `what was not measured is nothing and not nought`() {
        val s = assertNotNull(DeviceState.decode(packet(ok = false)))
        assertNull(s.clear); assertNull(s.sample); assertNull(s.density); assertNull(s.lamp); assertTrue(!s.sensorOk)
        assertNull(DeviceState.decode(ByteArray(19)))
        assertEquals(DeviceError.OTHER, DeviceState.decode(packet(error = 99))!!.error)
        assertEquals(515, DeviceState.decode(packet(nm1 = 0))!!.nmOf(Lamp.GREEN), "a wavelength that makes no sense is replaced by the one it is built with")
    }

    @Test fun `a visit keeps the newest of each light`() {
        val a = UrineReading(Lamp.GREEN, 590, 2_000f, 1_000f, 0.301f)
        val t = UrineTest().with(a).with(a.copy(lamp = Lamp.YELLOW, nm = 515)).with(a.copy(density = 0.5f))
        assertEquals(2, t.readings.size); assertEquals(0.5f, t.of(Lamp.GREEN)!!.density); assertEquals(515, t.of(Lamp.YELLOW)!!.nm)
    }

    @Test fun `a hair under nought is nought, and more than that is not hidden`() {
        assertEquals(0f, DeviceState.decode(packet(lamp = 1, i0 = 1f, i = 1f, od = -0.004f))!!.density)
        assertEquals(-0.05f, DeviceState.decode(packet(lamp = 1, i0 = 1f, i = 1f, od = -0.05f))!!.density)
        assertEquals(0.004f, DeviceState.decode(packet(lamp = 1, i0 = 1f, i = 1f, od = 0.004f))!!.density)
    }

    @Test fun `the first code of the device is recognised by its wavelengths`() {
        assertTrue(DeviceState.decode(packet(nm1 = 590, nm2 = 515))!!.outdated)
        assertTrue(!DeviceState.decode(packet(nm1 = 515, nm2 = 590))!!.outdated)
        assertTrue(!DeviceState.decode(packet(nm1 = 0, nm2 = 0))!!.outdated)
    }

    @Test fun `every problem has words`() {
        assertTrue(DeviceError.entries.filter { it != DeviceError.NONE }.all { it.said.length > 10 } && Link.Problem.entries.all { it.said.length > 10 })
    }
}
