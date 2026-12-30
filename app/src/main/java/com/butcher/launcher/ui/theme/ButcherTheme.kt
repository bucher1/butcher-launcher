package com.butcher.launcher.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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
    val style: GlassStylePreset = GlassStylePreset.BUTCHER_SMOKED,
    val customColorArgb: Int = 0xFF181A1E.toInt(),
    val opacity: Float = 0.74f,
    val blurDp: Float = 18f,
    val borderAlpha: Float = 0.0f,
    val cornerRadiusDp: Float = 12f,
)

internal val LocalButcherDarkTheme = staticCompositionLocalOf { true }
internal val LocalButcherThemeSpec = staticCompositionLocalOf { themeSpecFor(ThemePreset.OBSIDIAN_STEEL) }
internal val LocalButcherGlassConfig = compositionLocalOf { ButcherGlassConfig() }

internal val GraphiteGlassDark = Color(0xFF131417)
internal val GraphiteHairlineDark = Color(0x22FFFFFF)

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
            content = content,
        )
    }
}
