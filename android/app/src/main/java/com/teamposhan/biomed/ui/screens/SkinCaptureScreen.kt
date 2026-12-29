package com.teamposhan.biomed.ui.screens

import android.content.Context
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.teamposhan.biomed.domain.skin.SkinMeasurement
import com.teamposhan.biomed.domain.skin.SkinPatchSampler
import com.teamposhan.biomed.domain.skin.SkinExposure
import com.teamposhan.biomed.domain.skin.SkinReadingLock
import com.teamposhan.biomed.domain.skin.SkinSegmenter
import com.teamposhan.biomed.domain.skin.SkinType
import com.teamposhan.biomed.domain.skin.StagePreviews
import com.teamposhan.biomed.domain.skin.patch
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanOutlinedButton
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.pageScroll
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Where the two sample patches sit on screen.
 *
 * Fixed rather than detected. A detector would drift frame to frame and the operator could
 * never tell which pixels produced the number; a fixed reticle the operator aims makes the
 * measurement repeatable and any failure obvious while it is happening.
 */
/** Always in the same place: the card on the left, the arm on the right. Boxes that change places cannot be aimed at. */
private val CARD_BOX = SkinPatchSampler.Reticle(0.12f, 0.34f, 0.46f, 0.62f)
private val ARM_BOX = SkinPatchSampler.Reticle(0.54f, 0.34f, 0.88f, 0.62f)

/**
 * Skin-tone capture for the vitamin D module.
 *
 * Measures how strongly this child's skin filters UV-B, which sets how long outdoors is
 * needed for the same amount of vitamin D. It does **not** measure vitamin D.
 *
 * The reading recomputes on every frame while the operator aims, so a bad capture is visible
 * before it is saved rather than after.
 */
