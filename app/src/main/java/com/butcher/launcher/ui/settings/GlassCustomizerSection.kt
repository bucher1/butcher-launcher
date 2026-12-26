package com.butcher.launcher.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.GlassStylePreset
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import android.graphics.Color as AndroidColor

private val QUICK_GLASS_SWATCHES =
    listOf(
        Color(0xFF181A1E),
        Color(0xFF2E3136),
        Color(0xFF131417),
        Color(0xFFF4F5F7),
        Color(0xFF1E293B),
        Color(0xFF1E2E28),
    )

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
                text = "Glass & Card Style",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedButton(
                onClick = {
                    val defaults = ButcherSettings()
                    onUpdateSettings { current ->
                        current.copy(
                            glassStyle = defaults.glassStyle,
                            customGlassColorArgb = defaults.customGlassColorArgb,
                            glassOpacity = defaults.glassOpacity,
                            glassBlurDp = defaults.glassBlurDp,
                            glassBorderAlpha = defaults.glassBorderAlpha,
                            cardCornerRadiusDp = defaults.cardCornerRadiusDp,
                        )
                    }
                },
            ) {
                Icon(
                    imageVector = Lucide.RotateCcw,
                    contentDescription = "Reset glass style",
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "Reset to Default",
                    modifier = Modifier.padding(start = 6.dp),
                    fontSize = 12.5.sp,
                )
            }
        }
        Text(
            text = "Switch between Butcher Smoked, Femto Frosted, Obsidian, or pick any custom tint and opacity.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassStylePreset.entries.chunked(2).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowPresets.forEach { preset ->
                        val selected = settings.glassStyle == preset
                        val borderColor =
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            }
                        val bgColor =
                            if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                            }
                        Column(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bgColor)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = borderColor,
                                        shape = RoundedCornerShape(12.dp),
                                    ).clickable {
                                        onUpdateSettings { current ->
                                            when (preset) {
                                                GlassStylePreset.BUTCHER_SMOKED -> {
                                                    current.copy(
                                                        glassStyle = preset,
                                                        glassOpacity = 0.74f,
                                                        glassBlurDp = 18f,
                                                        glassBorderAlpha = 0.0f,
                                                        cardCornerRadiusDp = 12f,
                                                    )
                                                }

                                                GlassStylePreset.FEMTO_FROSTED -> {
                                                    current.copy(
                                                        glassStyle = preset,
                                                        glassOpacity = 0.22f,
                                                        glassBlurDp = 17f,
                                                        glassBorderAlpha = 0.10f,
                                                        cardCornerRadiusDp = 8f,
                                                    )
                                                }

                                                GlassStylePreset.OBSIDIAN_DARK -> {
                                                    current.copy(
                                                        glassStyle = preset,
                                                        glassOpacity = 0.78f,
                                                        glassBorderAlpha = 0.11f,
                                                    )
                                                }

                                                GlassStylePreset.CUSTOM -> {
                                                    current.copy(glassStyle = preset)
                                                }
                                            }
                                        }
                                    }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }

        GlassLivePreviewStrip(settings = settings)

        if (settings.glassStyle == GlassStylePreset.CUSTOM) {
            CustomGlassColorWheelPanel(
                colorArgb = settings.customGlassColorArgb,
                onColorChange = { argb ->
                    onUpdateSettings { it.copy(customGlassColorArgb = argb) }
                },
            )
        }

        GlassTuningSlider(
            label = "Glass Opacity",
            valueText = "${(settings.glassOpacity * 100f).roundToInt()}%",
            value = settings.glassOpacity,
            valueRange = 0.22f..0.95f,
            onValueChange = { v -> onUpdateSettings { it.copy(glassOpacity = v) } },
        )
        GlassTuningSlider(
            label = "Glass Blur",
            valueText = "${settings.glassBlurDp.roundToInt()} dp",
            value = settings.glassBlurDp,
            valueRange = 0f..30f,
            onValueChange = { v -> onUpdateSettings { it.copy(glassBlurDp = v) } },
        )
        GlassTuningSlider(
            label = "Border Brightness",
            valueText = "${(settings.glassBorderAlpha * 100f).roundToInt()}%",
            value = settings.glassBorderAlpha,
            valueRange = 0f..0.45f,
            onValueChange = { v -> onUpdateSettings { it.copy(glassBorderAlpha = v) } },
        )
        GlassTuningSlider(
            label = "Card Corner Radius",
            valueText = "${settings.cardCornerRadiusDp.roundToInt()} dp",
            value = settings.cardCornerRadiusDp,
            valueRange = 8f..26f,
            onValueChange = { v -> onUpdateSettings { it.copy(cardCornerRadiusDp = v) } },
        )
    }
}

