package com.butcher.launcher.core.common

import android.content.Context
import okhttp3.Cache
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.io.File
import java.net.Inet4Address

private const val HTTP_CACHE_DIR = "http_cache"
private const val HTTP_CACHE_BYTES = 5L * 1024 * 1024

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

    private val cachedClient =
        ProcessSingleton { app ->
            base
                .newBuilder()
                .cache(Cache(File(app.cacheDir, HTTP_CACHE_DIR), HTTP_CACHE_BYTES))
                .build()
        }

    val plain: OkHttpClient get() = base

    fun cached(context: Context): OkHttpClient = cachedClient.get(context)
}
