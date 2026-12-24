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

    private var activeJob: Job? = null
    private val autoUpdateInFlight = AtomicBoolean(false)
    private val speedLimitAutoFetchAttempted = AtomicBoolean(false)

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
        startPrefetch(tileHost = tileHost, bounds = BahrainBounds, target = MapCacheTarget.BAHRAIN)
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
        )
    }

    fun refreshSpeedLimitsAround(
        lat: Double,
        lon: Double,
        radiusKm: Double = DEFAULT_AREA_RADIUS_KM,
    ) {
        scope.launch {
            val ok = speedLimits.refreshBounds(boundsAround(lat, lon, radiusKm))
            if (ok) {
                mutableState.update { it.copy(speedLimitsLoaded = true) }
            }
        }
    }

    fun ensureSpeedLimitsAroundOnce(
        lat: Double,
        lon: Double,
        radiusKm: Double = DEFAULT_AREA_RADIUS_KM,
    ) {
        if (speedLimits.hasData()) return
        if (!speedLimitAutoFetchAttempted.compareAndSet(false, true)) return
        refreshSpeedLimitsAround(lat, lon, radiusKm)
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        mutableState.update { it.copy(cachingTarget = null, progress = null) }
    }

    fun clear() {
        cancel()
        scope.launch {
            val empty = cache.clear()
            speedLimits.clear()
            speedLimitAutoFetchAttempted.set(false)
            mutableState.update {
                it.copy(
                    stats = empty,
                    lastError = null,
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
                        speedLimits.refreshBounds(BahrainBounds)
                    }
                    cache.writeMetadata(meta.copy(lastCheckedEpochMs = now))
                    mutableState.update { it.copy(speedLimitsLoaded = speedLimits.hasData()) }
                    return@launch
                }

                mutableState.update { it.copy(autoUpdating = true) }
                var committedTemplate: String? = null
                if (meta.bahrainCached) {
                    val (_, template) =
                        cache.prefetchBounds(
                            tileHost = normalizedHost,
                            bounds = BahrainBounds,
                            remotePlanet = remote,
                        )
                    if (template != null) committedTemplate = template
                    speedLimits.refreshBounds(BahrainBounds)
                }
                meta.customBounds?.let { custom ->
                    val (_, template) =
                        cache.prefetchBounds(
                            tileHost = normalizedHost,
                            bounds = custom,
                            remotePlanet = remote,
                        )
                    if (template != null) committedTemplate = template
                    speedLimits.refreshBounds(custom)
                }

                val finishedAt = System.currentTimeMillis()
                val updatedMeta =
                    if (committedTemplate != null) {
                        meta.copy(
                            tileHost = normalizedHost,
                            tileTemplate = committedTemplate,
                            lastCheckedEpochMs = finishedAt,
                            lastUpdatedEpochMs = finishedAt,
                        )
                    } else {
                        meta.copy(lastCheckedEpochMs = finishedAt)
                    }
                cache.writeMetadata(updatedMeta)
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
        activeJob =
            scope.launch {
                try {
                    val (result, committedTemplate) =
                        cache.prefetchBounds(tileHost = normalizedHost, bounds = bounds) { progress ->
                            mutableState.update { it.copy(progress = progress) }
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
                    if (committedTemplate != null) {
                        cache.writeMetadata(updatedMeta)
                        speedLimits.refreshBounds(bounds)
                    }
                    val stats = cache.stats()
                    mutableState.update {
                        it.copy(
                            stats = stats,
                            cachingTarget = null,
                            progress = null,
                            bahrainCached = updatedMeta.bahrainCached,
                            speedLimitsLoaded = speedLimits.hasData(),
                            lastUpdatedEpochMs = updatedMeta.lastUpdatedEpochMs,
                            lastError =
                                if (result.total == 0 || committedTemplate == null) {
                                    "Could not download map tiles. Check internet connection."
                                } else {
                                    null
                                },
                        )
                    }
                } catch (e: CancellationException) {
                    val stats = cache.stats()
                    mutableState.update {
                        it.copy(stats = stats, cachingTarget = null, progress = null)
                    }
                    throw e
                }
            }
    }

    companion object {
        private val holder = ProcessSingleton(::OfflineMapCacheManager)

        fun get(context: Context): OfflineMapCacheManager = holder.get(context)
    }
}
