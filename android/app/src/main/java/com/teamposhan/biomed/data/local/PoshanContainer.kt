package com.teamposhan.biomed.data.local

import android.content.Context
import android.content.SharedPreferences
import com.teamposhan.biomed.data.remote.AppwriteSyncRepository
import com.teamposhan.biomed.data.remote.AuthRepository
import com.teamposhan.biomed.data.repo.PoshanRepository
import com.teamposhan.biomed.data.sync.NetworkMonitor
import kotlinx.coroutines.flow.first

/**
 * Lightweight manual dependency container (no annotation processing required).
 */
class PoshanContainer(context: Context) {
    val prefs: PrefsStore = PrefsStore(context.applicationContext)
    val repository: PoshanRepository = PoshanRepository(context.applicationContext)
    val auth: AuthRepository = AuthRepository()
    val sync: AppwriteSyncRepository = AppwriteSyncRepository(
        auth,
        memory = context.applicationContext.getSharedPreferences("backup-sent", Context.MODE_PRIVATE),
        allowed = { prefs.backup.first() },
    )

    /** Which number is logged in, and the login that is under way. */
    val loginMemory: SharedPreferences = context.applicationContext.getSharedPreferences("login", Context.MODE_PRIVATE)

    /** Connectivity check used to skip sync ticks that would certainly fail. */
    val network: NetworkMonitor = NetworkMonitor(context.applicationContext)
}