@Composable
private fun GlassLivePreviewStrip(settings: ButcherSettings) {
    val tint =
        when (settings.glassStyle) {
            GlassStylePreset.BUTCHER_SMOKED -> Color(0xFF181A1E)
            GlassStylePreset.FEMTO_FROSTED -> Color(0xFF2E3136)
            GlassStylePreset.OBSIDIAN_DARK -> Color(0xFF131417)
            GlassStylePreset.CUSTOM -> Color(settings.customGlassColorArgb)
        }
    val shape = RoundedCornerShape(settings.cardCornerRadiusDp.dp)
    val bAlpha = settings.glassBorderAlpha
    val borderColors =
        if (settings.glassStyle == GlassStylePreset.BUTCHER_SMOKED) {
            listOf(
                Color.White.copy(alpha = (bAlpha * 1.15f).coerceAtMost(0.55f)),
                Color.White.copy(alpha = (bAlpha * 0.85f).coerceAtMost(0.40f)),
                Color.White.copy(alpha = (bAlpha * 0.65f).coerceAtMost(0.32f)),
            )
        } else {
            listOf(
                Color.White.copy(alpha = (bAlpha * 1.55f).coerceAtMost(0.65f)),
                Color.White.copy(alpha = (bAlpha * 0.72f).coerceAtMost(0.35f)),
                Color.White.copy(alpha = (bAlpha * 0.34f).coerceAtMost(0.22f)),
            )
        }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF111214)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val roadColor = Color(0xFF454950)
            drawLine(roadColor, Offset(0f, size.height * 0.35f), Offset(size.width, size.height * 0.65f), 4.dp.toPx())
            drawLine(roadColor, Offset(size.width * 0.22f, 0f), Offset(size.width * 0.38f, size.height), 3.dp.toPx())
            drawLine(roadColor, Offset(size.width * 0.72f, 0f), Offset(size.width * 0.60f, size.height), 3.dp.toPx())
        }
        Box(
            modifier =
                Modifier
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(shape)
                    .background(tint.copy(alpha = settings.glassOpacity.coerceIn(0.22f, 0.95f)), shape)
                    .then(
                        if (bAlpha > 0.005f) {
                            Modifier.border(
                                width = 1.dp,
                                brush = Brush.linearGradient(colors = borderColors),
                                shape = shape,
                            )
                        } else {
                            Modifier
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "84 KM/H  ·  Live Glass Preview",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun CustomGlassColorWheelPanel(
    colorArgb: Int,
    onColorChange: (Int) -> Unit,
) {
    val initialHsv =
        remember(colorArgb) {
            FloatArray(3).also { AndroidColor.colorToHSV(colorArgb, it) }
        }
    var hue by remember(colorArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(colorArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(colorArgb) { mutableFloatStateOf(initialHsv[2]) }

    fun emitHsv(
        h: Float,
        s: Float,
        v: Float,
    ) {
        hue = h
        sat = s
        value = v
        val next = AndroidColor.HSVToColor(floatArrayOf(h, s, v))
        onColorChange(next)
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HsvColorWheel(
                hue = hue,
                saturation = sat,
                brightness = value,
                onPick = { h, s -> emitHsv(h, s, value) },
                modifier = Modifier.size(156.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Custom Glass Tint",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Drag on the wheel to pick any color, then adjust brightness and opacity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QUICK_GLASS_SWATCHES.forEach { swatch ->
                        val swatchArgb = swatch.toArgb()
                        val active = swatchArgb == colorArgb
                        Box(
                            modifier =
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (active) 2.dp else 1.dp,
                                        color =
                                            if (active) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                Color.White.copy(alpha = 0.28f)
                                            },
                                        shape = CircleShape,
                                    ).clickable { onColorChange(swatchArgb) },
                        )
                    }
                }
            }
        }

        GlassTuningSlider(
            label = "Tint Brightness",
            valueText = "${(value * 100f).roundToInt()}%",
            value = value,
            valueRange = 0.06f..1.0f,
            onValueChange = { v -> emitHsv(hue, sat, v) },
        )
    }
}

@Composable
private fun HsvColorWheel(
    hue: Float,
    saturation: Float,
    brightness: Float,
    onPick: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sweepColors =
        remember {
            listOf(
                Color.Red,
                Color.Yellow,
                Color.Green,
                Color.Cyan,
                Color.Blue,
                Color.Magenta,
                Color.Red,
            )
        }

    fun handleOffset(
        pos: Offset,
        width: Int,
        height: Int,
    ) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(cx, cy).coerceAtLeast(1f)
        val dx = pos.x - cx
        val dy = pos.y - cy
        val dist = hypot(dx, dy).coerceAtMost(radius)
        val angleRad = atan2(dy.toDouble(), dx.toDouble())
        val deg = ((angleRad * 180.0 / PI) + 360.0) % 360.0
        onPick(deg.toFloat(), (dist / radius).coerceIn(0f, 1f))
    }

    Canvas(
        modifier =
            modifier
                .pointerInput(Unit) {
                    detectTapGestures { pos -> handleOffset(pos, size.width, size.height) }
                }.pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        handleOffset(change.position, size.width, size.height)
                    }
                },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) / 2f
        drawCircle(
            brush = Brush.sweepGradient(colors = sweepColors, center = center),
            radius = radius,
            center = center,
        )
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(Color.White, Color.Transparent),
                    center = center,
                    radius = radius,
                ),
            radius = radius,
            center = center,
        )
        if (brightness < 0.99f) {
            drawCircle(
                color = Color.Black.copy(alpha = (1f - brightness).coerceIn(0f, 0.85f)),
                radius = radius,
                center = center,
            )
        }
        drawCircle(
            color = Color.White.copy(alpha = 0.25f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx()),
        )

        val rad = hue * PI / 180.0
        val thumbX = center.x + (saturation * radius * cos(rad)).toFloat()
        val thumbY = center.y + (saturation * radius * sin(rad)).toFloat()
        val pickedColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
        drawCircle(color = Color.White, radius = 9.dp.toPx(), center = Offset(thumbX, thumbY))
        drawCircle(color = pickedColor, radius = 6.5.dp.toPx(), center = Offset(thumbX, thumbY))
    }
}

@Composable
private fun GlassTuningSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                text = valueText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
        val sliderState =
            rememberSliderState(
                value = clampedValue,
                trackRange = valueRange,
            )
        LaunchedEffect(clampedValue) {
            if (sliderState.value != clampedValue) {
                sliderState.value = clampedValue
            }
        }
        Slider(
            state = sliderState,
            onValueChange = { next ->
                sliderState.value = next
                onValueChange(next)
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
