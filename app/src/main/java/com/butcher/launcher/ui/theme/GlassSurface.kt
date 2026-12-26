package com.butcher.launcher.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.preferKeepClear
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
 * Translucent frosted glass modifier supporting Femto Frosted (greyish translucent),
 * Obsidian Dark (deep smoked), and Custom (user color wheel + opacity/blur/border).
 * Uses transparent Haze fallback so WebView map roads visibly glow through the card.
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
    val borderColor =
        if (spec.isDark) {
            Color.White.copy(alpha = borderAlpha)
        } else {
            Color.Black.copy(alpha = (borderAlpha * 0.65f).coerceIn(0f, 0.35f))
        }

    val frostedSheen =
        if (glass.style == GlassStylePreset.OBSIDIAN_DARK) {
            Brush.verticalGradient(
                colors =
                    listOf(
                        tintColor.copy(alpha = resolvedAlpha),
                        tintColor.copy(alpha = resolvedAlpha),
                    ),
            )
        } else if (spec.isDark) {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.06f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.08f),
                    ),
            )
        } else {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.24f),
                        Color.Transparent,
                    ),
            )
        }

    val shadowAlpha = if (spec.isDark) 0.36f else 0.14f
    val blurredModifier =
        if (resolvedBlur > 0.5.dp) {
            this
                .preferKeepClear()
                .shadow(
                    elevation = 8.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = shadowAlpha),
                    spotColor = Color.Black.copy(alpha = shadowAlpha),
                ).clip(shape)
                .hazeBlur(
                    input = HazeInput.Sources(hazeState),
                    style =
                        HazeBlurStyle {
                            backgroundColor(Color.Transparent)
                            blurRadius(resolvedBlur)
                        },
                    performanceMode = HazePerformanceMode.Performance,
                )
        } else {
            this
                .preferKeepClear()
                .shadow(
                    elevation = 8.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = shadowAlpha),
                    spotColor = Color.Black.copy(alpha = shadowAlpha),
                ).clip(shape)
        }

    return blurredModifier
        .background(tintColor.copy(alpha = resolvedAlpha), shape)
        .then(
            if (glass.style != GlassStylePreset.OBSIDIAN_DARK) {
                Modifier.background(frostedSheen, shape)
            } else {
                Modifier
            },
        ).border(width = 1.dp, color = borderColor, shape = shape)
}
