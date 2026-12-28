package com.teamposhan.biomed.gaze

/**
 * Where the child is looking right now, for an adult checking that the tracking works.
 *
 * The middle of the last few frames, about a sixth of a second: enough to stop the trembling
 * of single frames, short enough to keep up with the eyes. The result of the session is worked
 * out afterwards from everything that was seen, never from this.
 */
class LiveGaze(private val screen: ScreenGeometry) {
    private val last = ArrayDeque<ReplayPoint>()

    var at: ScreenPoint? = null
        private set

    fun add(frame: GazeFrame, model: GazeModel) {
        while (last.isNotEmpty() && frame.tMs - last.first().tMs > KEEP_MS) last.removeFirst()
        if (frame.usable) {
            last += ReplayPoint(frame.tMs, screen.pointAt(model.angles(frame.features!!), frame.eyes!!))
            while (last.size > FRAMES) last.removeFirst()
        }
        at = if (last.isEmpty()) null else ScreenPoint(median(last.map { it.at.x }), median(last.map { it.at.y }))
    }

    private companion object {
        const val FRAMES = 5
        const val KEEP_MS = 300L
    }
}
