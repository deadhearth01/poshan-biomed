package com.teamposhan.biomed.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.UserProfile
import com.teamposhan.biomed.data.model.UserRole
import com.teamposhan.biomed.domain.location.LocationSwitch
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Gap
import com.teamposhan.biomed.ui.components.PoshanDropdownField
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PoshanTextField
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import java.util.UUID
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// Profile setup
// ---------------------------------------------------------------------------

@Composable
fun ProfileSetupScreen(role: UserRole, initialPhone: String = "", onBack: () -> Unit = {}, onSave: (UserProfile) -> Unit) {
    val context = LocalContext.current
    val haptics = rememberAppHaptics()
    var name by rememberSaveable { mutableStateOf("") }
    var relationship by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf(initialPhone) }
    var location by rememberSaveable { mutableStateOf("") }
    // Declared alongside `location` rather than inside the GPS block: the profile save is
    // outside that block and needs these in scope.
    var latitude by remember { mutableStateOf<Double?>(null) }
    var longitude by remember { mutableStateOf<Double?>(null) }
    var centreName by rememberSaveable { mutableStateOf("") }
    var centreCode by rememberSaveable { mutableStateOf("") }
    var facilityName by rememberSaveable { mutableStateOf("") }
    var hfrId by rememberSaveable { mutableStateOf("") }
    var employeeId by rememberSaveable { mutableStateOf("") }
    // A health facility has no "your name" field, so requiring one left that role unable
    // to finish signing up at all.
    val isFacility = role != UserRole.PARENT && role != UserRole.ANGANWADI_WORKER
    val displayName = if (isFacility) employeeId.ifBlank { facilityName } else name
    var asked by rememberSaveable { mutableStateOf(false) }
    val nameError = if (asked && displayName.isBlank()) tr("Please write this in first.") else null

    val title = when (role) {
        UserRole.PARENT -> stringResource(R.string.parent_profile)
        UserRole.ANGANWADI_WORKER -> stringResource(R.string.worker_profile)
        else -> stringResource(R.string.facility_profile)
    }

    FormPage(
        onBack,
        footer = {
            PoshanPrimaryButton(stringResource(R.string.create_profile), icon = Icons.Filled.Check) {
                asked = true
                if (displayName.isNotBlank()) onSave(
                    UserProfile(
                        id = UUID.randomUUID().toString(),
                        role = role,
                        displayName = displayName.trim(),
                        phone = phone,
                        relationship = relationship,
                        location = location,
                        latitude = latitude,
                        longitude = longitude,
                        anganwadiName = centreName,
                        anganwadiCode = centreCode,
                        facilityName = facilityName,
                        hfrId = hfrId,
                        employeeId = employeeId,
                        isGuest = true,
                    ),
                )
            }
        },
    ) {
        Column {
            RoleHeader(role, title)
            Gap(22)
            when (role) {
                UserRole.PARENT -> {
                    PoshanTextField(name, { name = it }, stringResource(R.string.parent_name), isError = nameError != null, supportingText = nameError)
                    Gap(14)
                    PoshanDropdownField(
                        value = relationship,
                        onSelect = { relationship = it },
                        label = stringResource(R.string.relationship_with_child),
                        options = listOf(
                            stringResource(R.string.relationship_mother),
                            stringResource(R.string.relationship_father),
                            stringResource(R.string.relationship_grandmother),
                            stringResource(R.string.relationship_grandfather),
                            stringResource(R.string.relationship_sibling),
                            stringResource(R.string.relationship_aunt),
                            stringResource(R.string.relationship_uncle),
                            stringResource(R.string.relationship_guardian),
                        ),
                        allowOther = true,
                    )
                    Gap(14)
                    PoshanTextField(
                        phone, { phone = it }, stringResource(R.string.mobile_number), prefix = "+91 ", keyboardType = KeyboardType.Phone, filter = ::digitsOfNumber,
                    )
                }
                UserRole.ANGANWADI_WORKER -> {
                    PoshanTextField(name, { name = it }, stringResource(R.string.worker_name), isError = nameError != null, supportingText = nameError)
                    Gap(14)
                    PoshanTextField(centreName, { centreName = it }, stringResource(R.string.anganwadi_centre_name))
                    Gap(14)
                    PoshanTextField(
                        centreCode, { centreCode = it }, stringResource(R.string.anganwadi_centre_code),
                        keyboardType = KeyboardType.Number,
                        supportingText = tr("{0}/11 digits", centreCode.length),
                        filter = { input -> input.filter { c -> c.isDigit() }.take(11) },
                    )
                    Gap(14)
                    PoshanTextField(
                        phone, { phone = it }, stringResource(R.string.mobile_number), prefix = "+91 ", keyboardType = KeyboardType.Phone, filter = ::digitsOfNumber,
                    )
                }
                else -> {
                    PoshanTextField(facilityName, { facilityName = it }, stringResource(R.string.facility_name), isError = nameError != null, supportingText = nameError)
                    Gap(14)
                    PoshanTextField(hfrId, { hfrId = it }, stringResource(R.string.hfr_id))
                    Gap(14)
                    PoshanTextField(employeeId, { employeeId = it }, stringResource(R.string.employee_id_and_name))
                    Gap(14)
                    PoshanTextField(
                        phone, { phone = it }, stringResource(R.string.mobile_number), prefix = "+91 ", keyboardType = KeyboardType.Phone, filter = ::digitsOfNumber,
                    )
                }
            }
            Gap(14)
            PoshanTextField(location, { location = it }, stringResource(R.string.location))
            Gap(10)
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var locating by remember { mutableStateOf(false) }
            // A silent failure here used to look like a broken button; now the reason shows.
            var locationError by remember { mutableStateOf<String?>(null) }

            suspend fun capture() {
                locating = true
                locationError = null
                when (val outcome = com.teamposhan.biomed.domain.location.LocationHelper.locate(context)) {
                    is com.teamposhan.biomed.domain.location.LocationHelper.Outcome.Found -> {
                        location = outcome.result.label
                        // Keep the coordinates too: the vitamin D sun window needs a
                        // latitude, and a place name cannot supply one offline.
                        latitude = outcome.result.latitude
                        longitude = outcome.result.longitude
                    }
                    is com.teamposhan.biomed.domain.location.LocationHelper.Outcome.Failed -> {
                        locationError = when (outcome.reason) {
                            com.teamposhan.biomed.domain.location.LocationHelper.Failure.NO_PERMISSION ->
                                tr("Please allow the app to see your place, or type it in.")
                            com.teamposhan.biomed.domain.location.LocationHelper.Failure.LOCATION_OFF ->
                                tr("Turn on Location on your phone, then tap again.")
                            com.teamposhan.biomed.domain.location.LocationHelper.Failure.NO_FIX ->
                                tr("Your place was not found yet. Go outside or to a window and tap again.")
                        }
                    }
                }
                locating = false
            }

            // Location is switched off on the phone: the phone asks, with one touch to turn it on,
            // and the search goes on by itself.
            fun after() {
                scope.launch {
                    locating = true
                    if (LocationSwitch.waitUntilOn(context)) capture() else locationError = tr("Location is still off. You can also type your place in.")
                    locating = false
                }
            }
            val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { after() }
            val openSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { after() }
            fun find() {
                locationError = null
                if (com.teamposhan.biomed.domain.location.LocationHelper.isLocationEnabled(context)) scope.launch { capture() }
                else LocationSwitch.ask(
                    context,
                    question = { turnOn.launch(IntentSenderRequest.Builder(it).build()) },
                    none = { runCatching { openSettings.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } },
                )
            }

            val locationPermission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { granted ->
                if (granted.values.any { it }) {
                    find()
                } else {
                    locationError = tr("Please allow the app to see your place, or type it in.")
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    // Clip before clickable so the ripple is rounded, not a hard rectangle.
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !locating) {
                    haptics.click()
                    // Approximate permission alone cannot use GPS before Android 12, so ask for
                    // the precise one when it is missing; either answer then proceeds.
                    if (com.teamposhan.biomed.domain.location.LocationHelper.hasPrecisePermission(context)) {
                        find()
                    } else {
                        locationPermission.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            )
                        )
                    }
                },
            ) {
                Icon(
                    Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (locating) tr("Finding you… stay in the open, this can take a minute") else stringResource(R.string.use_gps),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            locationError?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
internal fun Field(
    label: String,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        PoshanTextField(value, onChange, label, keyboardType = keyboard)
    }
}
