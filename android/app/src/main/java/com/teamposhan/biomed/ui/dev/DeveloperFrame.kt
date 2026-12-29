@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.teamposhan.biomed.ui.dev

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.teamposhan.biomed.data.model.AssessmentCategory
import com.teamposhan.biomed.locale.AppLocale
import com.teamposhan.biomed.photometer.PhotometerLink
import com.teamposhan.biomed.ui.AppViewModel
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTonalButton
import com.teamposhan.biomed.ui.navigation.Routes
import com.teamposhan.biomed.ui.theme.PoshanTheme
import kotlin.math.roundToInt

// English only, and not through tr(): nobody but the people who build the app sees this.

internal class Stop(val group: String, val name: String, val route: String)

/** Every page, in the order a family meets them. */
internal fun stops(childId: String?, visitId: String?): List<Stop> = buildList {
    fun group(name: String, vararg pages: Pair<String, String?>) = pages.forEach { (page, route) -> if (route != null) add(Stop(name, page, route)) }
    val category = AssessmentCategory.entries.first().name
    group(
        "First run", "Language" to Routes.LANGUAGE, "How the app works" to Routes.GUIDE, "Mobile number" to Routes.LOGIN, "SMS code" to Routes.LOGIN_CODE, "Code from another phone" to Routes.LOGIN_PHONE,
        "Privacy" to Routes.CONSENT, "What the app may use" to Routes.PERMISSIONS, "Who are you" to Routes.USER_TYPE, "About you" to Routes.PROFILE_SETUP,
    )
    group(
        "Home and children", "Home" to Routes.HOME, "Timeline" to Routes.TIMELINE, "Children" to Routes.CHILD_LIST, "Add a child" to Routes.CHILD_FORM, "Child" to childId?.let(Routes::childDetail),
        "Edit child" to childId?.let(Routes::childEdit), "Profile" to Routes.PROFILE, "Your code" to Routes.YOUR_CODE,
    )
    group(
        "Growth and skills", "Start" to Routes.ASSESSMENT_INTRO, "What to check" to Routes.CATEGORY_OVERVIEW, "One part" to Routes.categoryIntro(category),
        "Question" to Routes.question(category), "Answers" to Routes.categoryReview(category), "Food questions" to Routes.NUTRITION_QUESTIONS,
        "Home questions" to Routes.NUTRITION_BACKGROUND, "Weight and height" to Routes.NUTRITION, "Food result" to Routes.NUTRITION_RESULT, "Look over" to Routes.ASSESSMENT_REVIEW,
    )
    group(
        "Watching game", "Start" to Routes.ATTENTION_INTRO, "Game (camera)" to Routes.ATTENTION_SESSION, "Result" to Routes.ATTENTION_RESULT,
        "What you noticed" to Routes.EARLY_MARKERS_INTRO, "Questions" to Routes.EARLY_MARKERS_QUESTIONS, "Questions result" to Routes.EARLY_MARKERS_RESULT,
    )
    group("Vitamin D and vaccines", "Vitamin D" to Routes.VITAMIN_D, "Vaccines" to Routes.IMMUNIZATION)
    group(
        "Results", "Result" to Routes.RESULT, "Report" to Routes.REPORT, "Earlier report" to visitId?.let(Routes::sessionReport), "Growth charts" to Routes.GROWTH,
        "Weight chart" to Routes.growthChart("WEIGHT"), "Milestones in detail" to Routes.moduleDetail("MILESTONES"), "Attention in detail" to Routes.moduleDetail("ATTENTION"),
        "About the numbers" to Routes.ABOUT,
    )
}

/** Which of [stops] is open: the nearest one with this route, since two can differ only in what they show. */
internal fun stopAt(stops: List<Stop>, route: String?, last: Int): Int {
    fun head(r: String) = r.substringBefore('/').substringBefore('?')
    val fits = stops.indices.filter { route != null && head(stops[it].route) == head(route) }
    return fits.minByOrNull { kotlin.math.abs(it - last) } ?: last
}

