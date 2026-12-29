@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.local.PoshanContainer
import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.data.model.AssessmentSession
import com.teamposhan.biomed.data.model.AttentionResult
import com.teamposhan.biomed.data.model.GrowthMeasurement
import com.teamposhan.biomed.data.model.Sex
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.data.remote.AppUpdate
import com.teamposhan.biomed.domain.age.AgeCalculator
import com.teamposhan.biomed.domain.attention.stoodOut
import com.teamposhan.biomed.domain.growth.GrowthLog
import com.teamposhan.biomed.domain.growth.GrowthStandards
import com.teamposhan.biomed.domain.growth.SampleGrowthData
import com.teamposhan.biomed.domain.markers.EarlyMarkerBank
import com.teamposhan.biomed.domain.nutrition.NutritionQuestionBank
import com.teamposhan.biomed.domain.report.ReportBuilder
import com.teamposhan.biomed.domain.risk.ProphylaxisStatus
import com.teamposhan.biomed.gaze.SessionPlan
import com.teamposhan.biomed.locale.AppLocale
import com.teamposhan.biomed.text.epochDayOf
import com.teamposhan.biomed.text.today
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.BarRoom
import com.teamposhan.biomed.ui.components.NavItem
import com.teamposhan.biomed.ui.components.PillBar
import com.teamposhan.biomed.ui.components.PoshanLoader
import com.teamposhan.biomed.ui.components.PoshanScaffold
import com.teamposhan.biomed.ui.components.ProvideSpeaker
import com.teamposhan.biomed.ui.components.ReadAloudAction
import com.teamposhan.biomed.ui.components.RepeatModuleDialog
import com.teamposhan.biomed.ui.components.UpdateDialog
import com.teamposhan.biomed.ui.dev.DeveloperFrame
import com.teamposhan.biomed.ui.dev.DeveloperMode
import com.teamposhan.biomed.ui.dev.SampleFrame
import com.teamposhan.biomed.ui.navigation.Routes
import com.teamposhan.biomed.ui.screens.AboutAction
import com.teamposhan.biomed.ui.screens.AboutScreen
import com.teamposhan.biomed.ui.screens.AssessmentIntroScreen
import com.teamposhan.biomed.ui.screens.AssessmentResultsScreen
import com.teamposhan.biomed.ui.screens.AssessmentReviewScreen
import com.teamposhan.biomed.ui.screens.Backup
import com.teamposhan.biomed.ui.screens.CategoryIntroScreen
import com.teamposhan.biomed.ui.screens.CategoryOverviewScreen
import com.teamposhan.biomed.ui.screens.CategoryReviewScreen
import com.teamposhan.biomed.ui.screens.ChildFormScreen
import com.teamposhan.biomed.ui.screens.ChildListScreen
import com.teamposhan.biomed.ui.screens.ChildSwitcherAction
import com.teamposhan.biomed.ui.screens.ChildTimelineScreen
import com.teamposhan.biomed.ui.screens.CodeScreen
import com.teamposhan.biomed.ui.screens.ConsentScreen
import com.teamposhan.biomed.ui.screens.EarlyMarkerIntroScreen
import com.teamposhan.biomed.ui.screens.EarlyMarkerQuestionScreen
import com.teamposhan.biomed.ui.screens.EarlyMarkerResultScreen
import com.teamposhan.biomed.ui.screens.GrowthChartDetailScreen
import com.teamposhan.biomed.ui.screens.GrowthChartsHubScreen
import com.teamposhan.biomed.ui.screens.GrowthPoint
import com.teamposhan.biomed.ui.screens.GuideScreen
import com.teamposhan.biomed.ui.screens.HomeScreen
import com.teamposhan.biomed.ui.screens.ImmunizationScreen
import com.teamposhan.biomed.ui.screens.LanguageScreen
import com.teamposhan.biomed.ui.screens.LoginReminder
import com.teamposhan.biomed.ui.screens.MeasureScreen
import com.teamposhan.biomed.ui.screens.ModuleDetail
import com.teamposhan.biomed.ui.screens.ModuleDetailScreen
import com.teamposhan.biomed.ui.screens.NumberScreen
import com.teamposhan.biomed.ui.screens.NutritionBackgroundScreen
import com.teamposhan.biomed.ui.screens.NutritionQuestionScreen
import com.teamposhan.biomed.ui.screens.NutritionResultScreen
import com.teamposhan.biomed.ui.screens.PermissionsScreen
import com.teamposhan.biomed.ui.screens.ProfileAction
import com.teamposhan.biomed.ui.screens.ProfileScreen
import com.teamposhan.biomed.ui.screens.ProfileSetupScreen
import com.teamposhan.biomed.ui.screens.QuestionScreen
import com.teamposhan.biomed.ui.screens.ReportScreen
import com.teamposhan.biomed.ui.screens.TimelineScreen
import com.teamposhan.biomed.ui.screens.UserTypeScreen
import com.teamposhan.biomed.ui.screens.VitaminDScreen
import com.teamposhan.biomed.ui.screens.YourCodeScreen
import com.teamposhan.biomed.ui.screens.aboutSpokenText
import com.teamposhan.biomed.ui.screens.categoryName
import com.teamposhan.biomed.ui.screens.gaze.GazeIntroScreen
import com.teamposhan.biomed.ui.screens.gaze.GazeResultScreen
import com.teamposhan.biomed.ui.screens.gaze.GazeSessionScreen
import com.teamposhan.biomed.ui.screens.growthHistoryFor
import com.teamposhan.biomed.ui.theme.PoshanTheme

