package com.butcher.launcher.ui.dashboard

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.butcher.launcher.BuildConfig
import com.butcher.launcher.core.apps.AppEntry
import com.butcher.launcher.core.apps.AppsRepository
import com.butcher.launcher.core.apps.DockItem
import com.butcher.launcher.core.apps.DockShortcutKind
import com.butcher.launcher.core.apps.DockStore
import com.butcher.launcher.core.common.ConnectivityMonitor
import com.butcher.launcher.core.common.NetworkStatus
import com.butcher.launcher.core.common.TrustedClock
import com.butcher.launcher.core.common.kmhToDisplayLimit
import com.butcher.launcher.core.common.mpsToDisplaySpeed
import com.butcher.launcher.core.location.LocationRepository
import com.butcher.launcher.core.location.SpeedSmoother
import com.butcher.launcher.core.location.isLiveGnssFix
import com.butcher.launcher.core.map.GccRegion
import com.butcher.launcher.core.map.MAX_HOTSPOT_AUTO_UPDATE_MB
import com.butcher.launcher.core.map.OfflineMapCacheManager
import com.butcher.launcher.core.map.OfflineMapCacheState
import com.butcher.launcher.core.music.MusicSessionRepository
import com.butcher.launcher.core.music.MusicState
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ButcherSettingsRepository
import com.butcher.launcher.core.settings.SavedLocation
import com.butcher.launcher.core.settings.WeatherProvider
import com.butcher.launcher.core.weather.WeatherForecastSummary
import com.butcher.launcher.core.weather.WeatherRepository
import com.butcher.launcher.core.weather.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt

private const val STALE_SPEED_TIMEOUT_MS = 1_100L
private const val STALE_SPEED_CHECK_MS = 200L
private const val LIVE_GPS_LOSS_TIMEOUT_MS = 12_000L
private const val SAVE_LOCATION_DELTA_DEG = 0.0005
private const val MIN_TRIP_STEP_METERS = 1.5f
private const val MAX_TRIP_STEP_METERS = 500f
internal const val AUTO_ZOOM_HOLD_IN_MS = 2_500L
internal const val TRIP_AUTO_RESET_IDLE_MS = 15L * 60L * 1_000L
internal const val PARK_SUMMARY_IDLE_MS = 45_000L
internal const val PARK_SUMMARY_MIN_DISTANCE_M = 500.0
internal const val PARK_SUMMARY_MIN_DURATION_MS = 60_000L
private const val TRIP_MOVING_THRESHOLD_MPS = 1.4f

internal data class TripStats(
    val distanceMeters: Double = 0.0,
    val startedAtElapsedMs: Long = 0L,
    val maxSpeedMps: Float = 0f,
)

internal data class CompletedTripSummary(
    val distanceMeters: Double,
    val durationMs: Long,
    val avgSpeedMps: Float,
    val maxSpeedMps: Float,
    val completedAtElapsedMs: Long,
)

internal data class AutoSyncStatus(
    val syncedAtEpochMs: Long = 0L,
    val viaWifi: Boolean = false,
)

internal data class DashboardUiState(
    val settings: ButcherSettings = ButcherSettings(),
    val location: Location? = null,
    val hasLocationPermission: Boolean = false,
    val isDefaultHomeLauncher: Boolean = false,
    val displaySpeed: Int = 0,
    val displaySpeedFloat: Float = 0f,
    val speedMps: Float = 0f,
    val useMph: Boolean = false,
    val speedLimitDisplay: Int? = null,
    val weather: WeatherSnapshot? = null,
    val weatherForecast: WeatherForecastSummary? = null,
    val isWeatherRefreshing: Boolean = false,
    val tripStats: TripStats = TripStats(),
    val parkTripSummary: CompletedTripSummary? = null,
    val music: MusicState = MusicState(),
    val installedApps: List<AppEntry> = emptyList(),
    val dockItems: List<DockItem> = emptyList(),
    val cacheState: OfflineMapCacheState = OfflineMapCacheState(),
    val online: Boolean = true,
    val metered: Boolean = false,
    val isUnmeteredWifi: Boolean = false,
    val lastAutoSync: AutoSyncStatus = AutoSyncStatus(),
    val nowEpochMs: Long = TrustedClock.nowEpochMs(),
    val hasLiveGpsFix: Boolean = false,
    val clockSyncNonce: Int = 0,
    val showFirstLaunchOnboarding: Boolean = false,
)

private data class SpeedTelemetry(
    val location: Location? = null,
    val smoothedMps: Float = 0f,
    val rawSpeedLimitKmh: Int? = null,
    val fixElapsedMs: Long = 0L,
    val hasLiveGpsFix: Boolean = false,
    val liveGpsFixElapsedMs: Long = 0L,
)

private data class SpeedLookupResult(
    val fix: Location,
    val smoothedMps: Float,
    val limitKmh: Int?,
    val hasFreshSpeed: Boolean,
)

private data class AppsDockBundle(
    val installed: List<AppEntry>,
    val customOrder: List<String>,
)

private data class TripUiBundle(
    val stats: TripStats,
    val parkSummary: CompletedTripSummary?,
)

private data class ClockSyncPair(
    val clockSyncNonce: Int,
    val lastAutoSync: AutoSyncStatus,
)

