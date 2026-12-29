package com.teamposhan.biomed.ui.dev

import android.content.Context
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.Measured
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.data.remote.LoginException
import com.teamposhan.biomed.data.remote.LoginProblem
import com.teamposhan.biomed.data.remote.PhoneLogin
import com.teamposhan.biomed.data.repo.PoshanRepository
import com.teamposhan.biomed.domain.attention.SessionReplay
import com.teamposhan.biomed.domain.immunization.DoseStatus
import com.teamposhan.biomed.domain.immunization.ImmunizationSchedule
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.domain.markers.Polarity
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import com.teamposhan.biomed.domain.nutrition.RiskPolarity
import com.teamposhan.biomed.domain.risk.ProphylaxisStatus
import com.teamposhan.biomed.domain.risk.RicketsSign
import com.teamposhan.biomed.domain.risk.VitaminDCounselling
import com.teamposhan.biomed.ui.AppViewModel
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Developer mode: the whole app on a practice copy, with a bar to go to any page. Shaking the
 * phone opens it; no page shows that it exists.
 *
 * The practice copy has its own children, visits, settings and login. Nothing in it is sent,
 * reminds anybody of a vaccine, or is seen again when developer mode is left. Only in builds with
 * `DEV_TOOLS`; the store build has none of it.
 */
class DeveloperMode(context: Context) {
    private val memory = context.getSharedPreferences("developer", Context.MODE_PRIVATE)
    private val _on = MutableStateFlow(memory.getBoolean("on", false))
    val on: StateFlow<Boolean> = _on.asStateFlow()

    /** The app as a family sees it, filled with made-up children, and without the bar of pages. */
    private val _sample = MutableStateFlow(memory.getBoolean("sample", false))
    val sample: StateFlow<Boolean> = _sample.asStateFlow()

    /** The phone was shaken: ask, or open the list of pages. */
    val shaken = MutableStateFlow(false)

    /** null follows the phone. */
    val dark = MutableStateFlow<Boolean?>(null)
    val letters = MutableStateFlow(1f)

    fun set(on: Boolean, sample: Boolean = false) {
        memory.edit().putBoolean("on", on).putBoolean("sample", sample).apply()
        _sample.value = sample
        _on.value = on
    }
}

/** The code is 123456, and nothing leaves the phone. */
internal object PretendLogin : PhoneLogin {
    const val CODE = "123456"
    override suspend fun send(phone: String): String { delay(700); return "practice" }
    override suspend fun confirm(phone: String, ticket: String, code: String) {
        delay(500)
        if (code != CODE) throw LoginException(LoginProblem.WRONG_CODE)
    }
    override suspend fun confirmFromPhone(phone: String, code: String) = confirm(phone, "", code)
}

/** What the practice copy is filled with. The names say that it is one, also on a shared report. */
internal object Practice {
    /** A visit at [months]: what was measured then, and every how many-th skill was not there yet; 0 for none. */
    private class Past(val months: Int, val weight: Float, val height: Float, val behind: Int, val game: Boolean = false)

    fun fill(vm: AppViewModel, records: PoshanRepository) {
        vm.updateProfile(UserProfile("practice", UserRole.PARENT, "Meena (sample)", location = "Kothapalli"))
        road(vm, records, child("practice-4", "Ravi", 4, Sex.MALE), Past(2, 5.4f, 58f, 0), Past(4, 6.9f, 63.5f, 0))
        // Thin and short, and behind in talking: what a report looks like that needs a doctor.
        road(vm, records, child("practice-30", "Lakshmi", 30, Sex.FEMALE), Past(12, 7.2f, 69f, 9), Past(18, 8.1f, 74f, 6), Past(30, 9.3f, 80.5f, 5, game = true))
        road(vm, records, child("practice-48", "Kiran", 48, Sex.MALE), Past(9, 8.7f, 71.5f, 0), Past(18, 10.7f, 81.5f, 30), Past(30, 13f, 91f, 0, game = true), Past(36, 14.3f, 96f, 0, game = true))
        // The one on the first page.
        road(vm, records, child("practice-14", "Asha", 14, Sex.FEMALE), Past(2, 5f, 57f, 0), Past(6, 7.2f, 65.5f, 0), Past(9, 8.1f, 70f, 25), Past(14, 9.2f, 76f, 0))
    }

    private fun born(monthsAgo: Int) = LocalDate.now().minusMonths(monthsAgo.toLong()).toEpochDay()
    private fun child(id: String, name: String, months: Int, sex: Sex) = ChildProfile(id, "$name (sample)", born(months), sex, parentName = "Meena", village = "Kothapalli")

