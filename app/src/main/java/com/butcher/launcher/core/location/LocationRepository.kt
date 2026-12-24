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
private const val GPS_PREFERENCE_WINDOW_NANOS = 10_000_000_000L
private const val MAX_NETWORK_ACCURACY_METERS = 250f
private const val MIN_UPDATE_INTERVAL_MS = 500L

private val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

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
                if (fix.provider == LocationManager.GPS_PROVIDER) {
                    lastGpsFixElapsedNanos = nowNanos
                }
                if (fix.elapsedRealtimeNanos in 1L..nowNanos + 60_000_000_000L) {
                    lastAcceptedElapsedNanos = fix.elapsedRealtimeNanos
                }
                if (fix.provider != CACHED_PROVIDER) {
                    maybePersistFix(fix, nowNanos)
                }
                true
            }.map { fix ->
                // Never use coarse network fixes for speedometer speed readings.
                if (fix != null && fix.provider == LocationManager.NETWORK_PROVIDER && fix.hasSpeed()) {
                    Location(fix).apply { removeSpeed() }
                } else {
                    fix
                }
            }

    private fun rawLocationFlow(): Flow<Location?> =
        callbackFlow {
            val manager = locationManager
            if (manager == null ||
                (
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
                        PackageManager.PERMISSION_GRANTED &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) !=
                        PackageManager.PERMISSION_GRANTED
                )
            ) {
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
                        if (current == null ||
                            (isGps && !currentIsGps) ||
                            (isGps == currentIsGps && cached.elapsedRealtimeNanos > current.elapsedRealtimeNanos)
                        ) {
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
