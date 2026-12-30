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

private val Context.dockDataStore: DataStore<Preferences> by preferencesDataStore(name = "butcher_dock")

internal enum class DockAppSlot(
    val label: String,
) {
    MUSIC("Music"),
    NAV("Navigation"),
    BROWSER("Browser"),
}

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
        val slot: DockAppSlot,
        val app: AppEntry,
    ) : DockItem(id = "slot:${slot.name}", label = app.label)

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

    fun resolveDockItems(
        customOrder: List<String>,
        installed: List<AppEntry>,
        settings: ButcherSettings,
    ): List<DockItem> {
        val apps = resolveFixedSlotApps(installed, settings)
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
        val legacyPkgToItem = apps.associateBy { "app:${it.app.packageName}" }
        val ordered = ArrayList<DockItem>(allItems.size)
        for (id in customOrder) {
            val resolved = byId[id] ?: legacyPkgToItem[id]
            if (resolved != null && ordered.none { it.id == resolved.id }) {
                ordered.add(resolved)
            }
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

    companion object {
        private val KEY_PINNED = stringPreferencesKey("pinned_packages")
        private val KEY_PINNED_CUSTOMIZED = booleanPreferencesKey("dock_pinned_customized")
        private val KEY_DOCK_ORDER = stringPreferencesKey("dock_order_ids")
        private val holder = ProcessSingleton(::DockStore)

        fun get(context: Context): DockStore = holder.get(context)
    }
}

internal fun resolveFixedSlotApps(
    installed: List<AppEntry>,
    settings: ButcherSettings,
): List<DockItem.App> {
    val byPkg = installed.associateBy { it.packageName }
    val resolved = ArrayList<DockItem.App>(3)
    val autoPickedPackages = HashSet<String>()

    fun resolveSlot(
        slot: DockAppSlot,
        overridePkg: String,
        preferredPackages: List<String>,
        fallbackKeywords: List<String>,
    ) {
        val explicit = overridePkg.trim().takeIf { it.isNotEmpty() }?.let { byPkg[it] }
        if (explicit != null) {
            resolved.add(DockItem.App(slot = slot, app = explicit))
            return
        }
        val auto =
            pickBestMatch(
                byPkg = byPkg,
                installed = installed,
                preferredPackages = preferredPackages,
                fallbackKeywords = fallbackKeywords,
                excludePackages = autoPickedPackages,
            )
        if (auto != null) {
            autoPickedPackages.add(auto.packageName)
            resolved.add(DockItem.App(slot = slot, app = auto))
        }
    }

    resolveSlot(
        slot = DockAppSlot.MUSIC,
        overridePkg = settings.dockMusicPackage,
        preferredPackages = MUSIC_DEFAULT_PACKAGES,
        fallbackKeywords = listOf("music", "spotify", "audio"),
    )
    resolveSlot(
        slot = DockAppSlot.NAV,
        overridePkg = settings.dockNavPackage,
        preferredPackages = NAV_DEFAULT_PACKAGES,
        fallbackKeywords = listOf("maps", "waze", "nav"),
    )
    resolveSlot(
        slot = DockAppSlot.BROWSER,
        overridePkg = settings.dockBrowserPackage,
        preferredPackages = BROWSER_DEFAULT_PACKAGES,
        fallbackKeywords = listOf("chrome", "browser", "firefox"),
    )
    if (resolved.isNotEmpty()) return resolved
    val fallbackSlots = DockAppSlot.entries
    return installed.take(fallbackSlots.size).mapIndexed { index, entry ->
        DockItem.App(slot = fallbackSlots[index], app = entry)
    }
}

private fun pickBestMatch(
    byPkg: Map<String, AppEntry>,
    installed: List<AppEntry>,
    preferredPackages: List<String>,
    fallbackKeywords: List<String>,
    excludePackages: Set<String>,
): AppEntry? {
    for (pkg in preferredPackages) {
        if (pkg !in excludePackages) {
            byPkg[pkg]?.let { return it }
        }
    }
    return installed.firstOrNull { app ->
        if (app.packageName in excludePackages) return@firstOrNull false
        val text = "${app.packageName} ${app.label}".lowercase(Locale.US)
        fallbackKeywords.any { it in text }
    }
}
