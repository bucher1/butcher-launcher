package com.butcher.launcher.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.butcher.launcher.R
import com.butcher.launcher.core.common.isNightAtLocation
import com.butcher.launcher.core.settings.HudFontStyle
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

internal val LocalButcherDarkTheme = staticCompositionLocalOf { true }
internal val LocalButcherThemeSpec = staticCompositionLocalOf { themeSpecFor(ThemePreset.OBSIDIAN_STEEL) }
internal val LocalButcherFontFamily = staticCompositionLocalOf<FontFamily> { fontFamilyFor(HudFontStyle.INTER) }

internal val GraphiteGlassDark = Color(0xFF232832)
internal val GraphiteGlassLight = Color(0xFFF8FAFC)
internal val GraphiteHairlineDark = Color(0x38FFFFFF)
internal val GraphiteHairlineLight = Color(0x280F172A)

private val ObsidianSteelSpec =
    ButcherThemeSpec(
        preset = ThemePreset.OBSIDIAN_STEEL,
        isDark = true,
        glassSurface = GraphiteGlassDark,
        glassHairline = GraphiteHairlineDark,
        accent = Color(0xFFE2E8F0),
        swatchMapBg = Color(0xFF12151A),
        swatchRoad = Color(0xFFCBD5E1),
        colorScheme =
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
                onSurfaceVariant = Color(0xFF9CA3AF),
                outline = Color(0xFF363D4A),
                error = Color(0xFFEF4444),
                onError = Color(0xFFFFFFFF),
            ),
        mapPalette =
            MapPalette(
                useLightBase = false,
                bgHex = "#12151A",
                markerHex = "#38BDF8",
                buildingHex = "#2B3240",
            ),
    )

private val ArcticSilverSpec =
    ButcherThemeSpec(
        preset = ThemePreset.ARCTIC_SILVER,
        isDark = false,
        glassSurface = GraphiteGlassLight,
        glassHairline = GraphiteHairlineLight,
        accent = Color(0xFF1E293B),
        swatchMapBg = Color(0xFFECEFF3),
        swatchRoad = Color(0xFF374151),
        colorScheme =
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
                onSurfaceVariant = Color(0xFF475569),
                outline = Color(0xFFCBD5E1),
                error = Color(0xFFDC2626),
                onError = Color(0xFFFFFFFF),
            ),
        mapPalette =
            MapPalette(
                useLightBase = true,
                bgHex = "#F1F5F9",
                markerHex = "#2563EB",
                buildingHex = "#CBD5E1",
            ),
    )

private val CockpitAmberSpec =
    ButcherThemeSpec(
        preset = ThemePreset.COCKPIT_AMBER,
        isDark = true,
        glassSurface = Color(0xFF231D19),
        glassHairline = Color(0x45FF8A2B),
        accent = Color(0xFFFF8A2B),
        swatchMapBg = Color(0xFF101113),
        swatchRoad = Color(0xFFFF8A2B),
        colorScheme =
            darkColorScheme(
                primary = Color(0xFFFF8A2B),
                onPrimary = Color(0xFF17110C),
                primaryContainer = Color(0xFF3A2414),
                onPrimaryContainer = Color(0xFFFFDFC4),
                secondary = Color(0xFFD6A884),
                onSecondary = Color(0xFF17110C),
                background = Color(0xFF101113),
                onBackground = Color(0xFFFAF5F0),
                surface = Color(0xFF171412),
                onSurface = Color(0xFFFAF5F0),
                surfaceVariant = Color(0xFF241E1A),
                onSurfaceVariant = Color(0xFFB8A699),
                outline = Color(0xFF4D3828),
                error = Color(0xFFEF4444),
                onError = Color(0xFFFFFFFF),
            ),
        mapPalette =
            MapPalette(
                useLightBase = false,
                bgHex = "#101215",
                markerHex = "#FFF7ED",
                buildingHex = "#292E38",
                accentBg = "#101215",
                accentWater = "#0A0C0F",
                accentLand = "#15181C",
                accentRoadMajor = "#C2722E",
                accentRoadMinor = "#2B3038",
                accentRoadCasing = "#0A0B0E",
                accentBuilding = "#1E2229",
                accentLabel = "#CFC0B2",
            ),
    )

