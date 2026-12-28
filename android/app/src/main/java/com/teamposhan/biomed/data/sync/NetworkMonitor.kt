package com.teamposhan.biomed.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Watches connectivity and kicks a sync the moment the device comes back online.
 * Combined with the periodic worker this gives "sync happens by itself" behaviour.
 */
class NetworkMonitor(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            SyncWorker.syncSoon(context)
        }
    }

    fun start() {
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, callback)
        }
        if (isOnline()) SyncWorker.syncSoon(context)
    }

    fun stop() {
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }

    /** Whether there is internet, now and whenever that changes. */
    fun online(): Flow<Boolean> = callbackFlow {
        val watch = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { trySend(caps.reachesTheInternet()) }
            override fun onLost(network: Network) { trySend(false) }
        }
        trySend(isOnline())
        val watching = runCatching { connectivityManager.registerDefaultNetworkCallback(watch) }.isSuccess
        awaitClose { if (watching) runCatching { connectivityManager.unregisterNetworkCallback(watch) } }
    }.distinctUntilChanged()

    fun isOnline(): Boolean {
        val caps = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
            ?: return false
        return caps.reachesTheInternet()
    }

    // VALIDATED as well: joined to a Wi-Fi with no internet behind it, every request would
    // hang until it timed out.
    private fun NetworkCapabilities.reachesTheInternet() =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
