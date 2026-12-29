package com.teamposhan.biomed.ui

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.data.model.Measured
import com.teamposhan.biomed.data.model.AssessmentCategory
import android.app.Application
import com.teamposhan.biomed.data.local.PoshanContainer
import com.teamposhan.biomed.data.model.AssessmentAnswer
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.SessionStatus
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** What a caregiver's actions do to the stored record. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppViewModelTest {

    private lateinit var container: PoshanContainer
    private lateinit var vm: AppViewModel
    private val repo get() = container.repository

    private fun child(id: String, days: Long = 400) =
        ChildProfile(id, id, LocalDate.now().minusDays(days).toEpochDay(), Sex.FEMALE)

    @Before fun setUp() {
        container = PoshanContainer(RuntimeEnvironment.getApplication())
        vm = AppViewModel(container)
    }

    @Test fun `switching child never leaves the previous child's visit open`() {
        val a = child("a"); val b = child("b")
        vm.addChild(a); vm.addChild(b)
        vm.setActiveChild(a); vm.startSession(a); vm.toggleVaccine("bcg")
        vm.setActiveChild(b)
        assertTrue("open visit belongs to ${vm.session.value?.childId}", vm.session.value?.childId.let { it == null || it == "b" })
        vm.startSession(b)
        vm.saveGrowth(GrowthMeasurement(weightKg = 9f))
        assertNull(repo.latestSessionForChild("a")!!.growth)
        assertEquals(9f, repo.latestSessionForChild("b")!!.growth!!.weightKg)
        assertTrue(repo.latestSessionForChild("b")!!.givenVaccines.isEmpty())
    }

    @Test fun `switching back finds the unfinished visit again`() {
        val a = child("a"); val b = child("b")
        vm.addChild(a); vm.addChild(b)
        vm.setActiveChild(a)
        val visit = vm.startSession(a)
        vm.setActiveChild(b); vm.setActiveChild(a)
        assertEquals(visit.id, vm.startSession(a).id)
    }

    @Test fun `looking at a finished module does not create an empty visit`() {
        val a = child("a"); vm.addChild(a); vm.setActiveChild(a)
        val age = vm.ageMonths(a)
        val done = AssessmentSession(
            "old", "a", startedAt = System.currentTimeMillis() - 5 * 86_400_000L, completedAt = 1L,
            ageMonthsAtAssessment = age, status = SessionStatus.COMPLETED,
            answers = MilestoneBank.upTo(age).map { AssessmentAnswer(it.id, it.category, ResponseType.YES_OBSERVED) },
            nutritionAnswers = NutritionQuestionBank.forAge(age).associate { it.id to ResponseType.YES_OBSERVED },
        )
        repo.upsertSession(done)
        val opening = vm.openingOf(a, AppViewModel.Module.MILESTONES)
        assertEquals("old", (opening as AppViewModel.Opening.DoneBefore).session.id)
        assertEquals(1, repo.sessionsForChild("a").size)
    }

    @Test fun `severe malnutrition on the arm tape reaches the overall result`() {
        val a = child("a"); vm.addChild(a); vm.setActiveChild(a); vm.startSession(a)
        vm.saveGrowth(GrowthMeasurement(weightKg = 9f, heightCm = 75f, muacMm = 110f))
        assertEquals(RiskBand.REVIEW, vm.session.value!!.composite!!.band)
    }

    @Test fun `vaccines carry over to the next visit`() {
        val a = child("a"); vm.addChild(a); vm.setActiveChild(a)
        repo.upsertSession(AssessmentSession("old", "a", startedAt = 1L, status = SessionStatus.COMPLETED, givenVaccines = listOf("bcg")))
        val visit = vm.startSession(a)
        assertNotEquals("old", visit.id)
        assertEquals(listOf("bcg"), visit.givenVaccines)
    }

    @Test fun `one answer is given to the same skill at a younger age`() {
        val a = child("a").copy(dateOfBirthEpochDay = java.time.LocalDate.now().minusDays(335).toEpochDay()); vm.addChild(a); vm.setActiveChild(a); vm.startSession(a)
        val asked = vm.questionsFor(AssessmentCategory.SOCIAL_EMOTIONAL).single { "name" in it.text }
        vm.answer(asked.id, asked.category, ResponseType.NOT_YET)
        val given = vm.session.value!!.answers
        assertEquals(setOf("M7_9_COMMUNICATION_2", "M10_12_SOCIAL_EMOTIONAL_1"), given.map { it.questionId }.toSet())
        assertTrue(given.all { it.response == ResponseType.NOT_YET })
        // Changed: both change, and neither is there twice.
        vm.answer(asked.id, asked.category, ResponseType.YES_OBSERVED)
        assertEquals(2, vm.session.value!!.answers.count { it.response == ResponseType.YES_OBSERVED })
        // Nor does the second part ask it again.
        assertFalse(EarlyMarkerBank.toAsk(vm.session.value!!).any { "name" in it.text })
        assertEquals(ResponseType.YES_OBSERVED, EarlyMarkerBank.answers(vm.session.value!!).entries.single { "name" in EarlyMarkerBank.byId(it.key)!!.text }.value)
    }

    @Test fun `a weight of this week is not asked for again`() {
        val today = java.time.LocalDate.now().toEpochDay()
        val a = child("a"); vm.addChild(a); vm.setActiveChild(a)
        vm.addMeasurement(a, Measured(today - 300, 5f, 60f))
        vm.addMeasurement(a, Measured(today - 3, 9.1f, 75f))
        val visit = vm.startSession(a)
        assertEquals(9.1f, visit.growth!!.weightKg)
        assertNotNull(visit.growthZ!!.weightForAge)
        assertFalse(NutritionQuestionBank.toAsk(visit.ageMonthsAtAssessment, measured = true).any { it.id in visit.nutritionAnswers })
        // Added while the check is open: it takes the new one over.
        vm.addMeasurement(a, Measured(today, 9.3f, 75.5f))
        assertEquals(9.3f, vm.session.value!!.growth!!.weightKg)
        vm.removeMeasurement(a, today - 300)
        assertEquals(2, vm.activeChild.value!!.measurements.size)
    }

    @Test fun `deleting the active child leaves another child active`() {
        val a = child("a"); val b = child("b")
        vm.addChild(a); vm.addChild(b); vm.setActiveChild(a); vm.startSession(a)
        vm.deleteChild("a")
        assertEquals("b", vm.activeChild.value?.id)
        assertNull(vm.session.value)
        assertTrue(repo.sessionsForChild("a").isEmpty())
    }
}
