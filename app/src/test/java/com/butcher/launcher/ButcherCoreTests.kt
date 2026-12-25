package com.butcher.launcher

import com.butcher.launcher.core.common.celsiusToDisplayTemp
import com.butcher.launcher.core.common.kmhToDisplayLimit
import com.butcher.launcher.core.common.mpsToDisplaySpeed
import com.butcher.launcher.core.location.SpeedSmoother
import com.butcher.launcher.core.location.isDegradedStationaryDrift
import com.butcher.launcher.core.map.BahrainBounds
import com.butcher.launcher.core.map.SpeedLimitSegment
import com.butcher.launcher.core.map.boundsAround
import com.butcher.launcher.core.map.buildSpatialGrid
import com.butcher.launcher.core.map.defaultSpeedLimitForHighway
import com.butcher.launcher.core.map.parseMaxSpeedKmh
import com.butcher.launcher.core.map.parseOverpassSegments
import com.butcher.launcher.core.map.readSegmentsFromDisk
import com.butcher.launcher.core.map.tilesInBounds
import com.butcher.launcher.core.music.formatSongTime
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.HudLayoutStyle
import com.butcher.launcher.core.settings.SpeedUnitPreference
import com.butcher.launcher.core.settings.TempUnitPreference
import com.butcher.launcher.core.settings.ThemePreset
import com.butcher.launcher.core.settings.WeatherProvider
import com.butcher.launcher.core.weather.PersistedForecast
import com.butcher.launcher.core.weather.WeatherForecastEntry
import com.butcher.launcher.core.weather.applyMetarBias
import com.butcher.launcher.core.weather.buildForecastSummary
import com.butcher.launcher.core.weather.parseMetNorwayForecast7d
import com.butcher.launcher.core.weather.resolveSnapshotFromForecast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.StringReader
import java.time.Instant
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class ButcherCoreTests {
    @Test
    fun defaultsAreMetricAndAutoLocaleResolvesMetricAndImperialCorrectly() {
        val defaults = ButcherSettings()
        assertEquals(SpeedUnitPreference.KMH, defaults.speedUnit)
        assertEquals(TempUnitPreference.CELSIUS, defaults.tempUnit)
        assertEquals(WeatherProvider.LIVE_METAR_OPEN_METEO, defaults.weatherProvider)
        assertEquals(ThemePreset.OBSIDIAN_STEEL, defaults.themePreset)
        assertEquals(ThemePreset.ARCTIC_SILVER, defaults.dayThemePreset)
        assertEquals(ThemePreset.OBSIDIAN_STEEL, defaults.nightThemePreset)
        assertEquals(HudLayoutStyle.FLOATING_GLASS, defaults.hudLayout)
        assertEquals(1, HudLayoutStyle.entries.size)
        assertTrue(defaults.showTripWhenIdle)
        assertEquals(0, defaults.musicAutoHideSeconds)
        assertEquals(0, defaults.overspeedBufferUnits)
        assertFalse(defaults.allowMeteredDownloads)
        assertFalse(defaults.onboardingCompleted)
        assertFalse(defaults.resolveUseMph(Locale.US))
        assertFalse(defaults.resolveUseFahrenheit(Locale.US))
        assertFalse(defaults.resolveUseMph(Locale.UK))
        assertFalse(defaults.resolveUseFahrenheit(Locale.UK))

        val auto =
            ButcherSettings(
                speedUnit = SpeedUnitPreference.AUTO,
                tempUnit = TempUnitPreference.AUTO,
            )
        val bahrain = Locale
            .Builder()
            .setLanguage("en")
            .setRegion("BH")
            .build()
        assertFalse(auto.resolveUseMph(bahrain))
        assertFalse(auto.resolveUseFahrenheit(bahrain))
        assertTrue(auto.resolveUseMph(Locale.US))
        assertTrue(auto.resolveUseFahrenheit(Locale.US))
        assertTrue(auto.resolveUseMph(Locale.UK))
        assertFalse(auto.resolveUseFahrenheit(Locale.UK))

        val forcedImperial =
            ButcherSettings(
                speedUnit = SpeedUnitPreference.MPH,
                tempUnit = TempUnitPreference.FAHRENHEIT,
            )
        assertTrue(forcedImperial.resolveUseMph(bahrain))
        assertTrue(forcedImperial.resolveUseFahrenheit(bahrain))
    }

    @Test
    fun unitConversionsAreAccurateAndGuardNonFiniteInputs() {
        assertEquals(100, mpsToDisplaySpeed(27.7778f, useMph = false))
        assertEquals(62, mpsToDisplaySpeed(27.7778f, useMph = true))
        assertEquals(0, mpsToDisplaySpeed(Float.NaN, useMph = false))
        assertEquals(50, kmhToDisplayLimit(80, useMph = true))
        assertEquals(80, kmhToDisplayLimit(80, useMph = false))
        assertEquals(77, celsiusToDisplayTemp(25.0, useFahrenheit = true))
        assertEquals(25, celsiusToDisplayTemp(25.0, useFahrenheit = false))
        assertEquals(0, celsiusToDisplayTemp(Double.NaN, useFahrenheit = false))
    }

    @Test
    fun songTimeFormattingMatchesExpectedMinutesAndHours() {
        assertEquals("0:00", formatSongTime(0L))
        assertEquals("1:42", formatSongTime(102_000L))
        assertEquals("3:15", formatSongTime(195_000L))
        assertEquals("1:05:09", formatSongTime(3_909_000L))
    }

    @Test
    fun speedSmootherSuppressesStationaryDrift() {
        val smoother = SpeedSmoother()
        assertEquals(0f, smoother.update(0.4f), 0.001f)
        assertEquals(0f, smoother.update(0.9f), 0.001f)
        val moving = smoother.update(5.0f)
        assertTrue(moving >= 4.9f)
        val stopped = smoother.update(0.2f)
        assertEquals(0f, stopped, 0.001f)
    }

    @Test
    fun garageStationaryDriftLockBlocksIndoorJitterAndAllowsNormalDriving() {
        assertTrue(isDegradedStationaryDrift(accuracyMeters = 24f, speedMps = 1.6f, distanceFromAnchorMeters = 9f))
        assertFalse(isDegradedStationaryDrift(accuracyMeters = 24f, speedMps = 1.6f, distanceFromAnchorMeters = 20f))
        assertFalse(isDegradedStationaryDrift(accuracyMeters = 24f, speedMps = 3.0f, distanceFromAnchorMeters = 5f))
        assertFalse(isDegradedStationaryDrift(accuracyMeters = 8f, speedMps = 1.2f, distanceFromAnchorMeters = 3f))
    }

    @Test
    fun overpassMaxspeedParsingAndLongHighwayGridIndexingWork() {
        assertEquals(100, defaultSpeedLimitForHighway("motorway"))
        assertEquals(50, defaultSpeedLimitForHighway("residential"))
        assertEquals(30, defaultSpeedLimitForHighway("living_street"))
        assertNull(defaultSpeedLimitForHighway("footway"))
        assertEquals(80, parseMaxSpeedKmh("80"))
        assertEquals(100, parseMaxSpeedKmh("100 km/h"))
        assertEquals(113, parseMaxSpeedKmh("70 mph"))
        assertNull(parseMaxSpeedKmh("none"))
        assertNull(parseMaxSpeedKmh(""))

        // Geometry before tags must still parse cleanly via streaming JsonReader.
        val sampleJson =
            """
            {
              "version": 0.6,
              "elements": [
                {
                  "type": "way",
                  "id": 123,
                  "geometry": [
                    { "lat": 26.2500, "lon": 50.6400 },
                    { "lat": 26.2510, "lon": 50.6410 },
                    { "lat": 26.2520, "lon": 50.6420 }
                  ],
                  "tags": { "highway": "primary", "name": "Test Rd", "maxspeed": "80" }
                },
                {
                  "type": "way",
                  "tags": { "highway": "residential", "maxspeed": "none" },
                  "geometry": [
                    { "lat": 26.2600, "lon": 50.6500 },
                    { "lat": 26.2610, "lon": 50.6510 }
                  ]
                }
              ]
            }
            """.trimIndent()
        val segments = parseOverpassSegments(sampleJson)
        assertEquals(3, segments.size)
        assertEquals(80, segments.first().maxSpeedKmh)
        assertEquals(50, segments.last().maxSpeedKmh)

        val diskSample = "[[26.25,50.64,26.251,50.641,80]]"
        val loaded = readSegmentsFromDisk(diskSample)
        assertEquals(1, loaded.size)
        assertEquals(80, loaded.first().maxSpeedKmh)

        // A 5 km highway segment spanning multiple 0.01-deg cells must index into every spanned cell.
        val longHighway = SpeedLimitSegment(26.1000, 50.5500, 26.1500, 50.5500, 100)
        val grid = buildSpatialGrid(listOf(longHighway))
        assertTrue(grid.size >= 5)
    }

    @Test
    fun worldwideBoundsAndTileMathProduceValidTiles() {
        val bounds = boundsAround(lat = 35.6762, lon = 139.6503, radiusKm = 25.0)
        assertTrue(bounds.maxLat > bounds.minLat)
        assertTrue(bounds.maxLon > bounds.minLon)
        val bahrainTiles = tilesInBounds(BahrainBounds, minZoom = 0, maxZoom = 10)
        assertTrue(bahrainTiles.isNotEmpty())
    }

    @Test
    fun weather7DayOfflineForecastResolvesFutureOfflineSlot() {
        val baseMs = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        val sample =
            """
            {
              "properties": {
                "timeseries": [
                  {
                    "time": "2026-12-24T12:00:00Z",
                    "data": {
                      "instant": { "details": { "air_temperature": 24.0 } },
                      "next_1_hours": { "summary": { "symbol_code": "clearsky_day" } }
                    }
                  },
                  {
                    "time": "2026-12-27T12:00:00Z",
                    "data": {
                      "instant": { "details": { "air_temperature": 21.5 } },
                      "next_6_hours": { "summary": { "symbol_code": "partlycloudy_day" } }
                    }
                  }
                ]
              }
            }
            """.trimIndent()
        val entries = parseMetNorwayForecast7d(sample, baseMs)
        assertEquals(2, entries.size)
        val persisted = PersistedForecast(lat = 26.25, lon = 50.64, fetchedAtEpochMs = baseMs, entries = entries)
        val day3Ms = Instant.parse("2026-12-27T13:00:00Z").toEpochMilli()
        val offlineSnap = resolveSnapshotFromForecast(persisted, day3Ms)
        assertNotNull(offlineSnap)
        assertEquals(21.5, offlineSnap?.temperatureC ?: 0.0, 0.001)
        assertEquals("partlycloudy_day", offlineSnap?.symbolCode)
    }

    @Test
    fun metarBiasCalibratesNowAndFadesOverSixHours() {
        val nowMs = Instant.parse("2026-12-25T00:00:00Z").toEpochMilli()
        val hourMs = 3_600_000L
        val entries =
            listOf(
                WeatherForecastEntry(nowMs, 18.0, "clearsky_night"),
                WeatherForecastEntry(nowMs + 3 * hourMs, 17.0, "clearsky_night"),
                WeatherForecastEntry(nowMs + 8 * hourMs, 22.0, "clearsky_day"),
            )
        val calibrated = applyMetarBias(entries, metarTempC = 16.0, nowEpochMs = nowMs)
        assertEquals(16.0, calibrated[0].temperatureC, 0.01)
        assertEquals(16.0, calibrated[1].temperatureC, 0.01)
        assertEquals(22.0, calibrated[2].temperatureC, 0.01)

        val summary =
            buildForecastSummary(
                PersistedForecast(
                    lat = 26.25,
                    lon = 50.64,
                    fetchedAtEpochMs = nowMs,
                    stationId = "OBBI",
                    entries = calibrated,
                ),
                nowMs,
            )
        assertNotNull(summary)
        assertEquals("OBBI", summary?.stationId)
        assertTrue((summary?.hourly?.size ?: 0) >= 3)
        assertTrue((summary?.daily?.size ?: 0) >= 1)
    }
}
