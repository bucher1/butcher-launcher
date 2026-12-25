package com.butcher.launcher.ui.dashboard

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import com.butcher.launcher.R
import com.butcher.launcher.core.apps.AppEntry
import com.butcher.launcher.core.apps.DockItem
import com.butcher.launcher.core.apps.DockShortcutKind
import com.butcher.launcher.core.common.celsiusToDisplayTemp
import com.butcher.launcher.core.music.MusicState
import com.butcher.launcher.core.music.formatSongTime
import com.butcher.launcher.core.settings.ClockFormatPreference
import com.butcher.launcher.ui.theme.LocalButcherThemeSpec
import com.butcher.launcher.ui.theme.butcherGlass
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import dev.chrisbanes.haze.HazeState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class ClockDisplayParts(
    val timeDigits: String,
    val amPm: String,
    val dateText: String,
)

@Composable
internal fun rememberClockDisplayParts(
    nowEpochMs: Long,
    clockFormat: ClockFormatPreference,
    locale: Locale = Locale.getDefault(),
): ClockDisplayParts {
    val context = LocalContext.current
    val use24h =
        when (clockFormat) {
            ClockFormatPreference.H24 -> true
            ClockFormatPreference.H12 -> false
            ClockFormatPreference.AUTO -> DateFormat.is24HourFormat(context)
        }
    val timeFmt = remember(use24h, locale) { SimpleDateFormat(if (use24h) "HH:mm" else "h:mm", locale) }
    val periodFmt = remember(use24h, locale) { SimpleDateFormat("a", locale) }
    val dateFmt = remember(locale) { SimpleDateFormat("EEE, d MMM", locale) }
    val dateObj = Date(nowEpochMs)
    return ClockDisplayParts(
        timeDigits = timeFmt.format(dateObj),
        amPm = if (use24h) "" else periodFmt.format(dateObj).uppercase(locale),
        dateText = dateFmt.format(dateObj).uppercase(locale),
    )
}

/**
 * Unified reorderable dock where EVERY icon — including App Drawer and Settings —
 * can be long-pressed and dragged smoothly into any position, horizontally or vertically.
 *
 * NOTE: Keep `.clickable` always enabled and guard inside the click lambda so toggling
 * `draggingId` on long-press start never tears down the active pointer stream.
 */
