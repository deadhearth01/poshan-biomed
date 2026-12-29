package com.teamposhan.biomed.gaze

import kotlin.math.abs

/**
 * Where the eyes are pointing right now, for the advanced view.
 *
 * The middle of the last few frames, about a sixth of a second: enough to stop the trembling
 * of single frames, short enough to keep up with the eyes. The result of the session is worked
 * out afterwards from everything that was seen, never from this.
 *
 * While there is only one thing on the screen, it is known where the eyes are, so what the
 * measurement is off by is learned there and taken away from then on. Without this the ring sat
 * well beside the target until the calibration was done, and wandered again after every shift
 * on the lap.
 */
class LiveGaze(private val screen: ScreenGeometry) {
    private val last = ArrayDeque<ReplayPoint>()
    private val off = ArrayDeque<ScreenPoint>()
    private var model: GazeModel? = null

    var at: ScreenPoint? = null
        private set

    /** False while the eyes are shut or hidden and [at] is only where they were last seen. */
    var seen = false
        private set

    /** @param target the one thing on the screen, once the eyes have had time to get there */
    fun add(frame: GazeFrame, model: GazeModel, target: ScreenPoint? = null) {
        // What the old one was off by says nothing about a new calibration.
        if (model !== this.model) { off.clear(); last.clear(); this.model = model }
        while (last.isNotEmpty() && frame.tMs - last.first().tMs > KEEP_MS) last.removeFirst()
        seen = frame.usable
        if (frame.usable) {
            val raw = screen.pointAt(model.angles(frame.features!!), frame.eyes!!)
            if (target != null) {
                val dx = raw.x - target.x
                val dy = raw.y - target.y
                // Further off than this is a child looking elsewhere.
                if (abs(dx) < 0.45 && abs(dy) < 1.0) { off += ScreenPoint(dx, dy); while (off.size > LEARN) off.removeFirst() }
            }
            val dx = if (off.size < ENOUGH) 0.0 else median(off.map { it.x })
            val dy = if (off.size < ENOUGH) 0.0 else median(off.map { it.y })
            last += ReplayPoint(frame.tMs, ScreenPoint(raw.x - dx, raw.y - dy))
            while (last.size > FRAMES) last.removeFirst()
        }
        at = if (last.isEmpty()) null else ScreenPoint(median(last.map { it.at.x }), median(last.map { it.at.y }))
    }

    companion object {
        private const val FRAMES = 5

        /** A blink and the pictures after it, so that the ring rests where it was and does not vanish. */
        private const val KEEP_MS = 900L
        private const val LEARN = 45
        private const val ENOUGH = 6

        /** The one place [scene] holds the eyes at [tMs], or null if there is none, or not yet. */
        fun target(scene: Scene?, tMs: Long): ScreenPoint? = when (scene) {
            is Scene.Point -> scene.at.takeIf { tMs > 800 }
            is Scene.Glide -> if (tMs > 800) scene.at(tMs - 160) else null
            is Scene.Getter -> ScreenPoint(0.5, 0.5).takeIf { tMs > 700 }
            else -> null
        }
    }
}
