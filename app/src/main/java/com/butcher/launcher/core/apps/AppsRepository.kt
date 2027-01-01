package com.butcher.launcher.core.apps

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import com.butcher.launcher.core.common.ProcessSingleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val TAG = "AppsRepository"

private val VIDEO_PACKAGES =
    listOf(
        "com.google.android.youtube",
        "app.revanced.android.youtube",
        "com.vanced.android.youtube",
        "com.netflix.mediaclient",
    )

private val VEHICLE_KEYWORDS =
    listOf(
        "torque",
        "carscanner",
        "obd",
        "carinfo",
        "vehicle",
        "canbus",
        "carsettings",
        "hvac",
    )

internal class AppsRepository private constructor(
    private val context: Context,
) {
    private val launcherApps: LauncherApps? = context.applicationContext.getSystemService()
    private val roleManager: RoleManager? = context.applicationContext.getSystemService()

    @Volatile
    private var cachedApps: List<AppEntry> = emptyList()

    fun appsFlow(): Flow<List<AppEntry>> =
        callbackFlow {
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
        return tryStartActivity(intent)
    }

    fun openAppInfo(packageName: String): Boolean =
        tryStartActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )

    fun openSelfAppInfo(): Boolean = openAppInfo(context.packageName)

    fun uninstallApp(packageName: String): Boolean =
        tryStartActivity(
            Intent(Intent.ACTION_DELETE, "package:$packageName".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )

    fun isDefaultHomeLauncher(): Boolean =
        try {
            val roleAvailable = roleManager?.isRoleAvailable(RoleManager.ROLE_HOME) == true
            val roleHeld = roleAvailable && roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            val intent =
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                }
            val resolved =
                context.packageManager.resolveActivity(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )
            resolveIsDefaultHomeLauncher(
                selfPackageName = context.packageName,
                roleAvailable = roleAvailable,
                roleHeld = roleHeld,
                resolvedHomePackage = resolved?.activityInfo?.packageName,
            )
        } catch (_: Exception) {
            false
        }

    fun openHomeLauncherSettings(): Boolean =
        tryStartActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) ||
            tryStartActivity(
                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            ) ||
            tryStartActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun launchPackage(packageName: String): Boolean {
        val pkg = packageName.trim()
        if (pkg.isEmpty()) return false
        cachedApps.firstOrNull { it.packageName == pkg }?.let { return launch(it) }
        val intent =
            context.packageManager
                .getLaunchIntentForPackage(pkg)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?: return false
        return tryStartActivity(intent)
    }

    fun launchDockShortcut(
        kind: DockShortcutKind,
        overridePackage: String = "",
    ): Boolean {
        if (overridePackage.isNotBlank() && launchPackage(overridePackage)) {
            return true
        }
        return when (kind) {
            DockShortcutKind.PHONE -> {
                tryStartActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }

            DockShortcutKind.VOICE -> {
                tryStartActivity(Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) ||
                    tryStartActivity(Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }

            DockShortcutKind.VIDEO -> {
                val installed = cachedApps.associateBy { it.packageName }
                val match = VIDEO_PACKAGES.firstNotNullOfOrNull { installed[it] }
                if (match != null) {
                    launch(match)
                } else {
                    tryStartActivity(
                        Intent(Intent.ACTION_VIEW, "https://m.youtube.com".toUri())
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }

            DockShortcutKind.VEHICLE -> {
                val match =
                    cachedApps.firstOrNull { app ->
                        val text = "${app.packageName} ${app.label}".lowercase(Locale.US)
                        VEHICLE_KEYWORDS.any { it in text }
                    }
                if (match != null) {
                    launch(match)
                } else {
                    tryStartActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }

    private fun tryStartActivity(intent: Intent): Boolean =
        try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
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
                    }.sortedBy { it.label.lowercase(Locale.getDefault()) }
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

internal fun resolveIsDefaultHomeLauncher(
    selfPackageName: String,
    roleAvailable: Boolean,
    roleHeld: Boolean,
    resolvedHomePackage: String?,
): Boolean {
    if (roleAvailable) {
        return roleHeld && (resolvedHomePackage == null || resolvedHomePackage == selfPackageName)
    }
    return resolvedHomePackage == selfPackageName
}
