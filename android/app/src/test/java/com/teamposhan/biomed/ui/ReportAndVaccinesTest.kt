package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.CompositeRisk
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.immunization.ImmunizationSchedule
import com.teamposhan.biomed.ui.screens.ImmunizationScreen
import com.teamposhan.biomed.ui.screens.ModuleDetail
import com.teamposhan.biomed.ui.screens.ReportScreen
import com.teamposhan.biomed.ui.theme.PoshanTheme
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The reports of earlier months beside the current one, and the vaccination card by visits. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-port-xhdpi")
class ReportAndVaccinesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 12, 29)
    private val born = LocalDate.of(2025, 2, 10)
    private val child = ChildProfile("c", "Asha", born.toEpochDay(), Sex.FEMALE)
    private fun visit(id: String, day: LocalDate, kg: Float, cm: Float, band: RiskBand) = AssessmentSession(
        id, "c", startedAt = day.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), ageMonthsAtAssessment = (day.toEpochDay() - born.toEpochDay()) / 30.4375f,
        growth = GrowthMeasurement(weightKg = kg, heightCm = cm), composite = CompositeRisk(band = band),
    )
    private val visits = listOf(
        visit("aug", LocalDate.of(2026, 8, 12), 8.4f, 76f, RiskBand.REVIEW), visit("dec", LocalDate.of(2026, 12, 20), 9.9f, 82f, RiskBand.ON_TRACK),
        visit("nov1", LocalDate.of(2026, 11, 3), 9.2f, 80f, RiskBand.MONITOR), visit("nov2", LocalDate.of(2026, 11, 24), 9.5f, 81f, RiskBand.ON_TRACK),
    )

    @Before fun stopTheClock() { rule.mainClock.autoAdvance = false }
    private fun pass() = rule.mainClock.advanceTimeBy(700)
    private fun press(text: String) { rule.onAllNodesWithText(text, substring = true).onFirst().performClick(); pass() }
    private fun sees(text: String) = rule.onAllNodesWithText(text, substring = true).onFirst().assertExists(text)
    private fun gone(text: String) = assertTrue(text, rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty())
    /** Item by item, with the clock moved by hand: searching for it by itself waits for a clock that stands still. */
    private fun scrollTo(text: String) {
        val list = rule.onAllNodes(hasScrollToIndexAction()).onFirst()
        for (i in 0..60) {
            if (rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()) return
            if (runCatching { list.performScrollToIndex(i) }.isFailure) break
            pass()
        }
        sees(text)
    }
    private fun bottom() { val list = rule.onAllNodes(hasScrollToIndexAction()).onFirst(); for (i in 0..60) { if (runCatching { list.performScrollToIndex(i) }.isFailure) break; pass() } }
    private fun top() { rule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(0); pass() }
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; pass() }
    private fun shot(name: String) {
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val opened = ArrayList<Pair<ModuleDetail, String>>()
    private fun report(of: List<AssessmentSession>, at: String? = null) {
        rule.setContent { PoshanTheme { Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { ReportScreen(child, of, at, onOpenModule = { m, v -> opened += m to v.id }) } } }
        pass()
    }

    @Test fun `every earlier report can be read, month by month`() {
        report(visits); shot("report-1-current")
        sees("On track in everything"); sees("20 Dec 2026"); scrollTo("Since the report of 24 Nov 2026"); sees("9.5"); sees("9.9 kg"); shot("report-2-since")
        press("Earlier reports"); shot("report-3-list")
        sees("November 2026"); sees("August 2026"); gone("December 2026"); sees("Worth a closer look"); sees("8.4 kg")
        press("9.2 kg"); shot("report-4-old")
        sees("3 Nov 2026"); sees("Report 2 of 4"); sees("Keep an eye on it and check again")
        rule.onAllNodesWithContentDescription("Older report").onFirst().performClick(); pass(); sees("12 Aug 2026"); sees("Report 1 of 4")
        repeat(2) { rule.onAllNodesWithContentDescription("Newer report").onFirst().performClick(); pass() }; sees("24 Nov 2026"); sees("Report 3 of 4")
        back(); sees("August 2026")
        press("8.4 kg"); scrollTo("Questions and answers"); bottom(); rule.onAllNodesWithText("Feeding").onLast().performClick(); pass()
        assertEquals("the answers of that visit", listOf(ModuleDetail.NUTRITION to "aug"), opened)
        press("Current report"); sees("20 Dec 2026"); gone("Report 1 of 4")
    }

    @Test fun `from the timeline its report opens at once, and newer leads to the current one`() {
        report(visits, at = "nov2"); sees("Report 3 of 4")
        rule.onAllNodesWithContentDescription("Newer report").onFirst().performClick(); pass(); gone("Report "); sees("20 Dec 2026")
    }

    @Test fun `with one visit the page says where earlier ones will be`() { report(visits.take(1)); press("Earlier reports"); sees("No earlier reports yet"); shot("report-5-none") }

    private var given by mutableStateOf(emptySet<String>())
    private fun card() {
        rule.setContent {
            PoshanTheme { Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                ImmunizationScreen(born, today, given, { given = if (it in given) given - it else given + it }, { given = given + it }, { given = setOf(ImmunizationSchedule.NONE_GIVEN) })
            } }
        }
        pass()
    }

    @Test fun `the card is entered visit by visit, and says what is late and what comes next`() {
        card(); shot("vaccines-1-empty")
        sees("Take out the vaccination card"); gone("late"); sees("6 weeks"); sees("Against polio")
        scrollTo("Against tuberculosis"); sees("Too late to give now"); scrollTo("6 weeks")
        press("All given"); pass(); assertEquals(setOf("opv1", "penta1", "fipv1", "rvv1", "pcv1"), given)
        given = ImmunizationSchedule.doses.filter { it.dueAgeDays <= 98 }.map { it.id }.toSet(); pass(); top(); shot("vaccines-2-late")
        sees("vaccines are late"); sees("Was due on 7 Nov 2025"); sees("9–11 months"); sees("over a year late")
        press("Taken"); sees("At birth"); shot("vaccines-3-taken"); press("BCG"); assertTrue("bcg" !in given)
        press("Later"); sees("5–6 years"); sees("From "); shot("vaccines-4-later")
        given = ImmunizationSchedule.doses.filter { it.dueAgeDays <= 700 }.map { it.id }.toSet(); pass(); top()
        sees("Everything up to now is given"); press("To give"); sees("Nothing to give now"); shot("vaccines-5-done")
    }

    @Test fun `every vaccine says what it is for`() = ImmunizationSchedule.doses.forEach { assertTrue(it.name, it.against.length > 5) }
}
