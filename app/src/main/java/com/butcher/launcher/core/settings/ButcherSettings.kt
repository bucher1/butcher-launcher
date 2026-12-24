package com.butcher.launcher.core.settings

import com.butcher.launcher.core.common.isFahrenheitLocale
import com.butcher.launcher.core.common.isMphLocale
import java.util.Locale

internal enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM,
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

internal data class ButcherSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val speedUnit: SpeedUnitPreference = SpeedUnitPreference.KMH,
    val tempUnit: TempUnitPreference = TempUnitPreference.CELSIUS,
    val clockFormat: ClockFormatPreference = ClockFormatPreference.AUTO,
    val showDateWithClock: Boolean = true,
    val showWeather: Boolean = true,
    val showSpeedLimit: Boolean = true,
    val show3dBuildings: Boolean = true,
    val northUp: Boolean = false,
    val mapZoom: Float = 15.5f,
    val mapTiltDeg: Float = 45f,
    val musicAutoHideWhenIdle: Boolean = true,
    val monochromeDockIcons: Boolean = false,
    val cacheRadiusKm: Int = 50,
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
