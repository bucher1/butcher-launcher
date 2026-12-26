package com.butcher.launcher.ui.dashboard

import android.app.Application
import android.location.Location
import android.os.SystemClock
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
import com.butcher.launcher.core.common.kmhToDisplayLimit
import com.butcher.launcher.core.common.mpsToDisplaySpeed
import com.butcher.launcher.core.location.LocationRepository
import com.butcher.launcher.core.location.SpeedSmoother
import com.butcher.launcher.core.map.GccRegion
import com.butcher.launcher.core.map.OfflineMapCacheManager
import com.butcher.launcher.core.map.OfflineMapCacheState
import com.butcher.launcher.core.music.MusicSessionRepository
import com.butcher.launcher.core.music.MusicState
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ButcherSettingsRepository
import com.butcher.launcher.core.settings.SavedLocation
import com.butcher.launcher.core.weather.WeatherForecastSummary
import com.butcher.launcher.core.weather.WeatherRepository
import com.butcher.launcher.core.weather.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

private const val STALE_SPEED_TIMEOUT_MS = 2_500L
private const val STALE_SPEED_CHECK_MS = 1_500L
private const val SAVE_LOCATION_DELTA_DEG = 0.0005
private const val MIN_TRIP_STEP_METERS = 1.5f
private const val MAX_TRIP_STEP_METERS = 500f

internal data class TripStats(
    val distanceMeters: Double = 0.0,
    val startedAtElapsedMs: Long = 0L,
    val maxSpeedMps: Float = 0f,
)

internal data class DashboardUiState(
    val settings: ButcherSettings = ButcherSettings(),
    val location: Location? = null,
    val hasLocationPermission: Boolean = false,
    val isDefaultHomeLauncher: Boolean = false,
    val displaySpeed: Int = 0,
    val displaySpeedFloat: Float = 0f,
    val useMph: Boolean = false,
    val speedLimitDisplay: Int? = null,
    val weather: WeatherSnapshot? = null,
    val weatherForecast: WeatherForecastSummary? = null,
    val tripStats: TripStats = TripStats(),
    val music: MusicState = MusicState(),
    val installedApps: List<AppEntry> = emptyList(),
    val pinnedPackages: List<String> = emptyList(),
    val dockItems: List<DockItem> = emptyList(),
    val cacheState: OfflineMapCacheState = OfflineMapCacheState(),
    val online: Boolean = true,
    val metered: Boolean = false,
    val nowEpochMs: Long = System.currentTimeMillis(),
)

private data class SpeedTelemetry(
    val location: Location? = null,
    val smoothedMps: Float = 0f,
    val rawSpeedLimitKmh: Int? = null,
    val fixElapsedMs: Long = 0L,
)

private data class SpeedLookupResult(
    val fix: Location,
    val smoothedMps: Float,
    val limitKmh: Int?,
    val hasFreshSpeed: Boolean,
)

private data class AppsDockBundle(
    val installed: List<AppEntry>,
    val pinned: List<String>,
    val customOrder: List<String>,
)

