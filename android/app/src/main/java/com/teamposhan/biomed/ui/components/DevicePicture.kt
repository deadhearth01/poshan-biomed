package com.teamposhan.biomed.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.photometer.Lamp
import com.teamposhan.biomed.photometer.Link

/**
 * The photometer and the phone, and whether they have found each other: a broken line and a grey
 * device without, waves while looking, a green line and the light through the tube with it.
 */
@Composable
fun DevicePicture(link: Link, modifier: Modifier = Modifier) {
    val on = link as? Link.On
    val here by animateFloatAsState(if (on != null) 1f else 0f, tween(500), label = "here")
    val beat by rememberInfiniteTransition(label = "waves").animateFloat(0f, 1f, infiniteRepeatable(tween(1_400, easing = LinearEasing), RepeatMode.Restart), label = "wave")
    val light by animateColorAsState(if (on?.state?.lamp == Lamp.YELLOW) Color(0xFFFFC800) else Color(0xFF00B878), label = "light")
    val ground = MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val said = deviceSaid(link)
    Canvas(modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = said }) {
        drawRoundRect(ground, cornerRadius = CornerRadius(28.dp.toPx()))
        val u = size.height / 170f
        val phone = Offset(size.width / 2 - 118 * u, size.height / 2)
        val device = Offset(size.width / 2 + 78 * u, size.height / 2)
        phone(phone, u, here)
        device(device, u, here, light, on?.state?.busy == true, beat)
        // Between them: found, looking, or not there.
        val a = Offset(phone.x + 40 * u, size.height / 2)
        val b = Offset(device.x - 68 * u, size.height / 2)
        when {
            on != null -> {
                drawLine(Color(0xFF1FA35B), a, b, 5 * u, StrokeCap.Round)
                val p = a + (b - a) * beat
                drawCircle(Color(0xFF1FA35B), 7 * u, p)
                drawCircle(Color.White, 3 * u, p)
            }
            link is Link.Searching -> for (i in 0..2) {
                val t = (beat + i / 3f) % 1f
                drawArc(Color(0xFFF2A100).copy(alpha = 1 - t), -45f, 90f, false, a + Offset(-34 * u * t - 6 * u, -40 * u * t), Size(68 * u * t + 12 * u, 80 * u * t), style = Stroke(4 * u, cap = StrokeCap.Round))
            }
            else -> {
                val m = (a + b) / 2f
                for (i in 0..5) if (i != 2 && i != 3) drawCircle(ink.copy(alpha = 0.5f), 3 * u, a + (b - a) * (i / 5f))
                for (s in listOf(-1f, 1f)) drawLine(Color(0xFFD93A32), m + Offset(-9 * u, -9 * u * s), m + Offset(9 * u, 9 * u * s), 5 * u, StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.phone(at: Offset, u: Float, here: Float) {
    val s = Size(56 * u, 104 * u)
    drawRoundRect(Color(0xFF26332F), at - Offset(s.width / 2, s.height / 2), s, CornerRadius(11 * u))
    drawRoundRect(Color(0xFFF4FBF8), at - Offset(s.width / 2 - 4 * u, s.height / 2 - 8 * u), Size(s.width - 8 * u, s.height - 16 * u), CornerRadius(6 * u))
    drawCircle(androidx.compose.ui.graphics.lerp(Color(0xFFD93A32), Color(0xFF1FA35B), here), 11 * u, at)
    if (here > 0.5f) {
        drawLine(Color.White, at + Offset(-5 * u, 0f), at + Offset(-1 * u, 4 * u), 2.6f * u, StrokeCap.Round)
        drawLine(Color.White, at + Offset(-1 * u, 4 * u), at + Offset(5 * u, -4 * u), 2.6f * u, StrokeCap.Round)
    } else for (s in listOf(-1f, 1f)) drawLine(Color.White, at + Offset(-4 * u, -4 * u * s), at + Offset(4 * u, 4 * u * s), 2.6f * u, StrokeCap.Round)
}

private fun DrawScope.device(at: Offset, u: Float, here: Float, light: Color, busy: Boolean, beat: Float) {
    fun mix(off: Long, on: Long) = androidx.compose.ui.graphics.lerp(Color(off), Color(on), here)
    // The box, with its lid and the window the tube stands in.
    val w = 124 * u
    val top = at.y - 34 * u
    drawRoundRect(mix(0xFFB9C2BF, 0xFF7B5BD6), Offset(at.x - w / 2, top), Size(w, 86 * u), CornerRadius(18 * u))
    drawRoundRect(mix(0xFFA5AFAC, 0xFF6546C2), Offset(at.x - w / 2, top + 66 * u), Size(w, 20 * u), CornerRadius(10 * u))
    drawRoundRect(Color(0xFF1E2624), Offset(at.x - 48 * u, top + 14 * u), Size(96 * u, 42 * u), CornerRadius(10 * u))
    // The lamp on the left, its light through the tube to the sensor on the right.
    if (here > 0) {
        val glow = here * if (busy) 0.6f + 0.4f * kotlin.math.abs(2 * beat - 1) else 0.75f
        drawRect(Brush.horizontalGradient(listOf(light.copy(alpha = glow), light.copy(alpha = glow * 0.45f)), at.x - 40 * u, at.x + 40 * u), Offset(at.x - 38 * u, top + 28 * u), Size(74 * u, 14 * u))
    }
    drawCircle(mix(0xFF56615D, 0xFFFFFFFF), 8 * u, Offset(at.x - 38 * u, top + 35 * u))
    if (here > 0) drawCircle(light.copy(alpha = here), 6 * u, Offset(at.x - 38 * u, top + 35 * u))
    drawRoundRect(mix(0xFF56615D, 0xFFD6DEDB), Offset(at.x + 32 * u, top + 26 * u), Size(11 * u, 18 * u), CornerRadius(3 * u))
    // The tube, standing out of the top.
    val tube = Offset(at.x - 11 * u, at.y - 66 * u)
    drawRoundRect(Color(0xFFFFFFFF).copy(alpha = 0.75f), tube, Size(22 * u, 86 * u), CornerRadius(11 * u))
    drawRoundRect(mix(0xFFD9D2B4, 0xFFFFD75E).copy(alpha = 0.9f), tube + Offset(3 * u, 34 * u), Size(16 * u, 49 * u), CornerRadius(8 * u))
    drawRoundRect(Color(0xFF26332F), tube + Offset(-3 * u, -4 * u), Size(28 * u, 13 * u), CornerRadius(4 * u))
    drawCircle(androidx.compose.ui.graphics.lerp(Color(0xFFD93A32), Color(0xFF35D07F), here), 5 * u, Offset(at.x + 46 * u, top + 76 * u))
}
