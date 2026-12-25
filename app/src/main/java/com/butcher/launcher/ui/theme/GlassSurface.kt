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
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Theme-aware frosted smoked-glass modifier powered by Haze real-time blur in
 * [HazePerformanceMode.Performance], with a soft top-to-bottom slate gradient,
 * ambient elevation shadow, and a subtle low-contrast bevel rim.
 */
@Composable
internal fun Modifier.butcherGlass(
    shape: Shape,
    hazeState: HazeState,
    blurRadius: Dp = 20.dp,
    tintAlpha: Float = 0.68f,
): Modifier {
    val spec = LocalButcherThemeSpec.current
    val baseSurface = spec.glassSurface
    val sheenBrush =
        if (spec.isDark) {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color(0xFF3E4B5E).copy(alpha = 0.34f),
                        baseSurface.copy(alpha = 0.16f),
                        Color(0xFF0D121A).copy(alpha = 0.42f),
                    ),
            )
        } else {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.42f),
                        Color.Transparent,
                    ),
            )
        }
    val borderBrush =
        Brush.verticalGradient(
            colors =
                if (spec.isDark) {
                    listOf(
                        Color.White.copy(alpha = 0.17f),
                        Color.White.copy(alpha = 0.06f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.80f),
                        spec.glassHairline,
                    )
                },
        )
    return this
        .preferKeepClear()
        .shadow(
            elevation = 14.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.55f),
            spotColor = Color.Black.copy(alpha = 0.65f),
        ).clip(shape)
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
        .border(width = 1.dp, brush = borderBrush, shape = shape)
}
