package com.butcher.launcher.core.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.butcher.launcher.core.common.ProcessSingleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

private const val TAG = "LocationRepository"
private const val LAST_FIX_PREFS = "butcher_last_known_location"
private const val KEY_LAT = "lat"
private const val KEY_LON = "lon"
private const val KEY_BEARING = "bearing"
private const val KEY_HAS_BEARING = "has_bearing"
private const val KEY_TIME = "time"
private const val CACHED_PROVIDER = "cached"
private const val PERSIST_THROTTLE_NANOS = 15_000_000_000L
private const val GPS_PREFERENCE_WINDOW_NANOS = 30_000_000_000L
private const val MAX_NETWORK_ACCURACY_METERS = 35f
private const val MAX_GPS_ACCURACY_METERS = 45f
private const val WARMUP_GPS_ACCURACY_METERS = 120f
private const val DEGRADED_ACCURACY_METERS = 18f
private const val GARAGE_DRIFT_SPEED_MPS = 2.4f
private const val MIN_STATIONARY_UNLOCK_METERS = 8f
private const val ACCURACY_DEADBAND_RATIO = 0.65f
private const val MAX_PLAUSIBLE_SPEED_MPS = 90f
private const val TELEPORT_CHECK_WINDOW_NANOS = 15_000_000_000L
private const val MIN_BEARING_SPEED_MPS = 1.5f
private const val MIN_UPDATE_INTERVAL_MS = 500L
private const val MIN_LIVE_FIX_GAP_NANOS = 200_000_000L

private val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

internal fun isDegradedStationaryDrift(
    accuracyMeters: Float?,
    speedMps: Float?,
    distanceFromAnchorMeters: Float?,
): Boolean {
    if (accuracyMeters == null || !accuracyMeters.isFinite() || accuracyMeters <= DEGRADED_ACCURACY_METERS) {
        return false
    }
    val speed = speedMps?.takeIf { it.isFinite() && it >= 0f } ?: 0f
    if (speed >= GARAGE_DRIFT_SPEED_MPS) {
        return false
    }
    if (distanceFromAnchorMeters == null || !distanceFromAnchorMeters.isFinite()) {
        return true
    }
    val deadbandMeters = maxOf(MIN_STATIONARY_UNLOCK_METERS, accuracyMeters * ACCURACY_DEADBAND_RATIO)
    return distanceFromAnchorMeters < deadbandMeters
}

