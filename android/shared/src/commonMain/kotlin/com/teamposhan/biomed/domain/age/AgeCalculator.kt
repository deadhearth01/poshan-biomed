package com.teamposhan.biomed.domain.age

import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.text.today

/**
 * Age handling for screening.
 *
 * Chronological age drives everything. For children born prematurely we also expose a
 * corrected age (age adjusted for the number of weeks early) which is the correct basis for
 * developmental screening under 24 months.
 */
object AgeCalculator {

    /** Reference gestation the correction is measured against. */
    const val FULL_TERM_WEEKS = 40

    /**
     * Below this gestation a child counts as preterm and the correction applies.
     *
     * Distinct from [FULL_TERM_WEEKS], which is only the arithmetic reference. The gate was
     * previously 40, which meant a baby born at 38 or 39 weeks — clinically term — had two
     * weeks subtracted from their age and could be scored against an easier question set.
     * 37 completed weeks is the standard definition of term.
     */
    const val PRETERM_THRESHOLD_WEEKS = 37

    /** Above this, correction is no longer applied regardless of prematurity. */
    const val CORRECTION_CEILING_MONTHS = 24f

    /** Both as days since 1970, see [today]. */
    fun chronologicalMonths(birthDay: Long, at: Long = today()): Float = (at - birthDay) / 30.4375f

    fun chronologicalMonths(child: ChildProfile, at: Long = today()): Float = chronologicalMonths(child.dateOfBirthEpochDay, at)

    /**
     * Corrected age = chronological age − weeks of prematurity.
     * Only applied when the child was born before 37 weeks and is under 24 months.
     */
    fun correctedMonths(child: ChildProfile, at: Long = today()): Float? {
        if (!child.bornPremature) return null
        val ga = child.gestationalAgeWeeks ?: return null
        if (ga >= PRETERM_THRESHOLD_WEEKS) return null
        val chrono = chronologicalMonths(child, at)
        if (chrono >= CORRECTION_CEILING_MONTHS) return null
        val weeksEarly = (FULL_TERM_WEEKS - ga).toFloat()
        val corrected = chrono - (weeksEarly * 7f / 30.4375f)
        return corrected.coerceAtLeast(0f)
    }

    /**
     * Why the correction is or is not being applied, for the child form to show.
     *
     * The prematurity switch previously looked broken because it *is* inert on its own: with
     * no gestational age entered there is nothing to subtract, so toggling it changed
     * nothing and said nothing. This returns the reason so the form can explain itself
     * instead of silently ignoring the input.
     */
    sealed interface CorrectionState {
        /** Not premature, or the switch is off. */
        data object NotApplicable : CorrectionState

        /** Switch on but no gestational age entered — the switch alone does nothing. */
        data object NeedsGestationalAge : CorrectionState

        /** Entered gestation is term; no correction is clinically warranted. */
        data class TermGestation(val weeks: Int) : CorrectionState

        /** Past the age at which correction stops being applied. */
        data object PastCeiling : CorrectionState

        /** Correction is active. */
        data class Applied(
            val weeksEarly: Int,
            val chronologicalMonths: Float,
            val correctedMonths: Float,
        ) : CorrectionState
    }

    fun correctionState(
        bornPremature: Boolean,
        gestationalAgeWeeks: Int?,
        birthDay: Long,
        at: Long = today(),
    ): CorrectionState {
        if (!bornPremature) return CorrectionState.NotApplicable
        val ga = gestationalAgeWeeks ?: return CorrectionState.NeedsGestationalAge
        if (ga >= PRETERM_THRESHOLD_WEEKS) return CorrectionState.TermGestation(ga)
        val chrono = chronologicalMonths(birthDay, at)
        if (chrono >= CORRECTION_CEILING_MONTHS) return CorrectionState.PastCeiling
        val weeksEarly = FULL_TERM_WEEKS - ga
        return CorrectionState.Applied(
            weeksEarly = weeksEarly,
            chronologicalMonths = chrono,
            correctedMonths = (chrono - weeksEarly * 7f / 30.4375f).coerceAtLeast(0f),
        )
    }

    /** Age that should be used to select the question set. */
    fun assessmentMonths(child: ChildProfile, at: Long = today()): Float =
        correctedMonths(child, at) ?: chronologicalMonths(child, at)

    /** Whole years, months and days since [birthDay], by the calendar: on a birthday the days are nought. */
    data class Age(val years: Int, val months: Int, val days: Int)

    fun ageOn(birthDay: Long, at: Long = today()): Age {
        if (at <= birthDay) return Age(0, 0, 0)
        val (y, m, d) = civil(birthDay)
        val (toY, toM, _) = civil(at)
        // The day a number of months after the birth. Born on the 31st, that is the last day of a short month.
        fun after(months: Int): Long {
            val month = y * 12 + (m - 1) + months
            val year = month.floorDiv(12)
            return epochDay(year, month.mod(12) + 1, minOf(d, lengthOf(year, month.mod(12) + 1)))
        }
        var months = (toY - y) * 12 + (toM - m)
        if (after(months) > at) months--
        return Age(months / 12, months % 12, (at - after(months)).toInt())
    }

    /** "11 months 20 days", "3 years 2 months 5 days". What is nought is left out. */
    fun say(age: Age): String = listOfNotNull(
        when (age.years) { 0 -> null; 1 -> tr("1 year"); else -> tr("{0} years", age.years) },
        when (age.months) { 0 -> null; 1 -> tr("1 month"); else -> tr("{0} months", age.months) },
        when (age.days) { 0 -> if (age.years == 0 && age.months == 0) tr("{0} days", 0) else null; 1 -> tr("1 day"); else -> tr("{0} days", age.days) },
    ).joinToString(" ")

    /** The child's age as the family counts it, from the day of birth. This is what is shown. */
    fun real(child: ChildProfile, at: Long = today()): String = say(ageOn(child.dateOfBirthEpochDay, at))

    /** The age that a child born early is compared at, counted from the day it was expected. Null for all others. */
    fun counted(child: ChildProfile, at: Long = today()): String? {
        correctedMonths(child, at) ?: return null
        return say(ageOn(child.dateOfBirthEpochDay + (FULL_TERM_WEEKS - child.gestationalAgeWeeks!!) * 7L, at))
    }

    // The calendar, for code that has no library for it on both phones.
    private fun civil(day: Long): Triple<Int, Int, Int> {
        val z = day + 719_468
        val era = z.floorDiv(146_097L)
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val month = (if (mp < 10) mp + 3 else mp - 9).toInt()
        return Triple((yoe + era * 400 + (if (month <= 2) 1 else 0)).toInt(), month, (doy - (153 * mp + 2) / 5 + 1).toInt())
    }

    private fun epochDay(year: Int, month: Int, day: Int): Long {
        val y = (if (month <= 2) year - 1 else year).toLong()
        val era = y.floorDiv(400L)
        val yoe = y - era * 400
        val doy = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
        return era * 146_097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719_468
    }

    private fun lengthOf(year: Int, month: Int): Int = when (month) {
        2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

    fun format(months: Float): String {
        if (months < 0) return "—"
        // Calendar months run up to two days short of the average month used for scoring, so a
        // child shown as "11 mo" on their first birthday is rounded up to the day they expect.
        val whole = (months + 0.07f).toInt()
        return if (whole < 24) {
            tr("{0} mo", whole)
        } else {
            val years = whole / 12
            val rem = whole % 12
            if (rem == 0) tr("{0} yr", years) else tr("{0} yr {1} mo", years, rem)
        }
    }
}
