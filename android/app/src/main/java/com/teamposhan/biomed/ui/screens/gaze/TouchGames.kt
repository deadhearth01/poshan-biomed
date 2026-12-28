package com.teamposhan.biomed.ui.screens.gaze

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.gaze.BubbleTouch
import com.teamposhan.biomed.gaze.FingerPoint
import com.teamposhan.biomed.gaze.Flight
import com.teamposhan.biomed.gaze.ScreenGeometry
import com.teamposhan.biomed.gaze.ScreenPoint
import com.teamposhan.biomed.ui.stimulus.Sounds
import com.teamposhan.biomed.ui.stimulus.drawButterfly
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val Sky = listOf(Color(0xFFBDE6F7), Color(0xFFE9F8FF))

@Composable
private fun Hint(text: String) = Box(Modifier.fillMaxSize().padding(bottom = 14.dp), Alignment.BottomCenter) {
    Text(
        text, Modifier.background(Color(0xCC26332F), CircleShape).padding(horizontal = 22.dp, vertical = 8.dp),
        color = Color.White, style = MaterialTheme.typography.titleMedium,
    )
}

// ---------------------------------------------------------------------------
// Bubbles
// ---------------------------------------------------------------------------

private class Bubble(val born: Long, val x: Float, val size: Float, val drift: Float, val colour: Color) {
    var poppedAt = -1L

    fun place(t: Long, w: Float, h: Float): Offset {
        val age = (t - born) / 1000f
        return Offset(w * x + h * 0.06f * sin(age * 1.4f + drift), h * (1.12f - age * 0.17f))
    }
}

/** Bubbles rise and wait to be popped. Touch is exact at any camera speed, so it is worth measuring. */
@Composable
internal fun BubbleGame(sounds: Sounds, screen: ScreenGeometry, onDone: (List<BubbleTouch>) -> Unit) {
    val colours = listOf(Color(0xFFE64980), Color(0xFF3A6EE8), Color(0xFF2A9D8F), Color(0xFFF77F00), Color(0xFF7048E8))
    val clock = remember { mutableLongStateOf(0L) }
    val bubbles = remember { ArrayList<Bubble>() }
    val touches = remember { ArrayList<BubbleTouch>() }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        val from = withFrameNanos { it }
        while (clock.longValue < BUBBLES_MS) withFrameNanos { ns ->
            val t = (ns - from) / 1_000_000
            if (bubbles.isEmpty() || t - bubbles.last().born > 850) {
                val n = bubbles.size
                bubbles += Bubble(t, 0.12f + 0.76f * ((n * 0.381f) % 1f), 0.125f + 0.03f * (n % 3), n * 1.7f, colours[n % colours.size])
            }
            clock.longValue = t
        }
        done(touches)
    }
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val at = awaitFirstDown().position
                val t = clock.longValue
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                val near = bubbles.filter { it.poppedAt < 0 }.minByOrNull { (it.place(t, w, h) - at).getDistance() } ?: return@awaitEachGesture
                val d = near.place(t, w, h) - at
                // A small finger is as wide as a third of a bubble, so near enough counts.
                val hit = d.getDistance() < near.size * h * 1.2f
                touches += BubbleTouch(t, hit, hypot(d.x, d.y) * screen.widthMm / w, t - near.born)
                if (hit) { near.poppedAt = t; sounds.play(R.raw.snd_pop) }
            }
        },
    ) {
        drawRect(Brush.verticalGradient(Sky))
        val t = clock.longValue
        for (b in bubbles) drawBubble(b, t, b.place(t, size.width, size.height))
    }
}

private const val BUBBLES_MS = 25_000L

private fun DrawScope.drawBubble(b: Bubble, t: Long, at: Offset) {
    val r = b.size * size.height
    if (b.poppedAt >= 0) {
        val k = (t - b.poppedAt) / 320f
        if (k < 1f) for (i in 0 until 9) {
            val a = i * 0.698f
            drawCircle(b.colour.copy(alpha = 1 - k), r * 0.13f * (1 - k), at + Offset(cos(a), sin(a)) * (r * (0.7f + k)))
        }
        return
    }
    if (at.y < -r) return
    drawCircle(b.colour.copy(alpha = 0.42f), r, at)
    drawCircle(b.colour, r, at, style = Stroke(r * 0.07f))
    drawCircle(Color.White.copy(alpha = 0.85f), r * 0.17f, at + Offset(-r * 0.38f, -r * 0.42f))
}

// ---------------------------------------------------------------------------
// The butterfly
// ---------------------------------------------------------------------------

/**
 * Keep a finger on the butterfly while it crosses the screen, two times each way.
 *
 * It waits at the edge until it is touched, so what is measured is following and not noticing.
 * The first crossing is shorter, shows a hand doing it, and is not counted.
 */
