package com.butcher.launcher.core.location

private const val STOP_ENTER_MPS = 0.65f
private const val STOP_EXIT_MPS = 1.15f
private const val EMA_ALPHA = 0.45f
private const val MAX_PLAUSIBLE_MPS = 115f

/**
 * Exponential speed smoother with stop/start hysteresis so stationary GPS drift
 * stays cleanly at 0 without jitter while responsive acceleration stays crisp.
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
            } else {
                smoothedMps = smoothedMps + EMA_ALPHA * (raw - smoothedMps)
            }
        }
        return smoothedMps
    }

    fun reset() {
        smoothedMps = 0f
        stopped = true
    }
}
