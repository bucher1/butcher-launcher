package com.butcher.launcher

import com.butcher.launcher.core.apps.AppEntry
import com.butcher.launcher.core.apps.DockAppSlot
import com.butcher.launcher.core.apps.resolveFixedSlotApps
import com.butcher.launcher.core.apps.resolveIsDefaultHomeLauncher
import com.butcher.launcher.core.common.celsiusToDisplayTemp
import com.butcher.launcher.core.common.kmhToDisplayLimit
import com.butcher.launcher.core.common.mpsToDisplaySpeed
import com.butcher.launcher.core.common.parseHttpDateEpochMs
import com.butcher.launcher.core.common.parseNmeaUtcEpochMs
import com.butcher.launcher.core.common.resolveEffectiveEpochMs
import com.butcher.launcher.core.common.shouldAcceptGnssFixTime
import com.butcher.launcher.core.location.GarageDriftTracker
import com.butcher.launcher.core.location.SpeedSmoother
import com.butcher.launcher.core.location.canConfirmTeleportRelock
import com.butcher.launcher.core.location.isDegradedStationaryDrift
import com.butcher.launcher.core.location.isLiveFusedGnssSpec
import com.butcher.launcher.core.location.isTeleportJump
import com.butcher.launcher.core.location.isTeleportJumpInWindow
import com.butcher.launcher.core.map.BahrainBounds
import com.butcher.launcher.core.map.MAX_HOTSPOT_AUTO_UPDATE_MB
import com.butcher.launcher.core.map.SpeedLimitSegment
import com.butcher.launcher.core.map.boundsAround
import com.butcher.launcher.core.map.buildPrefetchUrls
import com.butcher.launcher.core.map.buildSpatialGrid
import com.butcher.launcher.core.map.defaultSpeedLimitForHighway
import com.butcher.launcher.core.map.isAutoUpdateRecentlyChecked
import com.butcher.launcher.core.map.isWithinHotspotAutoUpdateBudget
import com.butcher.launcher.core.map.parseMaxSpeedKmh
import com.butcher.launcher.core.map.parseOverpassSegments
import com.butcher.launcher.core.map.readUtf8BoundedOrNull
import com.butcher.launcher.core.map.shouldAttemptSpeedLimitAutoFetch
import com.butcher.launcher.core.map.tilesInBounds
import com.butcher.launcher.core.music.formatSongTime
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ClockFormatPreference
import com.butcher.launcher.core.settings.GlassStylePreset
import com.butcher.launcher.core.settings.HudLayoutStyle
import com.butcher.launcher.core.settings.MapStylePreset
import com.butcher.launcher.core.settings.SpeedUnitPreference
import com.butcher.launcher.core.settings.SpeedometerStyle
import com.butcher.launcher.core.settings.StatusBarStyle
import com.butcher.launcher.core.settings.StatusFontStyle
import com.butcher.launcher.core.settings.TempUnitPreference
import com.butcher.launcher.core.settings.ThemePreset
import com.butcher.launcher.core.weather.PersistedForecast
import com.butcher.launcher.core.weather.RegionalWeatherSource
import com.butcher.launcher.core.weather.WeatherForecastEntry
import com.butcher.launcher.core.weather.applyMetarBias
import com.butcher.launcher.core.weather.applyMetarWindBias
import com.butcher.launcher.core.weather.buildForecastSummary
import com.butcher.launcher.core.weather.isWeatherCacheStale
import com.butcher.launcher.core.weather.parseMetNorwayForecast7d
import com.butcher.launcher.core.weather.resolveRegionalWeatherOrder
import com.butcher.launcher.core.weather.resolveSnapshotFromForecast
import com.butcher.launcher.core.weather.wmoToSymbolCode
import com.butcher.launcher.ui.dashboard.SpeedAdaptiveZoomController
import com.butcher.launcher.ui.dashboard.effectiveHighwayPitchDeg
import com.butcher.launcher.ui.dashboard.effectiveSpeedAdaptiveZoom
import com.butcher.launcher.ui.dashboard.formatClockDisplayParts
import com.butcher.launcher.ui.dashboard.formatScreensaverMusicText
import com.butcher.launcher.ui.dashboard.formatWeatherSourceSubtitle
import com.butcher.launcher.ui.dashboard.resolveWeatherVisual
import com.butcher.launcher.ui.dashboard.screensaverDriftOffsetDp
import com.butcher.launcher.ui.dashboard.shouldShowFirstLaunchOnboarding
import com.butcher.launcher.ui.map.parseFrameMedianMs
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.CloudDrizzle
import com.composables.icons.lucide.CloudFog
import com.composables.icons.lucide.CloudLightning
import com.composables.icons.lucide.CloudMoon
import com.composables.icons.lucide.CloudMoonRain
import com.composables.icons.lucide.CloudRain
import com.composables.icons.lucide.CloudRainWind
import com.composables.icons.lucide.CloudSnow
import com.composables.icons.lucide.CloudSun
import com.composables.icons.lucide.CloudSunRain
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Wind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.Instant
import java.util.Locale
import java.util.TimeZone

