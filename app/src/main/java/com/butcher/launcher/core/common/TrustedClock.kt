package com.butcher.launcher.core.common

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

private const val TAG = "TrustedClock"
private const val CLOCK_PREFS = "butcher_trusted_clock"
private const val KEY_SYNCED_UTC_MS = "last_trusted_utc_ms"
private const val KEY_SYNCED_ELAPSED_MS = "last_synced_elapsed_ms"
private const val KEY_BOOT_COUNT = "last_boot_count"
private const val KEY_SYNC_SOURCE = "last_sync_source"
private const val SOURCE_GNSS_FIX = 1
private const val SOURCE_VERIFIED = 3
internal const val MIN_PLAUSIBLE_EPOCH_MS = 1_735_689_600_000L // 2025-01-01T00:00:00Z
internal const val MAX_PLAUSIBLE_EPOCH_MS = 2_524_608_000_000L // 2050-01-01T00:00:00Z
internal const val CLOCK_DRIFT_OVERRIDE_THRESHOLD_MS = 2L * 60_000L
private const val BACKWARD_JUMP_TOLERANCE_MS = 60_000L
private const val WALL_ECHO_TOLERANCE_MS = 1_000L
private const val DISK_PERSIST_THROTTLE_MS = 60_000L
private const val NETWORK_SYNC_COOLDOWN_MS = 5L * 60_000L
private const val VERIFIED_TRUST_WINDOW_MS = 60L * 60_000L

private val TIME_PROBE_URLS =
    listOf(
        "https://www.gstatic.com/generate_204",
        "https://1.1.1.1/",
        "https://tiles.openfreemap.org/",
    )

internal fun isPlausibleEpochMs(epochMs: Long): Boolean = epochMs in MIN_PLAUSIBLE_EPOCH_MS..MAX_PLAUSIBLE_EPOCH_MS

internal fun parseHttpDateEpochMs(headerValue: String?): Long? {
    val raw = headerValue?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return try {
        val epochMs = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
        epochMs.takeIf(::isPlausibleEpochMs)
    } catch (_: Exception) {
        null
    }
}

internal fun verifyNmeaChecksum(sentence: String): Boolean {
    val start = sentence.indexOf('$')
    val star = sentence.indexOf('*')
    if (start < 0 || star <= start + 1 || star + 2 >= sentence.length) return false
    val hex = sentence.substring(star + 1, star + 3)
    val expected = hex.toIntOrNull(16) ?: return false
    var xor = 0
    for (i in (start + 1) until star) {
        xor = xor xor sentence[i].code
    }
    return (xor and 0xFF) == expected
}

internal fun parseNmeaUtcEpochMs(rawSentence: String?): Long? {
    val trimmed = rawSentence?.trim()?.takeIf { it.startsWith('$') } ?: return null
    val starIdx = trimmed.indexOf('*')
    if (starIdx >= 0 && !verifyNmeaChecksum(trimmed)) return null
    val body = if (starIdx >= 0) trimmed.substring(1, starIdx) else trimmed.substring(1)
    val fields = body.split(',')
    if (fields.size < 6) return null
    val sentenceId = fields[0].uppercase(Locale.US)
    return try {
        when {
            (sentenceId.endsWith("RMC") && fields.size >= 10) -> {
                if (!fields[2].equals("A", ignoreCase = true)) return null
                val timeStr = fields[1]
                val dateStr = fields[9]
                if (timeStr.length < 6 || dateStr.length != 6) return null
                val hour = timeStr.substring(0, 2).toInt()
                val minute = timeStr.substring(2, 4).toInt()
                val second = timeStr.substring(4, 6).toInt()
                val day = dateStr.substring(0, 2).toInt()
                val month = dateStr.substring(2, 4).toInt()
                val year = 2000 + dateStr.substring(4, 6).toInt()
                val epochMs =
                    ZonedDateTime
                        .of(LocalDate.of(year, month, day), LocalTime.of(hour, minute, second), ZoneOffset.UTC)
                        .toInstant()
                        .toEpochMilli()
                epochMs.takeIf(::isPlausibleEpochMs)
            }

            (sentenceId.endsWith("ZDA") && fields.size >= 5) -> {
                val timeStr = fields[1]
                if (timeStr.length < 6) return null
                val hour = timeStr.substring(0, 2).toInt()
                val minute = timeStr.substring(2, 4).toInt()
                val second = timeStr.substring(4, 6).toInt()
                val day = fields[2].toInt()
                val month = fields[3].toInt()
                val year = fields[4].toInt()
                val epochMs =
                    ZonedDateTime
                        .of(LocalDate.of(year, month, day), LocalTime.of(hour, minute, second), ZoneOffset.UTC)
                        .toInstant()
                        .toEpochMilli()
                epochMs.takeIf(::isPlausibleEpochMs)
            }

            else -> {
                null
            }
        }
    } catch (_: Exception) {
        null
    }
}

