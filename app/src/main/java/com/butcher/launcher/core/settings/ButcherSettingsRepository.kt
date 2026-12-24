package com.butcher.launcher.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.butcher.launcher.core.common.ProcessSingleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.butcherSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "butcher_settings",
)

internal class ButcherSettingsRepository private constructor(
    context: Context,
) {
    private val dataStore = context.applicationContext.butcherSettingsDataStore

    val settingsFlow: Flow<ButcherSettings> =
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
            }.map(::fromPreferences)

    suspend fun update(transform: (ButcherSettings) -> ButcherSettings) {
        dataStore.edit { prefs ->
            val next = transform(fromPreferences(prefs))
            prefs[KEY_THEME_MODE] = next.themeMode.name
            prefs[KEY_SPEED_UNIT] = next.speedUnit.name
            prefs[KEY_TEMP_UNIT] = next.tempUnit.name
            prefs[KEY_CLOCK_FORMAT] = next.clockFormat.name
            prefs[KEY_SHOW_DATE] = next.showDateWithClock
            prefs[KEY_SHOW_WEATHER] = next.showWeather
            prefs[KEY_SHOW_SPEED_LIMIT] = next.showSpeedLimit
            prefs[KEY_SHOW_3D_BUILDINGS] = next.show3dBuildings
            prefs[KEY_NORTH_UP] = next.northUp
            prefs[KEY_MAP_ZOOM] = next.mapZoom.coerceIn(12f, 18.5f)
            prefs[KEY_MAP_TILT] = next.mapTiltDeg.coerceIn(0f, 60f)
            prefs[KEY_MUSIC_AUTO_HIDE] = next.musicAutoHideWhenIdle
            prefs[KEY_MONOCHROME_DOCK] = next.monochromeDockIcons
            prefs[KEY_CACHE_RADIUS_KM] = next.cacheRadiusKm.coerceIn(10, 150)
        }
    }

    suspend fun resetAll() {
        dataStore.edit { it.clear() }
    }

    private fun fromPreferences(prefs: Preferences): ButcherSettings =
        ButcherSettings(
            themeMode = enumOrDefault(prefs[KEY_THEME_MODE], ThemeMode.DARK),
            speedUnit = enumOrDefault(prefs[KEY_SPEED_UNIT], SpeedUnitPreference.KMH),
            tempUnit = enumOrDefault(prefs[KEY_TEMP_UNIT], TempUnitPreference.CELSIUS),
            clockFormat = enumOrDefault(prefs[KEY_CLOCK_FORMAT], ClockFormatPreference.AUTO),
            showDateWithClock = prefs[KEY_SHOW_DATE] ?: true,
            showWeather = prefs[KEY_SHOW_WEATHER] ?: true,
            showSpeedLimit = prefs[KEY_SHOW_SPEED_LIMIT] ?: true,
            show3dBuildings = prefs[KEY_SHOW_3D_BUILDINGS] ?: true,
            northUp = prefs[KEY_NORTH_UP] ?: false,
            mapZoom = (prefs[KEY_MAP_ZOOM] ?: 15.5f).coerceIn(12f, 18.5f),
            mapTiltDeg = (prefs[KEY_MAP_TILT] ?: 45f).coerceIn(0f, 60f),
            musicAutoHideWhenIdle = prefs[KEY_MUSIC_AUTO_HIDE] ?: true,
            monochromeDockIcons = prefs[KEY_MONOCHROME_DOCK] ?: false,
            cacheRadiusKm = (prefs[KEY_CACHE_RADIUS_KM] ?: 50).coerceIn(10, 150),
        )

    private inline fun <reified T : Enum<T>> enumOrDefault(
        raw: String?,
        default: T,
    ): T =
        if (raw == null) {
            default
        } else {
            try {
                enumValueOf<T>(raw)
            } catch (_: IllegalArgumentException) {
                default
            }
        }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_SPEED_UNIT = stringPreferencesKey("speed_unit")
        private val KEY_TEMP_UNIT = stringPreferencesKey("temp_unit")
        private val KEY_CLOCK_FORMAT = stringPreferencesKey("clock_format")
        private val KEY_SHOW_DATE = booleanPreferencesKey("show_date_with_clock")
        private val KEY_SHOW_WEATHER = booleanPreferencesKey("show_weather")
        private val KEY_SHOW_SPEED_LIMIT = booleanPreferencesKey("show_speed_limit")
        private val KEY_SHOW_3D_BUILDINGS = booleanPreferencesKey("show_3d_buildings")
        private val KEY_NORTH_UP = booleanPreferencesKey("north_up")
        private val KEY_MAP_ZOOM = floatPreferencesKey("map_zoom")
        private val KEY_MAP_TILT = floatPreferencesKey("map_tilt_deg")
        private val KEY_MUSIC_AUTO_HIDE = booleanPreferencesKey("music_auto_hide_when_idle")
        private val KEY_MONOCHROME_DOCK = booleanPreferencesKey("monochrome_dock_icons")
        private val KEY_CACHE_RADIUS_KM = intPreferencesKey("cache_radius_km")

        private val holder = ProcessSingleton(::ButcherSettingsRepository)

        fun get(context: Context): ButcherSettingsRepository = holder.get(context)
    }
}
