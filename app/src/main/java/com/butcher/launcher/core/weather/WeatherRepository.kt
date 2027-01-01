package com.butcher.launcher.core.weather

import android.content.Context
import android.util.Log
import com.butcher.launcher.BuildConfig
import com.butcher.launcher.core.common.HttpClients
import com.butcher.launcher.core.common.ProcessSingleton
import com.butcher.launcher.core.common.TrustedClock
import com.butcher.launcher.core.common.butcherUserAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.CacheControl
import okhttp3.Request
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val TAG = "WeatherRepository"
private const val WEATHER_CACHE_DIR = "weather_cache"
private const val FORECAST_FILE = "forecast_7d.json"
private const val OPEN_METEO_FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
private const val AVIATION_WEATHER_METAR_URL = "https://aviationweather.gov/api/data/metar"
private const val WIFI_REFRESH_INTERVAL_MS = 30 * 60 * 1000L
private const val METERED_REFRESH_INTERVAL_MS = 2 * 60 * 60 * 1000L
private const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000L
private const val LOCATION_SHIFT_DEG = 0.15
private const val METAR_BIAS_FADE_HOURS = 6.0
private const val METAR_WIND_BIAS_FADE_HOURS = 4.0
private const val MAX_METAR_BIAS_C = 5.0
private const val MAX_METAR_WIND_BIAS_KMH = 22.0
private const val MAX_METAR_AGE_MS = 3L * 60 * 60 * 1000L
private const val KNOTS_TO_KMH = 1.852
private const val GCC_STATION_MAX_KM = 85.0

internal enum class RegionalWeatherSource {
    OPEN_METEO_AUTO,
    MET_NORWAY,
}

internal fun resolveRegionalWeatherOrder(
    lat: Double,
    lon: Double,
): List<RegionalWeatherSource> {
    val isNordicRegion = lat in 54.0..72.0 && lon in 3.0..32.0
    return if (isNordicRegion) {
        listOf(RegionalWeatherSource.MET_NORWAY, RegionalWeatherSource.OPEN_METEO_AUTO)
    } else {
        listOf(RegionalWeatherSource.OPEN_METEO_AUTO, RegionalWeatherSource.MET_NORWAY)
    }
}

private data class AirportStation(
    val icao: String,
    val lat: Double,
    val lon: Double,
)

private data class MetarReading(
    val icao: String,
    val tempC: Double,
    val windSpeedKmh: Double? = null,
    val symbolOverride: String? = null,
)

private val GCC_AIRPORTS =
    listOf(
        AirportStation("OBBI", 26.2673, 50.6376), // Bahrain
        AirportStation("OEDR", 26.2654, 50.1520), // Dhahran
        AirportStation("OEDF", 26.4712, 49.7979), // Dammam
        AirportStation("OTHH", 25.2731, 51.6081), // Doha Hamad
        AirportStation("OMDB", 25.2528, 55.3644), // Dubai
        AirportStation("OMAA", 24.4330, 54.6511), // Abu Dhabi
        AirportStation("OMSJ", 25.3286, 55.5172), // Sharjah
        AirportStation("OKKK", 29.2266, 47.9689), // Kuwait
        AirportStation("OOMS", 23.5933, 58.2844), // Muscat
        AirportStation("OERK", 24.9576, 46.6988), // Riyadh
        AirportStation("OEJN", 21.6796, 39.1565), // Jeddah
    )

