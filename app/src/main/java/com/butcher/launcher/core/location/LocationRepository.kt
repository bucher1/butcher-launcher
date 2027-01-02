package com.butcher.launcher.core.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.OnNmeaMessageListener
import android.os.CancellationSignal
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
import com.butcher.launcher.core.common.TrustedClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "LocationRepository"
private const val LAST_FIX_PREFS = "butcher_last_known_location"
private const val KEY_LAT = "lat"
private const val KEY_LON = "lon"
private const val KEY_BEARING = "bearing"
private const val KEY_HAS_BEARING = "has_bearing"
private const val KEY_TIME = "time"
private const val CACHED_PROVIDER = "cached"
private const val PERSIST_THROTTLE_NANOS = 15_000_000_000L
private const val GPS_PREFERENCE_WINDOW_NANOS = 12_000_000_000L
private const val FUSED_FALLBACK_WINDOW_NANOS = 3_000_000_000L
private const val PASSIVE_FALLBACK_WINDOW_NANOS = 3_000_000_000L
private const val FRESH_SEED_MAX_AGE_NANOS = 8_000_000_000L
private const val FRESH_SEED_SPEED_MAX_AGE_NANOS = 4_000_000_000L
private const val MAX_NETWORK_ACCURACY_METERS = 120f
private const val MAX_GPS_ACCURACY_METERS = 85f
private const val MAX_LIVE_FUSED_ACCURACY_METERS = 50f
private const val MAX_LIVE_FUSED_BEARING_ACCURACY_METERS = 25f
private const val WARMUP_GPS_ACCURACY_METERS = 250f
private const val AGPS_PREFETCH_COOLDOWN_MS = 3L * 60L * 60L * 1_000L
private const val MAX_LIVE_FIX_AGE_NANOS = 15_000_000_000L
private const val TELEPORT_CONFIRM_RADIUS_METERS = 250f
private const val DEGRADED_ACCURACY_METERS = 18f
private const val GARAGE_DRIFT_SPEED_MPS = 2.4f
private const val MOVE_CONFIRM_SPEED_MPS = 1.2f
private const val HIGH_CONFIDENCE_ESCAPE_SPEED_MPS = 3.8f
private const val REQUIRED_CONSECUTIVE_MOVE_FIXES = 2
private const val MIN_STATIONARY_UNLOCK_METERS = 8f
private const val ACCURACY_DEADBAND_RATIO = 0.65f
private const val MAX_PLAUSIBLE_SPEED_MPS = 90f
private const val HARD_TELEPORT_JUMP_METERS = 250f
private const val HARD_TELEPORT_CONFIRM_FIXES = 3
private const val SPOOF_RELOCK_MIN_SPEED_MPS = 2.0f
private const val TELEPORT_CHECK_WINDOW_NANOS = 15_000_000_000L
private const val HARD_TELEPORT_CHECK_WINDOW_NANOS = 300_000_000_000L
private const val MIN_BEARING_SPEED_MPS = 1.5f
private const val MIN_BEARING_MOVE_METERS = 6f
private const val MIN_UPDATE_INTERVAL_MS = 250L
private const val NETWORK_UPDATE_INTERVAL_MS = 5_000L
private const val NETWORK_MIN_DISTANCE_METERS = 10f
private const val GPS_REKICK_INTERVAL_MS = 15_000L
private const val GPS_REKICK_STALE_NANOS = 15_000_000_000L
private const val MIN_LIVE_FIX_GAP_NANOS = 120_000_000L

private val PROVIDERS =
    listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.FUSED_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
    )

private val IMMEDIATE_FIX_PROVIDERS =
    listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.FUSED_PROVIDER,
    )