private data class StatusClockBundle(
    val net: NetworkStatus,
    val nowMs: Long,
    val hasLocPerm: Boolean,
    val isDefaultHome: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeViewModel(
    application: Application,
) : AndroidViewModel(application) {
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
    private val speedTelemetryState = MutableStateFlow(SpeedTelemetry())
    private val tripStatsState = MutableStateFlow(TripStats(startedAtElapsedMs = SystemClock.elapsedRealtime()))
    private val networkState = MutableStateFlow(connectivity.statusNow())
    private val latestSettingsState = MutableStateFlow(ButcherSettings())
    private val hasLocationPermissionState = MutableStateFlow(locationRepo.hasLocationPermission())
    private val isDefaultHomeLauncherState = MutableStateFlow(appsRepo.isDefaultHomeLauncher())

    @Volatile
    private var lastSavedLat: Double = Double.NaN

    @Volatile
    private var lastSavedLon: Double = Double.NaN

    @Volatile
    private var lastTripFix: Location? = null

    private val weatherRefreshInFlight = AtomicBoolean(false)

    private val clockTickFlow =
        flow {
            while (true) {
                val now = System.currentTimeMillis()
                emit(now)
                refreshWeatherFromOfflineCache(now)
                val net = networkState.value
                if (isForeground.value && net.online) {
                    speedTelemetryState.value.location?.let { fix ->
                        triggerWeatherRefresh(
                            lat = fix.latitude,
                            lon = fix.longitude,
                            allowHeavy = !net.metered || latestSettingsState.value.allowMeteredDownloads,
                            nowMs = now,
                        )
                    }
                }
                delay(15_000L)
            }
        }

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { latestSettingsState.value = it }
        }
        viewModelScope.launch {
            weatherRepo.preload()
            refreshWeatherFromOfflineCache(System.currentTimeMillis())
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
                    if (net.online) {
                        viewModelScope.launch {
                            // Let the first UI frame and WebView settle before firing background network jobs.
                            delay(2_500L)
                            if (!isForeground.value || !networkState.value.online) return@launch
                            val allowHeavy = !net.metered || latestSettingsState.value.allowMeteredDownloads
                            if (allowHeavy) {
                                mapCacheManager.autoUpdateIfNeeded(
                                    tileHost = BuildConfig.MAP_TILE_HOST,
                                    allowHeavyDownloads = true,
                                )
                            }
                            speedTelemetryState.value.location?.let { fix ->
                                if (allowHeavy) {
                                    mapCacheManager.ensureSpeedLimitsAroundOnce(fix.latitude, fix.longitude)
                                }
                                triggerWeatherRefresh(
                                    lat = fix.latitude,
                                    lon = fix.longitude,
                                    allowHeavy = allowHeavy,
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
                        speedTelemetryState.value =
                            speedTelemetryState.value.copy(smoothedMps = 0f, fixElapsedMs = 0L)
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
                                    if (prevLoc != null && dtNanos in 400_000_000L..4_000_000_000L) {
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
                    updateTripStats(fix, smoothedMps)
                    speedTelemetryState.value =
                        SpeedTelemetry(
                            location = displayFix,
                            smoothedMps = smoothedMps,
                            rawSpeedLimitKmh = limitKmh,
                            fixElapsedMs = if (hasFreshSpeed) nowElapsed else prevTelemetry.fixElapsedMs,
                        )
                    persistLastLocationIfMoved(displayFix)
                    val net = networkState.value
                    if (net.online) {
                        val allowHeavy = !net.metered || latestSettingsState.value.allowMeteredDownloads
                        if (allowHeavy) {
                            mapCacheManager.ensureSpeedLimitsAroundOnce(fix.latitude, fix.longitude)
                        }
                        triggerWeatherRefresh(
                            lat = fix.latitude,
                            lon = fix.longitude,
                            allowHeavy = allowHeavy,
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
                    val current = speedTelemetryState.value
                    if (current.smoothedMps > 0f &&
                        current.fixElapsedMs > 0L &&
                        SystemClock.elapsedRealtime() - current.fixElapsedMs > STALE_SPEED_TIMEOUT_MS
                    ) {
                        speedSmoother.reset()
                        speedTelemetryState.value = current.copy(smoothedMps = 0f, fixElapsedMs = 0L)
                    }
                }
        }
    }

    private fun triggerWeatherRefresh(
        lat: Double,
        lon: Double,
        allowHeavy: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (!weatherRefreshInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                weatherRepo
                    .refreshIfDue(
                        lat = lat,
                        lon = lon,
                        online = true,
                        provider = latestSettingsState.value.weatherProvider,
                        metered = !allowHeavy,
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
    ) {
        val prev = lastTripFix
        var addedMeters = 0.0
        val accuracyOk = !fix.hasAccuracy() || fix.accuracy <= 50f
        if (prev != null && accuracyOk) {
            val step = prev.distanceTo(fix)
            if (step in MIN_TRIP_STEP_METERS..MAX_TRIP_STEP_METERS) {
                addedMeters = step.toDouble()
            }
        }
        if (accuracyOk) {
            lastTripFix = fix
        }
        val current = tripStatsState.value
        val nextMax = if (smoothedMps > current.maxSpeedMps) smoothedMps else current.maxSpeedMps
        if (addedMeters > 0.0 || nextMax != current.maxSpeedMps) {
            tripStatsState.value =
                current.copy(
                    distanceMeters = current.distanceMeters + addedMeters,
                    maxSpeedMps = nextMax,
                )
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

    private val coreTelemetryFlow =
        combine(
            settingsRepo.settingsFlow,
            speedTelemetryState,
            weatherState,
            weatherForecastState,
            tripStatsState,
        ) { settings, speedTelemetry, weather, forecast, trip ->
            CoreBundle(settings, speedTelemetry, weather, forecast, trip)
        }

    private val statusClockFlow =
        combine(
            networkState,
            clockTickFlow,
            hasLocationPermissionState,
            isDefaultHomeLauncherState,
        ) { net, nowMs, hasLocPerm, isDefaultHome ->
            StatusClockBundle(net, nowMs, hasLocPerm, isDefaultHome)
        }

    private val appsBundleFlow =
        combine(
            appsRepo.appsFlow(),
            dockStore.pinnedPackagesFlow,
            dockStore.dockOrderFlow,
        ) { installed, pinned, customOrder ->
            AppsDockBundle(installed = installed, pinned = pinned, customOrder = customOrder)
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
                    pinnedPackages = appsBundle.pinned,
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
                useMph = useMph,
                speedLimitDisplay = rawLimitKmh?.let { kmhToDisplayLimit(it, useMph) },
                weather = core.weather,
                weatherForecast = core.weatherForecast,
                tripStats = core.tripStats,
                music = music,
                installedApps = appsBundle.installed,
                pinnedPackages = appsBundle.pinned,
                dockItems = resolvedDockItems,
                cacheState = cacheState,
                online = status.net.online,
                metered = status.net.metered,
                nowEpochMs = status.nowMs,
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
        musicRepo.notifyPermissionChanged()
    }

    fun updateSettings(transform: (ButcherSettings) -> ButcherSettings) {
        viewModelScope.launch {
            val prevProvider = latestSettingsState.value.weatherProvider
            settingsRepo.update(transform)
            val updated = latestSettingsState.value
            if (updated.weatherProvider != prevProvider && networkState.value.online) {
                speedTelemetryState.value.location?.let { fix ->
                    weatherRepo
                        .refreshIfDue(
                            lat = fix.latitude,
                            lon = fix.longitude,
                            online = true,
                            provider = updated.weatherProvider,
                            metered = networkState.value.metered && !updated.allowMeteredDownloads,
                            force = true,
                        )?.let {
                            weatherState.value = it
                            weatherForecastState.value = weatherRepo.currentOfflineForecastSummary()
                        }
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
        updateSettings { it.copy(onboardingCompleted = true) }
    }

    fun resetTrip() {
        lastTripFix = null
        tripStatsState.value = TripStats(startedAtElapsedMs = SystemClock.elapsedRealtime())
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            settingsRepo.resetAll()
        }
    }

    fun toggleDockPin(packageName: String) {
        viewModelScope.launch {
            dockStore.togglePin(packageName, uiState.value.installedApps)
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
        }
    }

    fun cacheGccCountry(region: GccRegion) {
        mapCacheManager.cacheGccCountry(BuildConfig.MAP_TILE_HOST, region)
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
            viewModelScope.launch {
                weatherRepo
                    .refreshIfDue(
                        lat = fix.latitude,
                        lon = fix.longitude,
                        online = true,
                        provider = latestSettingsState.value.weatherProvider,
                        metered = false,
                        force = true,
                    )?.let {
                        weatherState.value = it
                        weatherForecastState.value = weatherRepo.currentOfflineForecastSummary()
                    }
            }
        }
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
        appsRepo.launchDockShortcut(kind)
    }
}

private data class CoreBundle(
    val settings: ButcherSettings,
    val speedTelemetry: SpeedTelemetry,
    val weather: WeatherSnapshot?,
    val weatherForecast: WeatherForecastSummary?,
    val tripStats: TripStats,
)