// Children is reached from the app-bar action on Home rather than a tab: switching child
// is a context change, not a destination, and it kept stealing a third of the bottom bar.
@Composable
private fun bottomItems() = listOf(
    NavItem(Routes.HOME, tr("Home"), Icons.Filled.Home),
    NavItem(Routes.TIMELINE, tr("Timeline"), Icons.Filled.Timeline),
    NavItem(Routes.REPORT, tr("Report"), Icons.Filled.BarChart),
)

@Composable
fun PoshanApp(container: PoshanContainer, nav: NavHostController = rememberNavController(), developer: DeveloperMode? = null, updates: Boolean = false) {
    val vm: AppViewModel = viewModel(key = if (container.practice) "practice" else null, factory = AppViewModelFactory(container))

    // Push local changes to the cloud every few seconds for as long as the app is open.
    //
    // Every answer is written to disk the instant it is tapped, so local data is never at
    // risk — but a device that is only synced at the end of a session loses everything if
    // it is lost or wiped mid-visit, and a worker moving between households may not reopen
    // the app for hours. Each tick is a no-op when offline or when a sync is already in
    // flight, so this costs nothing without a connection.
    DisposableEffect(Unit) {
        vm.startContinuousSync()
        onDispose { vm.stopContinuousSync() }
    }

    if (container.practice && developer != null) {
        val sample by developer.sample.collectAsState()
        if (sample) SampleFrame(developer, vm) { Shell(vm, nav) } else DeveloperFrame(developer, vm, nav) { Shell(vm, nav) }
    } else PoshanTheme {
        Shell(vm, nav)
        val update by vm.update.collectAsState()
        val context = LocalContext.current
        // On coming back too: the app often stays open for days.
        if (updates) LifecycleResumeEffect(Unit) { vm.lookForUpdate(); onPauseOrDispose { } }
        update?.let { new -> UpdateDialog(new, { AppUpdate.fetch(context, new, it) }, { AppUpdate.install(context, it) }, vm::updateLater) }
    }
}

@Composable
private fun Shell(vm: AppViewModel, nav: NavHostController) {
        // Wait until we know whether onboarding is done, so the app resumes where it left off.
        val onboarded by vm.onboarded.collectAsState()
        when (val done = onboarded) {
            null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { PoshanLoader() }
            else -> ProvideSpeaker { Pages(vm, nav, if (done) Routes.HOME else Routes.LANGUAGE) }
        }
}

