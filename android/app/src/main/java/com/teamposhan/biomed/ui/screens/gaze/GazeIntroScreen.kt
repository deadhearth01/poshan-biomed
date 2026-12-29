package com.teamposhan.biomed.ui.screens.gaze

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.StayCurrentLandscape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.gaze.Side
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.pageScroll
import com.teamposhan.biomed.ui.stimulus.Cued
import com.teamposhan.biomed.ui.stimulus.WatchStage
import com.teamposhan.biomed.ui.stimulus.rememberFigures

/** What the watching game is, shown by playing it rather than by describing it. */
@Composable
fun GazeIntroScreen(childId: String, childName: String, ageMonths: Float, onStart: () -> Unit) {
    val previews = remember(ageMonths) {
        buildList {
            add(R.string.gaze_act_people to Scene.Choice(Scene.Company.TOGETHER, Side.RIGHT))
            add(R.string.gaze_act_talk to Scene.Talk(Side.LEFT))
            add(R.string.gaze_act_follow to Scene.Cue(Side.RIGHT, 2))
            add(R.string.gaze_act_people to Scene.Choice(Scene.Company.ONE_CHILD, Side.LEFT))
        }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).pageScroll(), Arrangement.spacedBy(16.dp)) {
            var showing by remember { mutableIntStateOf(0) }
            Crossfade(showing, label = "preview") { i ->
                val (name, scene) = previews[i]
                Column {
                    ScenePlayer(scene, Modifier.fillMaxWidth().aspectRatio(2.1f).clip(MaterialTheme.shapes.extraLarge)) { showing = (i + 1) % previews.size }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(name), style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(stringResource(R.string.gaze_intro_body), style = MaterialTheme.typography.bodyLarge)
            PoshanCard {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Point(Icons.Filled.StayCurrentLandscape, stringResource(R.string.gaze_where))
                    if (ageMonths >= 12f) Point(Icons.Filled.RecordVoiceOver, stringResource(R.string.gaze_helper))
                    Point(Icons.Filled.Lock, stringResource(R.string.gaze_private))
                }
            }
            NameVoiceCard(childId, childName)
            Spacer(Modifier.height(4.dp))
        }
        Box(Modifier.padding(20.dp)) { PoshanPrimaryButton(stringResource(R.string.gaze_start), icon = Icons.Filled.PlayArrow, onClick = onStart) }
    }
}

@Composable
private fun Point(icon: ImageVector, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(26.dp), MaterialTheme.colorScheme.primary)
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

/** Plays one scene silently and says when it is over. */
@Composable
internal fun ScenePlayer(scene: Scene, modifier: Modifier, onEnd: () -> Unit) {
    val clock = remember(scene) { mutableLongStateOf(0L) }
    LaunchedEffect(scene) {
        val from = withFrameNanos { it }
        while (clock.longValue < scene.durationMs) withFrameNanos { clock.longValue = (it - from) / 1_000_000 }
        onEnd()
    }
    val figures by rememberFigures(small = true)
    WatchStage(Cued(scene, 0), null, figures, { clock.longValue }, modifier)
}
