@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens.gaze

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Size
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.domain.attention.GazeCamera
import com.teamposhan.biomed.domain.attention.SessionReplay
import com.teamposhan.biomed.domain.attention.Sighting
import com.teamposhan.biomed.domain.attention.toResult
import com.teamposhan.biomed.gaze.Analysis
import com.teamposhan.biomed.gaze.BubbleTouch
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.gaze.ScreenGeometry
import com.teamposhan.biomed.gaze.SessionDirector
import com.teamposhan.biomed.ui.components.LockLandscape
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.stimulus.Sounds
import com.teamposhan.biomed.ui.stimulus.drawScene
import com.teamposhan.biomed.ui.theme.riskColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

private enum class Stage { SETUP, RUNNING, SCORING }

/**
 * The watching game, from setting up the phone to the finished result.
 *
 * Lies on its side: the two halves of the screen are then about twenty degrees apart from a
 * child's lap distance, against five upright, and twenty can be told apart reliably.
 */
@Composable
fun GazeSessionScreen(
    childName: String,
    ageMonths: Float,
    onComplete: (AttentionResult, SessionReplay) -> Unit,
    onUnsupported: () -> Unit,
    onBack: () -> Unit,
) {
    LockLandscape()
    FullScreen()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    if (!allowed) {
        Message(stringResource(R.string.attention_camera_permission)) {
            PoshanPrimaryButton(stringResource(R.string.permissions_allow_all)) { ask.launch(Manifest.permission.CAMERA) }
            PoshanTonalButton("Back", onClick = onBack)
        }
        return
    }

    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val seen = remember { ConcurrentLinkedQueue<Sighting>() }
    val camera = remember { GazeCamera(context.applicationContext, ageMonths) { seen += it } }
    val sounds = remember { Sounds(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { sounds.close() } }

    var stage by remember { mutableStateOf(Stage.SETUP) }
    var latest by remember { mutableStateOf<Sighting?>(null) }
    var checks by remember { mutableStateOf<List<Check>>(emptyList()) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var director by remember { mutableStateOf<SessionDirector?>(null) }
    var screen by remember { mutableStateOf<ScreenGeometry?>(null) }
    val touches = remember { ArrayList<BubbleTouch>() }
    val stop = remember { mutableStateOf(false) }

    fun begin() {
        val geometry = screenGeometry(view, size)
        seen.clear()
        screen = geometry
        director = SessionDirector(geometry, ageMonths.toDouble(), seed = System.currentTimeMillis().toInt())
        stage = Stage.RUNNING
    }

    // Setting up: look at what the camera sees a few times a second, and start by itself once
    // everything has been right for a moment, because the adult's hands are full.
    if (stage == Stage.SETUP) LaunchedEffect(Unit) {
        var goodSince = 0L
        while (true) {
            var newest: Sighting? = null
            while (true) newest = seen.poll() ?: break
            if (newest != null) {
                latest = newest
                checks = check(newest)
                val now = System.currentTimeMillis()
                if (checks.all { it.ok }) { if (goodSince == 0L) goodSince = now } else goodSince = 0L
                if (goodSince != 0L && now - goodSince > READY_MS) { begin(); break }
            }
            if (!camera.working) break
            delay(90)
        }
    }

    // The scene and its clock are read only while drawing, so sixty frames a second redraw
    // one canvas and recompose nothing.
    val clock = remember { mutableLongStateOf(0L) }
    val showing = remember { mutableStateOf<Scene?>(null) }
    var lost by remember { mutableStateOf(false) }

    val running = director
    if (stage == Stage.RUNNING && running != null) LaunchedEffect(running) {
        var lastFace = System.nanoTime() / 1_000_000
        while (!running.finished) {
            withFrameNanos { ns ->
                val now = ns / 1_000_000
                while (true) {
                    val s = seen.poll() ?: break
                    running.onFrame(s.frame)
                    if (s.frame.face) lastFace = now
                }
                if (stop.value) running.stop(now)
                val scene = running.update(now)
                val t = running.timeInScene(now)
                sounds.follow(scene, now - t, t)
                if (showing.value !== scene) showing.value = scene
                clock.longValue = t
                val missing = now - lastFace > 3_500 && scene !is Scene.NameCall && scene !is Scene.Bubbles
                if (missing != lost) lost = missing
            }
            if (stop.value) break
        }
        stage = Stage.SCORING
        val geometry = screen!!
        val (result, replay) = withContext(Dispatchers.Default) {
            val findings = Analysis.run(running.played, running.frames, touches, running.model, geometry)
            findings.toResult(Reading.of(findings, ageMonths.toDouble())) to
                SessionReplay(running.played.toList(), Analysis.path(running.frames, running.model, geometry))
        }
        onComplete(result, replay)
    }

    BackHandler(enabled = stage == Stage.RUNNING) { stop.value = true }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).onSizeChanged { size = it }) {
        // Stays bound underneath for the whole session; restarting the camera between the
        // check and the game would lose the exposure it had settled on.
        Row(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().clip(MaterialTheme.shapes.extraLarge).background(Color.Black)) {
                CameraFeed(camera)
                if (stage == Stage.SETUP) EyeMarks(latest)
            }
            if (stage == Stage.SETUP) {
                if (camera.working) SetupPanel(checks, latest?.frame?.face == true, ageMonths, ::begin, Modifier.weight(1f)) else {
                    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Center) {
                        Text(stringResource(R.string.gaze_unsupported), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(16.dp))
                        PoshanPrimaryButton(stringResource(R.string.continue_label), onClick = onUnsupported)
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }

        if (stage == Stage.RUNNING && running != null) {
            Canvas(Modifier.fillMaxSize()) { drawScene(showing.value, clock.longValue) }
            if (showing.value is Scene.Bubbles) Bubbles(clock, sounds, screen!!, touches)
            Prompt(showing, clock, childName, lost)
            HoldToStop(Modifier.align(Alignment.TopEnd)) { scope.launch { stop.value = true } }
        }
        if (stage == Stage.SCORING) Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            LoadingIndicator(Modifier.size(72.dp))
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.gaze_scoring), style = MaterialTheme.typography.titleMedium)
        }
    }
}

