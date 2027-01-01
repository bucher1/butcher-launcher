package com.butcher.launcher.core.common

import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.Inet4Address

internal object HttpClients {
    /**
     * Prefer IPv4 addresses ahead of IPv6 so in-car head units and mobile hotspots
     * with broken IPv6 routes do not stall new connections for several seconds.
     */
    private val ipv4FirstDns =
        Dns { hostname ->
            val all = Dns.SYSTEM.lookup(hostname)
            val v4 = all.filterIsInstance<Inet4Address>()
            if (v4.isEmpty()) all else v4 + all.filterNot { it is Inet4Address }
        }

    private val base: OkHttpClient by lazy {
        val dispatcher =
            Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 12
            }
        OkHttpClient
            .Builder()
            .dns(ipv4FirstDns)
            .dispatcher(dispatcher)
            .build()
    }

    val plain: OkHttpClient get() = base
}