class ButcherCoreTests {
    @Test
    fun localeDefaultsResolveMetricAndImperialCorrectly() {
        val defaults = ButcherSettings()
        assertFalse(defaults.resolveUseMph())
        assertFalse(defaults.resolveUseFahrenheit())
        assertEquals(ThemePreset.OBSIDIAN_STEEL, defaults.themePreset)
        assertEquals(1, ThemePreset.entries.size)
        assertEquals(HudLayoutStyle.FLOATING_GLASS, defaults.hudLayout)
        assertEquals(1, HudLayoutStyle.entries.size)
        assertEquals(SpeedometerStyle.CLASSIC_STACKED, defaults.speedometerStyle)
        assertEquals(1, SpeedometerStyle.entries.size)
        assertEquals(GlassStylePreset.OBSIDIAN_DARK, defaults.glassStyle)
        assertEquals(1, GlassStylePreset.entries.size)
        assertEquals(0.22f, defaults.glassOpacity, 0.001f)
        assertEquals(18f, defaults.glassBlurDp, 0.001f)
        assertEquals(12f, defaults.cardCornerRadiusDp, 0.001f)
        assertEquals(StatusBarStyle.COMPACT_PILL, defaults.statusBarStyle)
        assertEquals(1, StatusBarStyle.entries.size)
        assertEquals(StatusFontStyle.BUTCHER_DEFAULT, defaults.statusFontStyle)
        assertEquals(1, StatusFontStyle.entries.size)
        assertEquals(MapStylePreset.FEMTO_OPENMAP, defaults.mapStylePreset)
        assertEquals(1, MapStylePreset.entries.size)
        assertEquals(5, defaults.musicAutoHideSeconds)
        assertEquals(0, defaults.overspeedBufferUnits)
        assertFalse(defaults.allowMeteredDownloads)
        assertFalse(defaults.onboardingCompleted)

        val imperialUnits =
            ButcherSettings(
                speedUnit = SpeedUnitPreference.MPH,
                tempUnit = TempUnitPreference.FAHRENHEIT,
            )
        assertFalse(defaults.resolveUseMph())
        assertFalse(defaults.resolveUseFahrenheit())
        assertTrue(imperialUnits.resolveUseMph())
        assertTrue(imperialUnits.resolveUseFahrenheit())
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
        // Single-fix GNSS jump spike is capped and smoothed instead of leaping straight to 25 m/s.
        val spiked = smoother.update(25.0f)
        assertTrue(spiked > moving && spiked < 10.0f)
        val stopped = smoother.update(0.2f)
        assertEquals(0f, stopped, 0.001f)
    }

    @Test
    fun garageStationaryDriftLockBlocksIndoorJitterAndAllowsNormalDriving() {
        assertTrue(isDegradedStationaryDrift(accuracyMeters = 24f, speedMps = 1.6f, distanceFromAnchorMeters = 9f))
        assertFalse(isDegradedStationaryDrift(accuracyMeters = 24f, speedMps = 1.6f, distanceFromAnchorMeters = 20f))
        assertFalse(isDegradedStationaryDrift(accuracyMeters = 24f, speedMps = 3.0f, distanceFromAnchorMeters = 5f))
        assertFalse(isDegradedStationaryDrift(accuracyMeters = 8f, speedMps = 1.2f, distanceFromAnchorMeters = 3f))

        // Relaxed fused warmup: accept moving fixes up to 50 m or tight <= 25 m bearing fixes,
        // while rejecting stationary indoor Wi-Fi pins (no speed, no bearing).
        assertTrue(isLiveFusedGnssSpec(accuracyMeters = 45f, hasSpeed = true, hasBearing = false))
        assertFalse(isLiveFusedGnssSpec(accuracyMeters = 60f, hasSpeed = true, hasBearing = true))
        assertTrue(isLiveFusedGnssSpec(accuracyMeters = 20f, hasSpeed = false, hasBearing = true))
        assertFalse(isLiveFusedGnssSpec(accuracyMeters = 20f, hasSpeed = false, hasBearing = false))

        // Hard spoof jump (>= 250 m at > 90 m/s) is blocked even when spoofer fakes <= 10 m accuracy,
        // and stays blocked across sustained spoofing beyond 15 seconds.
        assertTrue(isTeleportJump(distanceMeters = 5_000f, dtSeconds = 1.0f, accuracyMeters = 8f))
        assertTrue(isTeleportJumpInWindow(distanceMeters = 12_000f, dtNanos = 60_000_000_000L, accuracyMeters = 8f))
        assertFalse(isTeleportJumpInWindow(distanceMeters = 80f, dtNanos = 20_000_000_000L, accuracyMeters = 55f))
        // Normal highway driving (180 km/h = 50 m/s) and small 0.25s clean jitter (< 250 m) are never blocked.
        assertFalse(isTeleportJump(distanceMeters = 50f, dtSeconds = 1.0f, accuracyMeters = 8f))
        assertFalse(isTeleportJump(distanceMeters = 25f, dtSeconds = 0.25f, accuracyMeters = 12f))
        // Noisy degraded jump (> 35 m accuracy) is still caught.
        assertTrue(isTeleportJump(distanceMeters = 40f, dtSeconds = 0.25f, accuracyMeters = 55f))

        // Stationary (0 km/h) spoofed pins in the sea cannot confirm a hard relock; real movement can.
        assertFalse(
            canConfirmTeleportRelock(
                isHardJump = true,
                distanceFromPendingMeters = 5f,
                hasSpeed = true,
                speedMps = 0f,
            ),
        )
        // A 2-fix spoof burst with fake speed is still rejected; 3 consecutive moving fixes confirm relock.
        assertFalse(
            canConfirmTeleportRelock(
                isHardJump = true,
                distanceFromPendingMeters = 25f,
                hasSpeed = true,
                speedMps = 12f,
                consecutiveMatchingFixes = 2,
            ),
        )
        assertTrue(
            canConfirmTeleportRelock(
                isHardJump = true,
                distanceFromPendingMeters = 25f,
                hasSpeed = true,
                speedMps = 12f,
                consecutiveMatchingFixes = 3,
            ),
        )
        assertTrue(
            canConfirmTeleportRelock(
                isHardJump = false,
                distanceFromPendingMeters = 15f,
                hasSpeed = false,
                speedMps = null,
            ),
        )
    }

