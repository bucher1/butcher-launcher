package com.butcher.launcher.core.weather

internal data class WeatherSnapshot(
    val temperatureC: Double,
    val symbolCode: String,
    val validAtEpochMs: Long,
    val fetchedAtEpochMs: Long,
    val stationId: String? = null,
    val apparentTempC: Double? = null,
    val humidityPct: Int? = null,
    val windSpeedKmh: Double? = null,
)

internal data class WeatherForecastEntry(
    val timeEpochMs: Long,
    val temperatureC: Double,
    val symbolCode: String,
    val apparentTempC: Double? = null,
    val humidityPct: Int? = null,
    val windSpeedKmh: Double? = null,
)

internal data class DailyForecastEntry(
    val dayEpochMs: Long,
    val minTempC: Double,
    val maxTempC: Double,
    val symbolCode: String,
)

internal data class WeatherForecastSummary(
    val hourly: List<WeatherForecastEntry>,
    val daily: List<DailyForecastEntry>,
    val stationId: String? = null,
    val providerName: String = "",
)
