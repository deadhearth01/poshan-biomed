package com.teamposhan.biomed.domain.immunization

/**
 * National Immunization Schedule (India) — Government schedule.
 * IAP doses are marked so the UI can show both.
 */
data class VaccineDose(
    val id: String,
    val name: String,
    val dueAgeDays: Int,
    val group: String,
    val iapOnly: Boolean = false,
    /** The last day it can still be given, for the doses where that day comes soon. */
    val lastDay: Int? = null,
) {
    /** What it is for, in everyday words: the names on the card say nothing to most families. */
    val against: String get() = ImmunizationSchedule.AGAINST.entries.first { id.startsWith(it.key) }.value
}

enum class DoseStatus {
    GIVEN, OVERDUE, DUE_SOON, UPCOMING,

    /** Too late to give. A birth dose is not something to send the mother of a toddler for. */
    PASSED,
}

data class DoseState(
    val dose: VaccineDose,
    val status: DoseStatus,
)

object ImmunizationSchedule {

    internal val AGAINST = mapOf(
        "bcg" to "Against tuberculosis",
        "opv" to "Against polio", "fipv" to "Against polio", "iap_ipv" to "Against polio",
        "hepb" to "Against hepatitis B, a disease of the liver",
        "penta" to "Against diphtheria, whooping cough, tetanus, hepatitis B and Hib",
        "rvv" to "Against severe diarrhoea",
        "pcv" to "Against pneumonia",
        "mr" to "Against measles and rubella",
        "je" to "Against brain fever (Japanese encephalitis)",
        "vita" to "For healthy eyes",
        "dptb" to "Against diphtheria, whooping cough and tetanus",
        "td" to "Against tetanus and diphtheria",
        "iap_hib" to "Against Hib, which causes meningitis and pneumonia",
        "iap_var" to "Against chickenpox",
        "iap_hepa" to "Against hepatitis A (jaundice)",
        "iap_infl" to "Against flu",
    )

    private const val WEEK = 7
    private const val MONTH = 30

    val doses: List<VaccineDose> = listOf(
        // India's schedule: BCG up to a year if missed, OPV-0 within 15 days, hepatitis B within 24 hours.
        VaccineDose("bcg", "BCG", 0, "At birth", lastDay = 365),
        VaccineDose("opv0", "bOPV-0", 0, "At birth", lastDay = 15),
        VaccineDose("hepb0", "Hepatitis B birth dose", 0, "At birth", lastDay = 1),

        VaccineDose("opv1", "bOPV-1", 6 * WEEK, "6 weeks"),
        VaccineDose("penta1", "Pentavalent-1", 6 * WEEK, "6 weeks"),
        VaccineDose("fipv1", "fIPV-1", 6 * WEEK, "6 weeks"),
        VaccineDose("rvv1", "RVV-1", 6 * WEEK, "6 weeks"),
        VaccineDose("pcv1", "PCV-1", 6 * WEEK, "6 weeks"),

        VaccineDose("opv2", "bOPV-2", 10 * WEEK, "10 weeks"),
        VaccineDose("penta2", "Pentavalent-2", 10 * WEEK, "10 weeks"),
        VaccineDose("rvv2", "RVV-2", 10 * WEEK, "10 weeks"),

        VaccineDose("opv3", "bOPV-3", 14 * WEEK, "14 weeks"),
        VaccineDose("penta3", "Pentavalent-3", 14 * WEEK, "14 weeks"),
        VaccineDose("fipv2", "fIPV-2", 14 * WEEK, "14 weeks"),
        VaccineDose("rvv3", "RVV-3", 14 * WEEK, "14 weeks"),
        VaccineDose("pcv2", "PCV-2", 14 * WEEK, "14 weeks"),

        VaccineDose("mr1", "MR-1", 9 * MONTH, "9–11 months"),
        VaccineDose("je1", "JE-1 (endemic areas)", 9 * MONTH, "9–11 months"),
        VaccineDose("pcvb", "PCV Booster", 9 * MONTH, "9–11 months"),
        VaccineDose("fipv3", "fIPV-3", 9 * MONTH, "9–11 months"),
        VaccineDose("vita1", "Vitamin A (1st dose)", 9 * MONTH, "9–11 months"),

        VaccineDose("mr2", "MR-2", 16 * MONTH, "16–23 months"),
        VaccineDose("je2", "JE-2 (endemic areas)", 16 * MONTH, "16–23 months"),
        VaccineDose("dptb1", "DPT Booster-1", 16 * MONTH, "16–23 months"),
        VaccineDose("opvb", "bOPV Booster", 16 * MONTH, "16–23 months"),
        VaccineDose("vita2", "Vitamin A (2nd–9th dose)", 16 * MONTH, "16–23 months"),

        VaccineDose("dptb2", "DPT Booster-2", 5 * 12 * MONTH, "5–6 years"),
        VaccineDose("td10", "Td", 10 * 12 * MONTH, "10 years"),
        VaccineDose("td16", "Td", 16 * 12 * MONTH, "16 years"),

        // IAP additions commonly given alongside the national schedule
        VaccineDose("iap_ipv", "IPV (IAP)", 6 * WEEK, "IAP", iapOnly = true),
        VaccineDose("iap_hib", "Hib (IAP)", 6 * WEEK, "IAP", iapOnly = true),
        VaccineDose("iap_var1", "Varicella-1 (IAP)", 15 * MONTH, "IAP", iapOnly = true),
        VaccineDose("iap_hepa1", "Hepatitis A-1 (IAP)", 12 * MONTH, "IAP", iapOnly = true),
        VaccineDose("iap_infl", "Influenza (IAP)", 6 * MONTH, "IAP", iapOnly = true),
    )

    /**
     * Kept in a record in place of doses when someone has said that none were given. An empty
     * record only means that nobody has entered the card yet, which is not the same thing.
     */
    const val NONE_GIVEN = "none"

    fun statusFor(ageDays: Int, given: Set<String>, includeIap: Boolean = false): List<DoseState> =
        doses.filter { includeIap || !it.iapOnly }.map { dose ->
            val status = when {
                dose.id in given -> DoseStatus.GIVEN
                dose.lastDay != null && ageDays > dose.lastDay -> DoseStatus.PASSED
                ageDays > dose.dueAgeDays + 30 -> DoseStatus.OVERDUE
                ageDays >= dose.dueAgeDays - 15 -> DoseStatus.DUE_SOON
                else -> DoseStatus.UPCOMING
            }
            DoseState(dose, status)
        }

    /**
     * Share of the doses due by now that are overdue. Feeds the overall result, so it is 0 while
     * nothing has been entered: every child used to start out as "keep an eye on it" for this.
     */
    fun overdueFraction(ageDays: Int, given: Set<String>): Float {
        if (given.isEmpty()) return 0f
        val states = statusFor(ageDays, given)
        val late = states.count { it.status == DoseStatus.OVERDUE }
        val had = states.count { it.status == DoseStatus.GIVEN && ageDays > it.dose.dueAgeDays + 30 }
        return if (late == 0) 0f else late.toFloat() / (late + had)
    }

    fun overdueCount(ageDays: Int, given: Set<String>): Int =
        if (given.isEmpty()) 0 else statusFor(ageDays, given).count { it.status == DoseStatus.OVERDUE }
}
