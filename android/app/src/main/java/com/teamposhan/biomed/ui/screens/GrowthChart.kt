package com.teamposhan.biomed.ui.screens

import android.graphics.RectF
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.growth.ChartBand
import com.teamposhan.biomed.growth.GrowthPoint
import com.teamposhan.biomed.growth.GrowthSheet
import com.teamposhan.biomed.growth.SheetLook
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics

// ---------------------------------------------------------------------------
// WHO chart rendering
//
// Deliberately drawn to match the printed WHO Child Growth Standards sheet the field
// staff already know: blue surround, white plot, a grid line at every month and every
// unit, a darker rule at each completed year, and the z-curves in the WHO's own colours
// (0 green, ±1 orange, ±2 crimson, ±3 black) with the SD number at the right-hand end.
// ---------------------------------------------------------------------------

/**
 * The WHO growth chart on the phone; GrowthSheet draws it.
 *
 * @param history every recorded measurement for this indicator, oldest first. The latest
 *   point is the one that gets the emphasised marker and the drop-line to the axis.
 * @param zoom set by the detail screen's pinch gesture; 1f is the printed sheet's scale.
 */
@Composable
fun WhoGrowthChart(
    metric: GrowthStandards.Metric,
    sex: Sex,
    band: ChartBand,
    history: List<GrowthPoint>,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    zoom: Float = 1f,
    pan: Offset = Offset.Zero,
    probeEnabled: Boolean = false,
) {
    val night = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheet = remember(metric, sex, band, history, night) { GrowthSheet(metric, sex, band, history, if (night) SheetLook.NIGHT else SheetLook.DAY, values = probeEnabled) }
    var started by remember(metric, sex, band) { mutableStateOf(!animate) }
    LaunchedEffect(metric, sex, band, history.size) { started = true }
    val grown by animateFloatAsState(if (started) 1f else 0f, spring(dampingRatio = 1f, stiffness = 60f), label = "growth")

    // A long press reads the child's own measurement off the sheet; sliding goes from one to the next.
    var finger by remember(metric, band) { mutableStateOf<Float?>(null) }
    val touch = if (!probeEnabled) Modifier else Modifier.pointerInput(metric, band, zoom, pan) {
        detectDragGesturesAfterLongPress(onDragStart = { finger = it.x }, onDragEnd = { finger = null }, onDragCancel = { finger = null }, onDrag = { change, _ -> finger = change.position.x })
    }
    Canvas(modifier.then(touch)) {
        val canvas = drawContext.canvas.nativeCanvas
        sheet.draw(canvas, RectF(0f, 0f, size.width, size.height), density, grown, zoom, pan.x, pan.y)
        finger?.let { sheet.probe(canvas, it) }
    }
}

// ---------------------------------------------------------------------------
// Cards
// ---------------------------------------------------------------------------

@Composable
fun zColor(z: Float?): Color {
    val c = com.teamposhan.biomed.ui.theme.riskColors
    return when {
        z == null -> MaterialTheme.colorScheme.outline
        z < -3f || z > 3f -> c.priority
        z < -2f || z > 2f -> c.review
        z < -1f -> c.monitor
        else -> c.low
    }
}

/**
 * The chart as it appears in the report: a compact WHO sheet that opens full screen on
 * tap, and jumps straight to the reading explanation on long-press.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GrowthChartCard(
    metric: GrowthStandards.Metric,
    sex: Sex,
    ageMonths: Float,
    history: List<GrowthPoint>,
    onOpen: () -> Unit,
    onOpenInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberAppHaptics()
    val band = remember(ageMonths, history) { ChartBand.of(history, ageMonths) }
    val info = remember(metric, ageMonths) { GrowthStandards.info(metric, ageMonths) }
    val latest = history.lastOrNull()
    val z = latest?.let { GrowthStandards.zFor(metric, sex, it.ageMonths, it.value) }
    val accent = zColor(z)

    PoshanCard(
        modifier = modifier.combinedClickable(
            onClick = { haptics.tick(); onOpen() },
            onLongClick = { haptics.confirm(); onOpenInfo() },
        ),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(info.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    tr(band.label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (z != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(9.dp)) { drawCircle(accent) }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "%+.1f SD".format(z),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        WhoGrowthChart(
            metric = metric,
            sex = sex,
            band = band,
            history = history,
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (latest == null) {
                tr("No measurement recorded yet.")
            } else {
                tr("Measured {0}. Tap to open the full chart.", "%.${info.decimals}f %s".format(latest.value, info.unit))
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The full-screen chart with pinch-zoom and pan, used by the detail screen.
 */
@Composable
fun ZoomableGrowthChart(
    metric: GrowthStandards.Metric,
    sex: Sex,
    band: ChartBand,
    history: List<GrowthPoint>,
    modifier: Modifier = Modifier,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(metric, band) {
                detectTransformGestures { _, drag, gestureZoom, _ ->
                    val next = (scale * gestureZoom).coerceIn(1f, 4f)
                    // Panning is only meaningful while zoomed in; snap back at 1x.
                    scale = next
                    offset = if (next <= 1.001f) {
                        Offset.Zero
                    } else {
                        val limit = size.width * (next - 1f)
                        Offset(
                            (offset.x + drag.x).coerceIn(-limit, limit),
                            (offset.y + drag.y).coerceIn(-limit, limit),
                        )
                    }
                }
            },
    ) {
        WhoGrowthChart(
            metric = metric,
            sex = sex,
            band = band,
            history = history,
            modifier = Modifier.fillMaxWidth().height(420.dp),
            zoom = scale,
            pan = offset,
            probeEnabled = true,
        )
    }
}
