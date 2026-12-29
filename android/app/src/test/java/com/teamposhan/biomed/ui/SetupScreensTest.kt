package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.ui.screens.ConsentScreen
import com.teamposhan.biomed.ui.screens.HomeScreen
import com.teamposhan.biomed.ui.screens.PermissionsScreen
import com.teamposhan.biomed.ui.screens.ProfileSetupScreen
import com.teamposhan.biomed.ui.screens.UserTypeScreen
import com.teamposhan.biomed.ui.theme.PoshanTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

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

    private fun shot(name: String, of: View? = null) {
        repeat(8) { Thread.sleep(30); pass(200) }
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = of ?: rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "setup-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `one button, and all of it in the drawer`() {
        var agreed = 0
        open("1-privacy") { ConsentScreen(canBackUp = true) { agreed++ } }
        rule.onNodeWithText("They are kept on this phone, and a safe copy with Poshan.").assertIsDisplayed()
        rule.onNodeWithText("Read the full text").performClick()
        repeat(15) { pass(100) }
        rule.onNodeWithText("Consent and Privacy").assertIsDisplayed()
        shot("2-privacy-full", ShadowDialog.getLatestDialog().window!!.decorView)
        rule.onNodeWithText("Used for the attention and skin checks. Images are processed on this phone and are never saved or uploaded.").assertExists()
        rule.onNodeWithText("contact@poshan.com", substring = true).assertExists()
        rule.onNodeWithText("OK").performClick(); repeat(10) { pass(100) }
        assertEquals(0, agreed)
        rule.onNodeWithText("I agree, continue").performClick(); pass(200)
        assertEquals(1, agreed)
    }

    /** On a page as long as the text, to look at all of it. */
    @Test @Config(qualifiers = "w393dp-h1750dp-xhdpi") fun `the whole consent`() {
        open("2-privacy-long") { ConsentScreen(canBackUp = true) { } }
        rule.onNodeWithText("Read the full text").performClick()
        repeat(15) { pass(100) }
        shot("2-privacy-long", ShadowDialog.getLatestDialog().window!!.decorView)
    }

    /** Without a server nothing may be promised or asked about a copy. */
    @Test fun `privacy without a server`() {
        open("3-privacy-dark", dark = true) { ConsentScreen(canBackUp = false) { } }
        rule.onNodeWithText("They stay on this phone.").assertIsDisplayed()
    }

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
