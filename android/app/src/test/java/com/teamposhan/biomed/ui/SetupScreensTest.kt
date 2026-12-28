package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.ui.screens.ConsentScreen
import com.teamposhan.biomed.ui.screens.HomeScreen
import com.teamposhan.biomed.ui.screens.PermissionsScreen
import com.teamposhan.biomed.ui.screens.ProfileSetupScreen
import com.teamposhan.biomed.ui.screens.UserTypeScreen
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
class SetupScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun pass(ms: Int) { repeat(ms / 100) { rule.mainClock.advanceTimeBy(100) }; rule.waitForIdle() }

    private fun open(name: String, dark: Boolean = false, page: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { PoshanTheme(darkTheme = dark) { page() } }
        shot(name)
    }

    private fun shot(name: String) {
        repeat(8) { Thread.sleep(30); pass(200) }
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "setup-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `a copy on the server is only kept when asked for`() {
        val answers = mutableListOf<Boolean>()
        open("1-privacy") { ConsentScreen(canBackUp = true) { answers += it } }
        rule.onNodeWithText("I agree, continue").performClick(); pass(200)
        rule.onNodeWithText("Keep a safe copy with Poshan").performScrollTo().performClick(); pass(400)
        rule.onNodeWithText("I agree, continue").performClick(); pass(200)
        assertEquals(listOf(false, true), answers)
        shot("2-privacy-yes")
    }

    @Test fun `privacy in the dark`() = open("3-privacy-dark", dark = true) { ConsentScreen(canBackUp = true) { } }

    @Test fun `one can go on without allowing anything`() {
        var on = 0
        open("4-allow") { PermissionsScreen { on++ } }
        rule.onNodeWithText("Not now").performClick(); pass(200)
        assertEquals(1, on)
    }

    @Test fun `who are you`() {
        val picked = mutableListOf<UserRole>()
        open("5-who") { UserTypeScreen { picked += it } }
        rule.onNodeWithText("Hospital or clinic").assertIsDisplayed().performClick(); pass(200)
        assertEquals(listOf(UserRole.HEALTHCARE_FACILITY), picked)
    }

    @Test fun `who are you in the dark`() = open("6-who-dark", dark = true) { UserTypeScreen { } }

    @Test fun `the button says what is missing`() {
        val saved = mutableListOf<UserProfile>()
        open("7-about") { ProfileSetupScreen(UserRole.PARENT, initialPhone = "9876543210") { saved += it } }
        rule.onNodeWithText("Save and go on").performClick(); pass(400)
        rule.onNodeWithText("Please write this in first.").assertIsDisplayed()
        assertTrue(saved.isEmpty())
        shot("8-about-missing")
        rule.onNodeWithText("Your name").performTextInput("Lakshmi"); pass(300)
        rule.onNodeWithText("Save and go on").performClick(); pass(300)
        assertEquals("Lakshmi" to "9876543210", saved.single().let { it.displayName to it.phone })
    }

    @Test fun `an empty home`() = open("9-home") {
        HomeScreen(UserRole.PARENT, null, null, emptyList(), backup = null, onBackup = {}, onSync = {}, onStartAssessment = {}, onAttention = {}, onImmunization = {}, onReport = {}, onAddChild = {}, onOpenChild = {}, onVitaminD = {})
    }
}
