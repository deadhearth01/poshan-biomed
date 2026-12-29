package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.domain.risk.VitaminDQuestion
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.Link
import com.teamposhan.biomed.photometer.Photometer
import com.teamposhan.biomed.photometer.PracticePhotometer
import com.teamposhan.biomed.photometer.SamplePhotometer
import com.teamposhan.biomed.photometer.Task
import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.photometer.UrineTest
import com.teamposhan.biomed.ui.components.WithPhotometer
import com.teamposhan.biomed.ui.screens.VitaminDScreen
import com.teamposhan.biomed.ui.theme.PoshanTheme
import java.io.File
import java.time.Duration
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Part 3 as somebody walks through it: a start page, one page for each part, and back. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-port-xhdpi")
class VitaminDScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var answers by mutableStateOf(emptyMap<String, ResponseType>())
    private var ita by mutableStateOf<Double?>(null)
    private var urine by mutableStateOf<UrineTest?>(null)
    private var title = ""
    private var saved = 0
    private var left = false

    @Before fun stopTheClock() { rule.mainClock.autoAdvance = false }

    private fun pass(ms: Long = 900) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); rule.mainClock.advanceTimeBy(ms) }
    private fun press(text: String) { rule.onAllNodesWithText(text).onFirst().performClick(); pass() }
    private fun sees(text: String) = rule.onAllNodesWithText(text, substring = true).onFirst().assertExists(text)
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; pass() }

    private fun shot(name: String) {
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(age: Float, device: Photometer = PracticePhotometer(500)) {
        rule.setContent {
            PoshanTheme {
                WithPhotometer(device) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        VitaminDScreen(
                            device, urine, { urine = it.fold(urine ?: UrineTest(), UrineTest::with) }, { urine = null }, age, answers, ita, { ita = it },
                            { id, a -> answers = answers + (id to a) }, { saved++ }, { title = it }, { left = true },
                        )
                    }
                }
            }
        }
        pass()
    }

    @Test fun `four questions, one after the other, and then the result`() {
        show(30f); shot("vitd-1-start")
        assertEquals("Sunlight and vitamin D", title)
        rule.onNodeWithText("See the result").assertIsNotEnabled()
        press("4 short questions")
        assertEquals("Food, play and bones", title)
        for ((i, q) in VitaminDQuestion.entries.withIndex()) { sees(q.question); sees(q.hint); shot("vitd-2-question-${i + 1}"); press(if (q.sign) "No" else "Yes"); pass() }
        if (title != "Sunlight and vitamin D") { rule.onAllNodesWithText("Done").onFirst().performClick(); pass() }
        assertEquals("Sunlight and vitamin D", title)
        assertEquals(4, answers.size); sees("All answered")
        ita = 24.0
        urine = UrineTest(listOf(UrineReading(Lamp.GREEN, 515, 21_480f, 13_300f, 0.208f), UrineReading(Lamp.YELLOW, 590, 18_960f, 7_780f, 0.387f)))
        pass(); sees("Skin type IV"); shot("vitd-3-start-done")
        rule.onNodeWithText("See the result").assertIsEnabled(); press("See the result")
        assertEquals(1, saved); sees("No signs seen on the bones"); sees("Your answers"); shot("vitd-4-result")
        press("Done"); assertTrue(left)
    }

    @Test fun `back leads to the start page from everywhere, and never out of the part`() {
        show(30f); ita = 24.0; pass()
        for (part in listOf("4 short questions", "Skin tone", "Urine test")) {
            press(part); assertFalse(part, title == "Sunlight and vitamin D"); shot("vitd-5-${part.take(4).trim()}")
            back(); assertEquals(part, "Sunlight and vitamin D", title)
        }
        assertFalse(left)
    }

    @Test fun `what is seen on the body is said, and not knowing is not called fine`() {
        answers = VitaminDQuestion.entries.associate { it.id to ResponseType.YES_OBSERVED }
        show(30f); press("See the result"); sees("Something was seen on the bones"); sees("Swollen wrists or ankles"); shot("vitd-6-seen")
        answers = answers + ("rs_wrist" to ResponseType.NOT_SURE) + ("rs_legs" to ResponseType.NOT_YET); pass()
        sees("Not sure about the bones")
        answers = answers + ("rs_wrist" to ResponseType.MAYBE); pass(); sees("Sometimes")
    }

    @Test fun `a small baby is not asked to stand or about ragi`() {
        show(4f); sees("2 short questions")
        assertEquals(listOf(VitaminDQuestion.OUTSIDE, VitaminDQuestion.WRISTS), VitaminDQuestion.forAge(4f))
        assertEquals(3, VitaminDQuestion.forAge(8f).size)
    }

    /** With sample data the made-up device used to answer at once, and the real one was never even looked for. */
    @Test fun `beside sample data the real device is asked first`() {
        val real = object : Photometer {
            var asked = 0
            override val link = MutableStateFlow<Link>(Link.Off())
            override val finished = MutableSharedFlow<List<UrineReading>>()
            override fun connect() { asked++; link.value = Link.Searching }
            override fun disconnect() { link.value = Link.Off() }
            override fun start(task: Task) = Unit
        }
        val device = SamplePhotometer(real, PracticePhotometer(500))
        show(30f, device); press("Urine test"); shot("vitd-7-urine")
        press("Connect the device")
        assertEquals(1, real.asked); assertTrue(device.link.value is Link.Searching)
        rule.runOnUiThread { device.disconnect(); device.practise(true) }; pass(1_500)
        assertTrue(device.link.value is Link.On); sees("Its numbers are made up"); shot("vitd-8-practice")
        rule.runOnUiThread { device.practise(false) }; pass()
        assertTrue(device.link.value is Link.Off)
    }
}
