package com.teamposhan.biomed.data.local

import android.content.Context
import android.content.SharedPreferences
import com.teamposhan.biomed.data.remote.AppwriteSyncRepository
import com.teamposhan.biomed.data.remote.AuthRepository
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

    /** Which number is logged in, and the login that is under way. */
    val loginMemory: SharedPreferences = context.applicationContext.getSharedPreferences(prefix + "login", Context.MODE_PRIVATE)

    /** Connectivity check used to skip sync ticks that would certainly fail. */
    val network: NetworkMonitor = NetworkMonitor(context.applicationContext)
}
