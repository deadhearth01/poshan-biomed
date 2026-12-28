@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.teamposhan.biomed.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Badge
import com.teamposhan.biomed.ui.components.PoshanCard
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PrefetchArt
import com.teamposhan.biomed.ui.components.findActivity
import com.teamposhan.biomed.ui.components.rememberArtPainter
import com.teamposhan.biomed.ui.theme.riskColors

// ------------------------------------------------------------------- privacy

/**
 * @param canBackUp whether this build has a server at all; without one there is nothing to choose
 * @param onAgree with the person's choice about a copy of the records on that server
 */
@Composable
fun ConsentScreen(canBackUp: Boolean, onBack: () -> Unit = {}, onAgree: (backup: Boolean) -> Unit) {
    var backup by rememberSaveable { mutableStateOf(false) }
    var whole by rememberSaveable { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    PrefetchArt(R.drawable.guide_eyes, R.drawable.role_parent, R.drawable.role_anganwadi, R.drawable.role_doctor)
    PeoplePage(
        R.drawable.setup_privacy, c.primaryContainer,
        listOf(
            Badge(Icons.Filled.Lock, 0.06f, 0.12f, 54.dp, MaterialShapes.Cookie9Sided, c.primary, c.onPrimary),
            Badge(Icons.Filled.Favorite, 0.94f, 0.12f, 48.dp, MaterialShapes.Cookie7Sided, Coral, Color.White),
        ),
        onBack,
        footer = {
            PoshanPrimaryButton(tr("I agree, continue"), icon = Icons.Filled.Check) { onAgree(backup) }
            QuietButton(tr("Read the full text")) { whole = true }
        },
    ) {
        Title(tr("Your child's records are yours"))
        Spacer(Modifier.height(16.dp))
        Fact(Icons.Filled.Lock, c.primary, c.onPrimary, if (canBackUp) tr("They stay on this phone, unless you say yes below.") else tr("They stay on this phone."))
        Fact(Icons.Filled.VideocamOff, Violet, Color.White, tr("No photo or video is ever kept."))
        Fact(Icons.Filled.Delete, Sky, Color.White, tr("You can delete a record at any time."))
        Fact(Icons.Filled.MedicalServices, Coral, Color.White, tr("The app does not replace a doctor."))
        if (canBackUp) PoshanCard(
            onClick = { backup = !backup }, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            container = if (backup) c.primaryContainer else c.surfaceContainerHigh,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Keep a safe copy with Poshan"), style = MaterialTheme.typography.titleMedium)
                    Text(
                        tr("Names, answers and measurements. The Poshan team can see them. You can turn it off at any time."),
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Switch(checked = backup, onCheckedChange = { backup = it })
            }
        }
    }
    if (whole) ModalBottomSheet(onDismissRequest = { whole = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), Arrangement.spacedBy(12.dp)) {
            for (text in listOf(R.string.consent_body, R.string.consent_bullet_device, R.string.consent_bullet_no_upload, R.string.consent_bullet_offline, R.string.consent_bullet_permissions)) {
                Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

// ------------------------------------------------------------------- what the app may use

private class Wish(val icon: ImageVector, val ground: Color, val ink: Color, val title: String, val why: String, val permission: String)

/** Asked for when the button is pressed. The phone's own question used to cover the page that explains it. */
@Composable
fun PermissionsScreen(onBack: () -> Unit = {}, onContinue: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val wishes = listOf(
        Wish(Icons.Filled.CameraAlt, Violet, Color.White, stringResource(R.string.permissions_camera), tr("To see where your child looks in the watching game."), Manifest.permission.CAMERA),
        Wish(
            Icons.Filled.Notifications, Marigold, MarigoldInk, stringResource(R.string.permissions_notifications), stringResource(R.string.permissions_notifications_why),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else Manifest.permission.INTERNET,
        ),
        Wish(Icons.Filled.LocationOn, c.primary, c.onPrimary, tr("Your place"), tr("To fill in your village, and to know how strong the sun is there."), Manifest.permission.ACCESS_COARSE_LOCATION),
    )
    fun now() = wishes.associate { it.permission to isGranted(context, it.permission) }
    var granted by remember { mutableStateOf(now()) }
    // A second refusal is final on Android: the question never appears again, and only the
    // settings page can still change it.
    var refused by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answer ->
        granted = now()
        val activity = context.findActivity()
        refused = answer.keys.filter { granted[it] != true && activity?.shouldShowRequestPermissionRationale(it) == false }
        asked = true
        if (wishes.all { granted[it.permission] == true }) onContinue()
    }
    // Coming back from the settings page.
    LifecycleResumeEffect(Unit) { granted = now(); onPauseOrDispose { } }
    val missing = wishes.map { it.permission }.filter { granted[it] != true }

    PeoplePage(
        R.drawable.guide_eyes, ground(0xFFDDD8FA, 0xFF2F2A5E),
        listOf(
            Badge(Icons.Filled.CameraAlt, 0.05f, 0.14f, 54.dp, MaterialShapes.Clover4Leaf, Violet, Color.White),
            Badge(Icons.Filled.Notifications, 0.92f, 0.62f, 46.dp, MaterialShapes.Sunny, Marigold, MarigoldInk),
        ),
        onBack,
        footer = {
            if (missing.isNotEmpty() && !asked) {
                PoshanPrimaryButton(stringResource(R.string.permissions_allow_all), icon = Icons.Filled.Check) { ask.launch(missing.toTypedArray()) }
                QuietButton(tr("Not now"), onClick = onContinue)
            } else PoshanPrimaryButton(tr("Continue"), icon = Icons.AutoMirrored.Filled.ArrowForward, onClick = onContinue)
            Spacer(Modifier.height(8.dp))
        },
    ) {
        Title(tr("Poshan asks for three things"))
        Under(tr("You decide. You can also say no."))
        Spacer(Modifier.height(18.dp))
        for (wish in wishes) WishRow(wish, granted[wish.permission] == true, wish.permission in refused) { openAppSettings(context) }
    }
}

@Composable
private fun WishRow(wish: Wish, granted: Boolean, refused: Boolean, onSettings: () -> Unit) = Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(52.dp).background(wish.ground, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(wish.icon, contentDescription = null, Modifier.size(26.dp), wish.ink) }
    Spacer(Modifier.width(16.dp))
    Column(Modifier.weight(1f)) {
        Text(wish.title, style = MaterialTheme.typography.titleMedium)
        Text(wish.why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (refused && !granted) TextButton(onClick = onSettings, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.permissions_open_settings)) }
    }
    if (granted) {
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(32.dp).background(riskColors.low, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) {
            Icon(Icons.Filled.Check, contentDescription = tr("Allowed"), Modifier.size(20.dp), MaterialTheme.colorScheme.background)
        }
    }
}

private fun isGranted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** The page where a permission refused for good can still be given. */
fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
}