private data class StatusClockBundle(
    val net: NetworkStatus,
    val nowMs: Long,
    val hasLocPerm: Boolean,
    val isDefaultHome: Boolean,
    val syncPair: ClockSyncPair,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeViewModel(
    application: Application,
) : AndroidViewModel(application) {
    init {
        TrustedClock.init(application)
    }

    private val settingsRepo = ButcherSettingsRepository.get(application)
    private val locationRepo = LocationRepository.get(application)
    val mapCacheManager = OfflineMapCacheManager.get(application)
    val musicRepo = MusicSessionRepository.get(application)
    val appsRepo = AppsRepository.get(application)
    private val dockStore = DockStore.get(application)
    private val weatherRepo = WeatherRepository.get(application)
    private val connectivity = ConnectivityMonitor(application)

    private val speedSmoother = SpeedSmoother()
    private val isForeground = MutableStateFlow(false)
    private val weatherState = MutableStateFlow<WeatherSnapshot?>(null)
    private val weatherForecastState = MutableStateFlow<WeatherForecastSummary?>(null)
    private val isWeatherRefreshingState = MutableStateFlow(false)
    private val speedTelemetryState = MutableStateFlow(SpeedTelemetry())
    private val tripStatsState = MutableStateFlow(TripStats(startedAtElapsedMs = SystemClock.elapsedRealtime()))
    private val parkTripSummaryState = MutableStateFlow<CompletedTripSummary?>(null)
    private val tripSessionTracker = TripSessionTracker()
    private val networkState = MutableStateFlow(connectivity.statusNow())
    private val latestSettingsState = MutableStateFlow(ButcherSettings())
    private val hasLocationPermissionState = MutableStateFlow(locationRepo.hasLocationPermission())
    private val isDefaultHomeLauncherState = MutableStateFlow(appsRepo.isDefaultHomeLauncher())
    private val showFirstLaunchOnboardingState = MutableStateFlow(false)
    private val firstLaunchEvaluated = AtomicBoolean(settingsRepo.isFirstLaunchCompletedSync())

    @Volatile
    private var lastSavedLat: Double = Double.NaN

    @Volatile
    private var lastSavedLon: Double = Double.NaN

    @Volatile
    private var lastTripFix: Location? = null

    private val weatherRefreshInFlight = AtomicBoolean(false)
    private val lastObservedUnmeteredWifi = AtomicBoolean(false)
    private val clockSyncNonceState = MutableStateFlow(0)
    private val lastAutoSyncState = MutableStateFlow(AutoSyncStatus())

    private val systemClockBroadcasts: Flow<Unit> =
        callbackFlow {
            val app = getApplication<Application>()
            val filter =
                IntentFilter().apply {
                    addAction(Intent.ACTION_TIME_TICK)
                    addAction(Intent.ACTION_TIME_CHANGED)
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                }
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context?,
                        intent: Intent?,
                    ) {
                        trySend(Unit)
                    }
                }
            try {
                ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            } catch (_: Exception) {
                // Fall back to the minute-aligned timer below.
            }
            awaitClose {
                try {
                    app.unregisterReceiver(receiver)
                } catch (_: Exception) {
                    // Already unregistered.
                }
            }
        }

    private val minuteAlignedTicker: Flow<Unit> =
        flow {
            while (true) {
                val now = TrustedClock.nowEpochMs()
                val msIntoMinute = ((now % 60_000L) + 60_000L) % 60_000L
                val nextMinuteDelayMs = (60_000L - msIntoMinute + 150L).coerceIn(1_000L, 60_150L)
                delay(nextMinuteDelayMs)
                emit(Unit)
            }
        }

    private val clockTickFlow: Flow<Long> =
        flow {
            var prevEffectiveMs = TrustedClock.nowEpochMs()
            var prevElapsedMs = SystemClock.elapsedRealtime()
            var lastWeatherTickElapsedMs = 0L

            suspend fun emitCurrentAndMaybeRefresh() {
                val now = TrustedClock.nowEpochMs()
                val elapsed = SystemClock.elapsedRealtime()
                val jumped = abs((now - prevEffectiveMs) - (elapsed - prevElapsedMs)) > 60_000L
                if (jumped) {
                    clockSyncNonceState.value = clockSyncNonceState.value + 1
                }
                prevEffectiveMs = now
                prevElapsedMs = elapsed
                emit(now)
                val dueForWeatherTick =
                    jumped ||
                        lastWeatherTickElapsedMs == 0L ||
                        elapsed - lastWeatherTickElapsedMs >= 15_000L
                if (dueForWeatherTick) {
                    lastWeatherTickElapsedMs = elapsed
                    refreshWeatherFromOfflineCache(now)
                    val net = networkState.value
                    if (isForeground.value && net.online) {
                        speedTelemetryState.value.location?.let { fix ->
                            val allowWifiRate = net.isUnmeteredWifi || latestSettingsState.value.allowMeteredDownloads
                            triggerWeatherRefresh(
                                lat = fix.latitude,
                                lon = fix.longitude,
                                allowHeavy = allowWifiRate,
                                nowMs = now,
                            )
                        }
                    }
                }
            }

            emitCurrentAndMaybeRefresh()
            merge(
                systemClockBroadcasts,
                minuteAlignedTicker,
                TrustedClock.syncRevision,
            ).collect {
                emitCurrentAndMaybeRefresh()
            }
        }

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { loaded ->
                latestSettingsState.value = loaded
                if (firstLaunchEvaluated.compareAndSet(false, true)) {
                    val shouldShow =
                        shouldShowFirstLaunchOnboarding(
                            firstLaunchLatchCompleted = settingsRepo.isFirstLaunchCompletedSync(),
                            persistedOnboardingCompleted = loaded.onboardingCompleted,
                        )
                    if (shouldShow) {
                        // Latch immediately on disk so the setup dialog only ever appears on this
                        // first-install launch; future boots/restarts go straight to the launcher.
                        settingsRepo.markFirstLaunchCompleted()
                        showFirstLaunchOnboardingState.value = true
                        viewModelScope.launch {
                            settingsRepo.update { it.copy(onboardingCompleted = true) }
                        }
                    } else {
                        settingsRepo.markFirstLaunchCompleted()
                    }
                }
            }
        }
        viewModelScope.launch {
            weatherRepo.preload()
            refreshWeatherFromOfflineCache(TrustedClock.nowEpochMs())
            if (speedTelemetryState.value.location == null) {
                settingsRepo.readLastLocation()?.let { saved ->
                    val restored =
                        Location("saved").apply {
                            latitude = saved.latitude
                            longitude = saved.longitude
                            bearing = saved.bearingDeg
                        }
                    lastSavedLat = saved.latitude
                    lastSavedLon = saved.longitude
                    speedTelemetryState.value = speedTelemetryState.value.copy(location = restored)
                }
            }
        }
        viewModelScope.launch {
            isForeground
                .flatMapLatest { active -> if (active) connectivity.statusFlow() else emptyFlow() }
                .collect { net ->
                    networkState.value = net
                    if (!net.isUnmeteredWifi) {
                        lastObservedUnmeteredWifi.set(false)
                    }
                    if (net.online) {
                        val enteredUnmeteredWifi =
                            net.isUnmeteredWifi && lastObservedUnmeteredWifi.compareAndSet(false, true)
                        viewModelScope.launch {
                            // Sync fallback UTC time immediately (tiny HEAD probe) so RTC-less boxes show real time
                            // even before GPS locks.
                            TrustedClock.syncFromNetwork()
                        }
                        viewModelScope.launch {
                            // Let the first UI frame and WebView settle before firing background network jobs.
                            delay(2_500L)
                            val currentNet = networkState.value
                            if (!isForeground.value || !currentNet.online) return@launch
                            val stillUnmeteredWifi = enteredUnmeteredWifi && currentNet.isUnmeteredWifi
                            val unlimitedAllowed =
                                currentNet.isUnmeteredWifi || latestSettingsState.value.allowMeteredDownloads
                            val maxDownloadMb = if (unlimitedAllowed) null else MAX_HOTSPOT_AUTO_UPDATE_MB
                            mapCacheManager.autoUpdateIfNeeded(
                                tileHost = BuildConfig.MAP_TILE_HOST,
                                allowHeavyDownloads = unlimitedAllowed,
                                bypassCooldown = stillUnmeteredWifi,
                                maxAutoDownloadMb = maxDownloadMb,
                            )
                            speedTelemetryState.value.location?.let { fix ->
                                mapCacheManager.ensureSpeedLimitsAroundOnce(fix.latitude, fix.longitude)
                                triggerWeatherRefresh(
                                    lat = fix.latitude,
                                    lon = fix.longitude,
                                    allowHeavy = unlimitedAllowed,
                                    force = stillUnmeteredWifi,
                                )
                            }
                            if (stillUnmeteredWifi || lastAutoSyncState.value.syncedAtEpochMs == 0L) {
                                lastAutoSyncState.value =
                                    AutoSyncStatus(
                                        syncedAtEpochMs = TrustedClock.nowEpochMs(),
                                        viaWifi = currentNet.isUnmeteredWifi,
                                    )
                            }
                        }
                    }
                }
        }
        viewModelScope.launch {
            isForeground
                .flatMapLatest { active ->
                    if (active) {
                        locationRepo.locationFlow()
                    } else {
                        speedSmoother.reset()
                        lastTripFix = null
                        speedTelemetryState.value =
                            speedTelemetryState.value.copy(
                                smoothedMps = 0f,
                                fixElapsedMs = 0L,
                                hasLiveGpsFix = false,
                                liveGpsFixElapsedMs = 0L,
                            )
                        emptyFlow()
                    }
                }.collect { fix ->
                    if (fix == null) return@collect
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val prevTelemetry = speedTelemetryState.value
                    val (displayFix, smoothedMps, limitKmh, hasFreshSpeed) =
                        withContext(Dispatchers.Default) {
                            var freshSpeed = fix.hasSpeed()
                            val smoothed =
                                if (fix.hasSpeed()) {
                                    speedSmoother.update(fix.speed)
                                } else {
                                    val prevLoc = prevTelemetry.location
                                    val dtNanos =
                                        if (prevLoc != null &&
                                            fix.elapsedRealtimeNanos > prevLoc.elapsedRealtimeNanos
                                        ) {
                                            fix.elapsedRealtimeNanos - prevLoc.elapsedRealtimeNanos
                                        } else {
                                            0L
                                        }
                                    if (prevLoc != null &&
                                        prevLoc.provider == fix.provider &&
                                        isLiveGnssFix(fix) &&
                                        (!fix.hasAccuracy() || fix.accuracy <= 18f) &&
                                        dtNanos in 400_000_000L..2_500_000_000L
                                    ) {
                                        freshSpeed = true
                                        val derivedMps = prevLoc.distanceTo(fix) / (dtNanos / 1_000_000_000f)
                                        speedSmoother.update(derivedMps)
                                    } else {
                                        prevTelemetry.smoothedMps
                                    }
                                }
                            val bearing = if (fix.hasBearing()) fix.bearing else null
                            val limit =
                                mapCacheManager.speedLimits.lookupSpeedLimitKmh(
                                    latitude = fix.latitude,
                                    longitude = fix.longitude,
                                    bearingDeg = bearing,
                                )
                            SpeedLookupResult(fix, smoothed, limit, freshSpeed)
                        }
                    updateTripStats(fix, smoothedMps, nowElapsed)
                    if (displayFix.provider == LocationManager.GPS_PROVIDER) {
                        TrustedClock.recordGnssTime(
                            gpsTimeMs = displayFix.time,
                            systemWallMs = System.currentTimeMillis(),
                        )
                    }
                    val isLiveGps = isLiveGnssFix(displayFix)
                    val nextLiveGpsElapsedMs = if (isLiveGps) nowElapsed else prevTelemetry.liveGpsFixElapsedMs
                    val stillLiveGps =
                        isLiveGps ||
                            (
                                prevTelemetry.hasLiveGpsFix &&
                                    nextLiveGpsElapsedMs > 0L &&
                                    nowElapsed - nextLiveGpsElapsedMs <= LIVE_GPS_LOSS_TIMEOUT_MS
                            )
                    speedTelemetryState.value =
                        SpeedTelemetry(
                            location = displayFix,
                            smoothedMps = smoothedMps,
                            rawSpeedLimitKmh = limitKmh,
                            fixElapsedMs = if (hasFreshSpeed) nowElapsed else prevTelemetry.fixElapsedMs,
                            hasLiveGpsFix = stillLiveGps,
                            liveGpsFixElapsedMs = if (stillLiveGps) nextLiveGpsElapsedMs else 0L,
                        )
                    persistLastLocationIfMoved(displayFix)
                    val net = networkState.value
                    if (net.online) {
                        val unlimitedAllowed =
                            net.isUnmeteredWifi || latestSettingsState.value.allowMeteredDownloads
                        mapCacheManager.ensureSpeedLimitsAroundOnce(fix.latitude, fix.longitude)
                        triggerWeatherRefresh(
                            lat = fix.latitude,
                            lon = fix.longitude,
                            allowHeavy = unlimitedAllowed,
                        )
                    }
                }
        }
        viewModelScope.launch {
            isForeground
                .flatMapLatest { active ->
                    if (!active) {
                        emptyFlow()
                    } else {
                        flow {
                            while (true) {
                                delay(STALE_SPEED_CHECK_MS)
                                emit(Unit)
                            }
                        }
                    }
                }.collect {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val current = speedTelemetryState.value
                    val speedStale =
                        current.smoothedMps > 0f &&
                            current.fixElapsedMs > 0L &&
                            nowElapsed - current.fixElapsedMs > STALE_SPEED_TIMEOUT_MS
                    val gpsLost =
                        current.hasLiveGpsFix &&
                            current.liveGpsFixElapsedMs > 0L &&
                            nowElapsed - current.liveGpsFixElapsedMs > LIVE_GPS_LOSS_TIMEOUT_MS
                    if (speedStale || gpsLost) {
                        if (speedStale) speedSmoother.reset()
                        speedTelemetryState.value =
                            current.copy(
                                smoothedMps = if (speedStale) 0f else current.smoothedMps,
                                fixElapsedMs = if (speedStale) 0L else current.fixElapsedMs,
                                hasLiveGpsFix = if (gpsLost) false else current.hasLiveGpsFix,
                                liveGpsFixElapsedMs = if (gpsLost) 0L else current.liveGpsFixElapsedMs,
                            )
                    }
                    evaluateParkedTripSummary(nowElapsed)
                }
        }
    }

    private fun triggerWeatherRefresh(
        lat: Double,
        lon: Double,
        allowHeavy: Boolean,
        nowMs: Long = TrustedClock.nowEpochMs(),
        force: Boolean = false,
        providerOverride: WeatherProvider? = null,
    ) {
        if (!weatherRefreshInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                weatherRepo
                    .refreshIfDue(
                        lat = lat,
                        lon = lon,
                        online = true,
                        provider = providerOverride ?: latestSettingsState.value.weatherProvider,
                        metered = !allowHeavy,
                        force = force,
                        nowEpochMs = nowMs,
                    )?.let {
                        weatherState.value = it
                        weatherForecastState.value = weatherRepo.currentOfflineForecastSummary(nowMs)
                    }
            } finally {
                weatherRefreshInFlight.set(false)
            }
        }
    }

    private suspend fun refreshWeatherFromOfflineCache(nowEpochMs: Long) {
        val (snap, summary) =
            withContext(Dispatchers.IO) {
                weatherRepo.currentOfflineSnapshot(nowEpochMs) to
                    weatherRepo.currentOfflineForecastSummary(nowEpochMs)
            }
        snap?.let { weatherState.value = it }
        summary?.let { weatherForecastState.value = it }
    }

    private fun updateTripStats(
        fix: Location,
        smoothedMps: Float,
        nowElapsedMs: Long,
    ) {
        val prev = lastTripFix
        var addedMeters = 0.0
        val liveAndAccurate = isLiveGnssFix(fix) && (!fix.hasAccuracy() || fix.accuracy <= 50f)
        if (prev != null && liveAndAccurate && smoothedMps > 0f) {
            val step = prev.distanceTo(fix)
            if (step in MIN_TRIP_STEP_METERS..MAX_TRIP_STEP_METERS) {
                addedMeters = step.toDouble()
            }
        }
        if (liveAndAccurate) {
            lastTripFix = fix
        }
        val transition =
            tripSessionTracker.onSample(
                speedMps = smoothedMps,
                nowElapsedMs = nowElapsedMs,
                currentStats = tripStatsState.value,
            )
        val base =
            if (transition.autoResetTrip) {
                parkTripSummaryState.value = null
                TripStats(startedAtElapsedMs = nowElapsedMs)
            } else {
                tripStatsState.value
            }
        val nextMax = if (smoothedMps > base.maxSpeedMps) smoothedMps else base.maxSpeedMps
        val updated =
            if (transition.autoResetTrip || addedMeters > 0.0 || nextMax != base.maxSpeedMps) {
                base.copy(
                    distanceMeters = base.distanceMeters + addedMeters,
                    maxSpeedMps = nextMax,
                )
            } else {
                base
            }
        if (updated != tripStatsState.value) {
            tripStatsState.value = updated
        }
        transition.completedSummary?.let { summary ->
            parkTripSummaryState.value = summary
        }
    }

    private fun evaluateParkedTripSummary(nowElapsedMs: Long) {
        val currentSpeed = speedTelemetryState.value.smoothedMps
        if (currentSpeed >= TRIP_MOVING_THRESHOLD_MPS) return
        val transition =
            tripSessionTracker.onSample(
                speedMps = currentSpeed,
                nowElapsedMs = nowElapsedMs,
                currentStats = tripStatsState.value,
            )
        transition.completedSummary?.let { summary ->
            parkTripSummaryState.value = summary
        }
    }

    private fun persistLastLocationIfMoved(fix: Location) {
        val moved =
            lastSavedLat.isNaN() ||
                abs(fix.latitude - lastSavedLat) > SAVE_LOCATION_DELTA_DEG ||
                abs(fix.longitude - lastSavedLon) > SAVE_LOCATION_DELTA_DEG
        if (!moved) return
        lastSavedLat = fix.latitude
        lastSavedLon = fix.longitude
        viewModelScope.launch {
            settingsRepo.saveLastLocation(
                SavedLocation(
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    bearingDeg = if (fix.hasBearing()) fix.bearing else 0f,
                ),
            )
        }
    }

    private val weatherUiFlow =
        combine(
            weatherState,
            weatherForecastState,
            isWeatherRefreshingState,
        ) { weather, forecast, refreshing ->
            WeatherUiBundle(weather, forecast, refreshing)
        }

    private val tripUiFlow =
        combine(
            tripStatsState,
            parkTripSummaryState,
        ) { stats, parkSummary ->
            TripUiBundle(stats, parkSummary)
        }

    private val clockSyncPairFlow =
        combine(
            clockSyncNonceState,
            lastAutoSyncState,
        ) { nonce, autoSync ->
            ClockSyncPair(nonce, autoSync)
        }

    private val coreTelemetryFlow =
        combine(
            settingsRepo.settingsFlow,
            speedTelemetryState,
            weatherUiFlow,
            tripUiFlow,
            showFirstLaunchOnboardingState,
        ) { settings, speedTelemetry, weatherUi, tripUi, showOnboarding ->
            CoreBundle(settings, speedTelemetry, weatherUi, tripUi, showOnboarding)
        }

    private val statusClockFlow =
        combine(
            networkState,
            clockTickFlow,
            hasLocationPermissionState,
            isDefaultHomeLauncherState,
            clockSyncPairFlow,
        ) { net, nowMs, hasLocPerm, isDefaultHome, syncPair ->
            StatusClockBundle(net, nowMs, hasLocPerm, isDefaultHome, syncPair)
        }

    private val appsBundleFlow =
        combine(
            appsRepo.appsFlow(),
            dockStore.dockOrderFlow,
        ) { installed, customOrder ->
            AppsDockBundle(installed = installed, customOrder = customOrder)
        }

    val uiState: StateFlow<DashboardUiState> =
        combine(
            coreTelemetryFlow,
            statusClockFlow,
            musicRepo.stateFlow(),
            appsBundleFlow,
            mapCacheManager.state,
        ) { core, status, music, appsBundle, cacheState ->
            val speedData = core.speedTelemetry
            val useMph = core.settings.resolveUseMph()
            val rawLimitKmh =
                if (core.settings.showSpeedLimit) speedData.rawSpeedLimitKmh else null
            val resolvedDockItems =
                dockStore.resolveDockItems(
                    customOrder = appsBundle.customOrder,
                    installed = appsBundle.installed,
                    settings = core.settings,
                )
            DashboardUiState(
                settings = core.settings,
                location = speedData.location,
                hasLocationPermission = status.hasLocPerm,
                isDefaultHomeLauncher = status.isDefaultHome,
                displaySpeed = mpsToDisplaySpeed(speedData.smoothedMps, useMph),
                displaySpeedFloat = (speedData.smoothedMps * if (useMph) 2.236936f else 3.6f).coerceAtLeast(0f),
                speedMps = speedData.smoothedMps,
                useMph = useMph,
                speedLimitDisplay = rawLimitKmh?.let { kmhToDisplayLimit(it, useMph) },
                weather = core.weatherUi.weather,
                weatherForecast = core.weatherUi.forecast,
                isWeatherRefreshing = core.weatherUi.isRefreshing,
                tripStats = core.tripUi.stats,
                parkTripSummary = core.tripUi.parkSummary,
                music = music,
                installedApps = appsBundle.installed,
                dockItems = resolvedDockItems,
                cacheState = cacheState,
                online = status.net.online,
                metered = status.net.metered,
                isUnmeteredWifi = status.net.isUnmeteredWifi,
                lastAutoSync = status.syncPair.lastAutoSync,
                nowEpochMs = status.nowMs,
                hasLiveGpsFix = speedData.hasLiveGpsFix,
                clockSyncNonce = status.syncPair.clockSyncNonce,
                showFirstLaunchOnboarding = core.showFirstLaunchOnboarding,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue =
                DashboardUiState(
                    hasLocationPermission = locationRepo.hasLocationPermission(),
                    isDefaultHomeLauncher = appsRepo.isDefaultHomeLauncher(),
                ),
        )

    fun setForeground(active: Boolean) {
        isForeground.value = active
        if (active) {
            notifyPermissionsResumed()
            if (networkState.value.online) {
                viewModelScope.launch { TrustedClock.syncFromNetwork() }
            }
        } else {
            speedTelemetryState.value.location?.let { fix ->
                viewModelScope.launch {
                    settingsRepo.saveLastLocation(
                        SavedLocation(
                            latitude = fix.latitude,
                            longitude = fix.longitude,
                            bearingDeg = if (fix.hasBearing()) fix.bearing else 0f,
                        ),
                    )
                }
            }
        }
    }

    fun notifyLocationPermissionChanged() {
        hasLocationPermissionState.value = locationRepo.hasLocationPermission()
        locationRepo.notifyPermissionChanged()
    }

    fun notifyPermissionsResumed() {
        val locPerm = locationRepo.hasLocationPermission()
        if (hasLocationPermissionState.value != locPerm) {
            hasLocationPermissionState.value = locPerm
            locationRepo.notifyPermissionChanged()
        }
        isDefaultHomeLauncherState.value = appsRepo.isDefaultHomeLauncher()
        musicRepo.refreshIfNeeded()
    }

    fun updateSettings(transform: (ButcherSettings) -> ButcherSettings) {
        viewModelScope.launch {
            val prevProvider = latestSettingsState.value.weatherProvider
            val updated = settingsRepo.update(transform)
            latestSettingsState.value = updated
            if (updated.weatherProvider != prevProvider && networkState.value.online) {
                speedTelemetryState.value.location?.let { fix ->
                    triggerWeatherRefresh(
                        lat = fix.latitude,
                        lon = fix.longitude,
                        allowHeavy = !networkState.value.metered || updated.allowMeteredDownloads,
                        force = true,
                        providerOverride = updated.weatherProvider,
                    )
                }
            }
        }
    }

    fun toggleHiddenPackage(packageName: String) {
        updateSettings { current ->
            val next =
                if (packageName in current.hiddenPackages) {
                    current.hiddenPackages - packageName
                } else {
                    current.hiddenPackages + packageName
                }
            current.copy(hiddenPackages = next)
        }
    }

    fun toggleDrawerPin(packageName: String) {
        updateSettings { current ->
            val next =
                if (packageName in current.drawerPinnedPackages) {
                    current.drawerPinnedPackages - packageName
                } else {
                    current.drawerPinnedPackages + packageName
                }
            current.copy(drawerPinnedPackages = next)
        }
    }

    fun completeOnboarding() {
        firstLaunchEvaluated.set(true)
        showFirstLaunchOnboardingState.value = false
        settingsRepo.markFirstLaunchCompleted()
        updateSettings { it.copy(onboardingCompleted = true) }
    }

    fun resetTrip() {
        lastTripFix = null
        parkTripSummaryState.value = null
        tripSessionTracker.reset()
        tripStatsState.value = TripStats(startedAtElapsedMs = SystemClock.elapsedRealtime())
    }

    fun dismissParkTripSummary() {
        parkTripSummaryState.value = null
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            settingsRepo.resetAll()
        }
    }

    fun reorderDock(orderedIds: List<String>) {
        viewModelScope.launch {
            dockStore.saveOrder(orderedIds)
        }
    }

    fun resetDock() {
        viewModelScope.launch {
            dockStore.resetDefaults()
            val updated =
                settingsRepo.update { current ->
                    current.copy(
                        dockMusicPackage = "",
                        dockNavPackage = "",
                        dockBrowserPackage = "",
                        dockPhonePackage = "",
                        dockVoicePackage = "",
                        dockVideoPackage = "",
                        dockVehiclePackage = "",
                    )
                }
            latestSettingsState.value = updated
        }
    }

    fun cacheGccCountry(region: GccRegion) {
        mapCacheManager.cacheGccCountry(BuildConfig.MAP_TILE_HOST, region)
    }

    fun refreshWeatherNow() {
        val fix = speedTelemetryState.value.location ?: return
        val net = connectivity.statusNow()
        networkState.value = net
        if (!net.online) return
        if (!weatherRefreshInFlight.compareAndSet(false, true)) return
        isWeatherRefreshingState.value = true
        viewModelScope.launch {
            try {
                val nowMs = TrustedClock.nowEpochMs()
                weatherRepo
                    .refreshIfDue(
                        lat = fix.latitude,
                        lon = fix.longitude,
                        online = true,
                        provider = latestSettingsState.value.weatherProvider,
                        metered = false,
                        force = true,
                        nowEpochMs = nowMs,
                    )?.let {
                        weatherState.value = it
                        weatherForecastState.value = weatherRepo.currentOfflineForecastSummary(nowMs)
                    }
            } finally {
                weatherRefreshInFlight.set(false)
                isWeatherRefreshingState.value = false
            }
        }
    }

    fun updateAllNow() {
        val net = connectivity.statusNow()
        networkState.value = net
        if (!net.online) {
            mapCacheManager.reportSpeedLimitError("No internet connection. Existing offline cache kept intact.")
            return
        }
        mapCacheManager.autoUpdateIfNeeded(
            tileHost = BuildConfig.MAP_TILE_HOST,
            allowHeavyDownloads = true,
            force = true,
        )
        speedTelemetryState.value.location?.let { fix ->
            triggerWeatherRefresh(
                lat = fix.latitude,
                lon = fix.longitude,
                allowHeavy = true,
                force = true,
            )
        }
        lastAutoSyncState.value =
            AutoSyncStatus(
                syncedAtEpochMs = TrustedClock.nowEpochMs(),
                viaWifi = net.isUnmeteredWifi,
            )
    }

    fun cancelMapCache() {
        mapCacheManager.cancel()
    }

    fun clearMapCache() {
        mapCacheManager.clear()
    }

    fun launchApp(app: AppEntry) {
        appsRepo.launch(app)
    }

    fun openAppInfo(packageName: String) {
        appsRepo.openAppInfo(packageName)
    }

    fun openSelfAppInfo() {
        appsRepo.openSelfAppInfo()
    }

    fun uninstallApp(packageName: String) {
        appsRepo.uninstallApp(packageName)
    }

    fun openHomeLauncherSettings() {
        appsRepo.openHomeLauncherSettings()
    }

    fun launchDockShortcut(kind: DockShortcutKind) {
        val settings = latestSettingsState.value
        val overridePkg =
            when (kind) {
                DockShortcutKind.PHONE -> settings.dockPhonePackage
                DockShortcutKind.VOICE -> settings.dockVoicePackage
                DockShortcutKind.VIDEO -> settings.dockVideoPackage
                DockShortcutKind.VEHICLE -> settings.dockVehiclePackage
            }
        appsRepo.launchDockShortcut(kind, overridePackage = overridePkg)
    }
}

