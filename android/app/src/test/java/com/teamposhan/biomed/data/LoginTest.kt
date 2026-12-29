package com.teamposhan.biomed.data

import android.app.Application
import android.content.Context
import com.teamposhan.biomed.data.remote.Login
import com.teamposhan.biomed.data.remote.LoginException
import com.teamposhan.biomed.data.remote.LoginProblem
import com.teamposhan.biomed.data.remote.PhoneLogin
import com.teamposhan.biomed.data.remote.problemOf
import com.teamposhan.biomed.ui.screens.digitsOfNumber
import com.teamposhan.biomed.ui.screens.looksLikeMobile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
class LoginTest {
    private val memory = RuntimeEnvironment.getApplication().getSharedPreferences("login-test", Context.MODE_PRIVATE)
    private var clock = 1_000_000L
    private var internet = true

    private val server = object : PhoneLogin {
        val sent = mutableListOf<String>()
        var fails: Exception? = null
        override suspend fun send(phone: String): String { fails?.let { throw it }; sent += phone; return "ticket-${sent.size}" }
        override suspend fun confirm(phone: String, ticket: String, code: String) {
            fails?.let { throw it }
            if (ticket != "ticket-${sent.size}" || code != "123456") throw LoginException(LoginProblem.WRONG_CODE)
        }
        override suspend fun confirmFromPhone(phone: String, code: String) { if (phone != "+919876543210" || code != "654321") throw LoginException(LoginProblem.WRONG_CODE) }
    }

    private fun login() = Login(server, { internet }, memory, CoroutineScope(Dispatchers.Unconfined)) { clock }

    @Test fun `a number is proven with the code from the SMS`() = runBlocking {
        val login = login()
        login.send("9876543210").join()
        assertEquals(listOf("+919876543210"), server.sent)
        assertEquals("ticket-1", login.state.value.ticket)
        login.confirm("111111").join()
        assertEquals(LoginProblem.WRONG_CODE, login.state.value.problem)
        assertNull(login.state.value.loggedIn)
        login.confirm("123456").join()
        assertEquals("9876543210", login.state.value.loggedIn)
        assertNull(login.state.value.problem)
        // Still so the next time the app opens.
        assertEquals("9876543210", login().state.value.loggedIn)
        login.forget()
        assertNull(login().state.value.loggedIn)
    }

    @Test fun `the app may be closed while the SMS is read`() = runBlocking {
        login().send("9876543210").join()
        clock += 60_000
        val again = login()
        assertEquals("9876543210", again.state.value.phone)
        again.confirm("123456").join()
        assertEquals("9876543210", again.state.value.loggedIn)
        // But not for ever: the code is no longer good.
        again.send("9876543210").join()
        clock += Login.TICKET_MS + 1
        assertNull(login().state.value.ticket)
    }

    @Test fun `the code of another phone does it without an SMS`() = runBlocking {
        val login = login()
        login.keepForLater("9876543210")
        login.confirmFromPhone("111111").join()
        assertEquals(LoginProblem.WRONG_CODE, login.state.value.problem)
        login.confirmFromPhone("654321").join()
        assertEquals("9876543210", login.state.value.loggedIn)
        assertTrue(server.sent.isEmpty())
        // Removed on the other phone: the number stays, the login does not.
        login.ended()
        assertNull(login().state.value.loggedIn)
        assertEquals("9876543210", login().state.value.phone)
    }

    @Test fun `without internet nothing is asked and the number is kept`() = runBlocking {
        internet = false
        val login = login()
        login.send("9876543210").join()
        assertTrue(server.sent.isEmpty())
        assertEquals(LoginProblem.NO_INTERNET, login.state.value.problem)
        assertFalse(login.state.value.busy)
        login.keepForLater("9876543210")
        assertNull(login.state.value.problem)
        assertEquals("9876543210", login().state.value.phone)
        assertNull(login().state.value.loggedIn)
    }

    @Test fun `a fault nobody thought of ends the waiting`() = runBlocking {
        server.fails = IllegalStateException("anything")
        val login = login()
        login.send("9876543210").join()
        assertEquals(LoginProblem.NOT_POSSIBLE, login.state.value.problem)
        assertFalse(login.state.value.busy)
    }

    @Test fun `what the server says is told apart`() {
        assertEquals(LoginProblem.WRONG_CODE, problemOf(401, "user_invalid_token"))
        assertEquals(LoginProblem.TOO_MANY, problemOf(429, "general_rate_limit_exceeded"))
        assertEquals(LoginProblem.NOT_POSSIBLE, problemOf(501, "general_phone_disabled"))
        assertEquals(LoginProblem.NO_INTERNET, problemOf(0, null))
    }

    @Test fun `numbers as people and phones write them`() {
        for (typed in listOf("9876543210", "+91 98765 43210", "098765 43210", "91-98765-43210")) assertEquals("9876543210", digitsOfNumber(typed))
        // A number that begins with 91 itself is left alone.
        assertEquals("9198765432", digitsOfNumber("9198765432"))
        assertTrue(looksLikeMobile("6000000000"))
        assertFalse(looksLikeMobile("1234567890"))
        assertFalse(looksLikeMobile("98765"))
    }
}
