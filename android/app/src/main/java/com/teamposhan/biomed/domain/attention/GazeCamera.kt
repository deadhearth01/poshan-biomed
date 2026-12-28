package com.teamposhan.biomed.domain.attention

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import com.teamposhan.biomed.gaze.EyeFeatures
import com.teamposhan.biomed.gaze.EyeGeometry
import com.teamposhan.biomed.gaze.EyePosition
import com.teamposhan.biomed.gaze.GazeFrame
import com.teamposhan.biomed.gaze.HeadAngles
import com.teamposhan.biomed.gaze.IrisEdge
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** An iris in the picture, for showing the adult what is being followed. Shares of the picture. */
class IrisMark(val x: Float, val y: Float, val radius: Float)

/** One analysed camera picture: what is scored, and what only helps with setting up. */
class Sighting(
    val frame: GazeFrame,
    val irises: List<IrisMark> = emptyList(),
    /** Brightness of the face and of what is behind it, 0–255. */
    val faceLight: Float? = null,
    val backLight: Float? = null,
    /** Width of the picture over its height. */
    val aspect: Float = 4f / 3f,
)

/**
 * Turns camera pictures into eye measurements, entirely on the phone. No picture is kept.
 *
 * Works through one picture at a time and waits for the answer, on the camera's own thread.
 * The face model used to answer later on another thread, by which time the next picture had
 * overwritten this one; looking for the iris edge would have meant measuring one moment's
 * eyes in another moment's picture.
 */
