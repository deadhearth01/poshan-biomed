package com.teamposhan.biomed.ui

import com.teamposhan.biomed.photometer.UrineReading
import com.teamposhan.biomed.photometer.UrineTest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.teamposhan.biomed.data.local.PoshanContainer
import com.teamposhan.biomed.data.model.AssessmentAnswer
import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.CategoryResult
import com.teamposhan.biomed.data.model.ChildProfile
import com.teamposhan.biomed.data.model.DevelopmentalQuotient
import com.teamposhan.biomed.data.model.EvidenceSource
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.Measured
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.data.model.SessionStatus
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.data.model.VitaminDResult
import com.teamposhan.biomed.data.remote.AppUpdate
import com.teamposhan.biomed.data.remote.AppwriteService
import com.teamposhan.biomed.data.remote.Login
import com.teamposhan.biomed.data.remote.LoginState
import com.teamposhan.biomed.data.remote.Update
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.attention.GazeSummary
import com.teamposhan.biomed.domain.attention.SessionReplay
import com.teamposhan.biomed.domain.growth.GrowthInterpretation
import com.teamposhan.biomed.domain.growth.GrowthLog
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.immunization.ImmunizationSchedule
import com.teamposhan.biomed.domain.milestones.AgeBand
import com.teamposhan.biomed.domain.milestones.MilestoneBank
import com.teamposhan.biomed.domain.milestones.MilestoneQuestion
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import com.teamposhan.biomed.domain.progress.ModuleProgress
import com.teamposhan.biomed.domain.risk.AdherenceOutcome
import com.teamposhan.biomed.domain.risk.CompositeRiskEngine
import com.teamposhan.biomed.domain.risk.ProphylaxisAdvice
import com.teamposhan.biomed.domain.risk.ProphylaxisStatus
import com.teamposhan.biomed.domain.risk.RicketsScreenResult
import com.teamposhan.biomed.domain.risk.SunWindow
import com.teamposhan.biomed.domain.risk.VitaminDCounselling
import com.teamposhan.biomed.domain.risk.VitaminDRiskModel
import com.teamposhan.biomed.domain.scoring.Scoring
import com.teamposhan.biomed.domain.skin.SkinType
import com.teamposhan.biomed.gaze.Reading
import com.teamposhan.biomed.locale.AppLocale
import com.teamposhan.biomed.text.epochDayOf
import com.teamposhan.biomed.text.today
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.dev.Practice
import com.teamposhan.biomed.ui.dev.PretendLogin
import com.teamposhan.biomed.ui.screens.gaze.check
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(private val container: PoshanContainer) : ViewModel() {

    private val repo = container.repository
    private val prefs = container.prefs
    private val auth = container.auth
    private val sync = container.sync
    private val network = container.network

    private val _syncState = MutableStateFlow<com.teamposhan.biomed.data.remote.AppwriteSyncRepository.SyncReport?>(null)
    val syncState: StateFlow<com.teamposhan.biomed.data.remote.AppwriteSyncRepository.SyncReport?> = _syncState.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    /** The watching game just played. Kept in memory only, so that it can be played back. */
    class GazePlayed(val sessionId: String, val result: AttentionResult, val replay: SessionReplay, val earlierKept: Boolean)

    private val _lastGaze = MutableStateFlow<GazePlayed?>(null)
    val lastGaze: StateFlow<GazePlayed?> = _lastGaze.asStateFlow()

    val children: StateFlow<List<ChildProfile>> = repo.children
    val profile: StateFlow<UserProfile?> = repo.profile
    val sessions: StateFlow<List<AssessmentSession>> = repo.sessions

    private val _language = MutableStateFlow("en")
    val language: StateFlow<String> = _language.asStateFlow()

    /** null until the stored preference has been read, so we can pick the right start screen. */
    private val _onboarded = MutableStateFlow<Boolean?>(null)
    val onboarded: StateFlow<Boolean?> = _onboarded.asStateFlow()

    private val _role = MutableStateFlow(UserRole.PARENT)
    val role: StateFlow<UserRole> = _role.asStateFlow()

    private val _activeChild = MutableStateFlow<ChildProfile?>(null)
    val activeChild: StateFlow<ChildProfile?> = _activeChild.asStateFlow()

    private val _session = MutableStateFlow<AssessmentSession?>(null)
    val session: StateFlow<AssessmentSession?> = _session.asStateFlow()

    init {
        viewModelScope.launch {
            _language.value = prefs.currentLanguage().ifBlank { AppLocale.current() }
            _onboarded.value = prefs.isOnboarded() && repo.profile.value != null
        }
        viewModelScope.launch {
            prefs.role.collect { r ->
                UserRole.entries.firstOrNull { it.name == r }?.let { _role.value = it }
            }
        }
        viewModelScope.launch {
            // The stored child may have been deleted; falling back to another beats a home
            // page that claims there are no children.
            val stored = repo.child(prefs.activeChildId.first())
            repo.children.collect { list ->
                if (_activeChild.value == null) _activeChild.value = stored ?: list.firstOrNull()
            }
        }
    }

    // ---- onboarding -----------------------------------------------------

    fun setLanguage(code: String) {
        _language.value = code
        viewModelScope.launch { prefs.setLanguage(code) }
        // Applies the locale app-wide and recreates the running activity.
        AppLocale.apply(code)
    }

    /** Chosen on the user-type screen before the profile form is shown. */
    fun setRoleHint(role: UserRole) {
        _role.value = role
    }

    fun latestFor(childId: String): AssessmentSession? = repo.latestSessionForChild(childId)

    /**
     * Continuous sync while a live-capture module is running.
     *
     * Module 2 is the one place where a crash or a flat battery loses work that cannot be
     * re-derived — the child has to sit through the whole protocol again — so its results
     * are pushed every few seconds rather than waiting for the 15-minute periodic job.
     *
     * Each tick is a no-op when offline or when a sync is already in flight, so this costs
     * nothing on a device with no connection.
     */
    fun startContinuousSync(intervalMs: Long = 3_000L) {
        if (continuousSyncJob?.isActive == true) return
        continuousSyncJob = viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(intervalMs)
                if (!canBackUp || !backup.value || _syncing.value || localState() == syncedState) continue
                if (System.currentTimeMillis() < nextSyncAt) continue
                if (isOnline()) syncNow()
            }
        }
    }

    fun stopContinuousSync() {
        continuousSyncJob?.cancel()
        continuousSyncJob = null
    }

    private var continuousSyncJob: kotlinx.coroutines.Job? = null

    /** The data as it stood at the last clean sync, so an idle app stays off the network. */
    private var syncedState: Triple<Any?, Any?, Any?>? = null

    /** Automatic attempts wait until this time after a failure. */
    private var nextSyncAt = 0L

    private fun localState(): Triple<Any?, Any?, Any?> =
        Triple(repo.profile.value, repo.children.value, repo.sessions.value)

    /** Whether this build has a server to back up to at all. */
    val canBackUp: Boolean get() = practice || AppwriteService.isConfigured

    /** Developer mode: everything is played, nothing is real and nothing is sent. */
    val practice: Boolean get() = container.practice

    private fun isOnline() = if (practice) !container.pretendOffline.value else network.isOnline()

    /** The person's own choice. Nothing leaves the phone while it is off. */
    val backup: StateFlow<Boolean> = prefs.backup.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setBackup(on: Boolean) {
        viewModelScope.launch {
            prefs.setBackup(on)
            syncedState = null
            _syncState.value = null
            if (on) syncNow()
        }
    }

    // ---- logging in ------------------------------------------------------

    /** Whether this build has a server to log in to. Without one the number is only kept here. */
    val canLogIn: Boolean get() = canBackUp

    val online: StateFlow<Boolean> = (if (container.practice) container.pretendOffline.map { !it } else network.online())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), isOnline())

    private val logins = Login(
        server = if (container.practice) PretendLogin else auth.phoneLogin(container.offlineLogin) { owner -> sync.withdraw(owner, repo.children.value.map { it.id }, repo.sessions.value.map { it.id }) },
        online = ::isOnline, memory = container.loginMemory, scope = viewModelScope,
    )
    val login: StateFlow<LoginState> = logins.state

    init {
        // The login is there after a start without internet too, and is looked after when there is some.
        keepLogin()
        if (logins.state.value.loggedIn != null && !practice) viewModelScope.launch { if (network.isOnline()) runCatching { auth.loginKeeper?.invoke() } }
    }

    fun sendCode(phone: String) { logins.send(phone) }

    /** @param fromPhone whether it is the code of another phone and not the one from the SMS */
    fun confirmCode(code: String, fromPhone: Boolean = false) {
        viewModelScope.launch {
            (if (fromPhone) logins.confirmFromPhone(code) else logins.confirm(code)).join()
            keepLogin()
            val number = login.value.loggedIn ?: return@launch
            repo.profile.value?.let { repo.setProfile(it.copy(phone = number, isGuest = false)) }
            // The server knows this phone under another name now, so everything is sent again.
            syncedState = null
            if (backup.value) syncNow()
        }
    }

    /** The code of this phone, without internet. */
    val offlineLogin get() = container.offlineLogin

    /** Whether there is a code that opens something yet. */
    val codeReady: Boolean get() = practice || container.offlineLogin.ready

    private fun keepLogin() {
        if (practice) return
        auth.loginKeeper = if (login.value.loggedIn == null) null else ({
            auth.stayLoggedIn(container.offlineLogin).also { if (!it) { logins.ended(); auth.loginKeeper = null } }
        })
    }

    fun keepNumberForLater(phone: String) = logins.keepForLater(phone)

    fun clearLoginProblem() = logins.clearProblem()

    /** Whether Home should remind of logging in. */
    val remindOfLogin: StateFlow<Boolean> = combine(online, login, prefs.askLoginAfter) { online, login, after ->
        canLogIn && online && login.loggedIn == null && System.currentTimeMillis() >= after
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun remindLater() {
        viewModelScope.launch { prefs.setAskLoginAfter(System.currentTimeMillis() + 3 * 86_400_000L) }
    }

    /** Push the local screening data to Appwrite. Safe to call offline. */
    fun syncNow() {
        if (_syncing.value || !canBackUp) return
        if (practice) {
            syncedState = localState()
            _syncState.value = com.teamposhan.biomed.data.remote.AppwriteSyncRepository.SyncReport(message = tr("Everything is backed up"))
            return
        }
        if (!isOnline()) {
            _syncState.value = com.teamposhan.biomed.data.remote.AppwriteSyncRepository.SyncReport(
                message = tr("Saved on this phone. Backed up when you are online."), retryable = true,
            )
            return
        }
        viewModelScope.launch {
            _syncing.value = true
            val sending = localState()
            _syncState.value = com.teamposhan.biomed.data.remote.AppwriteSyncRepository.SyncReport(message = tr("Backing up…"))
            val report = runCatching {
                sync.syncAll(
                    profile = repo.profile.value,
                    children = repo.children.value,
                    sessions = repo.sessions.value,
                )
            }.getOrElse {
                com.teamposhan.biomed.data.remote.AppwriteSyncRepository.SyncReport(
                    failed = 1,
                    message = tr("Saved on this phone. Backed up when you are online."),
                )
            }
            if (report.failed == 0) syncedState = sending
            else nextSyncAt = System.currentTimeMillis() + SYNC_RETRY_MS
            _syncState.value = report
            _syncing.value = false
        }
    }

    /** DQ computed live from the answers collected so far, so the reviewer always sees it. */
    fun liveDq(): DevelopmentalQuotient? {
        val session = _session.value ?: return null
        if (session.answers.isEmpty()) return null
        val chrono = chronologicalMonthsOf(session)
        return Scoring.evaluate(session.ageMonthsAtAssessment, chrono, session.answers).dq
    }

    fun completeOnboarding(role: UserRole, profile: UserProfile) {
        _role.value = role
        val number = login.value.loggedIn
        repo.setProfile(if (number == null) profile else profile.copy(phone = number, isGuest = false))
        _onboarded.value = true
        viewModelScope.launch {
            prefs.setRole(role.name)
            prefs.setConsented(true)
            prefs.setOnboarded(true)
        }
    }

    /**
     * Makes [child] the one every screen shows.
     *
     * The open visit is closed when it belongs to someone else. It used to stay open, and the
     * report, growth and vaccine screens then showed one child's name over another child's
     * record and saved new measurements into the wrong one. Nothing is lost: the visit is on
     * disk and [startSession] finds it again.
     */
    fun setActiveChild(child: ChildProfile) {
        if (_session.value?.childId != child.id) {
            _session.value = null
            _lastGaze.value = null
        }
        _activeChild.value = child
        viewModelScope.launch { prefs.setActiveChild(child.id) }
    }

    fun logout() {
        viewModelScope.launch {
            // This phone first. Waiting for the server left the previous person signed in for
            // as long as the network took to fail.
            _activeChild.value = null
            _session.value = null
            _lastGaze.value = null
            repo.clearProfile()
            logins.forget()
            prefs.setOnboarded(false)
            prefs.setRole("")
            if (!practice) auth.signOut()
        }
    }

    // ---- the practice copy ------------------------------------------------

    private suspend fun practiceEmpty() {
        check(practice)
        _activeChild.value = null
        _session.value = null
        _lastGaze.value = null
        logins.forget()
        repo.clearAll()
        val language = prefs.currentLanguage()
        prefs.clear()
        if (language.isNotBlank()) prefs.setLanguage(language)
    }

    val pretendOffline get() = container.pretendOffline

    /** Whether the practice copy was filled or started before, also in an earlier run of the app. */
    var practiceBegun: Boolean
        get() = container.loginMemory.getBoolean("begun", false)
        private set(value) { container.loginMemory.edit().putBoolean("begun", value).apply() }

    /** As on the first day: the next page is the first one. */
    fun practiceAsNew() {
        viewModelScope.launch { practiceEmpty(); practiceBegun = true; _onboarded.value = false }
    }

    /** Three children of different ages, the first with a visit that is filled in. */
    fun practiceWithChildren() {
        viewModelScope.launch {
            practiceEmpty()
            practiceBegun = true
            Practice.fill(this@AppViewModel, repo)
            prefs.setOnboarded(true)
            _onboarded.value = true
        }
    }

    // ---- children -------------------------------------------------------

    fun addChild(child: ChildProfile) {
        repo.addChild(child)
        if (_activeChild.value == null) setActiveChild(child)
    }

    fun updateChild(child: ChildProfile) = repo.updateChild(child)

    /** Saves edits to the signed-in person's own profile. */
    fun updateProfile(profile: UserProfile) = repo.setProfile(profile)

    /**
     * Removes a child and everything recorded for them.
     *
     * Their sessions go too. Deleting the child alone would leave sessions pointing at an id
     * that no longer resolves — they would vanish from every screen while still occupying
     * the store and still syncing, and a later child could not reuse the id safely.
     *
     * The active child is cleared when it was the one deleted, otherwise the home screen
     * keeps rendering a profile that is gone.
     */
    fun deleteChild(childId: String) {
        val visits = repo.sessionsForChild(childId).map { it.id }
        sync.forget(childId, visits)
        visits.forEach { repo.deleteSession(it) }
        repo.removeChild(childId)
        if (_activeChild.value?.id == childId) {
            _session.value = null
            val next = repo.children.value.firstOrNull()
            if (next != null) setActiveChild(next) else _activeChild.value = null
        }
    }

    fun newChildId(): String = UUID.randomUUID().toString()

    fun ageMonths(child: ChildProfile): Float = AgeCalculator.assessmentMonths(child)

    /**
     * The age the current visit's questions are for: the open session's own age, so a visit
     * resumed after the child has grown into the next band keeps asking the same questions.
     */
    fun visitAgeMonths(child: ChildProfile): Float =
        _session.value?.takeIf { it.childId == child.id }?.ageMonthsAtAssessment?.takeIf { it > 0f }
            ?: ageMonths(child)

    fun chronologicalMonths(child: ChildProfile): Float = AgeCalculator.chronologicalMonths(child)
    fun correctedMonths(child: ChildProfile): Float? = AgeCalculator.correctedMonths(child)

    // ---- assessment session ---------------------------------------------

    /**
     * Resumes this child's open draft, or starts a new session if there is none.
     *
     * The in-memory session is not sufficient to decide: returning to Home, switching child
     * and coming back, or a process restart all leave `_session` null while a perfectly good
     * draft is still on disk. Guarding only on the in-memory value meant every tap on a
     * module card after that point minted a *fresh empty* session, which then became current
     * and made the completed modules look as though they had reset.
     */
    /**
     * A session is one **visit**, not one module.
     *
     * All three modules write into the same session, so re-opening a module that has already
     * been done has to return the session that holds its answers. It previously did not: the
     * check below was `status == DRAFT`, and finishing module 1 sets the status to COMPLETED,
     * so tapping module 1 again found no draft, minted an empty session and silently
     * discarded everything the visit had collected.
     *
     * The rule is therefore the calendar day rather than the status. Anything started today
     * for this child is the visit in progress, finished or not; tomorrow is a new visit.
     */
    fun startSession(child: ChildProfile, forceNew: Boolean = false): AssessmentSession {
        // forceNew is how "do it again" works. Resuming would overwrite the completed
        // record in place and the earlier result would vanish from the history; minting a
        // fresh session keeps both, each stamped with its own date, so the child's timeline
        // shows a repeat rather than a replacement.
        if (forceNew) return mintSession(child)
        return openVisit(child)?.also { _session.value = it } ?: mintSession(child)
    }

    /** The visit [startSession] would continue, or null when it would begin a new one. */
    private fun openVisit(child: ChildProfile): AssessmentSession? {
        _session.value?.takeIf { it.childId == child.id && startedToday(it) }?.let { return it }
        val visits = repo.sessionsForChild(child.id)
        // An older unfinished draft is still worth resuming: a visit interrupted yesterday
        // should continue rather than be abandoned half-answered.
        return visits.firstOrNull { startedToday(it) } ?: visits.firstOrNull { it.status == SessionStatus.DRAFT }
    }

    /** What should happen when a module is opened. */
    sealed interface Opening {
        /** Go straight in: nothing yet, or half-finished answers to carry on with. */
        data object Enter : Opening

        /** Finished before: offer that result, or a fresh run. */
        data class DoneBefore(val session: AssessmentSession) : Opening
    }

    /**
     * Decides without starting anything. A visit used to be created first and the question
     * asked second, so looking at an old result left an empty visit behind, and "see the
     * result" then opened that empty one.
     */
    fun openingOf(child: ChildProfile, module: Module): Opening {
        val open = openVisit(child)
        if (open != null && progressOf(open, child, module).resumable) return Opening.Enter
        return repo.sessionsForChild(child.id)
            .firstOrNull { moduleDone(it, child, module) }
            ?.let { Opening.DoneBefore(it) }
            ?: Opening.Enter
    }

    /** A brand-new session for this child, persisted and made current. */
    private fun mintSession(child: ChildProfile): AssessmentSession {
        val corrected = correctedMonths(child)
        // Doses already recorded are still given at the next visit. Starting empty reported
        // every earlier vaccine as overdue again.
        val given = repo.sessionsForChild(child.id)
            .firstOrNull { it.givenVaccines.isNotEmpty() }?.givenVaccines.orEmpty()
        val session = repo.newSession(child.id).copy(
            givenVaccines = given,
            ageMonthsAtAssessment = AgeCalculator.assessmentMonths(child),
            correctedAgeMonths = corrected,
            assessorRole = _role.value,
        ).let { new -> GrowthLog.fresh(repo.child(child.id) ?: child, repo.sessionsForChild(child.id))?.let { new.measured(child, it) } ?: new }
        repo.upsertSession(session)
        _session.value = session
        return session
    }

    /**
     * Which of the three modules a given session already holds a completed result for.
     *
     * Read from the stored result rather than from a flag, so it cannot disagree with what
     * the report will show.
     */
    enum class Module { MILESTONES, ATTENTION, VITAMIN_D }

    /**
     * How far through [module] this session is.
     *
     * Replaces the old `moduleDone`, which asked whether a result object existed. Scoring
     * runs on every answer to keep the home screen live, so that returned true after a single
     * question and made a barely-started module look finished.
     */
    fun progressOf(
        session: AssessmentSession?,
        child: ChildProfile?,
        module: Module,
    ): ModuleProgress.Progress {
        // The session's own age first: that is what chose its questions. Using today's age
        // made a finished visit look unfinished once the child grew into the next band.
        val age = session?.ageMonthsAtAssessment?.takeIf { it > 0f }
            ?: child?.let { ageMonths(it) } ?: 12f
        return ModuleProgress.of(session, age, module.toDomain())
    }

    fun moduleDone(session: AssessmentSession?, child: ChildProfile?, module: Module): Boolean =
        progressOf(session, child, module).complete

    private fun Module.toDomain(): ModuleProgress.Module = when (this) {
        Module.MILESTONES -> ModuleProgress.Module.MILESTONES
        Module.ATTENTION -> ModuleProgress.Module.ATTENTION
        Module.VITAMIN_D -> ModuleProgress.Module.VITAMIN_D
    }

    /** Whether this session belongs to the visit happening now. */
    private fun startedToday(session: AssessmentSession): Boolean =
        java.time.Instant.ofEpochMilli(session.startedAt)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate() == java.time.LocalDate.now()

    /**
     * Every milestone in this category the child should already have reached, oldest band
     * first. A child first seen at 11 months is asked the earlier questions too - that is
     * how a delay becomes visible rather than being skipped over.
     */
    fun questionsFor(category: AssessmentCategory): List<MilestoneQuestion> {
        val age = _session.value?.ageMonthsAtAssessment
            ?: _activeChild.value?.let { ageMonths(it) } ?: 0f
        return MilestoneBank.asked(age, category)
    }

    /** The band the child's own age falls in, for marking earlier questions as catch-up. */
    fun currentBand(): AgeBand {
        val age = _session.value?.ageMonthsAtAssessment
            ?: _activeChild.value?.let { ageMonths(it) } ?: 0f
        return AgeBand.forAge(age)
    }

    fun answer(questionId: String, category: AssessmentCategory, response: ResponseType) {
        val current = _session.value ?: return
        // The same skill asked at a younger age has the same answer, and is not asked again.
        val also = MilestoneBank.answeredBy(questionId, current.ageMonthsAtAssessment).filter { it.id != questionId }.map { it.id to it.category }
        val answered = listOf(questionId to category) + also
        val updated = current.answers.filterNot { old -> answered.any { it.first == old.questionId } } + answered.map { (id, kind) ->
            AssessmentAnswer(
                questionId = id,
                category = kind,
                response = response,
                // A parent tells what the child does at home; a worker sees it done.
                evidence = if (current.assessorRole == UserRole.PARENT) EvidenceSource.CAREGIVER_REPORT else EvidenceSource.OBSERVATION,
            )
        }
        // Score on every answer, not only at submit.
        //
        // `finalize()` used to be the only place categoryResults and dq were computed, and
        // it runs only if the caregiver completes the review-and-submit flow. Anyone who
        // answered a category and backed out left the session with empty results — so the
        // home screen showed the module as not started, the child profile showed nothing,
        // and the report had no domains in it, even though every answer was safely on disk.
        // Re-scoring here costs a few milliseconds and keeps every screen truthful.
        persist(rescored(current.copy(answers = updated)))
    }

    /**
     * Recomputes the derived results for a session from its current answers.
     *
     * Deliberately does not set `completedAt` or change the status: this is a live view of
     * an assessment in progress, and marking it complete is still an explicit act.
     */
    private fun rescored(session: AssessmentSession): AssessmentSession {
        // Once a composite exists it must follow the answers, or the home screen keeps
        // showing a band worked out from answers that have since changed.
        if (session.composite != null) return withComposite(session)
        if (session.answers.isEmpty()) return session
        val scoring = Scoring.evaluate(session.ageMonthsAtAssessment, chronologicalMonthsOf(session), session.answers)
        return session.copy(
            categoryResults = scoring.categories,
            dq = scoring.dq,
        )
    }

    /** Records one nutrition feeding-practice answer against the live session. */
    fun answerNutrition(questionId: String, response: ResponseType) {
        val current = _session.value ?: return
        persist(
            withComposite(
                current.copy(nutritionAnswers = current.nutritionAnswers + (questionId to response))
            )
        )
        // Asked again among the things about the home, where the answer is now known.
        NutritionQuestionBank.askedAgainAs[questionId]?.let { answerNutritionBackground(it, response) }
    }

    /** Records one background risk factor against the child, not the session. */
    fun answerNutritionBackground(questionId: String, response: ResponseType) {
        val child = _activeChild.value ?: return
        val updated = child.copy(
            nutritionBackground = child.nutritionBackground + (questionId to response),
        )
        repo.updateChild(updated)
        _activeChild.value = updated
    }

    /** Records one early-marker answer against the live session. */
    fun answerMarker(questionId: String, response: ResponseType) {
        val current = _session.value ?: return
        persist(current.copy(markerAnswers = current.markerAnswers + (questionId to response)))
    }

    /** Answers recorded so far for the live session. */
    fun markerAnswers(): Map<String, ResponseType> = _session.value?.markerAnswers ?: emptyMap()

    fun saveGrowth(measurement: GrowthMeasurement) {
        val current = _session.value ?: return
        val child = repo.child(current.childId)
        val z = child?.let {
            GrowthStandards.z(
                sex = it.sex,
                ageMonths = current.ageMonthsAtAssessment,
                weightKg = measurement.weightKg,
                heightCm = measurement.heightCm,
                muacMm = measurement.muacMm,
            )
        }
        persist(withComposite(current.copy(growth = measurement, growthZ = z, nutritionAnswers = current.nutritionAnswers + current.knownBy(measurement.weightKg))))
    }

    /** A newer version of the app, until it is installed or put off for a day. */
    private val _update = MutableStateFlow<Update?>(null)
    val update: StateFlow<Update?> = _update.asStateFlow()

    fun lookForUpdate() {
        if (practice || _update.value != null) return
        viewModelScope.launch {
            val found = if (network.isOnline()) AppUpdate.look() else null
            val memory = container.loginMemory
            if (found != null && (memory.getString("update_later", null) != found.version || System.currentTimeMillis() - memory.getLong("update_later_at", 0) > 86_400_000L)) _update.value = found
        }
    }

    fun updateLater() {
        val version = _update.value?.version ?: return
        container.loginMemory.edit().putString("update_later", version).putLong("update_later_at", System.currentTimeMillis()).apply()
        _update.value = null
    }

    /** A visit that starts with a weight and height of the last few days, so that nobody asks for them again. */
    private fun AssessmentSession.measured(child: ChildProfile, entry: GrowthLog.Entry): AssessmentSession = copy(
        growth = GrowthMeasurement(dateMillis = noonOf(entry.day), weightKg = entry.weightKg, heightCm = entry.heightCm, muacMm = entry.muacMm),
        growthZ = GrowthStandards.z(child.sex, ageMonthsAtAssessment, entry.weightKg, entry.heightCm, entry.muacMm),
        nutritionAnswers = nutritionAnswers + knownBy(entry.weightKg),
    )

    /** "Was the child weighed recently?" need not be asked of somebody who has just written the weight down. */
    private fun AssessmentSession.knownBy(weightKg: Float?): Map<String, ResponseType> =
        if (weightKg == null) emptyMap() else NutritionQuestionBank.forAge(ageMonthsAtAssessment).filter { it.id in NutritionQuestionBank.weighed && it.id !in nutritionAnswers }.associate { it.id to ResponseType.YES_OBSERVED }

    private fun noonOf(day: Long) = java.time.LocalDate.ofEpochDay(day).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** The plus button: a weight and height of today or of a day before, on every chart from now on. */
    fun addMeasurement(child: ChildProfile, new: Measured) {
        val now = repo.child(child.id) ?: child
        updateChild(now.copy(measurements = now.measurements.filterNot { it.day == new.day } + new))
        if (_activeChild.value?.id == child.id) _activeChild.value = repo.child(child.id)
        // The check that is open takes it over.
        val open = _session.value
        if (open != null && open.childId == child.id && open.status == SessionStatus.DRAFT && startedToday(open) && new.day == today()) {
            saveGrowth(GrowthMeasurement(weightKg = new.weightKg, heightCm = new.heightCm, muacMm = new.muacMm))
        }
    }

    /** Takes back one that was added on its own. What belongs to a visit stays with the visit. */
    fun removeMeasurement(child: ChildProfile, day: Long) {
        val now = repo.child(child.id) ?: return
        updateChild(now.copy(measurements = now.measurements.filterNot { it.day == day }))
        if (_activeChild.value?.id == child.id) _activeChild.value = repo.child(child.id)
    }

    fun saveGaze(result: AttentionResult, replay: SessionReplay) {
        val current = _session.value ?: return
        val earlier = current.attention
        // A second try that saw too little must not wipe out a good one from the same visit.
        val keep = earlier != null && earlier.calibrated && !earlier.inconclusive && result.inconclusive
        if (!keep) persist(withComposite(current.copy(attention = result)))
        _lastGaze.value = GazePlayed(current.id, result, replay, keep)
    }

    /** The child's last watching game from an earlier visit that is worth comparing with. */
    fun gazeBefore(): AttentionResult? {
        val current = _session.value ?: return null
        return sessions.value
            .filter { it.childId == current.childId && it.id != current.id && it.startedAt < current.startedAt }
            .sortedByDescending { it.startedAt }
            .mapNotNull { it.attention }
            .firstOrNull { it.calibrated && !it.advancedView && GazeSummary.outcome(it) != Reading.Outcome.NOT_ENOUGH }
    }

    /**
     * Latitude of the last successful location fix, for the offline sun-window calculation.
     *
     * Null when location was never granted or never obtained — the sun card then simply
     * does not appear, rather than guessing a latitude for a country spanning 8 to 37 degrees.
     */
    fun lastKnownLatitude(): Double? = repo.profile.value?.latitude

    /** Records one vitamin D sign-check or counselling answer. */
    fun answerVitaminD(questionId: String, response: ResponseType) {
        val current = _session.value ?: return
        persist(
            withComposite(
                current.copy(vitaminDAnswers = current.vitaminDAnswers + (questionId to response))
            )
        )
    }

    /**
     * Stores a skin-tone reading.
     *
     * Only the ITA angle is kept. The pixel patches are discarded with the frame: they are
     * an image of a child, they add nothing the angle does not already carry, and keeping
     * them would turn an offline screening record into a photo store.
     */
    fun setSkinIta(itaDegrees: Double) {
        val current = _session.value ?: return
        persist(withComposite(current.copy(skinItaDegrees = itaDegrees)))
    }

    val photometer get() = container.photometer

    /** Keeps the measurement of a sample with both lights; measured again, the newer one counts. */
    fun setUrineReadings(readings: List<UrineReading>) {
        val current = _session.value ?: return
        persist(current.copy(urineTest = readings.fold(current.urineTest ?: UrineTest(), UrineTest::with)))
    }

    fun forgetUrineTest() {
        val current = _session.value ?: return
        if (current.urineTest != null) persist(current.copy(urineTest = null))
    }

    /** Records whether the infant is actually receiving the daily drops. */
    fun setProphylaxisStatus(status: ProphylaxisStatus) {
        val current = _session.value ?: return
        persist(withComposite(current.copy(prophylaxisStatus = status.name)))
    }

    /**
     * Completes module 3.
     *
     * The stored [VitaminDResult] is kept for the composite risk engine and the report, but
     * it now carries a referral decision rather than a risk score: the band is PRIORITY when
     * a rickets sign needs urgent attention, REVIEW when any sign was seen, MONITOR when the
     * infant is not receiving the recommended drops, and ON_TRACK otherwise.
     */
    fun completeVitaminD() {
        val current = _session.value ?: return
        val screen = RicketsScreenResult.evaluate(current.vitaminDAnswers)
        val status = runCatching { ProphylaxisStatus.valueOf(current.prophylaxisStatus) }
            .getOrDefault(ProphylaxisStatus.NOT_ASKED)
        val child = repo.child(current.childId)
        val advice = ProphylaxisAdvice.forAge(current.ageMonthsAtAssessment)
        val adherence = AdherenceOutcome.evaluate(status, advice)

        // Rickets signs outrank the risk score: a sign is something seen on the child,
        // whereas the score is a prior built from factors. A present sign must never be
        // softened by a low score.
        val risk = VitaminDRiskModel.assess(
            skinType = SkinType.fromIta(current.skinItaDegrees),
            answers = current.vitaminDAnswers,
            ageMonths = current.ageMonthsAtAssessment,
            prophylaxis = status,
            // The page shows this same sum. Without the place here, the saved result could be
            // milder than the one the family had just been shown.
            sunWindowAvailable = SunWindow.reachable(lastKnownLatitude(), LocalDate.now().dayOfYear),
        )
        val band = when {
            screen.urgent -> RiskBand.PRIORITY
            screen.refer -> RiskBand.REVIEW
            risk.tier == VitaminDRiskModel.Tier.HIGH -> RiskBand.REVIEW
            adherence.needsFollowUp || screen.unsure.isNotEmpty() -> RiskBand.MONITOR
            risk.tier == VitaminDRiskModel.Tier.MODERATE -> RiskBand.MONITOR
            else -> RiskBand.ON_TRACK
        }

        val notes = buildList {
            screen.signsPresent.forEach { add(it.question) }
            if (adherence.needsFollowUp) add(adherence.message)
            risk.present.sortedByDescending { it.points }.forEach { add(it.label) }
            VitaminDCounselling.triggered(current.vitaminDAnswers, current.ageMonthsAtAssessment)
                .forEach { add(it.advice) }
        }

        persist(
            withComposite(
                current.copy(
                    vitaminD = VitaminDResult(
                        // Retained for schema compatibility; no longer a risk score.
                        // Now the risk score rather than a sign count.
                        score = risk.points,
                        band = band,
                        factors = notes,
                    )
                )
            )
        )
    }

    /**
     * Updates the composite risk band from whatever the session currently holds.
     *
     * Called as each module finishes rather than only at the end, so the band shown on the
     * home screen and the child profile reflects what has actually been measured so far.
     */
    private fun withComposite(session: AssessmentSession): AssessmentSession {
        val chrono = chronologicalMonthsOf(session)
        val scoring = Scoring.evaluate(session.ageMonthsAtAssessment, chrono, session.answers)
        // Vaccines are due by actual age, also for a child born early.
        val overdue = ImmunizationSchedule.overdueFraction(
            (chrono * 30.4375f).toInt(), session.givenVaccines.toSet(),
        )
        val answered = session.answers.isNotEmpty()
        return session.copy(
            categoryResults = if (answered) scoring.categories else session.categoryResults,
            dq = if (answered) scoring.dq else session.dq,
            composite = CompositeRiskEngine.compute(
                categories = scoring.categories,
                redFlags = scoring.redFlags,
                dq = scoring.dq,
                growthZ = session.growthZ,
                attention = session.attention,
                vitaminD = session.vitaminD,
                overdueFraction = overdue,
                muac = GrowthInterpretation.muacBand(session.growth?.muacMm, session.ageMonthsAtAssessment),
            ),
        )
    }

    fun toggleVaccine(id: String) {
        val current = _session.value ?: return
        val given = current.givenVaccines - ImmunizationSchedule.NONE_GIVEN
        persist(rescored(current.copy(givenVaccines = if (id in given) given - id else given + id)))
    }

    /** Ticks several doses at once, for a card that is complete up to today. */
    fun giveVaccines(ids: List<String>) {
        val current = _session.value ?: return
        persist(rescored(current.copy(givenVaccines = (current.givenVaccines - ImmunizationSchedule.NONE_GIVEN + ids).distinct())))
    }

    /** Someone looked, and no dose has been given. */
    fun noVaccines() {
        val current = _session.value ?: return
        persist(rescored(current.copy(givenVaccines = listOf(ImmunizationSchedule.NONE_GIVEN))))
    }

    fun scoredCategories(): List<com.teamposhan.biomed.data.model.CategoryResult> {
        val current = _session.value ?: return emptyList()
        return Scoring.evaluate(
            assessedAgeMonths = current.ageMonthsAtAssessment,
            chronologicalMonths = chronologicalMonthsOf(current),
            answers = current.answers,
        ).categories
    }

    fun finalize(): AssessmentSession? {
        val current = _session.value ?: return null
        val finalized = withComposite(current).copy(
            completedAt = System.currentTimeMillis(),
            status = SessionStatus.COMPLETED,
        )
        repo.upsertSession(finalized)
        _session.value = finalized
        return finalized
    }

    private fun chronologicalMonthsOf(session: AssessmentSession): Float {
        val child = repo.child(session.childId) ?: return session.ageMonthsAtAssessment
        // The child's age on the day of the visit, not today: a session resumed or edited
        // later was still answered for the age they were then.
        return AgeCalculator.chronologicalMonths(child, epochDayOf(session.startedAt))
    }

    private companion object {
        /** Wait after a failed automatic sync before trying again. */
        const val SYNC_RETRY_MS = 30_000L
    }

    private fun persist(session: AssessmentSession) {
        repo.upsertSession(session)
        _session.value = session
    }
}

class AppViewModelFactory(private val container: PoshanContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = AppViewModel(container) as T
}
