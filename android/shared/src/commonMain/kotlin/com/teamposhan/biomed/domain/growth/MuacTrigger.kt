package com.teamposhan.biomed.domain.growth

import com.teamposhan.biomed.data.model.Sex

/**
 * Decides whether the arm is measured. It is asked for only when the growth charts already show
 * a child who is badly behind:
 *
 *  - weight and height are both low for the age (below -2), or
 *  - one of the charts, weight, height or weight for height, is severely low (below -3).
 *
 * Nobody else sees the arm tape. Measuring an arm well takes time and a second pair of hands,
 * and is done badly more often than anything else.
 *
 * What this costs: the arm is a sign of severe malnutrition of its own. A child can be under
 * 115 mm while the charts are only a little low, and that child is not found by this rule.
 */
object MuacTrigger {

    /** WHO age window for MUAC-based screening. */
    const val MIN_AGE_MONTHS = 6f
    /** Last completed month, inclusive: the window closes at 60. */
    const val MAX_AGE_MONTHS = 59f

    const val LOW = -2f
    const val SEVERE = -3f

    /** What the charts show, for the words that ask for the arm. */
    enum class Reason { BOTH_LOW, WEIGHT, HEIGHT, THIN }

    /** Null when the arm is not needed, or the numbers do not say yet. */
    fun reason(sex: Sex, ageMonths: Float, weightKg: Float?, heightCm: Float?): Reason? {
        if (ageMonths < MIN_AGE_MONTHS || ageMonths >= MAX_AGE_MONTHS + 1f) return null
        val z = GrowthStandards.z(sex, ageMonths, weightKg?.takeIf { it > 0f }, heightCm?.takeIf { it > 0f }, null) ?: return null
        fun Float?.under(line: Float) = this != null && this < line
        return when {
            z.weightForAge.under(LOW) && z.heightForAge.under(LOW) -> Reason.BOTH_LOW
            z.weightForAge.under(SEVERE) -> Reason.WEIGHT
            z.heightForAge.under(SEVERE) -> Reason.HEIGHT
            z.bmiForAge.under(SEVERE) -> Reason.THIN
            else -> null
        }
    }
}
