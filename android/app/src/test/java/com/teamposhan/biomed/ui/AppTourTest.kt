package com.teamposhan.biomed.ui

import androidx.lifecycle.ViewModelProvider
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.teamposhan.biomed.data.local.PoshanContainer
import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import com.teamposhan.biomed.locale.Phrases
import com.teamposhan.biomed.text.Words
import com.teamposhan.biomed.ui.navigation.Routes
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Opens every page of the real app, with real data behind it, in each language.
 *
 * It fails when a page cannot be shown at all: a crash, a missing translation argument, a
 * route that no longer exists. With POSHAN_SHOTS set to a folder it also writes a picture of
 * each page there, which is the quickest way to see what a change did to all of them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppTourTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tour(language: String, look: String = language) {
        val container = PoshanContainer(RuntimeEnvironment.getApplication())
        val child = ChildProfile("c", "Asha", LocalDate.now().minusDays(440).toEpochDay(), Sex.FEMALE)
        container.repository.setProfile(UserProfile("p", UserRole.PARENT, "Meena"))
        runBlocking { container.prefs.setOnboarded(true); container.prefs.setActiveChild("c") }
        // A visit that is well under way, entered the way a caregiver would.
        AppViewModel(container).apply {
            addChild(child); setActiveChild(child); startSession(child)
            val age = visitAgeMonths(child)
            MilestoneBank.upTo(age).forEachIndexed { i, q -> answer(q.id, q.category, if (i % 9 == 4) ResponseType.NOT_YET else ResponseType.YES_OBSERVED) }
            NutritionQuestionBank.forAge(age).forEach { answerNutrition(it.id, ResponseType.YES_OBSERVED) }
            EarlyMarkerBank.forAge(age).take(4).forEach { answerMarker(it.id, ResponseType.MAYBE) }
            saveGrowth(GrowthMeasurement(weightKg = 8.1f, heightCm = 74.5f, muacMm = 131f))
            finalize()
        }
        lateinit var nav: NavHostController
        // Every phrase the pages ask for that this language does not have.
        val untranslated = sortedSetOf<String>()
        Phrases.load(rule.activity)
        assertEquals(language, Words.language)
        Words.onMissing = { untranslated += it }
        rule.mainClock.autoAdvance = false
        rule.setContent { nav = rememberNavController(); PoshanApp(container, nav) }
        fun settle() = repeat(6) { rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }
        // The first page waits for what is stored on the phone, which takes longer on a busy computer.
        val until = System.currentTimeMillis() + 20_000
        do { settle(); Thread.sleep(20) } while (runCatching { nav.graph }.isFailure && System.currentTimeMillis() < until)
        // Home does this when a part of the visit is opened.
        rule.runOnUiThread { ViewModelProvider(rule.activity, AppViewModelFactory(container))[AppViewModel::class.java].startSession(child) }
        val visit = container.repository.latestSessionForChild("c")!!
        val category = AssessmentCategory.entries.first()
        val pages = listOf(
            Routes.HOME, Routes.TIMELINE, Routes.CHILD_LIST, Routes.childDetail("c"), Routes.childEdit("c"), Routes.PROFILE, Routes.CHILD_FORM,
            Routes.ASSESSMENT_INTRO, Routes.CATEGORY_OVERVIEW, Routes.categoryIntro(category.name), Routes.question(category.name), Routes.categoryReview(category.name),
            Routes.NUTRITION, Routes.NUTRITION_QUESTIONS, Routes.NUTRITION_BACKGROUND, Routes.NUTRITION_RESULT, Routes.ASSESSMENT_REVIEW,
            Routes.ATTENTION_INTRO, Routes.ATTENTION_RESULT, Routes.EARLY_MARKERS_INTRO, Routes.EARLY_MARKERS_QUESTIONS, Routes.EARLY_MARKERS_RESULT,
            Routes.VITAMIN_D, Routes.IMMUNIZATION, Routes.RESULT, Routes.sessionReport(visit.id), Routes.ABOUT, Routes.REPORT, Routes.GROWTH, Routes.growthChart("WEIGHT"),
            Routes.moduleDetail("MILESTONES"), Routes.moduleDetail("ATTENTION"),
            Routes.LANGUAGE, Routes.GUIDE, Routes.LOGIN, Routes.LOGIN_CODE, Routes.CONSENT, Routes.PERMISSIONS, Routes.USER_TYPE, Routes.PROFILE_SETUP,
        )
        pages.forEachIndexed { i, route ->
            if (route != Routes.HOME) rule.runOnUiThread { nav.navigate(route) }
            settle()
            shot("tour-$look-%02d-%s".format(i, route.replace(Regex("[^A-Za-z_]"), "_").take(28)))
            if (route != Routes.HOME) rule.runOnUiThread { nav.popBackStack() }
        }
        Words.onMissing = {}
        System.getenv("POSHAN_SHOTS")?.let { File(it, "untranslated-$language.txt").writeText(untranslated.joinToString("\n")) }
        assertEquals("Shown in English to a $language reader", emptySet<String>(), untranslated.toSet())
    }

    @After fun backToEnglish() = Words.use("en", null)

    @Test @Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-xhdpi")
    fun `every page in English`() = tour("en")

    @Test @Config(sdk = [34], application = Application::class, qualifiers = "te-rIN-w360dp-h760dp-xhdpi")
    fun `every page in Telugu on a small phone`() = tour("te")

    @Test @Config(sdk = [34], application = Application::class, qualifiers = "hi-rIN-w360dp-h760dp-xhdpi")
    fun `every page in Hindi on a small phone`() = tour("hi")

    @Test @Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-night-xhdpi")
    fun `every page in the dark`() = tour("en", "dark")

    @Test @Config(sdk = [34], application = Application::class, qualifiers = "te-rIN-w760dp-h360dp-land-xhdpi")
    fun `every page in Telugu with the phone on its side`() = tour("te", "side")
}
