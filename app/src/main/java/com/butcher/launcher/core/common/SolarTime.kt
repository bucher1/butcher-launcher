package com.butcher.launcher.core.common

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

private const val DEFAULT_BAHRAIN_LAT = 26.2285
private const val DEFAULT_BAHRAIN_LON = 50.5860
private const val CIVIL_TWILIGHT_DEG = -0.833

/**
 * Offline solar elevation check (NOAA simplified formula).
 * Returns true when the sun is below the horizon at ([lat], [lon]) for [nowEpochMs].
 */
internal fun isNightAtLocation(
    lat: Double?,
    lon: Double?,
    nowEpochMs: Long = System.currentTimeMillis(),
): Boolean {
    val latitude = lat?.takeIf { it.isFinite() } ?: DEFAULT_BAHRAIN_LAT
    val longitude = lon?.takeIf { it.isFinite() } ?: DEFAULT_BAHRAIN_LON

    val cal =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowEpochMs
        }
    val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    val utcHours =
        cal.get(Calendar.HOUR_OF_DAY) +
            cal.get(Calendar.MINUTE) / 60.0 +
            cal.get(Calendar.SECOND) / 3600.0

    val gamma = 2.0 * Math.PI / 365.0 * (dayOfYear - 1 + (utcHours - 12.0) / 24.0)
    val eqTimeMin =
        229.18 *
            (
                0.000075 +
                    0.001868 * cos(gamma) -
                    0.032077 * sin(gamma) -
                    0.014615 * cos(2.0 * gamma) -
                    0.040849 * sin(2.0 * gamma)
            )
    val declRad =
        0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

    val trueSolarTimeMin = ((utcHours * 60.0 + eqTimeMin + 4.0 * longitude) % 1440.0 + 1440.0) % 1440.0
    val hourAngleDeg = trueSolarTimeMin / 4.0 - 180.0
    val hourAngleRad = Math.toRadians(hourAngleDeg)
    val latRad = Math.toRadians(latitude)

    val sinAlt = (sin(latRad) * sin(declRad) + cos(latRad) * cos(declRad) * cos(hourAngleRad)).coerceIn(-1.0, 1.0)
    val altitudeDeg = Math.toDegrees(asin(sinAlt))
    return altitudeDeg < CIVIL_TWILIGHT_DEG
}
