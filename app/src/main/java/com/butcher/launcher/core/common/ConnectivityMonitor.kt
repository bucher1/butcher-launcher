package com.butcher.launcher.core.common

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest

private const val RECONNECT_DEBOUNCE_MS = 2_000L

internal data class NetworkStatus(
    val online: Boolean,
    val metered: Boolean,
    val isUnmeteredWifi: Boolean = online && !metered,
)

internal class ConnectivityMonitor(
    context: Context,
) {
    private val cm: ConnectivityManager? = context.applicationContext.getSystemService()

    fun statusNow(): NetworkStatus {
        val manager = cm ?: return NetworkStatus(online = false, metered = false, isUnmeteredWifi = false)
        val active =
            manager.activeNetwork
                ?: return NetworkStatus(online = false, metered = false, isUnmeteredWifi = false)
        val caps =
            manager.getNetworkCapabilities(active)
                ?: return NetworkStatus(online = false, metered = false, isUnmeteredWifi = false)
        val online =
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val metered =
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
                manager.isActiveNetworkMetered
        val hasWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        return NetworkStatus(
            online = online,
            metered = metered,
            isUnmeteredWifi = online && hasWifi && !metered,
        )
    }

    fun isOnlineNow(): Boolean = statusNow().online

    /**
     * Emits validated [NetworkStatus] changes. Offline transitions emit immediately so downloads
     * pause right away; online transitions debounce briefly so flaky cell/hotspot handoffs settle
     * before triggering background refreshes.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun statusFlow(): Flow<NetworkStatus> =
        rawStatusFlow()
            .distinctUntilChanged()
            .transformLatest { status ->
                if (status.online) {
                    delay(RECONNECT_DEBOUNCE_MS)
                }
                emit(status)
            }.distinctUntilChanged()

    fun onlineFlow(): Flow<Boolean> = statusFlow().map { it.online }.distinctUntilChanged()

    private fun rawStatusFlow(): Flow<NetworkStatus> =
        callbackFlow {
            val manager = cm
            if (manager == null) {
                trySend(NetworkStatus(online = false, metered = false))
                awaitClose {}
                return@callbackFlow
            }
            trySend(statusNow())
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        trySend(statusNow())
                    }

                    override fun onLost(network: Network) {
                        trySend(statusNow())
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        trySend(statusNow())
                    }
                }
            try {
                manager.registerDefaultNetworkCallback(callback)
            } catch (_: Exception) {
                trySend(statusNow())
            }
            awaitClose {
                try {
                    manager.unregisterNetworkCallback(callback)
                } catch (_: Exception) {
                    // Already unregistered or unavailable.
                }
            }
        }
}
