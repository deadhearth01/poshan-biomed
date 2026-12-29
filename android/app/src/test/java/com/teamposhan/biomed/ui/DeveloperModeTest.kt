package com.teamposhan.biomed.ui

import com.teamposhan.biomed.ui.dev.DeveloperDoor
import com.teamposhan.biomed.domain.growth.GrowthLog
import com.teamposhan.biomed.data.model.RiskBand
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.teamposhan.biomed.data.local.PoshanContainer
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.ui.components.NavItem
import com.teamposhan.biomed.ui.components.PillBar
import com.teamposhan.biomed.ui.dev.DeveloperMode
import com.teamposhan.biomed.ui.dev.ShakeCount
import com.teamposhan.biomed.ui.dev.stopAt
import com.teamposhan.biomed.ui.dev.stops
import com.teamposhan.biomed.ui.navigation.Routes
import com.teamposhan.biomed.ui.theme.PoshanTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-xhdpi")
class DeveloperModeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun pass(ms: Int) = repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }

    /** It is filled from the disk's thread, which does not go by the clock of the test. */
    private fun filled(practice: PoshanContainer) {
        repeat(100) { if (rule.onAllNodesWithText("Asha (sample)").fetchSemanticsNodes().isEmpty()) { Thread.sleep(50); pass(100) } }
        assertEquals(4, practice.repository.children.value.size)
        pass(1_000)
    }

    private fun shot(name: String, of: View? = null) {
        repeat(6) { Thread.sleep(30); pass(200) }
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = of ?: rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "dev-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `the practice copy fills itself and leaves the real records alone`() {
        val app = RuntimeEnvironment.getApplication()
        val real = PoshanContainer(app)
        real.repository.setProfile(UserProfile("p", UserRole.PARENT, "Real person"))
        real.repository.addChild(ChildProfile("real", "Real child", LocalDate.now().minusDays(400).toEpochDay(), Sex.FEMALE))
        real.repository.flush()
        val practice = PoshanContainer(app, practice = true)
        lateinit var nav: NavHostController
        rule.mainClock.autoAdvance = false
        rule.setContent { nav = rememberNavController(); PoshanApp(practice, nav, DeveloperMode(app)) }
        filled(practice)
        assertEquals(listOf("Ravi (sample)", "Lakshmi (sample)", "Kiran (sample)", "Asha (sample)"), practice.repository.children.value.map { it.name })
        rule.onNodeWithText("Asha (sample)").assertIsDisplayed()
        assertEquals(Routes.HOME, nav.currentDestination?.route)
        shot("1-home")

        // Forward with the arrow, and every page of the list can be opened.
        rule.onNodeWithContentDescription("Next page").performClick(); pass(600)
        assertEquals(Routes.TIMELINE, nav.currentDestination?.route)
        shot("2-timeline")
        val pages = stops("practice-14", practice.repository.sessionsForChild("practice-14").first().id)
        for ((i, page) in pages.withIndex()) if (page.route != Routes.ATTENTION_SESSION) {
            rule.runOnUiThread { nav.navigate(page.route) }; pass(200)
            assertEquals(page.name, i, stopAt(pages, nav.currentDestination?.route, i))
            rule.runOnUiThread { nav.popBackStack() }; pass(100)
        }

        // The four-year-old has a history.
        val kiran = practice.repository.child("practice-48")!!
        assertEquals(listOf(36, 30, 18, 9), practice.repository.sessionsForChild(kiran.id).map { Math.round(it.ageMonthsAtAssessment) })

        practice.repository.flush()
        assertEquals(listOf("Real child"), PoshanContainer(app).repository.children.value.map { it.name })
        assertEquals("Real person", PoshanContainer(app).repository.profile.value?.displayName)
        assertTrue(practice.practice)
    }

    @Test fun `a shake is told from a step, a knock and a fall`() {
        fun feel(vararg at: Pair<Long, Float>) = ShakeCount().let { count -> at.map { (t, g) -> count.feel(g, t) }.any { it } }
        assertTrue(feel(0L to 3f, 200L to 3f, 400L to 3f, 600L to 3f))
        // One hard knock, felt for a while.
        assertFalse(feel(0L to 5f, 20L to 6f, 40L to 6f, 60L to 5f, 80L to 4f))
        // Walking and running with the phone in the hand.
        assertFalse(feel(*Array(40) { it * 400L to 1.8f }))
        assertFalse(feel(*Array(10) { it * 500L to 2.6f }))
        // Once for one shake.
        val count = ShakeCount()
        assertEquals(1, (0 until 10).count { count.feel(3f, it * 150L) })
    }

    @Test fun `the bar follows the finger`() {
        val tab = mutableIntStateOf(0)
        val chosen = mutableListOf<Int>()
        val items = listOf("Home", "Timeline", "Report").map { NavItem(it, it, Icons.Filled.Home) }
        rule.mainClock.autoAdvance = false
        rule.setContent { PoshanTheme(darkTheme = false) { Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { PillBar(items, tab.intValue) { chosen += it; tab.intValue = it } } } }
        pass(800)
        rule.onNodeWithContentDescription("Timeline").performClick(); pass(600)
        assertEquals(listOf(1), chosen)
        rule.onNodeWithContentDescription("Timeline").assertIsSelected()
        // Held on the second and slid to the third; the page opens when the finger is lifted.
        rule.onNodeWithContentDescription("Timeline").performTouchInput { down(center); moveBy(center.copy(x = width * 0.5f, y = 0f)); moveBy(center.copy(x = width * 0.5f, y = 0f)) }
        pass(400)
        assertEquals(listOf(1), chosen)
        shot("3-bar-held")
        rule.onNodeWithContentDescription("Timeline").performTouchInput { up() }; pass(600)
        assertEquals(listOf(1, 2), chosen)
        assertEquals(2, tab.intValue)
        rule.onNodeWithContentDescription("Report").assertIsSelected()
        // Back to the first in one slide.
        rule.onNodeWithContentDescription("Report").performTouchInput { down(center); repeat(8) { moveBy(center.copy(x = -width * 0.25f, y = 0f)) }; up() }; pass(600)
        assertEquals(listOf(1, 2, 0), chosen)
        // On the open tab nothing happens.
        rule.onNodeWithContentDescription("Home").performClick(); pass(300)
        assertEquals(3, chosen.size)
        tab.intValue = -1; pass(800)
        rule.onNodeWithContentDescription("Home").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "w393dp-h3000dp-xhdpi") fun `the whole road of a four-year-old`() {
        val app = RuntimeEnvironment.getApplication()
        val practice = PoshanContainer(app, practice = true)
        lateinit var nav: NavHostController
        rule.mainClock.autoAdvance = false
        rule.setContent { nav = rememberNavController(); PoshanApp(practice, nav, DeveloperMode(app)) }
        filled(practice)
        rule.runOnUiThread { androidx.lifecycle.ViewModelProvider(rule.activity, AppViewModelFactory(practice))["practice", AppViewModel::class.java].setActiveChild(practice.repository.child("practice-48")!!) }
        rule.runOnUiThread { nav.navigate(Routes.TIMELINE) }
        pass(1_000)
        rule.onNodeWithText("Check to do now: 4 years").assertIsDisplayed()
        rule.onNodeWithText("18 months").performClick(); pass(600)
        shot("4-timeline-long")
    }

    @Test fun `sample data is the app itself, full, and without the bar of pages`() {
        val app = RuntimeEnvironment.getApplication()
        val practice = PoshanContainer(app, practice = true)
        val mode = DeveloperMode(app).apply { set(on = true, sample = true) }
        lateinit var nav: NavHostController
        rule.mainClock.autoAdvance = false
        rule.setContent { nav = rememberNavController(); PoshanApp(practice, nav, mode); DeveloperDoor(mode) }
        filled(practice)
        rule.onNodeWithContentDescription("Next page").assertDoesNotExist()
        rule.onNodeWithContentDescription("Sample data").assertIsDisplayed()
        shot("5-sample-home")
        // Every part has something in it, for a child who grows well and for one who does not.
        for (child in practice.repository.children.value) {
            val visits = practice.repository.sessionsForChild(child.id)
            assertTrue(child.name, visits.size >= 2 && visits.all { it.composite != null && it.growthZ != null && it.givenVaccines.isNotEmpty() && it.vitaminD != null })
            assertEquals(child.name, visits.size + 1, GrowthLog.of(child, visits).size)
            assertEquals("every visit is on its own day", visits.size, visits.map { it.startedAt / 86_400_000 }.distinct().size)
        }
        fun last(id: String) = practice.repository.sessionsForChild(id).maxBy { it.startedAt }
        assertTrue(last("practice-48").composite!!.reasons.toString(), last("practice-48").composite!!.band <= RiskBand.MONITOR)
        assertTrue(last("practice-30").composite!!.band >= RiskBand.REVIEW)
        rule.runOnUiThread { mode.shaken.value = true }; pass(1_000)
        rule.onNodeWithText("Hide sample data").performClick(); pass(300)
        assertEquals(false, mode.on.value)
    }
}