    @Test
    fun overpassMaxspeedParsingAndLongHighwayGridIndexingWork() {
        assertEquals(80, parseMaxSpeedKmh("80"))
        assertEquals(100, parseMaxSpeedKmh("100 km/h"))
        assertEquals(113, parseMaxSpeedKmh("70 mph"))
        assertNull(parseMaxSpeedKmh("none"))
        assertNull(parseMaxSpeedKmh(""))

        assertEquals(100, defaultSpeedLimitForHighway("motorway"))
        assertEquals(50, defaultSpeedLimitForHighway("residential"))
        assertEquals(30, defaultSpeedLimitForHighway("living_street"))
        assertNull(defaultSpeedLimitForHighway("footway"))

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
                },
                {
                  "type": "way",
                  "tags": { "highway": "residential" },
                  "geometry": [
                    { "lat": 26.2520, "lon": 50.6420 },
                    { "lat": 26.2530, "lon": 50.6430 }
                  ]
                }
              ]
            }
            """.trimIndent()
        val segments = parseOverpassSegments(sampleJson)
        assertEquals(2, segments.size)
        assertEquals(80, segments[0].maxSpeedKmh)
        assertEquals(50, segments[1].maxSpeedKmh)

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

    @Test
    fun speedAdaptiveZoomPullsBackSmoothlyAtHighwaySpeeds() {
        assertEquals(17.0f, effectiveSpeedAdaptiveZoom(17.0f, 5f, autoZoomEnabled = true), 0.001f)
        assertEquals(17.0f, effectiveSpeedAdaptiveZoom(17.0f, 33f, autoZoomEnabled = false), 0.001f)
        assertEquals(16.2f, effectiveSpeedAdaptiveZoom(17.0f, 80f / 3.6f, autoZoomEnabled = true), 0.001f)
        assertEquals(15.4f, effectiveSpeedAdaptiveZoom(17.0f, 130f / 3.6f, autoZoomEnabled = true), 0.001f)
    }

    @Test
    fun fixedDockSlotsRedirectToUserSelectedAppsWhileKeepingSlotIdentity() {
        val spotify = AppEntry("com.spotify.music", ".Main", "Spotify", null)
        val ytMusic = AppEntry("com.google.android.apps.youtube.music", ".Main", "YT Music", null)
        val maps = AppEntry("com.google.android.apps.maps", ".Main", "Maps", null)
        val waze = AppEntry("com.waze", ".Main", "Waze", null)
        val chrome = AppEntry("com.android.chrome", ".Main", "Chrome", null)
        val installed = listOf(spotify, ytMusic, maps, waze, chrome)

        val defaultSlots = resolveFixedSlotApps(installed, ButcherSettings())
        assertEquals(3, defaultSlots.size)
        assertEquals(DockAppSlot.MUSIC, defaultSlots[0].slot)
        assertEquals("com.spotify.music", defaultSlots[0].app.packageName)

        val redirected =
            resolveFixedSlotApps(
                installed,
                ButcherSettings(
                    dockMusicPackage = "com.google.android.apps.youtube.music",
                    dockNavPackage = "com.waze",
                ),
            )
        assertEquals(DockAppSlot.MUSIC, redirected[0].slot)
        assertEquals("com.google.android.apps.youtube.music", redirected[0].app.packageName)
        assertEquals(DockAppSlot.NAV, redirected[1].slot)
        assertEquals("com.waze", redirected[1].app.packageName)
        assertEquals(DockAppSlot.BROWSER, redirected[2].slot)
        assertEquals("com.android.chrome", redirected[2].app.packageName)
    }

    @Test
    fun firstLaunchOnboardingOnlyTriggersOnFreshInstall() {
        assertTrue(
            shouldShowFirstLaunchOnboarding(
                firstLaunchLatchCompleted = false,
                persistedOnboardingCompleted = false,
            ),
        )
        assertFalse(
            shouldShowFirstLaunchOnboarding(
                firstLaunchLatchCompleted = true,
                persistedOnboardingCompleted = false,
            ),
        )
        assertFalse(
            shouldShowFirstLaunchOnboarding(
                firstLaunchLatchCompleted = false,
                persistedOnboardingCompleted = true,
            ),
        )
        assertFalse(
            shouldShowFirstLaunchOnboarding(
                firstLaunchLatchCompleted = true,
                persistedOnboardingCompleted = true,
            ),
        )
    }

    @Test
    fun trustedClockOverridesStaleCarlinkitWallTimeAndParsesHttpDate() {
        val parsed = parseHttpDateEpochMs("Wed, 30 Dec 2026 13:54:00 GMT")
        assertNotNull(parsed)
        assertEquals(Instant.parse("2026-12-30T13:54:00Z").toEpochMilli(), parsed)
        assertNull(parseHttpDateEpochMs("not-a-date"))
        assertNull(parseHttpDateEpochMs(""))

        val syncedUtc = parsed ?: return
        val staleWallMs = Instant.parse("2026-12-30T00:09:00Z").toEpochMilli()
        val effectiveStale =
            resolveEffectiveEpochMs(
                systemWallMs = staleWallMs,
                elapsedRealtimeMs = 70_000L,
                syncedUtcMs = syncedUtc,
                syncedElapsedMs = 10_000L,
            )
        assertEquals(syncedUtc + 60_000L, effectiveStale)

        val closeWallMs = syncedUtc + 30_000L
        val effectiveClose =
            resolveEffectiveEpochMs(
                systemWallMs = closeWallMs,
                elapsedRealtimeMs = 20_000L,
                syncedUtcMs = syncedUtc,
                syncedElapsedMs = 10_000L,
            )
        assertEquals(closeWallMs, effectiveClose)

        // Offline cold boot with persisted floor: never rewind to stale 3:09 AM.
        val offlineFloor =
            resolveEffectiveEpochMs(
                systemWallMs = staleWallMs,
                elapsedRealtimeMs = 45_000L,
                syncedUtcMs = 0L,
                syncedElapsedMs = 0L,
                persistedFloorUtcMs = syncedUtc,
            )
        assertEquals(syncedUtc + 45_000L, offlineFloor)

        // Offline cold boot where OS clock already moved ahead of persisted floor: trust OS clock.
        val laterWallMs = syncedUtc + 8L * 3_600_000L
        val offlineLater =
            resolveEffectiveEpochMs(
                systemWallMs = laterWallMs,
                elapsedRealtimeMs = 15_000L,
                syncedUtcMs = 0L,
                syncedElapsedMs = 0L,
                persistedFloorUtcMs = syncedUtc,
            )
        assertEquals(laterWallMs, offlineLater)
    }

    @Test
    fun garageDriftTrackerRequiresTwoConsecutiveMovesWhenDegraded() {
        val tracker = GarageDriftTracker()

        // Single 6 km/h (1.67 m/s) or 10 km/h (2.78 m/s) spike at 28 m accuracy stays pinned.
        assertTrue(tracker.shouldPinStationary(accuracyMeters = 28f, speedMps = 1.67f, distanceFromAnchorMeters = 4f))
        assertTrue(tracker.shouldPinStationary(accuracyMeters = 28f, speedMps = 0.2f, distanceFromAnchorMeters = 2f))
        assertTrue(tracker.shouldPinStationary(accuracyMeters = 28f, speedMps = 2.78f, distanceFromAnchorMeters = 6f))
        // Second consecutive moving fix unlocks immediately.
        assertFalse(tracker.shouldPinStationary(accuracyMeters = 28f, speedMps = 2.5f, distanceFromAnchorMeters = 10f))

        // High-confidence escape unlocks immediately even while accuracy is still degraded.
        tracker.reset()
        assertFalse(tracker.shouldPinStationary(accuracyMeters = 22f, speedMps = 4.2f, distanceFromAnchorMeters = 16f))

        // Reset pins again; clean accuracy <= 18 m unlocks on fix #1.
        tracker.reset()
        assertTrue(tracker.shouldPinStationary(accuracyMeters = 26f, speedMps = 1.8f, distanceFromAnchorMeters = 3f))
        assertFalse(tracker.shouldPinStationary(accuracyMeters = 14f, speedMps = 0.5f, distanceFromAnchorMeters = 1f))
    }

    @Test
    fun nmeaUtcParserValidatesChecksumsAndRejectsEchoedStaleFixTime() {
        fun withChecksum(body: String): String {
            var xor = 0
            for (ch in body) xor = xor xor ch.code
            return "$" + body + "*" + String.format(Locale.US, "%02X", xor and 0xFF)
        }

        val rmcActive = withChecksum("GNRMC,135400.00,A,2615.3840,N,05038.9160,E,0.0,0.0,301226,,,A")
        val rmcVoid = withChecksum("GNRMC,135400.00,V,2615.3840,N,05038.9160,E,0.0,0.0,301226,,,N")
        val zda = withChecksum("GPZDA,135405.00,30,12,2026,00,00")

        val expectedRmc = Instant.parse("2026-12-30T13:54:00Z").toEpochMilli()
        assertEquals(expectedRmc, parseNmeaUtcEpochMs(rmcActive))
        assertNull(parseNmeaUtcEpochMs(rmcVoid))
        assertNull(parseNmeaUtcEpochMs(rmcActive.dropLast(2) + "00"))
        assertEquals(expectedRmc + 5_000L, parseNmeaUtcEpochMs(zda))

        val staleWallMs = Instant.parse("2026-12-30T00:09:00Z").toEpochMilli()
        assertFalse(
            shouldAcceptGnssFixTime(
                gpsTimeMs = staleWallMs,
                systemWallMs = staleWallMs,
                knownTrustedUtcMs = expectedRmc,
                hasRecentVerifiedSync = false,
            ),
        )
        assertFalse(
            shouldAcceptGnssFixTime(
                gpsTimeMs = expectedRmc - 120_000L,
                systemWallMs = expectedRmc,
                knownTrustedUtcMs = expectedRmc,
                hasRecentVerifiedSync = false,
            ),
        )
        assertTrue(
            shouldAcceptGnssFixTime(
                gpsTimeMs = expectedRmc + 60_000L,
                systemWallMs = staleWallMs,
                knownTrustedUtcMs = expectedRmc,
                hasRecentVerifiedSync = false,
            ),
        )
    }

    @Test
    fun antiBreathingZoomHoldsBeforeZoomingInAndHighwayPitchEasesAtSpeed() {
        val controller = SpeedAdaptiveZoomController(holdInMs = 2_500L)
        assertEquals(17.0f, controller.update(17.0f, 0L), 0.001f)
        // Zooming out on acceleration happens immediately.
        assertEquals(15.6f, controller.update(15.6f, 1_000L), 0.001f)
        // Brief braking holds zoom out until 2.5s elapse.
        assertEquals(15.6f, controller.update(17.0f, 2_000L), 0.001f)
        assertEquals(15.6f, controller.update(17.0f, 4_000L), 0.001f)
        assertEquals(17.0f, controller.update(17.0f, 4_500L), 0.001f)

        // Highway pitch eases 55° -> 46° over 95–135 km/h.
        assertEquals(55.0f, effectiveHighwayPitchDeg(55f, 80f / 3.6f, adaptiveEnabled = true), 0.001f)
        assertEquals(50.5f, effectiveHighwayPitchDeg(55f, 115f / 3.6f, adaptiveEnabled = true), 0.001f)
        assertEquals(46.0f, effectiveHighwayPitchDeg(55f, 140f / 3.6f, adaptiveEnabled = true), 0.001f)
        assertEquals(35.0f, effectiveHighwayPitchDeg(35f, 140f / 3.6f, adaptiveEnabled = true), 0.001f)
    }

    @Test
    fun regionalWeatherRoutingSelectsBestModelPerRegion() {
        assertEquals(
            listOf(RegionalWeatherSource.OPEN_METEO_AUTO, RegionalWeatherSource.MET_NORWAY),
            resolveRegionalWeatherOrder(lat = 26.2285, lon = 50.5860),
        )
        assertEquals(
            listOf(RegionalWeatherSource.OPEN_METEO_AUTO, RegionalWeatherSource.MET_NORWAY),
            resolveRegionalWeatherOrder(lat = 40.7128, lon = -74.0060),
        )
        assertEquals(
            listOf(RegionalWeatherSource.MET_NORWAY, RegionalWeatherSource.OPEN_METEO_AUTO),
            resolveRegionalWeatherOrder(lat = 59.9139, lon = 10.7522),
        )
    }

    @Test
    fun defaultHomeDetectionRejectsFalsePositivesWhenRoleNotHeld() {
        val pkg = "com.butcher.launcher"
        // True only when ROLE_HOME is held and resolved home does not point to another launcher.
        assertTrue(
            resolveIsDefaultHomeLauncher(
                selfPackageName = pkg,
                roleAvailable = true,
                roleHeld = true,
                resolvedHomePackage = pkg,
            ),
        )
        // False if ROLE_HOME is not held, even if package-visibility filtering resolved self.
        assertFalse(
            resolveIsDefaultHomeLauncher(
                selfPackageName = pkg,
                roleAvailable = true,
                roleHeld = false,
                resolvedHomePackage = pkg,
            ),
        )
        // False if resolver dialog ("android") or another launcher is active.
        assertFalse(
            resolveIsDefaultHomeLauncher(
                selfPackageName = pkg,
                roleAvailable = true,
                roleHeld = true,
                resolvedHomePackage = "android",
            ),
        )
        assertFalse(
            resolveIsDefaultHomeLauncher(
                selfPackageName = pkg,
                roleAvailable = false,
                roleHeld = false,
                resolvedHomePackage = "com.carlinkit.launcher",
            ),
        )
        assertTrue(
            resolveIsDefaultHomeLauncher(
                selfPackageName = pkg,
                roleAvailable = false,
                roleHeld = false,
                resolvedHomePackage = pkg,
            ),
        )
    }

    @Test
    fun weatherVisualsCoverDayNightAndAllConditions() {
        assertEquals("clearsky_day", wmoToSymbolCode(0, isDay = true))
        assertEquals("clearsky_night", wmoToSymbolCode(0, isDay = false))
        assertEquals("partlycloudy_night", wmoToSymbolCode(2, isDay = false))
        assertEquals("cloudy_night", wmoToSymbolCode(3, isDay = false))
        assertEquals("rainshowers_day", wmoToSymbolCode(80, isDay = true))
        assertEquals("rainshowers_night", wmoToSymbolCode(80, isDay = false))

        val sunnyDay = resolveWeatherVisual("clearsky_day")
        assertEquals(Lucide.Sun, sunnyDay.icon)
        assertEquals("Sunny", sunnyDay.label)

        val clearNight = resolveWeatherVisual("clearsky_night")
        assertEquals(Lucide.Moon, clearNight.icon)
        assertEquals("Clear", clearNight.label)

        val partlyDay = resolveWeatherVisual("partlycloudy_day")
        assertEquals(Lucide.CloudSun, partlyDay.icon)
        assertEquals("Partly Cloudy", partlyDay.label)

        val partlyNight = resolveWeatherVisual("partlycloudy_night")
        assertEquals(Lucide.CloudMoon, partlyNight.icon)
        assertEquals("Partly Cloudy", partlyNight.label)

        val cloudyDay = resolveWeatherVisual("cloudy_day")
        assertEquals(Lucide.Cloud, cloudyDay.icon)
        assertEquals("Cloudy", cloudyDay.label)

        val cloudyNight = resolveWeatherVisual("cloudy", isNightFallback = true)
        assertEquals(Lucide.CloudMoon, cloudyNight.icon)
        assertEquals("Cloudy", cloudyNight.label)

        val morningShowers = resolveWeatherVisual("rainshowers_day")
        assertEquals(Lucide.CloudSunRain, morningShowers.icon)
        assertEquals("Showers", morningShowers.label)

        val nightShowers = resolveWeatherVisual("rainshowers_night")
        assertEquals(Lucide.CloudMoonRain, nightShowers.icon)
        assertEquals("Showers", nightShowers.label)

        assertEquals(Lucide.CloudRain, resolveWeatherVisual("rain_day").icon)
        assertEquals(Lucide.CloudMoonRain, resolveWeatherVisual("rain_night").icon)
        assertEquals(Lucide.CloudRainWind, resolveWeatherVisual("heavyrain_day").icon)
        assertEquals(Lucide.CloudDrizzle, resolveWeatherVisual("drizzle_day").icon)
        assertEquals(Lucide.CloudLightning, resolveWeatherVisual("thunderstorm_night").icon)
        assertEquals(Lucide.CloudFog, resolveWeatherVisual("fog_day").icon)
        assertEquals("Hazy", resolveWeatherVisual("haze_day").label)
        assertEquals(Lucide.Wind, resolveWeatherVisual("dust_day").icon)
        assertEquals("Dusty", resolveWeatherVisual("dust_day").label)
        assertEquals(Lucide.CloudSnow, resolveWeatherVisual("snow_night").icon)

        // Clear/cloudy skies switch to Wind icon + Windy label at 24+ km/h (rounded to match display).
        val windyClearNight = resolveWeatherVisual("clearsky_night", windSpeedKmh = 24.6)
        assertEquals(Lucide.Wind, windyClearNight.icon)
        assertEquals("Windy", windyClearNight.label)

        val windyCloudyDay = resolveWeatherVisual("cloudy_day", windSpeedKmh = 23.6)
        assertEquals(Lucide.Wind, windyCloudyDay.icon)
        assertEquals("Windy", windyCloudyDay.label)

        // Below 24 km/h rounded keeps normal day/night sky visual.
        val calmNight = resolveWeatherVisual("clearsky_night", windSpeedKmh = 23.4)
        assertEquals(Lucide.Moon, calmNight.icon)
        assertEquals("Clear", calmNight.label)

        // METAR wind bias calibrates the next 4 hours smoothly so rollover slots stay accurate.
        val t0 = Instant.parse("2027-01-01T17:30:00Z").toEpochMilli()
        val hour = 3_600_000L
        val windCalibrated =
            applyMetarWindBias(
                entries =
                    listOf(
                        WeatherForecastEntry(t0, 18.0, "clearsky_night", windSpeedKmh = 24.0),
                        WeatherForecastEntry(t0 + hour, 18.0, "clearsky_night", windSpeedKmh = 24.0),
                        WeatherForecastEntry(t0 + 6 * hour, 17.0, "clearsky_night", windSpeedKmh = 24.0),
                    ),
                metarWindKmh = 32.0,
                nowEpochMs = t0,
            )
        assertEquals(32.0, windCalibrated[0].windSpeedKmh ?: 0.0, 0.05)
        assertEquals(30.0, windCalibrated[1].windSpeedKmh ?: 0.0, 0.05)
        assertEquals(24.0, windCalibrated[2].windSpeedKmh ?: 0.0, 0.05)

        // Weather dialog subtitle omits station/provider labels like "OBBI Live".
        val nowMs = 1_798_820_000_000L
        assertEquals(
            "Updated 3m ago",
            formatWeatherSourceSubtitle(fetchedAtEpochMs = nowMs - 3 * 60_000L, online = true, nowEpochMs = nowMs),
        )
        assertEquals(
            "Offline cache · Updated 3m ago",
            formatWeatherSourceSubtitle(fetchedAtEpochMs = nowMs - 3 * 60_000L, online = false, nowEpochMs = nowMs),
        )

        // Precipitation, storm, fog, and dust always take priority over Windy.
        assertEquals(Lucide.CloudRain, resolveWeatherVisual("rain_day", windSpeedKmh = 45.0).icon)
        assertEquals(Lucide.CloudLightning, resolveWeatherVisual("thunderstorm_night", windSpeedKmh = 50.0).icon)
        assertEquals("Dusty", resolveWeatherVisual("dust_day", windSpeedKmh = 40.0).label)
        assertEquals("Foggy", resolveWeatherVisual("fog_night", windSpeedKmh = 35.0).label)
    }

    @Test
    fun backwardsClockJumpInvalidatesStalenessAndCurrentHourPrefersClosestSlot() {
        val t0 = Instant.parse("2027-01-01T20:18:00Z").toEpochMilli()
        val hourStart = Instant.parse("2027-01-01T20:00:00Z").toEpochMilli()
        val currentSlot = Instant.parse("2027-01-01T20:15:00Z").toEpochMilli()
        val nextHour = Instant.parse("2027-01-01T21:00:00Z").toEpochMilli()

        // Backwards clock jump must be treated as stale for both weather and map auto-updates.
        assertTrue(isWeatherCacheStale(fetchedAtEpochMs = t0 + 600_000L, nowEpochMs = t0, intervalMs = 1_800_000L))
        assertFalse(isWeatherCacheStale(fetchedAtEpochMs = t0 - 600_000L, nowEpochMs = t0, intervalMs = 1_800_000L))
        assertFalse(
            isAutoUpdateRecentlyChecked(
                lastCheckedEpochMs = t0 + 600_000L,
                nowEpochMs = t0,
                intervalMs = 86_400_000L,
            ),
        )
        assertTrue(
            isAutoUpdateRecentlyChecked(
                lastCheckedEpochMs = t0 - 600_000L,
                nowEpochMs = t0,
                intervalMs = 86_400_000L,
            ),
        )

        // Current-hour bucket prefers the 20:15 live current reading over the stale 20:00 hourly slot.
        val summary =
            buildForecastSummary(
                PersistedForecast(
                    lat = 26.25,
                    lon = 50.64,
                    fetchedAtEpochMs = t0,
                    entries =
                        listOf(
                            WeatherForecastEntry(hourStart, 18.0, "clearsky_night", windSpeedKmh = 20.0),
                            WeatherForecastEntry(currentSlot, 19.0, "clearsky_night", windSpeedKmh = 32.0),
                            WeatherForecastEntry(nextHour, 17.5, "clearsky_night", windSpeedKmh = 26.0),
                        ),
                ),
                nowEpochMs = t0,
            )
        assertNotNull(summary)
        assertEquals(2, summary?.hourly?.size)
        assertEquals(currentSlot, summary?.hourly?.first()?.timeEpochMs)
        assertEquals(32.0, summary?.hourly?.first()?.windSpeedKmh ?: 0.0, 0.01)

        // Bounded UTF-8 Overpass reader rejects streams exceeding maxBytes cleanly.
        val small = ByteArrayInputStream("{\"elements\":[]}".toByteArray(Charsets.UTF_8))
        assertEquals("{\"elements\":[]}", readUtf8BoundedOrNull(small, maxBytes = 64))
        val tooBig = ByteArrayInputStream(ByteArray(128) { 'a'.code.toByte() })
        assertNull(readUtf8BoundedOrNull(tooBig, maxBytes = 64))

        // Prefetch URLs keep sprites/glyphs/tiles and skip unused remote OpenFreeMap style JSONs.
        val urls =
            buildPrefetchUrls(
                tileHost = "https://tiles.openfreemap.org",
                tileTemplate = "https://tiles.openfreemap.org/planet/2026/{z}/{x}/{y}.pbf",
                bounds = BahrainBounds,
                minZoom = 0,
                maxZoom = 2,
            )
        assertTrue(urls.none { "/styles/" in it })
        assertTrue(urls.any { "/sprites/" in it })
        assertTrue(urls.any { "/fonts/" in it })
    }

    @Test
    fun hotspotAutoUpdateBudgetRespects500MbCap() {
        assertTrue(isWithinHotspotAutoUpdateBudget(estimatedMb = 25, maxAutoDownloadMb = MAX_HOTSPOT_AUTO_UPDATE_MB))
        assertTrue(isWithinHotspotAutoUpdateBudget(estimatedMb = 500, maxAutoDownloadMb = MAX_HOTSPOT_AUTO_UPDATE_MB))
        assertFalse(isWithinHotspotAutoUpdateBudget(estimatedMb = 501, maxAutoDownloadMb = MAX_HOTSPOT_AUTO_UPDATE_MB))
        assertTrue(isWithinHotspotAutoUpdateBudget(estimatedMb = 900, maxAutoDownloadMb = null))
        assertEquals(62, parseFrameMedianMs("median=62,worst=95,samples=30"))
        assertEquals(16, parseFrameMedianMs("median=16,worst=22,samples=30"))
        assertNull(parseFrameMedianMs("invalid"))

        // Screensaver music strip is shown ONLY while actively playing with a non-blank title.
        assertEquals("Promise — Ben Howard", formatScreensaverMusicText(true, "Promise", "Ben Howard"))
        assertEquals("Promise", formatScreensaverMusicText(true, "Promise", "   "))
        assertNull(formatScreensaverMusicText(false, "Promise", "Ben Howard"))
        assertNull(formatScreensaverMusicText(true, "   ", "Ben Howard"))

        val (dx, dy) = screensaverDriftOffsetDp(60_000L * 5L)
        assertTrue(dx in -8..8 && dy in -5..5)
        val (negDx, negDy) = screensaverDriftOffsetDp(-60_000L)
        assertTrue(negDx in -8..8 && negDy in -5..5)

        // Overpass speed-limit auto-fetch obeys cooldown after a failure, but retries if driver moves far away.
        assertTrue(
            shouldAttemptSpeedLimitAutoFetch(
                lat = 26.25,
                lon = 50.64,
                nowElapsedMs = 100_000L,
                lastFailureElapsedMs = 0L,
                lastFailureLat = Double.NaN,
                lastFailureLon = Double.NaN,
            ),
        )
        assertFalse(
            shouldAttemptSpeedLimitAutoFetch(
                lat = 26.25,
                lon = 50.64,
                nowElapsedMs = 200_000L,
                lastFailureElapsedMs = 100_000L,
                lastFailureLat = 26.25,
                lastFailureLon = 50.64,
            ),
        )
        assertTrue(
            shouldAttemptSpeedLimitAutoFetch(
                lat = 26.45,
                lon = 50.64,
                nowElapsedMs = 200_000L,
                lastFailureElapsedMs = 100_000L,
                lastFailureLat = 26.25,
                lastFailureLon = 50.64,
            ),
        )
        assertTrue(
            shouldAttemptSpeedLimitAutoFetch(
                lat = 26.25,
                lon = 50.64,
                nowElapsedMs = 1_100_000L,
                lastFailureElapsedMs = 100_000L,
                lastFailureLat = 26.25,
                lastFailureLon = 50.64,
            ),
        )

        // Femto-style clock & date parts format day, weekday, uppercase month/year, and 12h/24h time.
        val sampleUtcMs = Instant.parse("2027-01-02T13:30:00Z").toEpochMilli()
        val utcZone = TimeZone.getTimeZone("UTC")
        val h12 = formatClockDisplayParts(sampleUtcMs, ClockFormatPreference.H12, Locale.US, utcZone)
        assertEquals("2", h12.dayOfMonth)
        assertEquals("Saturday", h12.weekdayName)
        assertEquals("JANUARY 2027", h12.monthYear)
        assertEquals("1:30", h12.timeDigits)
        assertEquals("PM", h12.amPm)

        val h24 = formatClockDisplayParts(sampleUtcMs, ClockFormatPreference.H24, Locale.US, utcZone)
        assertEquals("13:30", h24.timeDigits)
        assertEquals("", h24.amPm)
    }
}
