package com.butcher.launcher.core.map

import android.content.Context
import android.os.SystemClock
import com.butcher.launcher.core.common.ProcessSingleton
import com.butcher.launcher.core.common.TrustedClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

private const val CACHE_DIR_NAME = "offline_tile_cache"
private const val AUTO_UPDATE_INTERVAL_HOURS = 24L
private val AUTO_UPDATE_INTERVAL_MS = TimeUnit.HOURS.toMillis(AUTO_UPDATE_INTERVAL_HOURS)
internal const val MAX_HOTSPOT_AUTO_UPDATE_MB = 500
internal const val SPEED_LIMIT_FAILURE_COOLDOWN_MS = 15L * 60_000L
private const val SPEED_LIMIT_RETRY_SHIFT_DEG = 0.15

internal fun shouldAttemptSpeedLimitAutoFetch(
    lat: Double,
    lon: Double,
    nowElapsedMs: Long,
    lastFailureElapsedMs: Long,
    lastFailureLat: Double,
    lastFailureLon: Double,
    cooldownMs: Long = SPEED_LIMIT_FAILURE_COOLDOWN_MS,
): Boolean {
    if (lastFailureElapsedMs <= 0L) return true
    if (lastFailureLat.isFinite() && lastFailureLon.isFinite()) {
        if (abs(lat - lastFailureLat) >= SPEED_LIMIT_RETRY_SHIFT_DEG ||
            abs(lon - lastFailureLon) >= SPEED_LIMIT_RETRY_SHIFT_DEG
        ) {
            return true
        }
    }
    return nowElapsedMs < lastFailureElapsedMs || nowElapsedMs - lastFailureElapsedMs >= cooldownMs
}

internal fun isWithinHotspotAutoUpdateBudget(
    estimatedMb: Int,
    maxAutoDownloadMb: Int?,
): Boolean = maxAutoDownloadMb == null || estimatedMb <= maxAutoDownloadMb

internal fun isAutoUpdateRecentlyChecked(
    lastCheckedEpochMs: Long,
    nowEpochMs: Long,
    intervalMs: Long = AUTO_UPDATE_INTERVAL_MS,
): Boolean =
    lastCheckedEpochMs > 0L &&
        nowEpochMs >= lastCheckedEpochMs &&
        nowEpochMs - lastCheckedEpochMs < intervalMs

internal enum class MapCacheTarget {
    BAHRAIN,
    GCC_COUNTRY,
    CURRENT_AREA,
}

private data class PendingPrefetch(
    val tileHost: String,
    val bounds: GeoBounds,
    val maxZoom: Int,
    val target: MapCacheTarget,
    val regionId: String?,
    val label: String,
)

