package com.butcher.launcher.core.map

import android.content.Context
import android.util.Log
import com.butcher.launcher.core.common.HttpClients
import com.butcher.launcher.core.common.ProcessSingleton
import com.butcher.launcher.core.common.butcherUserAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Dns
import okhttp3.FormBody
import okhttp3.Request
import java.io.File
import java.net.Inet4Address
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "OfflineSpeedLimitStore"
private const val SPEED_LIMIT_DIR = "offline_speed_limits"
private const val SPEED_LIMIT_PREFIX = "maxspeed_"
private const val SPEED_LIMIT_EXT = ".json"
private const val LEGACY_SPEED_LIMIT_FILE = "maxspeed_cache.json"
private val OVERPASS_INTERPRETER_URLS =
    listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
    )
private const val GRID_CELL_DEG = 0.01
private const val MAX_CELLS_PER_AXIS = 25
private const val MAX_MATCH_DISTANCE_METERS = 35.0
private const val MAX_BEARING_DIFF_DEG = 55.0
private const val METERS_PER_DEG_LAT = 111_320.0
private const val MPH_TO_KMH = 1.60934
private const val INNER_STREET_FALLBACK_KMH = 50
private const val MAX_OVERPASS_JSON_CHARS = 15_000_000

internal const val REGION_BAHRAIN = "bahrain"
internal const val REGION_CUSTOM = "custom"

internal data class SpeedLimitSegment(
    val lat1: Double,
    val lon1: Double,
    val lat2: Double,
    val lon2: Double,
    val maxSpeedKmh: Int,
)

/**
 * Offline road speed-limit cache backed by OpenStreetMap `maxspeed` ways
 * fetched via Overpass API. Regions (e.g. Bahrain and a custom driving area)
 * are stored independently and merged into a 0.01-degree (~1 km) spatial grid
 * so caching one region never overwrites another.
 */