@Composable
internal fun UnifiedDraggableDock(
    dockItems: List<DockItem>,
    monochromeIcons: Boolean,
    hazeState: HazeState,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchShortcut: (DockShortcutKind) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    fillHeight: Boolean = false,
    fillWidth: Boolean = false,
    slotSize: Dp = 46.dp,
    iconSize: Dp = 24.dp,
    spacing: Dp = 8.dp,
    containerShape: Shape = RoundedCornerShape(20.dp),
    withGlassContainer: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val slotStridePx = with(density) { (slotSize + spacing).toPx() }

    var localItems by remember { mutableStateOf(dockItems) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    val latestDockItems by rememberUpdatedState(dockItems)
    val latestOnReorder by rememberUpdatedState(onReorderDock)

    LaunchedEffect(dockItems, draggingId) {
        if (draggingId == null) {
            localItems = dockItems
        }
    }

    val containerModifier =
        if (withGlassContainer) {
            modifier
                .butcherGlass(shape = containerShape, hazeState = hazeState)
                .padding(
                    horizontal = if (vertical) 6.dp else 12.dp,
                    vertical = if (vertical) 10.dp else 5.dp,
                )
        } else {
            modifier
        }

    val renderSlot: @Composable (DockItem) -> Unit = { item ->
        key(item.id) {
            val isDragging = draggingId == item.id
            Box(
                modifier =
                    Modifier
                        .size(slotSize)
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            if (vertical) {
                                translationY = if (isDragging) dragOffset else 0f
                            } else {
                                translationX = if (isDragging) dragOffset else 0f
                            }
                            val scale = if (isDragging) 1.16f else 1f
                            scaleX = scale
                            scaleY = scale
                        }.clip(CircleShape)
                        .then(
                            if (isDragging) {
                                Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
                            } else {
                                Modifier
                            },
                        ).pointerInput(item.id, slotStridePx, vertical) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingId = item.id
                                    dragOffset = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = {
                                    val finalIds = localItems.map { it.id }
                                    draggingId = null
                                    dragOffset = 0f
                                    latestOnReorder(finalIds)
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragOffset = 0f
                                    localItems = latestDockItems
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffset += if (vertical) dragAmount.y else dragAmount.x
                                    val currentIndex = localItems.indexOfFirst { it.id == item.id }
                                    if (currentIndex >= 0) {
                                        if (dragOffset > slotStridePx * 0.55f &&
                                            currentIndex < localItems.lastIndex
                                        ) {
                                            val updated = localItems.toMutableList()
                                            val moved = updated.removeAt(currentIndex)
                                            updated.add(currentIndex + 1, moved)
                                            localItems = updated
                                            dragOffset -= slotStridePx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else if (dragOffset < -slotStridePx * 0.55f && currentIndex > 0) {
                                            val updated = localItems.toMutableList()
                                            val moved = updated.removeAt(currentIndex)
                                            updated.add(currentIndex - 1, moved)
                                            localItems = updated
                                            dragOffset += slotStridePx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                },
                            )
                        }.clickable {
                            if (draggingId == null) {
                                when (item) {
                                    DockItem.Drawer -> onOpenDrawer()
                                    DockItem.Settings -> onOpenSettings()
                                    is DockItem.App -> onLaunchApp(item.app)
                                    is DockItem.Shortcut -> onLaunchShortcut(item.kind)
                                }
                            }
                        },
                contentAlignment = Alignment.Center,
            ) {
                UnifiedDockItemIcon(
                    item = item,
                    monochromeIcons = monochromeIcons,
                    iconSize = iconSize,
                )
            }
        }
    }

    if (vertical) {
        Column(
            modifier = if (fillHeight) containerModifier.fillMaxHeight() else containerModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (fillHeight) Arrangement.SpaceEvenly else Arrangement.spacedBy(spacing),
        ) {
            localItems.forEach { renderSlot(it) }
        }
    } else {
        Row(
            modifier = if (fillWidth) containerModifier.fillMaxWidth() else containerModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (fillWidth) Arrangement.SpaceEvenly else Arrangement.spacedBy(spacing),
        ) {
            localItems.forEach { renderSlot(it) }
        }
    }
}

@Composable
private fun UnifiedDockItemIcon(
    item: DockItem,
    monochromeIcons: Boolean,
    iconSize: Dp = 24.dp,
) {
    val iconTint = MaterialTheme.colorScheme.onSurface
    when (item) {
        DockItem.Drawer -> {
            Icon(
                imageVector = Lucide.LayoutGrid,
                contentDescription = stringResource(R.string.drawer_title),
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }

        DockItem.Settings -> {
            Icon(
                imageVector = Lucide.Settings,
                contentDescription = stringResource(R.string.settings_title),
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }

        is DockItem.Shortcut -> {
            Icon(
                imageVector = outlineIconForShortcut(item.kind),
                contentDescription = item.kind.label,
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }

        is DockItem.App -> {
            val bitmap =
                remember(item.app.packageName, item.app.icon) {
                    item.app.icon
                        ?.toBitmap(96, 96)
                        ?.asImageBitmap()
                }
            if (monochromeIcons) {
                Icon(
                    imageVector = outlineIconForApp(item.app),
                    contentDescription = item.app.label,
                    tint = iconTint,
                    modifier = Modifier.size(iconSize),
                )
            } else if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = item.app.label,
                    modifier = Modifier.size(iconSize + 8.dp).clip(RoundedCornerShape(9.dp)),
                )
            } else {
                Text(
                    text = item.app.label
                        .take(1)
                        .uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = iconTint,
                )
            }
        }
    }
}

/**
 * Circular translucent digital speedometer dial (Sport Gauge layout) built from scratch
 * with brushed metallic outer bezel, 42 radial ticks, sweeping accent arc, glowing needle
 * indicator, bold digital speed readout, and tucked 4-o'clock speed-limit sign.
 */
@Composable
internal fun SportGaugeSpeedometer(
    speed: Int,
    useMph: Boolean,
    speedLimit: Int?,
    overspeedBufferUnits: Int,
    hazeState: HazeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalButcherThemeSpec.current
    val overLimit = speedLimit != null && speed > (speedLimit + overspeedBufferUnits)
    val maxScale = if (useMph) 115f else 180f
    val progress = (speed / maxScale).coerceIn(0f, 1f)
    val arcColor = if (overLimit) Color(0xFFEF4444) else spec.accent
    val tickBaseColor =
        if (spec.isDark) {
            Color.White.copy(alpha = 0.28f)
        } else {
            Color(0xFF0F172A).copy(alpha = 0.26f)
        }
    val bezelOuter =
        if (spec.isDark) {
            Color.White.copy(alpha = 0.36f)
        } else {
            Color(0xFF0F172A).copy(alpha = 0.25f)
        }
    val textColor = if (overLimit) Color(0xFFFCA5A5) else MaterialTheme.colorScheme.onSurface
    val unitColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier.size(160.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(154.dp)
                    .butcherGlass(
                        shape = CircleShape,
                        hazeState = hazeState,
                        blurRadius = 26.dp,
                        tintAlpha = 0.78f,
                    ).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = size.minDimension / 2f - 2.dp.toPx()

                // Subtle radial vignette depth inside the dial
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors =
                                if (spec.isDark) {
                                    listOf(
                                        Color.White.copy(alpha = 0.06f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.35f),
                                    )
                                } else {
                                    listOf(
                                        Color.White.copy(alpha = 0.30f),
                                        Color.Transparent,
                                    )
                                },
                            center = center,
                            radius = outerRadius,
                        ),
                    radius = outerRadius,
                    center = center,
                )

                // Brushed outer metallic ring
                drawCircle(
                    color = bezelOuter,
                    radius = outerRadius,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx()),
                )

                // 42 fine radial tick marks around 240-degree sweep (150 deg to 390 deg)
                val startAngle = 150f
                val sweepTotal = 240f
                val tickCount = 42
                val tickOuter = outerRadius - 6.dp.toPx()
                for (i in 0..tickCount) {
                    val frac = i / tickCount.toFloat()
                    val deg = startAngle + sweepTotal * frac
                    val rad = deg * (PI / 180.0)
                    val isMajor = i % 6 == 0
                    val tickLen = if (isMajor) 10.dp.toPx() else 5.dp.toPx()
                    val active = frac <= progress && speed > 0
                    val startPt =
                        Offset(
                            x = center.x + ((tickOuter - tickLen) * cos(rad)).toFloat(),
                            y = center.y + ((tickOuter - tickLen) * sin(rad)).toFloat(),
                        )
                    val endPt =
                        Offset(
                            x = center.x + (tickOuter * cos(rad)).toFloat(),
                            y = center.y + (tickOuter * sin(rad)).toFloat(),
                        )
                    drawLine(
                        color = if (active) arcColor.copy(alpha = 0.92f) else tickBaseColor,
                        start = startPt,
                        end = endPt,
                        strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Active sweeping progress arc + glowing needle tip
                val arcInset = 10.dp.toPx()
                val arcSize = Size(size.width - arcInset * 2f, size.height - arcInset * 2f)
                val arcTopLeft = Offset(arcInset, arcInset)
                if (progress > 0.005f) {
                    drawArc(
                        color = arcColor.copy(alpha = 0.25f),
                        startAngle = startAngle,
                        sweepAngle = sweepTotal * progress,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = arcColor,
                        startAngle = startAngle,
                        sweepAngle = sweepTotal * progress,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                    )
                    // Glowing needle tick at current speed angle
                    val tipDeg = startAngle + sweepTotal * progress
                    val tipRad = tipDeg * (PI / 180.0)
                    val tipInner = outerRadius - 22.dp.toPx()
                    val tipOuter = outerRadius - 4.dp.toPx()
                    drawLine(
                        color = Color.White,
                        start =
                            Offset(
                                x = center.x + (tipInner * cos(tipRad)).toFloat(),
                                y = center.y + (tipInner * sin(tipRad)).toFloat(),
                            ),
                        end =
                            Offset(
                                x = center.x + (tipOuter * cos(tipRad)).toFloat(),
                                y = center.y + (tipOuter * sin(tipRad)).toFloat(),
                            ),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = speed.toString(),
                    style =
                        TextStyle(
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    color = textColor,
                )
                Text(
                    text = if (useMph) "MPH" else "KM/H",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp,
                        ),
                    color = unitColor,
                )
            }
        }

        if (speedLimit != null) {
            SpeedLimitBadge(
                speedLimit = speedLimit,
                size = 38.dp,
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 14.dp),
            )
        }
    }
}

