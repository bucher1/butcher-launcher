package com.butcher.launcher.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.preferKeepClear
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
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
 * Borderless translucent Obsidian smoked glass modifier with transparent Haze fallback so WebView
 * map roads visibly show through, plus live opacity, blur, and corner radius tuning.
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
            GlassStylePreset.OBSIDIAN_DARK -> {
                if (spec.isDark) Color(0xFF131417) else Color(0xFFFFFFFF)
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

    return blurredModifier.background(tintColor.copy(alpha = resolvedAlpha), shape)
}
