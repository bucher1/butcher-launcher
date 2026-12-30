package com.butcher.launcher.core.map

import android.os.SystemClock
import android.util.Log
import android.webkit.WebResourceResponse
import com.butcher.launcher.core.common.HttpClients
import com.butcher.launcher.core.common.butcherUserAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "OfflineMapTileCache"
private const val CACHE_FILE_EXT = ".tile"
private const val META_FILE_NAME = "cache_meta.json"
private const val PREFETCH_CONCURRENCY = 6
private const val CONNECT_TIMEOUT_SECONDS = 8L
private const val READ_TIMEOUT_SECONDS = 15L
private const val CALL_TIMEOUT_SECONDS = 25L
private const val LIVE_CONNECT_TIMEOUT_SECONDS = 2L
private const val LIVE_READ_TIMEOUT_SECONDS = 4L
private const val LIVE_CALL_TIMEOUT_SECONDS = 5L
private const val LIVE_CIRCUIT_BREAKER_FAILURES = 3
private const val LIVE_CIRCUIT_BREAKER_COOLDOWN_MS = 12_000L
private const val MIN_SUCCESS_RATIO = 0.90
internal const val MAX_CACHE_BYTES = 750L * 1024L * 1024L
private const val EVICT_CHECK_INTERVAL = 200

/** Snapshot of an entry stored on disk. */
internal data class CachedMapResource(
    val body: ByteArray,
    val mimeType: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CachedMapResource) return false
        return mimeType == other.mimeType && body.contentEquals(other.body)
    }

    override fun hashCode(): Int = 31 * body.contentHashCode() + mimeType.hashCode()
}

/** Disk usage summary for the offline tile cache. */
internal data class OfflineMapCacheStats(
    val fileCount: Int,
    val totalBytes: Long,
)

/** Live progress reported while prefetching a geographic bounding box. */
internal data class OfflineMapPrefetchProgress(
    val completed: Int,
    val total: Int,
    val downloaded: Int,
    val skipped: Int,
    val failed: Int,
    val bytesProcessed: Long = 0L,
)

/** Metadata persisted alongside the cached tiles for auto-updates and status display. */
internal data class OfflineMapCacheMetadata(
    val tileHost: String = "",
    val tileTemplate: String = "",
    val bahrainCached: Boolean = false,
    val cachedRegions: Set<String> = emptySet(),
    val regionUpdatedEpochMs: Map<String, Long> = emptyMap(),
    val customBounds: GeoBounds? = null,
    val lastCheckedEpochMs: Long = 0L,
    val lastUpdatedEpochMs: Long = 0L,
) {
    val hasCachedRegion: Boolean
        get() = bahrainCached || cachedRegions.isNotEmpty() || customBounds != null
}

/** Result of fetching a remote OpenFreeMap `/planet` TileJSON into memory. */
internal data class RemotePlanetInfo(
    val url: String,
    val body: ByteArray,
    val mimeType: String,
    val tileTemplate: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RemotePlanetInfo) return false
        return url == other.url &&
            mimeType == other.mimeType &&
            tileTemplate == other.tileTemplate &&
            body.contentEquals(other.body)
    }

    override fun hashCode(): Int {
        var result = url.hashCode()
        result = 31 * result + body.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + tileTemplate.hashCode()
        return result
    }
}

/**
 * Atomic, bounded on-device disk cache for OpenStreetMap / OpenFreeMap vector tiles,
 * TileJSON, sprites, glyphs, hosted styles, and low-zoom basemap tiles.
 */