internal fun isLiveFusedGnssSpec(
    accuracyMeters: Float?,
    hasSpeed: Boolean,
    hasBearing: Boolean,
): Boolean {
    if (accuracyMeters == null || !accuracyMeters.isFinite() || accuracyMeters < 0f) return false
    return (hasSpeed && accuracyMeters <= MAX_LIVE_FUSED_ACCURACY_METERS) ||
        (hasBearing && accuracyMeters <= MAX_LIVE_FUSED_BEARING_ACCURACY_METERS)
}

internal fun isTeleportJump(
    distanceMeters: Float,
    dtSeconds: Float,
    accuracyMeters: Float?,
): Boolean {
    if (!distanceMeters.isFinite() || !dtSeconds.isFinite() || dtSeconds <= 0f) return false
    if (distanceMeters / dtSeconds <= MAX_PLAUSIBLE_SPEED_MPS) return false
    if (distanceMeters >= HARD_TELEPORT_JUMP_METERS) return true
    return accuracyMeters == null || !accuracyMeters.isFinite() || accuracyMeters > 35f
}

internal fun isTeleportJumpInWindow(
    distanceMeters: Float,
    dtNanos: Long,
    accuracyMeters: Float?,
): Boolean {
    if (dtNanos !in 1L..HARD_TELEPORT_CHECK_WINDOW_NANOS) return false
    val isHardJump = distanceMeters.isFinite() && distanceMeters >= HARD_TELEPORT_JUMP_METERS
    if (!isHardJump && dtNanos > TELEPORT_CHECK_WINDOW_NANOS) return false
    return isTeleportJump(
        distanceMeters = distanceMeters,
        dtSeconds = dtNanos / 1_000_000_000f,
        accuracyMeters = accuracyMeters,
    )
}

internal fun canConfirmTeleportRelock(
    isHardJump: Boolean,
    distanceFromPendingMeters: Float?,
    hasSpeed: Boolean,
    speedMps: Float?,
    consecutiveMatchingFixes: Int = HARD_TELEPORT_CONFIRM_FIXES,
): Boolean {
    if (distanceFromPendingMeters == null ||
        !distanceFromPendingMeters.isFinite() ||
        distanceFromPendingMeters > TELEPORT_CONFIRM_RADIUS_METERS
    ) {
        return false
    }
    if (!isHardJump) return true
    return consecutiveMatchingFixes >= HARD_TELEPORT_CONFIRM_FIXES &&
        hasSpeed &&
        speedMps != null &&
        speedMps.isFinite() &&
        speedMps >= SPOOF_RELOCK_MIN_SPEED_MPS
}

internal fun isLiveGnssFix(fix: Location): Boolean =
    when (fix.provider) {
        LocationManager.GPS_PROVIDER -> {
            true
        }

        LocationManager.FUSED_PROVIDER -> {
            isLiveFusedGnssSpec(
                accuracyMeters = if (fix.hasAccuracy()) fix.accuracy else null,
                hasSpeed = fix.hasSpeed(),
                hasBearing = fix.hasBearing(),
            )
        }

        else -> {
            false
        }
    }

private fun providerPriority(provider: String?): Int =
    when (provider) {
        LocationManager.GPS_PROVIDER -> 3
        LocationManager.FUSED_PROVIDER -> 2
        LocationManager.PASSIVE_PROVIDER -> 1
        else -> 0
    }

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

/**
 * Stateful 2-fix garage drift lock:
 * - Clean fixes (accuracy <= 18 m) unlock immediately.
 * - While degraded (accuracy > 18 m), keeps speed pinned at 0 km/h on a single noisy fix (blocks
 *   both 6 km/h and 10 km/h multipath bounces while parked in a garage).
 * - Unlocks on 2 consecutive live fixes with speed >= 1.2 m/s OR distance outside
 *   max(8 m, accuracy * 0.65), or on a single high-confidence escape (speed >= 3.8 m/s outside
 *   the accuracy deadband).
 */
internal class GarageDriftTracker {
    private var consecutiveMoveFixes: Int = 0

