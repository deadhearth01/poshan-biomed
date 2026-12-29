package com.teamposhan.biomed.domain.attention

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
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
import com.teamposhan.biomed.gaze.Expression
import com.teamposhan.biomed.gaze.FaceShape
import com.teamposhan.biomed.gaze.GazeFrame
import com.teamposhan.biomed.gaze.HeadAngles
import com.teamposhan.biomed.gaze.HeadPlace
import com.teamposhan.biomed.gaze.IrisEdge
import com.teamposhan.biomed.gaze.Lips
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** An iris in the picture, for showing the adult what is being followed. Shares of the picture's size. */
class IrisMark(val x: Float, val y: Float, val radius: Float)

/** Light on the face, 0 to 255, for advice on where to sit. */
class Light(val face: Float, val behind: Float, /** How much one cheek differs from the other, 0 to 1. */ val uneven: Float)

/** What the advanced view shows on top of the measurements. Made only while it is open. */
class Closeup(
    /** The face mesh, x and y in turn, as shares of the picture. */
    val mesh: FloatArray,
    /** Each eye enlarged, in the order they appear on the screen, with where the iris was found in it. */
    val eyes: List<Eye>,
) {
    /** [iris] is x, y and radius as shares of the enlargement's width. */
    class Eye(val picture: Bitmap, val iris: FloatArray)
}

/** One analysed camera picture: what is scored, and what only helps with setting up and checking. */
class Sighting(
    val frame: GazeFrame,
    val irises: List<IrisMark> = emptyList(),
    val light: Light? = null,
    /** Width of the picture over its height. */
    val aspect: Float = 4f / 3f,
    val closeup: Closeup? = null,
    val tookMs: Int = 0,
    val pixels: String = "",
)

