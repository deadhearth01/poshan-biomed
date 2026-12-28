package com.teamposhan.biomed.domain.growth

import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.GrowthFinding
import com.teamposhan.biomed.data.model.GrowthZ
import com.teamposhan.biomed.data.model.MuacBand

/**
 * WHO z-score and MUAC interpretation, following the standard cut-offs used by India's
 * ICDS / Poshan Abhiyaan community screening.
 *
 * Weight-for-age  : < -3 SD severe underweight, < -2 SD underweight, > +2 SD high weight
 * Length/height   : < -3 SD severe stunting, < -2 SD stunting, -2..-1 SD monitor, > +2 SD tall
 * BMI-for-age     : > +3 SD obesity, > +2 SD overweight, +1..+2 SD at risk, < -2 SD wasting
 * MUAC (6-59 mo)  : < 115 mm SAM, 115-125 mm MAM, >= 125 mm normal
 *
 * The upper BMI limits are the WHO's for children under five (de Onis 2010,
 * doi:10.3945/ajcn.2010.29786). The +1 and +1.645 SD used here before are for school-age
 * children: on a toddler they call one healthy child in six overweight, and a parent told that
 * may cut down the food of a child who needs it.
 */
object GrowthInterpretation {

    const val MUAC_SAM_MM = 115f
    const val MUAC_MAM_MM = 125f
    const val MUAC_MIN_AGE_MONTHS = 6f
    /** Last completed month MUAC applies to; a child of 59.6 months is still 59 months old. */
    const val MUAC_MAX_AGE_MONTHS = 59f

    fun muacBand(muacMm: Float?, ageMonths: Float): MuacBand {
        if (muacMm == null) return MuacBand.NOT_APPLICABLE
        if (ageMonths < MUAC_MIN_AGE_MONTHS || ageMonths >= MUAC_MAX_AGE_MONTHS + 1f) return MuacBand.NOT_APPLICABLE
        return when {
            muacMm < MUAC_SAM_MM -> MuacBand.SAM
            muacMm < MUAC_MAM_MM -> MuacBand.MAM
            else -> MuacBand.NORMAL
        }
    }

    fun weightForAge(z: Float): GrowthFinding = when {
        z < -3f -> GrowthFinding("Severely underweight", "Weight for age is below -3 SD. This is severe and needs care without delay.", DomainStatus.DELAYED)
        z < -2f -> GrowthFinding("Underweight", "Weight for age is below -2 SD. Look at feeding and weigh again in 2 to 4 weeks.", DomainStatus.CONCERN)
        z > 2f -> GrowthFinding("High weight for age", "Above +2 SD. Weight for height shows whether this is overweight or simply a big child.", DomainStatus.CONCERN)
        else -> GrowthFinding("Weight normal", "Weight for age is within the normal range.", DomainStatus.ON_TRACK)
    }

    fun lengthForAge(z: Float): GrowthFinding = when {
        z < -3f -> GrowthFinding("Severe stunting", "Height for age is below -3 SD, from poor growth over a long time. Needs nutrition and medical care without delay.", DomainStatus.DELAYED)
        z < -2f -> GrowthFinding("Stunting", "Height for age is below -2 SD: growth held back over a long time by too little food or repeated illness. Refer for a nutrition check.", DomainStatus.CONCERN)
        z < -1f -> GrowthFinding("A little short for age", "Between -1 and -2 SD. Not stunted. Look again at the next visit.", DomainStatus.ON_TRACK)
        z > 2f -> GrowthFinding("Tall for age", "Above +2 SD, as about 2 in 100 children are. Usually normal.", DomainStatus.ON_TRACK)
        else -> GrowthFinding("Height normal", "Height for age is within the normal range.", DomainStatus.ON_TRACK)
    }

    fun bmiForAge(z: Float): GrowthFinding = when {
        z > 3f -> GrowthFinding("Obesity", "Weight for height is above +3 SD. Advise nutrition counselling and active play.", DomainStatus.CONCERN)
        z > 2f -> GrowthFinding("Overweight", "Weight for height is above +2 SD. Look at sweet drinks, snacks and play, and measure again in a month.", DomainStatus.CONCERN)
        z > 1f -> GrowthFinding("Slightly heavy for height", "Between +1 and +2 SD. Not overweight. Keep feeding as usual and measure again at the next visit.", DomainStatus.ON_TRACK)
        z < -3f -> GrowthFinding("Severe wasting", "Weight for height is below -3 SD: dangerously thin. Take the child to a doctor today.", DomainStatus.DELAYED)
        z < -2f -> GrowthFinding("Wasting", "Weight for height is below -2 SD: too thin for the height. Refer for a nutrition check.", DomainStatus.CONCERN)
        else -> GrowthFinding("Weight for height normal", "Weight for height is within the normal range.", DomainStatus.ON_TRACK)
    }

    fun muacFinding(muacMm: Float?, ageMonths: Float): GrowthFinding = when (muacBand(muacMm, ageMonths)) {
        MuacBand.SAM -> GrowthFinding(
            "Severe acute malnutrition, by the arm",
            "The arm is under 115 mm. Take the child to the nearest Nutrition Rehabilitation Centre today.", DomainStatus.DELAYED,
        )
        MuacBand.MAM -> GrowthFinding(
            "Moderate acute malnutrition, by the arm",
            "The arm is between 115 and 125 mm. Enrol for supplementary food and measure again in 2 weeks.", DomainStatus.CONCERN,
        )
        MuacBand.NORMAL -> GrowthFinding("Arm normal", "The arm is 125 mm or more.", DomainStatus.ON_TRACK)
        MuacBand.NOT_APPLICABLE -> GrowthFinding("Arm not used at this age", "The arm tape is for children from 6 months to 5 years.", DomainStatus.NOT_ASSESSED)
    }

    /** All findings for a completed measurement, worst first. */
    fun findings(z: GrowthZ?, muacMm: Float?, ageMonths: Float): List<GrowthFinding> {
        val list = mutableListOf<GrowthFinding>()
        z?.weightForAge?.let { list += weightForAge(it) }
        z?.heightForAge?.let { list += lengthForAge(it) }
        z?.bmiForAge?.let { list += bmiForAge(it) }
        if (muacMm != null) list += muacFinding(muacMm, ageMonths)
        // NOT_ASSESSED is the last enum entry, so sorting on ordinal alone put "not
        // applicable" above a severe finding.
        return list.sortedByDescending {
            if (it.severity == DomainStatus.NOT_ASSESSED) -1 else it.severity.ordinal
        }
    }
}
