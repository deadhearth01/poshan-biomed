package com.teamposhan.biomed.data

import android.app.Application
import android.content.Context
import com.teamposhan.biomed.data.remote.LoginException
import com.teamposhan.biomed.data.remote.LoginProblem
import com.teamposhan.biomed.data.remote.OfflineLogin
import com.teamposhan.biomed.data.remote.PhoneClock
import com.teamposhan.biomed.data.remote.PhoneKeys
import com.teamposhan.biomed.data.remote.base64
import com.teamposhan.biomed.login.OfflineCode
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OfflineLoginTest {
    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val keys = object : PhoneKeys {
        override val deviceId = "d"
        override val publicKey = pair.public.encoded.base64()
        override val codeKey = ByteArray(20) { 7 }
        override fun sign(message: String) = Signature.getInstance("SHA256withECDSA").apply { initSign(pair.private); update(message.toByteArray()) }.sign().base64()
    }

    /** The true time, and how the phone's own clocks see it. */
    private var time = 1_800_000_000_000L
    private var wrongBy = 0L
    private var started = time - 1_000_000
    private var starts = 3
    private val clock = object : PhoneClock {
        override fun running() = time - started
        override fun wall() = time + wrongBy
        override fun start() = starts
    }
    private val asked = mutableListOf<Pair<String, Map<String, String>>>()
    private var known = true
    private val login = OfflineLogin({ keys }, RuntimeEnvironment.getApplication().getSharedPreferences("offline", Context.MODE_PRIVATE), clock, "Test phone") { path, body ->
        asked += path to body
        if (path == "/phone" && !known) throw LoginException(LoginProblem.WRONG_CODE)
        JsonObject(mapOf("time" to JsonPrimitive(time), "challenge" to JsonPrimitive("c"), "ticket" to JsonPrimitive("t"), "secret" to JsonPrimitive("s")))
    }

    private fun signed(message: String, signature: String) =
        Signature.getInstance("SHA256withECDSA").apply { initVerify(pair.public); update(message.toByteArray()) }.verify(Base64.getDecoder().decode(signature))

    @Test fun `there is a code from the first day, that opens something after the first login`() = runBlocking {
        assertEquals(6, login.code().length)
        assertFalse(login.ready)
        assertNull(login.again())
        login.enrol("u", "s")
        assertTrue(login.ready)
        val (path, body) = asked.single()
        assertEquals("/enrol", path)
        assertTrue(signed("enrol:d", body.getValue("signature")))
        assertEquals(keys.codeKey.base64(), body["codeKey"])
    }

    @Test fun `the code is right on a phone with a wrong clock, without internet`() = runBlocking {
        wrongBy = -3 * 3_600_000L
        login.enrol("u", "s")
        fun right() = assertEquals(OfflineCode.at(keys.codeKey, time / 1000), login.code())
        right()
        // Hours later somebody sets the clock to yet another time.
        time += 5 * 3_600_000L; wrongBy = 86_400_000L
        right()
        // Set back as it was, and restarted.
        wrongBy = -3 * 3_600_000L; started = time - 20_000; starts++
        right()
        time += 86_400_000L
        right()
    }

    @Test fun `a phone that was logged in comes back by itself, until it is removed`() = runBlocking {
        login.enrol("u", "s")
        assertEquals("t", login.again()?.id)
        val (_, body) = asked.last()
        assertEquals("u", body["userId"])
        assertTrue(signed("phone:c", body.getValue("signature")))
        known = false
        assertEquals(LoginProblem.WRONG_CODE, runCatching { login.again() }.exceptionOrNull().let { (it as LoginException).problem })
    }

    @Test fun `it is seen by the server about once a day`() = runBlocking {
        assertTrue(login.stale)
        login.enrol("u", "s")
        assertFalse(login.stale)
        time += 25 * 3_600_000L
        assertTrue(login.stale)
    }
}