internal class LocationRepository private constructor(
    private val context: Context,
) {
    private val locationManager: LocationManager? = context.applicationContext.getSystemService()
    private val lastFixPrefs by lazy {
        context.applicationContext.getSharedPreferences(LAST_FIX_PREFS, Context.MODE_PRIVATE)
    }
    private val permissionRefreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Volatile
    private var lastPersistedElapsedNanos: Long = Long.MIN_VALUE

    @Volatile
    private var lastAcceptedElapsedNanos: Long? = null

    @Volatile
    private var lastGpsFixElapsedNanos: Long = Long.MIN_VALUE

    @Volatile
    private var lastAcceptedLocation: Location? = null

    @Volatile
    private var lastValidBearingDeg: Float? = null

    fun notifyPermissionChanged() {
        permissionRefreshes.tryEmit(Unit)
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @OptIn(ExperimentalCoroutinesApi::class)
    fun locationFlow(): Flow<Location?> =
        permissionRefreshes
            .onStart { emit(Unit) }
            .flatMapLatest { rawLocationFlow() }
            .filter { fix ->
                if (fix == null) return@filter true
                if (!isUsableFix(fix, lastAcceptedElapsedNanos)) return@filter false
                val nowNanos = SystemClock.elapsedRealtimeNanos()
                if (fix.provider == LocationManager.NETWORK_PROVIDER) {
                    val gpsRecentlyActive =
                        lastGpsFixElapsedNanos != Long.MIN_VALUE &&
                            nowNanos - lastGpsFixElapsedNanos in 0..GPS_PREFERENCE_WINDOW_NANOS
                    if (gpsRecentlyActive) return@filter false
                    if (fix.hasAccuracy() && fix.accuracy > MAX_NETWORK_ACCURACY_METERS &&
                        lastAcceptedElapsedNanos != null
                    ) {
                        return@filter false
                    }
                }
                val prevFix = lastAcceptedLocation
                if (fix.provider == LocationManager.GPS_PROVIDER) {
                    val hasRecentLiveGps =
                        prevFix != null &&
                            prevFix.provider != CACHED_PROVIDER &&
                            lastGpsFixElapsedNanos != Long.MIN_VALUE &&
                            nowNanos - lastGpsFixElapsedNanos in 0..GPS_PREFERENCE_WINDOW_NANOS
                    val maxAcc = if (hasRecentLiveGps) MAX_GPS_ACCURACY_METERS else WARMUP_GPS_ACCURACY_METERS
                    if (fix.hasAccuracy() && fix.accuracy > maxAcc) {
                        return@filter false
                    }
                    lastGpsFixElapsedNanos = nowNanos
                }
                if (prevFix != null && fix.provider != CACHED_PROVIDER && prevFix.provider != CACHED_PROVIDER) {
                    val dtNanos = fix.elapsedRealtimeNanos - prevFix.elapsedRealtimeNanos
                    if (dtNanos in 0L until MIN_LIVE_FIX_GAP_NANOS) {
                        return@filter false
                    }
                    if (dtNanos in 1L..TELEPORT_CHECK_WINDOW_NANOS) {
                        val dtSec = dtNanos / 1_000_000_000f
                        val distM = prevFix.distanceTo(fix)
                        if (distM / dtSec > MAX_PLAUSIBLE_SPEED_MPS &&
                            (!fix.hasAccuracy() || fix.accuracy > 15f)
                        ) {
                            return@filter false
                        }
                    }
                }
                if (fix.elapsedRealtimeNanos in 1L..nowNanos + 60_000_000_000L) {
                    lastAcceptedElapsedNanos = fix.elapsedRealtimeNanos
                }
                true
            }.map { fix ->
                if (fix == null) return@map null
                val nowNanos = SystemClock.elapsedRealtimeNanos()
                val prevFix = lastAcceptedLocation
                val isGps = fix.provider == LocationManager.GPS_PROVIDER
                val driftDist =
                    if (prevFix != null && prevFix.provider != CACHED_PROVIDER) {
                        prevFix.distanceTo(fix)
                    } else {
                        null
                    }
                val garageDrift =
                    isGps &&
                        isDegradedStationaryDrift(
                            accuracyMeters = if (fix.hasAccuracy()) fix.accuracy else null,
                            speedMps = if (fix.hasSpeed()) fix.speed else null,
                            distanceFromAnchorMeters = driftDist,
                        )
                val stableBearing = lastValidBearingDeg
                if (garageDrift) {
                    val anchor = prevFix ?: fix
                    if (prevFix == null) {
                        lastAcceptedLocation = fix
                        maybePersistFix(fix, nowNanos)
                    }
                    return@map Location(anchor).apply {
                        time = fix.time
                        elapsedRealtimeNanos = fix.elapsedRealtimeNanos
                        speed = 0f
                        if (stableBearing != null) bearing = stableBearing
                    }
                }

                lastAcceptedLocation = fix
                if (fix.provider != CACHED_PROVIDER) {
                    maybePersistFix(fix, nowNanos)
                }

                val movingFastEnough = !fix.hasSpeed() || fix.speed >= MIN_BEARING_SPEED_MPS
                val isGpsOrCached = fix.provider != LocationManager.NETWORK_PROVIDER
                if (isGpsOrCached && fix.hasBearing() && movingFastEnough) {
                    lastValidBearingDeg = fix.bearing
                }
                val needsStripSpeed = fix.provider == LocationManager.NETWORK_PROVIDER && fix.hasSpeed()
                val needsCarryBearing = stableBearing != null && (!fix.hasBearing() || !movingFastEnough)
                if (needsStripSpeed || needsCarryBearing) {
                    Location(fix).apply {
                        if (needsStripSpeed) removeSpeed()
                        if (needsCarryBearing) bearing = stableBearing
                    }
                } else {
                    fix
                }
            }

    private fun rawLocationFlow(): Flow<Location?> =
        callbackFlow {
            val manager = locationManager
            val hasPerm =
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
            if (manager == null || !hasPerm) {
                val persisted = readPersistedFix()
                trySend(persisted)
                awaitClose {}
                return@callbackFlow
            }

            val listener = LocationListenerCompat { location -> trySend(location) }
            val request =
                LocationRequestCompat
                    .Builder(MIN_UPDATE_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(MIN_UPDATE_INTERVAL_MS)
                    .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                    .build()

            var bestSeed: Location? = null
            for (provider in PROVIDERS) {
                try {
                    val cached = manager.getLastKnownLocation(provider)
                    if (cached != null && isRealCoordinate(cached.latitude, cached.longitude)) {
                        val current = bestSeed
                        val isGps = cached.provider == LocationManager.GPS_PROVIDER
                        val currentIsGps = current?.provider == LocationManager.GPS_PROVIDER
                        val shouldReplace =
                            current == null ||
                                (isGps && !currentIsGps) ||
                                (
                                    isGps == currentIsGps &&
                                        cached.elapsedRealtimeNanos > current.elapsedRealtimeNanos
                                )
                        if (shouldReplace) {
                            bestSeed = cached
                        }
                    }
                } catch (err: Exception) {
                    Log.w(TAG, "getLastKnownLocation($provider) failed: ${err.message}")
                }
                try {
                    LocationManagerCompat.requestLocationUpdates(
                        manager,
                        provider,
                        request,
                        listener,
                        Looper.getMainLooper(),
                    )
                } catch (err: Exception) {
                    Log.w(TAG, "requestLocationUpdates($provider) failed: ${err.message}")
                }
            }

            if (bestSeed != null) {
                // Strip speed from seeded last-known fix so parked startup never shows a past drive's speed.
                val sanitizedSeed =
                    Location(CACHED_PROVIDER).apply {
                        latitude = bestSeed.latitude
                        longitude = bestSeed.longitude
                        time = bestSeed.time
                        elapsedRealtimeNanos = 0L
                        if (bestSeed.hasBearing()) bearing = bestSeed.bearing
                    }
                trySend(sanitizedSeed)
            } else {
                trySend(readPersistedFix())
            }

            awaitClose {
                try {
                    manager.removeUpdates(listener)
                } catch (_: Exception) {
                    // Already removed.
                }
            }
        }.flowOn(Dispatchers.Main.immediate)

    private fun readPersistedFix(): Location? =
        try {
            if (!lastFixPrefs.contains(KEY_LAT) || !lastFixPrefs.contains(KEY_LON)) {
                null
            } else {
                val lat = Double.fromBits(lastFixPrefs.getLong(KEY_LAT, 0L))
                val lon = Double.fromBits(lastFixPrefs.getLong(KEY_LON, 0L))
                if (!isRealCoordinate(lat, lon)) {
                    null
                } else {
                    Location(CACHED_PROVIDER).apply {
                        latitude = lat
                        longitude = lon
                        time = lastFixPrefs.getLong(KEY_TIME, 0L)
                        elapsedRealtimeNanos = 0L
                        if (lastFixPrefs.getBoolean(KEY_HAS_BEARING, false)) {
                            bearing = lastFixPrefs.getFloat(KEY_BEARING, 0f)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            null
        }

    private fun maybePersistFix(
        fix: Location,
        nowNanos: Long,
    ) {
        val last = lastPersistedElapsedNanos
        if (last != Long.MIN_VALUE && nowNanos - last in 0 until PERSIST_THROTTLE_NANOS) return
        lastPersistedElapsedNanos = nowNanos
        lastFixPrefs.edit {
            putLong(KEY_LAT, fix.latitude.toRawBits())
            putLong(KEY_LON, fix.longitude.toRawBits())
            putLong(KEY_TIME, fix.time)
            putBoolean(KEY_HAS_BEARING, fix.hasBearing())
            if (fix.hasBearing()) putFloat(KEY_BEARING, fix.bearing)
        }
    }

    companion object {
        private val holder = ProcessSingleton(::LocationRepository)

        fun get(context: Context): LocationRepository = holder.get(context)
    }
}
