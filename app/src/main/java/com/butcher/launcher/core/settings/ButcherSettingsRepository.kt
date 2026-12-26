package com.butcher.launcher.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.butcher.launcher.core.common.ProcessSingleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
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
            prefs[KEY_THEME_MODE] = if (next.themePreset.isDark) ThemeMode.DARK.name else ThemeMode.LIGHT.name
            prefs[KEY_THEME_PRESET] = next.themePreset.name
            prefs[KEY_DAY_THEME_PRESET] = next.dayThemePreset.name
            prefs[KEY_NIGHT_THEME_PRESET] = next.nightThemePreset.name
            prefs[KEY_HUD_LAYOUT] = next.hudLayout.name
            prefs[KEY_AUTO_DAY_NIGHT] = next.autoDayNightTheme
            prefs[KEY_SPEED_UNIT] = next.speedUnit.name
            prefs[KEY_TEMP_UNIT] = next.tempUnit.name
            prefs[KEY_CLOCK_FORMAT] = next.clockFormat.name
            prefs[KEY_WEATHER_PROVIDER] = next.weatherProvider.name
            prefs[KEY_SHOW_DATE] = next.showDateWithClock
            prefs[KEY_SHOW_WEATHER] = next.showWeather
            prefs[KEY_SHOW_SPEED_LIMIT] = next.showSpeedLimit
            prefs[KEY_OVERSPEED_BUFFER] = next.overspeedBufferUnits.coerceIn(0, MAX_OVERSPEED_BUFFER_UNITS)
            prefs[KEY_SHOW_3D_BUILDINGS] = next.show3dBuildings
            prefs[KEY_NORTH_UP] = next.northUp
            prefs[KEY_MAP_ZOOM] = safeFloat(next.mapZoom, 17.0f, 12f, 18.5f)
            prefs[KEY_MAP_TILT] = safeFloat(next.mapTiltDeg, 55f, 0f, 60f)
            prefs[KEY_MUSIC_CARD_STYLE] = next.musicCardStyle.name
            prefs[KEY_MUSIC_AUTO_HIDE] = next.musicAutoHideSeconds > 0
            prefs[KEY_MUSIC_AUTO_HIDE_SECONDS] = next.musicAutoHideSeconds.coerceIn(0, MAX_MUSIC_AUTO_HIDE_SECONDS)
            prefs[KEY_SHOW_TRIP_WHEN_IDLE] = next.showTripWhenIdle
            prefs[KEY_SPEEDOMETER_ON_RIGHT] = next.speedometerOnRight
            prefs[KEY_MONOCHROME_DOCK] = next.monochromeDockIcons
            prefs[KEY_DOCK_PHONE] = next.showDockPhone
            prefs[KEY_DOCK_VOICE] = next.showDockVoice
            prefs[KEY_DOCK_VIDEO] = next.showDockVideo
            prefs[KEY_DOCK_VEHICLE] = next.showDockVehicle
            prefs[KEY_DRAWER_PINNED] = next.drawerPinnedPackages
            prefs[KEY_HIDDEN_PACKAGES] = next.hiddenPackages
            prefs[KEY_ALLOW_METERED] = next.allowMeteredDownloads
            prefs[KEY_ONBOARDING_COMPLETED] = next.onboardingCompleted
            prefs[KEY_CACHE_RADIUS_KM] = next.cacheRadiusKm.coerceIn(10, 150)
            prefs[KEY_SCALE_OVERALL] = safeFloat(next.overallUiScale, 1.0f, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            prefs[KEY_SCALE_STATUS] = safeFloat(next.statusBarScale, 1.0f, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            prefs[KEY_SCALE_SPEED] = safeFloat(next.speedometerScale, 1.0f, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            prefs[KEY_SCALE_DOCK] = safeFloat(next.dockScale, 1.0f, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            prefs[KEY_SCALE_MUSIC] = safeFloat(next.musicScale, 1.0f, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            prefs[KEY_SCALE_CONTROLS] = safeFloat(next.mapControlsScale, 1.0f, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            prefs[KEY_GLASS_STYLE] = next.glassStyle.name
            prefs[KEY_GLASS_CUSTOM_COLOR] = next.customGlassColorArgb
            prefs[KEY_GLASS_OPACITY] = safeFloat(next.glassOpacity, 0.74f, 0.22f, 0.95f)
            prefs[KEY_GLASS_BLUR_DP] = safeFloat(next.glassBlurDp, 18f, 0f, 30f)
            prefs[KEY_GLASS_BORDER_ALPHA] = safeFloat(next.glassBorderAlpha, 0.0f, 0f, 0.45f)
            prefs[KEY_CARD_CORNER_RADIUS_DP] = safeFloat(next.cardCornerRadiusDp, 12f, 8f, 26f)
            prefs[KEY_MAP_VEHICLE_COLOR] = next.mapVehicleColorHex.trim()
            prefs[KEY_MAP_ROAD_MAJOR_COLOR] = next.mapRoadMajorColorHex.trim()
            prefs[KEY_MAP_ROAD_MINOR_COLOR] = next.mapRoadMinorColorHex.trim()
            prefs[KEY_MAP_BACKGROUND_COLOR] = next.mapBackgroundColorHex.trim()
            prefs[KEY_MAP_WATER_COLOR] = next.mapWaterColorHex.trim()
            prefs[KEY_MAP_BUILDING_COLOR] = next.mapBuildingColorHex.trim()
        }
    }

    suspend fun saveLastLocation(location: SavedLocation) {
        if (!location.latitude.isFinite() || !location.longitude.isFinite()) return
        dataStore.edit { prefs ->
            prefs[KEY_LAST_LAT] = location.latitude
            prefs[KEY_LAST_LON] = location.longitude
            prefs[KEY_LAST_BEARING] = location.bearingDeg.takeIf { it.isFinite() } ?: 0f
        }
    }

    suspend fun readLastLocation(): SavedLocation? {
        val prefs =
            try {
                dataStore.data.first()
            } catch (_: Exception) {
                return null
            }
        val lat = prefs[KEY_LAST_LAT]?.takeIf { it.isFinite() } ?: return null
        val lon = prefs[KEY_LAST_LON]?.takeIf { it.isFinite() } ?: return null
        val bearing = prefs[KEY_LAST_BEARING]?.takeIf { it.isFinite() } ?: 0f
        return SavedLocation(latitude = lat, longitude = lon, bearingDeg = bearing)
    }

    suspend fun resetAll() {
        dataStore.edit { prefs ->
            val wasOnboarded = prefs[KEY_ONBOARDING_COMPLETED] ?: true
            prefs.clear()
            prefs[KEY_ONBOARDING_COMPLETED] = wasOnboarded
        }
    }

    private fun fromPreferences(prefs: Preferences): ButcherSettings {
        val defaults = ButcherSettings()
        val legacyMode = enumOrDefault(prefs[KEY_THEME_MODE], defaults.themeMode)
        val defaultPresetForLegacy =
            if (legacyMode == ThemeMode.LIGHT) ThemePreset.ARCTIC_SILVER else defaults.themePreset
        val legacyAutoHide = prefs[KEY_MUSIC_AUTO_HIDE]
        val autoHideSec =
            prefs[KEY_MUSIC_AUTO_HIDE_SECONDS]?.coerceIn(0, MAX_MUSIC_AUTO_HIDE_SECONDS)
                ?: if (legacyAutoHide == false) 0 else defaults.musicAutoHideSeconds
        return ButcherSettings(
            themeMode = legacyMode,
            themePreset = enumOrDefault(prefs[KEY_THEME_PRESET], defaultPresetForLegacy),
            dayThemePreset = enumOrDefault(prefs[KEY_DAY_THEME_PRESET], defaults.dayThemePreset),
            nightThemePreset = enumOrDefault(prefs[KEY_NIGHT_THEME_PRESET], defaults.nightThemePreset),
            hudLayout = enumOrDefault(prefs[KEY_HUD_LAYOUT], defaults.hudLayout),
            autoDayNightTheme = prefs[KEY_AUTO_DAY_NIGHT] ?: defaults.autoDayNightTheme,
            speedUnit = enumOrDefault(prefs[KEY_SPEED_UNIT], defaults.speedUnit),
            tempUnit = enumOrDefault(prefs[KEY_TEMP_UNIT], defaults.tempUnit),
            clockFormat = enumOrDefault(prefs[KEY_CLOCK_FORMAT], defaults.clockFormat),
            weatherProvider = enumOrDefault(prefs[KEY_WEATHER_PROVIDER], defaults.weatherProvider),
            showDateWithClock = prefs[KEY_SHOW_DATE] ?: defaults.showDateWithClock,
            showWeather = prefs[KEY_SHOW_WEATHER] ?: defaults.showWeather,
            showSpeedLimit = prefs[KEY_SHOW_SPEED_LIMIT] ?: defaults.showSpeedLimit,
            overspeedBufferUnits =
                (prefs[KEY_OVERSPEED_BUFFER] ?: defaults.overspeedBufferUnits)
                    .coerceIn(0, MAX_OVERSPEED_BUFFER_UNITS),
            show3dBuildings = prefs[KEY_SHOW_3D_BUILDINGS] ?: defaults.show3dBuildings,
            northUp = prefs[KEY_NORTH_UP] ?: defaults.northUp,
            mapZoom = safeFloat(prefs[KEY_MAP_ZOOM], defaults.mapZoom, 12f, 18.5f),
            mapTiltDeg = safeFloat(prefs[KEY_MAP_TILT], defaults.mapTiltDeg, 0f, 60f),
            musicCardStyle = enumOrDefault(prefs[KEY_MUSIC_CARD_STYLE], defaults.musicCardStyle),
            musicAutoHideWhenIdle = autoHideSec > 0,
            musicAutoHideSeconds = autoHideSec,
            showTripWhenIdle = prefs[KEY_SHOW_TRIP_WHEN_IDLE] ?: defaults.showTripWhenIdle,
            speedometerOnRight = prefs[KEY_SPEEDOMETER_ON_RIGHT] ?: defaults.speedometerOnRight,
            monochromeDockIcons = prefs[KEY_MONOCHROME_DOCK] ?: defaults.monochromeDockIcons,
            showDockPhone = prefs[KEY_DOCK_PHONE] ?: defaults.showDockPhone,
            showDockVoice = prefs[KEY_DOCK_VOICE] ?: defaults.showDockVoice,
            showDockVideo = prefs[KEY_DOCK_VIDEO] ?: defaults.showDockVideo,
            showDockVehicle = prefs[KEY_DOCK_VEHICLE] ?: defaults.showDockVehicle,
            drawerPinnedPackages = prefs[KEY_DRAWER_PINNED] ?: defaults.drawerPinnedPackages,
            hiddenPackages = prefs[KEY_HIDDEN_PACKAGES] ?: defaults.hiddenPackages,
            allowMeteredDownloads = prefs[KEY_ALLOW_METERED] ?: defaults.allowMeteredDownloads,
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: defaults.onboardingCompleted,
            cacheRadiusKm = (prefs[KEY_CACHE_RADIUS_KM] ?: defaults.cacheRadiusKm).coerceIn(10, 150),
            overallUiScale =
                safeFloat(prefs[KEY_SCALE_OVERALL], defaults.overallUiScale, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE),
            statusBarScale =
                safeFloat(prefs[KEY_SCALE_STATUS], defaults.statusBarScale, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE),
            speedometerScale =
                safeFloat(prefs[KEY_SCALE_SPEED], defaults.speedometerScale, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE),
            dockScale = safeFloat(prefs[KEY_SCALE_DOCK], defaults.dockScale, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE),
            musicScale = safeFloat(prefs[KEY_SCALE_MUSIC], defaults.musicScale, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE),
            mapControlsScale =
                safeFloat(prefs[KEY_SCALE_CONTROLS], defaults.mapControlsScale, MIN_WIDGET_SCALE, MAX_WIDGET_SCALE),
            glassStyle = enumOrDefault(prefs[KEY_GLASS_STYLE], defaults.glassStyle),
            customGlassColorArgb = prefs[KEY_GLASS_CUSTOM_COLOR] ?: defaults.customGlassColorArgb,
            glassOpacity = safeFloat(prefs[KEY_GLASS_OPACITY], defaults.glassOpacity, 0.22f, 0.95f),
            glassBlurDp = safeFloat(prefs[KEY_GLASS_BLUR_DP], defaults.glassBlurDp, 0f, 30f),
            glassBorderAlpha = safeFloat(prefs[KEY_GLASS_BORDER_ALPHA], defaults.glassBorderAlpha, 0f, 0.45f),
            cardCornerRadiusDp = safeFloat(prefs[KEY_CARD_CORNER_RADIUS_DP], defaults.cardCornerRadiusDp, 8f, 26f),
            mapVehicleColorHex = prefs[KEY_MAP_VEHICLE_COLOR].orEmpty(),
            mapRoadMajorColorHex = prefs[KEY_MAP_ROAD_MAJOR_COLOR].orEmpty(),
            mapRoadMinorColorHex = prefs[KEY_MAP_ROAD_MINOR_COLOR].orEmpty(),
            mapBackgroundColorHex = prefs[KEY_MAP_BACKGROUND_COLOR].orEmpty(),
            mapWaterColorHex = prefs[KEY_MAP_WATER_COLOR].orEmpty(),
            mapBuildingColorHex = prefs[KEY_MAP_BUILDING_COLOR].orEmpty(),
        )
    }

    private fun safeFloat(
        value: Float?,
        default: Float,
        min: Float,
        max: Float,
    ): Float {
        val v = value?.takeIf { it.isFinite() } ?: default
        return v.coerceIn(min, max)
    }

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
        private val KEY_THEME_PRESET = stringPreferencesKey("theme_preset")
        private val KEY_DAY_THEME_PRESET = stringPreferencesKey("day_theme_preset")
        private val KEY_NIGHT_THEME_PRESET = stringPreferencesKey("night_theme_preset")
        private val KEY_HUD_LAYOUT = stringPreferencesKey("hud_layout")
        private val KEY_AUTO_DAY_NIGHT = booleanPreferencesKey("auto_day_night_theme")
        private val KEY_SPEED_UNIT = stringPreferencesKey("speed_unit")
        private val KEY_TEMP_UNIT = stringPreferencesKey("temp_unit")
        private val KEY_CLOCK_FORMAT = stringPreferencesKey("clock_format")
        private val KEY_WEATHER_PROVIDER = stringPreferencesKey("weather_provider")
        private val KEY_SHOW_DATE = booleanPreferencesKey("show_date_with_clock")
        private val KEY_SHOW_WEATHER = booleanPreferencesKey("show_weather")
        private val KEY_SHOW_SPEED_LIMIT = booleanPreferencesKey("show_speed_limit")
        private val KEY_OVERSPEED_BUFFER = intPreferencesKey("overspeed_buffer_units")
        private val KEY_SHOW_3D_BUILDINGS = booleanPreferencesKey("show_3d_buildings")
        private val KEY_NORTH_UP = booleanPreferencesKey("north_up")
        private val KEY_MAP_ZOOM = floatPreferencesKey("map_zoom")
        private val KEY_MAP_TILT = floatPreferencesKey("map_tilt_deg")
        private val KEY_MUSIC_CARD_STYLE = stringPreferencesKey("music_card_style")
        private val KEY_MUSIC_AUTO_HIDE = booleanPreferencesKey("music_auto_hide_when_idle")
        private val KEY_MUSIC_AUTO_HIDE_SECONDS = intPreferencesKey("music_auto_hide_seconds")
        private val KEY_SHOW_TRIP_WHEN_IDLE = booleanPreferencesKey("show_trip_when_idle")
        private val KEY_SPEEDOMETER_ON_RIGHT = booleanPreferencesKey("speedometer_on_right")
        private val KEY_MONOCHROME_DOCK = booleanPreferencesKey("monochrome_dock_icons")
        private val KEY_DOCK_PHONE = booleanPreferencesKey("show_dock_phone")
        private val KEY_DOCK_VOICE = booleanPreferencesKey("show_dock_voice")
        private val KEY_DOCK_VIDEO = booleanPreferencesKey("show_dock_video")
        private val KEY_DOCK_VEHICLE = booleanPreferencesKey("show_dock_vehicle")
        private val KEY_DRAWER_PINNED = stringSetPreferencesKey("drawer_pinned_packages")
        private val KEY_HIDDEN_PACKAGES = stringSetPreferencesKey("hidden_packages")
        private val KEY_ALLOW_METERED = booleanPreferencesKey("allow_metered_downloads")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_CACHE_RADIUS_KM = intPreferencesKey("cache_radius_km")
        private val KEY_SCALE_OVERALL = floatPreferencesKey("scale_overall_ui")
        private val KEY_SCALE_STATUS = floatPreferencesKey("scale_status_bar")
        private val KEY_SCALE_SPEED = floatPreferencesKey("scale_speedometer")
        private val KEY_SCALE_DOCK = floatPreferencesKey("scale_dock")
        private val KEY_SCALE_MUSIC = floatPreferencesKey("scale_music")
        private val KEY_SCALE_CONTROLS = floatPreferencesKey("scale_map_controls")
        private val KEY_GLASS_STYLE = stringPreferencesKey("glass_style")
        private val KEY_GLASS_CUSTOM_COLOR = intPreferencesKey("glass_custom_color")
        private val KEY_GLASS_OPACITY = floatPreferencesKey("glass_opacity")
        private val KEY_GLASS_BLUR_DP = floatPreferencesKey("glass_blur_dp")
        private val KEY_GLASS_BORDER_ALPHA = floatPreferencesKey("glass_border_alpha")
        private val KEY_CARD_CORNER_RADIUS_DP = floatPreferencesKey("card_corner_radius_dp")
        private val KEY_MAP_VEHICLE_COLOR = stringPreferencesKey("map_vehicle_color_hex")
        private val KEY_MAP_ROAD_MAJOR_COLOR = stringPreferencesKey("map_road_major_color_hex")
        private val KEY_MAP_ROAD_MINOR_COLOR = stringPreferencesKey("map_road_minor_color_hex")
        private val KEY_MAP_BACKGROUND_COLOR = stringPreferencesKey("map_background_color_hex")
        private val KEY_MAP_WATER_COLOR = stringPreferencesKey("map_water_color_hex")
        private val KEY_MAP_BUILDING_COLOR = stringPreferencesKey("map_building_color_hex")
        private val KEY_LAST_LAT = doublePreferencesKey("last_known_lat")
        private val KEY_LAST_LON = doublePreferencesKey("last_known_lon")
        private val KEY_LAST_BEARING = floatPreferencesKey("last_known_bearing")

        private val holder = ProcessSingleton(::ButcherSettingsRepository)

        fun get(context: Context): ButcherSettingsRepository = holder.get(context)
    }
}