class GazeCamera(
    private val context: Context,
    ageMonths: Float,
    private val onSighting: (Sighting) -> Unit,
) : ImageAnalysis.Analyzer {

    private val ipd = EyeGeometry.forAge(ageMonths.toDouble()).ipd
    private var landmarker: FaceLandmarker? = null
    private var tried = false
    private var lastSent = Long.MIN_VALUE
    private var clockGap: Long? = null
    private var raw: Bitmap? = null
    private var upright: Bitmap? = null
    private var pixels = IntArray(0)

    /** Focal length as a share of the picture's longer side. Replaced once the camera is known. */
    @Volatile private var focalShare = 0.74

    /** False once it is certain that this phone cannot run the face model. */
    @Volatile var working = true
        private set

    @OptIn(ExperimentalCamera2Interop::class)
    fun use(camera: CameraInfo) {
        runCatching {
            val info = Camera2CameraInfo.from(camera)
            val focal = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
            val sensor = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            if (focal != null && sensor != null) {
                // Some phones report nonsense here; a selfie camera's is always in this range.
                (focal / max(sensor.width, sensor.height)).toDouble().takeIf { it in 0.5..1.2 }?.let { focalShare = it }
            }
        }
    }

    private fun build(gpu: Boolean) = FaceLandmarker.createFromOptions(
        context,
        FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").setDelegate(if (gpu) Delegate.GPU else Delegate.CPU).build())
            .setRunningMode(RunningMode.VIDEO)
            .setNumFaces(MAX_FACES)
            .setMinFaceDetectionConfidence(0.4f)
            .setMinFacePresenceConfidence(0.4f)
            .setMinTrackingConfidence(0.4f)
            .setOutputFaceBlendshapes(true)
            .setOutputFacialTransformationMatrixes(true)
            .build(),
    )

    override fun analyze(image: ImageProxy) {
        try {
            if (!tried) {
                tried = true
                // Built here because the graphics chip only serves the thread that asked for it.
                val es31 = runCatching {
                    (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x00030001
                }.getOrDefault(false)
                landmarker = runCatching { build(es31) }.recoverCatching { build(false) }.getOrNull()
                working = landmarker != null
            }
            val model = landmarker ?: return
            val at = sessionTime(image.imageInfo.timestamp)
            val stamp = max(at, lastSent + 1).also { lastSent = it }
            val picture = straighten(copy(image) ?: return, image.imageInfo.rotationDegrees)
            onSighting(read(model.detectForVideo(BitmapImageBuilder(picture).build(), stamp), picture, at))
        } catch (_: Throwable) {
            // One unreadable picture is not worth stopping a session for.
        } finally {
            image.close()
        }
    }

    /**
     * The moment of exposure on the clock the animations run by. Phones stamp pictures with one
     * of two clocks, which differ by however long the phone has been asleep.
     */
    private fun sessionTime(stampNs: Long): Long {
        val gap = clockGap ?: run {
            val running = System.nanoTime()
            val sinceBoot = SystemClock.elapsedRealtimeNanos()
            (if (abs(running - stampNs) <= abs(sinceBoot - stampNs)) 0L else running - sinceBoot).also { clockGap = it }
        }
        return (stampNs + gap) / 1_000_000
    }

    private fun copy(image: ImageProxy): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        if (plane.pixelStride != 4 || plane.rowStride != image.width * 4) return image.toBitmap()
        val target = raw?.takeIf { it.width == image.width && it.height == image.height }
            ?: Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888).also { raw = it }
        plane.buffer.rewind()
        target.copyPixelsFromBuffer(plane.buffer)
        return target
    }

    /** Upright, and mirrored like a mirror, so right in the picture is right on the screen. */
    private fun straighten(source: Bitmap, degrees: Int): Bitmap {
        val sideways = degrees % 180 != 0
        val w = if (sideways) source.height else source.width
        val h = if (sideways) source.width else source.height
        val target = upright?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { upright = it }
        val move = Matrix().apply {
            postTranslate(-source.width / 2f, -source.height / 2f)
            postRotate(degrees.toFloat())
            postScale(-1f, 1f)
            postTranslate(w / 2f, h / 2f)
        }
        Canvas(target).drawBitmap(source, move, null)
        return target
    }

    private fun read(result: FaceLandmarkerResult, picture: Bitmap, at: Long): Sighting {
        val w = picture.width
        val h = picture.height
        val aspect = w.toFloat() / h
        val index = childsFace(result, at) ?: return Sighting(GazeFrame(at, face = false), aspect = aspect)
        val marks = result.faceLandmarks()[index]
        val x = FloatArray(478) { marks[it].x() * w }
        val y = FloatArray(478) { marks[it].y() * h }
        val head = result.facialTransformationMatrixes().orElse(null)?.getOrNull(index)?.let(HeadAngles::fromMediaPipe)
        val blink = result.faceBlendshapes().orElse(null)?.getOrNull(index)
            ?.filter { it.categoryName() == "eyeBlinkLeft" || it.categoryName() == "eyeBlinkRight" }?.maxOfOrNull { it.score() } ?: 0f
        val open = blink < 0.5f

        val radii = EyeFeatures.eyes.map { (_, _, iris) -> (1..4).map { hypot(x[iris + it] - x[iris], y[iris + it] - y[iris]) }.average() }
        val eyes = head?.let { EyePosition.from(x, y, w, h, it, ipd, focalShare * max(w, h)) }
        // Turned further than this the far eye is mostly hidden.
        val measurable = open && head != null && abs(head.yawDeg) < 32 && abs(head.pitchDeg) < 30
        val features = if (measurable) {
            val shifts = DoubleArray(2) { e -> edgeShift(picture, x[EyeFeatures.eyes[e].third].toDouble(), y[EyeFeatures.eyes[e].third].toDouble(), radii[e]) }
            EyeFeatures.from(x, y, head!!, shifts)?.toArray()
        } else {
            null
        }
        return Sighting(
            frame = GazeFrame(at, face = true, features = features, eyes = eyes, head = head, eyesOpen = open),
            irises = EyeFeatures.eyes.mapIndexed { e, (_, _, iris) -> IrisMark(x[iris] / w, y[iris] / h, (radii[e] / h).toFloat()) },
            faceLight = light(picture, x[LEFT_CHEEK], y[BROW], x[RIGHT_CHEEK], y[CHIN]),
            backLight = light(picture, 0f, 0f, w - 1f, h * 0.18f),
            aspect = aspect,
        )
    }

    /**
     * Which face is the child's. On a lap there are often two, and the child's is the lower
     * one. After that it is followed by place: when a child turns round to their name the
     * adult's face may be the only one left, and scoring that would read as "did not turn".
     */
    private fun childsFace(result: FaceLandmarkerResult, at: Long): Int? {
        class Face(val index: Int, val x: Float, val y: Float, val size: Float)
        val faces = result.faceLandmarks().mapIndexedNotNull { i, m ->
            if (m.size < 478) null else Face(i, m[NOSE].x(), m[NOSE].y(), hypot(m[RIGHT_CHEEK].x() - m[LEFT_CHEEK].x(), m[CHIN].y() - m[BROW].y()))
        }
        val known = child?.takeIf { at - it.at < FORGET_MS }
        val face = if (known == null) faces.maxByOrNull { it.y } else {
            faces.minByOrNull { hypot(it.x - known.x, it.y - known.y) }?.takeIf { hypot(it.x - known.x, it.y - known.y) < known.size * 0.7f }
        } ?: return null
        child = Seen(face.x, face.y, face.size, at)
        return face.index
    }

    private class Seen(val x: Float, val y: Float, val size: Float, val at: Long)
    private var child: Seen? = null

    private fun edgeShift(picture: Bitmap, cx: Double, cy: Double, radius: Double): Double {
        val reach = (radius * 1.8).toInt() + 3
        val x0 = (cx.toInt() - reach).coerceAtLeast(0)
        val y0 = (cy.toInt() - reach).coerceAtLeast(0)
        val w = (2 * reach + 1).coerceAtMost(picture.width - x0)
        val h = (2 * reach + 1).coerceAtMost(picture.height - y0)
        if (w < 8 || h < 8) return 0.0
        if (pixels.size < w * h) pixels = IntArray(w * h)
        picture.getPixels(pixels, 0, w, x0, y0, w, h)
        return IrisEdge.shift({ px, py -> pixels[py * w + px].let { ((it shr 16 and 255) * 6 + (it shr 8 and 255) * 4) / 10 } }, w, h, cx - x0, cy - y0, radius)
    }

    private fun light(picture: Bitmap, x0: Float, y0: Float, x1: Float, y1: Float): Float {
        var sum = 0
        for (i in 1..6) for (j in 1..6) {
            val c = picture.getPixel(
                (x0 + (x1 - x0) * i / 7).toInt().coerceIn(0, picture.width - 1), (y0 + (y1 - y0) * j / 7).toInt().coerceIn(0, picture.height - 1),
            )
            sum += ((c shr 16 and 255) * 3 + (c shr 8 and 255) * 6 + (c and 255)) / 10
        }
        return sum / 36f
    }

    fun close() {
        runCatching { landmarker?.close() }
        landmarker = null
        raw = null
        upright = null
    }

    private companion object {
        const val MAX_FACES = 2
        const val FORGET_MS = 5_000L
        const val NOSE = 1
        const val BROW = 10
        const val CHIN = 152
        const val LEFT_CHEEK = 234
        const val RIGHT_CHEEK = 454
    }
}
