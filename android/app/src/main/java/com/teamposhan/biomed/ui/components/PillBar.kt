package com.teamposhan.biomed.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest

data class NavItem(val route: String, val label: String, val icon: ImageVector)

/** What a page has to leave free at its foot for the bar. */
val BarRoom = 88.dp

/**
 * The tabs, on a pill that floats over the foot of the page.
 *
 * Touch a tab, or hold the bar and slide: the bright part follows the finger with a tick at each
 * tab, and the page opens where the finger is lifted.
 *
 * @param selected the open tab, or -1 on a page that is none of them; the bar then slides away
 */
@Composable
fun PillBar(items: List<NavItem>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    var open by remember { mutableIntStateOf(selected.coerceAtLeast(0)) }
    if (selected >= 0) open = selected
    AnimatedVisibility(selected >= 0, modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        val haptics = rememberAppHaptics()
        val choose by rememberUpdatedState(onSelect)
        val at = remember { Animatable(open.toFloat()) }
        // Where the finger is, in tabs; null when nobody is touching.
        var finger by remember { mutableStateOf<Float?>(null) }
        var goal by remember { mutableFloatStateOf(open.toFloat()) }
        LaunchedEffect(open) { goal = open.toFloat() }
        LaunchedEffect(Unit) {
            // Following is quick, coming to rest is soft.
            snapshotFlow { finger to goal }.collectLatest { (touch, rest) ->
                if (touch != null) at.animateTo(touch, spring(1f, 1_800f)) else at.animateTo(rest, spring(0.68f, 420f))
            }
        }
        val grown by animateFloatAsState(if (finger != null) 1f else 0f, spring(0.6f, 500f), label = "held")
        val c = MaterialTheme.colorScheme

        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 10.dp), Alignment.Center) {
            BoxWithConstraints(
                Modifier.widthIn(max = 440.dp).fillMaxWidth().height(68.dp)
                    .graphicsLayer { val s = 1f + 0.02f * grown; scaleX = s; scaleY = s }
                    .shadow(10.dp, CircleShape).background(c.surfaceContainerHighest, CircleShape).padding(6.dp).selectableGroup()
                    .pointerInput(items.size) {
                        val one = size.width / items.size.toFloat()
                        fun under(x: Float) = (x / one - 0.5f).coerceIn(0f, items.size - 1f)
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var place = under(down.position.x)
                            var tab = place.roundToInt()
                            // A touch means the tab; only a slide means the place under the finger.
                            finger = tab.toFloat()
                            haptics.tick()
                            var slid = false
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) { change.consume(); goal = tab.toFloat(); finger = null; if (tab != open) choose(tab); break }
                                if (!slid && abs(change.position.x - down.position.x) > viewConfiguration.touchSlop) slid = true
                                if (slid) {
                                    change.consume()
                                    place = under(change.position.x)
                                    finger = place
                                    if (place.roundToInt() != tab) { tab = place.roundToInt(); haptics.tick() }
                                }
                            }
                            // The touch was taken away, by a call for example.
                            if (finger != null) { finger = null; goal = open.toFloat() }
                        }
                    },
            ) {
                val one = maxWidth / items.size
                Box(
                    Modifier.width(one).fillMaxHeight().graphicsLayer { translationX = at.value * one.toPx(); val s = 1f + 0.05f * grown; scaleX = s; scaleY = s }
                        .background(c.primary, CircleShape),
                )
                Row(Modifier.fillMaxSize()) {
                    items.forEachIndexed { i, item ->
                        val isOpen = i == open
                        val lit = (1f - abs(at.value - i)).coerceIn(0f, 1f)
                        val ink = lerp(c.onSurfaceVariant, c.onPrimary, lit)
                        Column(
                            Modifier.width(one).fillMaxHeight().clearAndSetSemantics {
                                contentDescription = item.label; role = Role.Tab; this.selected = isOpen
                                onClick { choose(i); true }
                            },
                            Arrangement.Center, Alignment.CenterHorizontally,
                        ) {
                            Icon(item.icon, contentDescription = null, Modifier.size(24.dp).graphicsLayer { val s = 1f + 0.12f * lit; scaleX = s; scaleY = s }, ink)
                            Text(item.label, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
