package com.butcher.launcher.core.common

import android.content.Context

internal class ProcessSingleton<T : Any>(
    private val create: (Context) -> T,
) {
    @Volatile
    private var instance: T? = null

    fun get(context: Context): T =
        instance ?: synchronized(this) {
            instance ?: create(context.applicationContext).also { instance = it }
        }
}
