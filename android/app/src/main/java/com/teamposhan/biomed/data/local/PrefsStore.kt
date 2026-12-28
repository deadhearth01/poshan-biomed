package com.teamposhan.biomed.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "poshan_prefs")

class PrefsStore(private val context: Context) {

    private object Keys {
        val language = stringPreferencesKey("language")
        val consented = booleanPreferencesKey("consented")
        val onboarded = booleanPreferencesKey("onboarded")
        val role = stringPreferencesKey("role")
        val activeChildId = stringPreferencesKey("active_child_id")
        val backup = booleanPreferencesKey("backup")
        val askLoginAfter = longPreferencesKey("ask_login_after")
    }

    val language: Flow<String> = context.dataStore.data.map { it[Keys.language] ?: "en" }
    val consented: Flow<Boolean> = context.dataStore.data.map { it[Keys.consented] ?: false }
    val onboarded: Flow<Boolean> = context.dataStore.data.map { it[Keys.onboarded] ?: false }
    val role: Flow<String> = context.dataStore.data.map { it[Keys.role] ?: "" }
    val activeChildId: Flow<String> = context.dataStore.data.map { it[Keys.activeChildId] ?: "" }

    /**
     * Whether records may leave this phone. Off until someone turns it on, which is what the
     * consent page promises. People who agreed before the question existed were already being
     * backed up, and keep what they had until they change it.
     */
    val backup: Flow<Boolean> = context.dataStore.data.map { it[Keys.backup] ?: (it[Keys.consented] ?: false) }


    /** "Later" on the reminder to log in: it comes back after this time. */
    val askLoginAfter: Flow<Long> = context.dataStore.data.map { it[Keys.askLoginAfter] ?: 0L }
    suspend fun setAskLoginAfter(at: Long) = context.dataStore.edit { it[Keys.askLoginAfter] = at }

    /** Empty until one was chosen: then the phone's own language is used, if the app has it. */
    suspend fun currentLanguage(): String = context.dataStore.data.first()[Keys.language].orEmpty()
    suspend fun isOnboarded(): Boolean = onboarded.first()

    suspend fun setLanguage(code: String) = context.dataStore.edit { it[Keys.language] = code }
    suspend fun setConsented(value: Boolean) = context.dataStore.edit { it[Keys.consented] = value }
    suspend fun setBackup(value: Boolean) = context.dataStore.edit { it[Keys.backup] = value }
    suspend fun setOnboarded(value: Boolean) = context.dataStore.edit { it[Keys.onboarded] = value }
    suspend fun setRole(value: String) = context.dataStore.edit { it[Keys.role] = value }
    suspend fun setActiveChild(id: String) = context.dataStore.edit { it[Keys.activeChildId] = id }
}