@Composable
internal fun SpeedLimitBadge(
    speedLimit: Int,
    modifier: Modifier = Modifier,
    exceeded: Boolean = false,
    size: Dp = 36.dp,
    minimalist: Boolean = false,
) {
    if (minimalist) {
        val textColor = MaterialTheme.colorScheme.onSurface
        Box(
            modifier =
                modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.42f))
                    .border(1.6.dp, textColor.copy(alpha = 0.72f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = speedLimit.toString(),
                style =
                    TextStyle(
                        fontSize = (size.value * 0.36f).sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                color = textColor,
            )
        }
        return
    }

    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(if (exceeded) Color(0xFFFEE2E2) else Color.White)
                .border(3.2.dp, Color(0xFFDC2626), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = speedLimit.toString(),
            style =
                TextStyle(
                    fontSize = (size.value * 0.38f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                ),
            color = Color(0xFF111827),
        )
    }
}

/**
 * Layout 2: Integrated Console (rebuilt from scratch against concept render) —
 * Zero top bar (~85% open map). Single sleek full-width frosted bottom console bar with
 * hairline-divided zones: Time/Date/Weather | Album Art + Track + Progress + Controls |
 * Bold Speed + Limit | Borderless Draggable Dock.
 */
@Composable
internal fun IntegratedConsoleHud(
    state: DashboardUiState,
    hazeState: HazeState,
    musicVisible: Boolean,
    showMapControls: Boolean,
    isFollowing: Boolean,
    onWeatherClick: () -> Unit,
    onTripClick: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRecenter: () -> Unit,
    onToggleNorthUp: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onMusicPlayPause: () -> Unit,
    onMusicNext: () -> Unit,
    onMusicPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchShortcut: (DockShortcutKind) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val tempLabel =
        state.weather?.let {
            "${celsiusToDisplayTemp(it.temperatureC, state.settings.resolveUseFahrenheit())}°"
        }
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

    Box(modifier = Modifier.fillMaxSize()) {
        if (!state.hasLocationPermission) {
            Box(modifier = Modifier.align(Alignment.TopStart)) {
                GraphiteLocationPromptPill(
                    hazeState = hazeState,
                    onRequestLocationPermission = onRequestLocationPermission,
                )
            }
        }

        AnimatedVisibility(
            visible = showMapControls || !isFollowing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            ScaledWidget(scale = state.settings.mapControlsScale) {
                GraphiteMapControls(
                    isFollowing = isFollowing,
                    northUp = state.settings.northUp,
                    hazeState = hazeState,
                    onRecenter = onRecenter,
                    onToggleNorthUp = onToggleNorthUp,
                    onZoomIn = onZoomIn,
                    onZoomOut = onZoomOut,
                )
            }
        }

        // Single sleek full-width frosted bottom console bar
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(66.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(18.dp),
                        hazeState = hazeState,
                        blurRadius = 26.dp,
                        tintAlpha = 0.80f,
                    ).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Zone 1: Time | Date | Weather
            Row(
                modifier = Modifier.clickable(onClick = onWeatherClick),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (clock.amPm.isNotEmpty()) "${clock.timeDigits} ${clock.amPm}" else clock.timeDigits,
                    style =
                        TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = clock.dateText,
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 0.6.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (tempLabel != null) {
                    Box(
                        modifier =
                            Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(dividerColor),
                    )
                    Text(
                        text = tempLabel,
                        style =
                            TextStyle(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Zone 2: Inline Music Strip
            if (musicVisible) {
                Box(modifier = Modifier.width(1.dp).height(34.dp).background(dividerColor))
                CompactInlineMusicStrip(
                    music = state.music,
                    onPlayPause = onMusicPlayPause,
                    onNext = onMusicNext,
                    onPrev = onMusicPrev,
                    onOpenMediaAccess = onOpenMediaAccess,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Zone 3: Bold Digital Speed + Red-Ring Speed Limit
            Box(modifier = Modifier.width(1.dp).height(34.dp).background(dividerColor))
            Row(
                modifier = Modifier.clickable(onClick = onTripClick),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = state.displaySpeed.toString(),
                        style =
                            TextStyle(
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (state.useMph) "MPH" else "KM/H",
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                val limit = state.speedLimitDisplay
                if (limit != null) {
                    SpeedLimitBadge(speedLimit = limit, size = 36.dp)
                }
            }

            // Zone 4: Integrated Borderless Draggable Dock
            Box(modifier = Modifier.width(1.dp).height(34.dp).background(dividerColor))
            UnifiedDraggableDock(
                dockItems = state.dockItems,
                monochromeIcons = state.settings.monochromeDockIcons,
                hazeState = hazeState,
                onLaunchApp = onLaunchApp,
                onLaunchShortcut = onLaunchShortcut,
                onReorderDock = onReorderDock,
                onOpenDrawer = onOpenDrawer,
                onOpenSettings = onOpenSettings,
                slotSize = 42.dp,
                iconSize = 22.dp,
                spacing = 6.dp,
                withGlassContainer = false,
            )
        }
    }
}

/**
 * Layout 4: Split-Deck Sidebar (rebuilt from scratch against concept render) —
 * Continuous full-height left frosted column (~276dp wide) divided by crisp hairlines into
 * 4 balanced zones (Centered Clock/Weather | Large Speed + Limit | Full Music Block | Bottom Dock),
 * leaving ~73% of the 21:9 display as pure open map.
 */
@Composable
internal fun SplitDeckSidebarHud(
    state: DashboardUiState,
    hazeState: HazeState,
    musicVisible: Boolean,
    showMapControls: Boolean,
    isFollowing: Boolean,
    onWeatherClick: () -> Unit,
    onTripClick: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRecenter: () -> Unit,
    onToggleNorthUp: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onMusicPlayPause: () -> Unit,
    onMusicNext: () -> Unit,
    onMusicPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchShortcut: (DockShortcutKind) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val tempLabel =
        state.weather?.let {
            "${celsiusToDisplayTemp(it.temperatureC, state.settings.resolveUseFahrenheit())}°"
        }
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(276.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(22.dp),
                        hazeState = hazeState,
                        blurRadius = 26.dp,
                        tintAlpha = 0.80f,
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Section 1: Centered Large Light Clock + Date & Weather
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onWeatherClick)
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = if (clock.amPm.isNotEmpty()) "${clock.timeDigits} ${clock.amPm}" else clock.timeDigits,
                    style =
                        TextStyle(
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Light,
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                val metaText = if (tempLabel != null) "${clock.dateText}  ·  $tempLabel" else clock.dateText
                Text(
                    text = metaText,
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 0.8.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(dividerColor))

            // Section 2: Centered Large Speedometer + Upper-Right Speed Limit Sign
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clickable(onClick = onTripClick)
                        .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = state.displaySpeed.toString(),
                        style =
                            TextStyle(
                                fontSize = 54.sp,
                                fontWeight = FontWeight.Light,
                                fontFeatureSettings = "tnum",
                            ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (state.useMph) "MPH" else "KM/H",
                        style =
                            MaterialTheme.typography.labelMedium.copy(
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val limit = state.speedLimitDisplay
                if (limit != null) {
                    SpeedLimitBadge(
                        speedLimit = limit,
                        size = 38.dp,
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 18.dp),
                    )
                }
            }

            // Section 3: Bespoke Sidebar Music Block
            if (musicVisible) {
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(dividerColor))
                SidebarMusicBlock(
                    music = state.music,
                    onPlayPause = onMusicPlayPause,
                    onNext = onMusicNext,
                    onPrev = onMusicPrev,
                    onOpenMediaAccess = onOpenMediaAccess,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                )
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(dividerColor))

            // Section 4: Evenly Spaced Integrated Bottom Dock
            UnifiedDraggableDock(
                dockItems = state.dockItems,
                monochromeIcons = state.settings.monochromeDockIcons,
                hazeState = hazeState,
                onLaunchApp = onLaunchApp,
                onLaunchShortcut = onLaunchShortcut,
                onReorderDock = onReorderDock,
                onOpenDrawer = onOpenDrawer,
                onOpenSettings = onOpenSettings,
                fillWidth = true,
                slotSize = 42.dp,
                iconSize = 22.dp,
                spacing = 4.dp,
                withGlassContainer = false,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            )
        }

        if (!state.hasLocationPermission) {
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                GraphiteLocationPromptPill(
                    hazeState = hazeState,
                    onRequestLocationPermission = onRequestLocationPermission,
                )
            }
        }

        AnimatedVisibility(
            visible = showMapControls || !isFollowing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            ScaledWidget(scale = state.settings.mapControlsScale) {
                GraphiteMapControls(
                    isFollowing = isFollowing,
                    northUp = state.settings.northUp,
                    hazeState = hazeState,
                    onRecenter = onRecenter,
                    onToggleNorthUp = onToggleNorthUp,
                    onZoomIn = onZoomIn,
                    onZoomOut = onZoomOut,
                )
            }
        }
    }
}

/**
 * Layout 5: Horizon Minimal (rebuilt from scratch against concept render) —
 * Zero boxy gradient strips! 100% untouched full-bleed map with borderless floating Light
 * typography (protected by subtle text shadows for crisp contrast on dark and light maps),
 * minimalist speed-limit ring stacked above speed, borderless bottom-left media controls
 * with glowing thumb scrubber, and one ultra-slim translucent bottom dock strip.
 */
@Composable
internal fun HorizonMinimalHud(
    state: DashboardUiState,
    hazeState: HazeState,
    musicVisible: Boolean,
    showMapControls: Boolean,
    isFollowing: Boolean,
    onWeatherClick: () -> Unit,
    onTripClick: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRecenter: () -> Unit,
    onToggleNorthUp: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onMusicPlayPause: () -> Unit,
    onMusicNext: () -> Unit,
    onMusicPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchShortcut: (DockShortcutKind) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val spec = LocalButcherThemeSpec.current
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val tempLabel =
        state.weather?.let {
            "${celsiusToDisplayTemp(it.temperatureC, state.settings.resolveUseFahrenheit())}°"
        }
    val textShadow =
        remember(spec.isDark) {
            Shadow(
                color =
                    if (spec.isDark) {
                        Color.Black.copy(alpha = 0.85f)
                    } else {
                        Color.White.copy(alpha = 0.90f)
                    },
                offset = Offset(0f, 1.5f),
                blurRadius = 10f,
            )
        }

    Box(modifier = Modifier.fillMaxSize()) {
        // Top-left borderless Light clock + date/weather
        Column(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .clickable(onClick = onWeatherClick)
                    .padding(start = 6.dp, top = 4.dp),
        ) {
            Text(
                text = if (clock.amPm.isNotEmpty()) "${clock.timeDigits} ${clock.amPm}" else clock.timeDigits,
                style =
                    TextStyle(
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Light,
                        fontFeatureSettings = "tnum",
                        shadow = textShadow,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            val metaText = if (tempLabel != null) "${clock.dateText}  ·  $tempLabel" else clock.dateText
            Text(
                text = metaText,
                style =
                    MaterialTheme.typography.labelLarge.copy(
                        letterSpacing = 1.0.sp,
                        fontWeight = FontWeight.Medium,
                        shadow = textShadow,
                    ),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
            )
        }

        if (!state.hasLocationPermission) {
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                GraphiteLocationPromptPill(
                    hazeState = hazeState,
                    onRequestLocationPermission = onRequestLocationPermission,
                )
            }
        }

        AnimatedVisibility(
            visible = showMapControls || !isFollowing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            ScaledWidget(scale = state.settings.mapControlsScale) {
                GraphiteMapControls(
                    isFollowing = isFollowing,
                    northUp = state.settings.northUp,
                    hazeState = hazeState,
                    onRecenter = onRecenter,
                    onToggleNorthUp = onToggleNorthUp,
                    onZoomIn = onZoomIn,
                    onZoomOut = onZoomOut,
                )
            }
        }

        // Bottom-left borderless floating music typography + scrubber
        AnimatedVisibility(
            visible = musicVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomStart),
        ) {
            HorizonBorderlessMusicBlock(
                music = state.music,
                textShadow = textShadow,
                onPlayPause = onMusicPlayPause,
                onNext = onMusicNext,
                onPrev = onMusicPrev,
                onOpenMediaAccess = onOpenMediaAccess,
                modifier = Modifier.width(240.dp).padding(start = 6.dp, bottom = 6.dp),
            )
        }

        // Bottom-center: minimalist speed-limit ring ABOVE Light speed ABOVE slim dock strip
        Column(
            modifier = Modifier.align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.clickable(onClick = onTripClick),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val limit = state.speedLimitDisplay
                if (limit != null) {
                    SpeedLimitBadge(
                        speedLimit = limit,
                        size = 36.dp,
                        minimalist = true,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                    text = state.displaySpeed.toString(),
                    style =
                        TextStyle(
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Light,
                            fontFeatureSettings = "tnum",
                            shadow = textShadow,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (state.useMph) "MPH" else "KM/H",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = textShadow,
                        ),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                )
            }
            UnifiedDraggableDock(
                dockItems = state.dockItems,
                monochromeIcons = state.settings.monochromeDockIcons,
                hazeState = hazeState,
                onLaunchApp = onLaunchApp,
                onLaunchShortcut = onLaunchShortcut,
                onReorderDock = onReorderDock,
                onOpenDrawer = onOpenDrawer,
                onOpenSettings = onOpenSettings,
                slotSize = 44.dp,
                iconSize = 22.dp,
                spacing = 12.dp,
                containerShape = RoundedCornerShape(16.dp),
            )
        }
    }
}

/**
 * Layout 6: Vertical Driver Rail (rebuilt from scratch against concept render) —
 * Far-left full-height frosted driver rail (74dp wide) with compact time/temp at top and
 * evenly spaced vertical draggable dock icons filling the ENTIRE rail height (zero empty gap),
 * paired with a bespoke frosted bottom-left speed card and bespoke frosted bottom-right music card.
 */
@Composable
internal fun VerticalDriverRailHud(
    state: DashboardUiState,
    hazeState: HazeState,
    musicVisible: Boolean,
    showMapControls: Boolean,
    isFollowing: Boolean,
    onWeatherClick: () -> Unit,
    onTripClick: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRecenter: () -> Unit,
    onToggleNorthUp: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onMusicPlayPause: () -> Unit,
    onMusicNext: () -> Unit,
    onMusicPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchShortcut: (DockShortcutKind) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val tempLabel =
        state.weather?.let {
            "${celsiusToDisplayTemp(it.temperatureC, state.settings.resolveUseFahrenheit())}°"
        }
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

    Box(modifier = Modifier.fillMaxSize()) {
        // Far-left full-height vertical driver rail
        Column(
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(74.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(22.dp),
                        hazeState = hazeState,
                        blurRadius = 26.dp,
                        tintAlpha = 0.80f,
                    ).padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.clickable(onClick = onWeatherClick),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = clock.timeDigits,
                    style =
                        TextStyle(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (tempLabel != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tempLabel,
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Box(modifier = Modifier.width(34.dp).height(1.dp).background(dividerColor))

            // Evenly spaced vertical draggable dock filling the entire remaining rail height
            UnifiedDraggableDock(
                dockItems = state.dockItems,
                monochromeIcons = state.settings.monochromeDockIcons,
                hazeState = hazeState,
                onLaunchApp = onLaunchApp,
                onLaunchShortcut = onLaunchShortcut,
                onReorderDock = onReorderDock,
                onOpenDrawer = onOpenDrawer,
                onOpenSettings = onOpenSettings,
                vertical = true,
                fillHeight = true,
                slotSize = 50.dp,
                iconSize = 26.dp,
                spacing = 8.dp,
                withGlassContainer = false,
                modifier = Modifier.weight(1f),
            )
        }

        // Bottom-left bespoke frosted speed card right beside the vertical rail
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 90.dp)
                    .height(74.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(20.dp),
                        hazeState = hazeState,
                        blurRadius = 26.dp,
                        tintAlpha = 0.80f,
                    ).clickable(onClick = onTripClick)
                    .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = state.displaySpeed.toString(),
                    style =
                        TextStyle(
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (state.useMph) "MPH" else "KM/H",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.9.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 7.dp),
                )
            }
            val limit = state.speedLimitDisplay
            if (limit != null) {
                SpeedLimitBadge(speedLimit = limit, size = 40.dp, minimalist = true)
            }
        }

        // Bottom-right bespoke frosted music card
        AnimatedVisibility(
            visible = musicVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            VerticalRailMusicCard(
                music = state.music,
                hazeState = hazeState,
                onPlayPause = onMusicPlayPause,
                onNext = onMusicNext,
                onPrev = onMusicPrev,
                onOpenMediaAccess = onOpenMediaAccess,
            )
        }

        if (!state.hasLocationPermission) {
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                GraphiteLocationPromptPill(
                    hazeState = hazeState,
                    onRequestLocationPermission = onRequestLocationPermission,
                )
            }
        }

        AnimatedVisibility(
            visible = showMapControls || !isFollowing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            ScaledWidget(scale = state.settings.mapControlsScale) {
                GraphiteMapControls(
                    isFollowing = isFollowing,
                    northUp = state.settings.northUp,
                    hazeState = hazeState,
                    onRecenter = onRecenter,
                    onToggleNorthUp = onToggleNorthUp,
                    onZoomIn = onZoomIn,
                    onZoomOut = onZoomOut,
                )
            }
        }
    }
}