internal fun shouldAcceptGnssFixTime(
    gpsTimeMs: Long,
    systemWallMs: Long,
    knownTrustedUtcMs: Long,
    hasRecentVerifiedSync: Boolean,
): Boolean {
    if (!isPlausibleEpochMs(gpsTimeMs)) return false
    if (hasRecentVerifiedSync) return false
    if (isPlausibleEpochMs(knownTrustedUtcMs)) {
        // Reject firmware timestamps that rewind behind previously verified time.
        if (gpsTimeMs < knownTrustedUtcMs - BACKWARD_JUMP_TOLERANCE_MS) return false
        // Reject HAL fixes that merely echoed a stale OS wall clock (e.g. 3:09 AM).
        val echoedWallClock = abs(gpsTimeMs - systemWallMs) < WALL_ECHO_TOLERANCE_MS
        val wallIsBehind = knownTrustedUtcMs > systemWallMs + CLOCK_DRIFT_OVERRIDE_THRESHOLD_MS
        if (echoedWallClock && wallIsBehind) return false
    }
    return true
}

internal fun resolveEffectiveEpochMs(
    systemWallMs: Long,
    elapsedRealtimeMs: Long,
    syncedUtcMs: Long,
    syncedElapsedMs: Long,
    persistedFloorUtcMs: Long = 0L,
): Long {
    // 1. Live or same-boot restored reference advances smoothly off monotonic elapsedRealtime.
    if (isPlausibleEpochMs(syncedUtcMs) && syncedElapsedMs > 0L) {
        val elapsedDeltaMs = (elapsedRealtimeMs - syncedElapsedMs).coerceAtLeast(0L)
        val estimatedUtcMs = syncedUtcMs + elapsedDeltaMs
        if (isPlausibleEpochMs(estimatedUtcMs)) {
            return if (!isPlausibleEpochMs(systemWallMs) ||
                abs(systemWallMs - estimatedUtcMs) > CLOCK_DRIFT_OVERRIDE_THRESHOLD_MS
            ) {
                estimatedUtcMs
            } else {
                systemWallMs
            }
        }
    }
    // 2. Offline cold boot with no live sync yet: keep OS time if plausible and >= last trusted floor.
    if (isPlausibleEpochMs(persistedFloorUtcMs)) {
        val floorEstimate = persistedFloorUtcMs + elapsedRealtimeMs.coerceAtLeast(0L)
        if (!isPlausibleEpochMs(systemWallMs) || systemWallMs < persistedFloorUtcMs - BACKWARD_JUMP_TOLERANCE_MS) {
            return if (isPlausibleEpochMs(floorEstimate)) floorEstimate else persistedFloorUtcMs
        }
    }
    return systemWallMs
}

/**
 * Offline-first fallback clock for RTC-less Carlinkit head units that cold-boot at a stale wall-clock
 * time (e.g. 3:09 AM) before OS NTP or GPS time updates.
 *
 * Priority & persistence:
 * 1. Persists the last trusted UTC stamp + boot count to SharedPreferences so same-boot launcher
 *    restarts restore exact time offline and cold boots never rewind behind the last verified time.
 * 2. Reads raw NMEA satellite UTC sentences (`$GNRMC`/`$GPRMC`/`$GPZDA`) straight from the GNSS
 *    receiver when available, completely offline — immune to HALs that copy the broken OS clock into
 *    `Location.getTime()`.
 * 3. Accepts validated `GPS_PROVIDER` fix timestamps offline if they do not rewind or echo a stale
 *    OS wall clock.
 * 4. Opportunistically refreshes via HTTP `Date` headers whenever the box connects to Wi-Fi/hotspot.
 */
