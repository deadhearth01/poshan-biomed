package com.teamposhan.biomed.data.remote

import android.content.SharedPreferences
import com.teamposhan.biomed.login.ClockNote
import com.teamposhan.biomed.login.OfflineCode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** What is exchanged for a session. */
class LoginTicket(val id: String, val secret: String)

class KnownPhone(val id: String, val label: String, val lastSeen: Long, val isThis: Boolean)

/** The phone's own clocks, apart so that they can be tested. */
interface PhoneClock {
    /** Milliseconds since the phone was started; runs on while it sleeps, and cannot be set. */
    fun running(): Long
    fun wall(): Long

    /** Which start of the phone this is. */
    fun start(): Int
}

/**
 * The phone's side of docs/10: a code that is right without internet, and a phone that logs in
 * again by itself.
 *
 * @param ask puts a question to the function `login` and returns its answer, or throws a [LoginException]
 */
class OfflineLogin(
    private val keys: () -> PhoneKeys,
    private val memory: SharedPreferences,
    private val clock: PhoneClock,
    private val label: String,
    private val ask: suspend (path: String, body: Map<String, String>) -> JsonObject,
) {
    /** Whether the server knows this phone's key. Before that a code would open nothing. */
    val ready: Boolean get() = memory.getBoolean(READY, false)

    /** The right time, as far as this phone can know it. */
    fun now(): Long {
        if (!memory.contains(SERVER)) return clock.wall()
        val note = ClockNote(memory.getLong(SERVER, 0), memory.getLong(RUNNING, 0), memory.getLong(WALL, 0), memory.getInt(START, 0))
        return note.now(clock.running(), clock.wall(), clock.start())
    }

    fun code(): String = OfflineCode.at(keys().codeKey, now() / 1000)
    fun secondsLeft(): Int = OfflineCode.secondsLeft(now() / 1000)

    private suspend fun askNoting(path: String, body: Map<String, String> = emptyMap()): JsonObject {
        val before = clock.running()
        val answer = ask(path, body)
        // The server's time is from somewhere between asking and hearing.
        answer["time"]?.jsonPrimitive?.long?.let { time ->
            val waited = clock.running() - before
            memory.edit().putLong(SERVER, time + waited / 2).putLong(RUNNING, clock.running()).putLong(WALL, clock.wall()).putInt(START, clock.start()).apply()
        }
        return answer
    }

    /** Hands the keys over. Once is enough; again does no harm and sets the clock. */
    suspend fun enrol(userId: String, sessionId: String) {
        val phone = keys()
        askNoting(
            "/enrol",
            mapOf(
                "deviceId" to phone.deviceId, "publicKey" to phone.publicKey, "codeKey" to phone.codeKey.base64(),
                "signature" to phone.sign("enrol:${phone.deviceId}"), "label" to label, "sessionId" to sessionId,
            ),
        )
        memory.edit().putString(USER, userId).putBoolean(READY, true).putLong(ENROLLED, now()).apply()
    }

    /** Whether it is time to be seen by the server again. */
    val stale: Boolean get() = !ready || now() - memory.getLong(ENROLLED, 0) > 86_400_000L

    suspend fun withCode(phone: String, code: String): LoginTicket = askNoting("/code", mapOf("phone" to phone, "code" to code)).ticket()

    /** A session that has ended is made anew without the person. @return null when this phone was never enrolled */
    suspend fun again(): LoginTicket? {
        val user = memory.getString(USER, null)?.takeIf { ready } ?: return null
        val challenge = askNoting("/challenge")["challenge"]!!.jsonPrimitive.content
        val phone = keys()
        return askNoting("/phone", mapOf("userId" to user, "deviceId" to phone.deviceId, "challenge" to challenge, "signature" to phone.sign("phone:$challenge"))).ticket()
    }

    suspend fun phones(): List<KnownPhone> = askNoting("/phones")["phones"]!!.jsonArray.map {
        val one = it.jsonObject
        fun text(key: String) = one[key]?.jsonPrimitive?.content.orEmpty()
        KnownPhone(text("id"), text("label"), one["lastSeen"]?.jsonPrimitive?.long ?: 0, text("deviceId") == keys().deviceId)
    }

    suspend fun remove(id: String) { askNoting("/phones/remove", mapOf("id" to id)) }

    private fun JsonObject.ticket() = LoginTicket(this["ticket"]!!.jsonPrimitive.content, this["secret"]!!.jsonPrimitive.content)

    private companion object {
        const val READY = "enrolled"
        const val ENROLLED = "enrolled-at"
        const val USER = "user"
        const val SERVER = "clock-server"
        const val RUNNING = "clock-running"
        const val WALL = "clock-wall"
        const val START = "clock-start"
    }
}
