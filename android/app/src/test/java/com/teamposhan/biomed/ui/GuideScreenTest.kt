package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.teamposhan.biomed.ui.screens.GuideScreen
import com.teamposhan.biomed.ui.theme.PoshanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-xxhdpi")
class GuideScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val titles = listOf(
        "Five things we look at", "The watching game", "Growth, food and vaccines", "Works without internet", "When to see a doctor",
    )

    private fun shot(name: String) {
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun pass(ms: Int) = repeat(ms / 100) { rule.mainClock.advanceTimeBy(100) }

    private fun byItself(look: String, dark: Boolean) {
        var done = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { PoshanTheme(darkTheme = dark) { GuideScreen { done++ } } }
        titles.forEachIndexed { i, title ->
            var waited = 0
            while (rule.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty()) {
                pass(100); waited += 100
                assertTrue("$title never came", waited < 8_000)
            }
            // Half-way over to it.
            if (i > 0) { assertTrue("$title came after $waited ms", waited > 3_000); if (i == 1) shot("guide-$look-between") }
            pass(1_500)
            rule.onNodeWithText(title).assertIsDisplayed()
            shot("guide-$look-${i + 1}")
        }
        // The last one waits for the person.
        pass(9_000)
        rule.onNodeWithText(titles.last()).assertIsDisplayed()
        assertEquals(0, done)
        rule.onNodeWithText("Get started").performClick()
        pass(300)
        assertEquals(1, done)
    }

    @Test fun `the pages turn by themselves and stop at the last`() = byItself("light", false)

    @Test fun `and in the dark`() = byItself("dark", true)

    @Test fun `the button turns one page and skip leaves`() {
        var done = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { PoshanTheme(darkTheme = false) { GuideScreen { done++ } } }
        pass(1_000)
        rule.onNodeWithText("Next").performClick()
        pass(1_000)
        rule.onNodeWithText(titles[1]).assertIsDisplayed()
        // The full reading time again: five seconds later it is still there.
        pass(4_500)
        rule.onNodeWithText(titles[1]).assertIsDisplayed()
        rule.onNodeWithText("Skip").performClick()
        pass(300)
        assertEquals(1, done)
    }
}
