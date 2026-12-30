package com.butcher.launcher.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.preferKeepClear
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.butcher.launcher.core.settings.GlassStylePreset
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Translucent frosted glass modifier with transparent Haze fallback so WebView map roads
 * visibly show through, optional borderless matte smoked mode, and full preset/custom tuning.
 */
@Composable
internal fun Modifier.butcherGlass(
    shape: Shape,
    hazeState: HazeState,
    blurRadius: Dp = Dp.Unspecified,
    tintAlpha: Float = -1f,
): Modifier {
    val spec = LocalButcherThemeSpec.current
    val glass = LocalButcherGlassConfig.current

    val tintColor =
        when (glass.style) {
            GlassStylePreset.BUTCHER_SMOKED -> {
                if (spec.isDark) Color(0xFF181A1E) else Color(0xFFF2F4F7)
            }

            GlassStylePreset.FEMTO_FROSTED -> {
                if (spec.isDark) Color(0xFF2E3136) else Color(0xFFF4F5F7)
            }

            GlassStylePreset.OBSIDIAN_DARK -> {
                if (spec.isDark) Color(0xFF131417) else Color(0xFFFFFFFF)
            }

            GlassStylePreset.CUSTOM -> {
                Color(glass.customColorArgb)
            }
        }

    val resolvedAlpha =
        if (tintAlpha >= 0f) {
            tintAlpha.coerceIn(0.18f, 0.96f)
        } else {
            glass.opacity.coerceIn(0.22f, 0.95f)
        }

    val resolvedBlur =
        if (blurRadius != Dp.Unspecified) {
            blurRadius
        } else {
            glass.blurDp.coerceIn(0f, 30f).dp
        }

    val borderAlpha = glass.borderAlpha.coerceIn(0f, 0.45f)
    val showBorder = borderAlpha > 0.005f
    val borderColor =
        if (spec.isDark) {
            Color.White.copy(alpha = borderAlpha)
        } else {
            Color.Black.copy(alpha = (borderAlpha * 0.65f).coerceAtMost(0.30f))
        }

    val useSheen =
        glass.style == GlassStylePreset.FEMTO_FROSTED || glass.style == GlassStylePreset.CUSTOM
    val frostedSheen =
        if (spec.isDark) {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.035f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.035f),
                    ),
            )
        } else {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.18f),
                        Color.Transparent,
                    ),
            )
        }

    val shadowAlpha = if (spec.isDark) 0.44f else 0.16f
    val baseModifier =
        this
            .preferKeepClear()
            .shadow(
                elevation = 10.dp,
                shape = shape,
                clip = true,
                ambientColor = Color.Black.copy(alpha = shadowAlpha),
                spotColor = Color.Black.copy(alpha = shadowAlpha),
            )

    val blurredModifier =
        if (resolvedBlur > 0.5.dp) {
            baseModifier.hazeBlur(
                input = HazeInput.Sources(hazeState),
                style =
                    HazeBlurStyle {
                        backgroundColor(Color.Transparent)
                        blurRadius(resolvedBlur)
                    },
                performanceMode = HazePerformanceMode.Performance,
            )
        } else {
            baseModifier
        }

    return blurredModifier
        .background(tintColor.copy(alpha = resolvedAlpha), shape)
        .then(if (useSheen) Modifier.background(frostedSheen, shape) else Modifier)
        .then(if (showBorder) Modifier.border(width = 1.dp, color = borderColor, shape = shape) else Modifier)
}
