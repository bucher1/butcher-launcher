package com.butcher.launcher.core.location

import kotlin.math.abs

private const val STOP_ENTER_MPS = 0.95f
private const val STOP_EXIT_MPS = 1.25f
private const val CRUISE_ALPHA = 0.82f
private const val FAST_CHANGE_THRESHOLD_MPS = 1.4f
private const val MAX_PLAUSIBLE_MPS = 115f

/**
 * Automotive-grade low-latency speed smoother designed to mimic a car's OEM digital cluster:
 * - Instant pass-through on braking/deceleration and strong acceleration (zero EMA lag tail).
 * - Light cruise damping only for tiny GNSS micro-jitter within ±1.4 m/s (~5 km/h).
 * - Crisp stop snap at <= 0.95 m/s (~3.4 km/h) so parked/stopped readings hit 0 immediately.
 */
internal class SpeedSmoother {
    private var smoothedMps: Float = 0f
    private var stopped: Boolean = true

    fun update(rawSpeedMps: Float?): Float {
        val raw = rawSpeedMps?.takeIf { it.isFinite() && it in 0f..MAX_PLAUSIBLE_MPS } ?: 0f
        if (stopped) {
            if (raw >= STOP_EXIT_MPS) {
                stopped = false
                smoothedMps = raw
            } else {
                smoothedMps = 0f
            }
        } else {
            if (raw <= STOP_ENTER_MPS) {
                stopped = true
                smoothedMps = 0f
            } else if (raw < smoothedMps || abs(raw - smoothedMps) >= FAST_CHANGE_THRESHOLD_MPS) {
                // Zero-lag deceleration & crisp acceleration: never trail behind braking.
                smoothedMps = raw
            } else {
                // Steady cruise: gently damp 1-2 km/h GPS jitter without adding lag.
                smoothedMps = smoothedMps + CRUISE_ALPHA * (raw - smoothedMps)
            }
        }
        return smoothedMps
    }

    fun reset() {
        smoothedMps = 0f
        stopped = true
    }
}