internal class OfflineSpeedLimitStore(
    private val storageDir: File,
) {
    private val ipv4FirstDns =
        Dns { hostname ->
            Dns.SYSTEM.lookup(hostname).sortedBy { if (it is Inet4Address) 0 else 1 }
        }

    private val httpClient =
        HttpClients.plain
            .newBuilder()
            .dns(ipv4FirstDns)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()

    private val lock = Any()
    private val loadLock = Any()
    private val regionSegments = LinkedHashMap<String, List<SpeedLimitSegment>>()

    @Volatile
    private var grid: Map<Long, List<SpeedLimitSegment>> = emptyMap()

    @Volatile
    private var loadedFromDisk: Boolean = false

    /** Preload cached speed-limit files from disk on Dispatchers.IO without blocking UI readers. */
    suspend fun preload() =
        withContext(Dispatchers.IO) {
            ensureLoaded()
        }

    fun hasData(): Boolean = grid.isNotEmpty()

    /** Return whether speed-limit segments exist near ([latitude], [longitude]). */
    fun hasDataNear(
        latitude: Double,
        longitude: Double,
    ): Boolean {
        val currentGrid = grid
        if (currentGrid.isEmpty()) return false
        val cellLat = cellIndex(latitude)
        val cellLon = cellIndex(longitude)
        for (dLat in -2..2) {
            for (dLon in -2..2) {
                if (!currentGrid[cellKey(cellLat + dLat, cellLon + dLon)].isNullOrEmpty()) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Look up the posted road speed limit (km/h) near ([latitude], [longitude]),
     * preferring road segments aligned with [bearingDeg] when available.
     */
    fun lookupSpeedLimitKmh(
        latitude: Double,
        longitude: Double,
        bearingDeg: Float? = null,
    ): Int? {
        val currentGrid = grid
        if (currentGrid.isEmpty()) return null
        val cellLat = cellIndex(latitude)
        val cellLon = cellIndex(longitude)
        val cosLat = cos(Math.toRadians(latitude)).coerceAtLeast(0.1)

        var bestAlignedSpeed: Int? = null
        var bestAlignedDist = MAX_MATCH_DISTANCE_METERS
        var bestAnySpeed: Int? = null
        var bestAnyDist = MAX_MATCH_DISTANCE_METERS

        for (dLat in -1..1) {
            for (dLon in -1..1) {
                val bucket = currentGrid[cellKey(cellLat + dLat, cellLon + dLon)] ?: continue
                for (seg in bucket) {
                    val dist = pointToSegmentMeters(latitude, longitude, seg, cosLat)
                    if (dist >= MAX_MATCH_DISTANCE_METERS) continue
                    if (dist < bestAnyDist) {
                        bestAnyDist = dist
                        bestAnySpeed = seg.maxSpeedKmh
                    }
                    if (bearingDeg != null && dist < bestAlignedDist) {
                        val segBearing = segmentBearingDeg(seg, cosLat)
                        if (bidirectionalAngleDiff(bearingDeg.toDouble(), segBearing) <= MAX_BEARING_DIFF_DEG) {
                            bestAlignedDist = dist
                            bestAlignedSpeed = seg.maxSpeedKmh
                        }
                    }
                }
            }
        }
        val matched = bestAlignedSpeed ?: bestAnySpeed
        if (matched != null) return matched
        return if (hasDataNear(latitude, longitude)) INNER_STREET_FALLBACK_KMH else null
    }

    /**
     * Snap a raw GPS coordinate onto the centerline of the nearest road segment
     * within 25 m (preferring segments aligned with [bearingDeg]) so the car chevron
     * sits cleanly on the road rather than drifting to the shoulder.
     */
    fun snapToNearestRoad(
        latitude: Double,
        longitude: Double,
        bearingDeg: Float? = null,
    ): Pair<Double, Double>? {
        val currentGrid = grid
        if (currentGrid.isEmpty()) return null
        val cellLat = cellIndex(latitude)
        val cellLon = cellIndex(longitude)
        val cosLat = cos(Math.toRadians(latitude)).coerceAtLeast(0.1)
        val maxSnapMeters = 25.0

        var bestAligned: Pair<Double, Double>? = null
        var bestAlignedDist = maxSnapMeters
        var bestAny: Pair<Double, Double>? = null
        var bestAnyDist = maxSnapMeters

        for (dLat in -1..1) {
            for (dLon in -1..1) {
                val bucket = currentGrid[cellKey(cellLat + dLat, cellLon + dLon)] ?: continue
                for (seg in bucket) {
                    val (dist, snappedLat, snappedLon) = projectPointOntoSegment(latitude, longitude, seg, cosLat)
                    if (dist >= maxSnapMeters) continue
                    if (dist < bestAnyDist) {
                        bestAnyDist = dist
                        bestAny = snappedLat to snappedLon
                    }
                    if (bearingDeg != null && dist < bestAlignedDist) {
                        val segBearing = segmentBearingDeg(seg, cosLat)
                        if (bidirectionalAngleDiff(bearingDeg.toDouble(), segBearing) <= MAX_BEARING_DIFF_DEG) {
                            bestAlignedDist = dist
                            bestAligned = snappedLat to snappedLon
                        }
                    }
                }
            }
        }
        return bestAligned ?: bestAny
    }

    /**
     * Download all `maxspeed`-tagged roads within [bounds] from Overpass API
     * and save them under [regionKey] without overwriting other cached regions.
     */
    suspend fun refreshBounds(
        bounds: GeoBounds = BahrainBounds,
        regionKey: String = REGION_BAHRAIN,
    ): Boolean =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            val spanDeg = max(bounds.maxLat - bounds.minLat, bounds.maxLon - bounds.minLon)
            val timeoutSec = if (spanDeg > 1.0) 30 else 20
            val bbox = "(${bounds.minLat},${bounds.minLon},${bounds.maxLat},${bounds.maxLon})"
            val query =
                if (spanDeg > 1.0) {
                    val majorRegex = "^(motorway|trunk|primary|secondary)(_link)?$"
                    "[out:json][timeout:$timeoutSec];" +
                        "way[\"highway\"~\"$majorRegex\"][\"maxspeed\"]$bbox;" +
                        "out geom qt;"
                } else {
                    val arterialRegex = "^(motorway|trunk|primary|secondary|tertiary)(_link)?$"
                    "[out:json][timeout:$timeoutSec];(" +
                        "way[\"highway\"][\"maxspeed\"]$bbox;" +
                        "way[\"highway\"~\"$arterialRegex\"]$bbox;" +
                        ");out geom qt;"
                }
            val body = FormBody.Builder().add("data", query).build()
            for ((index, url) in OVERPASS_INTERPRETER_URLS.withIndex()) {
                if (index > 0) delay(1_000L)
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .header("User-Agent", butcherUserAgent)
                        .header("Accept", "application/json")
                        .post(body)
                        .build()
                try {
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            Log.w(TAG, "Overpass refresh HTTP ${response.code} ($url)")
                            return@use
                        }
                        val raw = response.body.string()
                        if (raw.length > MAX_OVERPASS_JSON_CHARS) {
                            Log.w(TAG, "Overpass payload too large (${raw.length} chars), skipping ($url)")
                            return@use
                        }
                        val segments = parseOverpassSegments(raw)
                        if (segments.isEmpty()) return@use
                        val safeKey = sanitizeRegionKey(regionKey)
                        writeSegmentsToDisk(safeKey, segments)
                        val allSegments =
                            synchronized(lock) {
                                regionSegments[safeKey] = segments
                                regionSegments.values.flatten()
                            }
                        grid = buildSpatialGrid(allSegments)
                        loadedFromDisk = true
                        Log.i(TAG, "Overpass refresh loaded ${segments.size} segments for '$safeKey' ($url)")
                        return@withContext true
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (err: OutOfMemoryError) {
                    Log.e(TAG, "Overpass parse OOM ($url): ${err.message}")
                } catch (err: Exception) {
                    Log.w(TAG, "Overpass refresh failed ($url): ${err.message}")
                }
            }
            false
        }

    fun clear() {
        synchronized(lock) {
            regionSegments.clear()
            grid = emptyMap()
            loadedFromDisk = true
        }
        storageDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(SPEED_LIMIT_EXT) || file.name.endsWith(".tmp"))) {
                file.delete()
            }
        }
    }

    private fun ensureLoaded() {
        if (loadedFromDisk) return
        synchronized(loadLock) {
            if (loadedFromDisk) return
            val loaded = LinkedHashMap<String, List<SpeedLimitSegment>>()
            val files = storageDir.listFiles().orEmpty()
            for (file in files) {
                if (!file.isFile || !file.name.endsWith(SPEED_LIMIT_EXT)) continue
                val key =
                    if (file.name == LEGACY_SPEED_LIMIT_FILE) {
                        REGION_BAHRAIN
                    } else if (file.name.startsWith(SPEED_LIMIT_PREFIX)) {
                        file.name.removePrefix(SPEED_LIMIT_PREFIX).removeSuffix(SPEED_LIMIT_EXT)
                    } else {
                        continue
                    }
                try {
                    val segments = readSegmentsFromDisk(file.readText(Charsets.UTF_8))
                    if (segments.isNotEmpty()) {
                        loaded[key] = segments
                    }
                } catch (err: Exception) {
                    Log.w(TAG, "Failed reading offline speed limits (${file.name}): ${err.message}")
                }
            }
            val allSegments =
                synchronized(lock) {
                    for ((k, v) in loaded) {
                        if (!regionSegments.containsKey(k)) {
                            regionSegments[k] = v
                        }
                    }
                    regionSegments.values.flatten()
                }
            if (allSegments.isNotEmpty()) {
                grid = buildSpatialGrid(allSegments)
            }
            loadedFromDisk = true
        }
    }

    private fun writeSegmentsToDisk(
        regionKey: String,
        segments: List<SpeedLimitSegment>,
    ) {
        if (!storageDir.exists()) storageDir.mkdirs()
        val payload =
            buildJsonArray {
                for (s in segments) {
                    add(
                        buildJsonArray {
                            add(JsonPrimitive(s.lat1))
                            add(JsonPrimitive(s.lon1))
                            add(JsonPrimitive(s.lat2))
                            add(JsonPrimitive(s.lon2))
                            add(JsonPrimitive(s.maxSpeedKmh))
                        },
                    )
                }
            }.toString()
        val fileName = "$SPEED_LIMIT_PREFIX$regionKey$SPEED_LIMIT_EXT"
        val target = File(storageDir, fileName)
        val tmp = File(storageDir, "$fileName.${System.nanoTime()}.tmp")
        tmp.writeText(payload, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun sanitizeRegionKey(raw: String): String =
        raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_").ifBlank { REGION_CUSTOM }

    companion object {
        private val holder =
            ProcessSingleton { context: Context ->
                OfflineSpeedLimitStore(File(context.applicationContext.filesDir, SPEED_LIMIT_DIR))
            }

        fun get(context: Context): OfflineSpeedLimitStore = holder.get(context)
    }
}

internal fun parseMaxSpeedKmh(raw: String?): Int? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim().lowercase(Locale.ROOT)
    val numberMatch = Regex("^(\\d{1,3})").find(trimmed) ?: return null
    val value = numberMatch.groupValues[1].toIntOrNull() ?: return null
    if (value !in 5..200) return null
    return if ("mph" in trimmed) (value * MPH_TO_KMH).roundToInt() else value
}