private val MidnightCobaltSpec =
    ButcherThemeSpec(
        preset = ThemePreset.MIDNIGHT_COBALT,
        isDark = true,
        glassSurface = Color(0xFF182234),
        glassHairline = Color(0x4260A5FA),
        accent = Color(0xFF60A5FA),
        swatchMapBg = Color(0xFF0A111D),
        swatchRoad = Color(0xFF60A5FA),
        colorScheme =
            darkColorScheme(
                primary = Color(0xFF60A5FA),
                onPrimary = Color(0xFF081221),
                primaryContainer = Color(0xFF182A44),
                onPrimaryContainer = Color(0xFFDBEAFE),
                secondary = Color(0xFF93C5FD),
                onSecondary = Color(0xFF081221),
                background = Color(0xFF0A111D),
                onBackground = Color(0xFFF0F6FF),
                surface = Color(0xFF0D1524),
                onSurface = Color(0xFFF0F6FF),
                surfaceVariant = Color(0xFF162238),
                onSurfaceVariant = Color(0xFF94A8C4),
                outline = Color(0xFF283C5C),
                error = Color(0xFFEF4444),
                onError = Color(0xFFFFFFFF),
            ),
        mapPalette =
            MapPalette(
                useLightBase = false,
                bgHex = "#0A0F18",
                markerHex = "#F8FAFC",
                buildingHex = "#1E2B40",
                accentBg = "#0A0F18",
                accentWater = "#060A12",
                accentLand = "#0F1622",
                accentRoadMajor = "#3F72B8",
                accentRoadMinor = "#1D2838",
                accentRoadCasing = "#070B12",
                accentBuilding = "#141E2E",
                accentLabel = "#B6CBE6",
            ),
    )

private val EmeraldCarbonSpec =
    ButcherThemeSpec(
        preset = ThemePreset.EMERALD_CARBON,
        isDark = true,
        glassSurface = Color(0xFF1E2623),
        glassHairline = Color(0x3D34D399),
        accent = Color(0xFF34D399),
        swatchMapBg = Color(0xFF101412),
        swatchRoad = Color(0xFF34D399),
        colorScheme =
            darkColorScheme(
                primary = Color(0xFF34D399),
                onPrimary = Color(0xFF071A13),
                primaryContainer = Color(0xFF163329),
                onPrimaryContainer = Color(0xFFD1FAE5),
                secondary = Color(0xFF6EE7B7),
                onSecondary = Color(0xFF071A13),
                background = Color(0xFF101412),
                onBackground = Color(0xFFF0FAF6),
                surface = Color(0xFF131917),
                onSurface = Color(0xFFF0FAF6),
                surfaceVariant = Color(0xFF1C2622),
                onSurfaceVariant = Color(0xFF96ADA4),
                outline = Color(0xFF2C3F37),
                error = Color(0xFFEF4444),
                onError = Color(0xFFFFFFFF),
            ),
        mapPalette =
            MapPalette(
                useLightBase = false,
                bgHex = "#101312",
                markerHex = "#F0FDF4",
                buildingHex = "#25302B",
                accentBg = "#101312",
                accentWater = "#090C0B",
                accentLand = "#151F1A",
                accentRoadMajor = "#2E9E74",
                accentRoadMinor = "#252D29",
                accentRoadCasing = "#0A0D0C",
                accentBuilding = "#1B221F",
                accentLabel = "#BDD6CC",
            ),
    )