internal object TrustedClock {
    private val httpClient by lazy {
        HttpClients.plain
            .newBuilder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private val stateLock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var currentBootCount: Int = -1

    private var syncedUtcMs: Long = 0L
    private var syncedElapsedMs: Long = 0L
    private var persistedFloorUtcMs: Long = 0L
    private var syncedPriority: Int = 0
    private var lastVerifiedElapsedMs: Long = 0L
    private var lastPersistedElapsedMs: Long = 0L

    private val initialized = AtomicBoolean(false)
    private val syncInFlight = AtomicBoolean(false)
    private val revisionCounter = AtomicLong(0L)
    private val mutableSyncRevision = MutableStateFlow(0L)
    val syncRevision: StateFlow<Long> = mutableSyncRevision.asStateFlow()

    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val app = context.applicationContext
        appContext = app
        val bootCount =
            try {
                Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1)
            } catch (_: Exception) {
                -1
            }
        currentBootCount = bootCount
        try {
            val prefs = app.getSharedPreferences(CLOCK_PREFS, Context.MODE_PRIVATE)
            val savedUtc = prefs.getLong(KEY_SYNCED_UTC_MS, 0L)
            val savedElapsed = prefs.getLong(KEY_SYNCED_ELAPSED_MS, 0L)
            val savedBoot = prefs.getInt(KEY_BOOT_COUNT, -1)
            val savedSource = prefs.getInt(KEY_SYNC_SOURCE, 0)
            val nowElapsed = SystemClock.elapsedRealtime()
            if (isPlausibleEpochMs(savedUtc)) {
                synchronized(stateLock) {
                    persistedFloorUtcMs = savedUtc
                    val sameBoot =
                        savedBoot >= 0 &&
                            bootCount == savedBoot &&
                            savedElapsed > 0L &&
                            nowElapsed >= savedElapsed
                    if (sameBoot) {
                        syncedUtcMs = savedUtc
                        syncedElapsedMs = savedElapsed
                        syncedPriority = savedSource
                        if (savedSource >= SOURCE_VERIFIED) {
                            lastVerifiedElapsedMs = savedElapsed
                        }
                        lastPersistedElapsedMs = savedElapsed
                    }
                }
            }
        } catch (err: Exception) {
            Log.w(TAG, "Failed to restore persisted clock: ${err.message}")
        }
    }

    fun nowEpochMs(): Long {
        val elapsed = SystemClock.elapsedRealtime()
        val snapUtc: Long
        val snapElapsed: Long
        val snapFloor: Long
        synchronized(stateLock) {
            snapUtc = syncedUtcMs
            snapElapsed = syncedElapsedMs
            snapFloor = persistedFloorUtcMs
        }
        return resolveEffectiveEpochMs(
            systemWallMs = System.currentTimeMillis(),
            elapsedRealtimeMs = elapsed,
            syncedUtcMs = snapUtc,
            syncedElapsedMs = snapElapsed,
            persistedFloorUtcMs = snapFloor,
        )
    }

    fun recordNetworkTime(dateHeader: String?) {
        val parsedMs = parseHttpDateEpochMs(dateHeader) ?: return
        val elapsedNow = SystemClock.elapsedRealtime()
        applySync(utcMs = parsedMs, elapsedNow = elapsedNow, priority = SOURCE_VERIFIED, forcePersist = true)
    }

    fun recordNmeaUtcTime(rawSentence: String?) {
        val parsedMs = parseNmeaUtcEpochMs(rawSentence) ?: return
        val elapsedNow = SystemClock.elapsedRealtime()
        synchronized(stateLock) {
            // Reject wild backward/forward jumps against a fresh verified sync.
            if (syncedPriority >= SOURCE_VERIFIED &&
                lastVerifiedElapsedMs > 0L &&
                elapsedNow - lastVerifiedElapsedMs in 0L..VERIFIED_TRUST_WINDOW_MS
            ) {
                val netEstimate = syncedUtcMs + (elapsedNow - syncedElapsedMs).coerceAtLeast(0L)
                if (abs(parsedMs - netEstimate) > BACKWARD_JUMP_TOLERANCE_MS) return
            }
        }
        applySync(utcMs = parsedMs, elapsedNow = elapsedNow, priority = SOURCE_VERIFIED, forcePersist = false)
    }

    fun recordGnssTime(
        gpsTimeMs: Long,
        systemWallMs: Long = System.currentTimeMillis(),
    ) {
        val elapsedNow = SystemClock.elapsedRealtime()
        val hasRecentVerified: Boolean
        val knownFloor: Long
        synchronized(stateLock) {
            hasRecentVerified =
                syncedPriority >= SOURCE_VERIFIED &&
                lastVerifiedElapsedMs > 0L &&
                elapsedNow - lastVerifiedElapsedMs in 0L..VERIFIED_TRUST_WINDOW_MS
            knownFloor =
                if (isPlausibleEpochMs(syncedUtcMs) && syncedElapsedMs > 0L) {
                    maxOf(
                        persistedFloorUtcMs,
                        syncedUtcMs + (elapsedNow - syncedElapsedMs).coerceAtLeast(0L),
                    )
                } else {
                    persistedFloorUtcMs
                }
        }
        if (!shouldAcceptGnssFixTime(gpsTimeMs, systemWallMs, knownFloor, hasRecentVerified)) return
        applySync(utcMs = gpsTimeMs, elapsedNow = elapsedNow, priority = SOURCE_GNSS_FIX, forcePersist = false)
    }

    suspend fun syncFromNetwork(force: Boolean = false): Boolean {
        val elapsedNow = SystemClock.elapsedRealtime()
        val recentlySynced =
            synchronized(stateLock) {
                !force &&
                    syncedPriority >= SOURCE_VERIFIED &&
                    lastVerifiedElapsedMs > 0L &&
                    elapsedNow - lastVerifiedElapsedMs in 0L..NETWORK_SYNC_COOLDOWN_MS
            }
        if (recentlySynced) return true
        if (!syncInFlight.compareAndSet(false, true)) return false
        return try {
            withContext(Dispatchers.IO) {
                for (url in TIME_PROBE_URLS) {
                    val dateHeader =
                        fetchDateHeaderOrNull(url, useHead = true)
                            ?: fetchDateHeaderOrNull(url, useHead = false)
                    val parsedMs = parseHttpDateEpochMs(dateHeader)
                    if (parsedMs != null) {
                        val stampElapsed = SystemClock.elapsedRealtime()
                        applySync(
                            utcMs = parsedMs,
                            elapsedNow = stampElapsed,
                            priority = SOURCE_VERIFIED,
                            forcePersist = true,
                        )
                        Log.i(TAG, "Synced fallback UTC clock from $url")
                        return@withContext true
                    }
                }
                false
            }
        } finally {
            syncInFlight.set(false)
        }
    }

    private fun applySync(
        utcMs: Long,
        elapsedNow: Long,
        priority: Int,
        forcePersist: Boolean,
    ) {
        val jumped: Boolean
        val shouldPersist: Boolean
        synchronized(stateLock) {
            val prevEstimate =
                if (syncedElapsedMs > 0L) {
                    syncedUtcMs + (elapsedNow - syncedElapsedMs).coerceAtLeast(0L)
                } else {
                    0L
                }
            jumped = prevEstimate == 0L || abs(utcMs - prevEstimate) > 30_000L
            syncedUtcMs = utcMs
            syncedElapsedMs = elapsedNow
            syncedPriority = maxOf(priority, if (jumped) priority else syncedPriority)
            if (priority >= SOURCE_VERIFIED) {
                lastVerifiedElapsedMs = elapsedNow
            }
            if (utcMs > persistedFloorUtcMs) {
                persistedFloorUtcMs = utcMs
            }
            val last = lastPersistedElapsedMs
            shouldPersist = forcePersist || jumped || last <= 0L || elapsedNow - last !in 0L..DISK_PERSIST_THROTTLE_MS
            if (shouldPersist) {
                lastPersistedElapsedMs = elapsedNow
            }
        }
        if (shouldPersist) {
            persist(utcMs, elapsedNow, priority)
        }
        if (jumped || abs(System.currentTimeMillis() - utcMs) > CLOCK_DRIFT_OVERRIDE_THRESHOLD_MS) {
            mutableSyncRevision.value = revisionCounter.incrementAndGet()
        }
    }

    private fun persist(
        utcMs: Long,
        elapsedNow: Long,
        priority: Int,
    ) {
        val app = appContext ?: return
        try {
            app.getSharedPreferences(CLOCK_PREFS, Context.MODE_PRIVATE).edit {
                putLong(KEY_SYNCED_UTC_MS, utcMs)
                putLong(KEY_SYNCED_ELAPSED_MS, elapsedNow)
                putInt(KEY_BOOT_COUNT, currentBootCount)
                putInt(KEY_SYNC_SOURCE, priority)
            }
        } catch (err: Exception) {
            Log.w(TAG, "Failed persisting clock: ${err.message}")
        }
    }

    private fun fetchDateHeaderOrNull(
        url: String,
        useHead: Boolean,
    ): String? {
        val builder =
            Request
                .Builder()
                .url(url)
                .header("User-Agent", butcherUserAgent)
                .header("Cache-Control", "no-cache")
        val request = (if (useHead) builder.head() else builder.get()).build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                response.headers["Date"]?.takeIf { it.isNotBlank() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
