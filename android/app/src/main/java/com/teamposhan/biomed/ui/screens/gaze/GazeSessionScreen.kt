@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens.gaze

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.Surface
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
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.domain.attention.Games
import com.teamposhan.biomed.domain.attention.GazeCamera
import com.teamposhan.biomed.domain.attention.SessionReplay
import com.teamposhan.biomed.domain.attention.Sighting
import com.teamposhan.biomed.domain.attention.toResult
import com.teamposhan.biomed.gaze.Analysis
import com.teamposhan.biomed.gaze.BubbleTouch
import com.teamposhan.biomed.gaze.FingerPoint
import com.teamposhan.biomed.gaze.Flight
import com.teamposhan.biomed.gaze.GazeModel
import com.teamposhan.biomed.gaze.LiveGaze
import com.teamposhan.biomed.gaze.Movement
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.gaze.ScreenGeometry
import com.teamposhan.biomed.gaze.SessionDirector
import com.teamposhan.biomed.gaze.Touch
import com.teamposhan.biomed.gaze.TouchGame
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.LockLandscape
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.stimulus.Sounds
import com.teamposhan.biomed.domain.attention.NameVoice
import com.teamposhan.biomed.text.Words
import com.teamposhan.biomed.ui.stimulus.Cued
import com.teamposhan.biomed.ui.stimulus.WatchStage
import com.teamposhan.biomed.ui.stimulus.rememberFigures
import com.teamposhan.biomed.ui.theme.riskColors
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Stage { SETUP, WATCHING, HANDOVER, BUBBLES, BUTTERFLY, SCORING }

/**
 * The watching game, from setting up the phone to the finished result.
 *
 * Lies on its side: the two halves of the screen are then about twenty degrees apart from a
 * child's lap distance, against five upright, and twenty can be told apart reliably.
 *
 * @param before what stood out at the child's last session
 * @param onStopped called when it was stopped before anything worth keeping was seen
 */
