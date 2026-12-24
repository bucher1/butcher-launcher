package com.butcher.launcher.core.apps

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.butcher.launcher.core.common.ProcessSingleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private const val MAX_DOCK_SLOTS = 5
private val Context.dockDataStore: DataStore<Preferences> by preferencesDataStore(name = "butcher_dock")

private val PREFERRED_DEFAULT_PACKAGES =
    listOf(
        "com.google.android.apps.maps",
        "com.waze",
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.android.chrome",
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
                val raw = prefs[KEY_PINNED] ?: return@map emptyList()
                raw
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(MAX_DOCK_SLOTS)
            }

    fun resolveDockApps(
        pinnedPackages: List<String>,
        installed: List<AppEntry>,
    ): List<AppEntry> {
        val byPkg = installed.associateBy { it.packageName }
        if (pinnedPackages.isNotEmpty()) {
            val matched = pinnedPackages.mapNotNull { byPkg[it] }
            if (matched.isNotEmpty()) return matched.take(MAX_DOCK_SLOTS)
        }
        val preferred = PREFERRED_DEFAULT_PACKAGES.mapNotNull { byPkg[it] }
        if (preferred.isNotEmpty()) return preferred.take(MAX_DOCK_SLOTS)
        return installed.take(MAX_DOCK_SLOTS)
    }

    suspend fun togglePin(packageName: String) {
        dataStore.edit { prefs ->
            val current =
                (prefs[KEY_PINNED] ?: "")
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toMutableList()
            if (packageName in current) {
                current.remove(packageName)
            } else {
                if (current.size >= MAX_DOCK_SLOTS) current.removeAt(current.lastIndex)
                current.add(packageName)
            }
            prefs[KEY_PINNED] = current.joinToString(",")
        }
    }

    suspend fun resetDefaults() {
        dataStore.edit { it.remove(KEY_PINNED) }
    }

    companion object {
        private val KEY_PINNED = stringPreferencesKey("pinned_packages")
        private val holder = ProcessSingleton(::DockStore)

        fun get(context: Context): DockStore = holder.get(context)
    }
}
