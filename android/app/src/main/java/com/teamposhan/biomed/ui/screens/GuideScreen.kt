@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.screens

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.teamposhan.biomed.R
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Badge
import com.teamposhan.biomed.ui.components.Figures
import com.teamposhan.biomed.ui.components.MorphingGround
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PrefetchArt
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlinx.coroutines.launch

/** One thing to know about the app: a picture, a few words, and the ground they stand on. */
private class Slide(
    @DrawableRes val art: Int,
    val title: String,
    val body: String,
    val shape: RoundedPolygon,
    val ground: Color,
    val badges: List<Badge>,
)

/** Loaded while the page before is read, so that nobody arrives before the people do. */
internal val GUIDE_ART = arrayOf<Int?>(R.drawable.guide_skills, R.drawable.guide_eyes, R.drawable.guide_food, R.drawable.guide_offline, R.drawable.guide_doctor)

/** Two short lines are read in half of this, also by someone who reads slowly. */
private const val READING_MS = 6_000

@Composable
private fun slides(): List<Slide> {
    val c = MaterialTheme.colorScheme
    return listOf(
        Slide(
            R.drawable.guide_skills, stringResource(R.string.guide_categories_title), stringResource(R.string.guide_categories_body),
            MaterialShapes.Cookie9Sided, c.primaryContainer,
            listOf(
                Badge(Icons.AutoMirrored.Filled.DirectionsRun, 0.03f, 0.20f, 54.dp, MaterialShapes.Cookie9Sided, c.primary, c.onPrimary),
                Badge(Icons.Filled.PanTool, 0.26f, 0.03f, 48.dp, MaterialShapes.Clover4Leaf, Marigold, MarigoldInk),
                Badge(Icons.Filled.RecordVoiceOver, 0.52f, 0.00f, 48.dp, MaterialShapes.Cookie6Sided, Violet, Color.White),
                Badge(Icons.Filled.Groups, 0.80f, 0.06f, 52.dp, MaterialShapes.Cookie7Sided, Sky, Color.White),
                Badge(Icons.Filled.Restaurant, 0.99f, 0.25f, 48.dp, MaterialShapes.Cookie6Sided, Coral, Color.White),
            ),
        ),
        Slide(
            R.drawable.guide_eyes, tr("The watching game"), tr("Your child watches short cartoons. The camera sees where they look. No photo or video is kept."),
            MaterialShapes.Clover8Leaf, ground(0xFFDDD8FA, 0xFF2F2A5E),
            listOf(
                Badge(Icons.Filled.Visibility, 0.03f, 0.15f, 58.dp, MaterialShapes.Clover4Leaf, Violet, Color.White),
                Badge(Icons.Filled.MusicNote, 0.86f, 0.05f, 50.dp, MaterialShapes.Cookie6Sided, Coral, Color.White),
                Badge(Icons.Filled.Star, 0.99f, 0.60f, 46.dp, MaterialShapes.Sunny, Marigold, MarigoldInk),
            ),
        ),
        Slide(
            R.drawable.guide_food, tr("Growth, food and vaccines"), tr("Weight, height, food, vitamin D drops and vaccine dates, all in one place."),
            MaterialShapes.Cookie12Sided, ground(0xFFFFD9CC, 0xFF54291C),
            listOf(
                Badge(Icons.AutoMirrored.Filled.ShowChart, 0.05f, 0.14f, 58.dp, MaterialShapes.Cookie9Sided, c.primary, c.onPrimary),
                Badge(Icons.Filled.Vaccines, 0.93f, 0.13f, 54.dp, MaterialShapes.Cookie7Sided, Sky, Color.White),
                Badge(Icons.Filled.WaterDrop, 0.50f, 0.03f, 48.dp, MaterialShapes.Sunny, Marigold, MarigoldInk),
            ),
        ),
        Slide(
            R.drawable.guide_offline, stringResource(R.string.guide_offline_title), stringResource(R.string.guide_offline_body),
            MaterialShapes.Flower, ground(0xFFCDE6F7, 0xFF143C54),
            listOf(
                Badge(Icons.Filled.CloudOff, 0.06f, 0.12f, 58.dp, MaterialShapes.Cookie9Sided, Sky, Color.White),
                Badge(Icons.Filled.Lock, 0.94f, 0.10f, 52.dp, MaterialShapes.Cookie7Sided, c.primary, c.onPrimary),
                Badge(Icons.Filled.PhoneAndroid, 0.50f, 0.03f, 46.dp, MaterialShapes.Cookie6Sided, Violet, Color.White),
            ),
        ),
        Slide(
            R.drawable.guide_doctor, stringResource(R.string.guide_screening_title), stringResource(R.string.guide_screening_body),
            MaterialShapes.Cookie12Sided, ground(0xFFFFE2B0, 0xFF4A3510),
            listOf(
                Badge(Icons.Filled.MedicalServices, 0.05f, 0.12f, 58.dp, MaterialShapes.Cookie9Sided, Coral, Color.White),
                Badge(Icons.Filled.Description, 0.94f, 0.12f, 52.dp, MaterialShapes.Cookie7Sided, c.primary, c.onPrimary),
                Badge(Icons.Filled.Favorite, 1.00f, 0.42f, 44.dp, MaterialShapes.Cookie6Sided, Violet, Color.White),
            ),
        ),
    )
}

/**
 * How the app works, one thing at a time. The pages turn by themselves, and also under a finger
 * or with the button; the last one stays.
 */
