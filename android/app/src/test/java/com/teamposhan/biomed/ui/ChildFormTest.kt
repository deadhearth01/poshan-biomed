package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.ui.components.Asked
import com.teamposhan.biomed.ui.components.QuestionPages
import com.teamposhan.biomed.ui.screens.ChildFormScreen
import com.teamposhan.biomed.ui.screens.MeasureScreen
import com.teamposhan.biomed.data.model.Measured
import androidx.compose.ui.test.onNodeWithContentDescription
import com.teamposhan.biomed.ui.screens.YourCodeScreen
import com.teamposhan.biomed.ui.theme.PoshanTheme
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-xhdpi")
class ChildFormTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun pass(ms: Int) = repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }

    private fun shot(name: String) {
        repeat(5) { Thread.sleep(30); pass(200) }
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "child-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun open(page: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { PoshanTheme(darkTheme = false) { page() } }
        pass(600)
    }

    private fun tap(text: String) { rule.onNodeWithText(text).performClick(); pass(700) }

    @Test @Config(qualifiers = "w393dp-h1500dp-xhdpi") fun `a child is added step by step, and what is missing is said in red`() {
        val saved = mutableListOf<ChildProfile>()
        open { ChildFormScreen(existing = null, createdBy = UserRole.PARENT, birthday = LocalDate.now().minusMonths(11).minusDays(20).toEpochDay()) { saved += it } }
        tap("Next")
        rule.onNodeWithText("Please write the child's name.").assertIsDisplayed()
        shot("1-who")
        rule.onNodeWithText("Child's name").performTextInput("Asha"); pass(300)
        rule.onNodeWithText("11 months 20 days").assertIsDisplayed()
        tap("Next")
        rule.onNodeWithText("Is it a girl or a boy?").assertIsDisplayed()
        tap("Girl")
        tap("Yes, early")
        tap("Next")
        rule.onNodeWithText("Please choose one.").assertIsDisplayed()
        rule.onNodeWithText("In the 8th month").performClick(); pass(700)
        shot("2-birth")
        tap("Next")
        rule.onNodeWithText("How much does Asha weigh?").assertIsDisplayed()
        tap("Next")
        rule.onNodeWithText("Please write the number, or choose \"I cannot measure now\".").assertIsDisplayed()
        rule.onNodeWithContentDescription("How much does Asha weigh?").performTextInput("8,2"); pass(700)
        rule.onNodeWithText("Like most children of this age").assertIsDisplayed()
        rule.onNodeWithContentDescription("A little more").performClick(); pass(500)
        shot("3-weight")
        tap("Next")
        rule.onNodeWithText("How long is Asha?").assertIsDisplayed()
        tap("I cannot measure now")
        val child = saved.single()
        assertEquals(listOf("Asha", Sex.FEMALE, true, 34, 8.3f, null), listOf(child.name, child.sex, child.bornPremature, child.gestationalAgeWeeks, child.baselineWeightKg, child.baselineHeightCm))
    }

    @Test @Config(qualifiers = "w393dp-h1500dp-xhdpi") fun `a small baby born early is not called small`() {
        // Two months old, two months early, 3.4 kg: as heavy as a newborn is.
        val child = ChildProfile("c", "Ravi", LocalDate.now().minusMonths(2).toEpochDay(), Sex.MALE, bornPremature = true, gestationalAgeWeeks = 32)
        open { MeasureScreen(child, emptyList(), askDay = false, onBack = {}) { } }
        rule.onNodeWithContentDescription("How much does Ravi weigh?").performTextInput("3.4"); pass(700)
        rule.onNodeWithText("Like most children of this age").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w393dp-h1700dp-xhdpi") fun `the arm comes only when weight and height are badly low, and at the end is the chart`() {
        val child = ChildProfile("c", "Lakshmi", LocalDate.now().minusMonths(30).toEpochDay(), Sex.FEMALE)
        val saved = mutableListOf<Measured>()
        open { MeasureScreen(child, emptyList(), askDay = true, onBack = {}) { saved += it } }
        rule.onNodeWithText("When was Lakshmi measured?").assertIsDisplayed()
        tap("Next")
        rule.onNodeWithText("Please choose one.").assertIsDisplayed()
        tap("Today"); tap("Next")
        rule.onNodeWithContentDescription("How much does Lakshmi weigh?").performTextInput("9.1"); pass(700)
        shot("6-low")
        tap("Next")
        rule.onNodeWithContentDescription("How tall is Lakshmi?").performTextInput("80"); pass(700)
        tap("Next")
        rule.onNodeWithText("How thick is the arm?").assertIsDisplayed()
        rule.onNodeWithText("Weight and height are both low for this age. The arm shows whether the child needs care today.").assertIsDisplayed()
        shot("7-arm")
        rule.onNodeWithContentDescription("How thick is the arm?").performTextInput("12.1"); pass(700)
        tap("Next")
        rule.onNodeWithText("This is how Lakshmi is growing").assertIsDisplayed()
        shot("8-chart")
        tap("Save")
        assertEquals(listOf(9.1f, 80f, 121f), saved.single().let { listOf(it.weightKg, it.heightCm, it.muacMm) })
    }

    @Test @Config(qualifiers = "w393dp-h1500dp-xhdpi") fun `a child who grows well is never asked for the arm`() {
        val child = ChildProfile("c", "Kiran", LocalDate.now().minusMonths(30).toEpochDay(), Sex.MALE)
        open { MeasureScreen(child, emptyList(), askDay = false, onBack = {}) { } }
        rule.onNodeWithContentDescription("How much does Kiran weigh?").performTextInput("13"); pass(700)
        tap("Next")
        rule.onNodeWithContentDescription("How tall is Kiran?").performTextInput("91"); pass(700)
        tap("Next")
        rule.onNodeWithText("This is how Kiran is growing").assertIsDisplayed()
    }

    @Test fun `a question cannot be passed over by mistake`() {
        val answers = mutableStateMapOf<String, ResponseType>()
        var done = 0
        val asked = listOf("One?", "Two?", "Three?").map { Asked(id = it, text = it, art = R.drawable.guide_m1_sit_together) }
        open { QuestionPages(asked, answerTo = { answers[it] }, onAnswer = { id, a -> answers[id] = a }, onFinish = { done++ }) }
        val please = "Please choose an answer first. If you have not seen it, choose \"Not sure\"."
        rule.onNodeWithText(please).assertDoesNotExist()
        tap("Next")
        rule.onNodeWithText(please).assertIsDisplayed()
        rule.onNodeWithText("One?").assertIsDisplayed()
        shot("4-missed")
        tap("Yes")
        rule.onNodeWithText("Two?").assertIsDisplayed()
        rule.onNodeWithText(please).assertDoesNotExist()
        tap("Not sure"); tap("No")
        assertEquals(1, done)
        assertTrue(answers.size == 3)
    }

    @Test fun `your code`() {
        open { YourCodeScreen(ready = true, code = { "482913" }, secondsLeft = { 21 }, phones = { null }) }
        rule.onNodeWithText("Never tell it to anyone who calls you.").assertIsDisplayed()
        shot("5-code")
    }
}
