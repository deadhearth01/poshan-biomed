package com.teamposhan.biomed.data.remote

import com.teamposhan.biomed.data.model.AssessmentAnswer
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BackupDocumentsTest {
    private val child = ChildProfile("c", "Asha", 20_000, Sex.FEMALE, nutritionBackground = mapOf("home" to ResponseType.YES_OBSERVED))

    /** A first visit just before the fifth birthday, with every question answered. */
    private val longest = AssessmentSession(
        "8a5f0d5e-0000-4000-8000-000000000000", "c", ageMonthsAtAssessment = 59f,
        answers = MilestoneBank.upTo(59f).map { AssessmentAnswer(it.id, it.category, ResponseType.YES_OBSERVED) },
        attention = AttentionResult(engine = 1, outcome = "NOTHING_NOTED", standsOut = listOf("PEOPLE", "TALKERS", "FOLLOWING")),
        markerAnswers = mapOf("em" to ResponseType.MAYBE), nutritionAnswers = mapOf("food" to ResponseType.NOT_YET),
        vitaminDAnswers = mapOf("rs_wrist" to ResponseType.NOT_YET), prophylaxisStatus = "GIVING_DAILY", skinItaDegrees = 12.5,
    )

    @Test fun `the full record holds every answer and reads back the same`() {
        val record = BackupDocuments.assessment(longest, "o").getValue(BackupDocuments.RECORD) as String
        assertEquals(longest, Json.decodeFromString(AssessmentSession.serializer(), record))
        val own = BackupDocuments.child(child, "o").getValue(BackupDocuments.RECORD) as String
        assertEquals(child, Json.decodeFromString(ChildProfile.serializer(), own))
    }

    /** One value over its column's size and the server refuses the whole visit. */
    @Test fun `no column is ever longer than the server takes`() {
        BackupDocuments.assessment(longest, "o").forEach { (key, value) ->
            val limit = BackupDocuments.LIMITS[key] ?: return@forEach
            assertTrue("$key is ${(value as? String)?.length}", value == null || (value as String).length <= limit)
        }
        assertTrue(longest.answers.size > 100)
        assertEquals(BackupDocuments.needsRecord(longest), BackupDocuments.assessment(longest, "o")["answers_json"] == "[]")
        assertFalse(BackupDocuments.needsRecord(longest.copy(answers = longest.answers.take(20))))
    }

    /** The app, the setup script and the server function each list the columns. They have to agree. */
    @Test fun `the server setup has every column the app sends`() {
        val script = File("../../appwrite/schema.ps1").readText()
        val function = File("../../appwrite/functions/schema-provisioner/index.js").readText()
        fun inScript(table: String) = Regex("Attr \"$table\" \"\\w+\"\\s+@\\{ key=\"(\\w+)\"(?:; size=(\\d+))?").findAll(script).associate { it.groupValues[1] to it.groupValues[2] }
        fun inFunction(table: String) = Regex("\\['(\\w+)', '\\w+', \\{(?: size: (\\d+))?").findAll(function.substringAfter("  $table: [").substringBefore("\n  ],")).associate { it.groupValues[1] to it.groupValues[2] }
        for ((table, sent) in mapOf("children" to BackupDocuments.child(child, "o"), "assessments" to BackupDocuments.assessment(longest, "o"))) {
            assertEquals(table, sent.keys, inScript(table).keys)
            assertEquals(table, inScript(table), inFunction(table))
        }
        for (table in listOf("profiles", "growth_records", "attention_records", "vitamin_d_records")) assertEquals(table, inScript(table), inFunction(table))
        BackupDocuments.LIMITS.forEach { (key, size) -> assertEquals(key, size.toString(), inScript("assessments")[key]) }
    }
}