    /** Each visit is made on a child who has that age today, then moved to the day it belongs to. */
    private fun road(vm: AppViewModel, records: PoshanRepository, child: ChildProfile, vararg visits: Past) {
        vm.addChild(child)
        for (past in visits) {
            val then = child.copy(dateOfBirthEpochDay = born(past.months), nutritionBackground = records.child(child.id)?.nutritionBackground.orEmpty())
            vm.updateChild(then)
            visit(vm, then, past)
            val back = (LocalDate.now().toEpochDay() - LocalDate.ofEpochDay(child.dateOfBirthEpochDay).plusMonths(past.months.toLong()).toEpochDay()) * 86_400_000L
            vm.session.value?.takeIf { back > 0 }?.let {
                records.upsertSession(it.copy(startedAt = it.startedAt - back, completedAt = it.completedAt?.minus(back), growth = it.growth?.let { g -> g.copy(dateMillis = g.dateMillis - back) }))
            }
        }
        // Two more weights from between the visits, as the plus button adds them.
        val first = visits.first(); val second = visits[1]
        val between = LocalDate.ofEpochDay(child.dateOfBirthEpochDay).plusMonths(((first.months + second.months) / 2).toLong()).toEpochDay()
        val done = child.copy(
            createdAt = child.createdAt, nutritionBackground = records.child(child.id)?.nutritionBackground.orEmpty(),
            measurements = listOf(Measured(between, (first.weight + second.weight) / 2, (first.height + second.height) / 2)),
        )
        vm.updateChild(done)
        vm.setActiveChild(done)
    }

    private fun visit(vm: AppViewModel, child: ChildProfile, past: Past) {
        vm.setActiveChild(child)
        vm.startSession(child, forceNew = true)
        val age = vm.visitAgeMonths(child)
        val behind = past.behind in 1..9
        val asked = MilestoneBank.asked(age)
        asked.forEachIndexed { i, q ->
            vm.answer(q.id, q.category, when {
                past.behind > 0 && i % past.behind == past.behind - 1 -> ResponseType.NOT_YET
                past.behind > 0 && i % past.behind == past.behind / 2 -> ResponseType.MAYBE
                i % 17 == 11 -> ResponseType.NOT_SURE
                // The newest skill is only just coming, as it is with most children.
                i == asked.lastIndex -> ResponseType.MAYBE
                else -> ResponseType.YES_OBSERVED
            })
        }
        NutritionQuestionBank.forAge(age).forEach { vm.answerNutrition(it.id, if (it.polarity == RiskPolarity.RISK) ResponseType.NOT_YET else ResponseType.YES_OBSERVED) }
        NutritionQuestionBank.backgroundQuestions.forEachIndexed { i, q -> vm.answerNutritionBackground(q.id, if ((q.polarity == RiskPolarity.RISK) == (i % 7 == 3)) ResponseType.YES_OBSERVED else ResponseType.NOT_YET) }
        EarlyMarkerBank.forAge(age).filter { it.sameAs.isEmpty() }.forEachIndexed { i, q ->
            val fine = if (q.polarity == Polarity.SKILL) ResponseType.YES_OBSERVED else ResponseType.NOT_YET
            vm.answerMarker(q.id, if (i == 3 && behind) ResponseType.MAYBE else fine)
        }
        if (past.game) vm.saveGaze(game(behind), SessionReplay(emptyList(), emptyList(), emptyList()))
        for (sign in RicketsSign.forAge(age)) vm.answerVitaminD(sign.id, ResponseType.NOT_YET)
        for ((i, risk) in VitaminDCounselling.forAge(age).withIndex()) vm.answerVitaminD(risk.id, if (behind && i % 2 == 0) ResponseType.YES_OBSERVED else ResponseType.NOT_YET)
        vm.setProphylaxisStatus(if (age < 12f) ProphylaxisStatus.GIVING_DAILY else ProphylaxisStatus.NOT_ASKED)
        vm.completeVitaminD()
        vm.giveVaccines(ImmunizationSchedule.statusFor((age * 30.4375f).toInt(), emptySet(), includeIap = false).filter { it.status == DoseStatus.OVERDUE }.map { it.dose.id })
        vm.saveGrowth(GrowthMeasurement(weightKg = past.weight, heightCm = past.height, muacMm = if (behind && past.months >= 30) 121f else null))
        vm.finalize()
    }

    private fun game(behind: Boolean) = AttentionResult(
        engine = 1, inconclusive = false, durationMs = 178_000, validFrameRatio = 0.86f, onScreenRatio = 0.81f, confidence = 0.8f, validTrialCount = 14, seenTrialCount = 16,
        peopleShare = if (behind) 0.41f else 0.68f, speakerShare = if (behind) 0.45f else 0.71f, cuesFollowed = if (behind) 1 else 4, cuesSeen = 5, namesAnswered = if (behind) 1 else 2, namesCalled = 2,
        shiftDelayMs = 420f, glideMatch = 0.83f, framesPerSecond = 26f, distanceCm = 38f, calibration = "GOOD", errorDegrees = 3.4f,
        outcome = if (behind) "WATCH" else "NOTHING_NOTED", standsOut = if (behind) listOf("FOLLOWING") else emptyList(), band = if (behind) RiskBand.MONITOR else RiskBand.ON_TRACK,
        facingPeople = 0.84f, facingThings = 0.88f, blinksPeople = 9f, blinksThings = 7f, headMovePeople = 5f, headMoveThings = 6f, smilingPeople = 0.31f, interestedPeople = 0.62f,
        touchTargetsShown = 12, touchTargetsPopped = 10, meanTouchLatencyMs = 940, bubbleMissMm = 3.1f, butterflyMissMm = 7.5f, butterflyTouching = 0.7f,
    )
}
