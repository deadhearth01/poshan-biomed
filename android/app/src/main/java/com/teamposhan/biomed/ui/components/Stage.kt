@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlinx.coroutines.delay

// The pictures of the first pages: people without a frame, on one big turning shape in the
// app's own colours, with small badges floating round them.

/** What a badge says without a word. [x] and [y] run from 0 to 1 across the picture. */
class Badge(val icon: ImageVector, val x: Float, val y: Float, val size: Dp, val shape: RoundedPolygon, val ground: Color, val ink: Color)

/** Slow enough to be felt rather than seen: one turn in a minute and a half. */
@Composable
fun rememberTurn(): State<Float> =
    rememberInfiniteTransition(label = "turn").animateFloat(0f, 360f, infiniteRepeatable(tween(90_000, easing = LinearEasing)), label = "turn")

/**
 * The big shape behind a row of pictures. It becomes the next picture's shape and colour as the
 * finger moves.
 *
 * @param at which picture is in front; 1.5 is halfway between the second and the third
 */
@Composable
fun MorphingGround(shapes: List<RoundedPolygon>, colours: List<Color>, at: () -> Float, modifier: Modifier) {
    val morphs = remember(shapes) { shapes.zipWithNext { a, b -> Morph(a, b) } }
    val path = remember { Path() }
    val turn = rememberTurn()
    // Turned as a layer, so that the shape itself is worked out only while the finger moves.
    Box(
        modifier.graphicsLayer { rotationZ = turn.value }.drawBehind {
            val here = at().coerceIn(0f, morphs.size.toFloat())
            val i = here.toInt().coerceAtMost(morphs.lastIndex)
            path.rewind()
            morphs[i].toPath(here - i, path)
            scale(size.width, size.height, Offset.Zero) { drawPath(path, lerp(colours[i], colours[i + 1], here - i)) }
        },
    )
}

/**
 * The people and their badges.
 *
 * @param side the height and width of the big shape behind them
 * @param across the width they have to stay inside
 * @param here whether this picture is the one being looked at; its badges pop up when it is
 * @param rise 0 to 1: how far the people have come up into place
 * @param off how far this picture is from the middle, in pages; the badges run ahead of it
 */
@Composable
fun Figures(
    @DrawableRes art: Int,
    badges: List<Badge>,
    side: Dp,
    across: Dp,
    here: Boolean = true,
    share: Float = 0.84f,
    rise: () -> Float = { 1f },
    off: () -> Float = { 0f },
) = Box(Modifier.requiredSize(side)) {
    Image(
        rememberArtPainter(art), contentDescription = null, contentScale = ContentScale.Fit, alignment = Alignment.BottomCenter,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = side * 0.08f).width(minOf(side * share, across)).fillMaxHeight()
            .graphicsLayer { translationY = (1f - rise()) * 60.dp.toPx(); alpha = rise().coerceIn(0f, 1f) },
    )
    badges.forEachIndexed { i, badge -> FloatingBadge(badge, i, side, minOf(side, across), here, off) }
}

@Composable
private fun BoxScope.FloatingBadge(badge: Badge, order: Int, side: Dp, across: Dp, here: Boolean, off: () -> Float) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(here) {
        if (here) { delay(200L + order * 100L); pop.animateTo(1f, spring(0.5f, Spring.StiffnessMediumLow)) } else pop.animateTo(0f, tween(160))
    }
    val drift by rememberInfiniteTransition(label = "drift").animateFloat(
        -1f, 1f, infiniteRepeatable(tween(2_600 + order * 420), RepeatMode.Reverse), label = "drift",
    )
    Box(
        Modifier.align(Alignment.TopStart).offset((side - across) / 2 + (across - badge.size) * badge.x, (side - badge.size) * badge.y).size(badge.size)
            .graphicsLayer {
                scaleX = pop.value; scaleY = pop.value
                translationY = drift * 5.dp.toPx()
                translationX = -off() * (28 + order * 22).dp.toPx()
            }
            .background(badge.ground, badge.shape.toShape()),
        Alignment.Center,
    ) { Icon(badge.icon, contentDescription = null, Modifier.size(badge.size * 0.52f), badge.ink) }
}