private data class WeatherUiBundle(
    val weather: WeatherSnapshot?,
    val forecast: WeatherForecastSummary?,
    val isRefreshing: Boolean,
)

private data class CoreBundle(
    val settings: ButcherSettings,
    val speedTelemetry: SpeedTelemetry,
    val weatherUi: WeatherUiBundle,
    val tripUi: TripUiBundle,
    val showFirstLaunchOnboarding: Boolean,
)

internal fun shouldShowFirstLaunchOnboarding(
    firstLaunchLatchCompleted: Boolean,
    persistedOnboardingCompleted: Boolean,
): Boolean = !firstLaunchLatchCompleted && !persistedOnboardingCompleted

/**
 * Smoothly pulls the camera zoom back at highway speeds (40–120 km/h) so exits and merges
 * stay visible ahead of the vehicle, quantized to 0.1 steps to prevent micro-jitter.
 */
internal fun effectiveSpeedAdaptiveZoom(
    baseZoom: Float,
    speedMps: Float,
    autoZoomEnabled: Boolean,
): Float {
    val clampedBase = (if (baseZoom.isFinite()) baseZoom else 17.0f).coerceIn(12f, 18.5f)
    if (!autoZoomEnabled || !speedMps.isFinite() || speedMps <= 0f) return clampedBase
    val speedKmh = speedMps * 3.6f
    val progress = ((speedKmh - 40f) / 80f).coerceIn(0f, 1f)
    val rawZoom = (clampedBase - progress * 1.6f).coerceIn(12f, 18.5f)
    return (rawZoom * 10f).roundToInt() / 10f
}