    @Synchronized
    fun shouldPinStationary(
        accuracyMeters: Float?,
        speedMps: Float?,
        distanceFromAnchorMeters: Float?,
    ): Boolean {
        if (accuracyMeters == null || !accuracyMeters.isFinite() || accuracyMeters <= DEGRADED_ACCURACY_METERS) {
            consecutiveMoveFixes = 0
            return false
        }
        val speed = speedMps?.takeIf { it.isFinite() && it >= 0f } ?: 0f
        val deadbandMeters = maxOf(MIN_STATIONARY_UNLOCK_METERS, accuracyMeters * ACCURACY_DEADBAND_RATIO)
        val movedOutsideDeadband =
            distanceFromAnchorMeters != null &&
                distanceFromAnchorMeters.isFinite() &&
                distanceFromAnchorMeters >= deadbandMeters
        if (speed >= HIGH_CONFIDENCE_ESCAPE_SPEED_MPS && movedOutsideDeadband) {
            consecutiveMoveFixes = REQUIRED_CONSECUTIVE_MOVE_FIXES
            return false
        }
        val showsMovement = speed >= MOVE_CONFIRM_SPEED_MPS || movedOutsideDeadband
        if (showsMovement) {
            consecutiveMoveFixes++
            return consecutiveMoveFixes < REQUIRED_CONSECUTIVE_MOVE_FIXES
        }
        consecutiveMoveFixes = 0
        return true
    }

    @Synchronized
    fun reset() {
        consecutiveMoveFixes = 0
    }
}

