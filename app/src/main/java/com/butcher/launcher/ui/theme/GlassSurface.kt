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
 * Neutral Femto-style frosted smoked-glass modifier powered by Haze real-time blur in
 * [HazePerformanceMode.Performance], with pure neutral dark/light translucency,
 * ambient elevation shadow, and a subtle low-contrast bevel rim.
 */
@Composable
internal fun Modifier.butcherGlass(
    shape: Shape,
    hazeState: HazeState,
    blurRadius: Dp = 20.dp,
    tintAlpha: Float = 0.72f,
): Modifier {
    val spec = LocalButcherThemeSpec.current
    val baseSurface = spec.glassSurface
    val sheenBrush =
        if (spec.isDark) {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.08f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.42f),
                    ),
            )
        } else {
            Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = 0.46f),
                        Color.Transparent,
                    ),
            )
        }
    val borderBrush =
        Brush.verticalGradient(
            colors =
                if (spec.isDark) {
                    listOf(
                        Color.White.copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.06f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.85f),
                        spec.glassHairline,
                    )
                },
        )
    return this
        .preferKeepClear()
        .shadow(
            elevation = 14.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (spec.isDark) 0.58f else 0.22f),
            spotColor = Color.Black.copy(alpha = if (spec.isDark) 0.68f else 0.26f),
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
