package com.teamposhan.biomed.data.remote

import android.content.Context
import com.teamposhan.biomed.BuildConfig
import io.appwrite.Client
import io.appwrite.services.Account
import io.appwrite.services.Databases
import io.appwrite.services.Functions
import io.appwrite.services.Storage

/**
 * Single Appwrite client for the process. The SDK persists the session cookie in
 * SharedPreferences, so login survives restarts without us storing any token.
 *
 * When APPWRITE_ENABLED is false (default until a project id is configured) the app runs
 * purely offline and every remote call is skipped by the repositories.
 */
object AppwriteService {

    private lateinit var context: Context

    // Built on first use. Setting up a network client while the app opens held up the first
    // page, also on phones that never back anything up.
    val client: Client by lazy { Client(context).setEndpoint(endpoint).setProject(BuildConfig.APPWRITE_PROJECT_ID) }
    val account: Account by lazy { Account(client) }
    val databases: Databases by lazy { Databases(client) }
    val storage: Storage by lazy { Storage(client) }
    val functions: Functions by lazy { Functions(client) }

    val isConfigured: Boolean
        get() = BuildConfig.APPWRITE_ENABLED && BuildConfig.APPWRITE_PROJECT_ID.isNotBlank()

    /** Collection ids created in the Poshan Appwrite database. */
    object Collections {
        const val PROFILES = "profiles"
        const val CHILDREN = "children"
        const val ASSESSMENTS = "assessments"
        const val GROWTH = "growth_records"
        const val ATTENTION = "attention_records"
        const val VITAMIN_D = "vitamin_d_records"
    }

    val databaseId: String get() = BuildConfig.APPWRITE_DATABASE_ID

    val projectId: String get() = BuildConfig.APPWRITE_PROJECT_ID

    /**
     * Appwrite refuses every request when the endpoint is missing the API version segment,
     * so tolerate `https://host` and `https://host/` in the build config.
     */
    val endpoint: String
        get() {
            val raw = BuildConfig.APPWRITE_ENDPOINT.trim().trimEnd('/')
            return if (raw.endsWith("/v1")) raw else "$raw/v1"
        }

    fun init(context: Context) {
        this.context = context.applicationContext
    }
}
