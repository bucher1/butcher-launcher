package com.butcher.launcher.core.location

import android.location.Location
import kotlin.math.abs

private const val MAX_LAT = 90.0
private const val MAX_LON = 180.0
private const val NULL_ISLAND_EPSILON = 1e-6

internal fun isRealCoordinate(
    lat: Double,
    lon: Double,
): Boolean {
    if (!lat.isFinite() || !lon.isFinite()) return false
    if (lat !in -MAX_LAT..MAX_LAT || lon !in -MAX_LON..MAX_LON) return false
    if (abs(lat) < NULL_ISLAND_EPSILON && abs(lon) < NULL_ISLAND_EPSILON) return false
    return true
}

internal fun isUsableFix(
    fix: Location,
    lastAcceptedElapsedNanos: Long?,
): Boolean {
    if (!isRealCoordinate(fix.latitude, fix.longitude)) return false
    if (lastAcceptedElapsedNanos != null &&
        fix.elapsedRealtimeNanos > 0L &&
        fix.elapsedRealtimeNanos < lastAcceptedElapsedNanos
    ) {
        return false
    }
    return true
}
