package com.teamposhan.biomed.ui.screens.gaze

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.MovementTrack
import com.teamposhan.biomed.gaze.FaceAnalysis
import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.PoshanCard
import kotlin.math.abs

/** What was on the screen, for a family to read. */
internal fun sceneName(kind: String) = when (kind) {
    "PEOPLE" -> tr("Children and patterns")
    "TALK" -> tr("Friends talking")
    "FOLLOW" -> tr("A friend looks at a toy")
    "NEW" -> tr("Something new")
    "NAME" -> tr("Calling the name")
    "DANCE" -> tr("Dancing")
    else -> tr("First toys")
}

/** One second in words, for the line above the charts. */
internal fun momentWords(m: MovementTrack, i: Int): String {
    val x = m.eyesAcross.getOrElse(i) { MovementTrack.UNSEEN }
    val yaw = m.headTurn.getOrElse(i) { MovementTrack.UNSEEN }
    val lips = m.lipsOpen.getOrElse(i) { MovementTrack.UNSEEN }
    return listOf(
        when { x == MovementTrack.UNSEEN -> tr("eyes not seen"); x < 0 || x > 100 -> tr("looking beside the screen"); x < 42 -> tr("looking left"); x > 58 -> tr("looking right"); else -> tr("looking at the middle") },
        when { yaw == MovementTrack.UNSEEN -> tr("face not seen"); abs(yaw) < FaceAnalysis.FACING_DEG -> tr("facing the screen"); else -> tr("head turned away") },
        when { lips == MovementTrack.UNSEEN -> null; lips > OPEN -> tr("mouth open"); else -> tr("mouth closed") },
    ).filterNotNull().joinToString(", ")
}

private const val OPEN = 12

/**
 * The whole game on one time line: where the eyes were, which way the head was turned, and how
 * far the lips were open. A finger on it tells what was happening at that second.
 */
@Composable
fun MovementCard(result: AttentionResult) {
    val m = result.movement?.takeIf { it.seconds >= 20 }
    if (m == null && result.looksPerMinute == null && result.headSpeed == null && result.lipsMovingPeople == null) return
    PoshanCard {
        Text(tr("Eyes, head and lips"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        if (m == null) {
            listOfNotNull(eyesSaid(result), headSaid(result), lipsSaid(result)).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            return@PoshanCard
        }
        var at by remember(m) { mutableStateOf<Int?>(null) }
        val scene = at?.let { t -> m.scenes.lastOrNull { it.at <= t } }
        Text(
            at?.let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}  ${scene?.let { s -> sceneName(s.kind) }.orEmpty()}: ${momentWords(m, it)}" } ?: tr("Touch the lines to see what happened at each moment."),
            Modifier.height(44.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val touch = Modifier.pointerInput(m) { detectTapGestures { at = (it.x / size.width * m.seconds).toInt().coerceIn(0, m.seconds - 1) } }
            .pointerInput(m) { detectHorizontalDragGestures { change, _ -> at = (change.position.x / size.width * m.seconds).toInt().coerceIn(0, m.seconds - 1) } }
        val colours = MaterialTheme.colorScheme
        Strip(tr("Eyes"), eyesSaid(result), tr("left") to tr("right"), touch) {
            line(m.eyesAcross, 0f, 100f, colours.primary); marks(m, at, colours.onSurface)
        }
        Strip(tr("Head"), headSaid(result), tr("turned left") to tr("turned right"), touch) {
            val half = (FaceAnalysis.FACING_DEG / 60 * size.height / 2).toFloat()
            drawRect(colours.tertiary.copy(alpha = 0.14f), Offset(0f, size.height / 2 - half), Size(size.width, half * 2))
            line(m.headTurn, -60f, 60f, colours.tertiary); marks(m, at, colours.onSurface)
        }
        Strip(tr("Lips"), lipsSaid(result), null, touch) {
            area(m.lipsOpen, maxOf(30f, (m.lipsOpen.filter { it != MovementTrack.UNSEEN }.maxOrNull() ?: 0).toFloat()), colours.secondary); marks(m, at, colours.onSurface)
        }
        Row(Modifier.fillMaxWidth()) {
            Text("0:00", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colours.onSurfaceVariant)
            Text("${m.seconds / 60}:${(m.seconds % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.labelMedium, color = colours.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        Text(tr("A gap means the face could not be seen. This is a record to look at and compare, not a judgement."), style = MaterialTheme.typography.bodySmall, color = colours.onSurfaceVariant)
    }
}

private fun eyesSaid(r: AttentionResult) = r.looksPerMinute?.let { tr("The eyes moved to a new place about {0} times a minute", it.fixed(0)) }
private fun headSaid(r: AttentionResult) = r.facingPeople?.let { p -> tr("Faced the screen {0} of the time", percentOf(((p + (r.facingThings ?: p)) / 2))) }
private fun lipsSaid(r: AttentionResult) = r.lipsMovingPeople?.let { tr("The lips moved {0} of the time while people were shown", percentOf(it)) }
private fun percentOf(x: Float) = "${(x * 100 + 0.5f).toInt()}%"

@Composable
private fun Strip(name: String, said: String?, ends: Pair<String, String>?, touch: Modifier, draw: DrawScope.() -> Unit) = Column(Modifier.fillMaxWidth()) {
    Spacer(Modifier.height(8.dp))
    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    if (said != null) Text(said, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(4.dp))
    val small = MaterialTheme.typography.labelSmall
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    if (ends != null) Text(ends.first, style = small, color = quiet)
    val ground = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(touch.fillMaxWidth().height(64.dp).semantics { contentDescription = "$name. ${said.orEmpty()}" }) {
        drawRoundRect(ground, cornerRadius = CornerRadius(10.dp.toPx()))
        draw()
    }
    if (ends != null) Text(ends.second, style = small, color = quiet)
}

/** Second by second from the top, which is left, to the bottom, which is right. Broken where nothing was seen. */
private fun DrawScope.line(values: List<Int>, low: Float, high: Float, colour: Color) {
    val path = Path()
    var pen = false
    val edge = 5.dp.toPx()
    values.forEachIndexed { i, v ->
        if (v == MovementTrack.UNSEEN) { pen = false; return@forEachIndexed }
        val x = (i + 0.5f) / values.size * size.width
        val y = edge + ((v - low) / (high - low)).coerceIn(0f, 1f) * (size.height - 2 * edge)
        if (pen) path.lineTo(x, y) else { path.moveTo(x, y); path.lineTo(x + 0.5f, y) }
        pen = true
    }
    drawPath(path, colour, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.area(values: List<Int>, high: Float, colour: Color) {
    val w = size.width / values.size
    val bottom = size.height - 5.dp.toPx()
    values.forEachIndexed { i, v ->
        if (v == MovementTrack.UNSEEN) return@forEachIndexed
        val h = (v / high).coerceIn(0f, 1f) * (bottom - 6.dp.toPx())
        drawRect(colour, Offset(i * w, bottom - h - 1.dp.toPx()), Size(w + 0.4f, h + 1.dp.toPx()))
    }
}

/** Where each film began, and the second under the finger. */
private fun DrawScope.marks(m: MovementTrack, at: Int?, ink: Color) {
    for (s in m.scenes) {
        val x = s.at.toFloat() / m.seconds * size.width
        if (s.at > 0) drawLine(ink.copy(alpha = 0.14f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
    }
    if (at != null) {
        val x = (at + 0.5f) / m.seconds * size.width
        drawLine(ink, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
    }
}
