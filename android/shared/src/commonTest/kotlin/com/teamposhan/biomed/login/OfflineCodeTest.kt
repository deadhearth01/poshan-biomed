package com.teamposhan.biomed.login

import kotlin.test.Test
import kotlin.test.assertEquals

/** The examples printed in the standards themselves. */
class OfflineCodeTest {
    private val key = "12345678901234567890".encodeToByteArray()
    private fun ByteArray.hex() = joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    @Test fun sha1Examples() {
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", sha1("abc".encodeToByteArray()).hex())
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", sha1(ByteArray(0)).hex())
        assertEquals("84983e441c3bd26ebaae4aa1f95129e5e54670f1", sha1("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq".encodeToByteArray()).hex())
        assertEquals("34aa973cd4c4daa4f61eeb2bdbad27316534016f", sha1(ByteArray(1_000_000) { 'a'.code.toByte() }).hex())
    }

    /** RFC 2202: a short key, and one longer than a block. */
    @Test fun hmacExamples() {
        assertEquals("effcdf6ae5eb2fa2d27416d5f184df9c259a7c79", hmacSha1("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray()).hex())
        assertEquals("aa4ae5e15272d00e95705637ce8a3b55ed402112", hmacSha1(ByteArray(80) { 0xAA.toByte() }, "Test Using Larger Than Block-Size Key - Hash Key First".encodeToByteArray()).hex())
    }

    /** RFC 4226, appendix D. */
    @Test fun countedCodes() {
        val expected = listOf("755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489")
        assertEquals(expected, List(10) { OfflineCode.forStep(key, it.toLong()) })
    }

    /** RFC 6238, appendix B, which prints eight digits; the app shows the last six. */
    @Test fun timedCodes() {
        val expected = mapOf(59L to "94287082", 1111111109L to "07081804", 1111111111L to "14050471", 1234567890L to "89005924", 2000000000L to "69279037", 20000000000L to "65353130")
        for ((time, code) in expected) {
            assertEquals(code, OfflineCode.forStep(key, time / 30, digits = 8))
            assertEquals(code.takeLast(6), OfflineCode.at(key, time))
        }
    }

    @Test fun timeLeft() {
        assertEquals(30, OfflineCode.secondsLeft(60))
        assertEquals(1, OfflineCode.secondsLeft(89))
    }

    @Test fun clockSetByHand() {
        val note = ClockNote(server = 1_000_000, running = 5_000, wall = 400_000, start = 7)
        // Ten seconds on, and the clock was moved by a day in between.
        assertEquals(1_010_000, note.now(running = 15_000, wall = 86_400_000, start = 7))
        // Restarted: the count began again, the clock is still ten minutes behind.
        assertEquals(1_060_000, note.now(running = 2_000, wall = 460_000, start = 8))
        // Restarted more than once, or a count that went back for any other reason.
        assertEquals(1_060_000, note.now(running = 2_000, wall = 460_000, start = 7))
    }
}
