package com.teamposhan.biomed.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.teamposhan.biomed.photometer.DeviceError
import com.teamposhan.biomed.photometer.Lab
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.Link
import com.teamposhan.biomed.photometer.LivePoint
import com.teamposhan.biomed.photometer.Photometer
import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.photometer.Value
import com.teamposhan.biomed.text.fixed
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * The device as it is this moment: the light that comes through, drawn as it changes, and the
 * numbers under it. The device measures over and over for as long as this is on the screen.
 *
 * In the urine test ([test]) it looks the same, but the numbers stand still: each is measured only
 * when it is touched, because the tube is changed in between. A sample touched after its clear tube
 * is kept with the visit.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiveView(on: Link.On, photometer: Photometer, test: Boolean = false, saved: (Lamp) -> UrineReading? = { null }) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val haptics = rememberAppHaptics()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var density by rememberSaveable { mutableStateOf(false) }
    val lamp = Lamp.entries[tab]
    var testNumbers by rememberSaveable { mutableStateOf(true) }
    val plainNumbers = if (test) testNumbers else asNumbers
    val running = !(test && plainNumbers)
    // Ends with the drawer, and while the app is in the background.
    val me = remember { Any() }
    LifecycleStartEffect(photometer) {
        watchers += me
        onStopOrDispose { watchers -= me; if (watchers.isEmpty()) photometer.watch(null) }
    }
    val inFront = watchers.lastOrNull() === me
    LaunchedEffect(photometer, lamp, running, inFront) { if (inFront) photometer.watch(lamp, running, keep = test) }
    val live = on.live?.takeIf { it.lamp == lamp }
    val points = live?.points.orEmpty()
    val newest = if (running) points.lastOrNull() else on.touched[lamp]
    val waiting = running && newest == null || live?.fetching?.size == 2
    val state = on.lamps[lamp]

    // A touch switches the lamp in the device; the dot shines when the device says that it is on.
    Pair(Lamp.entries.map { if (it == Lamp.GREEN) tr("Green light") else tr("Yellow light") }, tab, Lamp.entries.map { (if (it == Lamp.GREEN) Color(0xFF00C27A) else Color(0xFFFFC800)) to (on.state.lamp == it) }) { haptics.click(); tab = it }

    PoshanCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val beat = rememberInfiniteTransition(label = "live").animateFloat(0.3f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "beat")
                Box(Modifier.size(12.dp).background(Color(0xFF21A657).copy(alpha = if (newest == null || !running) 0.3f else beat.value), CircleShape))
                Text(if (test) tr("Urine test") else tr("Live from the device"), Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val again = if (test) tr("Measure everything again") else tr("Measure again now")
                FilledTonalIconButton(onClick = { haptics.click(); photometer.refresh() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.semantics { contentDescription = again }) {
                    if (waiting) LoadingIndicator(Modifier.size(28.dp)) else Icon(Icons.Filled.Refresh, null)
                }
            }
            Pair(listOf(tr("Graph"), tr("Numbers")), if (plainNumbers) 1 else 0) { haptics.click(); if (test) testNumbers = it == 1 else asNumbers = it == 1 }
            val clear = state?.clear?.fixed(0)
            val fetching = live?.fetching.orEmpty()
            fun fetch(value: Value) { haptics.click(); photometer.fetch(value) }
            val sample = newest?.sample?.fixed(0)
            val od = newest?.density?.fixed(3)
            val through = newest?.density?.let { "${(100 * 10f.pow(-it)).fixed(0)}%" }
            AnimatedContent(plainNumbers, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "view") { plain ->
                if (plain) Column {
                    // In the order of the work: first the clear tube, then the sample.
                    if (test) Line("I₀", tr("Light through the clear tube"), clear, large = true, fetching = Value.CLEAR in fetching) { fetch(Value.CLEAR) }
                    Line("I", if (test) tr("Light through the sample") else tr("Light coming through now"), sample, large = true, fetching = Value.SAMPLE in fetching) { fetch(Value.SAMPLE) }
                    if (!test) Line("I₀", tr("Light through the clear tube"), clear, fetching = Value.CLEAR in fetching) { fetch(Value.CLEAR) }
                    Line("OD", tr("Density"), od)
                    Line("%", tr("Comes through"), through, last = true)
                } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Graph(points, density, state?.clear?.takeIf { lamp in on.calibrations })
                    Pair(listOf(tr("Light (I)"), tr("Density (OD)")), if (density) 1 else 0) { haptics.tick(); density = it == 1 }
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                        Number("I₀", clear, Value.CLEAR in fetching) { fetch(Value.CLEAR) }
                        Number("I", sample, Value.SAMPLE in fetching) { fetch(Value.SAMPLE) }
                        Number("OD", od); Number(tr("Comes through"), through)
                    }
                }
            }
            Text(if (test) tr("Clear tube in: touch I₀. Sample in: touch I. Do the same with the other light.") else tr("Touch I₀ or I to measure only that one. For I₀ the clear tube has to be in the device."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                when {
                    on.work != null -> tr("Measuring now. The graph goes on afterwards.")
                    test && on.trouble != null && on.trouble!!.lamp == lamp -> on.trouble!!.said
                    live != null && live.error != DeviceError.NONE -> live.error.said
                    test && state?.clear == null -> tr("Begin with the clear tube.")
                    test && lamp !in on.calibrations -> tr("This is not kept. Put the clear tube in and touch I₀ first.")
                    test && saved(lamp) != null -> tr("Kept with this visit: {0}", "OD " + saved(lamp)!!.density.fixed(3))
                    test -> tr("This light is ready. Put the sample in and touch I.")
                    on.state.lamp != lamp -> if (lamp == Lamp.GREEN) tr("Switching to the green light.") else tr("Switching to the yellow light.")
                    newest == null -> tr("The device measures the dark first. This takes a few seconds.")
                    on.calibrated -> tr("Calibrated and ready for a sample")
                    lamp in on.calibrations -> tr("This light is calibrated. The other one is not yet.")
                    else -> tr("Not calibrated yet, so this is compared with what was in the device when I₀ was measured.")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (live != null && live.error != DeviceError.NONE && on.work == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The drawer can lie over the urine test. The one in front has the device; closed, it gives it back. */
private val watchers = mutableStateListOf<Any>()

/** Kept while the app runs, so that the drawer opens again the way it was left. */
private var asNumbers by mutableStateOf(false)

/** One value on a line of its own, large enough to read from across a table. Touched, it is measured anew if [onFetch] can. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Line(sign: String, name: String, value: String?, large: Boolean = false, last: Boolean = false, fetching: Boolean = false, onFetch: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).then(if (onFetch == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = tr("Measure again now"), onClick = onFetch)).padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), Alignment.Center) {
            Text(sign, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (fetching) LoadingIndicator(Modifier.size(36.dp))
        else Text(value ?: "–", style = if (large) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        if (onFetch != null) Icon(Icons.Filled.Refresh, null, Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
    }
    if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** Two buttons that belong together, one of them chosen. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Pair(names: List<String>, chosen: Int, lamps: List<Pair<Color, Boolean>>? = null, onChoose: (Int) -> Unit) = Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    names.forEachIndexed { i, name ->
        ToggleButton(
            checked = i == chosen, onCheckedChange = { onChoose(i) }, modifier = Modifier.weight(1f).semantics { role = Role.Tab },
            shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
        ) {
            lamps?.get(i)?.let { (colour, lit) ->
                Box(Modifier.padding(end = 8.dp).size(14.dp).background(if (lit) colour else Color.Transparent, CircleShape).border(2.dp, if (lit) Color.White else colour, CircleShape))
            }
            Text(name, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

/** One value under the graph; those the device measures itself look like buttons, and are. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowScope.Number(name: String, value: String?, fetching: Boolean = false, onFetch: (() -> Unit)? = null) = Column(
    Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
        .then(if (onFetch == null) Modifier else Modifier.background(MaterialTheme.colorScheme.secondaryContainer).clickable(role = Role.Button, onClickLabel = tr("Measure again now"), onClick = onFetch))
        .padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Box(Modifier.height(30.dp), Alignment.Center) { if (fetching) LoadingIndicator(Modifier.size(28.dp)) else Text(value ?: "–", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1) }
    Text(name, style = MaterialTheme.typography.labelMedium, color = if (onFetch == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer, textAlign = TextAlign.Center)
}

/**
 * The last half minute, the newest reading at the right edge. Touched, it says the second and the
 * value of the reading under the finger.
 *
 * @param clear the light of the calibration, as a line to compare with; none before that
 */
@Composable
private fun Graph(points: List<LivePoint>, density: Boolean, clear: Float?) {
    val measurer = rememberTextMeasurer()
    val line = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ground = MaterialTheme.colorScheme.surfaceContainerLow
    val small = MaterialTheme.typography.labelMedium
    var finger by remember { mutableStateOf<Float?>(null) }
    val seconds = (Lab.LIVE_MS / 1000).toInt()
    val clearName = tr("Clear tube")
    val nowName = tr("now")
    val said = points.lastOrNull()?.let { if (density) "OD ${it.density?.fixed(3)}" else "I ${it.sample.fixed(0)}" } ?: tr("No reading yet")

    Canvas(
        Modifier.fillMaxWidth().height(210.dp).semantics { contentDescription = said }.pointerInput(Unit) {
            awaitEachGesture {
                finger = awaitFirstDown(requireUnconsumed = false).position.x
                do { val e = awaitPointerEvent(); finger = e.changes.first().position.x } while (e.changes.any { it.pressed })
                finger = null
            }
        },
    ) {
        val values = points.map { if (density) it.density else it.sample }
        val known = values.filterNotNull()
        val scale = scaleOf(minOf(0f, known.minOrNull() ?: 0f), maxOf(known.maxOrNull() ?: 0f, if (density) 0.1f else maxOf(clear ?: 0f, 100f)))
        fun name(v: Float) = if (density) v.fixed(if (scale.step < 0.1f) 2 else 1) else v.fixed(0)
        fun text(s: String, colour: Color, bold: Boolean = false) = measurer.measure(s, small.merge(TextStyle(color = colour, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)))
        val ticks = scale.ticks().map { it to text(name(it), quiet) }
        val left = ticks.maxOf { it.second.size.width } + 8.dp.toPx()
        val top = 22.dp.toPx()
        val bottom = size.height - 22.dp.toPx()
        val right = size.width - 8.dp.toPx()
        fun y(v: Float) = bottom - (v - scale.low) / (scale.high - scale.low) * (bottom - top)
        val end = points.lastOrNull()?.at ?: 0L
        fun x(at: Long) = right - (end - at) / Lab.LIVE_MS.toFloat() * (right - left)

        for ((v, label) in ticks) {
            drawLine(grid, Offset(left, y(v)), Offset(right, y(v)), 1.dp.toPx())
            drawText(label, topLeft = Offset(left - 8.dp.toPx() - label.size.width, y(v) - label.size.height / 2f))
        }
        for (back in 0..seconds step 10) {
            val label = text(if (back == 0) nowName else "−$back s", quiet)
            val at = right - back / seconds.toFloat() * (right - left)
            drawText(label, topLeft = Offset((at - label.size.width / 2f).coerceIn(0f, size.width - label.size.width), bottom + 5.dp.toPx()))
        }
        if (!density && clear != null) {
            drawLine(quiet, Offset(left, y(clear)), Offset(right, y(clear)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
            val label = text("$clearName ${clear.fixed(0)}", quiet)
            drawText(label, topLeft = Offset(left + 4.dp.toPx(), y(clear) - label.size.height - 2.dp.toPx()))
        }

        // In pieces: where there is no density there is no line.
        val path = Path()
        var on = false
        points.forEachIndexed { i, p ->
            val v = values[i]
            if (v == null) on = false
            else if (on) path.lineTo(x(p.at), y(v)) else { path.moveTo(x(p.at), y(v)); on = true }
        }
        drawPath(path, line, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        fun mark(i: Int, label: String, above: Boolean) {
            val v = values[i] ?: return
            val c = Offset(x(points[i].at), y(v))
            drawCircle(ground, 7.dp.toPx(), c)
            drawCircle(line, 5.dp.toPx(), c)
            val t = text(label, ink, bold = true)
// Above the highest point it would lie over, so that it never covers the line.
            val roof = points.indices.filter { values[it] != null && x(points[it].at) > c.x - t.size.width }.minOf { y(values[it]!!) }
            val ty = if (above) 0f else (roof - t.size.height - 9.dp.toPx()).coerceAtLeast(0f)
            drawText(t, topLeft = Offset((c.x - t.size.width / 2f).coerceIn(left, size.width - t.size.width), ty))
        }
        val touched = finger?.let { f -> points.indices.filter { values[it] != null }.minByOrNull { abs(x(points[it].at) - f) } }
        if (touched != null) {
            val at = x(points[touched].at)
            drawLine(quiet, Offset(at, top), Offset(at, bottom), 1.dp.toPx())
            val ago = (end - points[touched].at) / 1000f
            mark(touched, "${if (ago == 0f) nowName else "−${ago.fixed(1)} s"}  ·  ${values[touched]!!.fixed(if (density) 3 else 0)}", above = true)
        } else if (points.isNotEmpty()) mark(points.lastIndex, values.last()?.fixed(if (density) 3 else 0) ?: "", above = false)
    }
}

/** An axis that begins and ends on round numbers. */
internal class Scale(val low: Float, val high: Float, val step: Float) {
    fun ticks() = generateSequence(low) { it + step }.takeWhile { it <= high + step / 2 }.toList()
}

internal fun scaleOf(min: Float, max: Float): Scale {
    val raw = (max - min).coerceAtLeast(1e-3f) * 1.05f / 4
    val ten = 10f.pow(floor(log10(raw)))
    val step = ten * when { raw <= ten -> 1f; raw <= 2 * ten -> 2f; raw <= 5 * ten -> 5f; else -> 10f }
    return Scale(floor(min / step) * step, ceil(max * 1.02f / step) * step, step)
}
