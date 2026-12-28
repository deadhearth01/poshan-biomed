package com.teamposhan.biomed.ui.stimulus

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/** Small, exact building blocks of movement. All times are seconds from the start of a scene. */

internal const val TAU = (2 * PI).toFloat()

internal fun wave(t: Float, perSecond: Float, phase: Float = 0f) = sin((t * perSecond + phase) * TAU)

/** 0 before [from], 1 after [to], easing between. */
internal fun ease(t: Float, from: Float, to: Float): Float {
    val x = ((t - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

/** Overshoots a little on arrival, as living things do. */
internal fun spring(t: Float, from: Float, length: Float = 0.6f): Float {
    val x = ((t - from) / length).coerceIn(0f, 1f)
    return if (x <= 0f) 0f else if (x >= 1f) 1f else 1 - 2f.pow(-9 * x) * kotlin.math.cos(x * 7.5f)
}

internal fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun lerp(a: Offset, b: Offset, t: Float) = Offset(lerp(a.x, b.x, t), lerp(a.y, b.y, t))

/** Blinks every few seconds, not in step between characters. 1 is shut. */
internal fun blink(t: Float, seed: Int): Float {
    val period = 2.9f + seed * 0.37f
    val x = (t + seed * 0.9f) % period
    return if (x > 0.17f) 0f else 1 - abs(x / 0.085f - 1)
}

/** How open a talking mouth is: syllables at the rate people speak, never quite regular. */
internal fun chatter(t: Float): Float {
    val syllable = abs(wave(t, 2.35f)) * (0.55f + 0.45f * abs(wave(t, 0.83f, 0.2f)))
    return (syllable * 1.05f).coerceIn(0f, 1f)
}

/** The height of something thrown and caught, 0 at both ends. */
internal fun arc(x: Float) = 4 * x * (1 - x)

internal fun frac(x: Float) = x - floor(x)
