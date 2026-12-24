package com.butcher.launcher.core.weather

import android.content.Context
import android.util.Log
import com.butcher.launcher.BuildConfig
import com.butcher.launcher.core.common.HttpClients
import com.butcher.launcher.core.common.ProcessSingleton
import com.butcher.launcher.core.common.butcherUserAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Request
import java.io.File
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val TAG = "WeatherRepository"
private const val WEATHER_CACHE_DIR = "weather_cache"
private const val FORECAST_FILE = "forecast_7d.json"
private const val ONLINE_REFRESH_INTERVAL_MS = 30 * 60 * 1000L
private const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000L
private const val LOCATION_SHIFT_DEG = 0.15

internal class WeatherRepository private constructor(
    context: Context,
) {
    private val cacheDir = File(context.applicationContext.filesDir, WEATHER_CACHE_DIR)
    private val httpClient =
        HttpClients
            .cached(context)
            .newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

    @Volatile
    private var cachedForecast: PersistedForecast? = null

    @Volatile
    private var loadedFromDisk: Boolean = false

    fun currentOfflineSnapshot(nowEpochMs: Long = System.currentTimeMillis()): WeatherSnapshot? {
        ensureLoaded()
        val forecast = cachedForecast ?: return null
        return resolveSnapshotFromForecast(forecast, nowEpochMs)
    }

    suspend fun refreshIfDue(
        lat: Double,
        lon: Double,
        online: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): WeatherSnapshot? {
        ensureLoaded()
        val existing = cachedForecast
        val locationMoved =
            existing != null &&
                (abs(existing.lat - lat) > LOCATION_SHIFT_DEG || abs(existing.lon - lon) > LOCATION_SHIFT_DEG)
        val isStale = existing == null || nowEpochMs - existing.fetchedAtEpochMs >= ONLINE_REFRESH_INTERVAL_MS

        if (!online || (!isStale && !locationMoved)) {
            return existing?.let { resolveSnapshotFromForecast(it, nowEpochMs) }
        }

        return withContext(Dispatchers.IO) {
            val latStr = String.format(Locale.US, "%.4f", lat)
            val lonStr = String.format(Locale.US, "%.4f", lon)
            val base = BuildConfig.WEATHER_BASE_URL.trimEnd('/')
            val url = "$base/weatherapi/locationforecast/2.0/compact?lat=$latStr&lon=$lonStr"
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", butcherUserAgent)
                    .header("Accept", "application/json")
                    .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "Weather HTTP ${response.code}")
                        return@withContext existing?.let { resolveSnapshotFromForecast(it, nowEpochMs) }
                    }
                    val body = response.body.string()
                    val entries = parseMetNorwayForecast7d(body, nowEpochMs)
                    if (entries.isNotEmpty()) {
                        val updated =
                            PersistedForecast(
                                lat = lat,
                                lon = lon,
                                fetchedAtEpochMs = nowEpochMs,
                                entries = entries,
                            )
                        cachedForecast = updated
                        writeForecastToDisk(updated)
                        resolveSnapshotFromForecast(updated, nowEpochMs)
                    } else {
                        existing?.let { resolveSnapshotFromForecast(it, nowEpochMs) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Exception) {
                Log.w(TAG, "Weather fetch failed: ${err.message}")
                existing?.let { resolveSnapshotFromForecast(it, nowEpochMs) }
            }
        }
    }

    private fun ensureLoaded() {
        if (loadedFromDisk) return
        synchronized(this) {
            if (loadedFromDisk) return
            val file = File(cacheDir, FORECAST_FILE)
            if (file.isFile) {
                try {
                    cachedForecast = readForecastFromDisk(file.readText(Charsets.UTF_8))
                } catch (err: Exception) {
                    Log.w(TAG, "Failed reading offline weather cache: ${err.message}")
                }
            }
            loadedFromDisk = true
        }
    }

    private fun writeForecastToDisk(forecast: PersistedForecast) {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val payload =
            buildJsonObject {
                put("lat", forecast.lat)
                put("lon", forecast.lon)
                put("fetchedAt", forecast.fetchedAtEpochMs)
                put(
                    "entries",
                    buildJsonArray {
                        for (e in forecast.entries) {
                            add(
                                buildJsonArray {
                                    add(JsonPrimitive(e.timeEpochMs))
                                    add(JsonPrimitive(e.temperatureC))
                                    add(JsonPrimitive(e.symbolCode))
                                },
                            )
                        }
                    },
                )
            }.toString()
        val target = File(cacheDir, FORECAST_FILE)
        val tmp = File(cacheDir, "$FORECAST_FILE.${System.nanoTime()}.tmp")
        tmp.writeText(payload, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        private val holder = ProcessSingleton(::WeatherRepository)

        fun get(context: Context): WeatherRepository = holder.get(context)
    }
}