/**
 * Gently eases high 3D pitch (e.g. 55° -> 46°) at highway speeds (95–135 km/h) for clearer
 * long-range visibility without losing the 3D cockpit perspective.
 */
internal fun effectiveHighwayPitchDeg(
    baseTiltDeg: Float,
    speedMps: Float,
    adaptiveEnabled: Boolean,
): Float {
    val clampedBase = (if (baseTiltDeg.isFinite()) baseTiltDeg else 55f).coerceIn(0f, 60f)
    if (!adaptiveEnabled || !speedMps.isFinite() || speedMps <= 0f || clampedBase < 48f) {
        return clampedBase
    }
    val speedKmh = speedMps * 3.6f
    val progress = ((speedKmh - 95f) / 40f).coerceIn(0f, 1f)
    val rawTilt = (clampedBase - progress * 9f).coerceAtLeast(44f)
    return (rawTilt * 2f).roundToInt() / 2f
}

/**
 * Asymmetric anti-"breathing" filter for speed-adaptive zoom: zooms out promptly on acceleration
 * for forward look-ahead, but holds for [holdInMs] before zooming back in on brief braking.
 */
internal class SpeedAdaptiveZoomController(
    private val holdInMs: Long = AUTO_ZOOM_HOLD_IN_MS,
) {
    private var currentZoom: Float = Float.NaN
    private var zoomInHoldStartMs: Long = 0L

    fun update(
        targetZoom: Float,
        nowElapsedMs: Long,
    ): Float {
        if (currentZoom.isNaN()) {
            currentZoom = targetZoom
            zoomInHoldStartMs = 0L
            return currentZoom
        }
        return when {
            targetZoom < currentZoom -> {
                currentZoom = targetZoom
                zoomInHoldStartMs = 0L
                currentZoom
            }

            targetZoom > currentZoom -> {
                if (zoomInHoldStartMs == 0L) {
                    zoomInHoldStartMs = nowElapsedMs
                    currentZoom
                } else if (nowElapsedMs - zoomInHoldStartMs >= holdInMs) {
                    currentZoom = targetZoom
                    zoomInHoldStartMs = 0L
                    currentZoom
                } else {
                    currentZoom
                }
            }

            else -> {
                zoomInHoldStartMs = 0L
                currentZoom
            }
        }
    }

    fun remainingHoldMs(nowElapsedMs: Long): Long {
        if (zoomInHoldStartMs == 0L) return 0L
        return (holdInMs - (nowElapsedMs - zoomInHoldStartMs)).coerceAtLeast(0L)
    }

    fun reset(zoom: Float) {
        currentZoom = zoom
        zoomInHoldStartMs = 0L
    }
}

