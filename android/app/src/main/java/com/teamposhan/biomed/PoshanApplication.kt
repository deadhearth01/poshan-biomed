package com.teamposhan.biomed

import android.app.Application
import com.teamposhan.biomed.data.local.PoshanContainer
import com.teamposhan.biomed.data.remote.AppwriteService
import com.teamposhan.biomed.data.sync.NetworkMonitor
import com.teamposhan.biomed.data.sync.SyncWorker
import com.teamposhan.biomed.locale.AppLocale
import com.teamposhan.biomed.ui.dev.DeveloperMode
import kotlinx.coroutines.runBlocking

class PoshanApplication : Application() {

    lateinit var container: PoshanContainer
        private set

    /** What developer mode works in. The jobs in the background only know the real one. */
    val practice: PoshanContainer by lazy { PoshanContainer(this, practice = true) }
    val developer: DeveloperMode by lazy { DeveloperMode(this) }

    private var networkMonitor: NetworkMonitor? = null

    override fun onCreate() {
        super.onCreate()
        container = PoshanContainer(this)
        AppwriteService.init(this)

        // Restore the saved language before any UI is created.
        runCatching {
            val stored = runBlocking { container.prefs.currentLanguage() }
            if (stored.isNotBlank()) AppLocale.apply(stored)
        }

        // Backup: periodic while online, plus an attempt whenever the connection returns.
        // Without a server to send to there is nothing to wake the phone for.
        if (AppwriteService.isConfigured) {
            SyncWorker.schedule(this)
            networkMonitor = NetworkMonitor(this).also { it.start() }
        }

        // Daily check for vaccine doses that have fallen due or overdue. The schedule is
        // already computed on every immunisation screen; this is what makes the app say so
        // without waiting for the caregiver to go looking.
        com.teamposhan.biomed.data.reminder.VaccineReminderWorker.schedule(this)
    }

    override fun onTerminate() {
        networkMonitor?.stop()
        super.onTerminate()
    }
}
