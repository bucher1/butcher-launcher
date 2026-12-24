package com.butcher.launcher.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.preferKeepClear
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
 * Smoked dark-gray frosted glass modifier powered by Haze 2.2 real-time blur
 * with a crisp 1dp silver hairline border and Android keep-clear registration.
 */
@Composable
internal fun Modifier.butcherGlass(
    shape: Shape,
    hazeState: HazeState,
    blurRadius: Dp = 22.dp,
    tintAlpha: Float = 0.72f,
): Modifier {
    val isDark = LocalButcherDarkTheme.current
    val baseSurface = if (isDark) GraphiteGlassDark else GraphiteGlassLight
    val hairline = if (isDark) GraphiteHairlineDark else GraphiteHairlineLight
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
        ).border(width = 1.dp, color = hairline, shape = shape)
}
