package com.butcher.launcher.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.butcher.launcher.core.settings.GlassStylePreset
import com.butcher.launcher.core.settings.ThemePreset

internal data class MapPalette(
    val useLightBase: Boolean,
    val bgHex: String,
    val markerHex: String,
    val buildingHex: String,
    val accentBg: String = "",
    val accentWater: String = "",
    val accentLand: String = "",
    val accentRoadMajor: String = "",
    val accentRoadMinor: String = "",
    val accentRoadCasing: String = "",
    val accentBuilding: String = "",
    val accentLabel: String = "",
)

internal data class ButcherThemeSpec(
    val preset: ThemePreset,
    val isDark: Boolean,
    val glassSurface: Color,
    val glassHairline: Color,
    val accent: Color,
    val swatchMapBg: Color,
    val swatchRoad: Color,
    val colorScheme: ColorScheme,
    val mapPalette: MapPalette,
)

internal data class ButcherGlassConfig(
    val style: GlassStylePreset = GlassStylePreset.OBSIDIAN_DARK,
    val opacity: Float = 0.74f,
    val blurDp: Float = 18f,
    val cornerRadiusDp: Float = 12f,
)

internal val LocalButcherDarkTheme = staticCompositionLocalOf { true }
internal val LocalButcherThemeSpec = staticCompositionLocalOf { themeSpecFor(ThemePreset.OBSIDIAN_STEEL) }
internal val LocalButcherGlassConfig = compositionLocalOf { ButcherGlassConfig() }

internal val GraphiteGlassDark = Color(0xFF131417)
internal val GraphiteHairlineDark = Color(0x22FFFFFF)

/**
 * Clean Femto-inspired automotive typography scale using Android's system sans-serif
 * (FontFamily.Default) with crisp in-car proportions across HUD cards, dialogs, and settings.
 */
internal val ButcherTypography =
    Typography(
        headlineMedium =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.4).sp,
            ),
        headlineSmall =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                letterSpacing = (-0.2).sp,
            ),
        titleLarge =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                letterSpacing = 0.sp,
            ),
        titleMedium =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                letterSpacing = 0.sp,
            ),
        titleSmall =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                letterSpacing = 0.1.sp,
            ),
        bodyMedium =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
        bodySmall =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.15.sp,
            ),
        labelLarge =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.1.sp,
            ),
        labelMedium =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.25.sp,
            ),
        labelSmall =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.35.sp,
            ),
    )

private val ObsidianSteelSpec =
    ButcherThemeSpec(
        preset = ThemePreset.OBSIDIAN_STEEL,
        isDark = true,
        glassSurface = GraphiteGlassDark,
        glassHairline = GraphiteHairlineDark,
        accent = Color(0xFFF4F4F5),
        swatchMapBg = Color(0xFF111214),
        swatchRoad = Color(0xFF8C919A),
        colorScheme =
            darkColorScheme(
                primary = Color(0xFFF4F4F5),
                onPrimary = Color(0xFF111214),
                primaryContainer = Color(0xFF26282D),
                onPrimaryContainer = Color(0xFFFAFAFA),
                secondary = Color(0xFF9CA0A8),
                onSecondary = Color(0xFF111214),
                background = Color(0xFF111214),
                onBackground = Color(0xFFFAFAFA),
                surface = GraphiteGlassDark,
                onSurface = Color(0xFFFAFAFA),
                surfaceVariant = Color(0xFF202226),
                onSurfaceVariant = Color(0xFF9CA0A8),
                outline = Color(0xFF32353B),
                error = Color(0xFFEF4444),
                onError = Color(0xFFFFFFFF),
            ),
        mapPalette =
            MapPalette(
                useLightBase = false,
                bgHex = "#111214",
                markerHex = "#FFFFFF",
                buildingHex = "#282C33",
                accentBg = "#111214",
                accentWater = "#112840",
                accentLand = "#16171A",
                accentRoadMajor = "#7B8391",
                accentRoadMinor = "#2B2E34",
                accentRoadCasing = "#0A0B0D",
                accentBuilding = "#282C33",
                accentLabel = "#A1A6AE",
            ),
    )

internal fun themeSpecFor(preset: ThemePreset): ButcherThemeSpec =
    when (preset) {
        ThemePreset.OBSIDIAN_STEEL -> ObsidianSteelSpec
    }

@Composable
internal fun ButcherTheme(
    themePreset: ThemePreset = ThemePreset.OBSIDIAN_STEEL,
    glassConfig: ButcherGlassConfig = ButcherGlassConfig(),
    content: @Composable () -> Unit,
) {
    val spec = themeSpecFor(themePreset)
    CompositionLocalProvider(
        LocalButcherDarkTheme provides spec.isDark,
        LocalButcherThemeSpec provides spec,
        LocalButcherGlassConfig provides glassConfig,
    ) {
        MaterialTheme(
            colorScheme = spec.colorScheme,
            typography = ButcherTypography,
            content = content,
        )
    }
}
