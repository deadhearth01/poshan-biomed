package com.teamposhan.biomed.domain.location

import android.content.Context
import android.content.IntentSender
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import kotlinx.coroutines.delay

/**
 * Turning Location on. No app may do that by itself; the phone asks its owner. Phones with Google
 * services do it in a small window over the page, with one touch. The others open their settings.
 */
object LocationSwitch {

    /**
     * @param question shows the phone's own question
     * @param none there is no such question on this phone
     */
    fun ask(context: Context, question: (IntentSender) -> Unit, none: () -> Unit) {
        val wanted = LocationSettingsRequest.Builder()
            .addLocationRequest(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000).build())
            // With "Turn on", not with a lasting "Never ask again".
            .setAlwaysShow(true)
            .build()
        val asked = runCatching { LocationServices.getSettingsClient(context).checkLocationSettings(wanted) }.getOrNull() ?: return none()
        asked.addOnSuccessListener { none() }
        asked.addOnFailureListener { why -> if (why is ResolvableApiException) question(why.resolution.intentSender) else none() }
    }

    /** The answer comes a moment before the phone has really switched it on. */
    suspend fun waitUntilOn(context: Context): Boolean {
        repeat(10) {
            if (LocationHelper.isLocationEnabled(context)) return true
            delay(300)
        }
        return false
    }
}
