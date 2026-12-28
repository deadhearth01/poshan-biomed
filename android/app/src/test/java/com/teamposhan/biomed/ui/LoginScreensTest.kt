package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.remote.LoginProblem
import com.teamposhan.biomed.data.remote.LoginState
import com.teamposhan.biomed.ui.screens.CodeScreen
import com.teamposhan.biomed.ui.screens.NumberScreen
import com.teamposhan.biomed.ui.theme.PoshanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-xxhdpi")
class LoginScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, of: View? = null) {
        // Pictures are read from the disk while the clock of the test stands still.
        repeat(8) { Thread.sleep(30); pass(200) }
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = of ?: rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "login-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun pass(ms: Int) { repeat(ms / 100) { rule.mainClock.advanceTimeBy(100) }; rule.waitForIdle() }

    @Test fun `the number is checked before an SMS is sent`() {
        rule.mainClock.autoAdvance = false
        val sent = mutableListOf<String>()
        var without = 0
        rule.setContent { PoshanTheme(darkTheme = false) { NumberScreen(LoginState(), online = true, canLogIn = true, onSend = { sent += it }, onWithout = { without++ }) } }
        pass(1_500)
        shot("1-number")
        rule.onNodeWithText("Send SMS").performClick(); pass(600)
        rule.onNodeWithText("Please type your mobile number.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Mobile number").performTextInput("98765"); pass(300)
        rule.onNodeWithText("Send SMS").performClick(); pass(600)
        rule.onNodeWithText("A mobile number has 10 digits. Please look again.").assertIsDisplayed()
        shot("2-short")
        assertTrue(sent.isEmpty())
        rule.onNodeWithContentDescription("Mobile number").performTextInput("43210"); pass(600)
        shot("3-full")
        rule.onNodeWithText("Send SMS").performClick(); pass(300)
        assertEquals(listOf("9876543210"), sent)
        rule.onNodeWithText("Continue without a number").performClick()
        repeat(15) { pass(100) }
        rule.onNodeWithText("You can log in later").assertIsDisplayed()
        shot("4-later", ShadowDialog.getLatestDialog().window!!.decorView)
        assertEquals(0, without)
        rule.onNodeWithText("OK, continue").performClick(); pass(300)
        assertEquals(1, without)
    }

    @Test fun `without internet one can go on, with or without a number`() {
        rule.mainClock.autoAdvance = false
        val kept = mutableListOf<String>()
        rule.setContent { PoshanTheme(darkTheme = true) { NumberScreen(LoginState(), online = false, canLogIn = true, onWithout = { kept += it }) } }
        pass(1_500)
        shot("5-offline")
        rule.onNodeWithText("Continue").performClick(); pass(300)
        rule.onNodeWithContentDescription("Mobile number").performTextInput("9876543210"); pass(300)
        rule.onNodeWithText("Continue").performClick(); pass(300)
        assertEquals(listOf("", "9876543210"), kept)
    }

    @Test fun `the code goes off with its last digit`() {
        rule.mainClock.autoAdvance = false
        val login = mutableStateOf(LoginState(phone = "9876543210", ticket = "t", sentAt = 1_000))
        val codes = mutableListOf<String>()
        var done = 0
        var clock = 1_000L
        rule.setContent { PoshanTheme(darkTheme = false) { CodeScreen(login.value, onCode = { codes += it }, onDone = { done++ }, now = { clock }) } }
        pass(1_500)
        rule.onNodeWithText("Send again in 30").assertIsNotEnabled()
        rule.onNodeWithContentDescription("The 6 numbers from the SMS").performTextInput("123"); pass(600)
        shot("6-code")
        assertTrue(codes.isEmpty())
        rule.onNodeWithContentDescription("The 6 numbers from the SMS").performTextInput("456"); pass(600)
        assertEquals(listOf("123456"), codes)
        login.value = login.value.copy(problem = LoginProblem.WRONG_CODE); pass(1_500)
        rule.onNodeWithText("These numbers are not right. Please look again.").assertIsDisplayed()
        shot("7-wrong")
        clock = 40_000; pass(1_500)
        rule.onNodeWithText("Send again").assertIsDisplayed()
        assertEquals(0, done)
        login.value = LoginState(phone = "9876543210", loggedIn = "9876543210"); pass(600)
        assertEquals(1, done)
    }

    /** What is left of a small phone when its keyboard is open. */
    @Test fun `everything can still be reached above a keyboard`() {
        rule.mainClock.autoAdvance = false
        val login = LoginState(phone = "9876543210", problem = LoginProblem.NOT_POSSIBLE)
        rule.setContent { PoshanTheme(darkTheme = true) { Box(Modifier.fillMaxWidth().height(400.dp)) { NumberScreen(login, online = true, canLogIn = true) } } }
        pass(1_500)
        rule.onNodeWithText("Send SMS").assertIsDisplayed()
        shot("8-keyboard")
    }

    @Test fun `and with a little more room the people stay`() {
        rule.mainClock.autoAdvance = false
        rule.setContent { PoshanTheme(darkTheme = false) { Box(Modifier.fillMaxWidth().height(560.dp)) { CodeScreen(LoginState(phone = "9876543210", ticket = "t", sentAt = 1_000), now = { 1_000 }) } } }
        pass(1_500)
        rule.onNodeWithText("Continue").assertIsDisplayed()
        shot("9-keyboard-code")
    }
}
