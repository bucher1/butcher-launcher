package com.butcher.launcher.core.music

import android.graphics.Bitmap
import java.util.Locale

internal data class MusicState(
    val hasListenerPermission: Boolean = false,
    val isPlaying: Boolean = false,
    val hasActiveSession: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val packageName: String? = null,
    val artwork: Bitmap? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val positionUpdateElapsedMs: Long = 0L,
    val playbackSpeed: Float = 1f,
) {
    fun currentPositionMs(nowElapsedRealtimeMs: Long): Long {
        if (durationMs <= 0L) return positionMs.coerceAtLeast(0L)
        val extrapolated =
            if (isPlaying && positionUpdateElapsedMs > 0L) {
                val delta = (nowElapsedRealtimeMs - positionUpdateElapsedMs).coerceAtLeast(0L)
                positionMs + (delta * playbackSpeed.coerceAtLeast(0f)).toLong()
            } else {
                positionMs
            }
        return extrapolated.coerceIn(0L, durationMs)
    }
}

internal fun formatSongTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1_000L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