internal fun defaultSpeedLimitForHighway(highway: String?): Int? =
    when (highway?.trim()?.lowercase(Locale.ROOT)) {
        "motorway", "trunk" -> 100
        "primary" -> 80
        "secondary" -> 70
        "tertiary", "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link" -> 60
        "unclassified", "residential" -> 50
        "living_street" -> 30
        else -> null
    }

internal fun parseOverpassSegments(overpassJson: String): List<SpeedLimitSegment> {
    val root = Json.parseToJsonElement(overpassJson).jsonObject
    val elements = root["elements"] as? JsonArray ?: return emptyList()
    val result = ArrayList<SpeedLimitSegment>(elements.size * 3)
    for (el in elements) {
        val obj = el as? JsonObject ?: continue
        val tags = obj["tags"] as? JsonObject ?: continue
        val explicitSpeed = parseMaxSpeedKmh(tags["maxspeed"]?.jsonPrimitive?.content)
        val maxSpeedKmh =
            explicitSpeed
                ?: defaultSpeedLimitForHighway(tags["highway"]?.jsonPrimitive?.content)
                ?: continue
        val geom = obj["geometry"] as? JsonArray ?: continue
        if (geom.size < 2) continue
        var prevLat: Double? = null
        var prevLon: Double? = null
        for (pt in geom) {
            val ptObj = pt as? JsonObject ?: continue
            val lat = ptObj["lat"]?.jsonPrimitive?.doubleOrNull ?: continue
            val lon = ptObj["lon"]?.jsonPrimitive?.doubleOrNull ?: continue
            if (prevLat != null && prevLon != null) {
                result.add(SpeedLimitSegment(prevLat, prevLon, lat, lon, maxSpeedKmh))
            }
            prevLat = lat
            prevLon = lon
        }
    }
    return result
}