/**
 * Turns camera pictures into eye and face measurements, entirely on the phone. No picture is kept.
 *
 * Works through one picture at a time and waits for the answer, on the camera's own thread.
 * The face model used to answer later on another thread, by which time the next picture had
 * overwritten this one; looking for the iris edge would have meant measuring one moment's
 * eyes in another moment's picture.
 *
 * The face model works on a small copy, because it shrinks whatever it is given anyway. The
 * edge of the iris is then found in the full picture, where every extra pixel counts: with
 * the iris 20 pixels wide instead of 10 the error falls by a tenth (tools/gaze-validation).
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
    private val shape = FaceShape()

    private var full: Bitmap? = null
    private var small: Bitmap? = null
    private var luma = IntArray(0)
    private val took = ArrayDeque<Int>()

    /** Focal length as a share of the picture's longer side. Replaced once the camera is known. */
    @Volatile private var focalShare = 0.74

    /** False once it is certain that this phone cannot run the face model. */
    @Volatile var working = true
        private set

    /** Set while the advanced view is open. */
    @Volatile var closeups = false

    /** True once it is clear that this phone cannot keep up with pictures of this size. */
    @Volatile var struggling = false

    @OptIn(ExperimentalCamera2Interop::class)
    fun use(camera: CameraInfo) {
        took.clear()
        struggling = false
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
        val began = System.nanoTime()
        try {
            if (!tried) {
                tried = true
                // Built here because the graphics chip only serves the thread that asked for it.
                val es31 = runCatching {
                    (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x00030001
                }.getOrDefault(false)
                landmarker = runCatching { build(es31) }.recoverCatching { build(false) }.getOrNull()
                working = landmarker != null
                return
            }
            val model = landmarker ?: return
            val at = sessionTime(image.imageInfo.timestamp)
            val stamp = max(at, lastSent + 1).also { lastSent = it }
            val picture = copy(image) ?: return
            val upright = UprightPicture(picture, image.imageInfo.rotationDegrees)
            val copy = upright.shrunk(SMALL, small).also { small = it }
            val result = model.detectForVideo(BitmapImageBuilder(copy).build(), stamp)
            onSighting(read(result, upright, at, began))
        } catch (_: Throwable) {
            // One unreadable picture is not worth stopping a session for.
        } finally {
            image.close()
        }
    }

    private fun timing(began: Long): Int {
        val ms = ((System.nanoTime() - began) / 1_000_000).toInt()
        took += ms
        if (took.size > 30) took.removeFirst()
        // Slower than fifteen pictures a second, blinks and quick looks start to be missed.
        if (took.size == 30 && took.sorted()[15] > 66) struggling = true
        return ms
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
        val target = full?.takeIf { it.width == image.width && it.height == image.height }
            ?: Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888).also { full = it }
        plane.buffer.rewind()
        target.copyPixelsFromBuffer(plane.buffer)
        return target
    }

    private fun read(result: FaceLandmarkerResult, picture: UprightPicture, at: Long, began: Long): Sighting {
        val w = picture.width
        val h = picture.height
        val aspect = w.toFloat() / h
        val size = "$w x $h"
        val index = childsFace(result, at)
            ?: return Sighting(GazeFrame(at, face = false), aspect = aspect, tookMs = timing(began), pixels = size)
        val marks = result.faceLandmarks()[index]
        val x = FloatArray(478) { marks[it].x() * w }
        val y = FloatArray(478) { marks[it].y() * h }
        val z = FloatArray(478) { marks[it].z() * w }
        val matrix = result.facialTransformationMatrixes().orElse(null)?.getOrNull(index)
        val head = matrix?.let(HeadAngles::fromMediaPipe)
        val face = result.faceBlendshapes().orElse(null)?.getOrNull(index)?.associate { it.categoryName() to it.score() }.orEmpty()
        fun both(name: String) = max(face["${name}Left"] ?: 0f, face["${name}Right"] ?: 0f)
        val open = both("eyeBlink") < 0.5f

        val radii = EyeFeatures.eyes.map { (_, _, iris) -> (1..4).map { hypot(x[iris + it] - x[iris], y[iris + it] - y[iris]) }.average() }
        val eyes = head?.let { EyePosition.from(x, y, w, h, it, ipd, focalShare * max(w, h)) }
        // Turned further than this the far eye is mostly hidden.
        val measurable = open && head != null && abs(head.yawDeg) < 32 && abs(head.pitchDeg) < 30
        val shifts = DoubleArray(2)
        val features = if (measurable) {
            shape.learn(x, y, z, matrix)
            for (e in 0..1) shifts[e] = edgeShift(picture, x[EyeFeatures.eyes[e].third].toDouble(), y[EyeFeatures.eyes[e].third].toDouble(), radii[e])
            EyeFeatures.from(x, y, head, shifts, shape.corners(x, y))?.toArray()
        } else {
            null
        }
        val gap = hypot(x[468] - x[473], y[468] - y[473])
        // The enlarged eyes are for looking at: every third picture is enough, and saves the phone a lot.
        val closeup = if (closeups && ++turn % 3 != 0) lastCloseup?.let { Closeup(FloatArray(956) { i -> if (i % 2 == 0) x[i / 2] / w else y[i / 2] / h }, it.eyes) } else if (closeups) {
            Closeup(
                FloatArray(956) { if (it % 2 == 0) x[it / 2] / w else y[it / 2] / h },
                EyeFeatures.eyes.mapIndexed { e, (left, right, iris) ->
                    val half = hypot(x[right] - x[left], y[right] - y[left]) * 0.8f
                    val cx = (x[left] + x[right]) / 2
                    val cy = (y[left] + y[right]) / 2
                    Closeup.Eye(
                        picture.enlarged(cx, cy, half, EYE_W, EYE_H),
                        floatArrayOf(
                            (x[iris] + shifts[e].toFloat() - cx + half) / (2 * half),
                            (y[iris] - cy + half * EYE_H / EYE_W) / (2 * half),
                            radii[e].toFloat() / (2 * half),
                        ),
                    )
                },
            )
        } else {
            null
        }
        return Sighting(
            frame = GazeFrame(
                at, face = true, features = features, eyes = eyes, head = head, eyesOpen = open,
                expression = Expression(both("mouthSmile"), max(face["browInnerUp"] ?: 0f, both("browOuterUp")), face["jawOpen"] ?: 0f),
                place = HeadPlace(x[NOSE], y[NOSE], gap),
                lips = if (gap > 0) Lips(hypot(x[UPPER_LIP] - x[LOWER_LIP], y[UPPER_LIP] - y[LOWER_LIP]) / gap, hypot(x[LIP_LEFT] - x[LIP_RIGHT], y[LIP_LEFT] - y[LIP_RIGHT]) / gap) else null,
            ),
            irises = EyeFeatures.eyes.mapIndexed { e, (_, _, iris) -> IrisMark((x[iris] + shifts[e].toFloat()) / w, y[iris] / h, (radii[e] / h).toFloat()) },
            light = light(x, y, w, h),
            aspect = aspect,
            closeup = closeup.also { lastCloseup = it },
            tookMs = timing(began),
            pixels = size,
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
        // Chosen afresh, it may be somebody else, whose face has another shape.
        if (known == null) shape.forget()
        child = Seen(face.x, face.y, face.size, at)
        return face.index
    }

    private class Seen(val x: Float, val y: Float, val size: Float, val at: Long)
    private var child: Seen? = null
    private var turn = 0
    private var lastCloseup: Closeup? = null

    private fun edgeShift(picture: UprightPicture, cx: Double, cy: Double, radius: Double): Double {
        val reach = (radius * 1.8).toInt() + 3
        val x0 = (cx.toInt() - reach).coerceAtLeast(0)
        val y0 = (cy.toInt() - reach).coerceAtLeast(0)
        val w = (2 * reach + 1).coerceAtMost(picture.width - x0)
        val h = (2 * reach + 1).coerceAtMost(picture.height - y0)
        if (w < 8 || h < 8) return 0.0
        if (luma.size < w * h) luma = IntArray(w * h)
        picture.brightness(x0, y0, w, h, luma)
        return IrisEdge.shift({ px, py -> luma[py * w + px] }, w, h, cx - x0, cy - y0, radius)
    }

    private fun light(x: FloatArray, y: FloatArray, w: Int, h: Int): Light? {
        val picture = small ?: return null
        val sx = picture.width.toFloat() / w
        val sy = picture.height.toFloat() / h
        fun patch(x0: Float, y0: Float, x1: Float, y1: Float): Float {
            var sum = 0
            for (i in 1..5) for (j in 1..5) {
                val c = picture.getPixel(
                    ((x0 + (x1 - x0) * i / 6) * sx).toInt().coerceIn(0, picture.width - 1),
                    ((y0 + (y1 - y0) * j / 6) * sy).toInt().coerceIn(0, picture.height - 1),
                )
                sum += ((c shr 16 and 255) * 3 + (c shr 8 and 255) * 6 + (c and 255)) / 10
            }
            return sum / 25f
        }
        val left = patch(x[LEFT_CHEEK], y[BROW], x[NOSE], y[CHIN])
        val right = patch(x[NOSE], y[BROW], x[RIGHT_CHEEK], y[CHIN])
        return Light(face = (left + right) / 2, behind = patch(0f, 0f, w - 1f, h * 0.18f), uneven = abs(left - right) / max(20f, max(left, right)))
    }

    fun close() {
        runCatching { landmarker?.close() }
        landmarker = null
        full = null
        small = null
    }

    private companion object {
        const val MAX_FACES = 2
        const val FORGET_MS = 5_000L
        const val SMALL = 640
        const val EYE_W = 132
        const val EYE_H = 66
        const val NOSE = 1

        // The inner edge of the lips.
        const val UPPER_LIP = 13
        const val LOWER_LIP = 14
        const val LIP_LEFT = 78
        const val LIP_RIGHT = 308
        const val BROW = 10
        const val CHIN = 152
        const val LEFT_CHEEK = 234
        const val RIGHT_CHEEK = 454
    }
}
