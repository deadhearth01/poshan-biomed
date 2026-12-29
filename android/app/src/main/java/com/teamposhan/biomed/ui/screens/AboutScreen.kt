package com.teamposhan.biomed.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.BuildConfig
import com.teamposhan.biomed.domain.growth.GrowthInterpretation
import com.teamposhan.biomed.domain.milestones.AgeBand
import com.teamposhan.biomed.text.Words
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.InfoBanner
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.SectionLabel
import com.teamposhan.biomed.ui.components.pageScroll

/**
 * Every calculation the app performs, written out.
 *
 * A screening tool that produces numbers a health worker is expected to act on should be
 * able to show its working. This is that page: the formulas, the cut-offs, the scoring
 * weights and the sources, in one place, so a supervising clinician can check what the app
 * is doing without reading the source, and a field worker can answer "where did that number
 * come from?".
 *
 * Deliberately not hidden behind a developer flag. If a calculation is too embarrassing to
 * show a user, it should be fixed rather than concealed.
 */
@Composable
fun AboutScreen() {
    Column(
        Modifier.fillMaxSize().pageScroll(),
    ) {
        Text(
            tr("Every number this app shows, and where it comes from."),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Formulas and references for whoever checks the app's work, kept in the language they
        // were published in.
        if (Words.language != "en") Text(tr("This part is in English."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(18)

        // ---- 1. Milestones -------------------------------------------------
        SectionLabel("Developmental milestones")
        Gap(8)
        CalcCard(
            title = "Answer scoring",
            formula = "Yes = 1    Sometimes = 0.5    Not yet = 0    Not sure = left out",
            explanation = "Points are added up for each kind of skill, for each age and for all " +
                "together. \"Not sure\" is left out of the points and of the number of points " +
                "there were to get, and is listed on its own. A skill that belongs to two ages " +
                "is asked once and counts at both.",
        )
        CalcCard(
            title = "Developmental quotient (DQ)",
            formula = "DQ = (developmental age ÷ chronological age) × 100",
            explanation = "Developmental age is accumulated band by band: for each age band, " +
                "the fraction of credit earned is multiplied by the width of that band in " +
                "months, and the results are summed. A DQ of 100 means the child's " +
                "developmental age matches their actual age.",
        )
        CalcCard(
            title = "DQ interpretation",
            formula = "≥ 85 on track    70–84 concern    < 70 delayed",
            explanation = "Used for the composite score only. It is never shown as a " +
                "standalone verdict.",
        )
        CalcCard(
            title = "Domain status",
            formula = "any red flag → delayed\n" +
                "any missed milestone from an earlier band → delayed\n" +
                "concerns ≥ half the current band → delayed\n" +
                "concerns ≥ 1 → some concern\n" +
                "otherwise → on track",
            explanation = "A milestone missed from a band the child has already passed is a " +
                "delay by definition: they are late for it, not merely approaching it. That " +
                "is why it outranks the threshold rule.",
        )
        CalcCard(
            title = "Catch-up screening",
            formula = "questions asked = every band with minMonths ≤ child's age",
            explanation = "A child first screened at 11 months is asked the 0–3, 4–6 and " +
                "7–9 month questions as well as their own band. Skills a child should " +
                "already have are what reveal a delay.",
            source = "Question bank: ${AgeBand.entries.size} age bands, 123 questions " +
                "(AIIMS Delhi developmental milestones chart).",
        )

        // ---- 2. Growth -----------------------------------------------------
        Gap(14)
        SectionLabel("Growth and nutrition")
        Gap(8)
        CalcCard(
            title = "WHO z-score",
            formula = "z = ((value ÷ M)^L − 1) ÷ (L × S)        when L ≠ 0\n" +
                "z = ln(value ÷ M) ÷ S                   when L = 0",
            explanation = "L, M and S are the WHO's published Box-Cox power, median and " +
                "coefficient of variation for the child's exact age in months and their sex. " +
                "S is a coefficient of variation, not an absolute standard deviation.",
            source = "WHO Child Growth Standards, per-month z-score tables for weight-for-age, " +
                "length/height-for-age, BMI-for-age and arm circumference-for-age.",
        )
        CalcCard(
            title = "Plotting a point on the chart",
            formula = "value = M × (1 + L × S × z)^(1÷L)",
            explanation = "The inverse of the same relation, used to draw each SD curve.",
        )
        CalcCard(
            title = "Weight-for-age cut-offs",
            formula = "< −3 SD severely underweight\n" +
                "−3 to −2 SD underweight\n" +
                "−2 to +2 SD normal\n" +
                "> +2 SD high weight-for-age",
        )
        CalcCard(
            title = "Length/height-for-age cut-offs",
            formula = "< −3 SD severe stunting\n" +
                "−3 to −2 SD stunting\n" +
                "−2 to −1 SD mildly low, monitor\n" +
                "−1 to +2 SD normal",
            explanation = "Length is measured lying down below 24 months and height standing " +
                "from 24 months. The WHO publishes these as two separate tables, so there is " +
                "a small genuine step in the curves at 24 months.",
        )
        CalcCard(
            title = "BMI-for-age cut-offs",
            formula = "< −3 SD severe wasting\n" +
                "−3 to −2 SD wasting\n" +
                "+1 to +2 SD at risk, not overweight\n" +
                "> +2 SD overweight\n" +
                "> +3 SD obesity",
            explanation = "The World Health Organization's limits for children under five.",
        )
        CalcCard(
            title = "MUAC (mid-upper arm circumference)",
            formula = "< ${GrowthInterpretation.MUAC_SAM_MM.toInt()} mm severe acute malnutrition\n" +
                "${GrowthInterpretation.MUAC_SAM_MM.toInt()}–${GrowthInterpretation.MUAC_MAM_MM.toInt()} mm moderate acute malnutrition\n" +
                "≥ ${GrowthInterpretation.MUAC_MAM_MM.toInt()} mm normal",
            explanation = "Fixed thresholds, not age-adjusted. Applies between " +
                "${GrowthInterpretation.MUAC_MIN_AGE_MONTHS.toInt()} and " +
                "${GrowthInterpretation.MUAC_MAX_AGE_MONTHS.toInt()} months only. The arm is " +
                "asked for only when weight and height are both below −2 SD, or weight, height " +
                "or BMI is below −3 SD. A child under 115 mm whose charts are less low than " +
                "that is not found this way.",
        )
        CalcCard(
            title = "Percentile",
            formula = "P = Φ(z) × 100",
            explanation = "The normal cumulative distribution, computed with the Zelen & " +
                "Severo approximation.",
        )

        // ---- 3. Attention --------------------------------------------------
        Gap(14)
        SectionLabel("The watching game")
        Gap(8)
        CalcCard(
            title = "Which ages",
            formula = "under 9 months : questions only, no camera\n" +
                "9-11 months    : recorded, not judged\n" +
                "12-48 months   : compared with published studies\n" +
                "over 48 months : recorded, not judged",
            explanation = "Before 9 months a baby cannot yet do what the tasks ask, such as " +
                "looking where someone else looks. Over 4 years the studies advise against it.",
            source = "Pierce et al. 2011, 2016.",
        )
        CalcCard(
            title = "Where the eyes point",
            formula = "place of each iris between the corners of its eye\n" +
                "+ eyelid height + which way the head points\n" +
                "→ direction, adjusted to this child\n" +
                "→ place on the screen",
            explanation = "The first pictures teach the app how this child's eyes look when " +
                "they look at a known place. On photographs of 15 adults the average sideways " +
                "error was 2.3° after 9 such looks and 2.1° after 25. The two sides of the " +
                "screen are about 20° apart. It has not yet been measured on children.",
        )
        CalcCard(
            title = "Children or patterns",
            formula = "time on children ÷ (time on children + time on patterns)",
            explanation = "Stands out when patterns take more than 69% of the time. In 334 " +
                "toddlers 98 in 100 without autism stayed under that. It also misses about 4 " +
                "in 5 autistic toddlers, so staying under it proves nothing.",
            source = "Pierce et al. 2011, 2016. Used in Delhi homes by Dubey et al. 2024.",
        )
        CalcCard(
            title = "Turning when called",
            formula = "stands out only if none of 3 or more calls is answered",
            explanation = "43 of every 100 typical toddlers answer fewer than two of three " +
                "calls, so missing some is ordinary.",
            source = "Perochon et al. 2021, 910 toddlers.",
        )
        CalcCard(
            title = "What the face does",
            formula = "facing the screen : head within 25° and eyes open\n" +
                "blink             : eyes shut for under half a second\n" +
                "interest          : brows raised or mouth open, against this child's usual face",
            explanation = "Measured while people are shown and while things are shown, so that " +
                "each child is their own yardstick. No phone has normal ranges for these.",
            source = "Krishnappa Babu et al. 2022, 2023; Carpenter et al. 2021.",
        )
        CalcCard(
            title = "Following the butterfly",
            formula = "√ average of (distance from finger to butterfly)²",
            explanation = "In Delhi this told children with developmental conditions from others " +
                "better than any other single task. That was on tablets, so on a phone it is " +
                "recorded and not judged.",
            source = "Dubey et al. 2024, 131 children aged 2 to 7.",
        )
        CalcCard(
            title = "What it comes to",
            formula = "nothing stood out        → nothing to follow up\n" +
                "one thing stood out      → repeat at the next visit\n" +
                "two, or the same twice   → ask for a developmental check\n" +
                "too little seen          → no result at all",
            explanation = "A trial counts when both eyes were clear in at least half of its " +
                "pictures and the child was watching at the moment that mattered.",
        )
        CalcCard(
            title = "What is deliberately not measured",
            formula = "eyes against mouth\npupil size\nspeed of quick eye movements",
            explanation = "The eyes and mouth of a face on a phone are closer together than this " +
                "camera can tell apart. In ordinary light the pupil of a dark brown eye is as " +
                "dark as the iris around it. Quick eye movements need a camera several times " +
                "as fast.",
            source = "Barry and Wang 2023, for the pupil.",
        )

        // ---- 4. Composite --------------------------------------------------
        Gap(14)
        SectionLabel("Overall risk")
        Gap(8)
        CalcCard(
            title = "Composite band",
            formula = "on track · monitor · review · priority",
            explanation = "Combines the developmental, growth, attention and vitamin D " +
                "outcomes. Any single severe finding — a red flag, severe stunting, SAM by " +
                "MUAC — raises the overall band on its own; they are not averaged away.",
        )

        Gap(16)
        InfoBanner(
            "This is a screening aid, not a diagnostic instrument. It is designed to help " +
                "decide whether a child should be seen by a developmental paediatrician or " +
                "an RCI-registered clinical psychologist.",
        )

        Gap(14)
        PoshanCard(contentPadding = PaddingValues(16.dp)) {
            Row {
                Text(
                    "Version",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(90.dp),
                )
                Text(
                    "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Gap(28)
    }
}

/** Shared with the vitamin D module, which shows its own calculation the same way. */
@Composable
internal fun CalcCard(
    title: String,
    formula: String,
    explanation: String? = null,
    source: String? = null,
) {
    PoshanCard(
        modifier = Modifier.padding(bottom = 10.dp),
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(0.dp))
        Gap(8)
        PoshanCard(
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentPadding = PaddingValues(12.dp),
        ) {
            Text(
                formula,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
        explanation?.let {
            Gap(8)
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        source?.let {
            Gap(6)
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** The About page as spoken text, for the read-aloud button. */
fun aboutSpokenText(): String = buildString {
    appendLine("How Poshan calculates.")
    appendLine("This page lists every number the app shows and where it comes from.")
    appendLine("Milestone answers are scored: yes counts one, maybe counts a half, " +
        "no counts zero, and not sure counts zero and raises a flag.")
    appendLine("The developmental quotient is developmental age divided by actual age, " +
        "times one hundred.")
    appendLine("Growth is measured against the World Health Organization child growth " +
        "standards. A z-score of zero is exactly average, and minus two to plus two covers " +
        "about ninety five percent of healthy children.")
    appendLine("Arm circumference under one hundred and fifteen millimetres indicates " +
        "severe acute malnutrition.")
    appendLine("This is a screening aid, not a diagnosis.")
}