@Composable
internal fun ButterflyGame(sounds: Sounds, onDone: (List<Pair<Flight, List<FingerPoint>>>) -> Unit) {
    val flights = remember { listOf(Flight(toRight = true, seed = 11, durationMs = 6_000)) + Flight.all(seed = 23) }
    val paths = remember { flights.map { ArrayList<FingerPoint>() } }
    var which by remember { mutableIntStateOf(0) }
    val clock = remember { mutableLongStateOf(0L) }
    // Negative until this flight has taken off.
    val tookOff = remember { mutableLongStateOf(-1L) }
    val finger = remember { mutableStateOf<Offset?>(null) }
    val trail = remember { ArrayDeque<Pair<Long, Offset>>() }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        val from = withFrameNanos { it }
        var arrived = 0L
        while (which < flights.size) withFrameNanos { ns ->
            val t = (ns - from) / 1_000_000
            clock.longValue = t
            if (tookOff.longValue < 0) {
                if (t - arrived > WAITS_MS) tookOff.longValue = t
            } else if (t - tookOff.longValue > flights[which].durationMs + REST_MS) {
                sounds.play(R.raw.snd_reward, 0.6f)
                if (which == flights.lastIndex) { which++; return@withFrameNanos }
                which++
                arrived = t
                tookOff.longValue = -1
            }
        }
        done(flights.zip(paths).drop(1))
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown()
                    fun note(at: Offset?) {
                        val t = clock.longValue
                        val n = which.coerceAtMost(flights.lastIndex)
                        finger.value = at
                        if (at != null) {
                            trail.addLast(t to at)
                            while (t - trail.first().first > 700) trail.removeFirst()
                            val b = flights[n].at(0)
                            val reach = size.height * 0.3f
                            if (tookOff.longValue < 0 && (at - Offset(b.x.toFloat() * size.width, b.y.toFloat() * size.height)).getDistance() < reach) tookOff.longValue = t
                        }
                        val since = if (tookOff.longValue < 0) return else t - tookOff.longValue
                        paths[n] += FingerPoint(since, at?.let { ScreenPoint(it.x / size.width.toDouble(), it.y / size.height.toDouble()) })
                    }
                    note(first.position)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                        if (!change.pressed) break
                        note(change.position)
                        change.consume()
                    }
                    note(null)
                }
            },
        ) {
            drawRect(Brush.verticalGradient(Sky))
            drawOval(Color(0xFFBCD3A0), Offset(-size.width * 0.2f, size.height * 0.84f), Size(size.width * 1.4f, size.height * 0.5f))
            val t = clock.longValue
            val n = which.coerceAtMost(flights.lastIndex)
            val flown = if (tookOff.longValue < 0) 0L else t - tookOff.longValue
            val p = flights[n].at(flown)
            val r = size.height * 0.13f
            val at = Offset(p.x.toFloat() * size.width, p.y.toFloat() * size.height)
            for (i in 1 until trail.size) {
                val age = (t - trail[i].first) / 700f
                if (age in 0f..1f) drawLine(Color(0xFFE64980).copy(alpha = 0.7f * (1 - age)), trail[i - 1].second, trail[i].second, size.height * 0.035f, StrokeCap.Round)
            }
            if (tookOff.longValue < 0) {
                val pulse = (t % 1_100) / 1_100f
                drawCircle(Color(0xFFF77F00).copy(alpha = 1 - pulse), r * (1.1f + pulse), at, style = Stroke(r * 0.12f))
            }
            drawButterfly(at, r, t / 1000f)
            if (n == 0 && finger.value == null) drawHand(at + Offset(0f, r * 0.2f), size.height * 0.2f)
        }
        if (which == 0) Hint(stringResource(R.string.gaze_follow_me))
    }
}

private const val WAITS_MS = 5_000L
private const val REST_MS = 600L

/** A hand with one finger out, its tip at [tip]. */
private fun DrawScope.drawHand(tip: Offset, s: Float) = rotate(-18f, tip) {
    val skin = Color(0xFFB9794F)
    val line = Color(0xFF6B3E23)
    fun part(x: Float, y: Float, w: Float, h: Float, round: Float) {
        drawRoundRect(skin, tip + Offset(x, y) * s, Size(w, h) * s, CornerRadius(round * s))
        drawRoundRect(line, tip + Offset(x, y) * s, Size(w, h) * s, CornerRadius(round * s), style = Stroke(s * 0.035f))
    }
    part(-0.13f, 0f, 0.26f, 1.05f, 0.13f)
    for (i in 1..3) part(-0.13f + i * 0.24f, 0.62f + i * 0.04f, 0.26f, 0.5f, 0.13f)
    part(-0.2f, 0.85f, 1.02f, 0.75f, 0.26f)
}
