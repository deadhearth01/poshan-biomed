package com.teamposhan.biomed.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.EmojiPeople
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.rememberArtPainter
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import kotlinx.coroutines.delay

/** One language, with what this page says in it. Kept here because all three are shown at once. */
private class Tongue(val code: String, val letter: String, val name: String, val promise: String, val go: String)

private val TONGUES = listOf(
    Tongue("en", "A", "English", "Is my child growing, learning and eating well? Find out at home, step by step.", "Continue"),
    Tongue("hi", "अ", "हिन्दी", "क्या मेरा बच्चा ठीक से बढ़, सीख और खा रहा है? घर पर ही, कदम-दर-कदम जानें।", "आगे बढ़ें"),
    Tongue("te", "అ", "తెలుగు", "నా బిడ్డ బాగా ఎదుగుతోందా, నేర్చుకుంటోందా, తింటోందా? ఇంట్లోనే, ఒక్కో అడుగుగా తెలుసుకోండి.", "కొనసాగండి"),
)

/**
 * The first page. The people stand on the page itself, on a slowly turning shape in the app's own
 * colour, with a badge for each thing the app looks at. Touching a language changes the words at
 * once, so nobody has to go on to find out whether they chose right.
 */
@Composable
fun LanguageScreen(current: String, onSelect: (String) -> Unit) {
    var picked by rememberSaveable { mutableStateOf(TONGUES.firstOrNull { current.startsWith(it.code) }?.code ?: "en") }
    val tongue = TONGUES.first { it.code == picked }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val small = maxHeight < 700.dp
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Family(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Choice(tongue, compact = true, { picked = it }) { onSelect(picked) } }
            } else Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Family(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp))
                Choice(tongue, compact = small, { picked = it }) { onSelect(picked) }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun Choice(tongue: Tongue, compact: Boolean, onPick: (String) -> Unit, onGo: () -> Unit) {
    Text(
        "Poshan", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
        style = if (compact) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayMedium,
    )
    AnimatedContent(tongue, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "promise") {
        Text(
            it.promise, Modifier.fillMaxWidth(), minLines = 2, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(if (compact) 14.dp else 28.dp))
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(10.dp)) {
        for (t in TONGUES) LanguageTile(t, t.code == tongue.code, Modifier.weight(1f).height(if (compact) 84.dp else 112.dp)) { onPick(t.code) }
    }
    Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
    PoshanPrimaryButton(tongue.go, icon = Icons.AutoMirrored.Filled.ArrowForward, onClick = onGo)
}

/** The letter each script begins with is recognised faster than the name of the language. */
@Composable
private fun LanguageTile(tongue: Tongue, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    val corner by animateDpAsState(if (chosen) 40.dp else 20.dp, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "corner")
    val ground by animateColorAsState(if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh, label = "ground")
    val ink by animateColorAsState(if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, label = "ink")
    Column(
        modifier.clip(RoundedCornerShape(corner)).background(ground)
            .selectable(chosen, role = Role.RadioButton) { haptics.click(); onClick() },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text(tongue.letter, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = ink)
        Text(tongue.name, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1)
    }
}

/** What a badge says without a word: skills, looking, food, sunlight. */
private class Badge(val icon: ImageVector, val x: Float, val y: Float, val size: Dp)

private val BADGES = listOf(
    Badge(Icons.Filled.EmojiPeople, 0.05f, 0.13f, 58.dp),
    Badge(Icons.Filled.Visibility, 0.92f, 0.07f, 54.dp),
    Badge(Icons.Filled.Restaurant, 0.00f, 0.44f, 48.dp),
    Badge(Icons.Filled.WbSunny, 1.00f, 0.38f, 56.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Family(modifier: Modifier) = BoxWithConstraints(modifier, Alignment.Center) {
    // The shape may reach past the sides of the page; the people stay well inside it.
    val across = maxWidth
    val side = minOf(maxWidth * 1.12f, maxHeight)
    val colours = MaterialTheme.colorScheme
    val arrive = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrive.animateTo(1f, spring(0.62f, Spring.StiffnessLow)) }
    val turning by rememberInfiniteTransition(label = "turn").animateFloat(0f, 360f, infiniteRepeatable(tween(90_000, easing = LinearEasing)), label = "turn")

    Box(Modifier.requiredSize(side)) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { val s = 0.7f + 0.3f * arrive.value; scaleX = s; scaleY = s; alpha = arrive.value.coerceIn(0f, 1f); rotationZ = turning }
                .background(colours.primaryContainer, MaterialShapes.Cookie12Sided.toShape()),
        )
        Image(
            rememberArtPainter(R.drawable.welcome_people), contentDescription = null, contentScale = ContentScale.Fit, alignment = Alignment.BottomCenter,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = side * 0.08f).width(minOf(side * 0.84f, across)).fillMaxHeight().graphicsLayer { translationY = (1f - arrive.value) * 60.dp.toPx(); alpha = arrive.value.coerceIn(0f, 1f) },
        )
        val shapes = listOf(MaterialShapes.Cookie9Sided.toShape(), MaterialShapes.Clover4Leaf.toShape(), MaterialShapes.Cookie6Sided.toShape(), MaterialShapes.Sunny.toShape())
        val inks = listOf(colours.primary to colours.onPrimary, Color(0xFF6A5AD6) to Color.White, Color(0xFFE2603F) to Color.White, Color(0xFFF2A93B) to Color(0xFF3A2500))
        BADGES.forEachIndexed { i, b -> FloatingBadge(b, shapes[i], inks[i].first, inks[i].second, i, side, minOf(side, across)) }
    }
}

@Composable
private fun BoxScope.FloatingBadge(badge: Badge, shape: Shape, ground: Color, ink: Color, order: Int, side: Dp, across: Dp) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(260L + order * 110L); pop.animateTo(1f, spring(0.5f, Spring.StiffnessMediumLow)) }
    val drift by rememberInfiniteTransition(label = "drift").animateFloat(
        -1f, 1f, infiniteRepeatable(tween(2_600 + order * 420), RepeatMode.Reverse), label = "drift",
    )
    Box(
        Modifier.align(Alignment.TopStart).offset((side - across) / 2 + (across - badge.size) * badge.x, (side - badge.size) * badge.y).size(badge.size)
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value; translationY = drift * 5.dp.toPx() }
            .background(ground, shape),
        Alignment.Center,
    ) { Icon(badge.icon, contentDescription = null, Modifier.size(badge.size * 0.52f), ink) }
}