internal class WeatherRepository private constructor(
    context: Context,
) {
    private val cacheDir = File(context.applicationContext.filesDir, WEATHER_CACHE_DIR)
    private val httpClient =
        HttpClients.plain
            .newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

    @Volatile
    private var cachedForecast: PersistedForecast? = null

    @Volatile
    private var loadedFromDisk: Boolean = false

    suspend fun preload() =
        withContext(Dispatchers.IO) {
            ensureLoaded()
        }

    fun currentOfflineSnapshot(nowEpochMs: Long = System.currentTimeMillis()): WeatherSnapshot? {
        val forecast = cachedForecast ?: return null
        return resolveSnapshotFromForecast(forecast, nowEpochMs)
    }

    fun currentOfflineForecastSummary(nowEpochMs: Long = System.currentTimeMillis()): WeatherForecastSummary? {
        val forecast = cachedForecast ?: return null
        return buildForecastSummary(forecast, nowEpochMs)
    }

    suspend fun refreshIfDue(
        lat: Double,
        lon: Double,
        online: Boolean,
        metered: Boolean = false,
        force: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): WeatherSnapshot? {
        withContext(Dispatchers.IO) { ensureLoaded() }
        val existing = cachedForecast
        val locationMoved =
            existing != null &&
                (abs(existing.lat - lat) > LOCATION_SHIFT_DEG || abs(existing.lon - lon) > LOCATION_SHIFT_DEG)
        val intervalMs = if (metered) METERED_REFRESH_INTERVAL_MS else WIFI_REFRESH_INTERVAL_MS
        val isStale =
            existing == null ||
                isWeatherCacheStale(
                    fetchedAtEpochMs = existing.fetchedAtEpochMs,
                    nowEpochMs = nowEpochMs,
                    intervalMs = intervalMs,
                )

        if (!online || (!force && !isStale && !locationMoved)) {
            return existing?.let { resolveSnapshotFromForecast(it, nowEpochMs) }
        }

        val orderedSources = resolveRegionalWeatherOrder(lat, lon)

        return withContext(Dispatchers.IO) {
            for (source in orderedSources) {
                val baseEntries =
                    when (source) {
                        RegionalWeatherSource.OPEN_METEO_AUTO -> fetchOpenMeteo(lat, lon, nowEpochMs, force)
                        RegionalWeatherSource.MET_NORWAY -> fetchMetNorway(lat, lon, nowEpochMs, force)
                    }
                if (baseEntries.isNotEmpty()) {
                    val metar = fetchNearestMetarOrNull(lat, lon, nowEpochMs, force)
                    val calibratedEntries =
                        if (metar != null) {
                            applyMetarObservation(baseEntries, metar, nowEpochMs)
                        } else {
                            baseEntries
                        }
                    val updated =
                        PersistedForecast(
                            lat = lat,
                            lon = lon,
                            fetchedAtEpochMs = nowEpochMs,
                            provider = source.name,
                            stationId = metar?.icao,
                            entries = calibratedEntries,
                        )
                    writeForecastToDisk(updated)
                    cachedForecast = updated
                    return@withContext resolveSnapshotFromForecast(updated, nowEpochMs)
                }
            }
            // Both primary and fallback failed: keep existing offline cache intact.
            existing?.let { resolveSnapshotFromForecast(it, nowEpochMs) }
        }
    }

    private fun fetchOpenMeteo(
        lat: Double,
        lon: Double,
        nowEpochMs: Long,
        forceNetwork: Boolean = false,
    ): List<WeatherForecastEntry> {
        val latStr = String.format(Locale.US, "%.4f", lat)
        val lonStr = String.format(Locale.US, "%.4f", lon)
        val url =
            "$OPEN_METEO_FORECAST_URL?latitude=$latStr&longitude=$lonStr" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code,is_day" +
                "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code,is_day" +
                "&forecast_days=7&timeformat=unixtime&timezone=UTC"
        val body = executeGetOrNull(url, "OPEN_METEO", forceNetwork) ?: return emptyList()
        return parseOpenMeteoForecast7d(body, nowEpochMs)
    }

    private fun fetchMetNorway(
        lat: Double,
        lon: Double,
        nowEpochMs: Long,
        forceNetwork: Boolean = false,
    ): List<WeatherForecastEntry> {
        val latStr = String.format(Locale.US, "%.4f", lat)
        val lonStr = String.format(Locale.US, "%.4f", lon)
        val base = BuildConfig.WEATHER_BASE_URL.trimEnd('/')
        val url = "$base/weatherapi/locationforecast/2.0/compact?lat=$latStr&lon=$lonStr"
        val body = executeGetOrNull(url, "MET_NORWAY", forceNetwork) ?: return emptyList()
        return parseMetNorwayForecast7d(body, nowEpochMs)
    }

    private fun fetchNearestMetarOrNull(
        lat: Double,
        lon: Double,
        nowEpochMs: Long,
        forceNetwork: Boolean = false,
    ): MetarReading? {
        val nearestGcc =
            GCC_AIRPORTS
                .map { it to approxDistanceKm(lat, lon, it.lat, it.lon) }
                .minByOrNull { it.second }
        val url =
            if (nearestGcc != null && nearestGcc.second <= GCC_STATION_MAX_KM) {
                "$AVIATION_WEATHER_METAR_URL?ids=${nearestGcc.first.icao}&format=json"
            } else {
                val minLat = String.format(Locale.US, "%.3f", (lat - 0.6).coerceIn(-89.0, 89.0))
                val maxLat = String.format(Locale.US, "%.3f", (lat + 0.6).coerceIn(-89.0, 89.0))
                val minLon = String.format(Locale.US, "%.3f", (lon - 0.6).coerceIn(-179.0, 179.0))
                val maxLon = String.format(Locale.US, "%.3f", (lon + 0.6).coerceIn(-179.0, 179.0))
                "$AVIATION_WEATHER_METAR_URL?bbox=$minLat,$minLon,$maxLat,$maxLon&format=json"
            }
        val body = executeGetOrNull(url, "NOAA_METAR", forceNetwork) ?: return null
        return parseMetarJson(body, lat, lon, nowEpochMs)
    }

    private fun executeGetOrNull(
        url: String,
        label: String,
        forceNetwork: Boolean = false,
    ): String? {
        val builder =
            Request
                .Builder()
                .url(url)
                .header("User-Agent", butcherUserAgent)
                .header("Accept", "application/json")
        if (forceNetwork) {
            builder.cacheControl(CacheControl.FORCE_NETWORK)
        }
        val request = builder.build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                TrustedClock.recordNetworkTime(response.headers["Date"])
                if (response.code == 204) return null
                if (!response.isSuccessful) {
                    Log.w(TAG, "Weather [$label] HTTP ${response.code}")
                    return null
                }
                response.body.string().takeIf { it.isNotBlank() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (err: Exception) {
            Log.w(TAG, "Weather [$label] fetch failed: ${err.message}")
            null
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

    private fun writeForecastToDisk(forecast: PersistedForecast): Boolean {
        if (!cacheDir.exists() && !cacheDir.mkdirs()) return false
        val payload =
            buildJsonObject {
                put("lat", forecast.lat)
                put("lon", forecast.lon)
                put("fetchedAt", forecast.fetchedAtEpochMs)
                put("provider", forecast.provider)
                forecast.stationId?.let { put("stationId", it) }
                put(
                    "entries",
                    buildJsonArray {
                        for (e in forecast.entries) {
                            add(
                                buildJsonArray {
                                    add(JsonPrimitive(e.timeEpochMs))
                                    add(JsonPrimitive(e.temperatureC))
                                    add(JsonPrimitive(e.symbolCode))
                                    if (e.apparentTempC != null || e.humidityPct != null || e.windSpeedKmh != null) {
                                        add(e.apparentTempC?.let(::JsonPrimitive) ?: JsonNull)
                                        add(e.humidityPct?.let(::JsonPrimitive) ?: JsonNull)
                                        add(e.windSpeedKmh?.let(::JsonPrimitive) ?: JsonNull)
                                    }
                                },
                            )
                        }
                    },
                )
            }.toString()
        val target = File(cacheDir, FORECAST_FILE)
        val tmp = File(cacheDir, "$FORECAST_FILE.${System.nanoTime()}.tmp")
        return try {
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            true
        } catch (err: Exception) {
            tmp.delete()
            Log.w(TAG, "Failed writing offline weather cache: ${err.message}")
            false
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
    val provider: String = RegionalWeatherSource.OPEN_METEO_AUTO.name,
    val stationId: String? = null,
    val entries: List<WeatherForecastEntry>,
)

internal fun isWeatherCacheStale(
    fetchedAtEpochMs: Long,
    nowEpochMs: Long,
    intervalMs: Long,
): Boolean = nowEpochMs < fetchedAtEpochMs || nowEpochMs - fetchedAtEpochMs >= intervalMs

internal fun resolveSnapshotFromForecast(
    forecast: PersistedForecast,
    nowEpochMs: Long,
): WeatherSnapshot? {
    if (forecast.entries.isEmpty()) return null
    if (abs(nowEpochMs - forecast.fetchedAtEpochMs) > SEVEN_DAYS_MS) return null
    val best = forecast.entries.minByOrNull { abs(it.timeEpochMs - nowEpochMs) } ?: return null
    return WeatherSnapshot(
        temperatureC = best.temperatureC,
        symbolCode = best.symbolCode,
        validAtEpochMs = best.timeEpochMs,
        fetchedAtEpochMs = forecast.fetchedAtEpochMs,
        stationId = forecast.stationId,
        apparentTempC = best.apparentTempC,
        humidityPct = best.humidityPct,
        windSpeedKmh = best.windSpeedKmh,
    )
}

internal fun buildForecastSummary(
    forecast: PersistedForecast,
    nowEpochMs: Long,
): WeatherForecastSummary? {
    if (forecast.entries.isEmpty()) return null
    if (abs(nowEpochMs - forecast.fetchedAtEpochMs) > SEVEN_DAYS_MS) return null
    val zone = ZoneId.systemDefault()
    val hourly =
        forecast.entries
            .filter { it.timeEpochMs >= nowEpochMs - 30 * 60_000L }
            .groupBy { it.timeEpochMs / 3_600_000L }
            .toSortedMap()
            .values
            .mapNotNull { bucket -> bucket.minByOrNull { abs(it.timeEpochMs - nowEpochMs) } }
            .take(12)

    val todayStartMs =
        Instant
            .ofEpochMilli(nowEpochMs)
            .atZone(zone)
            .toLocalDate()
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
    val byDay =
        forecast.entries
            .filter { it.timeEpochMs >= todayStartMs }
            .groupBy { Instant.ofEpochMilli(it.timeEpochMs).atZone(zone).toLocalDate() }
            .toSortedMap()

    val daily =
        byDay.entries.take(5).mapNotNull { (localDate, dayEntries) ->
            if (dayEntries.isEmpty()) return@mapNotNull null
            val minT = dayEntries.minOf { it.temperatureC }
            val maxT = dayEntries.maxOf { it.temperatureC }
            val middayTarget = localDate
                .atTime(13, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
            val representative = dayEntries.minByOrNull { abs(it.timeEpochMs - middayTarget) } ?: dayEntries.first()
            val dayStartMs = localDate.atStartOfDay(zone).toInstant().toEpochMilli()
            DailyForecastEntry(
                dayEpochMs = dayStartMs,
                minTempC = minT,
                maxTempC = maxT,
                symbolCode = representative.symbolCode,
            )
        }

    return WeatherForecastSummary(
        hourly = hourly,
        daily = daily,
        stationId = forecast.stationId,
        providerName = forecast.provider,
    )
}

internal fun applyMetarBias(
    entries: List<WeatherForecastEntry>,
    metarTempC: Double,
    nowEpochMs: Long,
): List<WeatherForecastEntry> {
    if (entries.isEmpty() || !metarTempC.isFinite()) return entries
    val closest = entries.minByOrNull { abs(it.timeEpochMs - nowEpochMs) } ?: return entries
    val bias = (metarTempC - closest.temperatureC).coerceIn(-MAX_METAR_BIAS_C, MAX_METAR_BIAS_C)
    return entries.map { entry ->
        val deltaHours = (entry.timeEpochMs - nowEpochMs) / 3_600_000.0
        if (deltaHours in -1.5..METAR_BIAS_FADE_HOURS) {
            val weight = ((METAR_BIAS_FADE_HOURS - deltaHours.coerceAtLeast(0.0)) / METAR_BIAS_FADE_HOURS)
                .coerceIn(0.0, 1.0)
            val delta = bias * weight
            entry.copy(
                temperatureC = entry.temperatureC + delta,
                apparentTempC = entry.apparentTempC?.let { it + delta },
            )
        } else {
            entry
        }
    }
}

internal fun applyMetarWindBias(
    entries: List<WeatherForecastEntry>,
    metarWindKmh: Double,
    nowEpochMs: Long,
): List<WeatherForecastEntry> {
    if (entries.isEmpty() || !metarWindKmh.isFinite() || metarWindKmh < 0.0) return entries
    val closest = entries.minByOrNull { abs(it.timeEpochMs - nowEpochMs) } ?: return entries
    val baseWind = closest.windSpeedKmh
    val windBias =
        if (baseWind != null && baseWind.isFinite()) {
            (metarWindKmh - baseWind).coerceIn(-MAX_METAR_WIND_BIAS_KMH, MAX_METAR_WIND_BIAS_KMH)
        } else {
            0.0
        }
    return entries.map { entry ->
        val deltaHours = (entry.timeEpochMs - nowEpochMs) / 3_600_000.0
        if (deltaHours in -1.5..METAR_WIND_BIAS_FADE_HOURS) {
            val weight =
                ((METAR_WIND_BIAS_FADE_HOURS - deltaHours.coerceAtLeast(0.0)) / METAR_WIND_BIAS_FADE_HOURS)
                    .coerceIn(0.0, 1.0)
            val adjusted =
                entry.windSpeedKmh?.takeIf { it.isFinite() }?.let { w ->
                    (w + windBias * weight).coerceAtLeast(0.0)
                } ?: if (entry.timeEpochMs == closest.timeEpochMs) metarWindKmh else null
            entry.copy(windSpeedKmh = adjusted)
        } else {
            entry
        }
    }
}

private fun applyMetarObservation(
    entries: List<WeatherForecastEntry>,
    metar: MetarReading,
    nowEpochMs: Long,
): List<WeatherForecastEntry> {
    val tempAdjusted = applyMetarBias(entries, metar.tempC, nowEpochMs)
    val windAdjusted =
        metar.windSpeedKmh?.let { windKmh ->
            applyMetarWindBias(tempAdjusted, windKmh, nowEpochMs)
        } ?: tempAdjusted
    if (metar.symbolOverride == null) return windAdjusted
    return windAdjusted.map { entry ->
        val deltaHours = (entry.timeEpochMs - nowEpochMs) / 3_600_000.0
        if (deltaHours in -1.0..1.0) {
            val suffix =
                when {
                    entry.symbolCode.endsWith("_night") -> "_night"
                    entry.symbolCode.endsWith("_day") -> "_day"
                    else -> ""
                }
            entry.copy(symbolCode = metar.symbolOverride + suffix)
        } else {
            entry
        }
    }
}

private fun metarWxToSymbolOverride(wxString: String?): String? {
    val tokens =
        wxString
            ?.uppercase(Locale.US)
            ?.split(Regex("\\s+"))
            ?.filter { it.isNotBlank() }
            .orEmpty()
    if (tokens.isEmpty()) return null
    return when {
        tokens.any { "TS" in it } -> "thunderstorm"
        tokens.any { it.startsWith("+") && ("RA" in it || "SHRA" in it) } -> "heavyrain"
        tokens.any { it.startsWith("-") && ("RA" in it || "SHRA" in it) } -> "lightrain"
        tokens.any { "SHRA" in it } -> "rainshowers"
        tokens.any { "RA" in it } -> "rain"
        tokens.any { "DZ" in it } -> "drizzle"
        tokens.any { "SN" in it || "SG" in it } -> "snow"
        tokens.any { "PL" in it || "GR" in it || "GS" in it } -> "sleet"
        tokens.any { "DU" in it || "SA" in it || "SS" in it || "DS" in it } -> "dust"
        tokens.any { "HZ" in it } -> "haze"
        tokens.any { "FG" in it || "BR" in it } -> "fog"
        else -> null
    }
}

private fun parseMetarJson(
    rawJson: String,
    lat: Double,
    lon: Double,
    nowEpochMs: Long,
): MetarReading? =
    try {
        val arr = Json.parseToJsonElement(rawJson).jsonArray
        var best: MetarReading? = null
        var bestDist = Double.MAX_VALUE
        for (el in arr) {
            val obj = el.jsonObject
            val icao = obj["icaoId"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: continue
            val temp = obj["temp"]?.jsonPrimitive?.doubleOrNull ?: continue
            if (!temp.isFinite()) continue
            val obsTimeSec = obj["obsTime"]?.jsonPrimitive?.longOrNull
            if (obsTimeSec != null && obsTimeSec > 0L) {
                val ageMs = nowEpochMs - obsTimeSec * 1_000L
                if (ageMs > MAX_METAR_AGE_MS || ageMs < -30 * 60_000L) continue
            }
            val windKt = obj["wspd"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it >= 0.0 }
            val gustKt = obj["wgst"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 }
            val effectiveWindKt =
                when {
                    windKt != null && gustKt != null && gustKt > windKt -> (windKt + gustKt) * 0.5
                    windKt != null -> windKt
                    else -> gustKt
                }
            val windKmh = effectiveWindKt?.times(KNOTS_TO_KMH)
            val wxString = obj["wxString"]?.jsonPrimitive?.content
            val symbolOverride = metarWxToSymbolOverride(wxString)
            val sLat = obj["lat"]?.jsonPrimitive?.doubleOrNull
            val sLon = obj["lon"]?.jsonPrimitive?.doubleOrNull
            val dist = if (sLat != null && sLon != null) approxDistanceKm(lat, lon, sLat, sLon) else 0.0
            if (dist < bestDist) {
                bestDist = dist
                best =
                    MetarReading(
                        icao = icao,
                        tempC = temp,
                        windSpeedKmh = windKmh,
                        symbolOverride = symbolOverride,
                    )
            }
        }
        best
    } catch (_: Exception) {
        null
    }

private fun approxDistanceKm(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double,
): Double {
    val dLat = (lat2 - lat1) * 111.32
    val dLon = (lon2 - lon1) * 111.32 * cos(Math.toRadians((lat1 + lat2) / 2.0)).coerceAtLeast(0.1)
    return hypot(dLat, dLon)
}

internal fun parseOpenMeteoForecast7d(
    json: String,
    nowEpochMs: Long,
): List<WeatherForecastEntry> =
    try {
        val root = Json.parseToJsonElement(json).jsonObject
        val hourly = root["hourly"]?.jsonObject ?: return emptyList()
        val times = hourly["time"]?.jsonArray ?: return emptyList()
        val temps = hourly["temperature_2m"]?.jsonArray ?: return emptyList()
        val apparentTemps = hourly["apparent_temperature"]?.jsonArray
        val humidities = hourly["relative_humidity_2m"]?.jsonArray
        val windSpeeds = hourly["wind_speed_10m"]?.jsonArray
        val codes = hourly["weather_code"]?.jsonArray
        val isDays = hourly["is_day"]?.jsonArray
        val horizonMs = nowEpochMs + SEVEN_DAYS_MS
        val count = minOf(times.size, temps.size)
        val result = ArrayList<WeatherForecastEntry>(count + 1)

        root["current"]?.jsonObject?.let { current ->
            val curTimeSec = current["time"]?.jsonPrimitive?.longOrNull
            val curTemp = current["temperature_2m"]?.jsonPrimitive?.doubleOrNull
            if (curTimeSec != null && curTemp != null && curTemp.isFinite()) {
                val wmo = current["weather_code"]?.jsonPrimitive?.intOrNull ?: 0
                val isDay = (current["is_day"]?.jsonPrimitive?.intOrNull ?: 1) != 0
                val curApp = current["apparent_temperature"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() }
                val curHum =
                    current["relative_humidity_2m"]
                        ?.jsonPrimitive
                        ?.doubleOrNull
                        ?.takeIf { it.isFinite() }
                        ?.roundToInt()
                val curWind = current["wind_speed_10m"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() }
                result.add(
                    WeatherForecastEntry(
                        timeEpochMs = curTimeSec * 1_000L,
                        temperatureC = curTemp,
                        symbolCode = wmoToSymbolCode(wmo, isDay),
                        apparentTempC = curApp,
                        humidityPct = curHum,
                        windSpeedKmh = curWind,
                    ),
                )
            }
        }

        for (i in 0 until count) {
            val sec = times[i].jsonPrimitive.longOrNull ?: continue
            val epochMs = sec * 1_000L
            if (epochMs > horizonMs) continue
            val tempC = temps[i].jsonPrimitive.doubleOrNull ?: continue
            val wmoCode = codes?.getOrNull(i)?.jsonPrimitive?.intOrNull ?: 0
            val isDay = (isDays?.getOrNull(i)?.jsonPrimitive?.intOrNull ?: 1) != 0
            val appC = apparentTemps
                ?.getOrNull(i)
                ?.jsonPrimitive
                ?.doubleOrNull
                ?.takeIf { it.isFinite() }
            val humPct =
                humidities
                    ?.getOrNull(i)
                    ?.jsonPrimitive
                    ?.doubleOrNull
                    ?.takeIf { it.isFinite() }
                    ?.roundToInt()
            val windKmh = windSpeeds
                ?.getOrNull(i)
                ?.jsonPrimitive
                ?.doubleOrNull
                ?.takeIf { it.isFinite() }
            result.add(
                WeatherForecastEntry(
                    timeEpochMs = epochMs,
                    temperatureC = tempC,
                    symbolCode = wmoToSymbolCode(wmoCode, isDay),
                    apparentTempC = appC,
                    humidityPct = humPct,
                    windSpeedKmh = windKmh,
                ),
            )
        }
        result
    } catch (_: Exception) {
        emptyList()
    }

internal fun wmoToSymbolCode(
    wmoCode: Int,
    isDay: Boolean,
): String {
    val suffix = if (isDay) "_day" else "_night"
    return when (wmoCode) {
        0 -> "clearsky$suffix"
        1 -> "fair$suffix"
        2 -> "partlycloudy$suffix"
        3 -> "cloudy$suffix"
        45, 48 -> "fog$suffix"
        51, 53, 55, 56, 57 -> "drizzle$suffix"
        61 -> "lightrain$suffix"
        63, 66, 67 -> "rain$suffix"
        65 -> "heavyrain$suffix"
        80, 81, 82 -> "rainshowers$suffix"
        71, 73, 75, 77, 85, 86 -> "snow$suffix"
        95, 96, 99 -> "thunderstorm$suffix"
        else -> "partlycloudy$suffix"
    }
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
            val humPct =
                instant["relative_humidity"]
                    ?.jsonPrimitive
                    ?.doubleOrNull
                    ?.takeIf { it.isFinite() }
                    ?.roundToInt()
            val windKmh =
                instant["wind_speed"]
                    ?.jsonPrimitive
                    ?.doubleOrNull
                    ?.takeIf { it.isFinite() }
                    ?.times(3.6)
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
                    humidityPct = humPct,
                    windSpeedKmh = windKmh,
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
        val provider = obj["provider"]?.jsonPrimitive?.content ?: RegionalWeatherSource.MET_NORWAY.name
        val stationId = obj["stationId"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        val arr = obj["entries"] as? JsonArray ?: return null
        val entries = ArrayList<WeatherForecastEntry>(arr.size)
        for (el in arr) {
            val row = el as? JsonArray ?: continue
            if (row.size < 3) continue
            val timeMs = row[0].jsonPrimitive.longOrNull ?: continue
            val temp = row[1].jsonPrimitive.doubleOrNull ?: continue
            val sym = row[2].jsonPrimitive.content
            val apparent = row
                .getOrNull(3)
                ?.jsonPrimitive
                ?.doubleOrNull
                ?.takeIf { it.isFinite() }
            val humidity = row.getOrNull(4)?.jsonPrimitive?.intOrNull
            val wind = row
                .getOrNull(5)
                ?.jsonPrimitive
                ?.doubleOrNull
                ?.takeIf { it.isFinite() }
            entries.add(WeatherForecastEntry(timeMs, temp, sym, apparent, humidity, wind))
        }
        PersistedForecast(
            lat = lat,
            lon = lon,
            fetchedAtEpochMs = fetchedAt,
            provider = provider,
            stationId = stationId,
            entries = entries,
        )
    } catch (_: Exception) {
        null
    }
