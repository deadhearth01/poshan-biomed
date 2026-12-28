package com.teamposhan.biomed.data.remote

import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import io.appwrite.ID
import io.appwrite.exceptions.AppwriteException
import io.appwrite.models.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/**
 * Authentication facade. Uses Appwrite when configured, otherwise falls back to a fully
 * offline guest profile so the assessment flow always works.
 */
class AuthRepository {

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
     * The mobile number as the way in.
     *
     * @param leaving called before an anonymous session is given up, with its id: what that
     * session stored on the server can be reached by nobody afterwards
     */
    fun phoneLogin(leaving: suspend (ownerId: String) -> Unit): PhoneLogin = object : PhoneLogin {
        override suspend fun send(phone: String): String = asking {
            // The id that comes back stands for the SMS, not for the person.
            AppwriteService.account.createPhoneToken(ID.unique(), phone).userId
        }

        override suspend fun confirm(ticket: String, code: String): Unit = asking {
            // The server allows one session at a time on a phone.
            val before = try {
                AppwriteService.account.get()
            } catch (e: AppwriteException) {
                if (e.code == 401) null else throw e
            }
            if (before != null) {
                if (before.phone.isBlank() && before.email.isBlank()) leaving(before.id)
                AppwriteService.account.deleteSession("current")
            }
            AppwriteService.account.createSession(ticket, code)
        }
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

/** The server's answer as something a page can say. */
internal fun problemOf(code: Int?, type: String?): LoginProblem = when {
    type == "user_invalid_token" || type == "user_not_found" || code == 401 || code == 404 -> LoginProblem.WRONG_CODE
    code == 429 -> LoginProblem.TOO_MANY
    code == null || code == 0 -> LoginProblem.NO_INTERNET
    else -> LoginProblem.NOT_POSSIBLE
}
