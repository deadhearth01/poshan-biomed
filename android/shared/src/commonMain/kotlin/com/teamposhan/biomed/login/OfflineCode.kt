package com.teamposhan.biomed.login

/**
 * The six digits a phone can show without internet, and that the server works out for itself.
 *
 * RFC 6238 over RFC 4226, as in authenticator apps: both sides hold the same key and look at the
 * same half minute. The server's half is `appwrite/functions/login/code.js`, held to the same
 * published examples.
 */
object OfflineCode {
    const val STEP_SECONDS = 30L
    const val DIGITS = 6

    /** Bytes of a new key, as long as what the hash gives (RFC 4226 §4). */
    const val KEY_BYTES = 20

    fun at(key: ByteArray, unixSeconds: Long): String = forStep(key, unixSeconds.floorDiv(STEP_SECONDS))

    /** How long the code of this moment still stands, in seconds: 30 down to 1. */
    fun secondsLeft(unixSeconds: Long): Int = (STEP_SECONDS - unixSeconds.mod(STEP_SECONDS)).toInt()

    fun forStep(key: ByteArray, step: Long, digits: Int = DIGITS): String {
        val message = ByteArray(8) { (step shr (56 - 8 * it)).toByte() }
        val mac = hmacSha1(key, message)
        val from = mac.last().toInt() and 0x0F
        val number = ((mac[from].toInt() and 0x7F) shl 24) or ((mac[from + 1].toInt() and 0xFF) shl 16) or
            ((mac[from + 2].toInt() and 0xFF) shl 8) or (mac[from + 3].toInt() and 0xFF)
        var limit = 1
        repeat(digits) { limit *= 10 }
        return (number % limit).toString().padStart(digits, '0')
    }
}

/** RFC 2104. Written out because the shared code has no library for it on both phones. */
internal fun hmacSha1(key: ByteArray, message: ByteArray): ByteArray {
    val block = (if (key.size > 64) sha1(key) else key).copyOf(64)
    fun masked(with: Int) = ByteArray(64) { (block[it].toInt() xor with).toByte() }
    return sha1(masked(0x5C) + sha1(masked(0x36) + message))
}

/** FIPS 180-4. */
internal fun sha1(message: ByteArray): ByteArray {
    val padded = ByteArray((message.size + 8) / 64 * 64 + 64)
    message.copyInto(padded)
    padded[message.size] = 0x80.toByte()
    val bits = message.size * 8L
    for (i in 0 until 8) padded[padded.size - 1 - i] = (bits shr (8 * i)).toByte()

    val h = intArrayOf(0x67452301, 0xEFCDAB89.toInt(), 0x98BADCFE.toInt(), 0x10325476, 0xC3D2E1F0.toInt())
    val w = IntArray(80)
    for (start in padded.indices step 64) {
        for (i in 0 until 16) {
            val at = start + i * 4
            w[i] = ((padded[at].toInt() and 0xFF) shl 24) or ((padded[at + 1].toInt() and 0xFF) shl 16) or
                ((padded[at + 2].toInt() and 0xFF) shl 8) or (padded[at + 3].toInt() and 0xFF)
        }
        for (i in 16 until 80) w[i] = (w[i - 3] xor w[i - 8] xor w[i - 14] xor w[i - 16]).rotateLeft(1)
        var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]; var e = h[4]
        for (i in 0 until 80) {
            val (f, k) = when {
                i < 20 -> ((b and c) or (b.inv() and d)) to 0x5A827999
                i < 40 -> (b xor c xor d) to 0x6ED9EBA1
                i < 60 -> ((b and c) or (b and d) or (c and d)) to 0x8F1BBCDC.toInt()
                else -> (b xor c xor d) to 0xCA62C1D6.toInt()
            }
            val next = a.rotateLeft(5) + f + e + k + w[i]
            e = d; d = c; c = b.rotateLeft(30); b = a; a = next
        }
        h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e
    }
    return ByteArray(20) { (h[it / 4] shr (24 - 8 * (it % 4))).toByte() }
}

/**
 * The right time on a phone whose clock may be wrong.
 *
 * Codes depend on the time, and a phone that is rarely online drifts or was set by hand. At
 * every connection the server's time is noted beside the phone's count of seconds since it was
 * started, which nobody can change.
 *
 * @property server the server's time at the note, in milliseconds
 * @property running the phone's time since its start, at the note
 * @property wall what the phone's clock said at the note
 * @property start which start of the phone it was; the count begins again with the next
 */
data class ClockNote(val server: Long, val running: Long, val wall: Long, val start: Int) {
    fun now(running: Long, wall: Long, start: Int): Long =
        if (start == this.start && running >= this.running) server + (running - this.running)
        // Restarted since: the clock is all there is, put right by what it was wrong by.
        else wall + (server - this.wall)
}