@Composable
fun GuideScreen(onBack: () -> Unit = {}, onContinue: () -> Unit) {
    val slides = slides()
    PrefetchArt(*GUIDE_ART, R.drawable.login_number)
    val pages = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    fun turn(to: Int) = scope.launch { pages.animateScrollToPage(to, animationSpec = tween(620, easing = FastOutSlowInEasing)) }
    // Once somebody turns the pages by hand they are looking for something: no more pushing on.
    var byHand by rememberSaveable { mutableStateOf(false) }
    val touch = remember { MutableInteractionSource() }
    val held = pages.interactionSource.collectIsDraggedAsState().value or touch.collectIsDraggedAsState().value
    LaunchedEffect(held) { if (held) byHand = true }
    val read = readingTime(pages, still = byHand) { turn(it) }
    fun back() { if (pages.currentPage > 0) { byHand = true; turn(pages.currentPage - 1) } else onBack() }
    BackHandler(pages.currentPage > 0) { back() }
    val at = { pages.currentPage + pages.currentPageOffsetFraction }
    val last = pages.currentPage == slides.lastIndex

    // The words can be swiped as well as the picture. Not the buttons: while a page turns, whatever
    // can be swiped takes the first touch for itself.
    val swipe = Modifier.scrollable(
        pages, Orientation.Horizontal, interactionSource = touch, flingBehavior = PagerDefaults.flingBehavior(pages),
        reverseDirection = LocalLayoutDirection.current == LayoutDirection.Ltr,
    )
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val half = maxHeight * 0.5f
            val button = @Composable {
                PoshanPrimaryButton(if (last) tr("Get started") else tr("Next"), icon = if (last) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward) {
                    if (last) onContinue() else turn((pages.targetPage + 1).coerceAtMost(slides.lastIndex))
                }
            }
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Pictures(slides, pages, at, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight().padding(end = 24.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    TopRow(::back, onContinue.takeUnless { last })
                    Words(slides, pages, at, Modifier.weight(1f).then(swipe).verticalScroll(rememberScrollState()))
                    Progress(slides.size, pages.currentPage, read)
                    Spacer(Modifier.height(12.dp))
                    button()
                }
            } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                TopRow(::back, onContinue.takeUnless { last })
                Pictures(slides, pages, at, Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                // Never more than half the page, however large the letters are set.
                Words(slides, pages, at, Modifier.heightIn(max = half).then(swipe).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp))
                Spacer(Modifier.height(20.dp))
                Progress(slides.size, pages.currentPage, read)
                Box(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 20.dp)) { button() }
            }
        }
    }
}

/**
 * How much of the reading time of the page in front has gone, 0 to 1; [onTurn] is called when it
 * is up. It leaves the pages alone when they are turned by hand ([still]), read aloud, or when
 * movement is turned off on the phone.
 */
@Composable
private fun readingTime(pages: PagerState, still: Boolean, onTurn: (Int) -> Unit): () -> Float {
    val context = LocalContext.current
    var gone by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(pages.targetPage, still) {
        gone = 0f
        val access = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val quiet = still || coroutineContext[MotionDurationScale]?.scaleFactor == 0f || access?.isTouchExplorationEnabled == true
        if (quiet || pages.targetPage == pages.pageCount - 1) { gone = 1f; return@LaunchedEffect }
        var from = -1L
        while (gone < 1f) withInfiniteAnimationFrameMillis { now ->
            if (from < 0) from = now
            gone = ((now - from) / READING_MS.toFloat()).coerceAtMost(1f)
        }
        onTurn(pages.targetPage + 1)
    }
    return { gone }
}

@Composable
internal fun TopRow(onBack: () -> Unit, onSkip: (() -> Unit)?) {
    val haptics = rememberAppHaptics()
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { haptics.tick(); onBack() }, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back")) }
        if (onSkip != null) TextButton(onClick = { haptics.tick(); onSkip() }) { Text(tr("Skip"), style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun Pictures(slides: List<Slide>, pages: PagerState, at: () -> Float, modifier: Modifier) = BoxWithConstraints(modifier, Alignment.Center) {
    val across = maxWidth - 24.dp
    val side = minOf(maxWidth * 1.14f, maxHeight)
    MorphingGround(remember { slides.map { it.shape } }, slides.map { it.ground }, at, Modifier.requiredSize(side))
    HorizontalPager(pages, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { i ->
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Figures(slides[i].art, slides[i].badges, side, across, here = pages.currentPage == i, off = { at() - i })
        }
    }
}

/** All of them are laid out, so that the page is as tall for the shortest as for the longest. */
@Composable
private fun Words(slides: List<Slide>, pages: PagerState, at: () -> Float, modifier: Modifier) = Box(modifier.fillMaxWidth(), Alignment.TopCenter) {
    slides.forEachIndexed { i, slide ->
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer { val off = i - at(); alpha = (1f - abs(off) * 1.8f).coerceIn(0f, 1f); translationX = off * 24.dp.toPx() }
                .then(if (i == pages.currentPage) Modifier else Modifier.clearAndSetSemantics { }),
            Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
        ) {
            Text(slide.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
            Text(slide.body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** A dot for each page. The one in front is a bar that fills while there is time to read. */
@Composable
private fun Progress(count: Int, current: Int, read: () -> Float) = Row(Modifier.clearAndSetSemantics { }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    repeat(count) { i ->
        val width by animateDpAsState(if (i == current) 40.dp else 8.dp, label = "dot")
        val ground by animateColorAsState(if (i < current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "dot colour")
        val full = MaterialTheme.colorScheme.primary
        Box(
            Modifier.width(width).height(8.dp).clip(CircleShape).background(ground)
                .drawBehind { if (i == current) drawRoundRect(full, size = Size(size.width * read(), size.height), cornerRadius = CornerRadius(size.height / 2)) },
        )
    }
}
