package com.butcher.launcher.core.apps

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.butcher.launcher.core.common.ProcessSingleton
import com.butcher.launcher.core.settings.ButcherSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.Locale

private const val MAX_PINNED_APPS = 8
private val Context.dockDataStore: DataStore<Preferences> by preferencesDataStore(name = "butcher_dock")

internal enum class DockShortcutKind(
    val label: String,
) {
    PHONE("Phone"),
    VOICE("Voice Assistant"),
    VIDEO("YouTube / Video"),
    VEHICLE("Vehicle / Car Info"),
}

internal sealed class DockItem(
    val id: String,
    val label: String,
) {
    data object Drawer : DockItem(id = "system:drawer", label = "Apps")

    data object Settings : DockItem(id = "system:settings", label = "Settings")

    data class App(
        val app: AppEntry,
    ) : DockItem(id = "app:${app.packageName}", label = app.label)

    data class Shortcut(
        val kind: DockShortcutKind,
    ) : DockItem(id = "shortcut:${kind.name}", label = kind.label)
}

private val MUSIC_DEFAULT_PACKAGES =
    listOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.apple.android.music",
        "com.amazon.mp3",
        "com.soundcloud.android",
        "com.aspiro.tidal",
    )

private val NAV_DEFAULT_PACKAGES =
    listOf(
        "com.google.android.apps.maps",
        "com.waze",
        "net.osmand.plus",
        "net.osmand",
        "com.sygic.aura",
        "com.here.app.maps",
    )

private val BROWSER_DEFAULT_PACKAGES =
    listOf(
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.opera.browser",
        "com.sec.android.app.sbrowser",
    )

