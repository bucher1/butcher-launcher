package com.butcher.launcher.ui.dashboard

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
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
): ClockDisplayParts {
    val context = LocalContext.current
    val is24h =
        when (clockFormat) {
            ClockFormatPreference.AUTO -> DateFormat.is24HourFormat(context)
            ClockFormatPreference.H12 -> false
            ClockFormatPreference.H24 -> true
        }
    val dateObj = remember(nowEpochMs) { Date(nowEpochMs) }
    val timeDigits =
        remember(nowEpochMs, is24h) {
            SimpleDateFormat(if (is24h) "HH:mm" else "h:mm", Locale.getDefault()).format(dateObj)
        }
    val amPm =
        remember(nowEpochMs, is24h) {
            if (is24h) "" else SimpleDateFormat("a", Locale.getDefault()).format(dateObj).uppercase(Locale.getDefault())
        }
    val dateText =
        remember(nowEpochMs) {
            SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(dateObj).uppercase(Locale.getDefault())
        }
    return ClockDisplayParts(timeDigits = timeDigits, amPm = amPm, dateText = dateText)
}

/**
 * Unified reorderable dock where EVERY icon — including App Drawer and Settings —
 * can be long-pressed and dragged smoothly into any position, horizontally or vertically.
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
    slotSize: Dp = 46.dp,
    spacing: Dp = 8.dp,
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
                .butcherGlass(shape = RoundedCornerShape(20.dp), hazeState = hazeState)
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
                                Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))
                            } else {
                                Modifier
                            },
                        ).clickable(enabled = draggingId == null) {
                            when (item) {
                                DockItem.Drawer -> onOpenDrawer()
                                DockItem.Settings -> onOpenSettings()
                                is DockItem.App -> onLaunchApp(item.app)
                                is DockItem.Shortcut -> onLaunchShortcut(item.kind)
                            }
                        }.pointerInput(item.id, slotStridePx, vertical) {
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
                        },
                contentAlignment = Alignment.Center,
            ) {
                UnifiedDockItemIcon(item = item, monochromeIcons = monochromeIcons)
            }
        }
    }

    if (vertical) {
        Column(
            modifier = containerModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            localItems.forEach { renderSlot(it) }
        }
    } else {
        Row(
            modifier = containerModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            localItems.forEach { renderSlot(it) }
        }
    }
}

@Composable
private fun UnifiedDockItemIcon(
    item: DockItem,
    monochromeIcons: Boolean,
) {
    when (item) {
        DockItem.Drawer -> {
            Icon(
                imageVector = Lucide.LayoutGrid,
                contentDescription = stringResource(R.string.drawer_title),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                modifier = Modifier.size(20.dp),
            )
        }

        DockItem.Settings -> {
            Icon(
                imageVector = Lucide.Settings,
                contentDescription = stringResource(R.string.settings_title),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                modifier = Modifier.size(20.dp),
            )
        }

        is DockItem.Shortcut -> {
            Icon(
                imageVector = outlineIconForShortcut(item.kind),
                contentDescription = item.label,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                modifier = Modifier.size(20.dp),
            )
        }

        is DockItem.App -> {
            val app = item.app
            if (monochromeIcons) {
                Icon(
                    imageVector = outlineIconForApp(app),
                    contentDescription = app.label,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    modifier = Modifier.size(20.dp),
                )
            } else {
                val iconBitmap =
                    remember(app.packageName, app.activityName) {
                        try {
                            app.icon?.toBitmap(width = 72, height = 72)?.asImageBitmap()
                        } catch (_: Exception) {
                            null
                        }
                    }
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = app.label,
                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)),
                    )
                } else {
                    Icon(
                        imageVector = outlineIconForApp(app),
                        contentDescription = app.label,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * Circular Sport Gauge Dial speedometer with sweeping theme-accent arc and tucked speed-limit sign.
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
    val themeSpec = LocalButcherThemeSpec.current
    val animatedSpeed by animateFloatAsState(
        targetValue = speed.toFloat(),
        animationSpec = tween(durationMillis = 340, easing = LinearOutSlowInEasing),
        label = "sport_gauge_speed",
    )
    val shownSpeed = animatedSpeed.roundToInt().coerceAtLeast(0)
    val maxGaugeSpeed = if (useMph) 130f else 200f
    val sweepFraction = (animatedSpeed / maxGaugeSpeed).coerceIn(0f, 1f)
    val exceeded = overspeedBufferUnits > 0 && speedLimit != null && speed > speedLimit + overspeedBufferUnits
    val arcColor = if (exceeded) Color(0xFFEF4444) else themeSpec.accent
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val tickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)

    Box(
        modifier = modifier.size(134.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(124.dp)
                    .butcherGlass(shape = CircleShape, hazeState = hazeState)
                    .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                val strokeWidth = 5.dp.toPx()
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                val startAngle = 140f
                val totalSweep = 260f

                drawArc(
                    color = trackColor,
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                if (sweepFraction > 0.005f) {
                    drawArc(
                        color = arcColor,
                        startAngle = startAngle,
                        sweepAngle = totalSweep * sweepFraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }

                // Subtle perimeter ticks
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.minDimension / 2f - strokeWidth - 3.dp.toPx()
                val innerR = outerR - 5.dp.toPx()
                for (i in 0..10) {
                    val deg = startAngle + (totalSweep * i / 10f)
                    val rad = Math.toRadians(deg.toDouble())
                    drawLine(
                        color = tickColor,
                        start = Offset(cx + (cos(rad) * innerR).toFloat(), cy + (sin(rad) * innerR).toFloat()),
                        end = Offset(cx + (cos(rad) * outerR).toFloat(), cy + (sin(rad) * outerR).toFloat()),
                        strokeWidth = 1.3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = shownSpeed.toString(),
                    style =
                        TextStyle(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-1.0).sp,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                )
                Text(
                    text = stringResource(if (useMph) R.string.unit_mph else R.string.unit_kmh).uppercase(Locale.US),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (speedLimit != null) {
            SpeedLimitBadge(
                speedLimit = speedLimit,
                exceeded = exceeded,
                size = 38.dp,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = (-2).dp),
            )
        }
    }
}

@Composable
internal fun SpeedLimitBadge(
    speedLimit: Int,
    exceeded: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(if (exceeded) Color(0xFFDC2626) else Color.White)
                .border(width = 3.5.dp, color = Color(0xFFDC2626), shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = speedLimit.toString(),
            style =
                TextStyle(
                    fontSize = if (size < 42.dp) 14.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    color = if (exceeded) Color.White else Color(0xFF0F172A),
                ),
        )
    }
}

/**
 * Integrated Console HUD: full-width frosted bottom bar holding Clock/Weather, Music,
 * Speedometer, and Draggable Dock, leaving the upper ~85% of the map completely unobstructed.
 */
