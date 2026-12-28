package com.teamposhan.biomed.domain.report

import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.attention.GazeSummary
import com.teamposhan.biomed.domain.growth.GrowthInterpretation
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.immunization.DoseState
import com.teamposhan.biomed.domain.immunization.DoseStatus
import com.teamposhan.biomed.domain.immunization.ImmunizationSchedule
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.domain.markers.EarlyMarkerResult
import com.teamposhan.biomed.domain.milestones.BandCoverage
import com.teamposhan.biomed.domain.nutrition.NutritionStatus
import com.teamposhan.biomed.domain.report.Report.Heading
import com.teamposhan.biomed.domain.report.Report.Line
import com.teamposhan.biomed.domain.report.Report.Point
import com.teamposhan.biomed.domain.report.Report.Row
import com.teamposhan.biomed.domain.report.Report.Say
import com.teamposhan.biomed.domain.risk.ProphylaxisAdvice
import com.teamposhan.biomed.domain.risk.ProphylaxisStatus
import com.teamposhan.biomed.domain.risk.RicketsScreenResult
import com.teamposhan.biomed.domain.skin.SkinType
import com.teamposhan.biomed.domain.skin.SunExposureFactor
import com.teamposhan.biomed.text.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What the report says.
 *
 * Three principles:
 *
 *  1. **Findings first.** Anything needing action comes before the raw numbers. A report that
 *     buries "severe stunting" under twelve lines of demographics gets skimmed past.
 *  2. **Every number carries its meaning.** `-2.4 SD` says nothing to most readers;
 *     `-2.4 SD, below normal` says something to everyone.
 *  3. **Absent is stated, not left out.** A missing measurement is written as "not measured",
 *     because a reader cannot tell "not done" from "forgotten".
 */
object ReportBuilder {

    /** @param history every visit of this child, for what has been covered at each age */
    fun report(child: ChildProfile, session: AssessmentSession?, history: List<AssessmentSession> = listOfNotNull(session)) = Report(
        title = tr("Child screening report"),
        about = about(child, session),
        sections = if (session == null) listOf(Report.Section(tr("Summary"), listOf(Say(tr("No assessment has been recorded for this child yet.")))))
        else listOf(
            Report.Section(tr("Summary"), summary(child, session)),
            Report.Section(tr("Growth and everyday skills"), skills(session, history)),
            Report.Section(tr("Weight, height and food"), growth(child, session)),
            Report.Section(tr("Looking and attention"), attention(session)),
            Report.Section(tr("Sunlight and vitamin D"), vitaminD(session)),
            Report.Section(tr("Vaccines"), vaccines(child, session)),
        ),
        closing = tr("This is a screening report, not a diagnosis. It helps decide whether a child should be seen by a doctor or a child development specialist. Please bring it to that visit."),
    )

    fun build(child: ChildProfile, session: AssessmentSession?, history: List<AssessmentSession> = listOfNotNull(session)): String =
        report(child, session, history).asText()

    /** A few lines for a text message: who, what stood out, and that the rest can be sent. */
    fun message(child: ChildProfile, session: AssessmentSession?): String = buildString {
        append("Poshan: ${child.name}, ${AgeCalculator.format(session?.ageMonthsAtAssessment ?: AgeCalculator.assessmentMonths(child))}. ")
        val lines = session?.let { summary(child, it) }.orEmpty()
        (lines.firstOrNull() as? Row)?.let { append("${it.value}. ") }
        lines.filterIsInstance<Point>().filter { it.worry }.take(4).forEach { append("${it.text.trimEnd('.')}. ") }
        append(tr("I can send the full report."))
    }

    private fun about(child: ChildProfile, session: AssessmentSession?): List<Row> = buildList {
        add(Row(tr("Child"), child.name))
        add(Row(tr("Date of birth"), shortDate(LocalDate.ofEpochDay(child.dateOfBirthEpochDay))))
        add(Row(tr("Sex"), when (child.sex) { Sex.FEMALE -> tr("Girl"); Sex.MALE -> tr("Boy"); Sex.OTHER -> tr("Other") }))
        add(Row(tr("Age today"), AgeCalculator.format(AgeCalculator.chronologicalMonths(child))))
        if (child.bornPremature) {
            add(Row(tr("Born early"), child.gestationalAgeWeeks?.let { tr("at {0} weeks", it) } ?: tr("Yes")))
            AgeCalculator.correctedMonths(child)?.let { add(Row(tr("Age corrected for early birth"), AgeCalculator.format(it))) }
        }
        if (session != null) {
            add(Row(tr("Date of this visit"), shortDate(Instant.ofEpochMilli(session.completedAt ?: session.startedAt).atZone(ZoneId.systemDefault()).toLocalDate())))
            add(Row(tr("Age at this visit"), AgeCalculator.format(session.ageMonthsAtAssessment)))
            add(Row(tr("Recorded by"), roleName(session.assessorRole)))
        }
        if (child.village.isNotBlank()) add(Row(tr("Village or area"), child.village))
    }

