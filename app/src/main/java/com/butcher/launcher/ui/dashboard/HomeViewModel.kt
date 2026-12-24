package com.butcher.launcher.ui.dashboard

import android.app.Application
import android.location.Location
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.butcher.launcher.BuildConfig
import com.butcher.launcher.core.apps.AppEntry
import com.butcher.launcher.core.apps.AppsRepository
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
import kotlin.math.abs

private const val STALE_SPEED_TIMEOUT_MS = 5_000L
private const val STALE_SPEED_CHECK_MS = 1_500L
private const val SAVE_LOCATION_DELTA_DEG = 0.0005

internal data class DashboardUiState(
    val settings: ButcherSettings = ButcherSettings(),
    val location: Location? = null,
    val hasLocationPermission: Boolean = false,
    val displaySpeed: Int = 0,
    val useMph: Boolean = false,
    val speedLimitDisplay: Int? = null,
    val weather: WeatherSnapshot? = null,
    val music: MusicState = MusicState(),
    val installedApps: List<AppEntry> = emptyList(),
    val pinnedPackages: List<String> = emptyList(),
    val dockApps: List<AppEntry> = emptyList(),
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
    private val speedTelemetryState = MutableStateFlow(SpeedTelemetry())
    private val networkState = MutableStateFlow(connectivity.statusNow())
    private val latestSettingsState = MutableStateFlow(ButcherSettings())
    private val hasLocationPermissionState = MutableStateFlow(locationRepo.hasLocationPermission())

    @Volatile
    private var lastSavedLat: Double = Double.NaN

    @Volatile
    private var lastSavedLon: Double = Double.NaN

    private val clockTickFlow =
        flow {
            while (true) {
                val now = System.currentTimeMillis()
                emit(now)
                // Re-resolve the closest hourly slot from the 7-day offline weather cache,
                // and trigger a throttled online refresh only when stale.
                weatherRepo.currentOfflineSnapshot(now)?.let { weatherState.value = it }
                val net = networkState.value
                if (isForeground.value && net.online) {
                    speedTelemetryState.value.location?.let { fix ->
                        weatherRepo
                            .refreshIfDue(
                                lat = fix.latitude,
                                lon = fix.longitude,
                                online = true,
                                provider = latestSettingsState.value.weatherProvider,
                                metered = net.metered,
                            )?.let { weatherState.value = it }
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
            weatherState.value = weatherRepo.currentOfflineSnapshot()
            // Restore last known map position immediately so returning from another app or
            // process recreation never jumps away from the user's road.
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
        // Gate connectivity & GPS strictly on foreground visibility so a backgrounded HOME
        // activity never drains power or polls 500 ms GPS while parked or in another app.
        viewModelScope.launch {
            isForeground
                .flatMapLatest { active -> if (active) connectivity.statusFlow() else emptyFlow() }
                .collect { net ->
                    networkState.value = net
                    if (net.online) {
                        // Only run heavy background map/speed-limit updates on unmetered Wi-Fi so
                        // mobile hotspots (e.g. YouTube streaming) are never drained.
                        if (!net.metered) {
                            mapCacheManager.autoUpdateIfNeeded(
                                tileHost = BuildConfig.MAP_TILE_HOST,
                                allowHeavyDownloads = true,
                            )
                        }
                        speedTelemetryState.value.location?.let { fix ->
                            if (!net.metered) {
                                mapCacheManager.ensureSpeedLimitsAroundOnce(fix.latitude, fix.longitude)
                            }
                            weatherRepo
                                .refreshIfDue(
                                    lat = fix.latitude,
                                    lon = fix.longitude,
                                    online = true,
                                    provider = latestSettingsState.value.weatherProvider,
                                    metered = net.metered,
                                )?.let { weatherState.value = it }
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
                    if (fix == null) {
                        // Preserve last known map position while waiting for the next GPS fix.
                        return@collect
                    }
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val (displayFix, smoothedMps, limitKmh) =
                        withContext(Dispatchers.Default) {
                            val smoothed =
                                if (fix.hasSpeed()) {
                                    speedSmoother.update(fix.speed)
                                } else {
                                    speedSmoother.update(0f)
                                }
                            val bearing = if (fix.hasBearing()) fix.bearing else null
                            val limit =
                                mapCacheManager.speedLimits.lookupSpeedLimitKmh(
                                    latitude = fix.latitude,
                                    longitude = fix.longitude,
                                    bearingDeg = bearing,
                                )
                            val snapped =
                                mapCacheManager.speedLimits
                                    .snapToNearestRoad(fix.latitude, fix.longitude, bearing)
                                    ?.let { (sLat, sLon) ->
                                        Location(fix).apply {
                                            latitude = sLat
                                            longitude = sLon
                                        }
                                    }
                                    ?: fix
                            Triple(snapped, smoothed, limit)
                        }
                    speedTelemetryState.value =
                        SpeedTelemetry(
                            location = displayFix,
                            smoothedMps = smoothedMps,
                            rawSpeedLimitKmh = limitKmh,
                            fixElapsedMs = if (fix.hasSpeed()) nowElapsed else 0L,
                        )
                    persistLastLocationIfMoved(displayFix)
                    val net = networkState.value
                    if (net.online) {
                        if (!net.metered) {
                            mapCacheManager.ensureSpeedLimitsAroundOnce(fix.latitude, fix.longitude)
                        }
                        weatherRepo
                            .refreshIfDue(
                                lat = fix.latitude,
                                lon = fix.longitude,
                                online = true,
                                provider = latestSettingsState.value.weatherProvider,
                                metered = net.metered,
                            )?.let { weatherState.value = it }
                    }
                }
        }
        // Decay speedometer to 0 if GPS stops delivering fixes (e.g. tunnel or signal loss).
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
            networkState,
            clockTickFlow,
        ) { settings, speedTelemetry, weather, net, nowMs ->
            TelemetryBundle(settings, speedTelemetry, weather, net, nowMs)
        }

    private val appsBundleFlow =
        combine(
            appsRepo.appsFlow(),
            dockStore.pinnedPackagesFlow,
        ) { installed, pinned ->
            installed to pinned
        }

    val uiState: StateFlow<DashboardUiState> =
        combine(
            coreTelemetryFlow,
            musicRepo.stateFlow(),
            appsBundleFlow,
            mapCacheManager.state,
            hasLocationPermissionState,
        ) { telemetry, music, appsPair, cacheState, hasLocPerm ->
            val (installed, pinned) = appsPair
            val speedData = telemetry.speedTelemetry
            val useMph = telemetry.settings.resolveUseMph()
            val rawLimitKmh =
                if (telemetry.settings.showSpeedLimit) speedData.rawSpeedLimitKmh else null
            DashboardUiState(
                settings = telemetry.settings,
                location = speedData.location,
                hasLocationPermission = hasLocPerm,
                displaySpeed = mpsToDisplaySpeed(speedData.smoothedMps, useMph),
                useMph = useMph,
                speedLimitDisplay = rawLimitKmh?.let { kmhToDisplayLimit(it, useMph) },
                weather = telemetry.weather,
                music = music,
                installedApps = installed,
                pinnedPackages = pinned,
                dockApps = dockStore.resolveDockApps(pinned, installed),
                cacheState = cacheState,
                online = telemetry.network.online,
                metered = telemetry.network.metered,
                nowEpochMs = telemetry.nowEpochMs,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DashboardUiState(hasLocationPermission = locationRepo.hasLocationPermission()),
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
                            metered = networkState.value.metered,
                            force = true,
                        )?.let { weatherState.value = it }
                }
            }
        }
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            settingsRepo.resetAll()
        }
    }

    fun toggleDockPin(packageName: String) {
        viewModelScope.launch {
            dockStore.togglePin(packageName)
        }
    }

    fun resetDock() {
        viewModelScope.launch {
            dockStore.resetDefaults()
        }
    }

    fun cacheBahrain() {
        mapCacheManager.cacheBahrain(BuildConfig.MAP_TILE_HOST)
    }

    fun cacheGccCountry(region: GccRegion) {
        mapCacheManager.cacheGccCountry(BuildConfig.MAP_TILE_HOST, region)
    }

    fun refreshGccSpeedLimits(region: GccRegion) {
        mapCacheManager.refreshGccSpeedLimits(region)
    }

    fun cacheCurrentArea(radiusKm: Int) {
        val fix = speedTelemetryState.value.location ?: return
        mapCacheManager.cacheAround(
            tileHost = BuildConfig.MAP_TILE_HOST,
            lat = fix.latitude,
            lon = fix.longitude,
            radiusKm = radiusKm.toDouble(),
        )
    }

    fun refreshSpeedLimits(radiusKm: Int) {
        val fix = speedTelemetryState.value.location
        if (fix != null) {
            mapCacheManager.refreshSpeedLimitsAround(fix.latitude, fix.longitude, radiusKm.toDouble())
        } else {
            mapCacheManager.reportSpeedLimitError("Waiting for a GPS fix to download local speed limits.")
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
        val fix = speedTelemetryState.value.location
        if (fix != null) {
            mapCacheManager.refreshSpeedLimitsAround(
                lat = fix.latitude,
                lon = fix.longitude,
                radiusKm = latestSettingsState.value.cacheRadiusKm.toDouble(),
            )
            viewModelScope.launch {
                weatherRepo
                    .refreshIfDue(
                        lat = fix.latitude,
                        lon = fix.longitude,
                        online = true,
                        provider = latestSettingsState.value.weatherProvider,
                        metered = false,
                        force = true,
                    )?.let { weatherState.value = it }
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
}

private data class TelemetryBundle(
    val settings: ButcherSettings,
    val speedTelemetry: SpeedTelemetry,
    val weather: WeatherSnapshot?,
    val network: NetworkStatus,
    val nowEpochMs: Long,
)
