package com.butcher.launcher.core.settings

import com.butcher.launcher.core.common.isFahrenheitLocale
import com.butcher.launcher.core.common.isMphLocale
import java.util.Locale

internal enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM,
}

internal enum class ThemePreset(
    val displayName: String,
    val subtitle: String,
    val isDark: Boolean,
) {
    OBSIDIAN_STEEL("Obsidian Steel", "Smoked charcoal glass & silver", true),
    ARCTIC_SILVER("Arctic Silver", "Monochrome light & slate sea", false),
    COCKPIT_AMBER("Cockpit Amber", "Low-glare warm night amber", true),
    MIDNIGHT_COBALT("Midnight Cobalt", "Deep navy glass & ice blue", true),
    EMERALD_CARBON("Emerald Carbon", "Matte carbon & sage emerald", true),
    DESERT_SAND("Desert Sand", "Warm alabaster & bronze day", false),
    CRIMSON_TRACK("Crimson Track", "Pitch black & track crimson", true),
}

internal enum class HudLayoutStyle(
    val displayName: String,
    val subtitle: String,
) {
    FLOATING_GLASS("Femto Glass", "Crisp 8dp frosted glass tiles"),
    INTEGRATED_CONSOLE("Integrated Console", "Full-width bottom bar, open map"),
    SPLIT_DECK("Split-Deck Sidebar", "Left telemetry column, pure map"),
    HORIZON_MINIMAL("Horizon Minimal", "Borderless floating typography"),
    VERTICAL_RAIL("Vertical Driver Rail", "Left driver-side vertical dock"),
}

internal enum class HudFontStyle(
    val displayName: String,
    val subtitle: String,
) {
    INTER("Inter", "Swiss luxury minimal"),
    SPACE_GROTESK("Space Grotesk", "Modern geometric tech"),
    PLUS_JAKARTA_SANS("Plus Jakarta Sans", "Sleek contemporary"),
    OSWALD("Oswald", "Condensed sport cluster"),
    ROBOTO_MONO("Roboto Mono", "Precision telemetry"),
    SYSTEM_DEFAULT("System (Roboto)", "Android system default"),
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
    val hudFont: HudFontStyle = HudFontStyle.INTER,
    val autoDayNightTheme: Boolean = false,
    val speedUnit: SpeedUnitPreference = SpeedUnitPreference.KMH,
    val tempUnit: TempUnitPreference = TempUnitPreference.CELSIUS,
    val clockFormat: ClockFormatPreference = ClockFormatPreference.AUTO,
    val weatherProvider: WeatherProvider = WeatherProvider.LIVE_METAR_OPEN_METEO,
    val showDateWithClock: Boolean = true,
    val showWeather: Boolean = true,
    val showSpeedLimit: Boolean = true,
    /** 0 = Off (default); 1..30 = highlight red when speed > limit + buffer. */
    val overspeedBufferUnits: Int = 0,
    val show3dBuildings: Boolean = true,
    val northUp: Boolean = false,
    val mapZoom: Float = 16.5f,
    val mapTiltDeg: Float = 52f,
    val musicAutoHideWhenIdle: Boolean = false,
    val musicAutoHideSeconds: Int = 0,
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
    val statusBarScale: Float = 1.0f,
    val speedometerScale: Float = 1.0f,
    val dockScale: Float = 1.0f,
    val musicScale: Float = 1.0f,
    val mapControlsScale: Float = 1.0f,
) {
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
