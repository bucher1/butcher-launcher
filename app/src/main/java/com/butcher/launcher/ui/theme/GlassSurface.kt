package com.butcher.launcher.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.preferKeepClear
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
 * Theme-aware frosted glass modifier powered by Haze real-time blur in
 * [HazePerformanceMode.Performance] (fast downsampled blur that never stalls
 * RenderThread over the hardware-layer WebView), with a crisp top-lit bevel border.
 */
@Composable
internal fun Modifier.butcherGlass(
    shape: Shape,
    hazeState: HazeState,
    blurRadius: Dp = 16.dp,
    tintAlpha: Float = 0.78f,
): Modifier {
    val spec = LocalButcherThemeSpec.current
    val baseSurface = spec.glassSurface
    val hairline = spec.glassHairline
    val sheenBrush =
        if (spec.isDark) {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.09f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.12f),
                    ),
            )
        } else {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.36f),
                        Color.Transparent,
                    ),
            )
        }
    val borderBrush =
        Brush.verticalGradient(
            colors =
                listOf(
                    if (spec.isDark) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.85f),
                    hairline,
                ),
        )
    return this
        .preferKeepClear()
        .clip(shape)
        .hazeBlur(
            input = HazeInput.Sources(hazeState),
            style =
                HazeBlurStyle {
                    backgroundColor(baseSurface)
                    colorEffects(listOf(HazeColorEffect.tint(baseSurface.copy(alpha = tintAlpha))))
                    blurRadius(blurRadius)
                },
            performanceMode = HazePerformanceMode.Performance,
        ).background(sheenBrush)
        .border(width = 1.2.dp, brush = borderBrush, shape = shape)
}