@Composable
internal fun BoxScope.IntegratedConsoleHud(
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
    val themeSpec = LocalButcherThemeSpec.current
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val animatedSpeed by animateFloatAsState(
        targetValue = state.displaySpeed.toFloat(),
        animationSpec = tween(durationMillis = 340, easing = LinearOutSlowInEasing),
        label = "console_speed",
    )
    val shownSpeed = animatedSpeed.roundToInt().coerceAtLeast(0)
    val exceeded =
        state.settings.overspeedBufferUnits > 0 &&
            state.speedLimitDisplay != null &&
            state.displaySpeed > state.speedLimitDisplay + state.settings.overspeedBufferUnits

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

    Row(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .butcherGlass(shape = RoundedCornerShape(22.dp), hazeState = hazeState)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left: Clock + Date + Weather
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = clock.timeDigits,
                    style =
                        TextStyle(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Light,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                )
                if (clock.amPm.isNotEmpty()) {
                    Text(
                        text = clock.amPm,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            if (state.settings.showDateWithClock) {
                Text(
                    text = clock.dateText,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.settings.showWeather && state.weather != null) {
                val useF = state.settings.resolveUseFahrenheit()
                val temp = celsiusToDisplayTemp(state.weather.temperatureC, useF)
                val unit = if (useF) "°F" else "°C"
                Box(modifier = Modifier.width(1.dp).height(18.dp).background(themeSpec.glassHairline))
                Row(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onWeatherClick)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = weatherSymbolIcon(state.weather.symbolCode),
                        contentDescription = "Weather",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = "$temp$unit",
                        style =
                            TextStyle(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Light,
                                fontFeatureSettings = "tnum",
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                    )
                }
            }
        }

        // Left-Center: Compact Inline Music
        if (musicVisible) {
            Box(modifier = Modifier.width(1.dp).height(28.dp).background(themeSpec.glassHairline))
            CompactInlineMusicStrip(
                music = state.music,
                accentColor = themeSpec.accent,
                onPlayPause = onMusicPlayPause,
                onNext = onMusicNext,
                onPrev = onMusicPrev,
                onOpenMediaAccess = onOpenMediaAccess,
                modifier = Modifier.widthIn(min = 140.dp, max = 240.dp),
            )
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(themeSpec.glassHairline))

        // Center: Speedometer + Speed Limit
        Row(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onTripClick)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = shownSpeed.toString(),
                    style =
                        TextStyle(
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Light,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                )
                Text(
                    text =
                        stringResource(if (state.useMph) R.string.unit_mph else R.string.unit_kmh)
                            .uppercase(Locale.US),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            state.speedLimitDisplay?.let { limit ->
                SpeedLimitBadge(speedLimit = limit, exceeded = exceeded, size = 38.dp)
            }
        }

        Box(modifier = Modifier.width(1.dp).height(28.dp).background(themeSpec.glassHairline))

        // Right: Draggable Dock
        UnifiedDraggableDock(
            dockItems = state.dockItems,
            monochromeIcons = state.settings.monochromeDockIcons,
            hazeState = hazeState,
            onLaunchApp = onLaunchApp,
            onLaunchShortcut = onLaunchShortcut,
            onReorderDock = onReorderDock,
            onOpenDrawer = onOpenDrawer,
            onOpenSettings = onOpenSettings,
            slotSize = 40.dp,
            spacing = 6.dp,
            withGlassContainer = false,
        )
    }
}

/**
 * Split-Deck Sidebar HUD: sleek continuous left frosted column (~27% width) housing
 * Clock/Weather, Speedometer, Music, and Dock — leaving the right ~73% pure open map.
 */
@Composable
internal fun BoxScope.SplitDeckSidebarHud(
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
    val themeSpec = LocalButcherThemeSpec.current
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val animatedSpeed by animateFloatAsState(
        targetValue = state.displaySpeed.toFloat(),
        animationSpec = tween(durationMillis = 340, easing = LinearOutSlowInEasing),
        label = "split_speed",
    )
    val shownSpeed = animatedSpeed.roundToInt().coerceAtLeast(0)
    val exceeded =
        state.settings.overspeedBufferUnits > 0 &&
            state.speedLimitDisplay != null &&
            state.displaySpeed > state.speedLimitDisplay + state.settings.overspeedBufferUnits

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

    Column(
        modifier =
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(288.dp)
                .butcherGlass(shape = RoundedCornerShape(24.dp), hazeState = hazeState)
                .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Section 1: Clock + Date + Weather
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = clock.timeDigits,
                    style =
                        TextStyle(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Light,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                )
                if (clock.amPm.isNotEmpty()) {
                    Text(
                        text = clock.amPm,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.settings.showDateWithClock) {
                    Text(
                        text = clock.dateText,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.settings.showWeather && state.weather != null) {
                    val useF = state.settings.resolveUseFahrenheit()
                    val temp = celsiusToDisplayTemp(state.weather.temperatureC, useF)
                    val unit = if (useF) "°F" else "°C"
                    Text(text = "·", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onWeatherClick)
                                .padding(horizontal = 3.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = weatherSymbolIcon(state.weather.symbolCode),
                            contentDescription = "Weather",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "$temp$unit",
                            style =
                                TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Normal,
                                    fontFeatureSettings = "tnum",
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                        )
                    }
                }
            }
            if (!state.hasLocationPermission) {
                Spacer(modifier = Modifier.height(4.dp))
                GraphiteLocationPromptPill(
                    hazeState = hazeState,
                    onRequestLocationPermission = onRequestLocationPermission,
                )
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(themeSpec.glassHairline))

        // Section 2: Speedometer + Speed Limit
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onTripClick)
                    .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = shownSpeed.toString(),
                    style =
                        TextStyle(
                            fontSize = 54.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-1.5).sp,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                )
                Text(
                    text =
                        stringResource(if (state.useMph) R.string.unit_mph else R.string.unit_kmh)
                            .uppercase(Locale.US),
                    fontSize = 11.sp,
                    letterSpacing = 1.0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.speedLimitDisplay?.let { limit ->
                Spacer(modifier = Modifier.width(18.dp))
                SpeedLimitBadge(speedLimit = limit, exceeded = exceeded, size = 44.dp)
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(themeSpec.glassHairline))

        // Section 3: Music Player
        if (musicVisible) {
            SidebarMusicBlock(
                music = state.music,
                accentColor = themeSpec.accent,
                onPlayPause = onMusicPlayPause,
                onNext = onMusicNext,
                onPrev = onMusicPrev,
                onOpenMediaAccess = onOpenMediaAccess,
            )
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(themeSpec.glassHairline))
        }

        // Section 4: Draggable Dock Row
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            UnifiedDraggableDock(
                dockItems = state.dockItems,
                monochromeIcons = state.settings.monochromeDockIcons,
                hazeState = hazeState,
                onLaunchApp = onLaunchApp,
                onLaunchShortcut = onLaunchShortcut,
                onReorderDock = onReorderDock,
                onOpenDrawer = onOpenDrawer,
                onOpenSettings = onOpenSettings,
                slotSize = 38.dp,
                spacing = 4.dp,
                withGlassContainer = false,
            )
        }
    }
}

