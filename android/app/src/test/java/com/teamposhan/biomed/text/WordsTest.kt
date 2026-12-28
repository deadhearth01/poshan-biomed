package com.teamposhan.biomed.text

import com.teamposhan.biomed.domain.growth.GrowthInterpretation
import com.teamposhan.biomed.domain.immunization.ImmunizationSchedule
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.domain.milestones.AgeBand
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import com.teamposhan.biomed.domain.risk.ProphylaxisStatus
import com.teamposhan.biomed.domain.risk.RicketsSign
import com.teamposhan.biomed.domain.risk.VitaminDCounselling
import com.teamposhan.biomed.domain.skin.SkinType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every phrase the app can show has a Hindi and a Telugu one, and the places for numbers and
 * names survived. A phrase added in English without its translations fails here.
 */
class WordsTest {
    private val tables = listOf("hi", "te").associateWith { l -> File("src/main/assets/words/$l.tsv").readLines() }
    private val words = tables.mapValues { Words.read(it.value.asSequence()) }
    private val script = mapOf("hi" to '\u0900'..'\u097F', "te" to '\u0C00'..'\u0C7F')

    private fun missing(phrases: Collection<String>) = words.flatMap { (language, table) -> phrases.filter { it !in table }.map { "$language: $it" } }

    /** The text of each tr("…") in the code, with "a" + "b" joined. */
    private fun inTheCode(): Set<String> {
        val literal = "\"((?:[^\"\\\\]|\\\\.)*)\""
        val call = Regex("\\btr\\(\\s*$literal((?:\\s*\\+\\s*$literal)*)")
        return sequenceOf("src/main/java", "../shared/src/commonMain/kotlin").flatMap { File(it).walk() }.filter { it.extension == "kt" }.flatMap { file ->
            call.findAll(file.readText()).map { m ->
                (m.groupValues[1] + Regex(literal).findAll(m.groupValues[2]).joinToString("") { it.groupValues[1] })
                    .replace("\\n", "\n").replace("\\\"", "\"").replace("\\u0964", "\u0964")
            }
        }.filter { it.any(Char::isLetter) }.toSet()
    }

    @Test fun `every phrase in the code is translated`() {
        val phrases = inTheCode()
        assertTrue("found only ${phrases.size}", phrases.size > 500)
        assertEquals(emptyList<String>(), missing(phrases))
    }

    @Test fun `every question and answer is translated`() {
        val phrases = buildSet {
            MilestoneBank.upTo(60f).forEach { add(it.text) }
            AgeBand.entries.forEach { add(it.label) }
            (0..60).flatMap { EarlyMarkerBank.forAge(it.toFloat()) }.forEach { add(it.text); add(it.rationale) }
            (0..60).flatMap { NutritionQuestionBank.forAge(it.toFloat()) }.plus(NutritionQuestionBank.backgroundQuestions).forEach { add(it.text); it.rationale?.let(::add) }
            RicketsSign.entries.forEach { add(it.question); add(it.whatToLookFor) }
            VitaminDCounselling.entries.forEach { add(it.question); add(it.advice) }
            ProphylaxisStatus.entries.forEach { add(it.label) }
            ImmunizationSchedule.doses.forEach { add(it.name); add(it.group) }
            SkinType.entries.forEach { add(it.itaLabel); add(it.plain) }
            listOf(-4f, -2.5f, -1.5f, 0f, 1.5f, 2.5f, 4f).forEach { z ->
                listOf(GrowthInterpretation.weightForAge(z), GrowthInterpretation.lengthForAge(z), GrowthInterpretation.bmiForAge(z)).forEach { add(it.label); add(it.detail) }
            }
        }
        assertEquals(emptyList<String>(), missing(phrases))
    }

    @Test fun `places for numbers and names are kept`() {
        val place = Regex("\\{\\d}")
        fun places(text: String) = place.findAll(text).map { it.value }.toSet()
        val lost = words.flatMap { (language, table) -> table.filter { (en, own) -> places(en) != places(own) }.map { "$language: ${it.key}" } }
        assertEquals(emptyList<String>(), lost)
    }

    /** A row pasted into the wrong table, or left in English. */
    @Test fun `each table is written in its own script`() {
        val other = mapOf("hi" to script.getValue("te"), "te" to script.getValue("hi"))
        words.forEach { (language, table) ->
            // The full stop of Hindi is shared, so letters only.
            assertEquals(emptyList<String>(), table.values.filter { v -> v.any { it.isLetter() && it in other.getValue(language) } })
            val same = table.filter { (en, own) -> en == own }.keys
            assertTrue("$language left in English: $same", same.all { it.length < 14 })
        }
    }

    @Test fun `no phrase is in a table twice`() = tables.forEach { (language, lines) ->
        val keys = lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore('\t') }
        assertEquals(language, emptySet<String>(), keys.groupBy { it }.filter { it.value.size > 1 }.keys)
    }

    @Test fun `a phrase without a translation is shown in English`() {
        val gaps = mutableListOf<String>()
        try {
            Words.use("hi", sequenceOf("# note", "", "Hello {0}\tनमस्ते {0}"))
            Words.onMissing = { gaps += it }
            assertEquals("नमस्ते Asha", tr("Hello {0}", "Asha"))
            assertEquals("Bye", tr("Bye"))
            assertEquals("Hello Asha", Words.inEnglish { tr("Hello {0}", "Asha") })
            assertEquals("hi", Words.language)
            assertEquals(listOf("Bye"), gaps)
        } finally {
            Words.onMissing = {}; Words.use("en", null)
        }
    }
}