@Composable
fun GazeSessionScreen(
    childId: String,
    childName: String,
    ageMonths: Float,
    before: Set<Reading.Topic>,
    onComplete: (AttentionResult, SessionReplay) -> Unit,
    onUnsupported: () -> Unit,
    onStopped: () -> Unit,
) {
    LockLandscape()
    FullScreen()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it; refused = !it }
    // Coming back from the phone's settings, the answer may have changed.
    LifecycleResumeEffect(Unit) {
        allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose {}
    }
    if (!allowed) {
        Message(stringResource(R.string.attention_camera_permission)) {
            // After two refusals Android no longer asks, and only its settings can change it.
            if (refused) PoshanPrimaryButton(stringResource(R.string.gaze_open_settings)) {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            } else PoshanPrimaryButton(stringResource(R.string.permissions_allow_all)) { ask.launch(Manifest.permission.CAMERA) }
            PoshanTonalButton(stringResource(R.string.back), onClick = onStopped)
        }
        return
    }

    val view = LocalView.current
    val seen = remember { ConcurrentLinkedQueue<Sighting>() }
    val camera = remember { GazeCamera(context.applicationContext, ageMonths) { seen += it } }
    val sounds = remember { Sounds(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { sounds.close() } }
    val figures by rememberFigures(small = remember { isShortOfMemory(context) })
    var voice by remember { mutableStateOf<NameVoice?>(null) }
    LaunchedEffect(childId) {
        voice = NameVoice.find(context.applicationContext, childId, childName, Words.language)
        sounds.learn(context.applicationContext, voice)
    }

    var stage by remember { mutableStateOf(Stage.SETUP) }
    val latest = remember { mutableStateOf<Sighting?>(null) }
    var checks by remember { mutableStateOf<List<Check>>(emptyList()) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var director by remember { mutableStateOf<SessionDirector?>(null) }
    var screen by remember { mutableStateOf<ScreenGeometry?>(null) }
    var smallPictures by remember { mutableStateOf(isShortOfMemory(context)) }
    var touches by remember { mutableStateOf<List<BubbleTouch>>(emptyList()) }
    var flights by remember { mutableStateOf<List<Pair<Flight, List<FingerPoint>>>>(emptyList()) }
    val games = remember(ageMonths) { TouchGame.forAge(ageMonths.toDouble()) }
    val stop = remember { mutableStateOf(false) }

    var advanced by rememberSaveable { mutableStateOf(false) }
    var advancedSeen by remember { mutableStateOf(false) }
    val signals = remember { Signals() }
    LaunchedEffect(advanced) { camera.closeups = advanced }

    fun begin() {
        val geometry = screenGeometry(view, size)
        seen.clear()
        screen = geometry
        director = SessionDirector(geometry, ageMonths.toDouble(), seed = System.currentTimeMillis().toInt(), knowsName = voice != null)
        stage = Stage.WATCHING
    }

    // Setting up: look at what the camera sees a few times a second, and start by itself once
    // everything has been right for a moment, because the adult's hands are full. Not while
    // the advanced view is open: then someone is studying it.
    if (stage == Stage.SETUP) LaunchedEffect(advanced) {
        var goodSince = 0L
        while (true) {
            var newest: Sighting? = null
            while (true) {
                val s = seen.poll() ?: break
                newest = s
                signals.add(s.frame, null)
            }
            if (newest != null) {
                latest.value = newest
                checks = check(newest)
                val now = System.currentTimeMillis()
                if (checks.all { it.ok }) { if (goodSince == 0L) goodSince = now } else goodSince = 0L
                if (!advanced && goodSince != 0L && now - goodSince > READY_MS) { begin(); break }
            }
            if (camera.struggling && !smallPictures) smallPictures = true
            if (!camera.working) break
            delay(if (advanced) 33 else 90)
        }
    }

    // The scene and its clock are read only while drawing, so sixty frames a second redraw
    // one canvas and recompose nothing.
    val clock = remember { mutableLongStateOf(0L) }
    val time = remember { mutableLongStateOf(0L) }
    val showing = remember { mutableStateOf<Scene?>(null) }
    var cued by remember { mutableStateOf<Pair<Cued?, Cued?>>(null to null) }
    var part by remember { mutableStateOf(1 to 1) }
    var lost by remember { mutableStateOf(false) }
    val live = remember(screen) { screen?.let(::LiveGaze) }

    val running = director
    if (stage == Stage.WATCHING && running != null) LaunchedEffect(running) {
        var lastFace = System.nanoTime() / 1_000_000
        var sceneStart = -1L
        var told = 0L
        while (!running.finished && !stop.value) withFrameNanos { ns ->
            val now = ns / 1_000_000
            while (true) {
                val s = seen.poll() ?: break
                running.onFrame(s.frame)
                if (s.frame.face) lastFace = now
                latest.value = s
                live?.add(s.frame, running.model, LiveGaze.target(showing.value, s.frame.tMs - sceneStart))
                signals.add(s.frame, live?.at)
            }
            if (stop.value) running.stop(now)
            val scene = running.update(now)
            val t = running.timeInScene(now)
            sounds.follow(scene, now - t, t)
            // By its start as well: the same scene can come twice.
            if (showing.value !== scene || now - t != sceneStart) {
                sceneStart = now - t
                showing.value = scene
                part = running.part to running.parts
                cued = scene?.let { Cued(it, running.part) } to running.coming?.let { Cued(it, running.part + 1) }
            }
            if (now - told > 3_000) {
                told = now
                val f = signals.frames
                val lag = f.lastOrNull()?.let { now - it.tMs } ?: -1
                Log.i("PoshanGaze", "scene ${scene?.let { it::class.simpleName }} pictures ${if (f.size < 2) 0 else (f.size - 1) * 1000 / (f.last().tMs - f.first().tMs).coerceAtLeast(1)}/s took ${latest.value?.tookMs} ms late $lag ms eyes ${if (f.isEmpty()) 0 else f.count { it.usable } * 100 / f.size}% calibration ${running.model.calibration.level} ${running.model.calibration.errorX?.toInt()}")
            }
            // The advanced view matters only while something is being scored.
            if (advanced && scene?.scored == true) advancedSeen = true
            clock.longValue = t
            time.longValue = now
            val missing = now - lastFace > 3_500 && scene !is Scene.NameCall
            if (missing != lost) lost = missing
        }
        sounds.follow(null, 0, 0)
        if (stop.value) running.stop(System.nanoTime() / 1_000_000)
        when {
            // Nothing was scored yet, so there is nothing to keep, and nothing earlier to replace.
            stop.value && running.played.none { it.scene.scored } -> onStopped()
            stop.value || games.isEmpty() -> stage = Stage.SCORING
            else -> stage = Stage.HANDOVER
        }
    }

    if (stage == Stage.SCORING && running != null) LaunchedEffect(Unit) {
        val geometry = screen!!
        val (result, replay) = withContext(Dispatchers.Default) {
            val findings = Analysis.run(running.played, running.frames, running.model, geometry)
            val reading = Reading.of(findings, ageMonths.toDouble(), before)
            val path = Analysis.path(running.frames, running.model, geometry)
            // Without a calibration it is not known where the eyes were, only that they moved.
            val movement = Movement.track(running.played, running.frames, if (findings.quality.calibration.level == GazeModel.Level.NONE) emptyList() else path)
            findings.toResult(reading, Games(touches, Touch.following(flights, geometry)), advancedSeen, movement) to
                SessionReplay(running.played.toList(), path, running.frames.toList())
        }
        onComplete(result, replay)
    }

    BackHandler(enabled = stage != Stage.SETUP) {
        when (stage) {
            Stage.WATCHING -> stop.value = true
            Stage.HANDOVER, Stage.BUBBLES, Stage.BUTTERFLY -> stage = Stage.SCORING
            else -> Unit
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).onSizeChanged { size = it }) {
        // Stays bound underneath while watching; restarting the camera between the check and
        // the game would lose the exposure it had settled on. The finger games need none.
        if (stage == Stage.SETUP || stage == Stage.WATCHING) {
            Row(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().clip(MaterialTheme.shapes.extraLarge).background(Color.Black)) {
                    CameraFeed(camera, smallPictures)
                    if (stage == Stage.SETUP) {
                        if (advanced) MeshOnPicture(latest) else EyeMarks(latest)
                    }
                }
                if (stage == Stage.SETUP) {
                    if (camera.working) {
                        SetupPanel(checks, latest.value?.frame?.face == true, ageMonths, advanced, { advanced = it }, latest, signals, ::begin, Modifier.weight(1f))
                    } else Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Center) {
                        Text(stringResource(R.string.gaze_unsupported), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(16.dp))
                        PoshanPrimaryButton(stringResource(R.string.continue_label), onClick = onUnsupported)
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        when (stage) {
            Stage.WATCHING -> {
                WatchStage(cued.first, cued.second, figures, { clock.longValue }, Modifier.fillMaxSize())
                // On a sheet of its own, drawn when there is a new picture from the camera and not at
                // every frame of the film: the film and the tracking share one graphics chip.
                if (advanced) Canvas(Modifier.fillMaxSize()) { signals.changed.value; drawGaze(signals.gaze, time.longValue) }
                FilmCount(part.first, part.second, Modifier.align(Alignment.TopCenter))
                if (advanced) AdvancedPanel(
                    latest, signals,
                    { sceneLines(showing.value, clock.longValue) + gazeLines(live?.at, running?.model) + cameraLines(latest.value, signals).filter { it.name != "size" && it.name != "light" } },
                    Modifier.align(Alignment.TopCenter).padding(top = 30.dp).fillMaxWidth(0.62f).fillMaxHeight(0.4f),
                )
                Prompt(showing, clock, childName, lost)
                Hold(Icons.Filled.Close, stringResource(R.string.gaze_hold), Modifier.align(Alignment.TopEnd)) { stop.value = true }
                Hold(if (advanced) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, stringResource(R.string.gaze_advanced), Modifier.align(Alignment.TopStart)) { advanced = !advanced }
            }
            Stage.HANDOVER -> Handover(
                onStart = { stage = if (TouchGame.BUBBLES in games) Stage.BUBBLES else Stage.BUTTERFLY },
                onSkip = { stage = Stage.SCORING },
            )
            Stage.BUBBLES -> BubbleGame(sounds, screen!!) {
                touches = it
                stage = if (TouchGame.BUTTERFLY in games) Stage.BUTTERFLY else Stage.SCORING
            }
            Stage.BUTTERFLY -> ButterflyGame(sounds) {
                flights = it
                stage = Stage.SCORING
            }
            Stage.SCORING -> Column(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                LoadingIndicator(Modifier.size(72.dp))
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.gaze_scoring), style = MaterialTheme.typography.titleMedium)
            }
            Stage.SETUP -> Unit
        }
        if (stage == Stage.BUBBLES || stage == Stage.BUTTERFLY) {
            Hold(Icons.Filled.Close, stringResource(R.string.gaze_hold), Modifier.align(Alignment.TopEnd)) { stage = Stage.SCORING }
        }
    }
}

private const val READY_MS = 2_200L

private fun isShortOfMemory(context: Context) =
    (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).let { it.isLowRamDevice || it.memoryClass < 192 }

/** "left" or "right", in the language on screen. */
private fun side(name: String) = tr(name.lowercase())

/** What is on the screen, for the advanced view. */
private fun sceneLines(scene: Scene?, tMs: Long): List<Line> {
    val name = when (scene) {
        null -> "-"
        is Scene.Point, is Scene.Glide -> tr("learning this child's eyes")
        is Scene.Getter -> tr("waiting for the child to look")
        is Scene.Choice -> tr("children {0}, patterns {1}", side(scene.peopleOn.name), side(scene.peopleOn.other.name))
        is Scene.Talk -> tr("talking: {0}", scene.speakerAt(tMs)?.let { side(it.name) } ?: tr("nobody"))
        is Scene.Cue -> if (tMs < Scene.Cue.TURN_AT_MS) tr("looking at the child") else tr("looks to the {0}", side(scene.towards.name))
        is Scene.Shift -> if (tMs < Scene.Shift.APPEARS_AT_MS) tr("middle only") else tr("something new, {0}", side(scene.to.name))
        is Scene.NameCall -> tr("calling the name")
        is Scene.Dance -> tr("a rest")
    }
    return listOf(Line("showing", name))
}

// ---------------------------------------------------------------------------
// Setting up
// ---------------------------------------------------------------------------

internal class Check(val text: Int, val ok: Boolean)

/**
 * What to put right before starting. These are the conditions that spoiled camera-based
 * looking measures in infants most: uneven light on the face, movement, and distance
 * (Hagihara et al., Behavior Research Methods 2026).
 */
internal fun check(s: Sighting): List<Check> {
    val f = s.frame
    if (!f.face) return listOf(Check(R.string.gaze_no_face, false))
    val cm = f.eyes?.distance?.div(10)
    val head = f.head
    val light = s.light
    return listOf(
        Check(R.string.gaze_face, true),
        when {
            cm != null && cm > 55 -> Check(R.string.gaze_closer, false)
            cm != null && cm < 24 -> Check(R.string.gaze_back, false)
            else -> Check(R.string.gaze_distance, true)
        },
        when {
            light == null -> Check(R.string.gaze_light, true)
            light.face < 55 -> Check(R.string.gaze_dark, false)
            light.behind - light.face > 90 -> Check(R.string.gaze_backlit, false)
            light.face > 228 -> Check(R.string.gaze_bright, false)
            light.uneven > 0.45f -> Check(R.string.gaze_uneven, false)
            else -> Check(R.string.gaze_light, true)
        },
        if (head != null && abs(head.yawDeg) < 22 && abs(head.pitchDeg) < 25) Check(R.string.gaze_straight, true) else Check(R.string.gaze_turned, false),
        if (f.usable) Check(R.string.gaze_eyes, true) else Check(R.string.gaze_no_eyes, false),
    )
}

@Composable
internal fun SetupPanel(
    checks: List<Check>, faceSeen: Boolean, ageMonths: Float, advanced: Boolean, onAdvanced: (Boolean) -> Unit,
    latest: State<Sighting?>, signals: Signals, onStart: () -> Unit, modifier: Modifier,
) {
    val ready = checks.size > 1 && checks.all { it.ok }
    Column(modifier.fillMaxHeight()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (advanced) {
                AdvancedPanel(latest, signals, { cameraLines(latest.value, signals) }, Modifier.fillMaxWidth().height(168.dp))
                Spacer(Modifier.height(10.dp))
            } else {
                Text(stringResource(R.string.gaze_where), style = MaterialTheme.typography.bodyMedium)
                if (ageMonths >= 12f) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.gaze_helper), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(10.dp))
            }
            checks.forEach { c ->
                Row(Modifier.padding(vertical = 3.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    val tint = if (c.ok) riskColors.low else riskColors.monitor
                    Box(Modifier.size(26.dp).background(tint.copy(alpha = 0.18f), CircleShape), Alignment.Center) {
                        Icon(if (c.ok) Icons.Filled.Check else Icons.Filled.MoreHoriz, null, Modifier.size(17.dp), tint)
                    }
                    Text(stringResource(c.text), style = MaterialTheme.typography.titleSmall)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.gaze_advanced), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.gaze_advanced_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(advanced, onAdvanced)
            }
        }
        if (ready && !advanced) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LoadingIndicator(Modifier.size(40.dp))
                Text(stringResource(R.string.gaze_starting), style = MaterialTheme.typography.titleMedium)
            }
        } else {
            // Never a dead end: the checks advise, and the scoring judges what was really seen.
            PoshanTonalButton(stringResource(if (ready) R.string.gaze_start else R.string.gaze_start_anyway), enabled = faceSeen, onClick = onStart)
        }
    }
}