private const val READY_MS = 2_200L

// ---------------------------------------------------------------------------
// Setting up
// ---------------------------------------------------------------------------

internal class Check(val text: Int, val ok: Boolean)

internal fun check(s: Sighting): List<Check> {
    val f = s.frame
    if (!f.face) return listOf(Check(R.string.gaze_no_face, false))
    val cm = f.eyes?.distance?.div(10)
    val head = f.head
    val face = s.faceLight ?: 128f
    val back = s.backLight ?: 128f
    return listOf(
        Check(R.string.gaze_face, true),
        when {
            cm != null && cm > 55 -> Check(R.string.gaze_closer, false)
            cm != null && cm < 24 -> Check(R.string.gaze_back, false)
            else -> Check(R.string.gaze_distance, true)
        },
        when {
            face < 55 -> Check(R.string.gaze_dark, false)
            back - face > 90 -> Check(R.string.gaze_backlit, false)
            else -> Check(R.string.gaze_light, true)
        },
        if (head != null && abs(head.yawDeg) < 22 && abs(head.pitchDeg) < 25) Check(R.string.gaze_straight, true) else Check(R.string.gaze_turned, false),
        if (f.usable) Check(R.string.gaze_eyes, true) else Check(R.string.gaze_no_eyes, false),
    )
}

@Composable
private fun SetupPanel(checks: List<Check>, faceSeen: Boolean, ageMonths: Float, onStart: () -> Unit, modifier: Modifier) {
    val ready = checks.size > 1 && checks.all { it.ok }
    Column(modifier.fillMaxHeight()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.gaze_where), style = MaterialTheme.typography.bodyMedium)
            if (ageMonths >= 12f) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.gaze_helper), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(12.dp))
            checks.forEach { c ->
                Row(Modifier.padding(vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    val tint = if (c.ok) riskColors.low else riskColors.monitor
                    Box(Modifier.size(28.dp).background(tint.copy(alpha = 0.18f), CircleShape), Alignment.Center) {
                        Icon(if (c.ok) Icons.Filled.Check else Icons.Filled.MoreHoriz, null, Modifier.size(18.dp), tint)
                    }
                    Text(stringResource(c.text), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        if (ready) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LoadingIndicator(Modifier.size(40.dp))
                Text(stringResource(R.string.gaze_starting), style = MaterialTheme.typography.titleMedium)
            }
        } else {
            // Never a dead end: the checks advise, and the scoring judges what was really seen.
            PoshanTonalButton(stringResource(R.string.gaze_start_anyway), enabled = faceSeen, onClick = onStart)
        }
    }
}

