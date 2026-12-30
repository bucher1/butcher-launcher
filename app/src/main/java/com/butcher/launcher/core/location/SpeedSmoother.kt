package com.butcher.launcher.core.location

private const val STOP_ENTER_MPS = 0.95f
private const val STOP_EXIT_MPS = 1.05f
private const val MAX_PLAUSIBLE_MPS = 115f

/**
 * 1:1 Google Maps style GNSS speed handler:
 * - Passes hardware Doppler speed straight through per fix with zero EMA drag or cruise deadband.
 * - Clamps stationary GPS noise cleanly to 0 below ~3.4 km/h (0.95 m/s) and unlocks above ~3.8 km/h.
 */
internal class SpeedSmoother {
    private var currentMps: Float = 0f
    private var stopped: Boolean = true

    @Synchronized
    fun update(rawSpeedMps: Float?): Float {
        val raw = rawSpeedMps?.takeIf { it.isFinite() && it in 0f..MAX_PLAUSIBLE_MPS } ?: 0f
        if (stopped) {
            if (raw >= STOP_EXIT_MPS) {
                stopped = false
                currentMps = raw
            } else {
                currentMps = 0f
            }
        } else {
            if (raw <= STOP_ENTER_MPS) {
                stopped = true
                currentMps = 0f
            } else {
                currentMps = raw
            }
        }
        return currentMps
    }

    @Synchronized
    fun reset() {
        currentMps = 0f
        stopped = true
    }
}
