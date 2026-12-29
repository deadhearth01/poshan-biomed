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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.photometer.DeviceError
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.PracticePhotometer
import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.photometer.UrineTest
import com.teamposhan.biomed.ui.components.DeviceAction
import com.teamposhan.biomed.ui.components.WithPhotometer
import com.teamposhan.biomed.ui.screens.UrineTestSection
import com.teamposhan.biomed.ui.theme.PoshanTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h1100dp-port-xhdpi")
class PhotometerScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val device = PracticePhotometer(takesMs = 1_000)
    private var test by mutableStateOf<UrineTest?>(null)

    @Before fun stopTheClock() { rule.mainClock.autoAdvance = false }

    private fun pass(ms: Long = 1_200) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); rule.mainClock.advanceTimeBy(700) }
    private fun press(text: String) { rule.onNodeWithText(text).performClick(); rule.mainClock.advanceTimeBy(200) }
    private fun sees(text: String) = rule.onNodeWithText(text, substring = true).assertExists(text)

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
                        UrineTestSection(device, test, { test = (test ?: UrineTest()).with(it) }, { test = null })
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
    }

    @Test fun `from no device to both lights measured`() {
        show()
        rule.onAllNodesWithContentDescription("Device not connected").onFirst().assertExists()
        rule.onNodeWithText("Green light").assertDoesNotExist()
        shot("photometer-1-away")
        press("Connect the device")
        rule.onAllNodesWithContentDescription("Looking for the device").onFirst().assertExists()
        shot("photometer-2-looking")
        pass()
        rule.onAllNodesWithContentDescription("Device connected").onFirst().assertExists()
        sees("Step 1")
        shot("photometer-3-connected")

        press("Measure the clear tube")
        sees("Measuring"); shot("photometer-4-measuring")
        pass()
        sees("Step 2"); sees("21480")
        assertNull("the clear tube alone is no result", test)
        press("Measure the sample"); pass()
        assertEquals(0.208f, test!!.of(Lamp.GREEN)!!.density, 0.001f)
        sees("0.208"); sees("62.0%"); shot("photometer-5-green")

        press("Yellow light"); pass()
        sees("Step 1")
        press("Measure the clear tube"); pass(); press("Measure the sample"); pass()
        assertEquals(515, test!!.of(Lamp.YELLOW)!!.nm)
        assertEquals("the green one stays", 0.208f, test!!.of(Lamp.GREEN)!!.density, 0.001f)
        sees("0.387"); shot("photometer-6-yellow")

        press("Clear all readings"); pass()
        assertNull(test); sees("Step 1")
    }

    @Test fun `a new connection comes back to the light of the open tab`() {
        show(); press("Connect the device"); pass()
        press("Yellow light"); pass()
        rule.onNodeWithText("Measure the clear tube").assertIsEnabled()
        rule.runOnUiThread { device.disconnect() }; pass(300)
        press("Connect the device"); pass()
        // The device answers with its green light first; the open tab is the yellow one.
        rule.onNodeWithText("Measure the clear tube").assertIsEnabled()
        sees("515")
    }

    @Test fun `the drawer shows the device and its newest numbers`() {
        show()
        rule.onAllNodesWithContentDescription("Device not connected").onFirst().performClick()
        pass(300); sees("Switch the photometer on."); shot("photometer-9-drawer-away")
        rule.runOnUiThread { device.connect() }; pass()
        rule.runOnUiThread { device.ask("i0") }; pass(); rule.runOnUiThread { device.ask("i") }; pass()
        sees("Newest readings"); shot("photometer-10-drawer-here")
        rule.onAllNodesWithText("0.208").assertCountEquals(2)
        press("Disconnect"); pass(300)
        sees("Switch the photometer on.")
    }

    @Test fun `what the device refuses is said in words`() {
        show(); press("Connect the device"); pass()
        device.nextError = DeviceError.NO_LIGHT
        press("Measure the clear tube"); pass()
        sees("No light comes through the clear tube"); shot("photometer-7-refused")
        press("Measure the clear tube")
        rule.onNodeWithText("Measure the clear tube").assertIsNotEnabled()
    }

    @Test fun `readings of this visit can be read without the device`() {
        test = UrineTest(listOf(UrineReading(Lamp.GREEN, 590, 20_000f, 10_000f, 0.301f)))
        show()
        rule.onAllNodesWithContentDescription("Device not connected").onFirst().assertExists()
        sees("0.301"); sees("50.0%")
        rule.onNodeWithText("Measure the sample again").assertDoesNotExist()
        shot("photometer-8-kept")
    }
}
