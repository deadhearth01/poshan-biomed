package com.teamposhan.biomed.domain.growth

import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.text.tr

/**
 * Turns what was typed into a measurement, and catches slips before they are scored.
 *
 * Every growth result rests on these three numbers. A comma for a decimal point used to be
 * discarded without a word, and an arm circumference typed in centimetres — the unit printed
 * on most tapes — was read as millimetres, which makes any child look severely malnourished.
 */
object MeasurementInput {

    /**
     * @param blocking true when the number cannot be a real child. Otherwise it is only
     *   unusual: a severely ill child must still be recordable, so it is questioned and kept.
     */
    data class Problem(val message: String, val blocking: Boolean)

    /** Accepts a comma or a point, surrounding spaces, and Hindi or Telugu digits. */
    fun number(text: String): Float? {
        val ascii = buildString {
            text.trim().forEach { c ->
                val digit = c.digitToIntOrNull()
                when {
                    digit != null -> append(digit)
                    c == ',' || c == '.' -> append('.')
                    else -> return null
                }
            }
        }
        return ascii.toFloatOrNull()?.takeIf { it > 0f }
    }

    /** Arm circumference in millimetres. No arm is under 30 mm, so a smaller number is centimetres. */
    fun muacMm(text: String): Float? = number(text)?.let { if (it < 30f) it * 10f else it }

    fun weightProblem(kg: Float?, ageMonths: Float, sex: Sex = Sex.OTHER): Problem? = check(
        kg, 0.5f, 60f, "kg", GrowthStandards.Metric.WEIGHT_FOR_AGE, ageMonths, sex, low = -6f, high = 5f,
    )

    fun heightProblem(cm: Float?, ageMonths: Float, sex: Sex = Sex.OTHER): Problem? = check(
        cm, 25f, 150f, "cm", GrowthStandards.Metric.LENGTH_FOR_AGE, ageMonths, sex, low = -6f, high = 6f,
    )

    fun muacProblem(mm: Float?): Problem? = when {
        mm == null || mm in 60f..250f -> null
        else -> Problem(tr("This arm measurement is not possible. Please measure again."), blocking = true)
    }

    /** [low] and [high] are the z-scores beyond which the WHO asks for a repeat measurement. */
    private fun check(
        value: Float?, min: Float, max: Float, unit: String,
        metric: GrowthStandards.Metric, ageMonths: Float, sex: Sex, low: Float, high: Float,
    ): Problem? {
        if (value == null) return null
        if (value < min || value > max) {
            return Problem(tr("This cannot be right for a child. Check the number and that it is in {0}.", unit), blocking = true)
        }
        val z = GrowthStandards.zFor(metric, sex, ageMonths, value)
        return if (z < low || z > high) {
            Problem(tr("Very unusual for this age. Please measure once more to be sure."), blocking = false)
        } else {
            null
        }
    }
}
