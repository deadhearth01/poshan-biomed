package com.teamposhan.biomed.domain.growth

import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.text.epochDayOf
import com.teamposhan.biomed.text.today

/**
 * Every weight and height of a child, wherever it was written down: when the child was added, at
 * a check, or on its own with the plus button, also for a day in the past.
 *
 * Everything that shows or needs a weight reads it from here, so it is asked once and is the
 * same on every page.
 */
object GrowthLog {
    /** @param single added on its own, and can be removed again */
    data class Entry(val day: Long, val weightKg: Float?, val heightCm: Float?, val muacMm: Float?, val single: Boolean = false)

    /** Younger than this many days, a measurement still counts as today's. */
    const val FRESH_DAYS = 7

    /** Oldest first, one for each day; of two on the same day the later number counts. */
    fun of(child: ChildProfile, sessions: List<AssessmentSession>): List<Entry> {
        val all = buildList {
            add(Entry(epochDayOf(child.createdAt), child.baselineWeightKg, child.baselineHeightCm, child.baselineMuacMm))
            sessions.sortedBy { it.startedAt }.forEach { s -> s.growth?.let { add(Entry(epochDayOf(it.dateMillis), it.weightKg, it.heightCm, it.muacMm)) } }
            child.measurements.sortedBy { it.addedAt }.forEach { add(Entry(it.day, it.weightKg, it.heightCm, it.muacMm, single = true)) }
        }
        return all.filter { it.weightKg != null || it.heightCm != null || it.muacMm != null }
            .groupBy { it.day }.toList().sortedBy { it.first }
            .map { (day, same) -> Entry(day, same.mapNotNull { it.weightKg }.lastOrNull(), same.mapNotNull { it.heightCm }.lastOrNull(), same.mapNotNull { it.muacMm }.lastOrNull(), same.any { it.single }) }
    }

    /** The last one with a weight or a height. */
    fun latest(child: ChildProfile, sessions: List<AssessmentSession>): Entry? = of(child, sessions).lastOrNull { it.weightKg != null || it.heightCm != null }

    /** The last one, if it is young enough not to measure again. */
    fun fresh(child: ChildProfile, sessions: List<AssessmentSession>, at: Long = today()): Entry? = latest(child, sessions)?.takeIf { at - it.day in 0..FRESH_DAYS }
}
