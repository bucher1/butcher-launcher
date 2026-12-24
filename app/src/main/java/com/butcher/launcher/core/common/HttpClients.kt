package com.butcher.launcher.core.common

import android.content.Context
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File

private const val HTTP_CACHE_DIR = "http_cache"
private const val HTTP_CACHE_BYTES = 5L * 1024 * 1024

internal object HttpClients {
    private val base: OkHttpClient by lazy { OkHttpClient() }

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
