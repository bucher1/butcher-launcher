package com.butcher.launcher.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.butcher.launcher.core.common.isNightAtLocation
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
    val customColorArgb: Int = 0xFF1E2024.toInt(),
    val opacity: Float = 0.62f,
    val blurDp: Float = 18f,
    val borderAlpha: Float = 0.22f,
    val cornerRadiusDp: Float = 12f,
)

internal val LocalButcherDarkTheme = staticCompositionLocalOf { true }
internal val LocalButcherThemeSpec = staticCompositionLocalOf { themeSpecFor(ThemePreset.OBSIDIAN_STEEL) }
internal val LocalButcherGlassConfig = staticCompositionLocalOf { ButcherGlassConfig() }

internal val GraphiteGlassDark = Color(0xFF131417)
internal val GraphiteGlassLight = Color(0xFFF6F7F9)
internal val GraphiteHairlineDark = Color(0x22FFFFFF)
internal val GraphiteHairlineLight = Color(0x22000000)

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
                buildingHex = "#25282D",
                accentBg = "#111214",
                accentWater = "#112840",
                accentLand = "#16171A",
                accentRoadMajor = "#454950",
                accentRoadMinor = "#26282C",
                accentRoadCasing = "#0A0B0D",
                accentBuilding = "#202226",
                accentLabel = "#A1A6AE",
            ),
    )

private val ArcticSilverSpec =
    ButcherThemeSpec(
        preset = ThemePreset.ARCTIC_SILVER,
        isDark = false,
        glassSurface = GraphiteGlassLight,
        glassHairline = GraphiteHairlineLight,
        accent = Color(0xFF18181B),
        swatchMapBg = Color(0xFFF4F5F7),
        swatchRoad = Color(0xFFB0B6BF),
        colorScheme =
            lightColorScheme(
                primary = Color(0xFF18181B),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFE5E7EB),
                onPrimaryContainer = Color(0xFF111214),
                secondary = Color(0xFF525866),
                onSecondary = Color(0xFFFFFFFF),
                background = Color(0xFFF4F5F7),
                onBackground = Color(0xFF111214),
                surface = GraphiteGlassLight,
                onSurface = Color(0xFF111214),
                surfaceVariant = Color(0xFFE5E7EB),
                onSurfaceVariant = Color(0xFF525866),
                outline = Color(0xFFCBD5E1),
                error = Color(0xFFDC2626),
                onError = Color(0xFFFFFFFF),
            ),
        mapPalette =
            MapPalette(
                useLightBase = true,
                bgHex = "#F4F5F7",
                markerHex = "#18181B",
                buildingHex = "#D6D9DE",
                accentBg = "#F4F5F7",
                accentWater = "#BED6EC",
                accentLand = "#EFEFEF",
                accentRoadMajor = "#C8CDD4",
                accentRoadMinor = "#E2E5E9",
                accentRoadCasing = "#AEB5BF",
                accentBuilding = "#E3E5E8",
                accentLabel = "#4B5563",
            ),
    )

internal fun themeSpecFor(preset: ThemePreset): ButcherThemeSpec =
    when (preset) {
        ThemePreset.OBSIDIAN_STEEL -> ObsidianSteelSpec
        ThemePreset.ARCTIC_SILVER -> ArcticSilverSpec
    }

@Composable
internal fun ButcherTheme(
    themePreset: ThemePreset,
    dayThemePreset: ThemePreset = ThemePreset.ARCTIC_SILVER,
    nightThemePreset: ThemePreset = ThemePreset.OBSIDIAN_STEEL,
    autoDayNight: Boolean = false,
    locationLat: Double? = null,
    locationLon: Double? = null,
    nowEpochMs: Long = System.currentTimeMillis(),
    glassConfig: ButcherGlassConfig = ButcherGlassConfig(),
    content: @Composable () -> Unit,
) {
    val activePreset =
        if (autoDayNight) {
            val isNight = isNightAtLocation(lat = locationLat, lon = locationLon, nowEpochMs = nowEpochMs)
            if (isNight) nightThemePreset else dayThemePreset
        } else {
            themePreset
        }
    val spec = themeSpecFor(activePreset)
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