internal data class OfflineMapCacheState(
    val stats: OfflineMapCacheStats = OfflineMapCacheStats(0, 0L),
    val maxCacheBytes: Long = MAX_CACHE_BYTES,
    val cachingTarget: MapCacheTarget? = null,
    val cachingLabel: String? = null,
    val cachingSpeedLimitsPhase: Boolean = false,
    val progress: OfflineMapPrefetchProgress? = null,
    val lastError: String? = null,
    val autoUpdating: Boolean = false,
    val bahrainCached: Boolean = false,
    val cachedGccRegions: Set<String> = emptySet(),
    val regionUpdatedEpochMs: Map<String, Long> = emptyMap(),
    val speedLimitsLoaded: Boolean = false,
    val speedLimitRefreshing: Boolean = false,
    val speedLimitError: String? = null,
    val lastUpdatedEpochMs: Long = 0L,
) {
    val isCaching: Boolean get() = cachingTarget != null
    val completed: Int get() = progress?.completed ?: 0
    val total: Int get() = progress?.total ?: 0
    val bytesProcessed: Long get() = progress?.bytesProcessed ?: 0L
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

    @Volatile
    private var interruptedPrefetch: PendingPrefetch? = null

    private val autoUpdateInFlight = AtomicBoolean(false)
    private val speedLimitAutoFetchInFlight = AtomicBoolean(false)

    @Volatile
    private var lastSpeedLimitFailureElapsedMs: Long = 0L

    @Volatile
    private var lastSpeedLimitFailureLat: Double = Double.NaN

    @Volatile
    private var lastSpeedLimitFailureLon: Double = Double.NaN

    init {
        refreshStats()
    }

    fun refreshStats() {
        scope.launch {
            val stats = cache.stats()
            val meta = cache.readMetadata()
            speedLimits.preload()
            val hasSpeed = speedLimits.hasData()
            mutableState.update {
                it.copy(
                    stats = stats,
                    bahrainCached = meta.bahrainCached,
                    cachedGccRegions = meta.cachedRegions,
                    regionUpdatedEpochMs = meta.regionUpdatedEpochMs,
                    speedLimitsLoaded = hasSpeed,
                    lastUpdatedEpochMs = meta.lastUpdatedEpochMs,
                )
            }
        }
    }

    fun cacheGccCountry(
        tileHost: String,
        region: GccRegion,
    ) {
        val target = if (region == GccRegion.BAHRAIN) MapCacheTarget.BAHRAIN else MapCacheTarget.GCC_COUNTRY
        startPrefetch(
            request =
                PendingPrefetch(
                    tileHost = tileHost.trimEnd('/'),
                    bounds = region.bounds,
                    maxZoom = region.maxZoom,
                    target = target,
                    regionId = region.id,
                    label = region.displayName,
                ),
            alsoRefreshSpeedLimits = true,
        )
    }

    fun reportSpeedLimitError(message: String) {
        mutableState.update { it.copy(speedLimitError = message) }
    }

    fun ensureSpeedLimitsAroundOnce(
        lat: Double,
        lon: Double,
        radiusKm: Double = DEFAULT_AREA_RADIUS_KM,
    ) {
        if (speedLimits.hasDataNear(lat, lon)) return
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!shouldAttemptSpeedLimitAutoFetch(
                lat = lat,
                lon = lon,
                nowElapsedMs = nowElapsed,
                lastFailureElapsedMs = lastSpeedLimitFailureElapsedMs,
                lastFailureLat = lastSpeedLimitFailureLat,
                lastFailureLon = lastSpeedLimitFailureLon,
            )
        ) {
            return
        }
        if (!speedLimitAutoFetchInFlight.compareAndSet(false, true)) return
        speedLimitJob =
            scope.launch {
                try {
                    speedLimits.preload()
                    if (speedLimits.hasDataNear(lat, lon)) {
                        lastSpeedLimitFailureElapsedMs = 0L
                        mutableState.update { it.copy(speedLimitsLoaded = true) }
                        return@launch
                    }
                    val ok =
                        speedLimits.refreshBounds(
                            bounds = boundsAround(lat, lon, radiusKm),
                            regionKey = REGION_CUSTOM,
                        )
                    if (ok) {
                        lastSpeedLimitFailureElapsedMs = 0L
                        mutableState.update { it.copy(speedLimitsLoaded = true) }
                    } else {
                        lastSpeedLimitFailureElapsedMs = SystemClock.elapsedRealtime()
                        lastSpeedLimitFailureLat = lat
                        lastSpeedLimitFailureLon = lon
                    }
                } finally {
                    speedLimitAutoFetchInFlight.set(false)
                }
            }
    }

    fun cancel() {
        interruptedPrefetch = null
        activeJob?.cancel()
        activeJob = null
        mutableState.update {
            it.copy(
                cachingTarget = null,
                cachingLabel = null,
                cachingSpeedLimitsPhase = false,
                progress = null,
            )
        }
    }

    fun clear() {
        val prevActive = activeJob
        val prevAuto = autoUpdateJob
        val prevSpeed = speedLimitJob
        cancel()
        autoUpdateJob = null
        speedLimitJob = null
        scope.launch {
            prevActive?.cancelAndJoin()
            prevAuto?.cancelAndJoin()
            prevSpeed?.cancelAndJoin()
            val empty = cache.clear()
            speedLimits.clear()
            lastSpeedLimitFailureElapsedMs = 0L
            lastSpeedLimitFailureLat = Double.NaN
            lastSpeedLimitFailureLon = Double.NaN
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
                    cachedGccRegions = emptySet(),
                    regionUpdatedEpochMs = emptyMap(),
                    speedLimitsLoaded = false,
                    lastUpdatedEpochMs = 0L,
                )
            }
        }
    }

    fun autoUpdateIfNeeded(
        tileHost: String,
        allowHeavyDownloads: Boolean = true,
        force: Boolean = false,
        bypassCooldown: Boolean = false,
        maxAutoDownloadMb: Int? = null,
    ) {
        val normalizedHost = tileHost.trimEnd('/')
        if (normalizedHost.isBlank()) return
        if (!allowHeavyDownloads && !force && maxAutoDownloadMb == null) return
        if (activeJob?.isActive == true) return

        val pending = interruptedPrefetch
        if (pending != null) {
            interruptedPrefetch = null
            startPrefetch(request = pending, alsoRefreshSpeedLimits = true)
            return
        }

        if (!autoUpdateInFlight.compareAndSet(false, true)) return

        autoUpdateJob =
            scope.launch {
                try {
                    val meta = cache.readMetadata()
                    if (!meta.hasCachedRegion) return@launch
                    val now = TrustedClock.nowEpochMs()
                    val recentlyChecked =
                        !force &&
                            !bypassCooldown &&
                            meta.tileHost == normalizedHost &&
                            isAutoUpdateRecentlyChecked(
                                lastCheckedEpochMs = meta.lastCheckedEpochMs,
                                nowEpochMs = now,
                            )
                    if (recentlyChecked) return@launch

                    val remote = cache.fetchRemotePlanetOrNull(normalizedHost) ?: return@launch
                    if (remote.tileTemplate == meta.tileTemplate && meta.tileHost == normalizedHost) {
                        speedLimits.preload()
                        if (meta.bahrainCached && !speedLimits.hasData()) {
                            speedLimits.refreshBounds(BahrainBounds, regionKey = REGION_BAHRAIN)
                        }
                        val refreshedRegionMap =
                            meta.regionUpdatedEpochMs + meta.cachedRegions.associateWith { now }
                        val stamped =
                            meta.copy(
                                regionUpdatedEpochMs = refreshedRegionMap,
                                lastCheckedEpochMs = now,
                                lastUpdatedEpochMs = now,
                            )
                        cache.writeMetadata(stamped)
                        mutableState.update {
                            it.copy(
                                regionUpdatedEpochMs = stamped.regionUpdatedEpochMs,
                                speedLimitsLoaded = speedLimits.hasData(),
                                lastUpdatedEpochMs = stamped.lastUpdatedEpochMs,
                            )
                        }
                        return@launch
                    }

                    val regionsToRefresh =
                        GccRegion.entries.filter {
                            it.id in meta.cachedRegions || (it == GccRegion.BAHRAIN && meta.bahrainCached)
                        }
                    val totalEstimatedMb = regionsToRefresh.sumOf { it.estimatedMb }
                    if (!force && !isWithinHotspotAutoUpdateBudget(totalEstimatedMb, maxAutoDownloadMb)) {
                        return@launch
                    }

                    mutableState.update { it.copy(autoUpdating = true) }
                    var committedTemplate: String? = null
                    var allRegionsSucceeded = true
                    for (region in regionsToRefresh) {
                        val (_, template) =
                            cache.prefetchBounds(
                                tileHost = normalizedHost,
                                bounds = region.bounds,
                                maxZoom = region.maxZoom,
                                remotePlanet = remote,
                            )
                        if (template != null) {
                            cache.pruneSupersededTiles(
                                oldTileTemplate = meta.tileTemplate,
                                newTileTemplate = template,
                                bounds = region.bounds,
                                maxZoom = region.maxZoom,
                            )
                            committedTemplate = template
                            val key = if (region == GccRegion.BAHRAIN) REGION_BAHRAIN else "gcc_${region.id}"
                            speedLimits.refreshBounds(region.bounds, regionKey = key)
                        } else {
                            allRegionsSucceeded = false
                        }
                    }

                    val finishedAt = TrustedClock.nowEpochMs()
                    val updatedMeta =
                        if (committedTemplate != null && allRegionsSucceeded) {
                            meta.copy(
                                tileHost = normalizedHost,
                                tileTemplate = committedTemplate,
                                regionUpdatedEpochMs =
                                    meta.regionUpdatedEpochMs + regionsToRefresh.associate { it.id to finishedAt },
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
                            cachedGccRegions = updatedMeta.cachedRegions,
                            regionUpdatedEpochMs = updatedMeta.regionUpdatedEpochMs,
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
        request: PendingPrefetch,
        alsoRefreshSpeedLimits: Boolean,
    ) {
        activeJob?.cancel()
        interruptedPrefetch = null
        mutableState.update {
            it.copy(
                cachingTarget = request.target,
                cachingLabel = request.label,
                cachingSpeedLimitsPhase = false,
                progress = OfflineMapPrefetchProgress(0, 0, 0, 0, 0, 0L),
                lastError = null,
                speedLimitError = null,
            )
        }
        lateinit var launchedJob: Job
        launchedJob =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val (result, committedTemplate) =
                        cache.prefetchBounds(
                            tileHost = request.tileHost,
                            bounds = request.bounds,
                            maxZoom = request.maxZoom,
                        ) { progress ->
                            if (activeJob === launchedJob) {
                                mutableState.update { it.copy(progress = progress) }
                            }
                        }
                    val now = TrustedClock.nowEpochMs()
                    val existingMeta = cache.readMetadata()
                    val updatedRegions =
                        if (request.regionId != null) {
                            existingMeta.cachedRegions + request.regionId
                        } else {
                            existingMeta.cachedRegions
                        }
                    val updatedRegionMap =
                        if (request.regionId != null) {
                            existingMeta.regionUpdatedEpochMs + (request.regionId to now)
                        } else {
                            existingMeta.regionUpdatedEpochMs
                        }
                    val updatedMeta =
                        if (committedTemplate != null) {
                            existingMeta.copy(
                                tileHost = request.tileHost,
                                tileTemplate = committedTemplate,
                                bahrainCached =
                                    existingMeta.bahrainCached || request.regionId == GccRegion.BAHRAIN.id,
                                cachedRegions = updatedRegions,
                                regionUpdatedEpochMs = updatedRegionMap,
                                lastCheckedEpochMs = now,
                                lastUpdatedEpochMs = now,
                            )
                        } else {
                            interruptedPrefetch = request
                            existingMeta
                        }
                    var speedLimitOk = true
                    if (committedTemplate != null) {
                        val templateChanged =
                            existingMeta.tileTemplate.isNotBlank() &&
                                existingMeta.tileTemplate != committedTemplate
                        if (templateChanged) {
                            cache.pruneSupersededTiles(
                                oldTileTemplate = existingMeta.tileTemplate,
                                newTileTemplate = committedTemplate,
                                bounds = request.bounds,
                                maxZoom = request.maxZoom,
                            )
                        }
                        cache.writeMetadata(updatedMeta)
                        val alreadyHasRegion =
                            request.regionId != null && request.regionId in existingMeta.cachedRegions
                        val needsSpeedRefresh =
                            alsoRefreshSpeedLimits && (!alreadyHasRegion || templateChanged || !speedLimits.hasData())
                        if (needsSpeedRefresh) {
                            if (activeJob === launchedJob) {
                                mutableState.update { it.copy(cachingSpeedLimitsPhase = true) }
                            }
                            val regionKey =
                                when (request.regionId) {
                                    GccRegion.BAHRAIN.id -> REGION_BAHRAIN
                                    null -> REGION_CUSTOM
                                    else -> "gcc_${request.regionId}"
                                }
                            speedLimitOk = speedLimits.refreshBounds(request.bounds, regionKey = regionKey)
                        }
                    }
                    val stats = cache.stats()
                    if (activeJob === launchedJob) {
                        mutableState.update {
                            it.copy(
                                stats = stats,
                                cachingTarget = null,
                                cachingLabel = null,
                                cachingSpeedLimitsPhase = false,
                                progress = null,
                                bahrainCached = updatedMeta.bahrainCached,
                                cachedGccRegions = updatedMeta.cachedRegions,
                                regionUpdatedEpochMs = updatedMeta.regionUpdatedEpochMs,
                                speedLimitsLoaded = speedLimits.hasData(),
                                speedLimitError =
                                    if (committedTemplate != null && !speedLimitOk) {
                                        "Map cached, but speed limits could not be fetched."
                                    } else {
                                        null
                                    },
                                lastUpdatedEpochMs = updatedMeta.lastUpdatedEpochMs,
                                lastError =
                                    if (result.total == 0 || committedTemplate == null) {
                                        "Network dropped during ${request.label} download. " +
                                            "Saved tiles kept; will auto-resume on Wi-Fi."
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
                            it.copy(
                                stats = stats,
                                cachingTarget = null,
                                cachingLabel = null,
                                cachingSpeedLimitsPhase = false,
                                progress = null,
                            )
                        }
                    }
                    throw e
                } catch (_: Exception) {
                    interruptedPrefetch = request
                    if (activeJob === launchedJob) {
                        val stats = cache.stats()
                        mutableState.update {
                            it.copy(
                                stats = stats,
                                cachingTarget = null,
                                cachingLabel = null,
                                cachingSpeedLimitsPhase = false,
                                progress = null,
                                lastError =
                                    "Network dropped during ${request.label} download. " +
                                        "Saved tiles kept; will auto-resume on Wi-Fi.",
                            )
                        }
                    }
                }
            }
        activeJob = launchedJob
        launchedJob.start()
    }

    companion object {
        private val holder = ProcessSingleton(::OfflineMapCacheManager)

        fun get(context: Context): OfflineMapCacheManager = holder.get(context)
    }
}