// ------------------------------------------------------------------- who are you

@DrawableRes
private fun faceOf(role: UserRole): Int = when (role) {
    UserRole.PARENT -> R.drawable.role_parent
    UserRole.ANGANWADI_WORKER -> R.drawable.role_anganwadi
    else -> R.drawable.role_doctor
}

@Composable
private fun groundOf(role: UserRole): Color = when (role) {
    UserRole.PARENT -> MaterialTheme.colorScheme.primaryContainer
    UserRole.ANGANWADI_WORKER -> ground(0xFFDDD8FA, 0xFF2F2A5E)
    else -> ground(0xFFFFE2B0, 0xFF4A3510)
}

/** A page to fill in: the way back at the top, the button always in sight. */
@Composable
internal fun FormPage(onBack: () -> Unit, footer: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) =
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            TopRow(onBack, null)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp)) { content() }
            if (footer != null) Box(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) { footer() }
        }
    }

@Composable
fun UserTypeScreen(onBack: () -> Unit = {}, onPick: (UserRole) -> Unit) = FormPage(onBack) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Title(stringResource(R.string.user_type))
        Under(tr("The app then asks only what fits you."))
        Spacer(Modifier.height(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            RoleCard(UserRole.PARENT, stringResource(R.string.user_type_parent), stringResource(R.string.user_type_parent_desc), onPick)
            RoleCard(UserRole.ANGANWADI_WORKER, stringResource(R.string.user_type_anganwadi), stringResource(R.string.user_type_anganwadi_desc), onPick)
            RoleCard(UserRole.HEALTHCARE_FACILITY, stringResource(R.string.user_type_healthcare), stringResource(R.string.user_type_healthcare_desc), onPick)
        }
    }
}

@Composable
private fun RoleCard(role: UserRole, title: String, what: String, onPick: (UserRole) -> Unit) =
    PoshanCard(onClick = { onPick(role) }, contentPadding = PaddingValues(0.dp), container = groundOf(role), shape = MaterialTheme.shapes.extraLarge) {
        Row(Modifier.height(IntrinsicSize.Min).heightIn(min = 172.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 22.dp, top = 18.dp, bottom = 18.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(what, Modifier.padding(top = 2.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, Modifier.size(22.dp), MaterialTheme.colorScheme.onPrimary)
                }
            }
            // A little below the edge, which cuts them off where they end.
            Image(
                rememberArtPainter(faceOf(role)), contentDescription = null, Modifier.width(136.dp).fillMaxHeight().padding(top = 10.dp).offset(y = 6.dp),
                alignment = Alignment.BottomCenter, contentScale = ContentScale.Fit,
            )
        }
    }

/** The face of the chosen role, at the head of the page about them. */
@Composable
internal fun RoleHeader(role: UserRole, title: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(96.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(groundOf(role)), Alignment.BottomCenter) {
        Image(rememberArtPainter(faceOf(role)), contentDescription = null, Modifier.fillMaxSize().padding(top = 10.dp), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
    }
    Spacer(Modifier.width(18.dp))
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(tr("Your name goes on the reports."), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
