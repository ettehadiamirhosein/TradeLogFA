package com.tradelogfa.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn

internal fun observeInternetConnectivity(context: Context, scope: CoroutineScope): StateFlow<Boolean> {
    val manager = checkNotNull(context.getSystemService(ConnectivityManager::class.java))
    fun isConnected() = manager.getNetworkCapabilities(manager.activeNetwork).hasInternet()

    return callbackFlow {
        val lock = Any()
        var defaultNetwork: Network? = null
        var reported = false
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                synchronized(lock) { defaultNetwork = network }
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                synchronized(lock) {
                    if (network == defaultNetwork) {
                        reported = true
                        trySend(capabilities.hasInternet())
                    }
                }
            }

            override fun onLost(network: Network) {
                synchronized(lock) {
                    if (network == defaultNetwork) {
                        defaultNetwork = null
                        reported = true
                        trySend(false)
                    }
                }
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        // Start with the system's current state unless a callback has already supplied newer information.
        synchronized(lock) { if (!reported) trySend(isConnected()) }
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.stateIn(scope, SharingStarted.Eagerly, isConnected())
}

private fun NetworkCapabilities?.hasInternet(): Boolean = this != null &&
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
    hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