/** Rings on the irises being followed, so the adult can see that it is working. */
@Composable
private fun EyeMarks(sighting: State<Sighting?>) {
    val good = riskColors.low
    val weak = riskColors.monitor
    Canvas(Modifier.fillMaxSize()) {
        val s = sighting.value ?: return@Canvas
        // The same middle crop the preview uses, or the rings would sit beside the eyes.
        val at = cropOf(s.aspect)
        for (iris in s.irises) {
            val c = Offset(at.left + iris.x * at.width, at.top + iris.y * at.height)
            drawCircle(if (s.frame.usable) good else weak, iris.radius * at.height, c, style = Stroke(2.5.dp.toPx()))
            drawCircle(Color.White, 2.dp.toPx(), c)
        }
    }
}

/** @param small set on phones that cannot keep up with larger pictures */
@Composable
private fun CameraFeed(camera: GazeCamera, small: Boolean) {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val thread = remember { Executors.newSingleThreadExecutor() }
    val feed = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            // Closed on the thread that built it, after its last picture.
            thread.execute { camera.close() }
            thread.shutdown()
        }
    }
    LaunchedEffect(small) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                // The same shape as the pictures that are measured; in another shape the rings would sit beside the eyes.
                val preview = Preview.Builder().setResolutionSelector(
                    ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build(),
                ).build().also { it.surfaceProvider = feed.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                            .setResolutionStrategy(
                                ResolutionStrategy(if (small) Size(640, 480) else Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                            ).build(),
                    ).build().also { it.setAnalyzer(thread, camera) }
                provider.unbindAll()
                camera.use(provider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis).cameraInfo)
            }
        }, ContextCompat.getMainExecutor(context))
    }
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { feed })
}

