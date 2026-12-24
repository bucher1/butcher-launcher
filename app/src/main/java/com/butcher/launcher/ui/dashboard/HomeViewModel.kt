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
import com.butcher.launcher.core.common.kmhToDisplayLimit
import com.butcher.launcher.core.common.mpsToDisplaySpeed
import com.butcher.launcher.core.location.LocationRepository
import com.butcher.launcher.core.location.SpeedSmoother
import com.butcher.launcher.core.map.OfflineMapCacheManager
import com.butcher.launcher.core.map.OfflineMapCacheState
import com.butcher.launcher.core.music.MusicSessionRepository
import com.butcher.launcher.core.music.MusicState
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ButcherSettingsRepository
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

private const val STALE_SPEED_TIMEOUT_MS = 5_000L
private const val STALE_SPEED_CHECK_MS = 1_500L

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
    private val onlineState = MutableStateFlow(connectivity.isOnlineNow())
    private val hasLocationPermissionState = MutableStateFlow(locationRepo.hasLocationPermission())

    private val clockTickFlow =
        flow {
            while (true) {
                val now = System.currentTimeMillis()
                emit(now)
                // Re-resolve the closest hourly slot from the 7-day offline weather cache,
                // and trigger a throttled online refresh while parked with internet.
                weatherRepo.currentOfflineSnapshot(now)?.let { weatherState.value = it }
                if (isForeground.value && onlineState.value) {
                    speedTelemetryState.value.location?.let { fix ->
                        weatherRepo.refreshIfDue(fix.latitude, fix.longitude, online = true)?.let {
                            weatherState.value = it
                        }
                    }
                }
                delay(15_000L)
            }
        }

    init {
        viewModelScope.launch {
            weatherState.value = weatherRepo.currentOfflineSnapshot()
        }
        // Gate connectivity & GPS strictly on foreground visibility so a backgrounded HOME
        // activity never drains power or polls 500 ms GPS while parked or in another app.
        viewModelScope.launch {
            isForeground
                .flatMapLatest { active -> if (active) connectivity.onlineFlow() else emptyFlow() }
                .collect { isOnline ->
                    onlineState.value = isOnline
                    if (isOnline) {
                        mapCacheManager.autoUpdateIfNeeded(BuildConfig.MAP_TILE_HOST)
                        speedTelemetryState.value.location?.let { fix ->
                            weatherRepo.refreshIfDue(fix.latitude, fix.longitude, online = true)?.let {
                                weatherState.value = it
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
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val (smoothedMps, limitKmh) =
                        withContext(Dispatchers.Default) {
                            val smoothed =
                                if (fix != null && fix.hasSpeed()) {
                                    speedSmoother.update(fix.speed)
                                } else {
                                    speedSmoother.update(0f)
                                }
                            val limit =
                                if (fix != null) {
                                    mapCacheManager.speedLimits.lookupSpeedLimitKmh(
                                        latitude = fix.latitude,
                                        longitude = fix.longitude,
                                        bearingDeg = if (fix.hasBearing()) fix.bearing else null,
                                    )
                                } else {
                                    null
                                }
                            smoothed to limit
                        }
                    speedTelemetryState.value =
                        SpeedTelemetry(
                            location = fix,
                            smoothedMps = smoothedMps,
                            rawSpeedLimitKmh = limitKmh,
                            fixElapsedMs = if (fix != null && fix.hasSpeed()) nowElapsed else 0L,
                        )
                    if (fix != null) {
                        if (onlineState.value) {
                            mapCacheManager.ensureSpeedLimitsAroundOnce(fix.latitude, fix.longitude)
                        }
                        weatherRepo
                            .refreshIfDue(fix.latitude, fix.longitude, online = onlineState.value)
                            ?.let { weatherState.value = it }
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

    private val coreTelemetryFlow =
        combine(
            settingsRepo.settingsFlow,
            speedTelemetryState,
            weatherState,
            onlineState,
            clockTickFlow,
        ) { settings, speedTelemetry, weather, online, nowMs ->
            TelemetryBundle(settings, speedTelemetry, weather, online, nowMs)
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
                online = telemetry.online,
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
            settingsRepo.update(transform)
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
    val online: Boolean,
    val nowEpochMs: Long,
)
