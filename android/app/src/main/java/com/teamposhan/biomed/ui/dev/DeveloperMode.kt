package com.teamposhan.biomed.ui.dev

import android.content.Context
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.data.remote.LoginException
import com.teamposhan.biomed.data.remote.LoginProblem
import com.teamposhan.biomed.data.remote.PhoneLogin
import com.teamposhan.biomed.data.repo.PoshanRepository
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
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

    /** The phone was shaken: ask, or open the list of pages. */
    val shaken = MutableStateFlow(false)

    /** null follows the phone. */
    val dark = MutableStateFlow<Boolean?>(null)
    val letters = MutableStateFlow(1f)

    fun set(on: Boolean) {
        memory.edit().putBoolean("on", on).apply()
        _on.value = on
    }
}

/** The code is 123456, and nothing leaves the phone. */
internal object PretendLogin : PhoneLogin {
    const val CODE = "123456"
    override suspend fun send(phone: String): String { delay(700); return "practice" }
    override suspend fun confirm(ticket: String, code: String) {
        delay(500)
        if (code != CODE) throw LoginException(LoginProblem.WRONG_CODE)
    }
}

/** What the practice copy is filled with. The names say that it is one, also on a shared report. */
internal object Practice {
    fun fill(vm: AppViewModel, records: PoshanRepository) {
        vm.updateProfile(UserProfile("practice", UserRole.PARENT, "Meena (practice)"))
        val asha = child("practice-14", "Asha", 14, Sex.FEMALE)
        val kiran = child("practice-48", "Kiran", 48, Sex.MALE)
        vm.addChild(asha)
        vm.addChild(child("practice-4", "Ravi", 4, Sex.MALE))
        // Four years old, with visits at nine months, a year and a half, and two and a half years:
        // made at those ages, then moved to where they belong.
        vm.addChild(kiran)
        for ((months, weight, height, arm) in listOf(Past(9, 8.0f, 70f, 138f), Past(18, 9.4f, 79f, 139f), Past(30, 11.6f, 89f, 146f))) {
            val then = kiran.copy(dateOfBirthEpochDay = born(months))
            vm.updateChild(then)
            val visit = visit(vm, then, GrowthMeasurement(weightKg = weight, heightCm = height, muacMm = arm), missedEvery = if (months == 18L) 9 else 40)
            records.session(visit)?.let {
                val back = (LocalDate.now().toEpochDay() - LocalDate.now().minusMonths(48 - months).toEpochDay()) * 86_400_000L
                records.upsertSession(it.copy(startedAt = it.startedAt - back, completedAt = it.completedAt?.minus(back)))
            }
        }
        vm.updateChild(kiran)
        visit(vm, asha, GrowthMeasurement(weightKg = 8.1f, heightCm = 74.5f, muacMm = 131f), missedEvery = 9)
    }

    private data class Past(val months: Long, val weight: Float, val height: Float, val arm: Float)

    private fun born(monthsAgo: Long) = LocalDate.now().minusMonths(monthsAgo).toEpochDay()
    private fun child(id: String, name: String, months: Long, sex: Sex) = ChildProfile(id, "$name (practice)", born(months), sex, parentName = "Meena")

    /** @return the visit's id */
    private fun visit(vm: AppViewModel, child: ChildProfile, growth: GrowthMeasurement, missedEvery: Int): String {
        vm.setActiveChild(child)
        val visit = vm.startSession(child, forceNew = true)
        val age = vm.visitAgeMonths(child)
        MilestoneBank.upTo(age).forEachIndexed { i, q -> vm.answer(q.id, q.category, if (i % missedEvery == 4) ResponseType.NOT_YET else ResponseType.YES_OBSERVED) }
        NutritionQuestionBank.forAge(age).forEach { vm.answerNutrition(it.id, ResponseType.YES_OBSERVED) }
        EarlyMarkerBank.forAge(age).forEach { vm.answerMarker(it.id, ResponseType.MAYBE) }
        vm.saveGrowth(growth)
        vm.finalize()
        return visit.id
    }
}
