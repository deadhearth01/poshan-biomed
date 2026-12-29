package com.teamposhan.biomed.ui.screens.gaze

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mediapipe.tasks.vision.facelandmarker.FaceMeshTopology
import com.teamposhan.biomed.domain.attention.Closeup
import com.teamposhan.biomed.domain.attention.Sighting
import com.teamposhan.biomed.gaze.GazeFrame
import com.teamposhan.biomed.gaze.GazeModel
import com.teamposhan.biomed.gaze.HeadAngles
import com.teamposhan.biomed.gaze.ScreenPoint
import com.teamposhan.biomed.text.tr
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.delay

/*
 * The advanced view: what the phone is following, drawn as it happens, so that anyone can
 * check it with their own eyes — the face mesh, each pupil, which way the head points, where
 * on the screen the child is looking, and the numbers behind them.
 *
 * It moves and it shows a face, and small children look at such things. So it is off unless
 * asked for, sits in the middle at the top where it cannot pull the eyes to one side, and a
 * session during which it was open is recorded but not judged.
 */

private val Good = Color(0xFF69F0AE)
private val Poor = Color(0xFFFFB74D)
private val Pupil = Color(0xFFFFD740)
private val Outline = Color(0xFF4DD0E1)
private val Mesh = Color(0x55FFFFFF)
private val Back = Color(0xD9101614)
private val Quiet = Color(0xFFB0BEC5)

/** The last few seconds of measurements, for drawing as moving lines. */
internal class Signals(private val keepMs: Long = 5_000) {
    private val kept = ArrayDeque<GazeFrame>()
    private val looked = ArrayDeque<Pair<Long, ScreenPoint>>()
    val frames: List<GazeFrame> get() = kept
    val gaze: List<Pair<Long, ScreenPoint>> get() = looked

    /** Changes with every frame, so that a drawing which reads it is drawn again. */
    val changed = mutableStateOf(0L)

    fun add(frame: GazeFrame, at: ScreenPoint?) {
        kept += frame
        while (kept.isNotEmpty() && frame.tMs - kept.first().tMs > keepMs) kept.removeFirst()
        if (at != null) looked += frame.tMs to at
        while (looked.isNotEmpty() && frame.tMs - looked.first().first > keepMs) looked.removeFirst()
        changed.value = frame.tMs
    }
}

// ---------------------------------------------------------------------------
// The face
// ---------------------------------------------------------------------------

/** Draws the mesh with one call for each kind of line; thousands of single lines would stutter. */
private class MeshBrush {
    private var points = FloatArray(0)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    fun DrawScope.lines(mesh: FloatArray, edges: IntArray, colour: Color, width: Float, place: (Float, Float) -> Offset) {
        if (points.size < edges.size * 2) points = FloatArray(edges.size * 2)
        var n = 0
        for (i in edges) {
            if (i * 2 + 1 >= mesh.size) continue
            val p = place(mesh[i * 2], mesh[i * 2 + 1])
            points[n++] = p.x
            points[n++] = p.y
        }
        paint.color = colour.toArgb()
        paint.strokeWidth = width
        drawIntoCanvas { it.nativeCanvas.drawLines(points, 0, n - n % 4, paint) }
    }
}

private fun DrawScope.drawFace(brush: MeshBrush, mesh: FloatArray, head: HeadAngles?, reach: Float, place: (Float, Float) -> Offset) = with(brush) {
    val thin = 1.dp.toPx()
    lines(mesh, FaceMeshTopology.tessellation, Mesh, thin * 0.6f, place)
    lines(mesh, FaceMeshTopology.faceOval, Outline, thin * 1.6f, place)
    lines(mesh, FaceMeshTopology.lips, Color(0xFFFF8A80), thin * 1.4f, place)
    lines(mesh, FaceMeshTopology.leftBrow, Color(0xFFB39DDB), thin * 1.4f, place)
    lines(mesh, FaceMeshTopology.rightBrow, Color(0xFFB39DDB), thin * 1.4f, place)
    lines(mesh, FaceMeshTopology.leftEye, Good, thin * 1.4f, place)
    lines(mesh, FaceMeshTopology.rightEye, Good, thin * 1.4f, place)
    lines(mesh, FaceMeshTopology.leftIris, Pupil, thin * 1.8f, place)
    lines(mesh, FaceMeshTopology.rightIris, Pupil, thin * 1.8f, place)
    if (head != null) {
        // Which way the face points, from the tip of the nose.
        val nose = place(mesh[2], mesh[3])
        val to = nose + Offset((sin(head.yaw) * cos(head.pitch)).toFloat(), sin(head.pitch).toFloat()) * reach
        drawLine(Color(0xFF40C4FF), nose, to, thin * 3, StrokeCap.Round)
        drawCircle(Color(0xFF40C4FF), thin * 3.5f, to)
    }
}