private val DesertSandSpec =
    ButcherThemeSpec(
        preset = ThemePreset.DESERT_SAND,
        isDark = false,
        glassSurface = Color(0xFFF5F1EA),
        glassHairline = Color(0x338C6239),
        accent = Color(0xFF8C6239),
        swatchMapBg = Color(0xFFF2EAE0),
        swatchRoad = Color(0xFFB07D4F),
        colorScheme =
            lightColorScheme(
                primary = Color(0xFF7A5330),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFE8DAC9),
                onPrimaryContainer = Color(0xFF2C2016),
                secondary = Color(0xFF8C6239),
                onSecondary = Color(0xFFFFFFFF),
                background = Color(0xFFF2EAE0),
                onBackground = Color(0xFF2A211B),
                surface = Color(0xFFF5F1EA),
                onSurface = Color(0xFF2A211B),
                surfaceVariant = Color(0xFFE7DDD0),
                onSurfaceVariant = Color(0xFF6B5B4E),
                outline = Color(0xFFCBBBA8),
                error = Color(0xFFDC2626),
                onError = Color(0xFFFFFFFF),
            ),
        mapPalette =
            MapPalette(
                useLightBase = true,
                bgHex = "#F2EAE0",
                markerHex = "#1C1917",
                buildingHex = "#DFD3C3",
                accentBg = "#F2EAE0",
                accentWater = "#B8C7D1",
                accentLand = "#EBE0D1",
                accentRoadMajor = "#B07D4F",
                accentRoadMinor = "#DDD2C3",
                accentRoadCasing = "#C8B9A6",
                accentBuilding = "#DFD3C3",
                accentLabel = "#4A3E35",
            ),
    )

private val CrimsonTrackSpec =
    ButcherThemeSpec(
        preset = ThemePreset.CRIMSON_TRACK,
        isDark = true,
        glassSurface = Color(0xFF201D20),
        glassHairline = Color(0x4AEF4444),
        accent = Color(0xFFEF4444),
        swatchMapBg = Color(0xFF0B0B0D),
        swatchRoad = Color(0xFFEF4444),
        colorScheme =
            darkColorScheme(
                primary = Color(0xFFEF4444),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFF3B1518),
                onPrimaryContainer = Color(0xFFFEE2E2),
                secondary = Color(0xFFF87171),
                onSecondary = Color(0xFF1A0909),
                background = Color(0xFF0B0B0D),
                onBackground = Color(0xFFFAFAFA),
                surface = Color(0xFF121214),
                onSurface = Color(0xFFFAFAFA),
                surfaceVariant = Color(0xFF1E1E22),
                onSurfaceVariant = Color(0xFFA1A1AA),
                outline = Color(0xFF472528),
                error = Color(0xFFEF4444),
                onError = Color(0xFFFFFFFF),
            ),
        mapPalette =
            MapPalette(
                useLightBase = false,
                bgHex = "#0C0C0E",
                markerHex = "#FAFAFA",
                buildingHex = "#26262E",
                accentBg = "#0C0C0E",
                accentWater = "#08080A",
                accentLand = "#131316",
                accentRoadMajor = "#B03238",
                accentRoadMinor = "#292B30",
                accentRoadCasing = "#070709",
                accentBuilding = "#1A1A1F",
                accentLabel = "#CECED4",
            ),
    )

internal fun themeSpecFor(preset: ThemePreset): ButcherThemeSpec =
    when (preset) {
        ThemePreset.OBSIDIAN_STEEL -> ObsidianSteelSpec
        ThemePreset.ARCTIC_SILVER -> ArcticSilverSpec
        ThemePreset.COCKPIT_AMBER -> CockpitAmberSpec
        ThemePreset.MIDNIGHT_COBALT -> MidnightCobaltSpec
        ThemePreset.EMERALD_CARBON -> EmeraldCarbonSpec
        ThemePreset.DESERT_SAND -> DesertSandSpec
        ThemePreset.CRIMSON_TRACK -> CrimsonTrackSpec
    }

private val InterFontFamily =
    FontFamily(
        Font(R.font.inter_light, FontWeight.Light),
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
    )

