package com.butcher.launcher.core.common

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

internal class ConnectivityMonitor(
    context: Context,
) {
    private val cm: ConnectivityManager? = context.applicationContext.getSystemService()

    fun isOnlineNow(): Boolean {
        val manager = cm ?: return false
        val active = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun onlineFlow(): Flow<Boolean> =
        callbackFlow {
            val manager = cm
            if (manager == null) {
                trySend(false)
                awaitClose {}
                return@callbackFlow
            }
            trySend(isOnlineNow())
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        trySend(isOnlineNow())
                    }

                    override fun onLost(network: Network) {
                        trySend(isOnlineNow())
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        trySend(isOnlineNow())
                    }
                }
            try {
                manager.registerDefaultNetworkCallback(callback)
            } catch (_: Exception) {
                trySend(isOnlineNow())
            }
            awaitClose {
                try {
                    manager.unregisterNetworkCallback(callback)
                } catch (_: Exception) {
                    // Already unregistered or unavailable.
                }
            }
        }.distinctUntilChanged()
}