internal class OfflineMapTileCache(
    private val cacheDir: File,
    private val client: OkHttpClient = defaultTileHttpClient(),
) {
    @Volatile
    private var hasTilesCached: Boolean? = null

    private val writeCounter = AtomicInteger(0)
    private val consecutiveLiveFailures = AtomicInteger(0)
    private val liveCooldownUntilMs = AtomicLong(0L)
    private val liveClient: OkHttpClient =
        client
            .newBuilder()
            .connectTimeout(LIVE_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(LIVE_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(LIVE_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    fun interceptOrNull(
        url: String,
        allowedHosts: Set<String>,
        online: Boolean,
    ): WebResourceResponse? {
        if (!isCacheableUrl(url, allowedHosts)) return null
        val normalized = normalizeUrl(url)
        readOrNull(normalized)?.let { cached ->
            return cached.toWebResourceResponse()
        }
        val isTileFallback = isOfflineEmptyFallbackPath(normalized)
        if (!online) {
            // Return 503 (never 204) on offline misses so MapLibre does NOT poison its RAM
            // tile cache with a permanent blank black tile when connectivity returns.
            return if (isTileFallback) transientUnavailableResponse(inferMimeType(normalized)) else null
        }
        val nowMs = SystemClock.elapsedRealtime()
        if (isTileFallback && nowMs < liveCooldownUntilMs.get()) {
            return transientUnavailableResponse(inferMimeType(normalized))
        }
        val fetched =
            fetchAndCacheOrNull(
                url = normalized,
                forceRefresh = false,
                requireDiskWrite = false,
                fastFail = true,
            )
        if (fetched == null) {
            val fails = consecutiveLiveFailures.incrementAndGet()
            if (fails >= LIVE_CIRCUIT_BREAKER_FAILURES) {
                liveCooldownUntilMs.set(SystemClock.elapsedRealtime() + LIVE_CIRCUIT_BREAKER_COOLDOWN_MS)
            }
            // Return 503 for failed vector tiles/glyphs so Chromium does not stall 30-60s AND
            // MapLibre treats it as retryable rather than a permanently empty black tile.
            return if (isTileFallback) transientUnavailableResponse(inferMimeType(normalized)) else null
        }
        consecutiveLiveFailures.set(0)
        liveCooldownUntilMs.set(0L)
        return fetched.toWebResourceResponse()
    }

    fun resetLiveCircuitBreaker() {
        consecutiveLiveFailures.set(0)
        liveCooldownUntilMs.set(0L)
    }

    fun isCacheableUrl(
        url: String,
        allowedHosts: Set<String>,
    ): Boolean {
        if (allowedHosts.isEmpty()) return false
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (parsed.scheme != "https") return false
        return parsed.host.lowercase(Locale.ROOT) in allowedHosts
    }

    fun readOrNull(url: String): CachedMapResource? {
        val file = fileFor(normalizeUrl(url))
        if (!file.isFile) return null
        return try {
            DataInputStream(FileInputStream(file).buffered()).use { input ->
                val mimeLen = input.readUnsignedShort()
                if (mimeLen <= 0 || mimeLen > 256) throw IOException("invalid mime length $mimeLen")
                val mimeBytes = ByteArray(mimeLen)
                input.readFully(mimeBytes)
                val body = input.readBytes()
                CachedMapResource(body = body, mimeType = String(mimeBytes, Charsets.UTF_8))
            }
        } catch (e: IOException) {
            Log.w(TAG, "corrupt cache entry dropped: ${file.name}", e)
            file.delete()
            null
        }
    }

    fun write(
        url: String,
        body: ByteArray,
        mimeType: String,
    ): Boolean {
        if (!cacheDir.exists() && !cacheDir.mkdirs()) return false
        val normalizedMime = mimeType.substringBefore(';').trim().ifBlank { "application/octet-stream" }
        val mimeBytes = normalizedMime.toByteArray(Charsets.UTF_8)
        val target = fileFor(normalizeUrl(url))
        val tmp = File(cacheDir, "${target.name}.${System.nanoTime()}.tmp")
        return try {
            DataOutputStream(FileOutputStream(tmp).buffered()).use { out ->
                out.writeShort(mimeBytes.size)
                out.write(mimeBytes)
                out.write(body)
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            hasTilesCached = true
            if (writeCounter.incrementAndGet() % EVICT_CHECK_INTERVAL == 0) {
                evictIfOverCap()
            }
            true
        } catch (e: IOException) {
            tmp.delete()
            Log.w(TAG, "cache write failed for $url: ${e.message}")
            false
        }
    }

    fun contains(url: String): Boolean = fileFor(normalizeUrl(url)).isFile

    fun hasCachedTiles(): Boolean {
        hasTilesCached?.let { return it }
        val found = cacheDir.listFiles()?.any { it.isFile && it.name.endsWith(CACHE_FILE_EXT) } == true
        hasTilesCached = found
        return found
    }

    fun stats(): OfflineMapCacheStats {
        val files = cacheDir.listFiles()?.filter { it.isFile && it.name.endsWith(CACHE_FILE_EXT) }.orEmpty()
        hasTilesCached = files.isNotEmpty()
        return OfflineMapCacheStats(
            fileCount = files.size,
            totalBytes = files.sumOf { it.length() },
        )
    }

    fun evictIfOverCap(
        maxBytes: Long = MAX_CACHE_BYTES,
        protectedUrl: String? = null,
    ) {
        val files = cacheDir.listFiles()?.filter { it.isFile && it.name.endsWith(CACHE_FILE_EXT) }.orEmpty()
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        val protectedName = protectedUrl?.let { fileFor(normalizeUrl(it)).name }
        val targetBytes = (maxBytes * 0.85).toLong()
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= targetBytes) break
            if (file.name == protectedName) continue
            val len = file.length()
            if (file.delete()) {
                total -= len
            }
        }
    }

    fun readMetadata(): OfflineMapCacheMetadata {
        val file = File(cacheDir, META_FILE_NAME)
        if (!file.isFile) return OfflineMapCacheMetadata()
        return try {
            val root = Json.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject
            val boundsObj = root["customBounds"] as? JsonObject
            val bounds =
                boundsObj?.let { b ->
                    val minLat = b["minLat"]?.jsonPrimitive?.doubleOrNull
                    val maxLat = b["maxLat"]?.jsonPrimitive?.doubleOrNull
                    val minLon = b["minLon"]?.jsonPrimitive?.doubleOrNull
                    val maxLon = b["maxLon"]?.jsonPrimitive?.doubleOrNull
                    if (minLat != null && maxLat != null && minLon != null && maxLon != null) {
                        GeoBounds(minLat = minLat, maxLat = maxLat, minLon = minLon, maxLon = maxLon)
                    } else {
                        null
                    }
                }
            val rawRegions =
                root["cachedRegions"]
                    ?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } }
                    ?.toSet()
                    .orEmpty()
            val bahrainFlag =
                root["bahrainCached"]?.jsonPrimitive?.booleanOrNull == true ||
                    GccRegion.BAHRAIN.id in rawRegions
            val normalizedRegions = if (bahrainFlag) rawRegions + GccRegion.BAHRAIN.id else rawRegions
            val lastUpdated = root["lastUpdatedEpochMs"]?.jsonPrimitive?.longOrNull ?: 0L
            val parsedRegionTimestamps =
                (root["regionUpdatedEpochMs"] as? JsonObject)
                    ?.mapNotNull { (k, v) ->
                        val ts = v.jsonPrimitive.longOrNull
                        if (k.isNotBlank() && ts != null && ts > 0L) k to ts else null
                    }?.toMap()
                    .orEmpty()
            val normalizedRegionTimestamps =
                buildMap {
                    putAll(parsedRegionTimestamps)
                    if (lastUpdated > 0L) {
                        for (regionId in normalizedRegions) {
                            if (regionId !in this) {
                                put(regionId, lastUpdated)
                            }
                        }
                    }
                }
            OfflineMapCacheMetadata(
                tileHost = root["tileHost"]?.jsonPrimitive?.content.orEmpty(),
                tileTemplate = root["tileTemplate"]?.jsonPrimitive?.content.orEmpty(),
                bahrainCached = bahrainFlag,
                cachedRegions = normalizedRegions,
                regionUpdatedEpochMs = normalizedRegionTimestamps,
                customBounds = bounds,
                lastCheckedEpochMs = root["lastCheckedEpochMs"]?.jsonPrimitive?.longOrNull ?: 0L,
                lastUpdatedEpochMs = lastUpdated,
            )
        } catch (e: Exception) {
            Log.w(TAG, "failed to read cache metadata: ${e.message}")
            OfflineMapCacheMetadata()
        }
    }

    fun writeMetadata(meta: OfflineMapCacheMetadata) {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val json =
            buildJsonObject {
                put("tileHost", meta.tileHost)
                put("tileTemplate", meta.tileTemplate)
                put("bahrainCached", meta.bahrainCached || GccRegion.BAHRAIN.id in meta.cachedRegions)
                put(
                    "cachedRegions",
                    buildJsonArray {
                        meta.cachedRegions.forEach { add(JsonPrimitive(it)) }
                    },
                )
                put(
                    "regionUpdatedEpochMs",
                    buildJsonObject {
                        meta.regionUpdatedEpochMs.forEach { (id, ts) -> put(id, ts) }
                    },
                )
                meta.customBounds?.let { b ->
                    put(
                        "customBounds",
                        buildJsonObject {
                            put("minLat", b.minLat)
                            put("maxLat", b.maxLat)
                            put("minLon", b.minLon)
                            put("maxLon", b.maxLon)
                        },
                    )
                }
                put("lastCheckedEpochMs", meta.lastCheckedEpochMs)
                put("lastUpdatedEpochMs", meta.lastUpdatedEpochMs)
            }.toString()
        val target = File(cacheDir, META_FILE_NAME)
        val tmp = File(cacheDir, "$META_FILE_NAME.${System.nanoTime()}.tmp")
        try {
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (e: IOException) {
            tmp.delete()
            Log.w(TAG, "failed to write cache metadata: ${e.message}")
        }
    }

    /**
     * Delete superseded vector tiles from an older OpenFreeMap planet build while
     * keeping shared styles, sprites, fonts, and natural_earth raster tiles intact.
     */
    fun pruneSupersededTiles(
        oldTileTemplate: String,
        newTileTemplate: String,
        bounds: GeoBounds,
        minZoom: Int = 0,
        maxZoom: Int = DEFAULT_CACHE_MAX_ZOOM,
    ) {
        if (oldTileTemplate.isBlank() || oldTileTemplate == newTileTemplate) return
        for (tile in tilesInBounds(bounds, minZoom = minZoom, maxZoom = maxZoom)) {
            val oldUrl = normalizeUrl(expandTileUrl(oldTileTemplate, tile))
            val file = fileFor(oldUrl)
            if (file.isFile) {
                file.delete()
            }
        }
    }

    fun clear(): OfflineMapCacheStats {
        cacheDir.listFiles()?.forEach { file ->
            val removable =
                file.name.endsWith(CACHE_FILE_EXT) ||
                    file.name.endsWith(".tmp") ||
                    file.name == META_FILE_NAME
            if (file.isFile && removable) {
                file.delete()
            }
        }
        hasTilesCached = false
        return OfflineMapCacheStats(fileCount = 0, totalBytes = 0L)
    }

    fun fetchRemotePlanetOrNull(tileHost: String): RemotePlanetInfo? {
        val host = tileHost.trimEnd('/')
        if (host.isBlank()) return null
        val planetUrl = "$host/planet"
        val fetched = fetchRawOrNull(planetUrl) ?: return null
        val template = parseTileTemplate(fetched.body) ?: return null
        return RemotePlanetInfo(
            url = planetUrl,
            body = fetched.body,
            mimeType = fetched.mimeType,
            tileTemplate = template,
        )
    }

    suspend fun prefetchBounds(
        tileHost: String,
        bounds: GeoBounds,
        minZoom: Int = 0,
        maxZoom: Int = DEFAULT_CACHE_MAX_ZOOM,
        remotePlanet: RemotePlanetInfo? = null,
        onProgress: (OfflineMapPrefetchProgress) -> Unit = {},
    ): Pair<OfflineMapPrefetchProgress, String?> =
        withContext(Dispatchers.IO) {
            val host = tileHost.trimEnd('/')
            val planet =
                remotePlanet
                    ?: fetchRemotePlanetOrNull(host)
                    ?: return@withContext OfflineMapPrefetchProgress(0, 0, 0, 0, 1, 0L) to null

            val urls = buildPrefetchUrls(host, planet.tileTemplate, bounds, minZoom, maxZoom)
            val total = urls.size
            val completed = AtomicInteger(0)
            val downloaded = AtomicInteger(0)
            val skipped = AtomicInteger(0)
            val failed = AtomicInteger(0)
            val bytesProcessed = AtomicLong(0L)

            onProgress(OfflineMapPrefetchProgress(0, total, 0, 0, 0, 0L))

            val semaphore = Semaphore(PREFETCH_CONCURRENCY)
            coroutineScope {
                urls
                    .map { url ->
                        async {
                            semaphore.withPermit {
                                currentCoroutineContext().ensureActive()
                                val normalized = normalizeUrl(url)
                                val existing = readOrNull(normalized)
                                if (existing != null) {
                                    skipped.incrementAndGet()
                                    bytesProcessed.addAndGet(existing.body.size.toLong())
                                } else {
                                    val result =
                                        fetchAndCacheOrNull(
                                            url = normalized,
                                            forceRefresh = true,
                                            requireDiskWrite = true,
                                        )
                                    if (result != null) {
                                        downloaded.incrementAndGet()
                                        bytesProcessed.addAndGet(result.body.size.toLong())
                                    } else {
                                        failed.incrementAndGet()
                                    }
                                }
                                val done = completed.incrementAndGet()
                                if (done == total || done % 10 == 0) {
                                    onProgress(
                                        OfflineMapPrefetchProgress(
                                            completed = done,
                                            total = total,
                                            downloaded = downloaded.get(),
                                            skipped = skipped.get(),
                                            failed = failed.get(),
                                            bytesProcessed = bytesProcessed.get(),
                                        ),
                                    )
                                }
                            }
                        }
                    }.awaitAll()
            }

            val finalProgress =
                OfflineMapPrefetchProgress(
                    completed = completed.get(),
                    total = total,
                    downloaded = downloaded.get(),
                    skipped = skipped.get(),
                    failed = failed.get(),
                    bytesProcessed = bytesProcessed.get(),
                )
            val succeeded = finalProgress.downloaded + finalProgress.skipped
            val committedTemplate =
                if (total > 0 && succeeded >= (total * MIN_SUCCESS_RATIO).toInt()) {
                    val planetWritten = write(planet.url, planet.body, planet.mimeType)
                    evictIfOverCap(protectedUrl = planet.url)
                    if (planetWritten) planet.tileTemplate else null
                } else {
                    null
                }
            onProgress(finalProgress)
            finalProgress to committedTemplate
        }

    internal fun fetchAndCacheOrNull(
        url: String,
        forceRefresh: Boolean,
        requireDiskWrite: Boolean = false,
        fastFail: Boolean = false,
    ): CachedMapResource? {
        val normalized = normalizeUrl(url)
        if (!forceRefresh) {
            readOrNull(normalized)?.let { return it }
        }
        val fetched = fetchRawOrNull(normalized, fastFail = fastFail) ?: return null
        val written = write(normalized, fetched.body, fetched.mimeType)
        if (requireDiskWrite && !written) return null
        return fetched
    }

    private fun fetchRawOrNull(
        url: String,
        fastFail: Boolean = false,
    ): CachedMapResource? {
        val request =
            try {
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", butcherUserAgent)
                    .build()
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "invalid tile url skipped: $url (${e.message})")
                return null
            }
        return try {
            val http = if (fastFail) liveClient else client
            http.newCall(request).execute().use { response ->
                if (response.code == 204) {
                    return@use CachedMapResource(
                        body = ByteArray(0),
                        mimeType = inferMimeType(url),
                    )
                }
                if (response.code !in 200..299) return@use null
                val rawContentType = response.header("Content-Type")?.lowercase(Locale.ROOT).orEmpty()
                if ("text/html" in rawContentType) return@use null
                val body = response.body.bytes()
                val mime =
                    response
                        .header("Content-Type")
                        ?.substringBefore(';')
                        ?.trim()
                        ?.ifBlank { null }
                        ?: inferMimeType(url)
                CachedMapResource(body = body, mimeType = mime)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.d(TAG, "fetch failed for $url: ${e.message}")
            null
        }
    }

    private fun fileFor(url: String): File = File(cacheDir, "${sha256Hex(url)}$CACHE_FILE_EXT")

    companion object {
        fun hostsFromUrls(urls: Iterable<String>): Set<String> =
            urls.mapNotNull { it.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT) }.toSet()
    }
}