/**
 * Horizon Minimal HUD: borderless floating typography over subtle edge vignettes,
 * paired with a whisper-thin frosted dock strip at bottom-center.
 */
@Composable
internal fun BoxScope.HorizonMinimalHud(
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
    val themeSpec = LocalButcherThemeSpec.current
    val vignetteColor = if (themeSpec.isDark) Color(0xCC0A0D12) else Color(0xCCF1F5F9)
    val shadowColor = if (themeSpec.isDark) Color(0x99000000) else Color(0x33000000)
    val textShadow = Shadow(color = shadowColor, offset = Offset(0f, 2f), blurRadius = 8f)
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val animatedSpeed by animateFloatAsState(
        targetValue = state.displaySpeed.toFloat(),
        animationSpec = tween(durationMillis = 340, easing = LinearOutSlowInEasing),
        label = "horizon_speed",
    )
    val shownSpeed = animatedSpeed.roundToInt().coerceAtLeast(0)
    val exceeded =
        state.settings.overspeedBufferUnits > 0 &&
            state.speedLimitDisplay != null &&
            state.displaySpeed > state.speedLimitDisplay + state.settings.overspeedBufferUnits

    // Subtle top & bottom edge gradient scrims so borderless text stays readable over any road
    Box(
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(92.dp)
                .background(Brush.verticalGradient(listOf(vignetteColor, Color.Transparent))),
    )
    Box(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(145.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, vignetteColor))),
    )

    // Top-left: Borderless Clock + Date · Weather
    Column(
        modifier = Modifier.align(Alignment.TopStart).padding(top = 4.dp, start = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = clock.timeDigits,
                style =
                    TextStyle(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.ExtraLight,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurface,
                        shadow = textShadow,
                    ),
            )
            if (clock.amPm.isNotEmpty()) {
                Text(
                    text = clock.amPm,
                    style =
                        TextStyle(
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            shadow = textShadow,
                        ),
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.settings.showDateWithClock) {
                Text(
                    text = clock.dateText,
                    style =
                        TextStyle(
                            fontSize = 13.sp,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            shadow = textShadow,
                        ),
                )
            }
            if (state.settings.showWeather && state.weather != null) {
                val useF = state.settings.resolveUseFahrenheit()
                val temp = celsiusToDisplayTemp(state.weather.temperatureC, useF)
                val unit = if (useF) "°F" else "°C"
                Row(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onWeatherClick)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(text = "·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(
                        imageVector = weatherSymbolIcon(state.weather.symbolCode),
                        contentDescription = "Weather",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "$temp$unit",
                        style =
                            TextStyle(
                                fontSize = 14.sp,
                                fontFeatureSettings = "tnum",
                                color = MaterialTheme.colorScheme.onSurface,
                                shadow = textShadow,
                            ),
                    )
                }
            }
        }
        if (!state.hasLocationPermission) {
            Spacer(modifier = Modifier.height(6.dp))
            GraphiteLocationPromptPill(
                hazeState = hazeState,
                onRequestLocationPermission = onRequestLocationPermission,
            )
        }
    }

    // Middle-right: Auto-hiding Map Controls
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

    // Bottom-left: Borderless Music
    AnimatedVisibility(
        visible = musicVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 6.dp, start = 4.dp),
    ) {
        SidebarMusicBlock(
            music = state.music,
            accentColor = themeSpec.accent,
            onPlayPause = onMusicPlayPause,
            onNext = onMusicNext,
            onPrev = onMusicPrev,
            onOpenMediaAccess = onOpenMediaAccess,
            showArtwork = false,
            modifier = Modifier.widthIn(min = 180.dp, max = 260.dp),
        )
    }

    // Bottom-center: Borderless Speed + Slim Frosted Dock
    Column(
        modifier = Modifier.align(Alignment.BottomCenter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onTripClick)
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = shownSpeed.toString(),
                    style =
                        TextStyle(
                            fontSize = 48.sp,
                            fontWeight = FontWeight.ExtraLight,
                            letterSpacing = (-1.2).sp,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurface,
                            shadow = textShadow,
                        ),
                )
                Text(
                    text =
                        stringResource(if (state.useMph) R.string.unit_mph else R.string.unit_kmh)
                            .uppercase(Locale.US),
                    style =
                        TextStyle(
                            fontSize = 11.sp,
                            letterSpacing = 1.0.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            shadow = textShadow,
                        ),
                )
            }
            state.speedLimitDisplay?.let { limit ->
                SpeedLimitBadge(speedLimit = limit, exceeded = exceeded, size = 40.dp)
            }
        }
        ScaledWidget(scale = state.settings.dockScale) {
            UnifiedDraggableDock(
                dockItems = state.dockItems,
                monochromeIcons = state.settings.monochromeDockIcons,
                hazeState = hazeState,
                onLaunchApp = onLaunchApp,
                onLaunchShortcut = onLaunchShortcut,
                onReorderDock = onReorderDock,
                onOpenDrawer = onOpenDrawer,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

/**
 * Vertical Driver Rail HUD: slim vertical frosted dock rail pinned along the far-left edge
 * (driver-side reach) with time at top, speed card beside it, and music bar bottom-right.
 */
@Composable
internal fun BoxScope.VerticalDriverRailHud(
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
    val themeSpec = LocalButcherThemeSpec.current
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)

    // Far-left: Vertical Driver Rail (Clock + Weather + Vertically Draggable Dock)
    Column(
        modifier =
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(70.dp)
                .butcherGlass(shape = RoundedCornerShape(22.dp), hazeState = hazeState)
                .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = clock.timeDigits,
                style =
                    TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
            )
            if (state.settings.showWeather && state.weather != null) {
                val useF = state.settings.resolveUseFahrenheit()
                val temp = celsiusToDisplayTemp(state.weather.temperatureC, useF)
                Text(
                    text = "$temp°",
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onWeatherClick)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    style =
                        TextStyle(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                )
            }
        }

        Box(modifier = Modifier.width(30.dp).height(1.dp).background(themeSpec.glassHairline))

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
            slotSize = 42.dp,
            spacing = 6.dp,
            withGlassContainer = false,
        )
    }

    if (!state.hasLocationPermission) {
        Box(modifier = Modifier.align(Alignment.TopStart).padding(start = 84.dp)) {
            GraphiteLocationPromptPill(
                hazeState = hazeState,
                onRequestLocationPermission = onRequestLocationPermission,
            )
        }
    }

    // Middle-right: Auto-hiding Map Controls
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

    // Bottom-left beside rail: Speedometer Pill
    Box(modifier = Modifier.align(Alignment.BottomStart).padding(start = 84.dp)) {
        ScaledWidget(scale = state.settings.speedometerScale) {
            GraphiteSpeedPill(
                speed = state.displaySpeed,
                useMph = state.useMph,
                speedLimit = state.speedLimitDisplay,
                overspeedBufferUnits = state.settings.overspeedBufferUnits,
                hazeState = hazeState,
                onClick = onTripClick,
            )
        }
    }

    // Bottom-right: Music Bar
    AnimatedVisibility(
        visible = musicVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomEnd),
    ) {
        ScaledWidget(scale = state.settings.musicScale) {
            GraphiteMusicBar(
                music = state.music,
                hazeState = hazeState,
                maxWidth = 340.dp,
                onPlayPause = onMusicPlayPause,
                onNext = onMusicNext,
                onPrev = onMusicPrev,
                onOpenMediaAccess = onOpenMediaAccess,
            )
        }
    }
}

