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
 * Theme-aware frosted glass modifier powered by Haze real-time blur,
 * a subtle top-edge specular sheen, crisp 1dp themed hairline border,
 * and Android keep-clear registration.
 */
@Composable
internal fun Modifier.butcherGlass(
    shape: Shape,
    hazeState: HazeState,
    blurRadius: Dp = 24.dp,
    tintAlpha: Float = 0.76f,
): Modifier {
    val spec = LocalButcherThemeSpec.current
    val baseSurface = spec.glassSurface
    val hairline = spec.glassHairline
    val sheenBrush =
        if (spec.isDark) {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.08f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.14f),
                    ),
            )
        } else {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.35f),
                        Color.Transparent,
                    ),
            )
        }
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
            performanceMode = HazePerformanceMode.Quality,
        ).background(sheenBrush)
        .border(width = 1.dp, color = hairline, shape = shape)
}
