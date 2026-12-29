package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.domain.attention.Closeup
import com.teamposhan.biomed.domain.attention.Games
import com.teamposhan.biomed.domain.attention.GazeSummary
import com.teamposhan.biomed.domain.attention.IrisMark
import com.teamposhan.biomed.domain.attention.Light
import com.teamposhan.biomed.domain.attention.SessionReplay
import com.teamposhan.biomed.domain.attention.Sighting
import com.teamposhan.biomed.domain.attention.toResult
import com.teamposhan.biomed.gaze.BubbleTouch
import com.teamposhan.biomed.gaze.Expression
import com.teamposhan.biomed.gaze.EyePosition
import com.teamposhan.biomed.gaze.FaceFindings
import com.teamposhan.biomed.gaze.FaceMeasures
import com.teamposhan.biomed.gaze.Findings
import com.teamposhan.biomed.gaze.FingerPoint
import com.teamposhan.biomed.gaze.Flight
import com.teamposhan.biomed.gaze.Following
import com.teamposhan.biomed.gaze.GazeFrame
import com.teamposhan.biomed.gaze.GazeModel
import com.teamposhan.biomed.gaze.HeadAngles
import com.teamposhan.biomed.gaze.HeadPlace
import com.teamposhan.biomed.gaze.Played
import com.teamposhan.biomed.gaze.Quality
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.gaze.ReplayPoint
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.gaze.ScreenGeometry
import com.teamposhan.biomed.gaze.ScreenPoint
import com.teamposhan.biomed.gaze.Side
import com.teamposhan.biomed.gaze.Tally
import com.teamposhan.biomed.gaze.Touch
import com.teamposhan.biomed.ui.screens.gaze.AdvancedPanel
import com.teamposhan.biomed.ui.screens.gaze.FilmCount
import com.teamposhan.biomed.ui.screens.gaze.BubbleGame
import com.teamposhan.biomed.ui.screens.gaze.ButterflyGame
import com.teamposhan.biomed.ui.screens.gaze.GazeIntroScreen
import com.teamposhan.biomed.ui.screens.gaze.GazeResultScreen
import com.teamposhan.biomed.ui.screens.gaze.Handover
import com.teamposhan.biomed.ui.screens.gaze.SetupPanel
import com.teamposhan.biomed.ui.screens.gaze.Signals
import com.teamposhan.biomed.ui.screens.gaze.cameraLines
import com.teamposhan.biomed.ui.screens.gaze.check
import com.teamposhan.biomed.ui.screens.gaze.drawGaze
import com.teamposhan.biomed.ui.screens.gaze.gazeLines
import com.teamposhan.biomed.ui.stimulus.Sounds
import com.teamposhan.biomed.ui.stimulus.drawScene
import com.teamposhan.biomed.ui.theme.PoshanTheme
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** The screens of the watching game, drawn for real and played with a real finger. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w891dp-h411dp-land-xxhdpi")
class GazeScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** These screens never stand still, so time moves only when a test says so. */
    @Before fun stopTheClock() { rule.mainClock.autoAdvance = false }

    private fun text(id: Int, vararg with: Any) = rule.activity.getString(id, *with)
    private fun show(content: @Composable () -> Unit) {
        rule.setContent { PoshanTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() } } }
        rule.mainClock.advanceTimeByFrame()
    }

    private fun shot(name: String) {
        val dir = System.getenv("POSHAN_SHOTS") ?: return
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ---- a made-up face ----

    private val face: List<FloatArray> = javaClass.getResourceAsStream("/canonical_face.txt")!!.bufferedReader().readLines()
        .filter { !it.startsWith("#") }.map { l -> l.split(" ").map(String::toFloat).toFloatArray() }

    private fun sighting(t: Long): Sighting {
        val yaw = 0.25 * sin(t / 900.0)
        val pitch = 0.08
        val gaze = sin(t / 700.0)
        val mesh = FloatArray(956)
        fun put(i: Int, x: Double, y: Double, z: Double) {
            val rx = cos(yaw) * x + sin(yaw) * z
            mesh[i * 2] = (0.5 + rx / 34).toFloat()
            mesh[i * 2 + 1] = (0.52 - (y * cos(pitch) - z * sin(pitch)) / 25.5).toFloat()
        }
        face.forEachIndexed { i, p -> put(i, p[0].toDouble(), p[1].toDouble(), p[2].toDouble()) }
        for ((iris, centre) in listOf(468 to -3.2, 473 to 3.2)) {
            put(iris, centre + gaze * 0.35, 2.55, 3.9)
            for (k in 0..3) put(iris + 1 + k, centre + gaze * 0.35 + 0.58 * cos(k * Math.PI / 2), 2.55 + 0.58 * sin(k * Math.PI / 2), 3.9)
        }
        val eye = Bitmap.createBitmap(132, 66, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        Canvas(eye).apply {
            drawColor(0xFF9A6B4B.toInt())
            paint.color = 0xFFF2EFEA.toInt(); drawOval(24f, 14f, 108f, 54f, paint)
            paint.color = 0xFF3B2314.toInt(); drawCircle(66f + gaze.toFloat() * 14, 33f, 15f, paint)
        }
        val open = t % 2_600 > 180
        val frame = GazeFrame(
            t, face = true, features = if (open) doubleArrayOf(gaze * 0.09, 0.02 * cos(t / 500.0), -0.1, 0.3, yaw, pitch) else null,
            eyes = EyePosition(60.0, 5.0, 372.0), head = HeadAngles(yaw, pitch, 0.0), eyesOpen = open, expression = Expression(0.5f, 0.2f, 0f), place = HeadPlace(400f, 300f, 90f),
        )
        return Sighting(
            frame, listOf(IrisMark(0.4f, 0.4f, 0.02f), IrisMark(0.6f, 0.4f, 0.02f)), Light(134f, 90f, 0.12f), 4f / 3f,
            Closeup(mesh, List(2) { Closeup.Eye(eye, floatArrayOf(0.5f + gaze.toFloat() * 14 / 132, 0.25f, 15f / 132)) }), 31, "1280 x 960",
        )
    }

    private val signals = Signals().apply { for (t in 0L..6_000 step 33) add(sighting(t).frame, ScreenPoint(0.5 + 0.3 * sin(t / 700.0), 0.5)) }

    @Test fun `setting up, plain and advanced`() {
        val now = mutableStateOf<Sighting?>(sighting(6_000))
        val advanced = mutableStateOf(false)
        show { Box(Modifier.padding(16.dp)) { SetupPanel(check(now.value!!), true, 28f, advanced.value, { advanced.value = it }, now, signals, {}, Modifier.fillMaxWidth(0.5f)) } }
        rule.onNodeWithText(text(R.string.gaze_eyes)).assertExists()
        rule.onNodeWithText(text(R.string.gaze_starting)).assertExists()
        shot("gaze-1-setup")
        rule.runOnUiThread { advanced.value = true }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("1280 x 960").assertExists()
        rule.onNodeWithText("37 cm").assertExists()
        rule.onNodeWithText(text(R.string.gaze_start)).assertExists()
        shot("gaze-2-setup-advanced")
    }

    @Test fun `bad light and distance are named`() {
        fun first(light: Light, cm: Double) = check(Sighting(GazeFrame(0, true, DoubleArray(6), EyePosition(0.0, 0.0, cm * 10), HeadAngles(0.0, 0.0, 0.0), true), light = light)).filter { !it.ok }.map { it.text }
        val good = Light(130f, 90f, 0.1f)
        assertEquals(emptyList<Int>(), first(good, 38.0))
        assertEquals(listOf(R.string.gaze_closer), first(good, 70.0))
        assertEquals(listOf(R.string.gaze_uneven), first(Light(130f, 90f, 0.6f), 38.0))
        assertEquals(listOf(R.string.gaze_backlit), first(Light(80f, 220f, 0.1f), 38.0))
        assertEquals(listOf(R.string.gaze_bright), first(Light(240f, 200f, 0.1f), 38.0))
        assertEquals(listOf(R.string.gaze_dark, R.string.gaze_back), first(Light(30f, 20f, 0.1f), 18.0).sortedBy { it != R.string.gaze_dark })
    }

    @Test fun `the advanced view during the game`() {
        val now = mutableStateOf<Sighting?>(sighting(6_000))
        show {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                drawScene(Scene.Choice(Scene.Company.TOGETHER, Side.RIGHT), 3_000)
                drawGaze(signals.gaze, 6_000)
            }
            Box(Modifier.fillMaxSize()) {
                AdvancedPanel(
                    now, signals, { gazeLines(ScreenPoint(0.8, 0.5), GazeModel.forAge(28.0)) + cameraLines(now.value, signals) },
                    Modifier.align(Alignment.TopCenter).padding(top = 6.dp).fillMaxWidth(0.62f).fillMaxHeight(0.4f),
                )
            }
        }
        rule.onNodeWithText("right").assertExists()
        rule.onNodeWithText("too dark to see").assertExists()
        shot("gaze-3-advanced")
    }

    @Test fun `the count of films is there and small`() {
        show { Box(Modifier.fillMaxSize()) { com.teamposhan.biomed.ui.stimulus.WatchStage(com.teamposhan.biomed.ui.stimulus.Cued(Scene.Getter(0), 3), null, com.teamposhan.biomed.ui.stimulus.Figures.load(rule.activity, false), { 900L }, Modifier.fillMaxSize()); FilmCount(3, 19, Modifier.align(Alignment.TopCenter)) } }
        val box = rule.onNodeWithContentDescription("Film 3 of 19").fetchSemanticsNode().boundsInRoot
        val root = rule.onRoot().fetchSemanticsNode().size
        assertTrue("$box of $root", box.height < root.height * 0.07f && box.width < root.width * 0.2f && box.bottom < root.height * 0.09f)
        shot("gaze-3b-count")
    }

    @Test fun `handing over for the finger games`() {
        var started = false
        show { Handover({ started = true }, {}) }
        rule.onNodeWithText(text(R.string.gaze_touch_body)).assertExists()
        shot("gaze-4-handover")
        rule.onNodeWithText(text(R.string.gaze_start)).performClick()
        assertTrue(started)
    }

    @Test fun `bubbles pop under a finger and misses are misses`() {
        var got: List<BubbleTouch>? = null
        val sounds = Sounds(rule.activity)
        show { BubbleGame(sounds, phone) { got = it } }
        rule.mainClock.advanceTimeBy(4_000)
        val size = rule.onRoot().fetchSemanticsNode().size.let { Offset(it.width.toFloat(), it.height.toFloat()) }
        // Where the first bubble is by the rule it is drawn by: rising a sixth of the height a second.
        fun bubble(t: Float) = Offset(size.x * 0.12f + size.y * 0.06f * sin(t * 1.4f), size.y * (1.12f - t * 0.17f))
        shot("gaze-5-bubbles")
        rule.onRoot().performTouchInput { down(bubble(3.95f)); up() }
        rule.mainClock.advanceTimeBy(100)
        rule.onRoot().performTouchInput { down(Offset(size.x * 0.55f, size.y * 0.02f)); up() }
        rule.mainClock.advanceTimeBy(22_000)
        rule.waitForIdle()
        assertEquals(listOf(true, false), got!!.map { it.hit })
        assertTrue("miss ${got!!.map { it.missMm }}", got!![0].missMm < 8 && got!![1].missMm > 8)
    }

    /** Plays the whole game with a finger that runs [lagMs] behind the butterfly. */
    private fun follow(lagMs: Long, picture: Boolean = false): List<Pair<Flight, List<FingerPoint>>> {
        val sounds = Sounds(rule.activity)
        var got: List<Pair<Flight, List<FingerPoint>>>? = null
        show { ButterflyGame(sounds) { got = it } }
        rule.mainClock.advanceTimeBy(1_500)
        if (picture) shot("gaze-6-butterfly-practice")
        val size = rule.onRoot().fetchSemanticsNode().size.let { Offset(it.width.toFloat(), it.height.toFloat()) }
        fun at(p: ScreenPoint) = Offset(p.x.toFloat() * size.x, p.y.toFloat() * size.y)
        val flights = listOf(Flight(toRight = true, seed = 11, durationMs = 6_000)) + Flight.all(seed = 23)
        flights.forEachIndexed { n, f ->
            rule.onRoot().performTouchInput { down(at(f.at(0))) }
            // Touching moves the test's clock too, so the finger goes by that and not by counting.
            val from = rule.mainClock.currentTime
            fun t() = rule.mainClock.currentTime - from
            while (t() < f.durationMs) {
                rule.mainClock.advanceTimeBy(32)
                rule.onRoot().performTouchInput { moveTo(at(f.at((t() - lagMs).coerceAtLeast(0)))) }
                if (picture && n == 1 && t() in 3_000..3_060) shot("gaze-7-butterfly")
            }
            rule.onRoot().performTouchInput { up() }
            rule.mainClock.advanceTimeBy(1_200)
        }
        rule.waitForIdle()
        assertNotNull("the game ended", got)
        return got!!
    }

    @Test fun `a finger that stays with the butterfly is measured as close`() {
        val flights = follow(lagMs = 0, picture = true)
        assertEquals(Flight.CROSSINGS, flights.size)
        val f = Touch.following(flights, phone)!!
        assertTrue("touching ${f.touching}", f.touching > 0.9)
        assertTrue("miss ${f.missMm}", f.missMm!! < 4)
    }

    @Test fun `a finger that runs behind is measured as further away and late`() {
        val f = Touch.following(follow(lagMs = 500), phone)!!
        assertTrue("miss ${f.missMm}", f.missMm!! > 7)
        assertEquals(500.0, f.lagMs!!.toDouble(), 80.0)
    }

    // ---- results ----

    private val phone = ScreenGeometry(150.0, 68.0, 4.0, 34.0)

    private fun findings(people: Double?, names: Tally, level: GazeModel.Level = GazeModel.Level.FULL) = Findings(
        Quality(27.0, 0.97, 0.86, 37.0, GazeModel.Calibration(level, 1.8, 2.9, 0.94, 40, 2)), watching = 0.9, peopleShare = people,
        peopleShareOneChild = people, peopleShareTogether = people, choiceTrials = Tally(6, 6), stuckOnOneSide = false, speakerShare = 0.71,
        cueFollowed = Tally(3, 4), cueDelayMs = 620.0, nameAnswered = names, nameDelayMs = 1_400.0, glideMatch = 0.93, glideLagMs = 160, shifted = Tally(4, 4), shiftDelayMs = 410.0,
        face = FaceFindings(FaceMeasures(52.0, 0.93, 7.0, 0.21, 0.31, 0.12, 0.27), FaceMeasures(61.0, 0.86, 11.0, 0.18, 0.04, 0.05, 0.11)), seconds = 231.0,
        backToName = Tally(4, 5), backToSound = Tally(2, 4), looksPerMinute = 27.0, headSpeed = 11.0,
    )

    private val games = Games(List(14) { BubbleTouch(it * 1_000L, it % 7 != 0, 4.0, 1_300) }, Following(9.0, 0.94, 200))

    private fun result(f: Findings, advanced: Boolean = false) = f.toResult(Reading.of(f, 28.0), games, advanced, track)

    /** Four and a half minutes, with a stretch in which the face was not seen. */
    private val track = com.teamposhan.biomed.data.model.MovementTrack(
        eyesAcross = List(268) { if (it in 100..112) -999 else (50 + 38 * sin(it / 5.0) * (if (it % 23 < 12) 1.0 else 0.4)).toInt() },
        headTurn = List(268) { if (it in 100..112) -999 else (9 * sin(it / 9.0) + if (it in 60..64 || it in 180..186) 41 else 0).toInt() },
        headNod = List(268) { 4 }, lipsOpen = List(268) { if (it in 100..112) -999 else if (it % 31 < 7) 14 + it % 9 else 2 }, smile = List(268) { 20 },
        scenes = listOf("LEARNING" to 0, "PEOPLE" to 26, "NAME" to 52, "TALK" to 62, "FOLLOW" to 84, "NEW" to 94, "FOLLOW" to 102, "DANCE" to 112, "PEOPLE" to 121, "NAME" to 145, "NEW" to 155, "FOLLOW" to 163, "NAME" to 180, "PEOPLE" to 190, "NEW" to 214)
            .map { (k, t) -> com.teamposhan.biomed.data.model.MovementTrack.Mark(k, t) },
    )

    private fun replay(): SessionReplay {
        val scene = Scene.Choice(Scene.Company.TOGETHER, Side.RIGHT)
        val frames = (0L..10_000 step 33).map { sighting(it).frame }
        return SessionReplay(listOf(Played(scene, 0, 10_000)), frames.map { ReplayPoint(it.tMs, ScreenPoint(0.5 + 0.3 * sin(it.tMs / 700.0), 0.5)) }, frames)
    }

    @Test @Config(qualifiers = "w411dp-h3600dp-port-xhdpi")
    fun `an ordinary result says so and shows everything it rests on`() {
        val before = result(findings(0.58, Tally(2, 3)))
        show { GazeResultScreen(result(findings(0.64, Tally(3, 3))), before, replay(), false, {}, {}) }
        rule.mainClock.advanceTimeBy(2_500)
        for (s in listOf(
            text(R.string.gaze_out_nothing), text(R.string.gaze_did_people, 64), text(R.string.gaze_last_time, "58%"), text(R.string.gaze_did_name, 3, 3),
            text(R.string.gaze_res_smiled, 31), text(R.string.gaze_did_butterfly, 9),
        )) rule.onNodeWithText(s).assertExists(s)
        rule.onNodeWithText(text(R.string.gaze_again)).assertDoesNotExist()
        rule.onNodeWithText(text(R.string.gaze_advanced)).performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText(text(R.string.gaze_signals_key)).assertExists()
        rule.onNodeWithText(text(R.string.gaze_more)).performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Following a moving target (1 is exactly)").assertExists()
        rule.onNodeWithText("Points for the watching game").assertExists()
        rule.onNodeWithText("Eyes, head and lips").assertExists()
        shot("gaze-8-result")
    }

    @Test @Config(qualifiers = "w411dp-h1400dp-port-xhdpi")
    fun `two things standing out ask for a check`() {
        show { GazeResultScreen(result(findings(0.2, Tally(0, 4))), null, null, false, {}, {}) }
        rule.onNodeWithText(text(R.string.gaze_out_ask)).assertExists()
        shot("gaze-9-result-ask")
    }

    @Test fun `a run with the advanced view open is never judged`() {
        val r = result(findings(0.1, Tally(0, 4)), advanced = true)
        assertTrue(r.inconclusive && r.standsOut.isEmpty() && r.advancedView)
        show { GazeResultScreen(r, null, null, false, {}, {}) }
        rule.onNodeWithText(text(R.string.gaze_out_advanced)).assertExists()
        rule.onNodeWithText(text(R.string.gaze_again)).assertExists()
    }

    @Test fun `results of the old version are not shown as results`() {
        show { GazeResultScreen(AttentionResult(socialAttentionRatio = 0.8f, inconclusive = false), null, null, false, {}, {}) }
        rule.onNodeWithText(text(R.string.gaze_old)).assertExists()
        assertEquals(GazeSummary.OLD_ENGINE, GazeSummary.conclusion(AttentionResult(inconclusive = false)))
    }

    @Test fun `the stored record fits in the column it is backed up to`() {
        val json = Json { encodeDefaults = true }.encodeToString(AttentionResult.serializer(), result(findings(0.123456789, Tally(1, 3))).copy(movement = null))
        assertTrue("${json.length} characters", json.length < 4_096)
        assertEquals(result(findings(0.64, Tally(3, 3))), Json.decodeFromString(AttentionResult.serializer(), Json.encodeToString(AttentionResult.serializer(), result(findings(0.64, Tally(3, 3))))))
        assertTrue(abs(result(findings(0.64, Tally(3, 3))).peopleShare!! - 0.64f) < 1e-6)
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    fun `the introduction plays what the child will see`() {
        show { GazeIntroScreen("c1", "Asha", 28f) {} }
        rule.mainClock.advanceTimeBy(3_000)
        rule.onNodeWithText(text(R.string.gaze_private)).assertExists()
        shot("gaze-0-intro")
    }
}