    /** What a reader needs in the first ten seconds: does anything need doing, and what. */
    private fun summary(child: ChildProfile, session: AssessmentSession): List<Line> = buildList {
        val band = session.composite?.band
        add(
            Row(
                tr("Overall"),
                when (band) {
                    RiskBand.ON_TRACK -> tr("On track in everything checked so far")
                    RiskBand.MONITOR -> tr("Keep an eye on it and check again at the next visit")
                    RiskBand.REVIEW -> tr("Worth a closer look by a health worker")
                    RiskBand.PRIORITY -> tr("Please see a health worker soon")
                    null -> tr("Not enough has been checked yet")
                },
                worry = band != null && band >= RiskBand.REVIEW,
            ),
        )
        val worries = buildList {
            GrowthInterpretation.findings(session.growthZ, session.growth?.muacMm, session.ageMonthsAtAssessment)
                .filter { it.severity == DomainStatus.DELAYED || it.severity == DomainStatus.CONCERN }.forEach { add("${tr(it.label)}. ${tr(it.detail)}") }
            session.categoryResults.flatMap { it.redFlags }.distinct().forEach { add(tr("Show a doctor soon: {0}", tr(it))) }
            session.categoryResults.filter { it.status == DomainStatus.DELAYED }.forEach { c ->
                add(c.earliestMissBand?.let { tr("{0}: late since {1}", skillName(c.category), tr(it)) } ?: tr("{0}: late for this age", skillName(c.category)))
            }
            val markers = EarlyMarkerResult.evaluate(EarlyMarkerBank.forAge(session.ageMonthsAtAssessment), session.markerAnswers)
            if (markers.regressionReported) add(tr("A skill the child once had has been lost. This needs a doctor on its own."))
            else if (markers.signal == EarlyMarkerResult.Signal.REFER) add(tr(markers.signal.guidance))
            session.attention?.let { if (it.calibrated && !it.inconclusive && it.band >= RiskBand.REVIEW) add(GazeSummary.conclusion(it)) }
            RicketsScreenResult.evaluate(session.vitaminDAnswers).signsPresent.forEach { add(tr(it.question) + " " + tr("Yes")) }
            if (session.vitaminD?.let { it.band >= RiskBand.REVIEW } == true && RicketsScreenResult.evaluate(session.vitaminDAnswers).signsPresent.isEmpty()) add(tr("Higher risk of low vitamin D"))
            overdue(child, session).takeIf { it.isNotEmpty() }?.let { add(tr("Vaccines that are late: {0}", it)) }
        }
        // The line above and this one have to agree: "see a health worker" used to be followed by
        // "nothing needs acting on" for a child whose weight was at -3 SD.
        if (worries.isEmpty()) when (band) {
            RiskBand.ON_TRACK -> add(Say(tr("Nothing that needs acting on was found at this visit.")))
            RiskBand.MONITOR -> add(Say(tr("Nothing urgent. Keep doing what you are doing and check again at the next visit.")))
            else -> Unit
        } else {
            add(Heading(tr("Needs attention")))
            worries.forEach { add(Point(it, worry = true)) }
        }
        val referrals = session.composite?.referrals.orEmpty()
        if (referrals.isNotEmpty()) {
            add(Heading(tr("What to ask for")))
            referrals.forEach { add(Point(tr(it))) }
        }
    }

    private fun skills(session: AssessmentSession, history: List<AssessmentSession>): List<Line> = buildList {
        if (session.categoryResults.none { it.answered > 0 }) {
            add(Say(tr("Not checked at this visit.")))
            return@buildList
        }
        session.dq?.let { dq ->
            add(Row(tr("Score, where 100 is usual for the age"), "${dq.dq.toInt()}", worry = dq.dq < 70f))
            add(Row(tr("Has the skills of a child of"), AgeCalculator.format(dq.developmentalAgeMonths)))
        }
        session.categoryResults.forEach { c ->
            add(Heading(skillName(c.category)))
            add(Row(statusName(c.status), tr("{0} of {1} answered", c.answered, c.total), worry = c.status == DomainStatus.DELAYED))
            c.missedEarlier.forEach { add(Point(tr("Not yet, though most children this age do: {0}", tr(it)), worry = true)) }
        }
        val covered = BandCoverage.coveredBands(history)
        if (covered.isNotEmpty()) {
            add(Heading(tr("Answered at all visits, by age")))
            covered.forEach { add(Row(tr(it.band.label), tr("{0} of {1} answered", it.answered, it.total) + if (it.concerns > 0) ", " + tr("{0} worth a look", it.concerns) else "")) }
        }
    }