internal class LocationRepository private constructor(
    private val context: Context,
) {
    private val locationManager: LocationManager? = context.applicationContext.getSystemService()
    private val lastFixPrefs by lazy {
        context.applicationContext.getSharedPreferences(LAST_FIX_PREFS, Context.MODE_PRIVATE)
    }
    private val permissionRefreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val immediateFixRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val mutableSpoofFiltered = MutableStateFlow(false)
    val isSpoofFiltered: StateFlow<Boolean> = mutableSpoofFiltered.asStateFlow()

    @Volatile
    private var lastPersistedElapsedNanos: Long = Long.MIN_VALUE

    private val lastAcceptedElapsedByProvider = ConcurrentHashMap<String, Long>()

    @Volatile
    private var lastGpsFixElapsedNanos: Long = Long.MIN_VALUE

    @Volatile
    private var lastFusedFixElapsedNanos: Long = Long.MIN_VALUE

    @Volatile
    private var lastAcceptedLocation: Location? = null

    @Volatile
    private var lastValidBearingDeg: Float? = null

    @Volatile
    private var pendingJumpCandidate: Location? = null

    @Volatile
    private var pendingJumpMatches: Int = 0

    private val garageDriftTracker = GarageDriftTracker()
    private val lastAgpsPrefetchElapsedMs = AtomicLong(0L)

    fun notifyPermissionChanged() {
        permissionRefreshes.tryEmit(Unit)
    }

    fun requestImmediateFix() {
        immediateFixRequests.tryEmit(Unit)
    }

    /**
     * Proactively injects A-GPS XTRA satellite ephemeris and time data into the GNSS HAL while
     * connected to Wi-Fi/hotspot so standalone satellite lock after leaving home takes seconds
     * instead of 1–2 minutes.
     */
    fun prefetchAgpsAssistance() {
        val manager = locationManager ?: return
        if (!hasLocationPermission()) return
        val nowMs = SystemClock.elapsedRealtime()
        val prevMs = lastAgpsPrefetchElapsedMs.get()
        if (prevMs > 0L && nowMs - prevMs in 0L until AGPS_PREFETCH_COOLDOWN_MS) return
        if (!lastAgpsPrefetchElapsedMs.compareAndSet(prevMs, nowMs)) return
        val hasGps =
            runCatching { LocationManager.GPS_PROVIDER in manager.allProviders }
                .getOrDefault(false)
        if (!hasGps) return
        try {
            manager.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_xtra_injection", null)
            manager.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_time_injection", null)
        } catch (err: Exception) {
            Log.d(TAG, "A-GPS XTRA pre-fetch skipped: ${err.message}")
        }
    }

    fun persistLocationNow(fix: Location) {
        if (!isRealCoordinate(fix.latitude, fix.longitude)) return
        lastPersistedElapsedNanos = SystemClock.elapsedRealtimeNanos()
        writePersistedFix(fix)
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
                val providerKey = fix.provider
                val prevProviderElapsed =
                    if (providerKey != null && providerKey != CACHED_PROVIDER) {
                        lastAcceptedElapsedByProvider[providerKey]
                    } else {
                        null
                    }
                if (!isUsableFix(fix, prevProviderElapsed)) return@filter false
                val nowNanos = SystemClock.elapsedRealtimeNanos()
                if (fix.provider != CACHED_PROVIDER &&
                    fix.elapsedRealtimeNanos > 0L &&
                    nowNanos - fix.elapsedRealtimeNanos > MAX_LIVE_FIX_AGE_NANOS
                ) {
                    return@filter false
                }
                val gpsRecentlyActive =
                    lastGpsFixElapsedNanos != Long.MIN_VALUE &&
                        nowNanos - lastGpsFixElapsedNanos in 0..GPS_PREFERENCE_WINDOW_NANOS
                val gpsActiveNow =
                    lastGpsFixElapsedNanos != Long.MIN_VALUE &&
                        nowNanos - lastGpsFixElapsedNanos in 0..FUSED_FALLBACK_WINDOW_NANOS
                val fusedRecentlyActive =
                    lastFusedFixElapsedNanos != Long.MIN_VALUE &&
                        nowNanos - lastFusedFixElapsedNanos in 0..GPS_PREFERENCE_WINDOW_NANOS
                val fusedActiveNow =
                    lastFusedFixElapsedNanos != Long.MIN_VALUE &&
                        nowNanos - lastFusedFixElapsedNanos in 0..PASSIVE_FALLBACK_WINDOW_NANOS

                when (fix.provider) {
                    LocationManager.NETWORK_PROVIDER -> {
                        if (gpsRecentlyActive || fusedRecentlyActive) return@filter false
                        if (fix.hasAccuracy() && fix.accuracy > MAX_NETWORK_ACCURACY_METERS &&
                            lastAcceptedElapsedByProvider.isNotEmpty()
                        ) {
                            return@filter false
                        }
                    }

                    LocationManager.PASSIVE_PROVIDER -> {
                        if (gpsActiveNow || fusedActiveNow) return@filter false
                        if (fix.hasAccuracy() && fix.accuracy > WARMUP_GPS_ACCURACY_METERS) {
                            return@filter false
                        }
                    }

                    LocationManager.FUSED_PROVIDER -> {
                        if (gpsActiveNow) return@filter false
                        val maxAcc = if (fusedRecentlyActive) MAX_GPS_ACCURACY_METERS else WARMUP_GPS_ACCURACY_METERS
                        if (fix.hasAccuracy() && fix.accuracy > maxAcc) {
                            return@filter false
                        }
                    }

                    LocationManager.GPS_PROVIDER -> {
                        val prevFix = lastAcceptedLocation
                        val hasRecentLiveGps =
                            prevFix != null &&
                                prevFix.provider != CACHED_PROVIDER &&
                                gpsRecentlyActive
                        val maxAcc = if (hasRecentLiveGps) MAX_GPS_ACCURACY_METERS else WARMUP_GPS_ACCURACY_METERS
                        if (fix.hasAccuracy() && fix.accuracy > maxAcc) {
                            return@filter false
                        }
                    }
                }

                val prevFix = lastAcceptedLocation
                if (prevFix != null && fix.provider != CACHED_PROVIDER && prevFix.provider != CACHED_PROVIDER) {
                    val sameProvider = fix.provider == prevFix.provider
                    val upgradingToGps =
                        fix.provider == LocationManager.GPS_PROVIDER &&
                            prevFix.provider != LocationManager.GPS_PROVIDER
                    val dtNanos = fix.elapsedRealtimeNanos - prevFix.elapsedRealtimeNanos
                    if (sameProvider && dtNanos in 0L until MIN_LIVE_FIX_GAP_NANOS) {
                        return@filter false
                    }
                    // Allow a fresh GPS fix to replace a coarse non-live network/indoor pin, but still
                    // guard against spoofed GPS jumps when prevFix is already a live GNSS/Fused fix.
                    val upgradingFromCoarse = upgradingToGps && !isLiveGnssFix(prevFix)
                    val downgradingFromGps =
                        prevFix.provider == LocationManager.GPS_PROVIDER &&
                            fix.provider != LocationManager.GPS_PROVIDER
                    val checkTeleport =
                        !upgradingFromCoarse && (sameProvider || downgradingFromGps || upgradingToGps)
                    if (checkTeleport && dtNanos in 1L..HARD_TELEPORT_CHECK_WINDOW_NANOS) {
                        val distM = prevFix.distanceTo(fix)
                        val acc = if (fix.hasAccuracy()) fix.accuracy else null
                        if (isTeleportJumpInWindow(distanceMeters = distM, dtNanos = dtNanos, accuracyMeters = acc)) {
                            val isHardJump = distM >= HARD_TELEPORT_JUMP_METERS
                            val pending = pendingJumpCandidate
                            val distFromPending = pending?.distanceTo(fix)
                            val matchesPending =
                                distFromPending != null &&
                                    distFromPending.isFinite() &&
                                    distFromPending <= TELEPORT_CONFIRM_RADIUS_METERS
                            val nextMatches = if (matchesPending) pendingJumpMatches + 1 else 1
                            val confirmedRelock =
                                canConfirmTeleportRelock(
                                    isHardJump = isHardJump,
                                    distanceFromPendingMeters = distFromPending,
                                    hasSpeed = fix.hasSpeed(),
                                    speedMps = if (fix.hasSpeed()) fix.speed else null,
                                    consecutiveMatchingFixes = nextMatches,
                                )
                            if (!confirmedRelock) {
                                pendingJumpCandidate = fix
                                pendingJumpMatches = nextMatches
                                if (isHardJump) {
                                    mutableSpoofFiltered.value = true
                                }
                                return@filter false
                            }
                        }
                    }
                    pendingJumpCandidate = null
                    pendingJumpMatches = 0
                    if (isLiveGnssFix(fix)) {
                        mutableSpoofFiltered.value = false
                    }
                }
                if (providerKey != null &&
                    providerKey != CACHED_PROVIDER &&
                    fix.elapsedRealtimeNanos in 1L..nowNanos + 60_000_000_000L
                ) {
                    lastAcceptedElapsedByProvider[providerKey] = fix.elapsedRealtimeNanos
                }
                when (fix.provider) {
                    LocationManager.GPS_PROVIDER -> lastGpsFixElapsedNanos = nowNanos
                    LocationManager.FUSED_PROVIDER -> lastFusedFixElapsedNanos = nowNanos
                }
                true
            }.map { fix ->
                if (fix == null) return@map null
                val nowNanos = SystemClock.elapsedRealtimeNanos()
                val prevFix = lastAcceptedLocation
                val liveAnchor =
                    prevFix?.takeIf {
                        it.provider != CACHED_PROVIDER && isLiveGnssFix(it)
                    }
                val isGps = isLiveGnssFix(fix)
                val driftDist = liveAnchor?.distanceTo(fix)
                val garageDrift =
                    isGps &&
                        garageDriftTracker.shouldPinStationary(
                            accuracyMeters = if (fix.hasAccuracy()) fix.accuracy else null,
                            speedMps = if (fix.hasSpeed()) fix.speed else null,
                            distanceFromAnchorMeters = driftDist,
                        )
                val stableBearing = lastValidBearingDeg
                if (garageDrift) {
                    val anchor = liveAnchor ?: fix
                    if (liveAnchor == null) {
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

                val movingFastEnough =
                    if (fix.hasSpeed()) {
                        fix.speed >= MIN_BEARING_SPEED_MPS
                    } else {
                        driftDist != null &&
                            driftDist >= MIN_BEARING_MOVE_METERS &&
                            fix.hasAccuracy() &&
                            fix.accuracy <= DEGRADED_ACCURACY_METERS
                    }
                val isGpsOrCached = fix.provider != LocationManager.NETWORK_PROVIDER
                if (isGpsOrCached && fix.hasBearing() && movingFastEnough) {
                    lastValidBearingDeg = fix.bearing
                }
                val needsStripSpeed = fix.provider == LocationManager.NETWORK_PROVIDER && fix.hasSpeed()
                val carriedBearing = stableBearing?.takeIf { !fix.hasBearing() || !movingFastEnough }
                if (needsStripSpeed || carriedBearing != null) {
                    Location(fix).apply {
                        if (needsStripSpeed) removeSpeed()
                        if (carriedBearing != null) bearing = carriedBearing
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
                val seedJob =
                    launch(Dispatchers.IO) {
                        trySend(readPersistedFix())
                    }
                awaitClose { seedJob.cancel() }
                return@callbackFlow
            }

            lastAcceptedElapsedByProvider.clear()
            lastGpsFixElapsedNanos = Long.MIN_VALUE
            lastFusedFixElapsedNanos = Long.MIN_VALUE
            pendingJumpCandidate = null
            pendingJumpMatches = 0
            mutableSpoofFiltered.value = false
            garageDriftTracker.reset()

            val lastRawGpsNanos = AtomicLong(0L)
            val receivedLiveFix = AtomicBoolean(false)
            val listener =
                LocationListenerCompat { location ->
                    receivedLiveFix.set(true)
                    if (location.provider == LocationManager.GPS_PROVIDER) {
                        val now = SystemClock.elapsedRealtimeNanos()
                        val isFresh =
                            location.elapsedRealtimeNanos == 0L ||
                                now - location.elapsedRealtimeNanos in 0L..MAX_LIVE_FIX_AGE_NANOS
                        if (isFresh) lastRawGpsNanos.set(now)
                    }
                    trySend(location)
                }
            val highAccuracyRequest =
                LocationRequestCompat
                    .Builder(MIN_UPDATE_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(MIN_UPDATE_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(0f)
                    .setMaxUpdateDelayMillis(0L)
                    .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                    .build()
            val networkRequest =
                LocationRequestCompat
                    .Builder(NETWORK_UPDATE_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(NETWORK_UPDATE_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(NETWORK_MIN_DISTANCE_METERS)
                    .setMaxUpdateDelayMillis(0L)
                    .setQuality(LocationRequestCompat.QUALITY_BALANCED_POWER_ACCURACY)
                    .build()

            val availableProviders = runCatching { manager.allProviders.toSet() }.getOrDefault(emptySet())
            val activeProviders = PROVIDERS.filter { it in availableProviders }
            val currentFixSignals = CopyOnWriteArrayList<CancellationSignal>()
            val mainExecutor = ContextCompat.getMainExecutor(context)
            val nmeaListener =
                OnNmeaMessageListener { message, _ ->
                    TrustedClock.recordNmeaUtcTime(message)
                }
            val nmeaRegistered =
                try {
                    manager.addNmeaListener(mainExecutor, nmeaListener)
                } catch (err: Exception) {
                    Log.w(TAG, "addNmeaListener failed: ${err.message}")
                    false
                }

            val seedNowNanos = SystemClock.elapsedRealtimeNanos()
            var bestSeed: Location? = null
            for (provider in activeProviders) {
                try {
                    val cached = manager.getLastKnownLocation(provider)
                    if (cached != null && isRealCoordinate(cached.latitude, cached.longitude)) {
                        val current = bestSeed
                        val cachedFresh =
                            cached.elapsedRealtimeNanos > 0L &&
                                seedNowNanos - cached.elapsedRealtimeNanos in 0L..FRESH_SEED_MAX_AGE_NANOS
                        val currentFresh =
                            current != null &&
                                current.elapsedRealtimeNanos > 0L &&
                                seedNowNanos - current.elapsedRealtimeNanos in 0L..FRESH_SEED_MAX_AGE_NANOS
                        val cachedPriority = providerPriority(cached.provider)
                        val currentPriority = providerPriority(current?.provider)
                        val shouldReplace =
                            current == null ||
                                (cachedFresh && !currentFresh) ||
                                (cachedFresh == currentFresh && cachedPriority > currentPriority) ||
                                (
                                    cachedFresh == currentFresh &&
                                        cachedPriority == currentPriority &&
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
                    val providerRequest =
                        if (provider == LocationManager.NETWORK_PROVIDER) {
                            networkRequest
                        } else {
                            highAccuracyRequest
                        }
                    LocationManagerCompat.requestLocationUpdates(
                        manager,
                        provider,
                        providerRequest,
                        listener,
                        Looper.getMainLooper(),
                    )
                } catch (err: Exception) {
                    Log.w(TAG, "requestLocationUpdates($provider) failed: ${err.message}")
                }
            }

            fun requestOneShotFixes() {
                currentFixSignals.forEach { previous ->
                    try {
                        previous.cancel()
                    } catch (_: Exception) {
                        // Already cancelled.
                    }
                }
                currentFixSignals.clear()
                for (provider in IMMEDIATE_FIX_PROVIDERS) {
                    if (provider !in availableProviders) continue
                    try {
                        val signal = CancellationSignal()
                        currentFixSignals += signal
                        manager.getCurrentLocation(provider, signal, mainExecutor) { location ->
                            if (location != null && isRealCoordinate(location.latitude, location.longitude)) {
                                receivedLiveFix.set(true)
                                if (location.provider == LocationManager.GPS_PROVIDER) {
                                    val now = SystemClock.elapsedRealtimeNanos()
                                    val isFresh =
                                        location.elapsedRealtimeNanos == 0L ||
                                            now - location.elapsedRealtimeNanos in 0L..MAX_LIVE_FIX_AGE_NANOS
                                    if (isFresh) lastRawGpsNanos.set(now)
                                }
                                trySend(location)
                            }
                        }
                    } catch (err: Exception) {
                        Log.w(TAG, "getCurrentLocation($provider) failed: ${err.message}")
                    }
                }
            }

            // Immediately request a fresh one-shot fix from GNSS/Fused so Carlinkit's active GPS hooks in ms.
            requestOneShotFixes()

            val resumeKickJob =
                launch(Dispatchers.Main.immediate) {
                    immediateFixRequests.collect {
                        val nowNanos = SystemClock.elapsedRealtimeNanos()
                        for (provider in IMMEDIATE_FIX_PROVIDERS) {
                            if (provider !in availableProviders) continue
                            try {
                                val cached = manager.getLastKnownLocation(provider)
                                if (cached != null &&
                                    isRealCoordinate(cached.latitude, cached.longitude) &&
                                    cached.elapsedRealtimeNanos > 0L &&
                                    nowNanos - cached.elapsedRealtimeNanos in 0L..FRESH_SEED_SPEED_MAX_AGE_NANOS
                                ) {
                                    receivedLiveFix.set(true)
                                    trySend(cached)
                                }
                            } catch (err: Exception) {
                                Log.w(TAG, "resume getLastKnownLocation($provider) failed: ${err.message}")
                            }
                        }
                        requestOneShotFixes()
                    }
                }

            // Re-nudge Carlinkit's GNSS bridge every 15s while waiting for a real GPS_PROVIDER lock.
            var rekickSignal: CancellationSignal? = null
            val rekickJob =
                if (LocationManager.GPS_PROVIDER in availableProviders) {
                    launch(Dispatchers.Main.immediate) {
                        while (isActive) {
                            delay(GPS_REKICK_INTERVAL_MS)
                            val gpsEnabled =
                                runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }
                                    .getOrDefault(false)
                            if (!gpsEnabled) continue
                            val lastGps = lastRawGpsNanos.get()
                            val needsKick =
                                lastGps == 0L ||
                                    SystemClock.elapsedRealtimeNanos() - lastGps > GPS_REKICK_STALE_NANOS
                            if (!needsKick) continue
                            try {
                                rekickSignal?.cancel()
                            } catch (_: Exception) {
                                // Already cancelled.
                            }
                            val nextSignal = CancellationSignal()
                            rekickSignal = nextSignal
                            try {
                                manager.getCurrentLocation(
                                    LocationManager.GPS_PROVIDER,
                                    nextSignal,
                                    mainExecutor,
                                ) { location ->
                                    if (location != null &&
                                        isRealCoordinate(location.latitude, location.longitude)
                                    ) {
                                        receivedLiveFix.set(true)
                                        lastRawGpsNanos.set(SystemClock.elapsedRealtimeNanos())
                                        trySend(location)
                                    }
                                }
                            } catch (err: Exception) {
                                Log.w(TAG, "GPS rekick failed: ${err.message}")
                            }
                        }
                    }
                } else {
                    null
                }

            if (bestSeed != null) {
                val nowNanos = SystemClock.elapsedRealtimeNanos()
                val seedAgeNanos = nowNanos - bestSeed.elapsedRealtimeNanos
                val isFreshLiveSeed =
                    isLiveGnssFix(bestSeed) &&
                        bestSeed.elapsedRealtimeNanos > 0L &&
                        seedAgeNanos in 0L..FRESH_SEED_MAX_AGE_NANOS
                if (isFreshLiveSeed) {
                    val liveSeed =
                        if (seedAgeNanos > FRESH_SEED_SPEED_MAX_AGE_NANOS && bestSeed.hasSpeed()) {
                            Location(bestSeed).apply { removeSpeed() }
                        } else {
                            bestSeed
                        }
                    trySend(liveSeed)
                } else {
                    // Strip speed from stale last-known fix so parked startup never shows a past drive's speed.
                    val sanitizedSeed =
                        Location(CACHED_PROVIDER).apply {
                            latitude = bestSeed.latitude
                            longitude = bestSeed.longitude
                            time = bestSeed.time
                            elapsedRealtimeNanos = 0L
                            if (bestSeed.hasBearing()) bearing = bestSeed.bearing
                        }
                    trySend(sanitizedSeed)
                }
            } else {
                launch(Dispatchers.IO) {
                    val persisted = readPersistedFix()
                    if (!receivedLiveFix.get()) {
                        trySend(persisted)
                    }
                }
            }

            awaitClose {
                resumeKickJob.cancel()
                rekickJob?.cancel()
                try {
                    rekickSignal?.cancel()
                } catch (_: Exception) {
                    // Already cancelled.
                }
                currentFixSignals.forEach { signal ->
                    try {
                        signal.cancel()
                    } catch (_: Exception) {
                        // Already cancelled.
                    }
                }
                if (nmeaRegistered) {
                    try {
                        manager.removeNmeaListener(nmeaListener)
                    } catch (_: Exception) {
                        // Already removed.
                    }
                }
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
        writePersistedFix(fix)
    }

    private fun writePersistedFix(fix: Location) {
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