@Composable
private fun CompactInlineMusicStrip(
    music: MusicState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalButcherThemeSpec.current
    if (!music.hasListenerPermission) {
        Row(
            modifier = modifier.clickable(onClick = onOpenMediaAccess),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Lucide.Music,
                contentDescription = null,
                tint = spec.accent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.music_grant_access),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }

    val progress =
        if (music.durationMs > 0L) {
            (music.positionMs.toFloat() / music.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AlbumArtBox(music = music, size = 40.dp, cornerRadius = 9.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = music.title.ifBlank { stringResource(R.string.music_idle) },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (music.artist.isNotBlank()) {
                Text(
                    text = music.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (music.durationMs > 0L) {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress)
                                .background(spec.accent),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
                Icon(
                    Lucide.SkipBack,
                    contentDescription = "Previous",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(onClick = onPlayPause, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (music.isPlaying) Lucide.Pause else Lucide.Play,
                    contentDescription = "Play or pause",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                Icon(
                    Lucide.SkipForward,
                    contentDescription = "Next",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SidebarMusicBlock(
    music: MusicState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalButcherThemeSpec.current
    if (!music.hasListenerPermission) {
        Row(
            modifier = modifier.clickable(onClick = onOpenMediaAccess),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Lucide.Music, contentDescription = null, tint = spec.accent, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.music_grant_access),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val progress =
        if (music.durationMs > 0L) {
            (music.positionMs.toFloat() / music.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AlbumArtBox(music = music, size = 44.dp, cornerRadius = 10.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = music.title.ifBlank { stringResource(R.string.music_idle) },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = music.artist.ifBlank { "" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .background(spec.accent),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrev, modifier = Modifier.size(38.dp)) {
                Icon(
                    Lucide.SkipBack,
                    contentDescription = "Previous",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onPlayPause, modifier = Modifier.size(42.dp)) {
                Icon(
                    if (music.isPlaying) Lucide.Pause else Lucide.Play,
                    contentDescription = "Play or pause",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                Icon(
                    Lucide.SkipForward,
                    contentDescription = "Next",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun HorizonBorderlessMusicBlock(
    music: MusicState,
    textShadow: Shadow,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalButcherThemeSpec.current
    if (!music.hasListenerPermission) {
        Row(
            modifier = modifier.clickable(onClick = onOpenMediaAccess),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Lucide.Music, contentDescription = null, tint = spec.accent, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.music_grant_access),
                style = MaterialTheme.typography.bodyMedium.copy(shadow = textShadow),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        return
    }

    val progress =
        if (music.durationMs > 0L) {
            (music.positionMs.toFloat() / music.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = music.title.ifBlank { stringResource(R.string.music_idle) },
            style =
                TextStyle(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = textShadow,
                ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (music.artist.isNotBlank()) {
            Text(
                text = music.artist,
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        shadow = textShadow,
                    ),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Lucide.SkipBack,
                contentDescription = "Previous",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp).clickable(onClick = onPrev),
            )
            Icon(
                imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                contentDescription = "Play or pause",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp).clickable(onClick = onPlayPause),
            )
            Icon(
                imageVector = Lucide.SkipForward,
                contentDescription = "Next",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp).clickable(onClick = onNext),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier.fillMaxWidth().height(8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)),
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(spec.accent),
            )
        }
    }
}

@Composable
private fun VerticalRailMusicCard(
    music: MusicState,
    hazeState: HazeState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalButcherThemeSpec.current
    if (!music.hasListenerPermission) {
        Row(
            modifier =
                modifier
                    .height(74.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(20.dp),
                        hazeState = hazeState,
                        blurRadius = 26.dp,
                        tintAlpha = 0.80f,
                    ).clickable(onClick = onOpenMediaAccess)
                    .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Lucide.Music, contentDescription = null, tint = spec.accent, modifier = Modifier.size(20.dp))
            Text(
                text = stringResource(R.string.music_grant_access),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        return
    }

    val progress =
        if (music.durationMs > 0L) {
            (music.positionMs.toFloat() / music.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    Row(
        modifier =
            modifier
                .widthIn(min = 310.dp, max = 350.dp)
                .height(74.dp)
                .butcherGlass(
                    shape = RoundedCornerShape(20.dp),
                    hazeState = hazeState,
                    blurRadius = 26.dp,
                    tintAlpha = 0.80f,
                ).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AlbumArtBox(music = music, size = 50.dp, cornerRadius = 11.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = music.title.ifBlank { stringResource(R.string.music_idle) }.uppercase(),
                        style =
                            MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp,
                            ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (music.artist.isNotBlank()) {
                        Text(
                            text = music.artist,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Lucide.SkipBack,
                            contentDescription = "Previous",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(onClick = onPlayPause, modifier = Modifier.size(34.dp)) {
                        Icon(
                            if (music.isPlaying) Lucide.Pause else Lucide.Play,
                            contentDescription = "Play or pause",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Lucide.SkipForward,
                            contentDescription = "Next",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (music.durationMs > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progress)
                                    .background(spec.accent),
                        )
                    }
                    Text(
                        text = "${formatSongTime(music.positionMs)} / ${formatSongTime(music.durationMs)}",
                        style =
                            TextStyle(
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum",
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumArtBox(
    music: MusicState,
    size: Dp,
    cornerRadius: Dp,
) {
    val spec = LocalButcherThemeSpec.current
    val art = remember(music.artwork) { music.artwork?.asImageBitmap() }
    if (art != null) {
        Image(
            bitmap = art,
            contentDescription = music.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(RoundedCornerShape(cornerRadius)),
        )
    } else {
        Box(
            modifier =
                Modifier
                    .size(size)
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Lucide.Music,
                contentDescription = null,
                tint = spec.accent,
                modifier = Modifier.size(size * 0.45f),
            )
        }
    }
}