@Composable
private fun Pages(vm: AppViewModel, nav: NavHostController, start: String) {
    val role by vm.role.collectAsState()
    val children by vm.children.collectAsState()
    val activeChild by vm.activeChild.collectAsState()
    val session by vm.session.collectAsState()
    val sessions by vm.sessions.collectAsState()
    // Typed once on the sign-in page; the profile page starts from it instead of asking again.
    var phone by rememberSaveable { mutableStateOf("") }

    val child = activeChild
    val visitAge = child?.let { vm.visitAgeMonths(it) } ?: 12f
    val about = child?.let { "${it.name} · ${AgeCalculator.real(it)}" }
    val mine = sessions.filter { it.childId == child?.id }
    // Derived from observed state, and preferring the visit in progress. Reading the repository
    // directly did not recompose when an answer was saved, so finished parts kept showing as
    // not started.
    val latest = child?.let { c -> session?.takeIf { it.childId == c.id } ?: mine.maxByOrNull { it.startedAt } }
    val home = { nav.popBackStack(Routes.HOME, inclusive = false) }

    val motion = MaterialTheme.motionScheme
    Box(Modifier.fillMaxSize()) {
    NavHost(
        navController = nav,
        startDestination = start,
        enterTransition = { slideInHorizontally(motion.defaultSpatialSpec()) { it / 8 } + fadeIn(motion.defaultEffectsSpec()) },
        exitTransition = { fadeOut(motion.fastEffectsSpec()) },
        popEnterTransition = { fadeIn(motion.defaultEffectsSpec()) },
        popExitTransition = { slideOutHorizontally(motion.fastSpatialSpec()) { it / 8 } + fadeOut(motion.fastEffectsSpec()) },
    ) {
        // ---- first run --------------------------------------------------------

        composable(Routes.LANGUAGE) {
            LanguageScreen(current = AppLocale.current()) { code ->
                vm.setLanguage(code)
                nav.navigate(Routes.GUIDE)
            }
        }
        composable(Routes.GUIDE) { GuideScreen(onBack = { nav.popBackStack() }) { nav.navigate(Routes.LOGIN) } }
        // Also opened from Home and the profile, by somebody who went on without a number.
        // In developer mode these pages are shown the way a new person sees them.
        val later = !vm.practice && (start == Routes.HOME || vm.onboarded.value == true)
        composable(Routes.LOGIN) {
            val login by vm.login.collectAsState()
            val online by vm.online.collectAsState()
            fun on(number: String) {
                phone = number
                if (login.loggedIn == null) vm.keepNumberForLater(number)
                if (later) nav.popBackStack() else nav.navigate(Routes.CONSENT)
            }
            // The code page follows the SMS, not the button.
            var asked by remember { mutableStateOf(false) }
            LaunchedEffect(login.busy, asked) {
                if (asked && !login.busy) { asked = false; if (login.problem == null && login.ticket != null) nav.navigate(Routes.LOGIN_CODE) }
            }
            NumberScreen(
                login, online = online, canLogIn = vm.canLogIn, later = later, onBack = { nav.popBackStack() },
                onSend = { vm.sendCode(it); asked = true }, onTyping = vm::clearLoginProblem, onWithout = ::on,
                onOtherPhone = { vm.keepNumberForLater(it); nav.navigate(Routes.LOGIN_PHONE) },
            )
        }
        for ((route, fromPhone) in listOf(Routes.LOGIN_CODE to false, Routes.LOGIN_PHONE to true)) composable(route) {
            val login by vm.login.collectAsState()
            CodeScreen(
                login, onBack = { vm.clearLoginProblem(); nav.popBackStack() }, onCode = { vm.confirmCode(it, fromPhone) }, onAgain = { vm.sendCode(login.phone) },
                fromPhone = fromPhone,
                onOther = {
                    vm.clearLoginProblem()
                    if (fromPhone) nav.popBackStack(Routes.LOGIN, inclusive = false) else { vm.keepNumberForLater(login.phone); nav.navigate(Routes.LOGIN_PHONE) { popUpTo(Routes.LOGIN) } }
                },
                onTyping = vm::clearLoginProblem,
                onLater = { phone = login.phone; vm.clearLoginProblem(); if (later) home() else nav.navigate(Routes.CONSENT) },
                onDone = {
                    phone = login.phone
                    // What agreeing means is asked after the login, once.
                    if (later && vm.backup.value) home() else nav.navigate(Routes.CONSENT) { popUpTo(Routes.LOGIN) { inclusive = true } }
                },
            )
        }
        composable(Routes.YOUR_CODE) {
            YourCodeScreen(
                ready = vm.codeReady, code = vm.offlineLogin::code, secondsLeft = vm.offlineLogin::secondsLeft,
                phones = { runCatching { vm.offlineLogin.phones() }.getOrNull() }, onRemove = { runCatching { vm.offlineLogin.remove(it.id) } },
                onLogIn = { nav.navigate(Routes.LOGIN) }, onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.CONSENT) {
            ConsentScreen(vm.canBackUp, onBack = { nav.popBackStack() }) {
                // The copy is part of what was agreed to. Home has the switch to stop it.
                vm.setBackup(true)
                if (later) home() else nav.navigate(Routes.PERMISSIONS)
            }
        }
        composable(Routes.PERMISSIONS) { PermissionsScreen(onBack = { nav.popBackStack() }) { nav.navigate(Routes.USER_TYPE) } }
        composable(Routes.USER_TYPE) {
            UserTypeScreen(onBack = { nav.popBackStack() }) { picked ->
                vm.setRoleHint(picked)
                nav.navigate(Routes.PROFILE_SETUP)
            }
        }
        composable(Routes.PROFILE_SETUP) {
            ProfileSetupScreen(role = role, initialPhone = phone, onBack = { nav.popBackStack() }) { profile ->
                vm.completeOnboarding(role, profile)
                nav.navigate(Routes.HOME) { popUpTo(Routes.LANGUAGE) { inclusive = true } }
            }
        }

        // ---- the two tabs -----------------------------------------------------

        composable(Routes.HOME) {
            val remind by vm.remindOfLogin.collectAsState()
            val syncState by vm.syncState.collectAsState()
            val syncing by vm.syncing.collectAsState()
            val backup by vm.backup.collectAsState()
            MainShell(
                nav, Routes.HOME, stringResource(R.string.app_name), compact = true,
                actions = {
                    ReadAloudAction({
                        if (child == null) tr("No child added yet. Tap add child to begin.")
                        else "${child.name}, ${AgeCalculator.real(child)}. " + tr("Tap the highlighted card to continue the screening.")
                    })
                    AboutAction(onClick = { nav.navigate(Routes.ABOUT) })
                    ProfileAction(onClick = { nav.navigate(Routes.PROFILE) })
                    ChildSwitcherAction(child = child, childCount = children.size, onClick = { nav.navigate(Routes.CHILD_LIST) })
                },
            ) {
                // Set when someone opens a part this child has already finished: its name, where
                // it leads, and the visit that holds the finished result.
                var repeat by remember { mutableStateOf<Triple<String, String, AssessmentSession>?>(null) }

                // Opens a part of the visit, asking first if it has been done before.
                // Half-finished ones resume silently: the saved answers simply show through.
                fun open(module: AppViewModel.Module, name: String, route: String) {
                    if (child == null) return nav.navigate(Routes.CHILD_FORM)
                    when (val opening = vm.openingOf(child, module)) {
                        is AppViewModel.Opening.DoneBefore -> repeat = Triple(name, route, opening.session)
                        AppViewModel.Opening.Enter -> {
                            vm.startSession(child)
                            nav.navigate(route)
                        }
                    }
                }

                repeat?.let { (name, route, done) ->
                    RepeatModuleDialog(
                        moduleName = name,
                        completedAt = done.completedAt ?: done.startedAt,
                        onViewResult = {
                            repeat = null
                            nav.navigate(Routes.sessionReport(done.id))
                        },
                        onRepeat = {
                            repeat = null
                            // A separate assessment, so the earlier one survives with its own
                            // date instead of being written over.
                            child?.let { vm.startSession(it, forceNew = true) }
                            nav.navigate(route)
                        },
                        onDismiss = { repeat = null },
                    )
                }

                HomeScreen(
                    role = role,
                    child = child,
                    latest = latest,
                    sessions = mine,
                    login = if (remind) LoginReminder({ nav.navigate(Routes.LOGIN) }, vm::remindLater) else null,
                    backup = if (vm.canBackUp) Backup(backup, syncing, syncState?.message, syncState?.failed == 0) else null,
                    onBackup = vm::setBackup,
                    onSync = { vm.syncNow() },
                    onStartAssessment = { open(AppViewModel.Module.MILESTONES, tr("Growth and everyday skills"), Routes.ASSESSMENT_INTRO) },
                    // Under two years the questions are the whole part; after that the game comes first.
                    onAttention = {
                        val young = child != null && vm.visitAgeMonths(child) < SessionPlan.MIN_MONTHS
                        open(AppViewModel.Module.ATTENTION, tr("Looking and attention"), if (young) Routes.EARLY_MARKERS_INTRO else Routes.ATTENTION_INTRO)
                    },
                    onVitaminD = { open(AppViewModel.Module.VITAMIN_D, tr("Sunlight and vitamin D"), Routes.VITAMIN_D) },
                    onImmunization = {
                        if (child == null) nav.navigate(Routes.CHILD_FORM) else {
                            vm.startSession(child)
                            nav.navigate(Routes.IMMUNIZATION)
                        }
                    },
                    onReport = { nav.navigate(Routes.REPORT) },
                    onAddChild = { nav.navigate(Routes.CHILD_FORM) },
                    onOpenChild = { if (child == null) nav.navigate(Routes.CHILD_LIST) else nav.navigate(Routes.childDetail(child.id)) },
                    onGrowthCharts = { nav.navigate(Routes.GROWTH) },
                )
            }
        }

        composable(Routes.TIMELINE) {
            MainShell(nav, Routes.TIMELINE, tr("Timeline"), subtitle = about) {
                TimelineScreen(
                    child = child, sessions = mine,
                    onStart = {
                        if (child != null) {
                            // A finished visit stays as it is; this check is a new one.
                            vm.startSession(child, forceNew = vm.openingOf(child, AppViewModel.Module.MILESTONES) is AppViewModel.Opening.DoneBefore)
                            nav.navigate(Routes.ASSESSMENT_INTRO)
                        }
                    },
                    onOpenReport = { nav.navigate(Routes.sessionReport(it.id)) },
                    onOpenCharts = { nav.navigate(Routes.GROWTH) },
                    onMeasure = { nav.navigate(Routes.MEASURE) },
                    onAddChild = { nav.navigate(Routes.CHILD_FORM) },
                )
            }
        }

        composable(Routes.REPORT) {
            MainShell(
                nav, Routes.REPORT, tr("Report"), subtitle = about,
                actions = { ReadAloudAction({ child?.let { ReportBuilder.build(it, latest) } ?: tr("No child selected.") }) },
            ) {
                ReportScreen(
                    child = child,
                    session = latest,
                    history = mine,
                    doctorName = vm.profile.value?.doctorName.orEmpty(),
                    doctorPhone = vm.profile.value?.doctorPhone.orEmpty(),
                    onOpenModule = { nav.navigate(Routes.moduleDetail(it.name)) },
                    onOpenChart = { metric, sample -> nav.navigate(Routes.growthChart(metric.name, sample)) },
                )
            }
        }

        // ---- children and profile ---------------------------------------------

        composable(Routes.CHILD_LIST) {
            Page(nav, tr("Children")) {
                ChildListScreen(
                    children = children,
                    onOpen = { chosen ->
                        // Choosing a child is choosing who the home page is about.
                        vm.setActiveChild(chosen)
                        home()
                    },
                    onEdit = { nav.navigate(Routes.childEdit(it.id)) },
                    onDelete = { vm.deleteChild(it.id) },
                    onAdd = { nav.navigate(Routes.CHILD_FORM) },
                )
            }
        }

        composable(Routes.CHILD_FORM) {
            val me = vm.profile.value
            val own = role == UserRole.PARENT
            ChildFormScreen(
                existing = null, createdBy = role,
                parentName = if (own) me?.displayName.orEmpty() else "", parentMobile = if (own) me?.phone.orEmpty() else "", village = me?.location.orEmpty(),
                onBack = { nav.popBackStack() },
            ) { added ->
                vm.addChild(added)
                vm.setActiveChild(added)
                home()
            }
        }

        composable(Routes.CHILD_EDIT, listOf(navArgument("childId") { type = NavType.StringType })) { entry ->
            val existing = children.firstOrNull { it.id == entry.arguments?.getString("childId") }
            if (existing == null) {
                // Deleted from another screen while this one was open.
                LaunchedEffect(Unit) { nav.popBackStack() }
            } else ChildFormScreen(existing = existing, onBack = { nav.popBackStack() }) { updated ->
                vm.updateChild(updated)
                // Keep the active child in step, or the home screen would go on showing
                // the values as they were before the edit.
                if (child?.id == updated.id) vm.setActiveChild(updated)
                nav.popBackStack()
            }
        }

        composable(Routes.CHILD_DETAIL, listOf(navArgument("childId") { type = NavType.StringType })) { entry ->
            val shown = children.firstOrNull { it.id == entry.arguments?.getString("childId") }
            Page(nav, shown?.name ?: tr("Child"), shown?.let { AgeCalculator.real(it) }) {
                if (shown != null) {
                    ChildTimelineScreen(
                        child = shown,
                        sessions = sessions.filter { it.childId == shown.id },
                        onOpenReport = {
                            vm.setActiveChild(shown)
                            nav.navigate(Routes.sessionReport(it.id))
                        },
                        onOpenCharts = {
                            vm.setActiveChild(shown)
                            nav.navigate(Routes.GROWTH)
                        },
                    )
                }
            }
        }

        composable(Routes.PROFILE) {
            val profile by vm.profile.collectAsState()
            val login by vm.login.collectAsState()
            Page(nav, tr("Your profile")) {
                ProfileScreen(profile = profile, loggedIn = login.loggedIn, onLogIn = if (vm.canLogIn) ({ nav.navigate(Routes.LOGIN) }) else null, onCode = { nav.navigate(Routes.YOUR_CODE) }.takeIf { vm.canLogIn }, language = AppLocale.current(), onLanguage = vm::setLanguage, onSave = { vm.updateProfile(it) }, onDone = { nav.popBackStack() })
            }
        }

        // ---- part 1: skills, feeding and growth -------------------------------

        composable(Routes.ASSESSMENT_INTRO) {
            Page(nav, stringResource(R.string.assessment_introduction), about) {
                AssessmentIntroScreen(visitAge, onStart = { nav.navigate(Routes.CATEGORY_OVERVIEW) })
            }
        }

        composable(Routes.CATEGORY_OVERVIEW) {
            Page(nav, stringResource(R.string.category_overview), about) {
                CategoryOverviewScreen(
                    categories = remember(session) { vm.scoredCategories() },
                    session = session,
                    background = child?.nutritionBackground.orEmpty(),
                    onOpenCategory = { nav.navigate(Routes.categoryIntro(it.name)) },
                    onFeeding = { nav.navigate(Routes.NUTRITION_QUESTIONS) },
                    onMeasure = { nav.navigate(Routes.NUTRITION) },
                    onReview = { nav.navigate(Routes.ASSESSMENT_REVIEW) },
                )
            }
        }

        composable(Routes.CATEGORY_INTRO, listOf(navArgument("category") { type = NavType.StringType })) { entry ->
            val category = categoryOf(entry.arguments?.getString("category"))
            Page(nav, categoryName(category)) {
                CategoryIntroScreen(category, vm.questionsFor(category).size) { nav.navigate(Routes.question(category.name)) }
            }
        }

        composable(
            Routes.QUESTION,
            listOf(navArgument("category") { type = NavType.StringType }, navArgument("only") { type = NavType.StringType; nullable = true }),
        ) { entry ->
            val category = categoryOf(entry.arguments?.getString("category"))
            val only = entry.arguments?.getString("only")
            Page(nav, categoryName(category), compact = true) {
                QuestionScreen(
                    questions = vm.questionsFor(category),
                    answersById = session?.answers?.associateBy { it.questionId }.orEmpty(),
                    currentBand = vm.currentBand(),
                    only = only,
                    onAnswer = { q, r -> vm.answer(q.id, q.category, r) },
                    // Back from the review leads to the overview, not through every question again.
                    onFinish = {
                        if (only != null) nav.popBackStack()
                        else nav.navigate(Routes.categoryReview(category.name)) { popUpTo(Routes.CATEGORY_OVERVIEW) }
                    },
                )
            }
        }

        composable(Routes.CATEGORY_REVIEW, listOf(navArgument("category") { type = NavType.StringType })) { entry ->
            val category = categoryOf(entry.arguments?.getString("category"))
            Page(nav, stringResource(R.string.category_review), categoryName(category)) {
                CategoryReviewScreen(
                    questions = vm.questionsFor(category),
                    answersById = session?.answers?.associateBy { it.questionId }.orEmpty(),
                    onEdit = { nav.navigate(Routes.question(category.name, only = it.id)) },
                    onContinue = { if (!nav.popBackStack(Routes.CATEGORY_OVERVIEW, inclusive = false)) nav.popBackStack() },
                )
            }
        }

        composable(Routes.NUTRITION_QUESTIONS) {
            Page(nav, tr("Feeding"), compact = true) {
                NutritionQuestionScreen(
                    questions = remember(session?.id) { NutritionQuestionBank.toAsk(visitAge, measured = session?.growth?.weightKg != null) },
                    answers = session?.nutritionAnswers.orEmpty(),
                    onAnswer = { q, r -> vm.answerNutrition(q.id, r) },
                    onFinish = {
                        // The background set is asked once; skip past it when it is on file.
                        val known = (child?.nutritionBackground?.size ?: 0) >= 10
                        nav.navigate(if (known) Routes.NUTRITION_RESULT else Routes.NUTRITION_BACKGROUND)
                    },
                )
            }
        }

        composable(Routes.NUTRITION_BACKGROUND) {
            Page(nav, tr("Home and family"), tr("Asked once, not at every visit")) {
                NutritionBackgroundScreen(
                    answers = child?.nutritionBackground.orEmpty(),
                    // Those the feeding questions of this visit have just answered.
                    known = remember { session?.nutritionAnswers.orEmpty().keys.mapNotNull { NutritionQuestionBank.askedAgainAs[it] }.toSet() },
                    onAnswer = { q, r -> vm.answerNutritionBackground(q.id, r) },
                    onFinish = { nav.navigate(Routes.NUTRITION_RESULT) },
                )
            }
        }

        composable(Routes.NUTRITION_RESULT) {
            Page(nav, tr("Feeding"), about) {
                NutritionResultScreen(
                    ageMonths = visitAge,
                    answers = session?.nutritionAnswers.orEmpty() + child?.nutritionBackground.orEmpty(),
                    measured = session?.growthZ != null,
                    onMeasure = { nav.navigate(Routes.NUTRITION) { popUpTo(Routes.NUTRITION_QUESTIONS) { inclusive = true } } },
                    onDone = { if (!nav.popBackStack(Routes.CATEGORY_OVERVIEW, inclusive = false)) home() },
                )
            }
        }

        composable(Routes.NUTRITION) {
            if (child != null) MeasureScreen(
                child, mine, askDay = false,
                start = session?.growth?.let { GrowthLog.Entry(epochDayOf(it.dateMillis), it.weightKg, it.heightCm, it.muacMm) },
                onBack = { nav.popBackStack() },
            ) { vm.saveGrowth(GrowthMeasurement(weightKg = it.weightKg, heightCm = it.heightCm, muacMm = it.muacMm)); nav.popBackStack() }
        }
        composable(Routes.MEASURE) {
            if (child != null) MeasureScreen(child, mine, askDay = true, onBack = { nav.popBackStack() }) { vm.addMeasurement(child, it); nav.popBackStack() }
        }

        composable(Routes.ASSESSMENT_REVIEW) {
            Page(nav, stringResource(R.string.assessment_review), about) {
                AssessmentReviewScreen(
                    categories = remember(session) { vm.scoredCategories() },
                    session = session,
                    background = child?.nutritionBackground.orEmpty(),
                    dq = vm.liveDq(),
                    onSubmit = {
                        vm.finalize()
                        nav.navigate(Routes.RESULT) { popUpTo(Routes.HOME) { inclusive = false } }
                    },
                )
            }
        }

        // ---- part 2: the watching game, then what the family has noticed ------

        composable(Routes.ATTENTION_INTRO) {
            Page(nav, stringResource(R.string.gaze_title), about) {
                if (child != null) GazeIntroScreen(visitAge) { nav.navigate(Routes.ATTENTION_SESSION) }
            }
        }

        composable(Routes.ATTENTION_SESSION) {
            if (child != null) GazeSessionScreen(
                childName = child.name,
                ageMonths = visitAge,
                before = remember { vm.gazeBefore().stoodOut() },
                onComplete = { result, replay ->
                    vm.saveGaze(result, replay)
                    // Going back from the result should not start the camera again.
                    nav.navigate(Routes.ATTENTION_RESULT) { popUpTo(Routes.ATTENTION_INTRO) }
                },
                onUnsupported = { nav.navigate(Routes.EARLY_MARKERS_INTRO) { popUpTo(Routes.ATTENTION_INTRO) { inclusive = true } } },
                onStopped = { nav.popBackStack() },
            )
        }

        composable(Routes.ATTENTION_RESULT) {
            val gaze by vm.lastGaze.collectAsState()
            val played = gaze?.takeIf { it.sessionId == session?.id }
            Page(nav, stringResource(R.string.gaze_title), about) {
                GazeResultScreen(
                    result = played?.result ?: session?.attention ?: AttentionResult(),
                    before = remember(session?.id) { vm.gazeBefore() },
                    replay = played?.replay,
                    earlierKept = played?.earlierKept == true,
                    onAgain = { nav.navigate(Routes.ATTENTION_SESSION) { popUpTo(Routes.ATTENTION_INTRO) } },
                    // The camera is only half of this part; the questions capture what it cannot see.
                    onContinue = { nav.navigate(Routes.EARLY_MARKERS_INTRO) },
                )
            }
        }

        composable(Routes.EARLY_MARKERS_INTRO) {
            Page(nav, tr("What you have noticed"), about) {
                if (child != null) EarlyMarkerIntroScreen(remember(session?.id) { session?.let { EarlyMarkerBank.toAsk(it) } ?: EarlyMarkerBank.forAge(visitAge) }) { nav.navigate(Routes.EARLY_MARKERS_QUESTIONS) }
            }
        }

        composable(Routes.EARLY_MARKERS_QUESTIONS) {
            Page(nav, tr("What you have noticed"), compact = true) {
                EarlyMarkerQuestionScreen(
                    questions = remember(session?.id) { session?.let { EarlyMarkerBank.toAsk(it) } ?: EarlyMarkerBank.forAge(visitAge) },
                    answers = session?.markerAnswers.orEmpty(),
                    onAnswer = { q, r -> vm.answerMarker(q.id, r) },
                    onFinish = { nav.navigate(Routes.EARLY_MARKERS_RESULT) { popUpTo(Routes.EARLY_MARKERS_INTRO) } },
                )
            }
        }

        composable(Routes.EARLY_MARKERS_RESULT) {
            Page(nav, tr("What you have noticed"), about) {
                session?.let { EarlyMarkerResultScreen(it) { home() } }
            }
        }

        // ---- part 3 and vaccines ----------------------------------------------

        composable(Routes.VITAMIN_D) {
            Page(nav, tr("Sunlight and vitamin D"), compact = true) {
                VitaminDScreen(
                    ageMonths = visitAge,
                    // Latitude drives the sun-window calculation, which is worked out offline.
                    // Null simply hides that card.
                    latitude = vm.lastKnownLatitude(),
                    answers = session?.vitaminDAnswers.orEmpty(),
                    prophylaxisStatus = runCatching { ProphylaxisStatus.valueOf(session?.prophylaxisStatus ?: "NOT_ASKED") }.getOrDefault(ProphylaxisStatus.NOT_ASKED),
                    skinIta = session?.skinItaDegrees,
                    onSkinIta = { vm.setSkinIta(it) },
                    onProphylaxisStatus = { vm.setProphylaxisStatus(it) },
                    onAnswer = { id, response -> vm.answerVitaminD(id, response) },
                    onSave = {
                        vm.completeVitaminD()
                        home()
                    },
                )
            }
        }

        composable(Routes.IMMUNIZATION) {
            Page(nav, stringResource(R.string.immunization), about) {
                if (child != null) {
                    ImmunizationScreen(
                        // Vaccines follow actual age, not age corrected for early birth.
                        ageMonths = vm.chronologicalMonths(child),
                        given = session?.givenVaccines?.toSet().orEmpty(),
                        onToggle = { vm.toggleVaccine(it) },
                        onGiveAll = { vm.giveVaccines(it) },
                        onNone = { vm.noVaccines() },
                    )
                }
            }
        }

        // ---- results ----------------------------------------------------------

        composable(Routes.RESULT) {
            Page(nav, tr("Result"), about) {
                AssessmentResultsScreen(
                    child = child,
                    session = latest,
                    liveDq = vm.liveDq(),
                    liveCategories = vm.scoredCategories(),
                    onReport = { nav.navigate(Routes.REPORT) },
                    onDone = { home() },
                )
            }
        }

        // Every question and answer of one part, opened from the report.
        composable(Routes.MODULE_DETAIL, listOf(navArgument("module") { type = NavType.StringType })) { entry ->
            val module = runCatching { ModuleDetail.valueOf(entry.arguments?.getString("module").orEmpty()) }.getOrDefault(ModuleDetail.MILESTONES)
            val name = when (module) {
                ModuleDetail.MILESTONES -> tr("Everyday skills")
                ModuleDetail.NUTRITION -> tr("Feeding")
                ModuleDetail.ATTENTION -> tr("What you have noticed")
                ModuleDetail.VITAMIN_D -> tr("Sunlight and vitamin D")
            }
            Page(nav, name, about) { ModuleDetailScreen(child = child, session = latest, module = module, onDone = { nav.popBackStack() }) }
        }

        // One past visit, addressed by id. The Report tab always shows the latest, which is
        // wrong when reading back an earlier one.
        composable(Routes.SESSION_REPORT, listOf(navArgument("sessionId") { type = NavType.StringType })) { entry ->
            val target = sessions.firstOrNull { it.id == entry.arguments?.getString("sessionId") }
            val whose = children.firstOrNull { it.id == target?.childId } ?: child
            Page(
                nav, tr("Report"), whose?.let { "${it.name} · ${AgeCalculator.real(it, target?.let { visit -> epochDayOf(visit.startedAt) } ?: today())}" },
                actions = { ReadAloudAction({ whose?.let { ReportBuilder.build(it, target) } ?: tr("No child selected.") }) },
            ) {
                ReportScreen(
                    child = whose,
                    session = target,
                    history = sessions.filter { it.childId == whose?.id },
                    doctorName = vm.profile.value?.doctorName.orEmpty(),
                    doctorPhone = vm.profile.value?.doctorPhone.orEmpty(),
                    onOpenModule = { nav.navigate(Routes.moduleDetail(it.name)) },
                    onOpenChart = { metric, sample -> nav.navigate(Routes.growthChart(metric.name, sample)) },
                )
            }
        }

        composable(Routes.ABOUT) {
            Page(nav, tr("How Poshan calculates"), actions = { ReadAloudAction({ aboutSpokenText() }) }) { AboutScreen() }
        }

        composable(Routes.GROWTH) {
            Page(nav, tr("Growth charts"), about) {
                GrowthChartsHubScreen(
                    child = child,
                    sessions = mine,
                    latest = latest,
                    onOpenChart = { metric, sample -> nav.navigate(Routes.growthChart(metric.name, sample)) },
                    onAdd = { nav.navigate(Routes.MEASURE) },
                    onRemove = { day -> child?.let { vm.removeMeasurement(it, day) } },
                )
            }
        }

        // The WHO sheet, opened full screen from a chart in the report.
        composable(
            Routes.GROWTH_CHART,
            listOf(navArgument("metric") { type = NavType.StringType }, navArgument("sample") { type = NavType.BoolType; defaultValue = false }),
        ) { entry ->
            val metric = runCatching { GrowthStandards.Metric.valueOf(entry.arguments?.getString("metric").orEmpty()) }.getOrDefault(GrowthStandards.Metric.WEIGHT_FOR_AGE)
            val sample = entry.arguments?.getBoolean("sample") ?: false
            val realAge = latest?.ageMonthsAtAssessment ?: child?.let { AgeCalculator.assessmentMonths(it) } ?: 0f
            val ageMonths = if (sample && realAge <= 0f) SampleGrowthData.FALLBACK_AGE_MONTHS else realAge
            val seed = child?.id?.hashCode() ?: 0
            val sex = child?.sex ?: Sex.MALE
            GrowthChartDetailScreen(
                child = child,
                metric = metric,
                history = if (sample) SampleGrowthData.history(metric, sex, ageMonths, seed).map { (month, value) -> GrowthPoint(month, value) }
                else child?.let { growthHistoryFor(metric, it, mine) }.orEmpty(),
                ageMonths = ageMonths,
                muacMm = if (sample) SampleGrowthData.latestMeasurement(sex, ageMonths, seed).muacMm else latest?.growth?.muacMm,
                isSample = sample,
                onBack = { nav.popBackStack() },
            )
        }
    }
        val here by nav.currentBackStackEntryAsState()
        val tabs = bottomItems()
        PillBar(tabs, tabs.indexOfFirst { it.route == here?.destination?.route }, Modifier.align(Alignment.BottomCenter)) { tab ->
            val target = tabs[tab].route
            if (target != nav.currentDestination?.route) nav.navigate(target) {
                popUpTo(Routes.HOME) { inclusive = target == Routes.HOME }
                launchSingleTop = true
            }
        }
    }
}

/** A page with its title, who it is about, and the way back. */
@Composable
private fun Page(
    nav: NavHostController,
    title: String,
    subtitle: String? = null,
    compact: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    // Through the same door as the phone's back gesture, so a page that is itself a row of steps
    // goes back one step from either.
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    PoshanScaffold(title, onBack = { back?.onBackPressed() ?: nav.popBackStack() }, subtitle = subtitle, compact = compact, actions = actions) {
        Column(Modifier.padding(it), content = content)
    }
}

/** One of the three tabs. The bar itself lies over all of them, so that it stays while the page changes. */
@Composable
private fun MainShell(
    nav: NavHostController,
    route: String,
    title: String,
    subtitle: String? = null,
    compact: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) = PoshanScaffold(
    title, subtitle = subtitle, compact = compact, actions = actions,
    bottomBar = {
        Spacer(Modifier.navigationBarsPadding().height(BarRoom))
    },
) { Column(Modifier.padding(it), content = content) }

private fun categoryOf(name: String?): AssessmentCategory =
    AssessmentCategory.entries.firstOrNull { it.name == name } ?: AssessmentCategory.GROSS_MOTOR