@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun SkinCaptureScreen(
    onDone: (SkinMeasurement) -> Unit,
    onCancel: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = rememberAppHaptics()
    val executor = remember { Executors.newSingleThreadExecutor() }
    val context = LocalContext.current
    // Built once and reused: creating the interpreter costs far more than running it, and
    // rebuilding it per frame would stall the analysis thread.
    val segmenter = remember { SkinSegmenter(context) }
    var live by remember { mutableStateOf<SkinMeasurement?>(null) }
    var showWorking by remember { mutableStateOf(false) }
    var showStages by remember { mutableStateOf(false) }
    // Acquire-and-freeze, like camera focus. Whatever is on screen when a thumb lands is the
    // worst possible sample: the press itself shakes the phone.
    val lock = remember { SkinReadingLock() }
    var lockState by remember { mutableStateOf<SkinReadingLock.State>(
        SkinReadingLock.State.Waiting(tr("Starting camera"))
    ) }
    // Readings taken before exposure and white balance are frozen drift frame to frame, so
    // none of them may be saved.
    var locked by remember { mutableStateOf(false) }
    val exposure = remember { SkinExposure() }
    var light by remember { mutableStateOf(SkinExposure.Light.SETTLING) }

    DisposableEffect(Unit) {
        onDispose {
            segmenter.close()
            executor.shutdown()
        }
    }

    // The most useful haptic in the app.
    //
    // Aiming at the inner arm of a child who will not hold still means watching the arm, not
    // the screen. A rising pulse the moment the reading becomes usable says "now" without
    // the operator having to look up — and a softer one if it slips away again, so a lost
    // frame is felt rather than discovered after pressing the button.
    val acquired = lockState as? SkinReadingLock.State.Locked
    LaunchedEffect(acquired != null) {
        if (acquired != null) haptics.completion(1f)
    }

    // A single mark when exposure and white balance freeze, so the wait has a felt end.
    LaunchedEffect(locked) { if (locked) haptics.click() }

    Column(Modifier.fillMaxSize()) {
      Column(
          Modifier.weight(1f).pageScroll(),
      ) {
        Gap(8)
        // As large as fits with the message and the buttons, so that both boxes, what is wrong
        // and what to press are on the screen together.
        val room = (LocalConfiguration.current.screenHeightDp - 400).coerceAtLeast(270)
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = (room * 3 / 4).dp)
                .fillMaxWidth()
                // Locked to the analyser's 4:3 so preview and sampled pixels share one
                // coordinate space. Any other ratio crops the preview and the drawn reticle
                // stops matching the pixels actually read.
                .aspectRatio(3f / 4f),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        bindSkinCamera(
                            ctx = ctx,
                            lifecycleOwner = lifecycleOwner,
                            previewView = this,
                            executor = executor,
                            segmenter = segmenter,
                            onMeasurement = {
                                live = it
                                // Before the brightness is held a reading drifts with it, so none is taken.
                                if (exposure.held) lockState = lock.offer(it)
                            },
                            exposure = exposure,
                            onLight = { held, now -> locked = held; light = now },
                        )
                    }
                },
            )
            ReticleOverlay(live, acquired != null, light)
        }

        Gap(14)
        Text(
            tr("Lay the grey card flat beside the inner arm, in the shade: card in the left box, arm in the right one."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Gap(12)
        // The pipeline, live. Each swatch is what the next stage actually receives, so a bad
        // white balance or a patch that is not skin is visible as a colour rather than only
        // as a refusal message.
        live?.let { FilterStages(it) }

        // The full picture-by-picture version, offered only once a reading has locked.
        // Before that the images change every frame and mean nothing; after it, they are the
        // exact pixels the saved number was computed from.
        if (acquired != null) {
            Gap(10)
            PoshanCard(
                onClick = { haptics.click(); showStages = true },
                container = MaterialTheme.colorScheme.secondaryContainer,
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            tr("See the pictures behind this reading"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            tr("Each step, as an image"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
        Gap(12)
        // The working is a drawer rather than a section: it is long, it changes on every
        // frame, and someone aiming a camera at a child does not want it pushing the
        // shutter button off screen. It stays one tap away for anyone who wants it.
        PoshanCard(
            onClick = { haptics.click(); showWorking = true },
            container = MaterialTheme.colorScheme.secondaryContainer,
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Functions,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    tr("See the working"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Gap(10)
        InfoBanner(
            tr("This reads skin tone only. It cannot tell how much vitamin D the child has."),
        )

        Gap(16)
      }
        // Always in sight. Below the picture it was off the edge of a small phone, and a grey
        // button was all that could be seen of a card in the wrong place.
        Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) { LockCard(state = lockState, locked = locked || acquired != null, light = light) }
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Weighted for the same reason as the walkthrough: an unweighted button in a
            // Row fills the width and hides the one beside it.
            PoshanOutlinedButton(
                if (acquired != null) tr("Again") else tr("Cancel"),
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.click()
                    if (acquired != null) {
                        lock.reset()
                        lockState = SkinReadingLock.State.Waiting(tr("Ready"))
                    } else {
                        onCancel()
                    }
                },
            )
            Box(Modifier.weight(1.6f)) {
                if (acquired != null) {
                    PoshanPrimaryButton(
                        tr("Save this reading"),
                        onClick = { haptics.confirm(); onDone(acquired.measurement) },
                    )
                } else {
                    // Not merely disabled — there is nothing to save until the reading has
                    // settled, and the label says which of the two states the user is in.
                    PoshanPrimaryButton(
                        tr("Hold steady…"),
                        enabled = false,
                        onClick = {},
                    )
                }
            }
        }
    }

    if (showWorking) {
        LiveWorkingSheet(measurement = live, onDismiss = { showWorking = false })
    }

    if (showStages) {
        acquired?.let { StagePreviewSheet(it.measurement) { showStages = false } }
    }
}

/**
 * The calculation as a sequence of pictures.
 *
 * Built from the locked measurement only, and only when opened — five bitmaps per frame at
 * 30 fps would stall the analysis thread to show nobody anything.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StagePreviewSheet(measurement: SkinMeasurement, onDismiss: () -> Unit) {
    val stages = remember(measurement) { StagePreviews.build(measurement) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text(
                tr("Behind this reading"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Gap(4)
            Text(
                tr("These are the actual pixels the number was worked out from, at each step."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Gap(18)

            if (stages.isEmpty()) {
                Text(
                    tr("The patch was too small to show."),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            stages.forEach { stage ->
                Text(
                    tr(stage.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Gap(8)
                Image(
                    bitmap = stage.image.asImageBitmap(),
                    contentDescription = tr(stage.title),
                    contentScale = ContentScale.FillWidth,
                    // Nearest-neighbour: the patch is a subsampled grid a couple of hundred
                    // pixels across, and smoothing it would blend exactly the per-pixel
                    // decisions this view exists to expose.
                    filterQuality = FilterQuality.None,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(14.dp)),
                )
                Gap(8)
                Text(
                    tr(stage.caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Gap(22)
            }
            Gap(20)
        }
    }
}

/**
 * The full calculation, live, while the camera is still running.
 *
 * Recomputed from the same measurement the reticle colours come from, so what the sheet
 * shows and what the app would save cannot disagree.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveWorkingSheet(measurement: SkinMeasurement?, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            val ita = measurement?.reading?.itaDegrees
            if (measurement == null || ita == null || ita.isNaN()) {
                Text(
                    tr("Aim the camera first"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Gap(8)
                Text(
                    tr("Once both boxes have something in them, every step of the calculation appears here with the actual numbers."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SkinCalculationSection(ita = ita, measurement = measurement)
            }
            Gap(32)
        }
    }
}

/**
 * Binds preview and analysis, and pins the camera's own processing.
 *
 * Auto white balance is the problem this has to solve. Left on, the camera silently
 * re-neutralises every frame, so the grey-card correction lands on top of a correction the
 * phone already made and the reading drifts as the operator pans. Locking AWB and AE turns
 * the frame into a measurement rather than a pleasing picture.
 */
@OptIn(ExperimentalCamera2Interop::class)
private fun bindSkinCamera(
    ctx: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    executor: java.util.concurrent.Executor,
    segmenter: SkinSegmenter,
    exposure: SkinExposure,
    onMeasurement: (SkinMeasurement) -> Unit,
    onLight: (held: Boolean, SkinExposure.Light) -> Unit,
) {
    val main = androidx.core.content.ContextCompat.getMainExecutor(ctx)
    val providerFuture = ProcessCameraProvider.getInstance(ctx)
    providerFuture.addListener({
        val provider = providerFuture.get()

        // One resolution selector for BOTH use cases. Preview and analysis must share an
        // aspect ratio: the reticle is drawn over the preview but read from the analysis
        // buffer, so if the preview were 16:9 and the analysis 4:3 the operator would be
        // aiming at a differently-cropped picture than the one being measured.
        val resolution = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(
                ResolutionStrategy(
                    android.util.Size(640, 480),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                )
            )
            .build()

        val preview = Preview.Builder()
            .setResolutionSelector(resolution)
            .build()
            .also { it.setSurfaceProvider(previewView.surfaceProvider) }

        val analysisBuilder = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setResolutionSelector(resolution)

        // Scene effects and HDR tone curves rewrite luminance, which is the numerator of
        // ITA, so they are switched off from the first frame. Wrapped because these keys
        // are optional in the Camera2 spec and a device that rejects one must still give a
        // working preview.
        runCatching {
            Camera2Interop.Extender(analysisBuilder).setCaptureRequestOption(
                android.hardware.camera2.CaptureRequest.CONTROL_EFFECT_MODE,
                android.hardware.camera2.CameraMetadata.CONTROL_EFFECT_MODE_OFF,
            )
        }

        // Set once the camera is bound; until then nothing can be changed.
        val control = java.util.concurrent.atomic.AtomicReference<Brightness?>(null)

        val analysis = analysisBuilder.build().also { ia ->
            ia.setAnalyzer(executor) { image ->
                try {
                    // Rotate once, here. Everything downstream — the drawn reticle, the
                    // sampled pixels and the segmentation mask — then lives in the single
                    // coordinate space the operator is actually looking at.
                    val upright = image.toUprightBitmap()
                    val mask = segmenter.skinMask(upright)
                    // No mask for the card: a skin model would reject every pixel of it.
                    val cardBox = SkinPatchSampler.patch(upright, CARD_BOX, null)
                    val arm = SkinPatchSampler.patch(upright, ARM_BOX, mask)
                    val m = SkinMeasurement.from(arm, cardBox.pixels)
                    control.get()?.let { c ->
                        val card = m.cardPatch?.takeIf { m.usedCard }?.let { (it.r + it.g + it.b) / 3 }
                        c.obey(exposure.next(card, m.skinPatch.usable, SkinExposure.glare(cardBox.pixels, arm.pixels), c.canDarker, c.canBrighter))
                        onLight(exposure.held, exposure.light)
                    }
                    onMeasurement(m)
                } catch (t: Throwable) {
                    // One bad frame must not end the session; the next one is 33 ms away.
                } finally {
                    image.close()
                }
            }
        }

        runCatching {
            provider.unbindAll()
            val camera = provider.bindToLifecycle(
                lifecycleOwner,
                // Rear camera: front sensors on budget phones apply far heavier smoothing,
                // and the operator needs to see the child's arm anyway.
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis,
            )

            control.set(Brightness(camera))
        }
    }, main)
}

/**
 * The camera's brightness: measured on the middle of the picture, where the boxes are, moved in
 * half stops, and frozen together with the white balance once [SkinExposure] is content.
 */
@OptIn(ExperimentalCamera2Interop::class)
private class Brightness(private val camera: androidx.camera.core.Camera) {
    private val state = camera.cameraInfo.exposureState
    private val range = state.exposureCompensationRange
    private val step = if (state.isExposureCompensationSupported) maxOf(1, (0.5 / state.exposureCompensationStep.toDouble()).let { Math.round(it).toInt() }) else 0
    private var index = 0
    val canDarker get() = step > 0 && index - step >= range.lower
    val canBrighter get() = step > 0 && index + step <= range.upper

    init {
        // Only the brightness: focused once and for all here, the arm would be blurred when it comes.
        runCatching {
            val middle = androidx.camera.core.SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(0.5f, 0.5f, 0.5f)
            camera.cameraControl.startFocusAndMetering(androidx.camera.core.FocusMeteringAction.Builder(middle, androidx.camera.core.FocusMeteringAction.FLAG_AE).disableAutoCancel().build())
        }
    }

    fun obey(order: SkinExposure.Order) {
        when (order) {
            SkinExposure.Order.WAIT -> Unit
            SkinExposure.Order.DARKER -> move(-step)
            SkinExposure.Order.BRIGHTER -> move(step)
            SkinExposure.Order.HOLD -> hold(true)
            SkinExposure.Order.RELEASE -> hold(false)
        }
    }

    private fun move(by: Int) { index += by; runCatching { camera.cameraControl.setExposureCompensationIndex(index) } }

    // White balance too: re-neutralised by the phone, the correction by the card would come on top.
    private fun hold(on: Boolean) {
        runCatching {
            androidx.camera.camera2.interop.Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(
                androidx.camera.camera2.interop.CaptureRequestOptions.Builder()
                    .setCaptureRequestOption(android.hardware.camera2.CaptureRequest.CONTROL_AE_LOCK, on)
                    .setCaptureRequestOption(android.hardware.camera2.CaptureRequest.CONTROL_AWB_LOCK, on)
                    .build(),
            )
        }
    }
}

@Composable
private fun ReticleOverlay(measurement: SkinMeasurement?, isLocked: Boolean, light: SkinExposure.Light) {
    val good = isLocked
    val skinOk = measurement?.skinPatch?.usable == true
    val cardOk = measurement?.usedCard == true

    Canvas(Modifier.fillMaxSize()) {
        fun box(r: SkinPatchSampler.Reticle, ok: Boolean) {
            drawRect(
                color = if (ok) Color(0xFF4CAF50) else Color.White,
                topLeft = Offset(r.left * size.width, r.top * size.height),
                size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height),
                style = Stroke(width = if (ok) 6f else 4f),
            )
        }
        drawRect(Color.Black.copy(alpha = if (good) 0.08f else 0.22f))
        box(CARD_BOX, cardOk)
        box(ARM_BOX, skinOk)
    }
    // Each box says what belongs in it.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        for ((box, isCard) in listOf(CARD_BOX to true, ARM_BOX to false)) Text(
            if (isCard) tr("Grey card") else tr("Inner arm"),
            Modifier.offset(x = maxWidth * box.left, y = maxHeight * box.top - 34.dp).width(maxWidth * (box.right - box.left))
                .background(if (if (isCard) cardOk else skinOk) Color(0xFF2E7D32) else Color(0xB3000000), CircleShape).padding(vertical = 4.dp),
            color = Color.White, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
        )
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Bottom) {
        Text(
            when {
                isLocked -> tr("Locked")
                light == SkinExposure.Light.TOO_BRIGHT -> tr("Too bright here. Go into the shade.")
                light == SkinExposure.Light.TOO_DARK -> tr("Too dark here. Go closer to a window or a door.")
                cardOk -> tr("Grey card found")
                else -> tr("Grey card in the left box, inner arm in the right box.")
            },
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
        )
    }
}

