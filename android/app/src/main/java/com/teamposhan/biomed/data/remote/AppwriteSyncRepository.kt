package com.teamposhan.biomed.data.remote

import android.content.SharedPreferences
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.text.tr
import io.appwrite.Permission
import io.appwrite.Role
import io.appwrite.exceptions.AppwriteException
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Pushes locally collected screening data to Appwrite. The app is offline-first, so this
 * runs opportunistically: if there is no network, no session, or the collections are not
 * provisioned, it reports exactly why and the local data stays intact.
 *
 * Permission model: each document is private to its owner. Note that a client SDK may only
 * grant roles it actually holds — `user:<id>`, `users`, `any`. Granting `label:admin` from
 * the device is rejected by Appwrite with 401 `user_unauthorized`, which used to fail every
 * single write. Admin-wide read access is therefore granted at the *collection* level by
 * appwrite/schema.ps1 instead of per document.
 */
class AppwriteSyncRepository(
    private val auth: AuthRepository,
    /** Remembers between runs what the server already has. */
    private val memory: SharedPreferences,
    /** Asked before anything is sent: the person's own choice about backup. */
    private val allowed: suspend () -> Boolean,
) {

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private val stringListSerializer = ListSerializer(String.serializer())

    data class SyncReport(
        val attempted: Int = 0,
        val uploaded: Int = 0,
        val failed: Int = 0,
        val message: String = "",
        /** True when a later attempt has a realistic chance of succeeding. */
        val retryable: Boolean = false,
    ) {
        val ok: Boolean get() = failed == 0 && uploaded > 0
    }

    /**
     * What the server last accepted for each document, as a digest of its contents.
     *
     * Kept on the phone. The background job runs every quarter of an hour, usually in a fresh
     * process, and with this held in memory only it sent every child and every visit again each
     * time. Once a week everything is sent once more, which repairs anything changed or lost on
     * the server.
     */
    private val accepted = ConcurrentHashMap<String, String>()

    private fun recall(ownerId: String) {
        val week = System.currentTimeMillis() / WEEK_MS
        accepted.clear()
        if (memory.getString(OWNER, null) == ownerId && memory.getLong(SINCE, -1) == week) {
            memory.all.forEach { (key, value) -> if (value is String && key != OWNER && !key.startsWith(DELETE)) accepted[key] = value }
        } else {
            val waiting = memory.all.keys.filter { it.startsWith(DELETE) }
            memory.edit().clear().putString(OWNER, ownerId).putLong(SINCE, week)
                .apply { waiting.forEach { putString(it, "") } }.apply()
        }
    }

    private fun waitingDeletes() = memory.all.keys.filter { it.startsWith(DELETE) }

    /**
     * Notes that a child was deleted on this phone, so the copy on the server goes as well.
     *
     * Only ever from someone pressing delete. Working it out from what is missing here would
     * wipe the backup on the day the phone's own file is lost, which is the day it is for.
     */
    fun forget(childId: String, sessionIds: List<String>) {
        if (memory.getString(OWNER, null) == null) return
        memory.edit().apply {
            putString("$DELETE${AppwriteService.Collections.CHILDREN}/$childId", "")
            for (id in sessionIds) {
                putString("$DELETE${AppwriteService.Collections.ASSESSMENTS}/$id", "")
                putString("$DELETE${AppwriteService.Collections.ATTENTION}/${subDocumentId(id, "attn")}", "")
                putString("$DELETE${AppwriteService.Collections.VITAMIN_D}/${subDocumentId(id, "vitd")}", "")
                putString("$DELETE${AppwriteService.Collections.GROWTH}/${subDocumentId(id, "growth")}", "")
            }
        }.apply()
    }

    private suspend fun sendDeletes() {
        for (key in waitingDeletes()) {
            val (collection, document) = key.removePrefix(DELETE).split('/', limit = 2)
            val gone = try {
                AppwriteService.databases.deleteDocument(AppwriteService.databaseId, collection, document)
                true
            } catch (e: AppwriteException) {
                e.code == 404
            } catch (e: Throwable) {
                return // No connection: the rest would fail the same way. They wait for the next run.
            }
            if (gone) memory.edit().remove(key).remove("$collection/$document").apply()
        }
    }

    /** Result of a single document write. */
    private sealed interface Outcome {
        object Ok : Outcome
        data class Fail(val what: String, val why: String, val retryable: Boolean) : Outcome
    }

    suspend fun syncAll(
        profile: UserProfile?,
        children: List<ChildProfile>,
        sessions: List<AssessmentSession>,
    ): SyncReport = withContext(Dispatchers.IO) {
        if (!AppwriteService.isConfigured) {
            return@withContext SyncReport(message = tr("Saved on this phone."))
        }
        val wanted = allowed()
        // Someone who deleted a child wants the copy gone too, also after turning backup off.
        if (!wanted && waitingDeletes().isEmpty()) return@withContext SyncReport(message = tr("Off. Records stay on this phone only."))

        val ownerId = try {
            auth.ensureRemoteSession()
        } catch (e: Throwable) {
            val why = e.message?.takeIf { it.isNotBlank() } ?: (e::class.simpleName ?: "unknown error")
            return@withContext SyncReport(
                failed = 1,
                message = if (isTransient(e)) tr("Saved on this phone. The cloud could not be reached.") else tr("Backup could not sign in: {0}", why),
                retryable = isTransient(e),
            )
        } ?: return@withContext SyncReport(message = tr("Saved on this phone."))

        recall(ownerId)
        sendDeletes()
        if (!wanted) return@withContext SyncReport(message = tr("Off. Records stay on this phone only."))
        val perms = ownerPermissions(ownerId)
        val outcomes = mutableListOf<Outcome>()

        // Every record is attempted independently: one bad document never stops the rest.
        profile?.let { outcomes += uploadProfile(it, perms) }
        children.forEach { child -> outcomes += uploadChild(child, ownerId, perms) }
        sessions.forEach { session -> outcomes += uploadSession(session, ownerId, perms) }

        val failures = outcomes.filterIsInstance<Outcome.Fail>()
        val uploaded = outcomes.size - failures.size

        SyncReport(
            attempted = outcomes.size,
            uploaded = uploaded,
            failed = failures.size,
            message = when {
                outcomes.isEmpty() -> tr("Nothing to back up yet")
                failures.isEmpty() -> tr("Everything is backed up")
                // Show the actual server reason, not "n of m failed".
                else -> tr("{0} of {1} could not be backed up", failures.size, outcomes.size) + " (${failures.first().what}: ${failures.first().why})"
            },
            // Retry only when at least one failure could plausibly clear itself.
            retryable = failures.any { it.retryable },
        )
    }

    private fun ownerPermissions(ownerId: String): List<String> = listOf(
        Permission.read(Role.user(ownerId)),
        Permission.update(Role.user(ownerId)),
        Permission.delete(Role.user(ownerId)),
    )

    /**
     * createDocument, falling back to updateDocument when the document already exists so
     * repeated syncs are idempotent. Any other failure is reported verbatim.
     */
    private suspend fun upsert(
        collection: String,
        documentId: String,
        data: Map<String, Any?>,
        perms: List<String>,
    ): Outcome {
        val clean = data.filterValues { it != null }
        val what = "$collection/$documentId"
        val digest = digestOf(clean)
        if (accepted[what] == digest) return Outcome.Ok
        return send(collection, documentId, clean, perms, what)
            .also {
                if (it is Outcome.Ok) {
                    accepted[what] = digest
                    memory.edit().putString(what, digest).apply()
                }
            }
    }

    private suspend fun send(
        collection: String,
        documentId: String,
        clean: Map<String, Any?>,
        perms: List<String>,
        what: String,
    ): Outcome {
        try {
            AppwriteService.databases.createDocument(
                databaseId = AppwriteService.databaseId,
                collectionId = collection,
                documentId = documentId,
                data = clean,
                permissions = perms,
            )
            return Outcome.Ok
        } catch (create: AppwriteException) {
            val alreadyExists = create.code == 409 ||
                create.type == "document_already_exists"
            if (!alreadyExists) {
                return Outcome.Fail(what, describe(create), isTransient(create))
            }
            return try {
                AppwriteService.databases.updateDocument(
                    databaseId = AppwriteService.databaseId,
                    collectionId = collection,
                    documentId = documentId,
                    data = clean,
                )
                Outcome.Ok
            } catch (update: AppwriteException) {
                Outcome.Fail(what, describe(update), isTransient(update))
            } catch (update: Throwable) {
                Outcome.Fail(what, update.message ?: "network error", isTransient(update))
            }
        } catch (create: Throwable) {
            return Outcome.Fail(what, create.message ?: "network error", isTransient(create))
        }
    }

    /** Human-readable, actionable text for an Appwrite failure. */
    private fun describe(e: AppwriteException): String {
        val msg = e.message?.takeIf { it.isNotBlank() } ?: "unknown error"
        val hint = when {
            e.type == "collection_not_found" || e.type == "database_not_found" ->
                " — run appwrite/schema.ps1 to provision the database."
            e.type == "user_unauthorized" ->
                " — the collection does not grant create to role \"users\"; run appwrite/schema.ps1."
            e.type == "document_invalid_structure" || e.code == 400 ->
                " — the schema is out of date; run appwrite/schema.ps1."
            else -> ""
        }
        return "$msg (code ${e.code})$hint"
    }

    /** Transient = worth retrying later; a schema or permission error is not. */
    private fun isTransient(e: Throwable): Boolean = when (e) {
        is AppwriteException -> e.code == null || e.code == 0 || e.code == 429 || (e.code ?: 0) >= 500
        is IOException -> true
        else -> e.cause?.let { it is IOException } ?: false
    }

    private suspend fun uploadProfile(profile: UserProfile, perms: List<String>): Outcome = upsert(
        collection = AppwriteService.Collections.PROFILES,
        documentId = profile.id,
        data = mapOf(
            "user_id" to profile.id,
            "role" to profile.role.name,
            "display_name" to profile.displayName,
            "phone" to profile.phone,
            "relationship" to profile.relationship,
            "location" to profile.location,
            "anganwadi_name" to profile.anganwadiName,
            "anganwadi_code" to profile.anganwadiCode,
            "facility_name" to profile.facilityName,
            "hfr_id" to profile.hfrId,
            "employee_id" to profile.employeeId,
            "is_guest" to profile.isGuest,
        ),
        perms = perms,
    )

    private suspend fun uploadChild(child: ChildProfile, ownerId: String, perms: List<String>): Outcome = upsert(
        collection = AppwriteService.Collections.CHILDREN,
        documentId = child.id,
        data = mapOf(
            "child_id" to child.id,
            "name" to child.name,
            "date_of_birth_epoch_day" to child.dateOfBirthEpochDay,
            "gender" to child.sex.name,
            "born_premature" to child.bornPremature,
            "gestational_age_weeks" to child.gestationalAgeWeeks,
            "parent_name" to child.parentName,
            "parent_mobile" to child.parentMobile,
            "village" to child.village,
            "created_by_role" to child.createdByRole.name,
            "owner_id" to ownerId,
        ),
        perms = perms,
    )

    /** One assessment can produce up to four documents; each is reported separately. */
    private suspend fun uploadSession(
        session: AssessmentSession,
        ownerId: String,
        perms: List<String>,
    ): List<Outcome> {
        val outcomes = mutableListOf<Outcome>()

        outcomes += upsert(
            collection = AppwriteService.Collections.ASSESSMENTS,
            documentId = session.id,
            data = mapOf(
                "assessment_id" to session.id,
                "child_id" to session.childId,
                "assessment_date" to session.startedAt,
                "age_months" to session.ageMonthsAtAssessment,
                "corrected_age_months" to session.correctedAgeMonths,
                "answers_json" to json.encodeToString(
                    ListSerializer(com.teamposhan.biomed.data.model.AssessmentAnswer.serializer()),
                    session.answers,
                ),
                "growth_json" to session.growth?.let { json.encodeToString(com.teamposhan.biomed.data.model.GrowthMeasurement.serializer(), it) },
                "nutrition_json" to session.nutrition?.let { json.encodeToString(com.teamposhan.biomed.data.model.NutritionData.serializer(), it) },
                "attention_json" to session.attention?.let { json.encodeToString(com.teamposhan.biomed.data.model.AttentionResult.serializer(), it) },
                "vitamin_d_json" to session.vitaminD?.let { json.encodeToString(com.teamposhan.biomed.data.model.VitaminDResult.serializer(), it) },
                "given_vaccines_json" to json.encodeToString(stringListSerializer, session.givenVaccines),
                "category_results_json" to json.encodeToString(
                    ListSerializer(com.teamposhan.biomed.data.model.CategoryResult.serializer()),
                    session.categoryResults,
                ),
                "composite_json" to session.composite?.let { json.encodeToString(com.teamposhan.biomed.data.model.CompositeRisk.serializer(), it) },
                "dq" to session.dq?.dq,
                "status" to session.status.name,
                "assessor_role" to session.assessorRole.name,
                "owner_id" to ownerId,
            ),
            perms = perms,
        )

        session.attention?.let { a ->
            outcomes += upsert(
                collection = AppwriteService.Collections.ATTENTION,
                documentId = subDocumentId(session.id, "attn"),
                data = mapOf(
                    "child_id" to session.childId,
                    "task_type" to a.taskType.name,
                    "valid_frame_ratio" to a.validFrameRatio,
                    "on_screen_ratio" to a.onScreenRatio,
                    "social_attention_ratio" to a.socialAttentionRatio,
                    "blink_rate" to a.blinkRatePerMin,
                    "engagement_index" to a.engagementIndex,
                    "band" to a.band.name,
                    "inconclusive" to a.inconclusive,
                    "record_date" to session.startedAt,
                    "owner_id" to ownerId,
                ),
                perms = perms,
            )
        }
        session.vitaminD?.let { v ->
            outcomes += upsert(
                collection = AppwriteService.Collections.VITAMIN_D,
                documentId = subDocumentId(session.id, "vitd"),
                data = mapOf(
                    "child_id" to session.childId,
                    "score" to v.score,
                    "band" to v.band.name,
                    "factors_json" to json.encodeToString(stringListSerializer, v.factors),
                    "record_date" to session.startedAt,
                    "owner_id" to ownerId,
                ),
                perms = perms,
            )
        }
        session.growth?.let { g ->
            outcomes += upsert(
                collection = AppwriteService.Collections.GROWTH,
                documentId = subDocumentId(session.id, "growth"),
                data = mapOf(
                    "child_id" to session.childId,
                    "record_date" to g.dateMillis,
                    "weight_kg" to g.weightKg,
                    "height_cm" to g.heightCm,
                    // MUAC is millimetres; it was previously written into the
                    // head_circumference_cm column, which both misnamed it and implied
                    // the wrong unit.
                    "muac_mm" to g.muacMm,
                    "owner_id" to ownerId,
                ),
                perms = perms,
            )
        }
        return outcomes
    }

    /**
     * Appwrite document ids are limited to 36 characters. Session ids are 36-char UUIDs, so
     * appending a suffix would overflow; keep the suffix and trim the uuid instead. The
     * result is stable for a given session, which keeps the upsert idempotent.
     */
    private fun subDocumentId(sessionId: String, suffix: String): String {
        val keep = MAX_DOCUMENT_ID - suffix.length - 1
        val head = sessionId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        return (if (head.length > keep) head.take(keep) else head) + "_" + suffix
    }

    private companion object {
        const val OWNER = "owner"
        const val SINCE = "week"
        const val DELETE = "delete:"
        const val WEEK_MS = 7 * 86_400_000L

        const val MAX_DOCUMENT_ID = 36

        fun digestOf(data: Map<String, Any?>): String =
            MessageDigest.getInstance("SHA-256")
                .digest(data.toSortedMap().toString().toByteArray())
                .joinToString("") { "%02x".format(it) }
    }
}
