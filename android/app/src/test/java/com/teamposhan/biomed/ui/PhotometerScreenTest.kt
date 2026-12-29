package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.photometer.DeviceError
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.PracticePhotometer
import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.photometer.UrineTest
import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.ui.components.DeviceAction
import com.teamposhan.biomed.ui.components.WithPhotometer
import com.teamposhan.biomed.ui.screens.UrineTestSection
import com.teamposhan.biomed.ui.screens.amplification
import com.teamposhan.biomed.ui.theme.PoshanTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.Shadows.shadowOf
import android.os.Looper
import java.time.Duration

/** The urine test from no device to both lights measured, with a device that answers as the real one does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h2300dp-port-xhdpi")
class PhotometerScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val device = PracticePhotometer(takesMs = 1_000, clock = android.os.SystemClock::elapsedRealtime)
    private var test by mutableStateOf<UrineTest?>(null)

    @Before fun stopTheClock() { rule.mainClock.autoAdvance = false }

    private fun pass(ms: Long = 1_200) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); rule.mainClock.advanceTimeBy(700) }
    private fun press(text: String) { rule.onNodeWithText(text).performClick(); rule.mainClock.advanceTimeBy(200) }
    private fun sees(text: String) = rule.onAllNodesWithText(text, substring = true).onFirst().assertExists(text)

    private fun shot(name: String) {
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        // The drawer lies in a window of its own.
        val windows = android.view.inspector.WindowInspector.getGlobalWindowViews()
        if (windows.size > 1) rule.runOnUiThread { windows.drop(1).forEach { it.draw(Canvas(bitmap)) } }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show() {
        rule.setContent {
            PoshanTheme {
                WithPhotometer(device) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
                        Row { DeviceAction() }
                        UrineTestSection(device, test, { test = it.fold(test ?: UrineTest(), UrineTest::with) }, { test = null })
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
    }

    /** Until the device is through with a whole calibration or measurement. */
    private fun work(steps: Int) = repeat(steps) { pass(1_100) }

    @Test fun `from no device to a result for both lights`() {
        show()
        rule.onAllNodesWithContentDescription("Device not connected").onFirst().assertExists()
        shot("photometer-1-away")
        press("Connect the device")
        rule.onAllNodesWithContentDescription("Looking for the device").onFirst().assertExists()
        shot("photometer-2-looking")
        pass()
        sees("First, calibrate"); shot("photometer-3-calibrate")
        rule.onNodeWithText("Measure the sample").assertDoesNotExist()

        press("Calibrate with the clear tube"); pass(300)
        sees("Calibrating"); sees("Green light"); shot("photometer-4-calibrating")
        work(7)
        sees("Calibrated. Good for the next half hour."); sees("I₀ 21480"); sees("I₀ 18960")
        shot("photometer-5-calibrated")
        assertNull("the clear tube alone is no result", test)

        press("Measure the sample"); pass(300)
        sees("Measuring the sample"); shot("photometer-6-measuring")
        work(5)
        assertEquals(0.208f, test!!.of(Lamp.GREEN)!!.density, 0.001f)
        assertEquals(0.387f, test!!.of(Lamp.YELLOW)!!.density, 0.001f)
        assertEquals(515, test!!.of(Lamp.GREEN)!!.nm)
        assertEquals(590, test!!.of(Lamp.YELLOW)!!.nm)
        sees("Result of the urine test"); sees("0.208"); sees("62%"); sees("× 128"); shot("photometer-7-green")
        rule.onNode(hasText("Yellow light") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick(); pass(300)
        sees("0.387"); sees("41%"); shot("photometer-8-yellow")

        shot("photometer-8b"); press("Delete this result"); pass(300)
        assertNull(test); sees("Now the baby's sample")
    }

    @Test fun `after a lost connection it is calibrated again and the result stays`() {
        show(); press("Connect the device"); pass(); press("Calibrate with the clear tube"); work(8); press("Measure the sample"); work(6)
        assertEquals(2, test!!.readings.size)
        rule.runOnUiThread { device.disconnect() }; pass(300)
        sees("Connect the device"); sees("Result of the urine test")
        press("Connect the device"); pass()
        sees("First, calibrate")
    }

    @Test fun `the drawer shows the device and its live numbers`() {
        show()
        rule.onAllNodesWithContentDescription("Device not connected").onFirst().performClick()
        pass(300); sees("Switch the photometer on."); shot("photometer-9-drawer-away")
        rule.runOnUiThread { device.connect() }; pass()
        rule.runOnUiThread { device.start(com.teamposhan.biomed.photometer.Task.CALIBRATE) }; work(8)
        sees("Live from the device"); repeat(28) { pass(1_050) }
        sees("Calibrated and ready for a sample"); shot("photometer-10-drawer-here")
        rule.onAllNodesWithText("21480").onFirst().assertExists()
        fun points() = (device.link.value as com.teamposhan.biomed.photometer.Link.On).live!!.points
        assertTrue("${points().size}", points().size >= 10)
        assertTrue("they move", points().map { it.sample }.distinct().size > 5)

        press("Density (OD)"); shot("photometer-12-live-density")
        rule.onAllNodesWithContentDescription("Measure again now").onFirst().performClick(); pass(200)
        assertEquals("the graph starts over", 0, points().size); shot("photometer-13-live-refreshed")
        repeat(5) { pass(1_050) }; assertTrue(points().isNotEmpty())
        // The page under the drawer names the lamps as well.
        rule.onNode(hasText("Yellow light") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick(); repeat(9) { pass(1_050) }
        assertEquals("the lamp in the device is switched", Lamp.YELLOW, (device.link.value as com.teamposhan.biomed.photometer.Link.On).state.lamp)
        assertEquals(Lamp.YELLOW, (device.link.value as com.teamposhan.biomed.photometer.Link.On).live!!.lamp); assertTrue(points().isNotEmpty())
        press("Light (I)"); shot("photometer-14-live-yellow")
        assertNull("watching is no result", test)

        press("Numbers"); pass(1_050); rule.onAllNodesWithText("Density (OD)").assertCountEquals(0)
        sees("Light coming through now"); shot("photometer-15-live-numbers")
        val before = points().last().sample; repeat(2) { pass(1_050) }
        assertTrue("the numbers go on", points().last().sample != before)
        rule.onAllNodesWithText(points().last().sample.fixed(0)).onFirst().assertExists()
        press("I₀"); rule.runOnIdle { assertTrue(points().isNotEmpty()) }; shot("photometer-16-fetching")
        repeat(4) { pass(1_050) }; sees("18960")
        press("Graph"); pass(300); sees("Density (OD)"); press("I"); repeat(3) { pass(1_050) }
        assertEquals(emptySet<Any>(), (device.link.value as com.teamposhan.biomed.photometer.Link.On).live!!.fetching); shot("photometer-17-graph-buttons")
    }

    @Test fun `what the device refuses is said in words`() {
        show(); press("Connect the device"); pass()
        device.nextError = DeviceError.NO_LIGHT
        press("Calibrate with the clear tube"); work(3)
        sees("Almost no light comes through the clear tube"); sees("First, calibrate"); shot("photometer-11-refused")
        press("Calibrate with the clear tube"); work(8)
        rule.onNodeWithText("Almost no light", substring = true).assertDoesNotExist()
        sees("Now the baby's sample")
    }

    @Test fun `readings of this visit can be read without the device`() {
        test = UrineTest(listOf(UrineReading(Lamp.GREEN, 590, 20_000f, 10_000f, 0.301f, 8)))
        show()
        rule.onAllNodesWithContentDescription("Device not connected").onFirst().assertExists()
        sees("0.301"); sees("50%")
        rule.onNodeWithText("Measure the sample again").assertDoesNotExist()
        shot("photometer-12-kept")
    }

    @Test fun `the amplification is told as the sensor numbers it`() {
        assertEquals(listOf("× 0.5", "× 1", "× 128", "× 512"), listOf(0, 1, 8, 10).map(::amplification))
    }
}
