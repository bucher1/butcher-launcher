package com.butcher.launcher.core.apps

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.util.Log
import androidx.core.content.getSystemService
import com.butcher.launcher.core.common.ProcessSingleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "AppsRepository"

internal class AppsRepository private constructor(
    private val context: Context,
) {
    private val launcherApps: LauncherApps? = context.applicationContext.getSystemService()

    @Volatile
    private var cachedApps: List<AppEntry> = emptyList()

    fun appsFlow(): Flow<List<AppEntry>> =
        callbackFlow {
            // Emit immediately so cold start and resume never block the dashboard UI.
            trySend(cachedApps)

            val service = launcherApps
            if (service == null) {
                awaitClose {}
                return@callbackFlow
            }

            var reloadJob: Job? = null

            fun reload() {
                reloadJob?.cancel()
                reloadJob =
                    launch(Dispatchers.IO) {
                        val loaded = loadInstalledApps(service)
                        cachedApps = loaded
                        trySend(loaded)
                    }
            }

            val callback =
                object : LauncherApps.Callback() {
                    override fun onPackageRemoved(
                        packageName: String?,
                        user: android.os.UserHandle?,
                    ) = reload()

                    override fun onPackageAdded(
                        packageName: String?,
                        user: android.os.UserHandle?,
                    ) = reload()

                    override fun onPackageChanged(
                        packageName: String?,
                        user: android.os.UserHandle?,
                    ) = reload()

                    override fun onPackagesAvailable(
                        packageNames: Array<out String>?,
                        user: android.os.UserHandle?,
                        replacing: Boolean,
                    ) = reload()

                    override fun onPackagesUnavailable(
                        packageNames: Array<out String>?,
                        user: android.os.UserHandle?,
                        replacing: Boolean,
                    ) = reload()
                }

            var registered = false
            try {
                service.registerCallback(callback)
                registered = true
            } catch (err: Exception) {
                Log.w(TAG, "Failed to register LauncherApps callback: ${err.message}")
            }
            reload()

            awaitClose {
                reloadJob?.cancel()
                if (registered) {
                    try {
                        service.unregisterCallback(callback)
                    } catch (_: Exception) {
                        // Already unregistered.
                    }
                }
            }
        }.flowOn(Dispatchers.Main.immediate)

    fun launch(app: AppEntry): Boolean {
        val service = launcherApps
        if (service != null) {
            try {
                service.startMainActivity(app.componentName, Process.myUserHandle(), null, null)
                return true
            } catch (_: Exception) {
                // Fall back to standard package launch intent.
            }
        }
        val intent =
            context.packageManager
                .getLaunchIntentForPackage(app.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?: return false
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun loadInstalledApps(service: LauncherApps): List<AppEntry> =
        withContext(Dispatchers.IO) {
            val selfPkg = context.packageName
            try {
                service
                    .getActivityList(null, Process.myUserHandle())
                    .asSequence()
                    .filter { it.applicationInfo.packageName != selfPkg }
                    .map { info ->
                        AppEntry(
                            packageName = info.applicationInfo.packageName,
                            activityName = info.name,
                            label = info.label.toString(),
                            icon =
                                try {
                                    info.getIcon(0)
                                } catch (_: Exception) {
                                    null
                                },
                        )
                    }.sortedBy { it.label.lowercase() }
                    .toList()
            } catch (err: Exception) {
                Log.w(TAG, "Failed to load installed apps: ${err.message}")
                cachedApps
            }
        }

    companion object {
        private val holder = ProcessSingleton(::AppsRepository)

        fun get(context: Context): AppsRepository = holder.get(context)
    }
}
