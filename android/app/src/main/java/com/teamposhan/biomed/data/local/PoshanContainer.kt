package com.teamposhan.biomed.data.local

import com.teamposhan.biomed.photometer.Photometer
import com.teamposhan.biomed.photometer.PhotometerLink
import com.teamposhan.biomed.photometer.PracticePhotometer
import com.teamposhan.biomed.photometer.SamplePhotometer
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.teamposhan.biomed.data.remote.AppwriteSyncRepository
import com.teamposhan.biomed.data.remote.AuthRepository
import com.teamposhan.biomed.data.remote.KeystorePhoneKeys
import com.teamposhan.biomed.data.remote.LoginException
import com.teamposhan.biomed.data.remote.LoginProblem
import com.teamposhan.biomed.data.remote.OfflineLogin
import com.teamposhan.biomed.data.remote.PhoneClock
import com.teamposhan.biomed.data.remote.PhoneKeys
import com.teamposhan.biomed.data.repo.PoshanRepository
import com.teamposhan.biomed.data.sync.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Lightweight manual dependency container (no annotation processing required).
 *
 * @param practice the copy that developer mode works in: files, settings and login of its own,
 * and nothing of it is ever sent
 */
class PoshanContainer(context: Context, val practice: Boolean = false) {
    private val prefix = if (practice) "practice-" else ""
    val prefs: PrefsStore = PrefsStore(context.applicationContext, practice)
    val repository: PoshanRepository = PoshanRepository(context.applicationContext, prefix)

    /** Developer mode can play at having no internet. */
    val pretendOffline = MutableStateFlow(false)
    val auth: AuthRepository = AuthRepository()
    val sync: AppwriteSyncRepository = AppwriteSyncRepository(
        auth,
        memory = context.applicationContext.getSharedPreferences(prefix + "backup-sent", Context.MODE_PRIVATE),
        allowed = { !practice && prefs.backup.first() },
    )

    /** The device for the urine test: one for the whole app, also beside sample data. */
    val photometer: Photometer = PhotometerLink.of(context).let { if (practice) SamplePhotometer(it, PracticePhotometer()) else it }

    /** Which number is logged in, and the login that is under way. */
    val loginMemory: SharedPreferences = context.applicationContext.getSharedPreferences(prefix + "login", Context.MODE_PRIVATE)

    /** The keys are made on first use, which needs no internet. */
    val offlineLogin: OfflineLogin = OfflineLogin(
        keys = lazyKeys(), memory = loginMemory, clock = DeviceClock(context.applicationContext),
        label = "${Build.MANUFACTURER.replaceFirstChar(Char::uppercase)} ${Build.MODEL}".take(60),
        ask = { path, body -> if (practice) throw LoginException(LoginProblem.NOT_POSSIBLE) else auth.askLogin(path, body) },
    )

    private fun lazyKeys(): () -> PhoneKeys {
        val keys by lazy { if (practice) PracticeKeys else KeystorePhoneKeys(loginMemory) }
        return { keys }
    }

    /** Connectivity check used to skip sync ticks that would certainly fail. */
    val network: NetworkMonitor = NetworkMonitor(context.applicationContext)
}

private class DeviceClock(private val context: Context) : PhoneClock {
    override fun running() = SystemClock.elapsedRealtime()
    override fun wall() = System.currentTimeMillis()
    override fun start() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}

/** Codes to look at in developer mode. They open nothing. */
private object PracticeKeys : PhoneKeys {
    override val deviceId = "practice"
    override val publicKey = ""
    override val codeKey = ByteArray(20) { it.toByte() }
    override fun sign(message: String) = ""
}
