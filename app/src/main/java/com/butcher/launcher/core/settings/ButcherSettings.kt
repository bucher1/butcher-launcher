package com.butcher.launcher.core.settings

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
    FEMTO_FROSTED("Frosted Slate", "Greyish translucent smoked glass"),
    OBSIDIAN_DARK("Obsidian", "Deep smoked dark glass"),
    CUSTOM("Custom", "Color wheel & tuning"),
}

internal enum class MapStylePreset(
    val displayName: String,
    val subtitle: String,
) {
    FEMTO_OPENMAP("Butcher Default", "Dark slate map with cobalt water & crisp silver roads"),
    BUTCHER_DEFAULT("Charcoal Matte", "Deep matte charcoal map with muted roads"),
    OLED_STEALTH("OLED Stealth", "Pure pitch-black & razor-silver monochrome with zero color"),
}

internal enum class HudBarStyle(
    val displayName: String,
    val subtitle: String,
) {
    UNIFIED_BAR("Compact Stacked", "Slim music bar with inline controls and scrubber"),
}

internal enum class SpeedometerStyle(
    val displayName: String,
    val subtitle: String,
) {
    CLASSIC_STACKED("Classic Stacked", "Large speed over KM/H with speed-limit sign beside it"),
}

internal enum class VehicleIconStyle(
    val displayName: String,
    val subtitle: String,
    val jsKey: String,
) {
    OEM_TRIANGLE("OEM Triangle", "Sculpted 3D pearl-white navigation arrow", "oem-triangle"),
    STEALTH_CAR("Stealth Car", "Top-down metallic car with white DRLs & red taillights", "stealth-car"),
    TITANIUM_DELTA("Titanium Delta", "Machined two-tone brushed titanium chevron", "titanium-delta"),
}

internal enum class StatusBarStyle(
    val displayName: String,
    val subtitle: String,
) {
    FLOATING_STACK("Floating Stack", "Borderless stacked time, date & weather"),
    COMPACT_PILL("Compact Pill", "Single-row smoked glass time, date & weather pill"),
}

internal enum class StatusFontStyle(
    val displayName: String,
    val subtitle: String,
) {
    BUTCHER_DEFAULT("Bold", "Bold high-contrast Butcher typography"),
    FEMTO_CLEAN("Clean", "Light, airy modern cockpit typography"),
}

internal enum class ThemePreset(
    val displayName: String,
    val subtitle: String,
    val isDark: Boolean,
) {
    OBSIDIAN_STEEL("Dark", "Neutral obsidian glass & charcoal map", true),
}

internal enum class HudLayoutStyle(
    val displayName: String,
    val subtitle: String,
) {
    FLOATING_GLASS("Butcher Glass", "Crisp translucent glass HUD over full-bleed map"),
}

internal enum class SpeedUnitPreference {
    KMH,
    MPH,
}

internal enum class TempUnitPreference {
    CELSIUS,
    FAHRENHEIT,
}

internal enum class ClockFormatPreference {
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
    val hudLayout: HudLayoutStyle = HudLayoutStyle.FLOATING_GLASS,
    val speedUnit: SpeedUnitPreference = SpeedUnitPreference.KMH,
    val tempUnit: TempUnitPreference = TempUnitPreference.CELSIUS,
    val clockFormat: ClockFormatPreference = ClockFormatPreference.H12,
    val weatherProvider: WeatherProvider = WeatherProvider.LIVE_METAR_OPEN_METEO,
    val showDateWithClock: Boolean = true,
    val showWeather: Boolean = true,
    val showSpeedLimit: Boolean = true,
    /** 0 = Off (default); 5..30 = percentage over speed limit (e.g. 20 = +20%) before red highlight. */
    val overspeedBufferUnits: Int = 0,
    val show3dBuildings: Boolean = true,
    val northUp: Boolean = false,
    val autoZoomBySpeed: Boolean = true,
    val mapZoom: Float = 17.0f,
    val mapTiltDeg: Float = 55f,
    val musicAutoHideWhenIdle: Boolean = true,
    val musicAutoHideSeconds: Int = 5,
    val showTripWhenIdle: Boolean = false,
    val showDockPhone: Boolean = false,
    val showDockVoice: Boolean = false,
    val showDockVideo: Boolean = false,
    val showDockVehicle: Boolean = false,
    /** Optional package overrides to redirect fixed monochrome dock icons to a chosen app ("" = auto). */
    val dockMusicPackage: String = "",
    val dockNavPackage: String = "",
    val dockBrowserPackage: String = "",
    val dockPhonePackage: String = "",
    val dockVoicePackage: String = "",
    val dockVideoPackage: String = "",
    val dockVehiclePackage: String = "",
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
    val mapStylePreset: MapStylePreset = MapStylePreset.FEMTO_OPENMAP,
    val hudBarStyle: HudBarStyle = HudBarStyle.UNIFIED_BAR,
    val speedometerStyle: SpeedometerStyle = SpeedometerStyle.CLASSIC_STACKED,
    val vehicleIconStyle: VehicleIconStyle = VehicleIconStyle.STEALTH_CAR,
    val statusBarStyle: StatusBarStyle = StatusBarStyle.FLOATING_STACK,
    val statusFontStyle: StatusFontStyle = StatusFontStyle.BUTCHER_DEFAULT,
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
            SpeedUnitPreference.KMH -> false
            SpeedUnitPreference.MPH -> true
        }

    fun resolveUseFahrenheit(locale: Locale = Locale.getDefault()): Boolean =
        when (tempUnit) {
            TempUnitPreference.CELSIUS -> false
            TempUnitPreference.FAHRENHEIT -> true
        }
}