/** Rings on the irises being followed, so the adult can see that it is working. */
@Composable
private fun EyeMarks(sighting: Sighting?) {
    val good = riskColors.low
    val weak = riskColors.monitor
    Canvas(Modifier.fillMaxSize()) {
        val s = sighting ?: return@Canvas
        // The same middle crop the preview uses, or the rings would sit beside the eyes.
        val scale = max(size.width / s.aspect, size.height)
        val left = (size.width - scale * s.aspect) / 2
        val top = (size.height - scale) / 2
        for (iris in s.irises) {
            val c = Offset(left + iris.x * scale * s.aspect, top + iris.y * scale)
            drawCircle(if (s.frame.usable) good else weak, iris.radius * scale, c, style = Stroke(2.5.dp.toPx()))
            drawCircle(Color.White, 2.dp.toPx(), c)
        }
    }
}

@Composable
private fun CameraFeed(camera: GazeCamera) {
    val owner = LocalLifecycleOwner.current
    val thread = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose {
            // Closed on the thread that built it, after its last picture.
            thread.execute { camera.close() }
            thread.shutdown()
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            val feed = PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                runCatching {
                    val provider = future.get()
                    val preview = Preview.Builder().build().also { it.surfaceProvider = feed.surfaceProvider }
                    // More pixels across the iris mean finer steps of gaze, but a phone short of
                    // memory loses more to slowness than it gains.
                    val small = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).let { it.isLowRamDevice || it.memoryClass < 192 }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .setResolutionSelector(
                            ResolutionSelector.Builder()
                                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                                .setResolutionStrategy(
                                    ResolutionStrategy(if (small) Size(640, 480) else Size(960, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                                ).build(),
                        ).build().also { it.setAnalyzer(thread, camera) }
                    provider.unbindAll()
                    camera.use(provider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis).cameraInfo)
                }
            }, ContextCompat.getMainExecutor(context))
            feed
        },
    )
}

/** The screen's true size, and where its camera is: the cut-out marks the spot on most phones. */
private fun screenGeometry(view: View, size: IntSize): ScreenGeometry {
    val m = view.resources.displayMetrics
    // A few phones report a made-up physical density; the nominal one is then closer.
    fun perInch(reported: Float) = if (abs(reported / m.densityDpi - 1) > 0.35f) m.densityDpi.toFloat() else reported
    val x = perInch(m.xdpi) / 25.4
    val y = perInch(m.ydpi) / 25.4
    val hole = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) view.rootWindowInsets?.displayCutout?.boundingRects?.firstOrNull() else null
    return ScreenGeometry(
        widthMm = size.width / x,
        heightMm = size.height / y,
        cameraX = if (hole != null) hole.exactCenterX() / x else 0.0,
        cameraY = if (hole != null) hole.exactCenterY() / y else size.height / y / 2,
    )
}

/** Hides the system bars, keeps the screen lit and bright, and puts everything back after. */
@Composable
private fun FullScreen() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = view.context.activity()?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val brightness = window?.attributes?.screenBrightness
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        window?.let { it.attributes = it.attributes.apply { screenBrightness = 0.9f } }
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            bars?.show(WindowInsetsCompat.Type.systemBars())
            if (brightness != null) window.attributes = window.attributes.apply { screenBrightness = brightness }
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

@Composable
private fun Message(text: String, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(text, style = MaterialTheme.typography.titleMedium)
        actions()
    }
}

// ---------------------------------------------------------------------------
// During the game
// ---------------------------------------------------------------------------

