package com.butcher.launcher.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.preferKeepClear
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Femto-style frosted glass card modifier powered by Haze real-time blur in
 * [HazePerformanceMode.Performance]: clean uniform translucent surface tint
 * (no washed-out gradient band), subtle 1dp hairline border, and soft elevation.
 */
@Composable
internal fun Modifier.butcherGlass(
    shape: Shape,
    hazeState: HazeState,
    blurRadius: Dp = 20.dp,
    tintAlpha: Float = -1f,
): Modifier {
    val spec = LocalButcherThemeSpec.current
    val baseSurface = spec.glassSurface
    val resolvedAlpha =
        if (tintAlpha >= 0f) {
            tintAlpha
        } else if (spec.isDark) {
            0.78f
        } else {
            0.84f
        }
    val borderColor =
        if (spec.isDark) {
            Color.White.copy(alpha = 0.11f)
        } else {
            Color.Black.copy(alpha = 0.08f)
        }
    val shadowAlpha = if (spec.isDark) 0.38f else 0.14f
    return this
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
                    backgroundColor(baseSurface)
                    colorEffects(listOf(HazeColorEffect.tint(baseSurface.copy(alpha = resolvedAlpha))))
                    blurRadius(blurRadius)
                },
            performanceMode = HazePerformanceMode.Performance,
        ).border(width = 1.dp, color = borderColor, shape = shape)
}