    private fun growth(child: ChildProfile, session: AssessmentSession): List<Line> = buildList {
        val g = session.growth
        val z = session.growthZ
        val age = session.ageMonthsAtAssessment
        fun measure(name: String, value: String?, score: Float?) = add(
            Row(name, if (value == null) tr("not measured") else if (score == null) value else "$value  (${"%+.1f".format(score)} SD, ${GrowthStandards.interpret(score) ?: "-"})", worry = score != null && score < -2f),
        )
        measure(tr("Weight"), g?.weightKg?.let { "%.1f kg".format(it) }, z?.weightForAge)
        measure(GrowthStandards.measurementLabel(age), g?.heightCm?.let { "%.1f cm".format(it) }, z?.heightForAge)
        z?.bmiForAge?.let { score -> measure(tr("Weight for height"), GrowthStandards.bmi(g?.weightKg, g?.heightCm)?.let { "%.1f".format(it) } ?: "-", score) }
        measure(tr("Arm circumference"), g?.muacMm?.let { "%.0f mm".format(it) }, z?.muacForAge)
        GrowthInterpretation.findings(z, g?.muacMm, age).filter { it.severity != DomainStatus.ON_TRACK && it.severity != DomainStatus.NOT_ASSESSED }
            .forEach { add(Point("${tr(it.label)}. ${tr(it.detail)}", worry = true)) }
        if (z != null) add(Say(tr("Zero is exactly average for the age. Between -2 and +2 is where 95 of 100 healthy children are.")))

        // The household answers are kept on the child: they describe the home and are asked once.
        val feeding = NutritionStatus.feeding(session, child.nutritionBackground)
        add(Heading(tr("Feeding")))
        if (feeding.practiceAnswered == 0) add(Say(tr("Not checked at this visit."))) else {
            add(Row(tr(feeding.level.label), tr("{0} of {1} answered", feeding.practiceAnswered, feeding.practiceTotal)))
            feeding.concerns.forEach { add(Point(tr("To talk about: {0}", tr(it)))) }
            add(Say(tr(feeding.level.guidance)))
        }
        if (feeding.backgroundAnswered > 0) add(Row(tr("Things at home that make undernutrition more likely"), tr("{0} of {1}", feeding.backgroundRisks.toInt(), feeding.backgroundTotal)))
    }

    /**
     * Both halves. The camera game and the family's answers are separate instruments, and the
     * answers are the only half that works below nine months.
     */
    private fun attention(session: AssessmentSession): List<Line> = buildList {
        add(Heading(tr("The watching game")))
        val a = session.attention
        if (a == null) add(Say(tr("Not played at this visit."))) else {
            add(Say(GazeSummary.conclusion(a)))
            if (a.calibrated) for ((group, rows) in GazeSummary.groups(a)) {
                add(Heading(group))
                for ((name, value) in rows) add(Row(name, value))
            }
        }
        add(Heading(tr("What the family has noticed")))
        val m = EarlyMarkerResult.evaluate(EarlyMarkerBank.forAge(session.ageMonthsAtAssessment), session.markerAnswers)
        if (m.answered == 0) add(Say(tr("Not checked at this visit."))) else {
            add(Row(tr(m.signal.label), tr("{0} of {1} answered", m.answered, m.total), worry = m.signal == EarlyMarkerResult.Signal.REFER))
            if (m.regressionReported) add(Point(tr("A skill the child once had has been lost. This needs a doctor on its own."), worry = true))
            m.criticalMarkers.forEach { add(Point(tr(it), worry = true)) }
            add(Say(tr(m.signal.guidance)))
        }
    }

