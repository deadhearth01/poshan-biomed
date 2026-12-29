package com.teamposhan.biomed.domain.attention

import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.text.tr

/**
 * The watching game in points out of 100, each part for itself and all together.
 *
 * A way to compare one visit with the next, and never a diagnosis. Where a study gives a line
 * below which a check is worthwhile, that line sits at 40 points; what most children of the
 * studied ages do sits at about 80. Between them the points rise evenly. Whether to ask for a
 * check is decided in [Reading], from the measurements themselves and not from the points.
 */
object GameScore {
    class Part(val topic: String, val name: String, val points: Int)
    class Score(val points: Int, val parts: List<Part>)

    /** Null when fewer than three parts could be measured: one or two say too little for a total. */
    fun of(a: AttentionResult): Score? {
        if (!a.calibrated || a.advancedView || GazeSummary.outcome(a) == Reading.Outcome.NOT_ENOUGH) return null
        val parts = listOfNotNull(
            a.peopleShare?.let { Part("PEOPLE", tr("Likes to look at children"), line(it, 0f to 0, 1 - Reading.PATTERN_SHARE.toFloat() to 40, 0.62f to 82, 1f to 100)) },
            a.speakerShare?.let { Part("TALKERS", tr("Looks at who is talking"), line(it, 0f to 0, 0.5f to 40, 0.65f to 82, 1f to 100)) },
            share(a.cuesFollowed, a.cuesSeen, 3)?.let { Part("FOLLOWING", tr("Looks where a friend looks"), line(it, 0f to 10, 0.34f to 45, 0.67f to 82, 1f to 100)) },
            share(a.namesAnswered, a.namesCalled, 2)?.let { Part("NAME", tr("Turns to their name"), line(it, 0f to 20, 0.34f to 65, 0.67f to 88, 1f to 100)) },
            a.disengagementRatio?.let { Part("NEW", tr("Notices something new"), line(it, 0f to 10, 0.5f to 60, 0.75f to 82, 1f to 100)) },
            a.onScreenRatio.takeIf { it > 0 }?.let { Part("WATCHING", tr("Keeps watching"), line(it, 0f to 0, 0.5f to 40, 0.8f to 82, 1f to 100)) },
        )
        return if (parts.size < 3) null else Score((parts.sumOf { it.points } + parts.size / 2) / parts.size, parts)
    }

    private fun share(count: Int, of: Int, enough: Int) = if (of < enough) null else count.toFloat() / of

    private fun line(x: Float, vararg at: Pair<Float, Int>): Int {
        val i = at.indexOfLast { x >= it.first }.coerceIn(0, at.size - 2)
        val (x0, y0) = at[i]
        val (x1, y1) = at[i + 1]
        return (y0 + (y1 - y0) * ((x - x0) / (x1 - x0)).coerceIn(0f, 1f) + 0.5f).toInt()
    }
}
