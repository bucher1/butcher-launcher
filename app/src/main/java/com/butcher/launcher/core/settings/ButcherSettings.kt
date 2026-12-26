package com.butcher.launcher.core.settings

import com.butcher.launcher.core.common.isFahrenheitLocale
import com.butcher.launcher.core.common.isMphLocale
import java.util.Locale

internal enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM,
}

internal enum class GlassStylePreset(
    val displayName: String,
    val subtitle: String,
) {
    BUTCHER_SMOKED("Butcher Smoked", "Clean matte smoked glass"),
    FEMTO_FROSTED("Femto Frosted", "Greyish translucent glass"),
    OBSIDIAN_DARK("Obsidian", "Deep smoked dark glass"),
    CUSTOM("Custom", "Color wheel & tuning"),
}

internal enum class MusicCardStyle(
    val displayName: String,
    val subtitle: String,
) {
    LEFT_VERTICAL_RAIL("Full-Bleed Tall", "Tall left album artwork card (default)"),
    HORIZONTAL_SPLIT("Horizontal Split", "Modern split glass with circular play button"),
    AMBIENT_ART("Ambient Art", "Blurred art glow with floating cover"),
    SLIM_TICKER("Slim Ticker", "Compact bottom strip with horizontal seek"),
}

internal enum class ThemePreset(
    val displayName: String,
    val subtitle: String,
    val isDark: Boolean,
) {
    OBSIDIAN_STEEL("Dark", "Neutral obsidian glass & charcoal map", true),
    ARCTIC_SILVER("Day", "Clean frosted light glass & daylight map", false),
}

internal enum class HudLayoutStyle(
    val displayName: String,
    val subtitle: String,
) {
    FLOATING_GLASS("Femto Glass", "Crisp translucent glass HUD over full-bleed map"),
}

internal enum class SpeedUnitPreference {
    AUTO,
    KMH,
    MPH,
}

internal enum class TempUnitPreference {
    AUTO,
    CELSIUS,
    FAHRENHEIT,
}

internal enum class ClockFormatPreference {
    AUTO,
    H12,
    H24,
}

internal enum class WeatherProvider {
    LIVE_METAR_OPEN_METEO,
    OPEN_METEO_ECMWF,
    MET_NORWAY,
}

internal data class SavedLocation(
    val latitude: Double,
    val longitude: Double,
    val bearingDeg: Float = 0f,
)

internal const val MIN_WIDGET_SCALE = 0.75f
internal const val MAX_WIDGET_SCALE = 1.50f
internal const val MAX_MUSIC_AUTO_HIDE_SECONDS = 120
internal const val MAX_OVERSPEED_BUFFER_UNITS = 30

internal data class ButcherSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val themePreset: ThemePreset = ThemePreset.OBSIDIAN_STEEL,
    val dayThemePreset: ThemePreset = ThemePreset.ARCTIC_SILVER,
    val nightThemePreset: ThemePreset = ThemePreset.OBSIDIAN_STEEL,
    val hudLayout: HudLayoutStyle = HudLayoutStyle.FLOATING_GLASS,
    val autoDayNightTheme: Boolean = false,
    val speedUnit: SpeedUnitPreference = SpeedUnitPreference.KMH,
    val tempUnit: TempUnitPreference = TempUnitPreference.CELSIUS,
    val clockFormat: ClockFormatPreference = ClockFormatPreference.AUTO,
    val weatherProvider: WeatherProvider = WeatherProvider.LIVE_METAR_OPEN_METEO,
    val showDateWithClock: Boolean = true,
    val showWeather: Boolean = true,
    val showSpeedLimit: Boolean = true,
    /** 0 = Off (default); 5..30 = percentage over speed limit (e.g. 20 = +20%) before red highlight. */
    val overspeedBufferUnits: Int = 0,
    val show3dBuildings: Boolean = true,
    val northUp: Boolean = false,
    val mapZoom: Float = 17.0f,
    val mapTiltDeg: Float = 55f,
    val musicCardStyle: MusicCardStyle = MusicCardStyle.LEFT_VERTICAL_RAIL,
    val musicAutoHideWhenIdle: Boolean = true,
    val musicAutoHideSeconds: Int = 5,
    val showTripWhenIdle: Boolean = false,
    val speedometerOnRight: Boolean = false,
    val monochromeDockIcons: Boolean = true,
    val showDockPhone: Boolean = false,
    val showDockVoice: Boolean = false,
    val showDockVideo: Boolean = false,
    val showDockVehicle: Boolean = false,
    val drawerPinnedPackages: Set<String> = emptySet(),
    val hiddenPackages: Set<String> = emptySet(),
    val allowMeteredDownloads: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val cacheRadiusKm: Int = 50,
    val overallUiScale: Float = 1.0f,
    val statusBarScale: Float = 1.0f,
    val speedometerScale: Float = 1.0f,
    val dockScale: Float = 1.0f,
    val musicScale: Float = 1.0f,
    val mapControlsScale: Float = 1.0f,
    val glassStyle: GlassStylePreset = GlassStylePreset.BUTCHER_SMOKED,
    val customGlassColorArgb: Int = 0xFF181A1E.toInt(),
    val glassOpacity: Float = 0.74f,
    val glassBlurDp: Float = 18f,
    val glassBorderAlpha: Float = 0.0f,
    val cardCornerRadiusDp: Float = 12f,
    /** Optional #RRGGBB hex overrides for live map customization (empty string = theme preset default). */
    val mapVehicleColorHex: String = "",
    val mapRoadMajorColorHex: String = "",
    val mapRoadMinorColorHex: String = "",
    val mapBackgroundColorHex: String = "",
    val mapWaterColorHex: String = "",
    val mapBuildingColorHex: String = "",
) {
    fun effectiveScale(elementScale: Float): Float = (overallUiScale * elementScale).coerceIn(0.65f, 1.85f)

    fun resolveUseMph(locale: Locale = Locale.getDefault()): Boolean =
        when (speedUnit) {
            SpeedUnitPreference.AUTO -> isMphLocale(locale)
            SpeedUnitPreference.KMH -> false
            SpeedUnitPreference.MPH -> true
        }

    fun resolveUseFahrenheit(locale: Locale = Locale.getDefault()): Boolean =
        when (tempUnit) {
            TempUnitPreference.AUTO -> isFahrenheitLocale(locale)
            TempUnitPreference.CELSIUS -> false
            TempUnitPreference.FAHRENHEIT -> true
        }
}
