package com.teamposhan.biomed.data.remote

import android.content.SharedPreferences
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** What can go wrong, told apart so that the page can say it in plain words. */
enum class LoginProblem { WRONG_CODE, TOO_MANY, NO_INTERNET, NOT_POSSIBLE }

class LoginException(val problem: LoginProblem, cause: Throwable? = null) : Exception(problem.name, cause)

/** The two questions put to the server. Either answers or throws a [LoginException]. */
interface PhoneLogin {
    /** Has an SMS sent to [phone], and returns the ticket that belongs to its code. */
    suspend fun send(phone: String): String

    suspend fun confirm(phone: String, ticket: String, code: String)

    /** The code that another phone of the same person shows. */
    suspend fun confirmFromPhone(phone: String, code: String)
}

/**
 * @property phone ten digits, without the country
 * @property ticket set while a code is waited for
 * @property sentAt when the last SMS was asked for
 * @property loggedIn the number that was proven, kept for as long as it stays logged in
 */
data class LoginState(
    val phone: String = "",
    val ticket: String? = null,
    val sentAt: Long = 0,
    val busy: Boolean = false,
    val problem: LoginProblem? = null,
    val loggedIn: String? = null,
)

/**
 * Logging in with a mobile number, step by step.
 *
 * The step is written down, because reading the SMS means leaving the app, and a small phone
 * often closes it meanwhile.
 */
class Login(
    private val server: PhoneLogin,
    private val online: () -> Boolean,
    private val memory: SharedPreferences,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(
        LoginState(
            phone = memory.getString(PHONE, "").orEmpty(),
            ticket = memory.getString(TICKET, null)?.takeIf { now() - memory.getLong(SENT, 0) in 0..TICKET_MS },
            sentAt = memory.getLong(SENT, 0),
            loggedIn = memory.getString(DONE, null),
        ),
    )
    val state: StateFlow<LoginState> = _state.asStateFlow()

    fun send(phone: String): Job = ask {
        val ticket = server.send(COUNTRY + phone)
        val at = now()
        memory.edit().putString(PHONE, phone).putString(TICKET, ticket).putLong(SENT, at).apply()
        _state.value = LoginState(phone = phone, ticket = ticket, sentAt = at, loggedIn = _state.value.loggedIn)
    }

    fun confirm(code: String): Job = ask {
        val ticket = _state.value.ticket ?: throw LoginException(LoginProblem.WRONG_CODE)
        val phone = _state.value.phone
        server.confirm(COUNTRY + phone, ticket, code)
        done(phone)
    }

    fun confirmFromPhone(code: String): Job = ask {
        val phone = _state.value.phone
        server.confirmFromPhone(COUNTRY + phone, code)
        done(phone)
    }

    private fun done(phone: String) {
        memory.edit().remove(TICKET).putString(DONE, phone).apply()
        _state.value = LoginState(phone = phone, loggedIn = phone)
    }

    /** The server does not know this phone any more: it was removed on another one. */
    fun ended() {
        memory.edit().remove(DONE).apply()
        _state.value = _state.value.copy(loggedIn = null)
    }

    /** A number typed without internet: remembered, so that it is there when login is possible. */
    fun keepForLater(phone: String) {
        memory.edit().putString(PHONE, phone).apply()
        _state.value = _state.value.copy(phone = phone, ticket = null, problem = null)
    }

    fun clearProblem() { _state.value = _state.value.copy(problem = null) }

    fun forget() {
        memory.edit().clear().apply()
        _state.value = LoginState()
    }

    private fun ask(what: suspend () -> Unit): Job {
        if (_state.value.busy) return Job().apply { complete() }
        if (!online()) {
            _state.value = _state.value.copy(problem = LoginProblem.NO_INTERNET)
            return Job().apply { complete() }
        }
        _state.value = _state.value.copy(busy = true, problem = null)
        return scope.launch {
            val problem = try {
                withTimeout(PATIENCE_MS) { what() }
                null
            } catch (e: TimeoutCancellationException) {
                LoginProblem.NO_INTERNET
            } catch (e: CancellationException) {
                throw e
            } catch (e: LoginException) {
                e.problem
            } catch (e: Exception) {
                LoginProblem.NOT_POSSIBLE
            }
            _state.value = _state.value.copy(busy = false, problem = problem)
        }
    }

    companion object {
        const val COUNTRY = "+91"

        /** Before a second SMS can be asked for. */
        const val AGAIN_MS = 30_000L

        /** The server's codes live for ten minutes. */
        const val TICKET_MS = 10 * 60_000L
        private const val PATIENCE_MS = 25_000L
        private const val PHONE = "phone"
        private const val TICKET = "ticket"
        private const val SENT = "sent"
        private const val DONE = "logged-in"
    }
}