/** The mesh laid over the live picture while setting up. */
@Composable
internal fun MeshOnPicture(sighting: State<Sighting?>, modifier: Modifier = Modifier) {
    val brush = remember { MeshBrush() }
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        val s = sighting.value ?: return@Canvas
        val mesh = s.closeup?.mesh ?: return@Canvas
        val at = cropOf(s.aspect)
        drawFace(brush, mesh, s.frame.head, size.height * 0.3f) { x, y -> Offset(at.left + x * at.width, at.top + y * at.height) }
    }
}

/** Where a picture lands when it fills this space and what does not fit is cut off, as the preview shows it. */
internal fun DrawScope.cropOf(aspect: Float): Rect {
    val h = max(size.width / aspect, size.height)
    return Rect(Offset((size.width - h * aspect) / 2, (size.height - h) / 2), Size(h * aspect, h))
}

// ---------------------------------------------------------------------------
// The panel
// ---------------------------------------------------------------------------

/** One line of numbers; [good] colours it, null leaves it plain. */
internal class Line(val name: String, val value: String, val good: Boolean? = null)

/**
 * @param numbers read four times a second, which is as fast as numbers can be read
 */
@Composable
internal fun AdvancedPanel(sighting: State<Sighting?>, signals: Signals, numbers: () -> List<Line>, modifier: Modifier = Modifier) {
    val brush = remember { MeshBrush() }
    Row(modifier.background(Back, RoundedCornerShape(18.dp)).padding(8.dp), Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.weight(0.8f).fillMaxHeight().clipToBounds()) {
            val s = sighting.value
            val mesh = s?.closeup?.mesh ?: return@Canvas
            // Fitted to the face, wherever in the picture it is.
            var left = 1f; var right = 0f; var top = 1f; var bottom = 0f
            for (i in 0 until 468) {
                left = minOf(left, mesh[i * 2]); right = maxOf(right, mesh[i * 2])
                top = minOf(top, mesh[i * 2 + 1]); bottom = maxOf(bottom, mesh[i * 2 + 1])
            }
            val scale = minOf(size.width / ((right - left) * s.aspect), size.height / (bottom - top)) * 0.92f
            val middle = Offset((left + right) / 2 * s.aspect, (top + bottom) / 2)
            drawFace(brush, mesh, s.frame.head, size.height * 0.35f) { x, y -> (Offset(x * s.aspect, y) - middle) * scale + center }
        }
        Column(Modifier.weight(1.5f).fillMaxHeight(), Arrangement.spacedBy(5.dp)) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                for (e in 0..1) Canvas(Modifier.weight(1f).fillMaxHeight().clipToBounds()) { drawEye(sighting.value?.closeup?.eyes?.getOrNull(e), sighting.value?.frame?.eyesOpen == true) }
            }
            Traces(signals, Modifier.weight(1.25f).fillMaxWidth())
        }
        Numbers(numbers, Modifier.weight(1.35f).fillMaxHeight())
    }
}

private fun DrawScope.drawEye(eye: Closeup.Eye?, open: Boolean) {
    drawRect(Color(0xFF1E2825))
    if (eye == null) return
    val picture = eye.picture.asImageBitmap()
    val scale = max(size.width / picture.width, size.height / picture.height)
    val w = picture.width * scale
    val h = picture.height * scale
    val at = Offset((size.width - w) / 2, (size.height - h) / 2)
    drawImage(picture, dstOffset = IntOffset(at.x.toInt(), at.y.toInt()), dstSize = IntSize(w.toInt(), h.toInt()))
    val c = at + Offset(eye.iris[0] * w, eye.iris[1] * w)
    val r = eye.iris[2] * w
    val line = 1.5.dp.toPx()
    drawCircle(if (open) Pupil else Poor, r, c, style = Stroke(line))
    drawLine(Pupil, c - Offset(r * 0.35f, 0f), c + Offset(r * 0.35f, 0f), line)
    drawLine(Pupil, c - Offset(0f, r * 0.35f), c + Offset(0f, r * 0.35f), line)
}