@Composable
internal fun DeveloperFrame(mode: DeveloperMode, vm: AppViewModel, nav: NavHostController, app: @Composable () -> Unit) {
    val dark by mode.dark.collectAsState()
    val letters by mode.letters.collectAsState()
    val child by vm.activeChild.collectAsState()
    val sessions by vm.sessions.collectAsState()
    val onboarded by vm.onboarded.collectAsState()
    // The first time there is nothing in it yet.
    LaunchedEffect(onboarded) { if (onboarded == false && !vm.practiceBegun) vm.practiceWithChildren() }

    val stops = remember(child?.id, sessions.size) { stops(child?.id, sessions.firstOrNull { it.childId == child?.id }?.id) }
    val entry by nav.currentBackStackEntryAsState()
    var last by rememberSaveable { mutableIntStateOf(0) }
    val at = stopAt(stops, entry?.destination?.route, last)
    LaunchedEffect(at) { last = at }

    fun go(to: Int) {
        val stop = stops.getOrNull(to) ?: return
        last = to
        // What Home does before it opens a part.
        child?.let { vm.startSession(it) }
        val start = nav.graph.startDestinationRoute
        if (stop.route == start) { nav.popBackStack(start, inclusive = false); return }
        if (nav.currentDestination?.route != start) nav.popBackStack()
        nav.navigate(stop.route)
    }

    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * letters)) {
        PoshanTheme(darkTheme = dark ?: isSystemInDarkTheme()) { app() }
    }
    PoshanTheme(darkTheme = true) {
        val open by mode.shaken.collectAsState()
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            var x by rememberSaveable { mutableIntStateOf(0) }
            var y by rememberSaveable { mutableIntStateOf(0) }
            val reach = constraints
            Row(
                Modifier.align(Alignment.TopCenter).offset { IntOffset(x, y) }
                    .pointerInput(reach) {
                        detectDragGestures { change, by ->
                            change.consume()
                            x = (x + by.x.roundToInt()).coerceIn(-reach.maxWidth / 2 + 120, reach.maxWidth / 2 - 120)
                            y = (y + by.y.roundToInt()).coerceIn(0, reach.maxHeight - size.height)
                        }
                    }
                    .clip(CircleShape).background(Color(0xE6B3261E)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Step(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous page", at > 0) { go(at - 1) }
                Text(
                    "${at + 1}/${stops.size} ${stops[at].name}", Modifier.clickable(role = Role.Button) { mode.shaken.value = true }.padding(vertical = 10.dp).widthIn(max = 150.dp),
                    color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Step(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next page", at < stops.lastIndex) { go(at + 1) }
            }
        }
        if (open) Panel(mode, vm, stops, at, onGo = { mode.shaken.value = false; go(it) }) { mode.shaken.value = false }
    }
}

@Composable
private fun Step(icon: ImageVector, what: String, enabled: Boolean, onClick: () -> Unit) =
    Box(Modifier.size(40.dp).clickable(enabled, role = Role.Button, onClick = onClick), Alignment.Center) { Icon(icon, what, tint = Color.White.copy(alpha = if (enabled) 1f else 0.35f)) }

@Composable
private fun Panel(mode: DeveloperMode, vm: AppViewModel, stops: List<Stop>, at: Int, onGo: (Int) -> Unit, onDismiss: () -> Unit) = ModalBottomSheet(onDismissRequest = onDismiss) {
    val dark by mode.dark.collectAsState()
    val letters by mode.letters.collectAsState()
    val offline by vm.pretendOffline.collectAsState()
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Developer mode", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("A practice copy. Nothing here is real, and nothing is sent. The SMS code is ${PretendLogin.CODE}.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PoshanPrimaryButton("Start as a new person") { onDismiss(); vm.practiceAsNew() }
                PoshanTonalButton("Fill with practice children") { onDismiss(); vm.practiceWithChildren() }
                PoshanTonalButton("Photometer connection", icon = Icons.Filled.Science) { onDismiss(); mode.device.value = true }
                Line("Language", AppLocale.supported.map { it.second to (AppLocale.current() == it.first) }) { vm.setLanguage(AppLocale.supported[it].first) }
                Line("Look", listOf("Phone" to (dark == null), "Light" to (dark == false), "Dark" to (dark == true))) { mode.dark.value = listOf(null, false, true)[it] }
                Line("Letters", SIZES.map { (name, size) -> name to (letters == size) }) { mode.letters.value = SIZES[it].second }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Play without internet", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(offline, { vm.pretendOffline.value = it })
                }
                HorizontalDivider()
            }
        }
        itemsIndexed(stops) { i, stop ->
            Column {
                if (i == 0 || stops[i - 1].group != stop.group) Text(stop.group, Modifier.padding(top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    "${i + 1}  ${stop.name}",
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(if (i == at) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable(role = Role.Button) { onGo(i) }.padding(horizontal = 12.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        item { Box(Modifier.padding(vertical = 20.dp)) { PoshanTonalButton("Leave developer mode") { onDismiss(); mode.set(false) } } }
    }
}

private val SIZES = listOf("Normal" to 1f, "Large" to 1.3f, "Very large" to 1.7f)

@Composable
private fun Line(name: String, choices: List<Pair<String, Boolean>>, onChoose: (Int) -> Unit) = Column {
    Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { choices.forEachIndexed { i, (label, on) -> FilterChip(on, { onChoose(i) }, { Text(label) }) } }
}

/**
 * What a shake opens: the app with made-up children, or developer mode. Both use the practice
 * copy, so the real records stay as they are and come back when it is left.
 */
@Composable
internal fun DeveloperDoor(mode: DeveloperMode) {
    val on by mode.on.collectAsState()
    val sample by mode.sample.collectAsState()
    val shaken by mode.shaken.collectAsState()
    // In developer mode itself a shake opens the list of pages.
    if (shaken && (!on || sample)) PoshanTheme {
        fun go(on: Boolean, sample: Boolean) { mode.shaken.value = false; mode.set(on, sample) }
        ModalBottomSheet(onDismissRequest = { mode.shaken.value = false }) {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 28.dp), Arrangement.spacedBy(12.dp)) {
                Text("For showing and testing", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Both use made-up children. Your real records are kept apart and come back when you leave. Do not write real records in it.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (sample) PoshanPrimaryButton("Hide sample data") { go(on = false, sample = false) }
                else PoshanPrimaryButton("Show sample data") { go(on = true, sample = true) }
                PoshanTonalButton("Open developer mode") { go(on = true, sample = false) }
                PoshanTonalButton("Photometer connection", icon = Icons.Filled.Science) { mode.shaken.value = false; mode.device.value = true }
            }
        }
    }
    val device by mode.device.collectAsState()
    if (device) PoshanTheme { DeviceDebugSheet(PhotometerLink.of(LocalContext.current)) { mode.device.value = false } }
}

/** The app as a family has it after some years of use. A small label says that it is not real. */
@Composable
internal fun SampleFrame(mode: DeveloperMode, vm: AppViewModel, app: @Composable () -> Unit) {
    val children by vm.children.collectAsState()
    val onboarded by vm.onboarded.collectAsState()
    // Also when the practice copy was left in the middle of something else.
    LaunchedEffect(onboarded) { if (onboarded == false || (onboarded == true && children.none { it.id.startsWith("practice-") })) vm.practiceWithChildren() }
    PoshanTheme {
        app()
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            // At the edge, where no page has anything to touch.
            Box(
                Modifier.align(Alignment.CenterEnd).size(width = 34.dp, height = 44.dp).clip(RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)).background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f))
                    .clickable(role = Role.Button) { mode.shaken.value = true },
                Alignment.Center,
            ) { Icon(Icons.Filled.Science, "Sample data", Modifier.size(20.dp), MaterialTheme.colorScheme.onTertiary) }
        }
    }
}