private val CORS_HEADERS = mapOf("Access-Control-Allow-Origin" to "*")

private fun CachedMapResource.toWebResourceResponse(): WebResourceResponse =
    if (body.isEmpty()) {
        emptyNoContentResponse(mimeType)
    } else {
        WebResourceResponse(
            mimeType,
            null,
            200,
            "OK",
            CORS_HEADERS,
            ByteArrayInputStream(body),
        )
    }

private val TRANSIENT_ERROR_HEADERS =
    mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Cache-Control" to "no-store",
    )

private fun emptyNoContentResponse(mimeType: String = "application/x-protobuf"): WebResourceResponse =
    WebResourceResponse(
        mimeType,
        null,
        204,
        "No Content",
        CORS_HEADERS,
        ByteArrayInputStream(ByteArray(0)),
    )

private fun transientUnavailableResponse(mimeType: String = "application/x-protobuf"): WebResourceResponse =
    WebResourceResponse(
        mimeType,
        null,
        503,
        "Service Unavailable",
        TRANSIENT_ERROR_HEADERS,
        ByteArrayInputStream(ByteArray(0)),
    )

internal fun normalizeUrl(url: String): String {
    val withoutFragment = url.substringBefore('#')
    val queryIdx = withoutFragment.indexOf('?')
    return if (queryIdx >= 0) {
        val pathPart = withoutFragment.substring(0, queryIdx).replace("+", "%20")
        pathPart + withoutFragment.substring(queryIdx)
    } else {
        withoutFragment.replace("+", "%20")
    }
}