internal data class TripTransition(
    val autoResetTrip: Boolean = false,
    val completedSummary: CompletedTripSummary? = null,
)

/**
 * Detects fresh drives after [autoResetIdleMs] parked (15 min default) and emits a one-shot
 * parked trip summary after [parkSummaryIdleMs] stationary once a meaningful drive completes.
 */
internal class TripSessionTracker(
    private val autoResetIdleMs: Long = TRIP_AUTO_RESET_IDLE_MS,
    private val parkSummaryIdleMs: Long = PARK_SUMMARY_IDLE_MS,
    private val minDistanceMeters: Double = PARK_SUMMARY_MIN_DISTANCE_M,
    private val minDurationMs: Long = PARK_SUMMARY_MIN_DURATION_MS,
) {
    private var lastMovingElapsedMs: Long = 0L
    private var driveStartedElapsedMs: Long = 0L
    private var summaryEmittedForDrive: Boolean = false

    fun onSample(
        speedMps: Float,
        nowElapsedMs: Long,
        currentStats: TripStats,
    ): TripTransition {
        val moving = speedMps.isFinite() && speedMps >= TRIP_MOVING_THRESHOLD_MPS
        if (moving) {
            val wasLongIdle = lastMovingElapsedMs > 0L && nowElapsedMs - lastMovingElapsedMs >= autoResetIdleMs
            if (wasLongIdle || driveStartedElapsedMs == 0L) {
                driveStartedElapsedMs = nowElapsedMs
            }
            lastMovingElapsedMs = nowElapsedMs
            summaryEmittedForDrive = false
            return TripTransition(autoResetTrip = wasLongIdle)
        }
        if (lastMovingElapsedMs == 0L || summaryEmittedForDrive) {
            return TripTransition()
        }
        if (nowElapsedMs - lastMovingElapsedMs < parkSummaryIdleMs) {
            return TripTransition()
        }
        val startMs = if (driveStartedElapsedMs > 0L) driveStartedElapsedMs else currentStats.startedAtElapsedMs
        val durationMs = (lastMovingElapsedMs - startMs).coerceAtLeast(0L)
        if (currentStats.distanceMeters < minDistanceMeters || durationMs < minDurationMs) {
            return TripTransition()
        }
        summaryEmittedForDrive = true
        val avgMps = (currentStats.distanceMeters / (durationMs / 1_000.0)).toFloat().coerceAtLeast(0f)
        return TripTransition(
            completedSummary =
                CompletedTripSummary(
                    distanceMeters = currentStats.distanceMeters,
                    durationMs = durationMs,
                    avgSpeedMps = avgMps,
                    maxSpeedMps = currentStats.maxSpeedMps,
                    completedAtElapsedMs = nowElapsedMs,
                ),
        )
    }

    fun reset() {
        lastMovingElapsedMs = 0L
        driveStartedElapsedMs = 0L
        summaryEmittedForDrive = false
    }
}
