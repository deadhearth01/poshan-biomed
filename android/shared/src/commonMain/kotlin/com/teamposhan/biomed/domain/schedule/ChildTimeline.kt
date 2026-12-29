package com.teamposhan.biomed.domain.schedule

import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.SessionStatus

/** Where one of the twelve checks stands for one child. */
enum class CheckState {
    /** Done at its age. */
    DONE,

    /** Begun and not finished. */
    STARTED,

    /** The one to do now. There is never more than one. */
    NOW,

    /**
     * Its age has gone by without it, and nothing is lost: every check also asks what the
     * earlier ones would have asked. It is part of the one to do now.
     */
    WITH_NOW,

    /** Its age had gone by, and a later check has asked its questions since. */
    CAUGHT_UP,

    /** Still to come. */
    AHEAD,
}

/** @property months the age it belongs to */
class Check(val months: Int, val label: String, val focus: String, val state: CheckState, val visit: AssessmentSession?)

/**
 * The twelve checks from two months to five years, and every visit that was made.
 *
 * A child who comes for the first time at fourteen months has missed five of them. Shown as five
 * things overdue, that is a page of reproaches for something one visit puts right.
 *
 * @property extra visits that belong to none of the twelve, newest first
 */
class ChildTimeline(val checks: List<Check>, val extra: List<AssessmentSession>) {
    val now: Check? get() = checks.firstOrNull { it.state == CheckState.STARTED } ?: checks.firstOrNull { it.state == CheckState.NOW }
    val next: Check? get() = checks.firstOrNull { it.state == CheckState.AHEAD }

    /** Those that were done, and those a later one made up for. */
    val settled: Int get() = checks.count { it.state == CheckState.DONE || it.state == CheckState.CAUGHT_UP }

    companion object {
        /** A check can be made this much before its age. */
        private const val EARLY_MONTHS = 0.5f

        fun of(ageMonths: Float, sessions: List<AssessmentSession>): ChildTimeline {
            val planned = AssessmentSchedule.timeline(ageMonths, sessions)
            val finished = sessions.filter { it.status == SessionStatus.COMPLETED }
            val current = planned.lastOrNull { it.ageMonths - EARLY_MONTHS <= ageMonths }?.ageMonths
            // One visit can answer for two checks. It is shown at the later one, whose age it is nearer to.
            val shownAt = planned.filter { it.sessionId != null }.associate { it.sessionId to it.ageMonths }
            val checks = planned.map { plan ->
                val visit = sessions.firstOrNull { it.id == plan.sessionId && shownAt[it.id] == plan.ageMonths }
                val madeUp = finished.any { it.ageMonthsAtAssessment >= plan.ageMonths - EARLY_MONTHS }
                val state = when {
                    plan.status == VisitStatus.COMPLETED -> CheckState.DONE
                    plan.ageMonths - EARLY_MONTHS > ageMonths -> CheckState.AHEAD
                    madeUp -> CheckState.CAUGHT_UP
                    plan.ageMonths == current -> if (plan.status == VisitStatus.IN_PROGRESS) CheckState.STARTED else CheckState.NOW
                    else -> CheckState.WITH_NOW
                }
                Check(plan.ageMonths, plan.label, plan.focus, state, visit)
            }
            val shown = checks.mapNotNull { it.visit?.id }.toSet()
            return ChildTimeline(checks, sessions.filter { it.id !in shown }.sortedByDescending { it.startedAt })
        }
    }
}
