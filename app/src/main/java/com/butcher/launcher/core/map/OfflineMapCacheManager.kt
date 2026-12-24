package com.butcher.launcher.core.map

import android.content.Context
import com.butcher.launcher.core.common.ProcessSingleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val CACHE_DIR_NAME = "offline_tile_cache"
private const val AUTO_SPEED_LIMIT_RADIUS_KM = 15.0
private const val AUTO_UPDATE_INTERVAL_HOURS = 24L
private val AUTO_UPDATE_INTERVAL_MS = TimeUnit.HOURS.toMillis(AUTO_UPDATE_INTERVAL_HOURS)

internal enum class MapCacheTarget {
    BAHRAIN,
    CURRENT_AREA,
}

internal data class OfflineMapCacheState(
    val stats: OfflineMapCacheStats = OfflineMapCacheStats(0, 0L),
    val cachingTarget: MapCacheTarget? = null,
    val progress: OfflineMapPrefetchProgress? = null,
    val lastError: String? = null,
    val autoUpdating: Boolean = false,
    val bahrainCached: Boolean = false,
    val speedLimitsLoaded: Boolean = false,
    val speedLimitRefreshing: Boolean = false,
    val speedLimitError: String? = null,
    val lastUpdatedEpochMs: Long = 0L,
) {
    val isCaching: Boolean get() = cachingTarget != null
    val completed: Int get() = progress?.completed ?: 0
    val total: Int get() = progress?.total ?: 0
}

