package com.butcher.launcher.core.weather

internal data class WeatherSnapshot(
    val temperatureC: Double,
    val symbolCode: String,
    val validAtEpochMs: Long,
    val fetchedAtEpochMs: Long,
)

internal data class WeatherForecastEntry(
    val timeEpochMs: Long,
    val temperatureC: Double,
    val symbolCode: String,
)