/** Between watching and touching: the phone changes hands, and the adult shows how. */
@Composable
internal fun Handover(onStart: () -> Unit, onSkip: () -> Unit) {
    Row(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(28.dp),
        Arrangement.spacedBy(28.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(132.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Clover4Leaf.toShape()), Alignment.Center) {
            Icon(Icons.Filled.TouchApp, null, Modifier.size(64.dp), MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.gaze_touch_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.gaze_touch_body), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(4.dp))
            PoshanPrimaryButton(stringResource(R.string.gaze_start), onClick = onStart)
            PoshanTonalButton(stringResource(R.string.gaze_touch_skip), onClick = onSkip)
        }
    }
}

/**
 * The screen's true size, and where its camera is. The cut-out marks the spot on most phones,
 * wherever it is; on the rest the camera is in the middle of what is the top edge when upright.
 */
internal fun screenGeometry(view: View, size: IntSize): ScreenGeometry {
    val m = view.resources.displayMetrics
    // A few phones report a made-up physical density; the nominal one is then closer.
    fun perInch(reported: Float) = if (abs(reported / m.densityDpi - 1) > 0.35f) m.densityDpi.toFloat() else reported
    val x = perInch(m.xdpi) / 25.4
    val y = perInch(m.ydpi) / 25.4
    val display = view.display
    val cutout = when {
        // The display's own, because a window that keeps clear of the cut-out is told of none.
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> display?.cutout
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> view.rootWindowInsets?.displayCutout
        else -> null
    }
    val hole = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) cutout?.boundingRects?.firstOrNull() else null
    val w = size.width / x
    val h = size.height / y
    val (cameraX, cameraY) = if (hole != null) {
        val corner = IntArray(2).also(view::getLocationOnScreen)
        (hole.exactCenterX() - corner[0]) / x to (hole.exactCenterY() - corner[1]) / y
    } else when (display?.rotation) {
        // A tablet that is made to be used lying down has its camera along the top.
        Surface.ROTATION_0 -> w / 2 to 0.0
        Surface.ROTATION_180 -> w / 2 to h
        Surface.ROTATION_270 -> w to h / 2
        else -> 0.0 to h / 2
    }
    return ScreenGeometry(w, h, cameraX, cameraY)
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