internal fun readSegmentsFromDisk(compactJson: String): List<SpeedLimitSegment> {
    val arr = Json.parseToJsonElement(compactJson).jsonArray
    val result = ArrayList<SpeedLimitSegment>(arr.size)
    for (item in arr) {
        val row = item as? JsonArray ?: continue
        if (row.size < 5) continue
        val lat1 = row[0].jsonPrimitive.doubleOrNull ?: continue
        val lon1 = row[1].jsonPrimitive.doubleOrNull ?: continue
        val lat2 = row[2].jsonPrimitive.doubleOrNull ?: continue
        val lon2 = row[3].jsonPrimitive.doubleOrNull ?: continue
        val speed = row[4].jsonPrimitive.intOrNull ?: continue
        result.add(SpeedLimitSegment(lat1, lon1, lat2, lon2, speed))
    }
    return result
}

/**
 * Index each segment into every grid cell covered by its bounding box so long
 * straight highway segments are never missed by a midpoint-only index.
 */
internal fun buildSpatialGrid(segments: List<SpeedLimitSegment>): Map<Long, List<SpeedLimitSegment>> {
    val buckets = HashMap<Long, MutableList<SpeedLimitSegment>>()
    for (seg in segments) {
        val minLatCell = cellIndex(min(seg.lat1, seg.lat2))
        val maxLatCell = min(cellIndex(max(seg.lat1, seg.lat2)), minLatCell + MAX_CELLS_PER_AXIS)
        val minLonCell = cellIndex(min(seg.lon1, seg.lon2))
        val maxLonCell = min(cellIndex(max(seg.lon1, seg.lon2)), minLonCell + MAX_CELLS_PER_AXIS)
        for (latCell in minLatCell..maxLatCell) {
            for (lonCell in minLonCell..maxLonCell) {
                val key = cellKey(latCell, lonCell)
                buckets.getOrPut(key) { ArrayList() }.add(seg)
            }
        }
    }
    return buckets
}