    /** The reading of the skin and the counted risks apart: one is measured, the other is a tally. */
    private fun vitaminD(session: AssessmentSession): List<Line> = buildList {
        val ita = session.skinItaDegrees
        val type = SkinType.fromIta(ita)
        val advice = ProphylaxisAdvice.forAge(session.ageMonthsAtAssessment)
        val drops = runCatching { ProphylaxisStatus.valueOf(session.prophylaxisStatus) }.getOrDefault(ProphylaxisStatus.NOT_ASKED)
        add(Row(tr(advice.headline), if (advice.universal) tr(drops.label) else tr("Food and sunlight instead"), worry = advice.universal && drops == ProphylaxisStatus.NOT_GIVING))
        if (type != null && ita != null) {
            add(Row(tr("Skin type"), "${type.roman} (${tr(type.itaLabel)}, ${"%.0f".format(ita)}°)"))
            add(Row(tr("Midday sun that is enough"), tr("about {0} minutes", SunExposureFactor.suggestedMinutes(ita))))
        } else add(Row(tr("Skin type"), tr("not measured")))

        val signs = RicketsScreenResult.evaluate(session.vitaminDAnswers)
        add(Heading(tr("Signs of weak bones")))
        when {
            !signs.checked -> add(Say(tr("Not checked at this visit.")))
            signs.signsPresent.isEmpty() && signs.unsure.isEmpty() -> add(Say(tr("None were seen.")))
            else -> {
                signs.signsPresent.forEach { add(Point(tr(it.question) + " " + tr("Yes"), worry = true)) }
                signs.unsure.forEach { add(Point(tr(it.question) + " " + tr("Not sure"), worry = true)) }
                add(Say(if (signs.urgent) tr("This needs to be seen today.") else tr("A doctor should check this.")))
            }
        }
        session.vitaminD?.let { v ->
            add(Heading(tr("How likely low vitamin D is")))
            add(Row(riskName(v.band), tr("{0} risk points", v.score), worry = v.band >= RiskBand.REVIEW))
            v.factors.forEach { add(Point(stored(it))) }
            add(Say(tr("This counts what makes low vitamin D more likely. Only a blood test measures how much a child has.")))
        }
    }

    /** The child's vaccines as they stood on the day of the visit; empty when the card was not entered. */
    private fun doses(child: ChildProfile, session: AssessmentSession): List<DoseState> {
        if (session.givenVaccines.isEmpty()) return emptyList()
        val day = Instant.ofEpochMilli(session.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        return ImmunizationSchedule.statusFor((AgeCalculator.chronologicalMonths(child, day) * 30.4375f).toInt(), session.givenVaccines.toSet(), includeIap = false)
    }

    private fun overdue(child: ChildProfile, session: AssessmentSession): String =
        doses(child, session).filter { it.status == DoseStatus.OVERDUE }.joinToString { tr(it.dose.name) }

    private fun vaccines(child: ChildProfile, session: AssessmentSession): List<Line> = buildList {
        if (session.givenVaccines.isEmpty()) {
            add(Say(tr("No vaccines have been entered. Check the vaccination card.")))
            return@buildList
        }
        add(Row(tr("Given"), doses(child, session).filter { it.status == DoseStatus.GIVEN }.joinToString { tr(it.dose.name) }.ifEmpty { tr("none") }))
        overdue(child, session).takeIf { it.isNotEmpty() }?.let { add(Row(tr("Overdue"), it, worry = true)) }
    }

    private fun statusName(status: DomainStatus): String = when (status) {
        DomainStatus.ON_TRACK -> tr("On track")
        DomainStatus.CONCERN -> tr("Some concern")
        DomainStatus.DELAYED -> tr("Late")
        DomainStatus.NOT_ASSESSED -> tr("Not checked")
    }

    private fun riskName(band: RiskBand): String = when (band) {
        RiskBand.ON_TRACK -> tr("Low")
        RiskBand.MONITOR -> tr("Moderate")
        RiskBand.REVIEW -> tr("High")
        RiskBand.PRIORITY -> tr("Needs to be seen today")
    }

    private fun roleName(role: UserRole): String = when (role) {
        UserRole.PARENT -> tr("Parent or caregiver")
        UserRole.ANGANWADI_WORKER -> tr("Anganwadi worker")
        UserRole.HEALTHCARE_FACILITY -> tr("Health facility")
        UserRole.ADMIN -> tr("Administrator")
    }
}

/** A kind of skill in everyday words, the same in every report. */
fun skillName(category: AssessmentCategory): String = when (category) {
    AssessmentCategory.GROSS_MOTOR -> tr("Moving about")
    AssessmentCategory.FINE_MOTOR -> tr("Using the hands")
    AssessmentCategory.COMMUNICATION -> tr("Talking and understanding")
    AssessmentCategory.SOCIAL_EMOTIONAL -> tr("Playing with people")
    AssessmentCategory.NUTRITION -> tr("Eating")
}