private val SpaceGroteskFontFamily =
    FontFamily(
        Font(R.font.space_grotesk_regular, FontWeight.Light),
        Font(R.font.space_grotesk_regular, FontWeight.Normal),
        Font(R.font.space_grotesk_regular, FontWeight.Medium),
        Font(R.font.space_grotesk_bold, FontWeight.SemiBold),
        Font(R.font.space_grotesk_bold, FontWeight.Bold),
    )

private val PlusJakartaFontFamily =
    FontFamily(
        Font(R.font.plus_jakarta_sans_regular, FontWeight.Light),
        Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
        Font(R.font.plus_jakarta_sans_regular, FontWeight.Medium),
        Font(R.font.plus_jakarta_sans_bold, FontWeight.SemiBold),
        Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    )

private val OswaldFontFamily =
    FontFamily(
        Font(R.font.oswald_regular, FontWeight.Light),
        Font(R.font.oswald_regular, FontWeight.Normal),
        Font(R.font.oswald_regular, FontWeight.Medium),
        Font(R.font.oswald_bold, FontWeight.SemiBold),
        Font(R.font.oswald_bold, FontWeight.Bold),
    )

private val RobotoMonoFontFamily =
    FontFamily(
        Font(R.font.roboto_mono_regular, FontWeight.Light),
        Font(R.font.roboto_mono_regular, FontWeight.Normal),
        Font(R.font.roboto_mono_regular, FontWeight.Medium),
        Font(R.font.roboto_mono_bold, FontWeight.SemiBold),
        Font(R.font.roboto_mono_bold, FontWeight.Bold),
    )

internal fun fontFamilyFor(style: HudFontStyle): FontFamily =
    when (style) {
        HudFontStyle.INTER -> InterFontFamily
        HudFontStyle.SPACE_GROTESK -> SpaceGroteskFontFamily
        HudFontStyle.PLUS_JAKARTA_SANS -> PlusJakartaFontFamily
        HudFontStyle.OSWALD -> OswaldFontFamily
        HudFontStyle.ROBOTO_MONO -> RobotoMonoFontFamily
        HudFontStyle.SYSTEM_DEFAULT -> FontFamily.SansSerif
    }

private fun typographyFor(family: FontFamily): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = family),
        displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family),
        headlineLarge = base.headlineLarge.copy(fontFamily = family),
        headlineMedium = base.headlineMedium.copy(fontFamily = family),
        headlineSmall = base.headlineSmall.copy(fontFamily = family),
        titleLarge = base.titleLarge.copy(fontFamily = family),
        titleMedium = base.titleMedium.copy(fontFamily = family),
        titleSmall = base.titleSmall.copy(fontFamily = family),
        bodyLarge = base.bodyLarge.copy(fontFamily = family),
        bodyMedium = base.bodyMedium.copy(fontFamily = family),
        bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.copy(fontFamily = family),
        labelMedium = base.labelMedium.copy(fontFamily = family),
        labelSmall = base.labelSmall.copy(fontFamily = family),
    )
}

@Composable
internal fun ButcherTheme(
    themePreset: ThemePreset,
    hudFont: HudFontStyle = HudFontStyle.INTER,
    dayThemePreset: ThemePreset = ThemePreset.ARCTIC_SILVER,
    nightThemePreset: ThemePreset = ThemePreset.OBSIDIAN_STEEL,
    autoDayNight: Boolean = false,
    locationLat: Double? = null,
    locationLon: Double? = null,
    nowEpochMs: Long = System.currentTimeMillis(),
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
    val fontFamily = fontFamilyFor(hudFont)
    CompositionLocalProvider(
        LocalButcherDarkTheme provides spec.isDark,
        LocalButcherThemeSpec provides spec,
        LocalButcherFontFamily provides fontFamily,
    ) {
        MaterialTheme(
            colorScheme = spec.colorScheme,
            typography = typographyFor(fontFamily),
            content = content,
        )
    }
}