/** Which film is on and how many there are: small, still, and at the very edge, so that a child's eyes have no reason to go there. */
@Composable
internal fun FilmCount(part: Int, parts: Int, modifier: Modifier) {
    val label = tr("Film {0} of {1}", part, parts)
    Row(
        modifier.padding(top = 5.dp).background(Color(0x33FFFFFF), CircleShape).padding(horizontal = 9.dp, vertical = 2.dp).clearAndSetSemantics { contentDescription = label },
        Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 84.dp, height = 3.dp)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(Color(0x33000000), cornerRadius = r)
            drawRoundRect(Color(0x99000000), size = androidx.compose.ui.geometry.Size(size.width * part / parts.coerceAtLeast(1), size.height), cornerRadius = r)
        }
        Text("$part / $parts", color = Color(0x99000000), style = MaterialTheme.typography.labelSmall)
    }
}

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
private fun Hold(icon: ImageVector, label: String, modifier: Modifier, onHeld: () -> Unit) {
    var held by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val act by rememberUpdatedState(onHeld)
    Row(modifier.padding(10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (held > 0f) Text(label, color = Color(0x99000000), style = MaterialTheme.typography.labelMedium)
        Box(
            Modifier.size(44.dp).semantics { onClick(label) { act(); true } }.pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val filling = scope.launch {
                        val from = System.nanoTime()
                        while (held < 1f) withFrameNanos { held = ((System.nanoTime() - from) / 0.9e9f).coerceAtMost(1f) }
                        act()
                    }
                    tryAwaitRelease()
                    filling.cancel()
                    held = 0f
                })
            },
            Alignment.Center,
        ) {
            if (held > 0f) CircularWavyProgressIndicator(progress = { held }, modifier = Modifier.fillMaxSize())
            Icon(icon, label, Modifier.size(20.dp), Color(0x55000000))
        }
    }
}