/** Words for the adult, small and pale at the bottom edge where a small child has no use for them. */
@Composable
private fun Prompt(showing: androidx.compose.runtime.State<Scene?>, clock: androidx.compose.runtime.LongState, childName: String, lost: Boolean) {
    val calling by remember {
        androidx.compose.runtime.derivedStateOf {
            if (showing.value !is Scene.NameCall) 0 else if (clock.longValue < Scene.NameCall.PROMPT_AT_MS) 1 else if (clock.longValue < Scene.NameCall.PROMPT_AT_MS + 2_500) 2 else 0
        }
    }
    val text = when {
        calling == 1 -> stringResource(R.string.gaze_call_soon)
        calling == 2 -> stringResource(R.string.gaze_call_now, childName)
        lost -> stringResource(R.string.gaze_lost)
        else -> null
    }
    Box(Modifier.fillMaxSize().padding(bottom = 14.dp), Alignment.BottomCenter) {
        AnimatedVisibility(text != null, enter = fadeIn(), exit = fadeOut()) {
            Text(
                text.orEmpty(),
                Modifier.background(Color(0xCC26332F), CircleShape).padding(horizontal = 22.dp, vertical = 8.dp),
                color = Color.White, style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

/** Held and not tapped, because the child's fingers are on the screen too. */
@Composable
private fun HoldToStop(modifier: Modifier, onStop: () -> Unit) {
    var held by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.gaze_hold)
    Row(modifier.padding(10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (held > 0f) Text(label, color = Color(0x99000000), style = MaterialTheme.typography.labelMedium)
        Box(
            Modifier.size(44.dp).pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val filling = scope.launch {
                        val from = System.nanoTime()
                        while (held < 1f) withFrameNanos { held = ((System.nanoTime() - from) / 1.1e9f).coerceAtMost(1f) }
                        onStop()
                    }
                    tryAwaitRelease()
                    filling.cancel()
                    held = 0f
                })
            },
            Alignment.Center,
        ) {
            if (held > 0f) CircularWavyProgressIndicator(progress = { held }, modifier = Modifier.fillMaxSize())
            Icon(Icons.Filled.Close, label, Modifier.size(20.dp), Color(0x55000000))
        }
    }
}

private class Bubble(val born: Long, val x: Float, val size: Float, val drift: Float, val colour: Color) {
    var poppedAt = -1L
}

/** Bubbles rise and wait to be popped. Touch is exact at any camera speed, so it is worth measuring. */
@Composable
private fun Bubbles(clock: androidx.compose.runtime.LongState, sounds: Sounds, screen: ScreenGeometry, touches: MutableList<BubbleTouch>) {
    val colours = listOf(Color(0xFFE64980), Color(0xFF3A6EE8), Color(0xFF2A9D8F), Color(0xFFF77F00), Color(0xFF7048E8))
    val bubbles = remember { ArrayList<Bubble>() }
    fun place(b: Bubble, t: Long, w: Float, h: Float): Offset {
        val age = (t - b.born) / 1000f
        return Offset(w * b.x + h * 0.06f * sin(age * 1.4f + b.drift), h * (1.12f - age * 0.17f))
    }
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val at = awaitFirstDown().position
                val t = clock.longValue
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                val near = bubbles.filter { it.poppedAt < 0 }.minByOrNull { (place(it, t, w, h) - at).getDistance() } ?: return@awaitEachGesture
                val d = place(near, t, w, h) - at
                val mm = screen.widthMm / w
                // A small finger is as wide as a third of a bubble, so near enough counts.
                val hit = d.getDistance() < near.size * h * 1.2f
                touches += BubbleTouch(t, hit, hypot(d.x, d.y) * mm, t - near.born)
                if (hit) { near.poppedAt = t; sounds.play(R.raw.snd_pop) }
            }
        },
    ) {
        val t = clock.longValue
        if (bubbles.isEmpty() || t - bubbles.last().born > 850) {
            val n = bubbles.size
            bubbles += Bubble(t, 0.12f + 0.76f * ((n * 0.381f) % 1f), 0.125f + 0.03f * (n % 3), n * 1.7f, colours[n % colours.size])
        }
        for (b in bubbles) drawBubble(b, t, place(b, t, size.width, size.height))
    }
}

private fun DrawScope.drawBubble(b: Bubble, t: Long, at: Offset) {
    val r = b.size * size.height
    if (b.poppedAt >= 0) {
        val k = (t - b.poppedAt) / 320f
        if (k < 1f) for (i in 0 until 9) {
            val a = i * 0.698f
            drawCircle(b.colour.copy(alpha = 1 - k), r * 0.13f * (1 - k), at + Offset(kotlin.math.cos(a), sin(a)) * (r * (0.7f + k)))
        }
        return
    }
    if (at.y < -r) return
    drawCircle(b.colour.copy(alpha = 0.42f), r, at)
    drawCircle(b.colour, r, at, style = Stroke(r * 0.07f))
    drawCircle(Color.White.copy(alpha = 0.85f), r * 0.17f, at + Offset(-r * 0.38f, -r * 0.42f))
}