internal fun isOfflineEmptyFallbackPath(url: String): Boolean {
    val path = url.substringBefore('?').lowercase(Locale.ROOT)
    return path.endsWith(".pbf") ||
        path.endsWith(".mvt") ||
        path.contains("/natural_earth/") ||
        path.contains("/fonts/")
}

private fun defaultTileHttpClient(): OkHttpClient =
    HttpClients.plain
        .newBuilder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

private fun inferMimeType(url: String): String =
    when {
        url.endsWith(".pbf", ignoreCase = true) -> "application/x-protobuf"
        url.endsWith(".png", ignoreCase = true) -> "image/png"
        url.endsWith(".json", ignoreCase = true) || url.endsWith("/planet", ignoreCase = true) -> "application/json"
        else -> "application/octet-stream"
    }

private fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> "%02x".format(Locale.ROOT, byte) }
}

internal fun parseTileTemplate(tileJsonBytes: ByteArray): String? =
    try {
        val root = Json.parseToJsonElement(tileJsonBytes.decodeToString()).jsonObject
        root["tiles"]
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonPrimitive
            ?.content
    } catch (_: Exception) {
        null
    }

internal fun buildPrefetchUrls(
    tileHost: String,
    tileTemplate: String,
    bounds: GeoBounds,
    minZoom: Int,
    maxZoom: Int,
): List<String> {
    val host = tileHost.trimEnd('/')
    val urls = ArrayList<String>(2048)

    for (styleName in HOSTED_STYLE_NAMES) {
        urls.add("$host/styles/$styleName")
    }

    urls.add("$host/sprites/ofm_f384/ofm.json")
    urls.add("$host/sprites/ofm_f384/ofm.png")
    urls.add("$host/sprites/ofm_f384/ofm@2x.json")
    urls.add("$host/sprites/ofm_f384/ofm@2x.png")

    for (font in PREFETCH_FONTS) {
        for (range in PREFETCH_GLYPH_RANGES) {
            urls.add("$host/fonts/$font/$range.pbf")
        }
    }

    for (tile in tilesInBounds(bounds, minZoom = 0, maxZoom = DEFAULT_NE2SR_MAX_ZOOM)) {
        urls.add("$host/natural_earth/ne2sr/${tile.z}/${tile.x}/${tile.y}.png")
    }

    for (tile in tilesInBounds(bounds, minZoom = minZoom, maxZoom = maxZoom)) {
        urls.add(expandTileUrl(tileTemplate, tile))
    }

    return urls
}

private val HOSTED_STYLE_NAMES =
    listOf(
        "positron",
        "bright",
        "liberty",
        "dark",
        "fiord",
    )

private val PREFETCH_FONTS =
    listOf(
        "Noto%20Sans%20Regular",
        "Noto%20Sans%20Bold",
        "Noto%20Sans%20Italic",
    )

private val PREFETCH_GLYPH_RANGES =
    listOf(
        "0-255",
        "256-511",
        "1536-1791",
        "64256-64511",
        "65024-65279",
        "65280-65535",
    )
