package com.butcher.launcher.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcher.launcher.core.settings.ButcherSettings
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import kotlin.math.roundToInt

private val GlassAccentPrimary = Color(0xFFF4F4F5)
private val GlassCardFill = Color(0xFF1A1C20)
private val GlassCardBorder = Color(0x1FFFFFFF)
private val GlassDivider = Color(0x14FFFFFF)
private val ObsidianGlassTint = Color(0xFF131417)

@Composable
internal fun GlassCustomizerSection(
    settings: ButcherSettings,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "GLASS & CARD STYLE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, GlassCardBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            val defaults = ButcherSettings()
                            onUpdateSettings { current ->
                                current.copy(
                                    glassStyle = defaults.glassStyle,
                                    glassOpacity = defaults.glassOpacity,
                                    glassBlurDp = defaults.glassBlurDp,
                                    cardCornerRadiusDp = defaults.cardCornerRadiusDp,
                                )
                            }
                        }.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Lucide.RotateCcw,
                    contentDescription = "Reset glass style",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "Reset Default",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                )
            }
        }

        GlassLivePreviewStrip(settings = settings)

        val groupShape = RoundedCornerShape(14.dp)
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(groupShape)
                    .background(GlassCardFill)
                    .border(1.dp, GlassCardBorder, groupShape),
        ) {
            GlassTuningSlider(
                label = "Glass Opacity",
                formatValue = { "${(it * 100f).roundToInt()}%" },
                value = settings.glassOpacity,
                valueRange = 0.22f..0.95f,
                stepDelta = 0.05f,
                onValueCommit = { v -> onUpdateSettings { it.copy(glassOpacity = v) } },
            )
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(GlassDivider))
            GlassTuningSlider(
                label = "Glass Blur",
                formatValue = { "${it.roundToInt()} dp" },
                value = settings.glassBlurDp,
                valueRange = 0f..30f,
                stepDelta = 2f,
                onValueCommit = { v -> onUpdateSettings { it.copy(glassBlurDp = v) } },
            )
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(GlassDivider))
            GlassTuningSlider(
                label = "Card Corner Radius",
                formatValue = { "${it.roundToInt()} dp" },
                value = settings.cardCornerRadiusDp,
                valueRange = 8f..26f,
                stepDelta = 2f,
                onValueCommit = { v -> onUpdateSettings { it.copy(cardCornerRadiusDp = v) } },
            )
        }
    }
}

@Composable
private fun GlassLivePreviewStrip(settings: ButcherSettings) {
    val shape = RoundedCornerShape(settings.cardCornerRadiusDp.dp)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0E0F12))
                .border(1.dp, GlassCardBorder, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val roadColor = Color(0xFF475060)
            drawLine(roadColor, Offset(0f, size.height * 0.35f), Offset(size.width, size.height * 0.65f), 4.dp.toPx())
            drawLine(roadColor, Offset(size.width * 0.22f, 0f), Offset(size.width * 0.38f, size.height), 3.dp.toPx())
            drawLine(roadColor, Offset(size.width * 0.72f, 0f), Offset(size.width * 0.60f, size.height), 3.dp.toPx())
        }
        Box(
            modifier =
                Modifier
                    .padding(horizontal = 24.dp, vertical = 9.dp)
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(shape)
                    .background(
                        ObsidianGlassTint.copy(alpha = settings.glassOpacity.coerceIn(0.22f, 0.95f)),
                        shape,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "84 KM/H  ·  Live Glass Preview",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun GlassTuningSlider(
    label: String,
    formatValue: (Float) -> String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepDelta: Float,
    onValueCommit: (Float) -> Unit,
) {
    var sliderValue by
        remember(value) {
            mutableFloatStateOf(value.coerceIn(valueRange.start, valueRange.endInclusive))
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = formatValue(sliderValue),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, GlassCardBorder, RoundedCornerShape(7.dp))
                        .clickable {
                            val next = (sliderValue - stepDelta).coerceIn(valueRange.start, valueRange.endInclusive)
                            sliderValue = next
                            onValueCommit(next)
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Lucide.Minus,
                    contentDescription = "Decrease $label",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(13.dp),
                )
            }
            val sliderState =
                androidx.compose.runtime.remember(valueRange) {
                    androidx.compose.material3.SliderState(
                        value = sliderValue,
                        trackRange = valueRange,
                    )
                }
            androidx.compose.runtime.LaunchedEffect(sliderValue) {
                sliderState.value = sliderValue
            }
            Slider(
                state = sliderState,
                onValueChange = { sliderValue = it.coerceIn(valueRange.start, valueRange.endInclusive) },
                onValueChangeFinished = { onValueCommit(sliderValue) },
                colors =
                    SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = GlassAccentPrimary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                    ),
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, GlassCardBorder, RoundedCornerShape(7.dp))
                        .clickable {
                            val next = (sliderValue + stepDelta).coerceIn(valueRange.start, valueRange.endInclusive)
                            sliderValue = next
                            onValueCommit(next)
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Lucide.Plus,
                    contentDescription = "Increase $label",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}