internal data class PersistedForecast(
    val lat: Double,
    val lon: Double,
    val fetchedAtEpochMs: Long,
    val entries: List<WeatherForecastEntry>,
)

internal fun resolveSnapshotFromForecast(
    forecast: PersistedForecast,
    nowEpochMs: Long,
): WeatherSnapshot? {
    if (forecast.entries.isEmpty()) return null
    if (nowEpochMs - forecast.fetchedAtEpochMs > SEVEN_DAYS_MS) return null
    val best = forecast.entries.minByOrNull { abs(it.timeEpochMs - nowEpochMs) } ?: return null
    return WeatherSnapshot(
        temperatureC = best.temperatureC,
        symbolCode = best.symbolCode,
        validAtEpochMs = best.timeEpochMs,
        fetchedAtEpochMs = forecast.fetchedAtEpochMs,
    )
}

internal fun parseMetNorwayForecast7d(
    json: String,
    nowEpochMs: Long,
): List<WeatherForecastEntry> =
    try {
        val root = Json.parseToJsonElement(json).jsonObject
        val properties = root["properties"]?.jsonObject ?: return emptyList()
        val timeseries = properties["timeseries"]?.jsonArray ?: return emptyList()
        val horizonMs = nowEpochMs + SEVEN_DAYS_MS
        val result = ArrayList<WeatherForecastEntry>(timeseries.size)
        for (item in timeseries) {
            val obj = item.jsonObject
            val timeStr = obj["time"]?.jsonPrimitive?.content ?: continue
            val epochMs =
                try {
                    Instant.parse(timeStr).toEpochMilli()
                } catch (_: Exception) {
                    continue
                }
            if (epochMs > horizonMs) continue
            val data = obj["data"]?.jsonObject ?: continue
            val instant = data["instant"]?.jsonObject?.get("details")?.jsonObject ?: continue
            val tempC = instant["air_temperature"]?.jsonPrimitive?.doubleOrNull ?: continue
            val symbol =
                data["next_1_hours"]
                    ?.jsonObject
                    ?.get("summary")
                    ?.jsonObject
                    ?.get("symbol_code")
                    ?.jsonPrimitive
                    ?.content
                    ?: data["next_6_hours"]
                        ?.jsonObject
                        ?.get("summary")
                        ?.jsonObject
                        ?.get("symbol_code")
                        ?.jsonPrimitive
                        ?.content
                    ?: "clearsky_day"
            result.add(
                WeatherForecastEntry(
                    timeEpochMs = epochMs,
                    temperatureC = tempC,
                    symbolCode = symbol,
                ),
            )
        }
        result
    } catch (_: Exception) {
        emptyList()
    }

internal fun readForecastFromDisk(rawJson: String): PersistedForecast? =
    try {
        val obj = Json.parseToJsonElement(rawJson).jsonObject
        val lat = obj["lat"]?.jsonPrimitive?.doubleOrNull ?: return null
        val lon = obj["lon"]?.jsonPrimitive?.doubleOrNull ?: return null
        val fetchedAt = obj["fetchedAt"]?.jsonPrimitive?.longOrNull ?: return null
        val arr = obj["entries"] as? JsonArray ?: return null
        val entries = ArrayList<WeatherForecastEntry>(arr.size)
        for (el in arr) {
            val row = el as? JsonArray ?: continue
            if (row.size < 3) continue
            val timeMs = row[0].jsonPrimitive.longOrNull ?: continue
            val temp = row[1].jsonPrimitive.doubleOrNull ?: continue
            val sym = row[2].jsonPrimitive.content
            entries.add(WeatherForecastEntry(timeMs, temp, sym))
        }
        PersistedForecast(lat = lat, lon = lon, fetchedAtEpochMs = fetchedAt, entries = entries)
    } catch (_: Exception) {
        null
    }