/**
 * Acquisition state: waiting, filling, or locked.
 *
 * Shows the reading only once it is locked. A number that flickers while the operator aims
 * invites them to press at the moment it happens to look right, which is exactly the sampling
 * behaviour the lock exists to prevent.
 */
@Composable
private fun LockCard(state: SkinReadingLock.State, locked: Boolean, light: SkinExposure.Light) {
    PoshanCard(contentPadding = PaddingValues(16.dp)) {
        if (!locked) {
            Text(
                when (light) {
                    SkinExposure.Light.TOO_BRIGHT -> tr("Too bright here. Go into the shade.")
                    SkinExposure.Light.TOO_DARK -> tr("Too dark here. Go closer to a window or a door.")
                    else -> tr("Setting up the camera…")
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Gap(4)
            Text(
                tr("Put the arm and the grey card in the boxes. The brightness is set by the card."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@PoshanCard
        }

        when (state) {
            is SkinReadingLock.State.Waiting -> {
                Text(
                    tr(state.reason),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
                Gap(4)
                Text(
                    tr("The reading will lock on its own once the picture is good."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is SkinReadingLock.State.Acquiring -> {
                Text(
                    tr("Hold steady…"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Gap(8)
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Gap(6)
                Text(
                    tr("{0} of {1} steady frames", state.framesHeld, SkinReadingLock.REQUIRED_FRAMES),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is SkinReadingLock.State.Locked -> {
                val type = SkinType.fromIta(state.itaDegrees)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${state.itaDegrees.roundToInt()}°",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            type?.let { tr("Locked · Skin type {0}", it.roman) } ?: tr("Locked"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        // The spread is this reading's own repeatability. Publishing it is
                        // what separates a settled measurement from a lucky frame.
                        Text(
                            tr("steady to {0} degrees", "%.1f".format(state.spreadDeg)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                type?.let {
                    val margin = SkinType.marginToEdge(state.itaDegrees)
                    if (margin < SkinType.BORDERLINE_MARGIN) {
                        Gap(8)
                        Text(
                            tr("Close to the line between two skin types. Take it again in better light if it matters."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The pipeline stages, live, as colour swatches.
 *
 * Each swatch is literally what the next stage receives. A bad white balance shows up as a
 * visibly tinted "corrected" swatch, and a reticle full of cloth shows up as a kept-pixel
 * count near zero — both visible before anything is saved, and both far more legible than a
 * refusal message.
 */
@Composable
private fun FilterStages(m: SkinMeasurement) {
    PoshanCard(contentPadding = PaddingValues(14.dp)) {
        Text(
            tr("What the app is seeing"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Gap(10)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Swatch(tr("As seen"), m.rawPatch.r, m.rawPatch.g, m.rawPatch.b, Modifier.weight(1f))
            m.cardPatch?.let {
                Swatch(tr("Grey card"), it.r, it.g, it.b, Modifier.weight(1f))
            }
            Swatch(
                tr("Corrected"),
                m.balancedR, m.balancedG, m.balancedB,
                Modifier.weight(1f),
            )
        }
        Gap(10)
        Text(
            tr("Kept {0} of {1} pixels · dropped {2} shiny, {3} not skin", m.skinPatch.keptPixels, m.skinPatch.totalPixels, m.skinPatch.rejectedSpecular, m.skinPatch.rejectedNonSkin),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            if (m.skinPatch.usedModel) {
                tr("Skin found by the on-device model")
            } else {
                tr("Skin found by colour rule (model unavailable)")
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun Swatch(label: String, r: Int, g: Int, b: Int, modifier: Modifier = Modifier) {
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(r, g, b)),
        )
        Gap(4)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The analysis frame as a bitmap turned the way the operator is holding the phone.
 *
 * CameraX hands back the sensor buffer untouched and reports how far it must be turned to
 * look upright. Doing that turn here, once, is what lets every later stage work in plain
 * display coordinates.
 */
private fun androidx.camera.core.ImageProxy.toUprightBitmap(): android.graphics.Bitmap {
    val source = toBitmap()
    val degrees = imageInfo.rotationDegrees
    if (degrees == 0) return source
    val matrix = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
    return android.graphics.Bitmap.createBitmap(
        source, 0, 0, source.width, source.height, matrix, true,
    )
}
