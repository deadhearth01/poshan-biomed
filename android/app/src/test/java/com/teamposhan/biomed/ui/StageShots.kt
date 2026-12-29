package com.teamposhan.biomed.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.ui.stimulus.drawScene

internal fun shootFigures(figures: com.teamposhan.biomed.ui.stimulus.Figures, scene: Scene, tMs: Long, w: Int, h: Int): Bitmap {
    val image = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) { check(with(figures) { scene(scene, tMs) }) }
    return image.asAndroidBitmap()
}

internal fun shootScene(scene: Scene, tMs: Long, w: Int, h: Int): Bitmap {
    val image = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) { drawScene(scene, tMs) }
    return image.asAndroidBitmap()
}