@Composable
private fun CompactInlineMusicStrip(
    music: MusicState,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!music.hasListenerPermission) {
        Row(
            modifier = modifier.clickable(onClick = onOpenMediaAccess),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Lucide.Music,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Media Access",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    } else if (!music.hasActiveSession) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Lucide.Music,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.music_idle),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        val artworkBitmap = remember(music.artwork) { music.artwork?.asImageBitmap() }
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (artworkBitmap != null) {
                Image(
                    bitmap = artworkBitmap,
                    contentDescription = music.title,
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = music.title.ifBlank { "Playing" },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (music.artist.isNotBlank()) {
                    Text(
                        text = music.artist,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onPrev, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Lucide.SkipBack,
                    contentDescription = "Previous",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp),
                )
            }
            IconButton(onClick = onPlayPause, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                    contentDescription = if (music.isPlaying) "Pause" else "Play",
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Lucide.SkipForward,
                    contentDescription = "Next",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun SidebarMusicBlock(
    music: MusicState,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
    showArtwork: Boolean = true,
) {
    var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(music.isPlaying, music.positionUpdateElapsedMs) {
        nowElapsedMs = SystemClock.elapsedRealtime()
        while (music.isPlaying) {
            delay(1_000L)
            nowElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    when {
        !music.hasListenerPermission -> {
            Row(
                modifier = modifier.fillMaxWidth().clickable(onClick = onOpenMediaAccess).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Lucide.Music,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.music_grant_access),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        !music.hasActiveSession -> {
            Row(
                modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Lucide.Music,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.music_idle),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        else -> {
            SidebarActiveMusicContent(
                music = music,
                nowElapsedMs = nowElapsedMs,
                accentColor = accentColor,
                showArtwork = showArtwork,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrev = onPrev,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun SidebarActiveMusicContent(
    music: MusicState,
    nowElapsedMs: Long,
    accentColor: Color,
    showArtwork: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val artworkBitmap = remember(music.artwork) { music.artwork?.asImageBitmap() }
    val currentPosMs = music.currentPositionMs(nowElapsedMs)
    val hasDuration = music.durationMs > 0L
    val progress =
        if (hasDuration) {
            (currentPosMs.toFloat() / music.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showArtwork && artworkBitmap != null) {
                Image(
                    bitmap = artworkBitmap,
                    contentDescription = music.title,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = music.title.ifBlank { "Playing" },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (music.artist.isNotBlank()) {
                    Text(
                        text = music.artist,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        SlimProgressTrack(
            progress = progress,
            activeColor = accentColor,
            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
            modifier = Modifier.fillMaxWidth().height(8.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatSongTime(currentPosMs),
                style =
                    TextStyle(
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Lucide.SkipBack,
                        contentDescription = "Previous",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                        contentDescription = if (music.isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Lucide.SkipForward,
                        contentDescription = "Next",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = if (hasDuration) formatSongTime(music.durationMs) else "LIVE",
                style =
                    TextStyle(
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            )
        }
    }
}
