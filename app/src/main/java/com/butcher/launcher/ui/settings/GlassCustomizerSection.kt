@file:Suppress("DEPRECATION")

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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val QUICK_GLASS_SWATCHES =
    listOf(
        Color(0xFF181A1E),
        Color(0xFF2E3136),
        Color(0xFF131417),
        Color(0xFFF4F5F7),
        Color(0xFF1E293B),
        Color(0xFF1E2E28),
    )

private val GlassAccentPrimary = Color(0xFFF4F4F5)
private val GlassOnAccent = Color(0xFF111214)
private val GlassCardFill = Color(0xFF1A1C20)
private val GlassCardBorder = Color(0x1FFFFFFF)
private val GlassDivider = Color(0x14FFFFFF)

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
                                    customGlassColorArgb = defaults.customGlassColorArgb,
                                    glassOpacity = defaults.glassOpacity,
                                    glassBlurDp = defaults.glassBlurDp,
                                    glassBorderAlpha = defaults.glassBorderAlpha,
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

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassStylePreset.entries.chunked(2).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowPresets.forEach { preset ->
                        val selected = settings.glassStyle == preset
                        val shape = RoundedCornerShape(12.dp)
                        val borderColor = if (selected) GlassAccentPrimary.copy(alpha = 0.72f) else GlassCardBorder
                        val bgColor =
                            if (selected) {
                                GlassAccentPrimary.copy(alpha = 0.13f)
                            } else {
                                GlassCardFill
                            }
                        Row(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .clip(shape)
                                    .background(bgColor)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = borderColor,
                                        shape = shape,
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
                                                        glassBorderAlpha = 0.0f,
                                                        cardCornerRadiusDp = 8f,
                                                    )
                                                }

                                                GlassStylePreset.OBSIDIAN_DARK -> {
                                                    current.copy(
                                                        glassStyle = preset,
                                                        glassOpacity = 0.78f,
                                                        glassBlurDp = 16f,
                                                        glassBorderAlpha = 0.0f,
                                                        cardCornerRadiusDp = 12f,
                                                    )
                                                }

                                                GlassStylePreset.CUSTOM -> {
                                                    current.copy(
                                                        glassStyle = preset,
                                                        glassBorderAlpha = 0.0f,
                                                    )
                                                }
                                            }
                                        }
                                    }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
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
                            if (selected) {
                                Box(
                                    modifier =
                                        Modifier
                                            .padding(start = 8.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(GlassAccentPrimary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Lucide.Check,
                                        contentDescription = "Selected",
                                        tint = GlassOnAccent,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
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
                label = "Border Brightness",
                formatValue = { "${(it * 100f).roundToInt()}%" },
                value = settings.glassBorderAlpha,
                valueRange = 0f..0.45f,
                stepDelta = 0.05f,
                onValueCommit = { v -> onUpdateSettings { it.copy(glassBorderAlpha = v) } },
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
                fontSize = 13.5.sp,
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
        remember {
            FloatArray(3).also { android.graphics.Color.colorToHSV(colorArgb, it) }
        }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var lastEmittedArgb by remember { mutableIntStateOf(colorArgb) }

    LaunchedEffect(colorArgb) {
        if (colorArgb != lastEmittedArgb) {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(colorArgb, hsv)
            hue = hsv[0]
            sat = hsv[1]
            value = hsv[2]
            lastEmittedArgb = colorArgb
        }
    }

    fun emitHsv(
        h: Float,
        s: Float,
        v: Float,
    ) {
        hue = h
        sat = s
        value = v
        val next = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
        lastEmittedArgb = next
        onColorChange(next)
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(GlassCardFill)
                .border(1.dp, GlassCardBorder, RoundedCornerShape(14.dp))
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
                modifier = Modifier.size(144.dp),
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
                    text = "Drag on the wheel to pick any tint, then tune brightness and opacity.",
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
                                                GlassAccentPrimary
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
            formatValue = { "${(it * 100f).roundToInt()}%" },
            value = value,
            valueRange = 0.06f..1.0f,
            stepDelta = 0.05f,
            onValueCommit = { v -> emitHsv(hue, sat, v) },
            compactPadding = true,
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

    val latestOnPick by rememberUpdatedState(onPick)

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
        latestOnPick(deg.toFloat(), (dist / radius).coerceIn(0f, 1f))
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
        val pickedColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness)))
        drawCircle(color = Color.White, radius = 9.dp.toPx(), center = Offset(thumbX, thumbY))
        drawCircle(color = pickedColor, radius = 6.5.dp.toPx(), center = Offset(thumbX, thumbY))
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
    compactPadding: Boolean = false,
) {
    var sliderValue by
        remember(value) {
            mutableFloatStateOf(value.coerceIn(valueRange.start, valueRange.endInclusive))
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compactPadding) 2.dp else 14.dp,
                    vertical = if (compactPadding) 4.dp else 10.dp,
                ),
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
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it.coerceIn(valueRange.start, valueRange.endInclusive) },
                onValueChangeFinished = { onValueCommit(sliderValue) },
                valueRange = valueRange,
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