private fun cellIndex(deg: Double): Int = kotlin.math.floor(deg / GRID_CELL_DEG).toInt()

private fun cellKey(
    latCell: Int,
    lonCell: Int,
): Long = (latCell.toLong() shl 32) or (lonCell.toLong() and 0xFFFF_FFFFL)

private fun projectPointOntoSegment(
    lat: Double,
    lon: Double,
    seg: SpeedLimitSegment,
    cosLat: Double,
): Triple<Double, Double, Double> {
    val px = (lon - seg.lon1) * METERS_PER_DEG_LAT * cosLat
    val py = (lat - seg.lat1) * METERS_PER_DEG_LAT
    val dx = (seg.lon2 - seg.lon1) * METERS_PER_DEG_LAT * cosLat
    val dy = (seg.lat2 - seg.lat1) * METERS_PER_DEG_LAT
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-6) return Triple(hypot(px, py), seg.lat1, seg.lon1)
    val t = ((px * dx + py * dy) / lenSq).coerceIn(0.0, 1.0)
    val dist = hypot(px - t * dx, py - t * dy)
    val snappedLat = seg.lat1 + t * (seg.lat2 - seg.lat1)
    val snappedLon = seg.lon1 + t * (seg.lon2 - seg.lon1)
    return Triple(dist, snappedLat, snappedLon)
}

private fun pointToSegmentMeters(
    lat: Double,
    lon: Double,
    seg: SpeedLimitSegment,
    cosLat: Double,
): Double {
    val px = (lon - seg.lon1) * METERS_PER_DEG_LAT * cosLat
    val py = (lat - seg.lat1) * METERS_PER_DEG_LAT
    val dx = (seg.lon2 - seg.lon1) * METERS_PER_DEG_LAT * cosLat
    val dy = (seg.lat2 - seg.lat1) * METERS_PER_DEG_LAT
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-6) return hypot(px, py)
    val t = ((px * dx + py * dy) / lenSq).coerceIn(0.0, 1.0)
    return hypot(px - t * dx, py - t * dy)
}

private fun segmentBearingDeg(
    seg: SpeedLimitSegment,
    cosLat: Double,
): Double {
    val dx = (seg.lon2 - seg.lon1) * cosLat
    val dy = seg.lat2 - seg.lat1
    return (Math.toDegrees(atan2(dx, dy)) + 360.0) % 360.0
}

private fun bidirectionalAngleDiff(
    a: Double,
    b: Double,
): Double {
    val raw = abs((a - b + 540.0) % 360.0 - 180.0)
    return minOf(raw, abs(180.0 - raw))
}
