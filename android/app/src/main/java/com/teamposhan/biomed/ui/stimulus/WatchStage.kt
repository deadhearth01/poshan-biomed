package com.teamposhan.biomed.ui.stimulus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.zIndex
import com.teamposhan.biomed.gaze.Scene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A scene and its number in the session, which tells a repeat from the first time. */
data class Cued(val scene: Scene, val number: Int)

/** The loose figures, read from the app once and off the drawing thread. */
@Composable
fun rememberFigures(small: Boolean = false): State<Figures?> {
    val context = LocalContext.current.applicationContext
    return produceState<Figures?>(null) { value = withContext(Dispatchers.IO) { Figures.load(context, small) } }
}

/**
 * Where a scene is seen: as a film if there is one, of loose figures if it needs to move by the
 * clock, and drawn if this phone can do neither.
 *
 * @param now the scene that is on. Read here, and so a change of scene is all that recomposes.
 * @param next made ready out of sight, so that it begins without a gap
 * @param over drawn on top, for the adult
 */
@Composable
fun WatchStage(now: Cued?, next: Cued?, figures: Figures?, clock: () -> Long, modifier: Modifier = Modifier, over: DrawScope.() -> Unit = {}) {
    val shown = remember { mutableStateMapOf<Int, Boolean>() }
    BoxWithConstraints(modifier.clipToBounds().background(Color(0xFFBFE3F5)), Alignment.Center) {
        val whole = maxWidth / maxHeight >= NARROWEST
        val fit = if (whole) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(NARROWEST)
        if (!whole && figures != null) Canvas(Modifier.fillMaxSize()) { with(figures) { meadow() } }
        Box(fit.clipToBounds()) {
            for (cued in listOfNotNull(next, now).distinctBy { it.number }) {
                val film = filmOf(cued.scene) ?: continue
                if (shown[cued.number] == false) continue
                val on = cued.number == now?.number && cued.scene == now.scene
                key(cued.number) {
                    FilmView(film, { if (on) clock() else -1 }, Modifier.fillMaxSize().zIndex(if (on) 1f else 0f), { shown[cued.number] = true }, { shown[cued.number] = false })
                }
            }
            Canvas(Modifier.fillMaxSize().zIndex(2f)) {
                val scene = now?.scene
                val hasFilm = scene != null && filmOf(scene) != null
                when {
                    scene == null -> if (figures != null) with(figures) { meadow() } else drawScene(null, 0)
                    hasFilm && shown[now.number] == true -> Unit
                    // Not ready yet: the meadow, for as long as it takes.
                    hasFilm && shown[now.number] == null && figures != null && clock() < WAIT_MS -> with(figures) { meadow() }
                    hasFilm -> drawScene(scene, clock())
                    figures == null || !with(figures) { scene(scene, clock()) } -> drawScene(scene, clock())
                }
                over()
            }
        }
    }
}

/** A film that has not begun by now will not: then the scene is drawn. */
private const val WAIT_MS = 900L
