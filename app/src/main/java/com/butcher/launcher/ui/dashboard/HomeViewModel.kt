package com.butcher.launcher.ui.dashboard

import android.app.Application
import android.location.Location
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    private val weatherState = MutableStateFlow<WeatherSnapshot?>(null)
    private val locationState = MutableStateFlow<Location?>(null)
    private val onlineState = MutableStateFlow(connectivity.isOnlineNow())

    private val clockTickFlow =
        flow {
            while (true) {
                val now = System.currentTimeMillis()
                emit(now)
                // Re-resolve the closest hourly slot from the 7-day offline weather cache.
                weatherRepo.currentOfflineSnapshot(now)?.let { weatherState.value = it }
                delay(15_000L)
            }
        }

    init {
        viewModelScope.launch {
            weatherState.value = weatherRepo.currentOfflineSnapshot()
        }
        viewModelScope.launch {
            connectivity.onlineFlow().collect { isOnline ->
                onlineState.value = isOnline
                if (isOnline) {
                    mapCacheManager.autoUpdateIfNeeded(BuildConfig.MAP_TILE_HOST)
                    locationState.value?.let { fix ->
                        weatherRepo.refreshIfDue(fix.latitude, fix.longitude, online = true)?.let {
                            weatherState.value = it
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            locationRepo.locationFlow().collect { fix ->
                locationState.value = fix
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
    }

    private val coreTelemetryFlow =
        combine(
            settingsRepo.settingsFlow,
            locationState,
            weatherState,
            onlineState,
            clockTickFlow,
        ) { settings, fix, weather, online, nowMs ->
            TelemetryBundle(settings, fix, weather, online, nowMs)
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
        ) { telemetry, music, appsPair, cacheState ->
            val (installed, pinned) = appsPair
            val fix = telemetry.location
            val useMph = telemetry.settings.resolveUseMph()
            val smoothedMps =
                if (fix != null && fix.hasSpeed()) {
                    speedSmoother.update(fix.speed)
                } else {
                    speedSmoother.update(0f)
                }
            val rawLimitKmh =
                if (fix != null && telemetry.settings.showSpeedLimit) {
                    mapCacheManager.speedLimits.lookupSpeedLimitKmh(
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        bearingDeg = if (fix.hasBearing()) fix.bearing else null,
                    )
                } else {
                    null
                }
            DashboardUiState(
                settings = telemetry.settings,
                location = fix,
                hasLocationPermission = locationRepo.hasLocationPermission(),
                displaySpeed = mpsToDisplaySpeed(smoothedMps, useMph),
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

    fun notifyLocationPermissionChanged() {
        locationRepo.notifyPermissionChanged()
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
        val fix = locationState.value ?: return
        mapCacheManager.cacheAround(
            tileHost = BuildConfig.MAP_TILE_HOST,
            lat = fix.latitude,
            lon = fix.longitude,
            radiusKm = radiusKm.toDouble(),
        )
    }

    fun refreshSpeedLimits(radiusKm: Int) {
        val fix = locationState.value
        if (fix != null) {
            mapCacheManager.refreshSpeedLimitsAround(fix.latitude, fix.longitude, radiusKm.toDouble())
        } else {
            mapCacheManager.refreshSpeedLimitsAround(26.0667, 50.5577, radiusKm.toDouble())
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
    val location: Location?,
    val weather: WeatherSnapshot?,
    val online: Boolean,
    val nowEpochMs: Long,
)
