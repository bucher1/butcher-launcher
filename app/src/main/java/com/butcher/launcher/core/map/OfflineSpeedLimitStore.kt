package com.butcher.launcher.core.map

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.Log
import com.butcher.launcher.core.common.HttpClients
import com.butcher.launcher.core.common.ProcessSingleton
import com.butcher.launcher.core.common.butcherUserAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.FormBody
import okhttp3.Request
import java.io.File
import java.io.Reader
import java.io.StringReader
import java.net.Inet4Address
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
internal const val MAX_CACHED_SEGMENTS = 120_000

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
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(55, TimeUnit.SECONDS)
            .callTimeout(65, TimeUnit.SECONDS)
            .build()

    private val lock = Any()
    private val regionSegments = LinkedHashMap<String, List<SpeedLimitSegment>>()

    @Volatile
    private var grid: Map<Long, List<SpeedLimitSegment>> = emptyMap()

    @Volatile
    private var loadedFromDisk: Boolean = false

    fun hasData(): Boolean {
        ensureLoaded()
        return grid.isNotEmpty()
    }

    /** Return whether speed-limit segments exist near ([latitude], [longitude]). */
    fun hasDataNear(
        latitude: Double,
        longitude: Double,
    ): Boolean {
        ensureLoaded()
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
        ensureLoaded()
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
        return bestAlignedSpeed ?: bestAnySpeed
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
        ensureLoaded()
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
            val timeoutSec = if (spanDeg > 1.0) 50 else 35
            val highwayFilter =
                if (spanDeg > 5.0) {
                    "[\"highway\"~\"^(motorway|trunk|primary|secondary)(_link)?$\"]"
                } else {
                    "[\"highway\"]"
                }
            val query =
                "[out:json][timeout:$timeoutSec];" +
                    "way$highwayFilter[\"maxspeed\"]" +
                    "(${bounds.minLat},${bounds.minLon},${bounds.maxLat},${bounds.maxLon});" +
                    "out geom;"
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
                        val segments =
                            response.body.byteStream().bufferedReader(Charsets.UTF_8).use { reader ->
                                parseOverpassSegments(reader)
                            }
                        if (segments.isEmpty()) return@use
                        if (segments.size >= MAX_CACHED_SEGMENTS) {
                            Log.w(TAG, "Overpass response hit safety cap ($MAX_CACHED_SEGMENTS segments) ($url)")
                        }
                        val safeKey = sanitizeRegionKey(regionKey)
                        writeSegmentsToDisk(safeKey, segments)
                        synchronized(lock) {
                            regionSegments[safeKey] = segments
                            grid = buildSpatialGrid(regionSegments.values.flatten())
                            loadedFromDisk = true
                        }
                        Log.i(TAG, "Overpass refresh loaded ${segments.size} segments for '$safeKey' ($url)")
                        return@withContext true
                    }
                } catch (e: CancellationException) {
                    throw e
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
        synchronized(lock) {
            if (loadedFromDisk) return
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
                    val segments =
                        file.bufferedReader(Charsets.UTF_8).use { reader ->
                            readSegmentsFromDisk(reader)
                        }
                    if (segments.isNotEmpty()) {
                        regionSegments[key] = segments
                    }
                } catch (err: Exception) {
                    Log.w(TAG, "Failed reading offline speed limits (${file.name}): ${err.message}")
                }
            }
            if (regionSegments.isNotEmpty()) {
                grid = buildSpatialGrid(regionSegments.values.flatten())
            }
            loadedFromDisk = true
        }
    }

    private fun writeSegmentsToDisk(
        regionKey: String,
        segments: List<SpeedLimitSegment>,
    ) {
        if (!storageDir.exists()) storageDir.mkdirs()
        val fileName = "$SPEED_LIMIT_PREFIX$regionKey$SPEED_LIMIT_EXT"
        val target = File(storageDir, fileName)
        val tmp = File(storageDir, "$fileName.${System.nanoTime()}.tmp")
        try {
            tmp.bufferedWriter(Charsets.UTF_8).use { out ->
                out.write("[")
                for ((index, s) in segments.withIndex()) {
                    if (index > 0) out.write(",")
                    out.write("[")
                    out.write(s.lat1.toString())
                    out.write(",")
                    out.write(s.lon1.toString())
                    out.write(",")
                    out.write(s.lat2.toString())
                    out.write(",")
                    out.write(s.lon2.toString())
                    out.write(",")
                    out.write(s.maxSpeedKmh.toString())
                    out.write("]")
                }
                out.write("]")
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (err: Exception) {
            tmp.delete()
            throw err
        }
    }

    private fun sanitizeRegionKey(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { REGION_CUSTOM }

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
    val trimmed = raw.trim().lowercase()
    val numberMatch = Regex("^(\\d{1,3})").find(trimmed) ?: return null
    val value = numberMatch.groupValues[1].toIntOrNull() ?: return null
    if (value !in 5..200) return null
    return if ("mph" in trimmed) (value * MPH_TO_KMH).roundToInt() else value
}

internal fun parseOverpassSegments(overpassJson: String): List<SpeedLimitSegment> =
    parseOverpassSegments(StringReader(overpassJson))

internal fun parseOverpassSegments(
    reader: Reader,
    maxSegments: Int = MAX_CACHED_SEGMENTS,
): List<SpeedLimitSegment> {
    if (maxSegments <= 0) return emptyList()
    val result = ArrayList<SpeedLimitSegment>()
    val latBuf = DoubleList()
    val lonBuf = DoubleList()
    JsonReader(reader).use { jr ->
        if (jr.peek() != JsonToken.BEGIN_OBJECT) return emptyList()
        jr.beginObject()
        while (jr.hasNext() && result.size < maxSegments) {
            if (jr.nextName() == "elements" && jr.peek() == JsonToken.BEGIN_ARRAY) {
                jr.beginArray()
                while (jr.hasNext() && result.size < maxSegments) {
                    if (jr.peek() != JsonToken.BEGIN_OBJECT) {
                        jr.skipValue()
                        continue
                    }
                    readOverpassElement(jr, latBuf, lonBuf, result, maxSegments)
                }
                if (result.size >= maxSegments) {
                    // Stop reading once capped instead of draining multi-megabyte responses.
                    return result
                }
                jr.endArray()
            } else {
                jr.skipValue()
            }
        }
        if (result.size < maxSegments) {
            jr.endObject()
        }
    }
    return result
}

private fun readOverpassElement(
    jr: JsonReader,
    latBuf: DoubleList,
    lonBuf: DoubleList,
    out: MutableList<SpeedLimitSegment>,
    maxSegments: Int,
) {
    latBuf.clear()
    lonBuf.clear()
    var maxSpeedKmh: Int? = null
    jr.beginObject()
    while (jr.hasNext()) {
        when (jr.nextName()) {
            "tags" -> {
                if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                    jr.beginObject()
                    while (jr.hasNext()) {
                        if (jr.nextName() == "maxspeed") {
                            val raw =
                                if (jr.peek() == JsonToken.STRING) {
                                    jr.nextString()
                                } else {
                                    jr.skipValue()
                                    null
                                }
                            maxSpeedKmh = parseMaxSpeedKmh(raw)
                        } else {
                            jr.skipValue()
                        }
                    }
                    jr.endObject()
                } else {
                    jr.skipValue()
                }
            }

            "geometry" -> {
                if (jr.peek() == JsonToken.BEGIN_ARRAY) {
                    jr.beginArray()
                    while (jr.hasNext()) {
                        if (jr.peek() != JsonToken.BEGIN_OBJECT) {
                            jr.skipValue()
                            continue
                        }
                        var lat = Double.NaN
                        var lon = Double.NaN
                        jr.beginObject()
                        while (jr.hasNext()) {
                            when (jr.nextName()) {
                                "lat" -> lat = readDoubleOrNaN(jr)
                                "lon" -> lon = readDoubleOrNaN(jr)
                                else -> jr.skipValue()
                            }
                        }
                        jr.endObject()
                        if (lat.isFinite() && lon.isFinite()) {
                            latBuf.add(lat)
                            lonBuf.add(lon)
                        }
                    }
                    jr.endArray()
                } else {
                    jr.skipValue()
                }
            }

            else -> {
                jr.skipValue()
            }
        }
    }
    jr.endObject()

    val speed = maxSpeedKmh ?: return
    val count = latBuf.size
    if (count < 2) return
    for (i in 1 until count) {
        if (out.size >= maxSegments) return
        out.add(
            SpeedLimitSegment(
                lat1 = latBuf[i - 1],
                lon1 = lonBuf[i - 1],
                lat2 = latBuf[i],
                lon2 = lonBuf[i],
                maxSpeedKmh = speed,
            ),
        )
    }
}

private fun readDoubleOrNaN(jr: JsonReader): Double =
    if (jr.peek() == JsonToken.NUMBER || jr.peek() == JsonToken.STRING) {
        try {
            jr.nextDouble()
        } catch (_: Exception) {
            Double.NaN
        }
    } else {
        jr.skipValue()
        Double.NaN
    }

private fun readIntOrNull(jr: JsonReader): Int? =
    if (jr.peek() == JsonToken.NUMBER || jr.peek() == JsonToken.STRING) {
        try {
            jr.nextInt()
        } catch (_: Exception) {
            null
        }
    } else {
        jr.skipValue()
        null
    }

internal fun readSegmentsFromDisk(
    reader: Reader,
    maxSegments: Int = MAX_CACHED_SEGMENTS,
): List<SpeedLimitSegment> {
    if (maxSegments <= 0) return emptyList()
    val result = ArrayList<SpeedLimitSegment>()
    JsonReader(reader).use { jr ->
        if (jr.peek() != JsonToken.BEGIN_ARRAY) return emptyList()
        jr.beginArray()
        while (jr.hasNext() && result.size < maxSegments) {
            if (jr.peek() != JsonToken.BEGIN_ARRAY) {
                jr.skipValue()
                continue
            }
            jr.beginArray()
            val lat1 = if (jr.hasNext()) readDoubleOrNaN(jr) else Double.NaN
            val lon1 = if (jr.hasNext()) readDoubleOrNaN(jr) else Double.NaN
            val lat2 = if (jr.hasNext()) readDoubleOrNaN(jr) else Double.NaN
            val lon2 = if (jr.hasNext()) readDoubleOrNaN(jr) else Double.NaN
            val speed = if (jr.hasNext()) readIntOrNull(jr) else null
            while (jr.hasNext()) {
                jr.skipValue()
            }
            jr.endArray()
            if (lat1.isFinite() && lon1.isFinite() && lat2.isFinite() && lon2.isFinite() && speed != null) {
                result.add(SpeedLimitSegment(lat1, lon1, lat2, lon2, speed))
            }
        }
        if (result.size >= maxSegments) {
            return result
        }
        jr.endArray()
    }
    return result
}

private class DoubleList(
    initialCapacity: Int = 32,
) {
    private var data = DoubleArray(initialCapacity)
    var size: Int = 0
        private set

    fun clear() {
        size = 0
    }

    fun add(value: Double) {
        if (size == data.size) {
            data = data.copyOf(data.size * 2)
        }
        data[size++] = value
    }

    operator fun get(index: Int): Double = data[index]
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
