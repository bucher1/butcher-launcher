package com.butcher.launcher

import com.butcher.launcher.core.common.celsiusToDisplayTemp
import com.butcher.launcher.core.common.kmhToDisplayLimit
import com.butcher.launcher.core.common.mpsToDisplaySpeed
import com.butcher.launcher.core.location.SpeedSmoother
import com.butcher.launcher.core.map.BahrainBounds
import com.butcher.launcher.core.map.SpeedLimitSegment
import com.butcher.launcher.core.map.boundsAround
import com.butcher.launcher.core.map.buildSpatialGrid
import com.butcher.launcher.core.map.parseMaxSpeedKmh
import com.butcher.launcher.core.map.parseOverpassSegments
import com.butcher.launcher.core.map.tilesInBounds
import com.butcher.launcher.core.music.formatSongTime
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.SpeedUnitPreference
import com.butcher.launcher.core.weather.PersistedForecast
import com.butcher.launcher.core.weather.parseMetNorwayForecast7d
import com.butcher.launcher.core.weather.resolveSnapshotFromForecast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale

class ButcherCoreTests {
    @Test
    fun localeDefaultsResolveMetricAndImperialCorrectly() {
        val defaults = ButcherSettings()
        assertFalse(
            defaults.resolveUseMph(
                Locale
                    .Builder()
                    .setLanguage("en")
                    .setRegion("BH")
                    .build(),
            ),
        )
        assertFalse(
            defaults.resolveUseFahrenheit(
                Locale
                    .Builder()
                    .setLanguage("en")
                    .setRegion("BH")
                    .build(),
            ),
        )
        assertTrue(defaults.resolveUseMph(Locale.US))
        assertTrue(defaults.resolveUseFahrenheit(Locale.US))
        assertTrue(defaults.resolveUseMph(Locale.UK))
        assertFalse(defaults.resolveUseFahrenheit(Locale.UK))

        val forcedKmh = ButcherSettings(speedUnit = SpeedUnitPreference.KMH)
        assertFalse(forcedKmh.resolveUseMph(Locale.US))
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
    fun overpassMaxspeedParsingAndLongHighwayGridIndexingWork() {
        assertEquals(80, parseMaxSpeedKmh("80"))
        assertEquals(100, parseMaxSpeedKmh("100 km/h"))
        assertEquals(113, parseMaxSpeedKmh("70 mph"))
        assertNull(parseMaxSpeedKmh("none"))
        assertNull(parseMaxSpeedKmh(""))

        val sampleJson =
            """
            {
              "elements": [
                {
                  "type": "way",
                  "tags": { "highway": "primary", "maxspeed": "80" },
                  "geometry": [
                    { "lat": 26.2500, "lon": 50.6400 },
                    { "lat": 26.2510, "lon": 50.6410 }
                  ]
                }
              ]
            }
            """.trimIndent()
        val segments = parseOverpassSegments(sampleJson)
        assertEquals(1, segments.size)
        assertEquals(80, segments.first().maxSpeedKmh)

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
}
