package com.butcher.launcher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.butcher.launcher.core.common.isNightAtLocation
import com.butcher.launcher.core.settings.ThemeMode

internal val LocalButcherDarkTheme = staticCompositionLocalOf { true }

// Butcher Graphite OEM palette — calm smoked charcoal-gray glass, silver highlights, zero neon.
internal val GraphiteGlassDark = Color(0xFF1A1D23)
internal val GraphiteGlassLight = Color(0xFFF8FAFC)
internal val GraphiteHairlineDark = Color(0x30FFFFFF)
internal val GraphiteHairlineLight = Color(0x1F0F172A)
internal val GraphiteMutedDark = Color(0xFF9CA3AF)
internal val GraphiteMutedLight = Color(0xFF475569)

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFFE2E8F0),
        onPrimary = Color(0xFF111418),
        primaryContainer = Color(0xFF2B313C),
        onPrimaryContainer = Color(0xFFF8FAFC),
        secondary = Color(0xFF9CA3AF),
        onSecondary = Color(0xFF111418),
        background = Color(0xFF111418),
        onBackground = Color(0xFFF8FAFC),
        surface = GraphiteGlassDark,
        onSurface = Color(0xFFF8FAFC),
        surfaceVariant = Color(0xFF232831),
        onSurfaceVariant = GraphiteMutedDark,
        outline = Color(0xFF363D4A),
        error = Color(0xFFEF4444),
        onError = Color(0xFFFFFFFF),
    )

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF1E293B),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE2E8F0),
        onPrimaryContainer = Color(0xFF0F172A),
        secondary = Color(0xFF475569),
        onSecondary = Color(0xFFFFFFFF),
        background = Color(0xFFF1F5F9),
        onBackground = Color(0xFF0F172A),
        surface = GraphiteGlassLight,
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE2E8F0),
        onSurfaceVariant = GraphiteMutedLight,
        outline = Color(0xFFCBD5E1),
        error = Color(0xFFDC2626),
        onError = Color(0xFFFFFFFF),
    )

@Composable
internal fun ButcherTheme(
    themeMode: ThemeMode,
    autoDayNight: Boolean = false,
    locationLat: Double? = null,
    locationLon: Double? = null,
    nowEpochMs: Long = System.currentTimeMillis(),
    content: @Composable () -> Unit,
) {
    val isDark =
        if (autoDayNight) {
            isNightAtLocation(lat = locationLat, lon = locationLon, nowEpochMs = nowEpochMs)
        } else {
            when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
        }
    CompositionLocalProvider(LocalButcherDarkTheme provides isDark) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColors else LightColors,
            content = content,
        )
    }
}
