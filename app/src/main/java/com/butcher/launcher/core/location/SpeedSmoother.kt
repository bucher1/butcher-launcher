package com.butcher.launcher.core.location

private const val STOP_ENTER_MPS = 0.95f
private const val STOP_EXIT_MPS = 1.05f
private const val MAX_PLAUSIBLE_MPS = 115f
private const val ACCEL_ALPHA = 0.52f
private const val DECEL_ALPHA = 0.65f
private const val MAX_STEP_DELTA_MPS = 5.5f

/**
 * GNSS speed handler tuned for Carlinkit head units:
 * - Clamps stationary GPS noise cleanly to 0 below ~3.4 km/h (0.95 m/s) and unlocks at ~3.8 km/h.
 * - Caps single-fix velocity spikes and applies light asymmetric EMA so numbers roll cleanly
 *   without skipping whole blocks on noisy fixes or feeling sluggish on braking.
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
                currentMps = raw.coerceAtMost(MAX_STEP_DELTA_MPS)
            } else {
                currentMps = 0f
            }
            return currentMps
        }
        if (raw <= STOP_ENTER_MPS) {
            stopped = true
            currentMps = 0f
            return currentMps
        }
        val cappedTarget = raw.coerceIn(currentMps - MAX_STEP_DELTA_MPS, currentMps + MAX_STEP_DELTA_MPS)
        val alpha = if (cappedTarget >= currentMps) ACCEL_ALPHA else DECEL_ALPHA
        currentMps += alpha * (cappedTarget - currentMps)
        return currentMps
    }

    @Synchronized
    fun reset() {
        currentMps = 0f
        stopped = true
    }
}