internal class DockStore private constructor(
    context: Context,
) {
    private val dataStore = context.applicationContext.dockDataStore

    val pinnedPackagesFlow: Flow<List<String>> =
        dataStore.data
            .catch { err ->
                if (err is IOException) {
                    emit(
                        androidx.datastore.preferences.core
                            .emptyPreferences(),
                    )
                } else {
                    throw err
                }
            }.map { prefs ->
                val customized = prefs[KEY_PINNED_CUSTOMIZED] == true
                val raw = prefs[KEY_PINNED] ?: if (customized) "" else return@map emptyList()
                val parsed = raw
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(MAX_PINNED_APPS)
                if (customized && parsed.isEmpty()) listOf(EMPTY_PINNED_SENTINEL) else parsed
            }

    val dockOrderFlow: Flow<List<String>> =
        dataStore.data
            .catch { err ->
                if (err is IOException) {
                    emit(
                        androidx.datastore.preferences.core
                            .emptyPreferences(),
                    )
                } else {
                    throw err
                }
            }.map { prefs ->
                val raw = prefs[KEY_DOCK_ORDER] ?: return@map emptyList()
                raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            }

    fun resolveDockApps(
        pinnedPackages: List<String>,
        installed: List<AppEntry>,
    ): List<AppEntry> {
        val byPkg = installed.associateBy { it.packageName }
        if (pinnedPackages.size == 1 && pinnedPackages[0] == EMPTY_PINNED_SENTINEL) {
            return emptyList()
        }
        if (pinnedPackages.isNotEmpty()) {
            val matched = pinnedPackages.mapNotNull { byPkg[it] }
            if (matched.isNotEmpty()) return matched.take(MAX_PINNED_APPS)
        }
        // Default middle dock order (left -> right): Music · Nav · Browser
        val defaults = ArrayList<AppEntry>(3)
        pickBestMatch(byPkg, installed, MUSIC_DEFAULT_PACKAGES, listOf("music", "spotify", "audio"))
            ?.let { defaults.add(it) }
        pickBestMatch(byPkg, installed, NAV_DEFAULT_PACKAGES, listOf("maps", "waze", "nav"))
            ?.let { if (it !in defaults) defaults.add(it) }
        pickBestMatch(byPkg, installed, BROWSER_DEFAULT_PACKAGES, listOf("chrome", "browser", "firefox"))
            ?.let { if (it !in defaults) defaults.add(it) }
        if (defaults.isNotEmpty()) return defaults
        return installed.take(3)
    }

    fun resolveDockItems(
        pinnedPackages: List<String>,
        customOrder: List<String>,
        installed: List<AppEntry>,
        settings: ButcherSettings,
    ): List<DockItem> {
        val apps = resolveDockApps(pinnedPackages, installed).map { DockItem.App(it) }
        val shortcuts =
            buildList {
                if (settings.showDockPhone) add(DockItem.Shortcut(DockShortcutKind.PHONE))
                if (settings.showDockVoice) add(DockItem.Shortcut(DockShortcutKind.VOICE))
                if (settings.showDockVideo) add(DockItem.Shortcut(DockShortcutKind.VIDEO))
                if (settings.showDockVehicle) add(DockItem.Shortcut(DockShortcutKind.VEHICLE))
            }
        val allItems = listOf(DockItem.Drawer) + apps + shortcuts + listOf(DockItem.Settings)
        if (customOrder.isEmpty()) return allItems

        val byId = allItems.associateBy { it.id }
        val ordered = ArrayList<DockItem>(allItems.size)
        for (id in customOrder) {
            byId[id]?.let { ordered.add(it) }
        }
        // Preserve default anchor positions when migrating older saved orders that omitted system items.
        if (ordered.none { it.id == DockItem.Drawer.id }) {
            ordered.add(0, DockItem.Drawer)
        }
        for (item in allItems) {
            if (item.id != DockItem.Settings.id && ordered.none { it.id == item.id }) {
                ordered.add(item)
            }
        }
        if (ordered.none { it.id == DockItem.Settings.id }) {
            ordered.add(DockItem.Settings)
        }
        return ordered
    }

    suspend fun togglePin(
        packageName: String,
        installedApps: List<AppEntry>,
    ) {
        dataStore.edit { prefs ->
            val customized = prefs[KEY_PINNED_CUSTOMIZED] == true
            val saved =
                (prefs[KEY_PINNED] ?: "")
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            // Seed with current default dock apps on first customization so pinning/removing an app
            // edits the visible dock instead of wiping Music / Nav / Browser.
            val current =
                if (!customized && saved.isEmpty()) {
                    resolveDockApps(emptyList(), installedApps).map { it.packageName }.toMutableList()
                } else {
                    saved.toMutableList()
                }
            if (packageName in current) {
                current.remove(packageName)
            } else {
                if (current.size >= MAX_PINNED_APPS) current.removeAt(current.lastIndex)
                current.add(packageName)
            }
            prefs[KEY_PINNED_CUSTOMIZED] = true
            prefs[KEY_PINNED] = current.joinToString(",")
        }
    }

    suspend fun saveOrder(orderedIds: List<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_DOCK_ORDER] = orderedIds.joinToString(",")
        }
    }

    suspend fun resetDefaults() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_PINNED)
            prefs.remove(KEY_PINNED_CUSTOMIZED)
            prefs.remove(KEY_DOCK_ORDER)
        }
    }

    private fun pickBestMatch(
        byPkg: Map<String, AppEntry>,
        installed: List<AppEntry>,
        preferredPackages: List<String>,
        fallbackKeywords: List<String>,
    ): AppEntry? {
        for (pkg in preferredPackages) {
            byPkg[pkg]?.let { return it }
        }
        return installed.firstOrNull { app ->
            val text = "${app.packageName} ${app.label}".lowercase(Locale.US)
            fallbackKeywords.any { it in text }
        }
    }

    companion object {
        private const val EMPTY_PINNED_SENTINEL = "__none__"
        private val KEY_PINNED = stringPreferencesKey("pinned_packages")
        private val KEY_PINNED_CUSTOMIZED = booleanPreferencesKey("dock_pinned_customized")
        private val KEY_DOCK_ORDER = stringPreferencesKey("dock_order_ids")
        private val holder = ProcessSingleton(::DockStore)

        fun get(context: Context): DockStore = holder.get(context)
    }
}
