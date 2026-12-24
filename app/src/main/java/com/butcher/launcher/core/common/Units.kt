package com.butcher.launcher.core.common

import java.util.Locale
import kotlin.math.roundToInt

private const val MPS_TO_KMH = 3.6
private const val MPS_TO_MPH = 2.23693629
private const val KMH_TO_MPH = 0.62137119

internal val IMPERIAL_COUNTRIES: Set<String> = setOf("US", "LR", "MM")
internal val MPH_COUNTRIES: Set<String> = setOf("US", "GB", "LR", "MM")

internal fun isMphLocale(locale: Locale = Locale.getDefault()): Boolean =
    locale.country.uppercase(Locale.US) in MPH_COUNTRIES

internal fun isFahrenheitLocale(locale: Locale = Locale.getDefault()): Boolean =
    locale.country.uppercase(Locale.US) in IMPERIAL_COUNTRIES

internal fun mpsToDisplaySpeed(
    speedMps: Float,
    useMph: Boolean,
): Int {
    if (!speedMps.isFinite() || speedMps <= 0f) return 0
    val factor = if (useMph) MPS_TO_MPH else MPS_TO_KMH
    return (speedMps * factor).roundToInt().coerceAtLeast(0)
}

internal fun kmhToDisplayLimit(
    speedLimitKmh: Int,
    useMph: Boolean,
): Int {
    if (!useMph) return speedLimitKmh
    return ((speedLimitKmh * KMH_TO_MPH) / 5.0).roundToInt() * 5
}

internal fun celsiusToDisplayTemp(
    tempC: Double,
    useFahrenheit: Boolean,
): Int {
    if (!tempC.isFinite()) return 0
    return if (useFahrenheit) {
        (tempC * 9.0 / 5.0 + 32.0).roundToInt()
    } else {
        tempC.roundToInt()
    }
}
