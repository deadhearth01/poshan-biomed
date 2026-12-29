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
import androidx.compose.ui.test.onLast
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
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
    /** In the drawer, which lies over the page and comes after it. */
    private fun pressTop(text: String) { rule.onAllNodesWithText(text).onLast().performClick(); rule.mainClock.advanceTimeBy(200) }
    private fun closeDrawer() { rule.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.Dismiss)).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.Dismiss); pass(600); rule.mainClock.advanceTimeBy(1_000) }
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

    private fun tab(light: String) { rule.onAllNodes(hasText(light) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst().performClick(); pass(200) }
    private fun touch(row: String) { rule.onAllNodesWithText(row).onFirst().performClick(); pass(200) }
    private val on get() = device.link.value as com.teamposhan.biomed.photometer.Link.On

    /** Both lights by touch: the clear tube with each, then the sample with each. */
    private fun measure(lights: List<String> = listOf("Green light", "Yellow light")) {
        for (light in lights) { tab(light); work(2); touch("Light through the clear tube"); work(3) }
        for (light in lights) { tab(light); work(2); touch("Light through the sample"); work(2) }
    }

    @Test fun `from no device to a result for both lights`() {
        show()
        rule.onAllNodesWithContentDescription("Device not connected").onFirst().assertExists()
        shot("photometer-1-away")
        press("Connect the device")
        rule.onAllNodesWithContentDescription("Looking for the device").onFirst().assertExists()
        shot("photometer-2-looking")
        pass(); work(2)
        sees("Urine test"); sees("Begin with the clear tube."); shot("photometer-3-begin")

        touch("Light through the sample"); work(1)
        assertTrue("nothing to compare it with", on.touched.isEmpty()); assertNull(test)

        touch("Light through the clear tube"); shot("photometer-4-zero"); work(3)
        sees("21480"); sees("This light is ready. Put the sample in and touch I."); shot("photometer-5-ready")
        assertNull("the clear tube alone is no result", test)
        val before = on; work(3)
        assertEquals("it stands still until it is touched", before, on)

        touch("Light through the sample"); work(2)
        assertEquals(0.208f, test!!.of(Lamp.GREEN)!!.density, 0.02f); assertEquals(515, test!!.of(Lamp.GREEN)!!.nm)
        assertNull(test!!.of(Lamp.YELLOW)); sees("Kept with this visit: OD 0.2"); shot("photometer-6-kept")

        tab("Yellow light"); work(2); assertEquals(Lamp.YELLOW, on.state.lamp)
        touch("Light through the clear tube"); work(3); sees("18960"); touch("Light through the sample"); work(2)
        assertEquals(0.387f, test!!.of(Lamp.YELLOW)!!.density, 0.04f); assertEquals(590, test!!.of(Lamp.YELLOW)!!.nm)
        sees("Result of the urine test"); sees("× 128"); shot("photometer-7-both")

        // Everything anew with whatever stands in it: shown, but no result.
        val kept = test
        rule.onAllNodesWithContentDescription("Measure everything again").onFirst().performClick(); work(5)
        assertEquals(kept, test); sees("This is not kept."); shot("photometer-8-refreshed")
        press("Delete this result"); pass(300); assertNull(test)
    }

    @Test fun `the graph runs in the urine test too, and the numbers wait for a touch`() {
        show(); press("Connect the device"); pass(); work(2); touch("Light through the clear tube"); work(3)
        press("Graph"); work(5); assertTrue(on.live!!.points.size >= 3); sees("Density (OD)"); shot("photometer-9-test-graph")
        press("Numbers"); work(2); val still = on; work(3); assertEquals(still, on)
    }

    @Test fun `after a lost connection it is calibrated again and the result stays`() {
        show(); press("Connect the device"); pass(); measure()
        assertEquals(2, test!!.readings.size)
        rule.runOnUiThread { device.disconnect() }; pass(300)
        sees("Connect the device"); sees("Result of the urine test")
        press("Connect the device"); pass(); work(1)
        assertTrue(!on.calibrated)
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

        pressTop("Density (OD)"); shot("photometer-12-live-density")
        rule.onAllNodesWithContentDescription("Measure again now").onFirst().performClick(); pass(200)
        assertEquals("the graph starts over", 0, points().size); shot("photometer-13-live-refreshed")
        repeat(5) { pass(1_050) }; assertTrue(points().isNotEmpty())
        // The page under the drawer names the lamps as well.
        rule.onAllNodes(hasText("Yellow light") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onLast().performClick(); repeat(9) { pass(1_050) }
        assertEquals("the lamp in the device is switched", Lamp.YELLOW, (device.link.value as com.teamposhan.biomed.photometer.Link.On).state.lamp)
        assertEquals(Lamp.YELLOW, (device.link.value as com.teamposhan.biomed.photometer.Link.On).live!!.lamp); assertTrue(points().isNotEmpty())
        pressTop("Light (I)"); shot("photometer-14-live-yellow")
        assertNull("watching is no result", test)

        pressTop("Numbers"); pass(1_050); rule.onAllNodesWithText("Density (OD)").assertCountEquals(0)
        sees("Light coming through now"); shot("photometer-15-live-numbers")
        val before = points().last().sample; repeat(2) { pass(1_050) }
        assertTrue("the numbers go on", points().last().sample != before)
        rule.onAllNodesWithText(points().last().sample.fixed(0)).onFirst().assertExists()
        pressTop("I₀"); rule.runOnIdle { assertTrue(points().isNotEmpty()) }; shot("photometer-16-fetching")
        repeat(4) { pass(1_050) }; sees("18960")
        pressTop("Graph"); pass(300); sees("Density (OD)"); pressTop("I"); repeat(3) { pass(1_050) }
        assertEquals(emptySet<Any>(), (device.link.value as com.teamposhan.biomed.photometer.Link.On).live!!.fetching); shot("photometer-17-graph-buttons")

        // Closed, the page under it has the device again, on its own light.
        closeDrawer(); work(3)
        val back = (device.link.value as com.teamposhan.biomed.photometer.Link.On)
        assertEquals("the page's own light is on again", Lamp.GREEN, back.state.lamp); work(3)
        assertEquals("and nothing is measured without a touch", back, device.link.value)
        rule.onAllNodesWithText("Light through the sample").onFirst().performClick(); pass(200); work(2)
        assertTrue(Lamp.GREEN in (device.link.value as com.teamposhan.biomed.photometer.Link.On).touched)
    }

    @Test fun `what the device refuses is said in words`() {
        show(); press("Connect the device"); pass(); work(2)
        device.nextError = DeviceError.NO_LIGHT
        touch("Light through the clear tube"); work(2)
        sees("Almost no light comes through the clear tube"); assertTrue(on.calibrations.isEmpty()); shot("photometer-11-refused")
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
