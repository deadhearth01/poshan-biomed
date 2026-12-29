package com.teamposhan.biomed.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.photometer.DeviceError
import com.teamposhan.biomed.photometer.DeviceState
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.Link
import com.teamposhan.biomed.photometer.Nearby
import com.teamposhan.biomed.photometer.PhotometerLink
import com.teamposhan.biomed.photometer.Task
import com.teamposhan.biomed.photometer.Trace
import com.teamposhan.biomed.photometer.Traced
import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.ui.dev.DeviceDebug
import com.teamposhan.biomed.ui.theme.PoshanTheme
import java.io.File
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The developer's page about the connection: every button reaches the device, and the report names nobody. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h1500dp-port-xhdpi")
class DeviceDebugTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class Fake : Traced {
        val done = ArrayList<String>()
        override val link = MutableStateFlow<Link>(Link.Off(Link.Problem.NOT_FOUND))
        override val finished = MutableSharedFlow<List<UrineReading>>()
        override val trace = MutableStateFlow(Trace())
        override fun connect() { done += "connect" }
        override fun disconnect() { done += "disconnect" }
        override fun start(task: Task) = Unit
        override fun send(command: String): Boolean { if (link.value !is Link.On) return false; done += command; return true }
        override fun readSignal() { done += "signal" }
        override fun lookAround() { done += "look" }
        override fun connectAfresh() { done += "afresh" }
        override fun drop() { done += "drop" }
        override fun clearLog() { trace.value = Trace() }
    }

    private val device = Fake()

    @Before fun stopTheClock() { rule.mainClock.autoAdvance = false }
    private fun press(text: String) { rule.onNodeWithText(text).performClick(); rule.mainClock.advanceTimeBy(300) }
    private fun sees(text: String) = rule.onAllNodesWithText(text, substring = true).onFirst().assertExists(text)

    @Test fun `everything can be read and done by hand`() {
        rule.setContent { PoshanTheme { Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(20.dp)) { DeviceDebug(device) } } }
        rule.mainClock.advanceTimeBy(300)
        sees("Not connected (NOT_FOUND)")
        press("i0  clear tube"); sees("Not connected."); assertTrue(device.done.isEmpty())

        rule.runOnUiThread {
            val state = DeviceState(true, false, Lamp.GREEN, DeviceError.NONE, 8, 21_480f, 13_317f, 0.208f, listOf(590, 515))
            device.link.value = Link.On(state, mapOf(Lamp.GREEN to state))
            device.trace.value = Trace(
                listOf("13:29:17.684  searching", "13:29:17.764  found Photometer, -50 dBm", "13:29:18.212  connected", "13:29:20.001  → i", "13:29:21.690  ← lamp 1  I0 21480.0  I 13317.0  OD 0.208  gain 8  NONE  (1689 ms)"),
                -52, 14, "01 01 00 08 00 D0 A7 46", "i", 1689, 1, listOf(Nearby("Photometer", -50, true), Nearby("Somebody's watch", -77, false)),
            )
        }
        rule.mainClock.advanceTimeBy(300)
        sees("OLD: 590/515 nm"); sees("answered in 1689 ms"); sees("-52 dBm, strong")
        for ((_, name) in listOf("1" to "green lamp", "2" to "yellow lamp", "i0" to "clear tube", "i" to "sample", "r" to "forget readings").map { it to "${it.first}  ${it.second}" }) press(name)
        for (name in listOf("Connect", "Disconnect", "Connect afresh", "Cut it, to test", "Look around")) press(name)
        assertEquals(listOf("1", "2", "i0", "i", "r", "connect", "disconnect", "afresh", "drop", "look"), device.done.filter { it != "signal" })
        assertTrue("signal" in device.done)
        shot("debug-device")

        press("Copy")
        val copied = (rule.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip!!.getItemAt(0).text.toString()
        assertTrue(copied, "→ i" in copied && "OLD: 590/515" in copied)
        assertFalse("other people's devices stay out of it", "watch" in copied)
        press("Clear"); sees("Nothing yet.")
    }

    /** The real one, on a phone that has nothing to connect to: nothing may fail. */
    @Test fun `without a connection the real link refuses quietly`() {
        val real = PhotometerLink.of(rule.activity)
        assertFalse(real.send("i")); real.readSignal(); real.drop(); real.lookAround(); real.connect()
        assertTrue(real.link.value is Link.Off); assertTrue(real.trace.value.log.isNotEmpty())
        real.clearLog(); assertTrue(real.trace.value.log.isEmpty())
    }

    private fun shot(name: String) {
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