internal class OfflineMapCacheManager private constructor(
    context: Context,
) {
    val cache = OfflineMapTileCache(File(context.applicationContext.filesDir, CACHE_DIR_NAME))
    val speedLimits = OfflineSpeedLimitStore.get(context)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(OfflineMapCacheState())
    val state: StateFlow<OfflineMapCacheState> = mutableState.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var autoUpdateJob: Job? = null

    @Volatile
    private var speedLimitJob: Job? = null

    private val autoUpdateInFlight = AtomicBoolean(false)
    private val speedLimitAutoFetchInFlight = AtomicBoolean(false)

    init {
        refreshStats()
    }

    fun refreshStats() {
        scope.launch {
            val stats = cache.stats()
            val meta = cache.readMetadata()
            val hasSpeed = speedLimits.hasData()
            mutableState.update {
                it.copy(
                    stats = stats,
                    bahrainCached = meta.bahrainCached,
                    speedLimitsLoaded = hasSpeed,
                    lastUpdatedEpochMs = meta.lastUpdatedEpochMs,
                )
            }
        }
    }

    fun cacheBahrain(tileHost: String) {
        startPrefetch(
            tileHost = tileHost,
            bounds = BahrainBounds,
            target = MapCacheTarget.BAHRAIN,
            regionKey = REGION_BAHRAIN,
        )
    }

    fun cacheAround(
        tileHost: String,
        lat: Double,
        lon: Double,
        radiusKm: Double = DEFAULT_AREA_RADIUS_KM,
    ) {
        startPrefetch(
            tileHost = tileHost,
            bounds = boundsAround(lat = lat, lon = lon, radiusKm = radiusKm),
            target = MapCacheTarget.CURRENT_AREA,
            regionKey = REGION_CUSTOM,
        )
    }

    fun refreshSpeedLimitsAround(
        lat: Double,
        lon: Double,
        radiusKm: Double = DEFAULT_AREA_RADIUS_KM,
    ) {
        speedLimitJob?.cancel()
        mutableState.update { it.copy(speedLimitRefreshing = true, speedLimitError = null) }
        speedLimitJob =
            scope.launch {
                val ok =
                    speedLimits.refreshBounds(
                        bounds = boundsAround(lat, lon, radiusKm),
                        regionKey = REGION_CUSTOM,
                    )
                mutableState.update {
                    it.copy(
                        speedLimitRefreshing = false,
                        speedLimitsLoaded = it.speedLimitsLoaded || ok,
                        speedLimitError =
                            if (ok) {
                                null
                            } else {
                                "Could not fetch road speed limits. Try a smaller radius or retry online."
                            },
                    )
                }
            }
    }

    fun reportSpeedLimitError(message: String) {
        mutableState.update { it.copy(speedLimitError = message) }
    }

    fun ensureSpeedLimitsAroundOnce(
        lat: Double,
        lon: Double,
        radiusKm: Double = AUTO_SPEED_LIMIT_RADIUS_KM,
    ) {
        if (speedLimits.hasDataNear(lat, lon)) return
        if (!speedLimitAutoFetchInFlight.compareAndSet(false, true)) return
        speedLimitJob =
            scope.launch {
                try {
                    val ok =
                        speedLimits.refreshBounds(
                            bounds = boundsAround(lat, lon, radiusKm),
                            regionKey = REGION_CUSTOM,
                        )
                    if (ok) {
                        mutableState.update { it.copy(speedLimitsLoaded = true) }
                    }
                } finally {
                    speedLimitAutoFetchInFlight.set(false)
                }
            }
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        mutableState.update { it.copy(cachingTarget = null, progress = null) }
    }

    fun clear() {
        cancel()
        autoUpdateJob?.cancel()
        autoUpdateJob = null
        speedLimitJob?.cancel()
        speedLimitJob = null
        scope.launch {
            val empty = cache.clear()
            speedLimits.clear()
            speedLimitAutoFetchInFlight.set(false)
            autoUpdateInFlight.set(false)
            mutableState.update {
                it.copy(
                    stats = empty,
                    lastError = null,
                    speedLimitError = null,
                    speedLimitRefreshing = false,
                    autoUpdating = false,
                    bahrainCached = false,
                    speedLimitsLoaded = false,
                    lastUpdatedEpochMs = 0L,
                )
            }
        }
    }

    fun autoUpdateIfNeeded(tileHost: String) {
        val normalizedHost = tileHost.trimEnd('/')
        if (normalizedHost.isBlank()) return
        if (activeJob?.isActive == true) return
        if (!autoUpdateInFlight.compareAndSet(false, true)) return

        autoUpdateJob =
            scope.launch {
                try {
                    val meta = cache.readMetadata()
                    if (!meta.hasCachedRegion) return@launch
                    val now = System.currentTimeMillis()
                    val recentlyChecked =
                        meta.tileHost == normalizedHost &&
                            meta.lastCheckedEpochMs > 0L &&
                            now - meta.lastCheckedEpochMs < AUTO_UPDATE_INTERVAL_MS
                    if (recentlyChecked) return@launch

                    val remote = cache.fetchRemotePlanetOrNull(normalizedHost) ?: return@launch
                    if (remote.tileTemplate == meta.tileTemplate && meta.tileHost == normalizedHost) {
                        if (meta.bahrainCached && !speedLimits.hasData()) {
                            speedLimits.refreshBounds(BahrainBounds, regionKey = REGION_BAHRAIN)
                        }
                        cache.writeMetadata(meta.copy(lastCheckedEpochMs = now))
                        mutableState.update { it.copy(speedLimitsLoaded = speedLimits.hasData()) }
                        return@launch
                    }

                    mutableState.update { it.copy(autoUpdating = true) }
                    var committedTemplate: String? = null
                    var allRegionsSucceeded = true
                    if (meta.bahrainCached) {
                        val (_, template) =
                            cache.prefetchBounds(
                                tileHost = normalizedHost,
                                bounds = BahrainBounds,
                                remotePlanet = remote,
                            )
                        if (template != null) {
                            committedTemplate = template
                            speedLimits.refreshBounds(BahrainBounds, regionKey = REGION_BAHRAIN)
                        } else {
                            allRegionsSucceeded = false
                        }
                    }
                    meta.customBounds?.let { custom ->
                        val (_, template) =
                            cache.prefetchBounds(
                                tileHost = normalizedHost,
                                bounds = custom,
                                remotePlanet = remote,
                            )
                        if (template != null) {
                            committedTemplate = template
                            speedLimits.refreshBounds(custom, regionKey = REGION_CUSTOM)
                        } else {
                            allRegionsSucceeded = false
                        }
                    }

                    val finishedAt = System.currentTimeMillis()
                    val updatedMeta =
                        if (committedTemplate != null && allRegionsSucceeded) {
                            meta.copy(
                                tileHost = normalizedHost,
                                tileTemplate = committedTemplate,
                                lastCheckedEpochMs = finishedAt,
                                lastUpdatedEpochMs = finishedAt,
                            )
                        } else {
                            meta
                        }
                    if (updatedMeta != meta) {
                        cache.writeMetadata(updatedMeta)
                    }
                    val stats = cache.stats()
                    mutableState.update {
                        it.copy(
                            stats = stats,
                            autoUpdating = false,
                            bahrainCached = updatedMeta.bahrainCached,
                            speedLimitsLoaded = speedLimits.hasData(),
                            lastUpdatedEpochMs = updatedMeta.lastUpdatedEpochMs,
                        )
                    }
                } catch (e: CancellationException) {
                    mutableState.update { it.copy(autoUpdating = false) }
                    throw e
                } catch (_: Exception) {
                    mutableState.update { it.copy(autoUpdating = false) }
                } finally {
                    autoUpdateInFlight.set(false)
                }
            }
    }

    private fun startPrefetch(
        tileHost: String,
        bounds: GeoBounds,
        target: MapCacheTarget,
        regionKey: String,
    ) {
        activeJob?.cancel()
        val normalizedHost = tileHost.trimEnd('/')
        mutableState.update {
            it.copy(
                cachingTarget = target,
                progress = OfflineMapPrefetchProgress(0, 0, 0, 0, 0),
                lastError = null,
            )
        }
        lateinit var launchedJob: Job
        launchedJob =
            scope.launch {
                try {
                    val (result, committedTemplate) =
                        cache.prefetchBounds(tileHost = normalizedHost, bounds = bounds) { progress ->
                            if (activeJob === launchedJob) {
                                mutableState.update { it.copy(progress = progress) }
                            }
                        }
                    val now = System.currentTimeMillis()
                    val existingMeta = cache.readMetadata()
                    val updatedMeta =
                        if (committedTemplate != null) {
                            existingMeta.copy(
                                tileHost = normalizedHost,
                                tileTemplate = committedTemplate,
                                bahrainCached = existingMeta.bahrainCached || target == MapCacheTarget.BAHRAIN,
                                customBounds =
                                    if (target == MapCacheTarget.CURRENT_AREA) bounds else existingMeta.customBounds,
                                lastCheckedEpochMs = now,
                                lastUpdatedEpochMs = now,
                            )
                        } else {
                            existingMeta
                        }
                    var speedLimitOk = true
                    if (committedTemplate != null) {
                        cache.writeMetadata(updatedMeta)
                        speedLimitOk = speedLimits.refreshBounds(bounds, regionKey = regionKey)
                    }
                    val stats = cache.stats()
                    if (activeJob === launchedJob) {
                        mutableState.update {
                            it.copy(
                                stats = stats,
                                cachingTarget = null,
                                progress = null,
                                bahrainCached = updatedMeta.bahrainCached,
                                speedLimitsLoaded = speedLimits.hasData(),
                                speedLimitError =
                                    if (committedTemplate != null && !speedLimitOk) {
                                        "Map tiles cached, but speed limits could not be fetched."
                                    } else {
                                        null
                                    },
                                lastUpdatedEpochMs = updatedMeta.lastUpdatedEpochMs,
                                lastError =
                                    if (result.total == 0 || committedTemplate == null) {
                                        "Could not download map tiles. Check internet connection."
                                    } else {
                                        null
                                    },
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    if (activeJob === launchedJob) {
                        val stats = cache.stats()
                        mutableState.update {
                            it.copy(stats = stats, cachingTarget = null, progress = null)
                        }
                    }
                    throw e
                } catch (_: Exception) {
                    if (activeJob === launchedJob) {
                        val stats = cache.stats()
                        mutableState.update {
                            it.copy(
                                stats = stats,
                                cachingTarget = null,
                                progress = null,
                                lastError = "Could not download map tiles. Check internet connection.",
                            )
                        }
                    }
                }
            }
        activeJob = launchedJob
    }

    companion object {
        private val holder = ProcessSingleton(::OfflineMapCacheManager)

        fun get(context: Context): OfflineMapCacheManager = holder.get(context)
    }
}
