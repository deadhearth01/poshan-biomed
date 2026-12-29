package com.teamposhan.biomed.data.remote

import com.teamposhan.biomed.data.model.AssessmentAnswer
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.CategoryResult
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.CompositeRisk
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.NutritionData
import com.teamposhan.biomed.data.model.VitaminDResult
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * What the copy on the server holds, field by field, as `appwrite/schema.ps1` defines it.
 *
 * The columns are for looking things up. The whole record is in [RECORD]: for a long time only
 * the columns were sent, so the answers of parts 2 and 3, the feeding and household answers,
 * the drops and the skin reading never left the phone while the app said that everything was
 * backed up. The full record is what a lost phone can be put back from.
 */
internal object BackupDocuments {

    /** Added to the server's tables later; a server without it still takes the columns. */
    const val RECORD = "record_json"

    /** The sizes of the text columns in the schema. A longer value makes the server refuse the document. */
    val LIMITS = mapOf(
        "answers_json" to 16_384, "growth_json" to 2_048, "nutrition_json" to 4_096, "attention_json" to 4_096,
        "vitamin_d_json" to 4_096, "given_vaccines_json" to 4_096, "category_results_json" to 8_192, "composite_json" to 4_096,
    )

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val compact = Json { ignoreUnknownKeys = true }
    private val strings = ListSerializer(String.serializer())

    fun child(child: ChildProfile, ownerId: String): Map<String, Any?> = mapOf(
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
        RECORD to compact.encodeToString(ChildProfile.serializer(), child),
    )

    fun assessment(session: AssessmentSession, ownerId: String): Map<String, Any?> = mapOf(
        "assessment_id" to session.id,
        "child_id" to session.childId,
        "assessment_date" to session.startedAt,
        "age_months" to session.ageMonthsAtAssessment,
        "corrected_age_months" to session.correctedAgeMonths,
        "answers_json" to json.encodeToString(ListSerializer(AssessmentAnswer.serializer()), session.answers),
        "growth_json" to session.growth?.let { json.encodeToString(GrowthMeasurement.serializer(), it) },
        "nutrition_json" to session.nutrition?.let { json.encodeToString(NutritionData.serializer(), it) },
        "attention_json" to session.attention?.let { json.encodeToString(AttentionResult.serializer(), it.copy(movement = null)) },
        "vitamin_d_json" to session.vitaminD?.let { json.encodeToString(VitaminDResult.serializer(), it) },
        "given_vaccines_json" to json.encodeToString(strings, session.givenVaccines),
        "category_results_json" to json.encodeToString(ListSerializer(CategoryResult.serializer()), session.categoryResults),
        "composite_json" to session.composite?.let { json.encodeToString(CompositeRisk.serializer(), it) },
        "dq" to session.dq?.dq,
        "status" to session.status.name,
        "assessor_role" to session.assessorRole.name,
        "owner_id" to ownerId,
        RECORD to compact.encodeToString(AssessmentSession.serializer(), session),
    ).mapValues { (key, value) ->
        // Half a list is not a list. The value is left out and is whole in the full record.
        if (tooLong(key, value)) if ((value as String).startsWith("[")) "[]" else "" else value
    }

    /** Whether something of this visit fits only in the full record. */
    fun needsRecord(session: AssessmentSession): Boolean =
        json.encodeToString(ListSerializer(AssessmentAnswer.serializer()), session.answers).length > LIMITS.getValue("answers_json")

    private fun tooLong(key: String, value: Any?) = value is String && value.length > (LIMITS[key] ?: Int.MAX_VALUE)
}