/** Pupils from side to side, pupils up and down, and the head, with blinks as bars. Newest on the right. */
@Composable
private fun Traces(signals: Signals, modifier: Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val now = signals.changed.value
            drawTraces(signals.frames, now - 5_000, now)
        }
        Column(Modifier.fillMaxHeight(), Arrangement.SpaceAround) {
            Tag(tr("pupils left-right"), Pupil); Tag(tr("pupils up-down"), Good); Tag(tr("head turn"), Color(0xFF40C4FF))
        }
    }
}

@Composable
private fun Tag(text: String, colour: Color) =
    Text(text, Modifier.background(Back).padding(horizontal = 3.dp), color = colour, fontSize = 8.sp, lineHeight = 10.sp)

/** Three lines under one another, each about its own usual value, with blinks as bars across all. */
internal fun DrawScope.drawTraces(frames: List<GazeFrame>, from: Long, to: Long) {
    if (frames.size < 2 || to <= from) return
    fun x(t: Long) = (t - from).toFloat() / (to - from) * size.width
    for (i in 1 until frames.size) if (!frames[i].eyesOpen && frames[i].tMs in from..to) {
        drawRect(Color(0x40FFFFFF), Offset(x(frames[i - 1].tMs), 0f), Size(max(1f, x(frames[i].tMs) - x(frames[i - 1].tMs)), size.height))
    }
    val rows = listOf<Triple<Color, Float, (GazeFrame) -> Float?>>(
        Triple(Pupil, 0.13f) { it.features?.get(0)?.toFloat() },
        Triple(Good, 0.10f) { it.features?.get(1)?.toFloat() },
        Triple(Color(0xFF40C4FF), 25f) { it.head?.yawDeg?.toFloat() },
    )
    rows.forEachIndexed { row, (colour, reach, value) ->
        val middle = size.height * (row + 0.5f) / rows.size
        drawLine(Color(0x33FFFFFF), Offset(0f, middle), Offset(size.width, middle))
        val seen = frames.mapNotNull(value)
        if (seen.isEmpty()) return@forEachIndexed
        // The head's zero is straight ahead; an eye's own middle differs from child to child.
        val usual = if (row == 2) 0f else seen.sorted()[seen.size / 2]
        val path = Path()
        var last = Long.MIN_VALUE
        for (f in frames) {
            val v = value(f) ?: continue
            if (f.tMs !in from..to) continue
            val y = middle - ((v - usual) / reach).coerceIn(-1f, 1f) * size.height / rows.size * 0.46f * if (row == 1) -1 else 1
            if (f.tMs - last > 250) path.moveTo(x(f.tMs), y) else path.lineTo(x(f.tMs), y)
            last = f.tMs
        }
        drawPath(path, colour, style = Stroke(1.6.dp.toPx()))
    }
}

