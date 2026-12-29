package com.teamposhan.biomed.data.remote

import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.ui.screens.gaze.check
import io.appwrite.enums.ExecutionMethod
import io.appwrite.exceptions.AppwriteException
import io.appwrite.models.Session
import io.appwrite.models.User
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Authentication facade. Uses Appwrite when configured, otherwise falls back to a fully
 * offline guest profile so the assessment flow always works.
 */
class AuthRepository {

    /** Set for somebody who has logged in: brings their session back, and says whether it could. */
    var loginKeeper: (suspend () -> Boolean)? = null

    suspend fun guestProfile(role: UserRole): UserProfile = UserProfile(
        id = "local-" + UUID.randomUUID().toString().take(8),
        role = role,
        isGuest = true,
    )

    /**
     * Returns the Appwrite userId, creating an anonymous session when needed.
     * Existing sessions are reused. Throws on failure so the caller can show the real
     * reason instead of a generic "could not sync".
     */
    suspend fun ensureRemoteSession(): String? = withContext(Dispatchers.IO) {
        if (!AppwriteService.isConfigured) return@withContext null

        // A stored session is the happy path on every run after the first.
        runCatching { AppwriteService.account.get() }.getOrNull()?.let { return@withContext it.id }

        // Somebody who logged in with a number is never carried on as nobody: their records
        // would go to an account that they cannot open.
        loginKeeper?.let { keep ->
            check(keep()) { "Please log in again" }
            return@withContext AppwriteService.account.get().id
        }

        try {
            AppwriteService.account.createAnonymousSession().userId
        } catch (e: AppwriteException) {
            // Appwrite rejects anonymous creation while a session cookie is still active
            // ("Creation of anonymous users is prohibited when a session is active").
            // That means we already have a session whose account.get() merely hiccuped —
            // re-read it instead of reporting a bogus "could not create a session".
            val active = e.type == "user_session_already_exists" ||
                e.message?.contains("session is active", ignoreCase = true) == true
            if (active) {
                runCatching { AppwriteService.account.get() }.getOrNull()?.id
                    ?: throw IllegalStateException(describe(e))
            } else {
                throw IllegalStateException(describe(e), e)
            }
        }
    }

    /** Turns an Appwrite failure into something a field worker can act on. */
    private fun describe(e: AppwriteException): String {
        val msg = e.message?.takeIf { it.isNotBlank() } ?: "unknown error"
        val code = e.code
        val hint = when {
            code == 401 && e.type == "general_unauthorized_scope" ->
                " — the project does not allow anonymous sign-in; enable it in Auth → Settings."
            code == 401 -> " — check the Android platform registration for com.teamposhan.biomed."
            code == 404 -> " — project ${AppwriteService.projectId} not found at ${AppwriteService.endpoint}."
            code == 429 -> " — rate limited, sync will retry shortly."
            code == 503 || code == 500 -> " — the Appwrite server is unavailable, sync will retry."
            else -> ""
        }
        return "$msg (code $code)$hint"
    }

    suspend fun currentUser(): User<Map<String, Any>>? = withContext(Dispatchers.IO) {
        if (!AppwriteService.isConfigured) return@withContext null
        runCatching { AppwriteService.account.get() }.getOrNull()
    }

    /**
     * The mobile number as the way in. The function `login` sends the SMS and checks the code.
     *
     * @param leaving called before an anonymous session is given up, with its id: what that
     * session stored on the server can be reached by nobody afterwards
     */
    fun phoneLogin(offline: OfflineLogin, leaving: suspend (ownerId: String) -> Unit): PhoneLogin = object : PhoneLogin {
        override suspend fun send(phone: String): String = askLogin("/sms", mapOf("phone" to phone))["ticket"]!!.jsonPrimitive.content

        override suspend fun confirm(phone: String, ticket: String, code: String) {
            val answer = askLogin("/sms/confirm", mapOf("phone" to phone, "ticket" to ticket, "code" to code))
            enter(LoginTicket(answer["ticket"]!!.jsonPrimitive.content, answer["secret"]!!.jsonPrimitive.content))
        }

        override suspend fun confirmFromPhone(phone: String, code: String) = enter(offline.withCode(phone, code))

        // The code is right by now, so the old session is only given up for a new one.
        private suspend fun enter(ticket: LoginTicket): Unit = asking {
            val before = try {
                AppwriteService.account.get()
            } catch (e: AppwriteException) {
                if (e.code == 401) null else throw e
            }
            if (before != null) {
                if (before.phone.isBlank() && before.email.isBlank()) leaving(before.id)
                AppwriteService.account.deleteSession("current")
            }
            enrolAfter(offline, AppwriteService.account.createSession(ticket.id, ticket.secret))
        }
    }

    /** Being logged in does not wait for this: without it only the code for a second phone is missing. */
    private suspend fun enrolAfter(offline: OfflineLogin, session: Session) {
        runCatching { offline.enrol(session.userId, session.id) }.onFailure { if (it is CancellationException) throw it }
    }

    /**
     * Makes sure that somebody who logged in still is, without asking them.
     * @return false when this phone was removed by its owner, and has to log in again
     */
    suspend fun stayLoggedIn(offline: OfflineLogin): Boolean = asking {
        val here = try {
            AppwriteService.account.getSession("current")
        } catch (e: AppwriteException) {
            if (e.code == 401) null else throw e
        }
        if (here != null) {
            if (offline.stale) enrolAfter(offline, here)
            return@asking true
        }
        val ticket = try {
            offline.again()
        } catch (e: LoginException) {
            if (e.problem == LoginProblem.WRONG_CODE) null else throw e
        } ?: return@asking false
        enrolAfter(offline, AppwriteService.account.createSession(ticket.id, ticket.secret))
        true
    }

    /** Puts one question to the function and tells its refusals apart. */
    suspend fun askLogin(path: String, body: Map<String, String>): JsonObject = asking {
        val answer = AppwriteService.functions.createExecution(
            functionId = "login", body = JsonObject(body.mapValues { JsonPrimitive(it.value) }).toString(), async = false, path = path, method = ExecutionMethod.POST,
        )
        val status = answer.responseStatusCode.toInt()
        if (status == 200) Json.parseToJsonElement(answer.responseBody).jsonObject else throw LoginException(problemOfAnswer(status))
    }

    private suspend fun <T> asking(what: suspend () -> T): T = withContext(Dispatchers.IO) {
        if (!AppwriteService.isConfigured) throw LoginException(LoginProblem.NOT_POSSIBLE)
        try {
            what()
        } catch (e: AppwriteException) {
            throw LoginException(problemOf(e.code, e.type), e)
        } catch (e: IOException) {
            throw LoginException(LoginProblem.NO_INTERNET, e)
        }
    }

    suspend fun signOut(): Unit = withContext(Dispatchers.IO) {
        if (!AppwriteService.isConfigured) return@withContext
        runCatching { AppwriteService.account.deleteSession("current") }
    }
}

/** What the function `login` answered, as something a page can say. */
internal fun problemOfAnswer(status: Int): LoginProblem = when (status) {
    401 -> LoginProblem.WRONG_CODE
    429 -> LoginProblem.TOO_MANY
    else -> LoginProblem.NOT_POSSIBLE
}

/** The same for the server around it. Its 404 means that there is no such function yet. */
internal fun problemOf(code: Int?, type: String?): LoginProblem = when {
    type == "user_invalid_token" || code == 401 -> LoginProblem.WRONG_CODE
    code == 429 -> LoginProblem.TOO_MANY
    code == null || code == 0 -> LoginProblem.NO_INTERNET
    else -> LoginProblem.NOT_POSSIBLE
}