@Composable
private fun Numbers(read: () -> List<Line>, modifier: Modifier) {
    var lines by remember { mutableStateOf(read()) }
    LaunchedEffect(Unit) { while (true) { lines = read(); delay(250) } }
    // Each row gets its share of the height: Telugu and Hindi letters are taller, and rows of
    // their own height pushed the last ones out of the panel.
    Column(modifier) {
        for (l in lines) Row(Modifier.fillMaxWidth().weight(1f).wrapContentHeight(unbounded = true)) {
            Text(tr(l.name), Modifier.weight(1f), color = Quiet, fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            Text(
                l.value, color = when (l.good) { true -> Good; false -> Poor; null -> Color.White },
                fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1,
            )
        }
    }
}

/** What the camera sees and how well, in the order someone fixing a problem would ask. */
internal fun cameraLines(s: Sighting?, signals: Signals): List<Line> {
    val recent = signals.frames
    val seconds = if (recent.size < 2) 0f else (recent.last().tMs - recent.first().tMs) / 1000f
    val perSecond = if (seconds > 0) (recent.size - 1) / seconds else 0f
    val clear = if (recent.isEmpty()) 0 else recent.count { it.usable } * 100 / recent.size
    val head = s?.frame?.head
    val cm = s?.frame?.eyes?.distance?.div(10)
    return listOf(
        Line("pictures", "%.0f/s · %d ms".format(perSecond, s?.tookMs ?: 0L), perSecond >= 15),
        Line("size", s?.pixels.orEmpty()),
        Line("eyes clear", "$clear%", clear >= 70),
        Line("eyes", if (s?.frame?.face != true) tr("no face") else if (s.frame.eyesOpen) tr("open") else tr("shut"), s?.frame?.eyesOpen),
        Line("distance", cm?.let { "%.0f cm".format(it) } ?: "-", cm?.let { it in 24.0..55.0 }),
        Line(
            "head", head?.let { "${way(it.yawDeg, tr("left"), tr("right"))} ${way(it.pitchDeg, tr("up"), tr("down"))}" } ?: "-",
            head?.let { abs(it.yawDeg) < 25 && abs(it.pitchDeg) < 30 },
        ),
        Line("light", s?.light?.let { tr("{0}, uneven {1}%", "%.0f".format(it.face), "%.0f".format(it.uneven * 100)) } ?: "-", s?.light?.let { it.face in 55f..225f && it.uneven < 0.45f }),
        // Asked for often. A phone cannot see it: in ordinary light the pupil of a dark brown
        // eye is as dark as the iris around it (Barry & Wang, Scientific Reports 2023).
        Line("pupil size", tr("too dark to see")),
    )
}

private fun way(degrees: Double, minus: String, plus: String) = "%.0f° %s".format(abs(degrees), if (degrees < 0) minus else plus)

/** Where the eyes are taken to be pointing, and how sure that is. */
internal fun gazeLines(at: ScreenPoint?, model: GazeModel?): List<Line> = listOf(
    Line(
        "looking", when {
            at == null -> "-"
            at.x < -0.2 || at.x > 1.2 || at.y < -0.6 || at.y > 1.6 -> tr("off the screen")
            at.x < 0.42 -> tr("left")
            at.x > 0.58 -> tr("right")
            else -> tr("middle")
        },
    ),
    Line(
        "calibration", when (model?.calibration?.level) {
            GazeModel.Level.FULL -> tr("within {0}°", "%.1f".format(model.calibration.errorX))
            GazeModel.Level.SIDES -> tr("left from right only")
            else -> tr("learning")
        },
        model?.let { it.calibration.level != GazeModel.Level.NONE },
    ),
)

/**
 * A ring where the child is looking, with the path the eyes took to get there.
 *
 * Reckoned back from the newest place and not from this moment: between a picture and its answer
 * lies the time the phone needs to work it out, and on a busy phone the ring used to be gone
 * before it could be drawn. It fades only when nothing new has come for a while.
 */
internal fun DrawScope.drawGaze(path: List<Pair<Long, ScreenPoint>>, now: Long) {
    val newest = path.lastOrNull() ?: return
    val silent = now - newest.first
    if (silent !in -500..STALE_MS) return
    val there = 1f - ((silent - STALE_MS / 2f) / (STALE_MS / 2f)).coerceIn(0f, 1f)
    fun place(p: ScreenPoint) = Offset(p.x.toFloat().coerceIn(0.02f, 0.98f) * size.width, p.y.toFloat().coerceIn(0.05f, 0.95f) * size.height)
    val r = size.height * 0.07f
    val recent = path.filter { newest.first - it.first in 0..700 }
    for (i in 1 until recent.size) {
        val age = (newest.first - recent[i].first) / 700f
        drawLine(Color.White.copy(alpha = 0.7f * (1 - age) * there), place(recent[i - 1].second), place(recent[i].second), r * 0.25f * (1 - age * 0.6f), StrokeCap.Round)
    }
    val c = place(newest.second)
    // Beside the screen the ring stops at the edge, and is open to say so.
    val outside = newest.second.let { it.x !in -0.02..1.02 || it.y !in -0.05..1.05 }
    drawCircle(Color(0x44FFFFFF).copy(alpha = 0.27f * there), r, c)
    drawCircle(Color(0xFF111111).copy(alpha = there), r, c, style = Stroke(r * 0.32f))
    drawCircle((if (outside) Color(0xFFFFA24D) else Color(0xFFFFE066)).copy(alpha = there), r, c, style = Stroke(r * 0.17f))
    if (!outside) drawCircle(Color(0xFFE53935).copy(alpha = there), r * 0.22f, c)
}

private const val STALE_MS = 1_500L
