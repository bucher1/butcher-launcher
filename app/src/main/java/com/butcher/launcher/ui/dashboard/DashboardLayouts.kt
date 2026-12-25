package com.butcher.launcher.ui.dashboard

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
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
import com.butcher.launcher.ui.theme.LocalButcherFontFamily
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
import kotlin.math.abs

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
 * can be tapped or long-pressed and dragged smoothly into any position, horizontally or vertically.
 *
 * Uses a single container-level [pointerInput] with [awaitEachGesture] so child re-keying
 * during index swaps can never cancel the active pointer stream or conflict with child clicks.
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
    containerShape: Shape = RoundedCornerShape(8.dp),
    withGlassContainer: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current

    var localItems by remember { mutableStateOf(dockItems) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var containerMainAxisPx by remember { mutableIntStateOf(0) }

    val latestDockItems by rememberUpdatedState(dockItems)
    val latestOnReorder by rememberUpdatedState(onReorderDock)
    val latestOnLaunchApp by rememberUpdatedState(onLaunchApp)
    val latestOnLaunchShortcut by rememberUpdatedState(onLaunchShortcut)
    val latestOnOpenDrawer by rememberUpdatedState(onOpenDrawer)
    val latestOnOpenSettings by rememberUpdatedState(onOpenSettings)

    LaunchedEffect(dockItems, draggingId) {
        if (draggingId == null) {
            localItems = dockItems
        }
    }

    val gestureModifier =
        Modifier
            .onSizeChanged { sz ->
                containerMainAxisPx = if (vertical) sz.height else sz.width
            }.pointerInput(vertical) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val items = localItems
                    if (items.isEmpty()) return@awaitEachGesture
                    val mainSpan = containerMainAxisPx.toFloat().coerceAtLeast(1f)
                    val stride = mainSpan / items.size.toFloat()
                    val downCoord = if (vertical) down.position.y else down.position.x
                    val startIdx = (downCoord / stride).toInt().coerceIn(0, items.lastIndex)
                    val targetItem = items[startIdx]

                    var longPressed = false
                    var movedBeyondSlop = false
                    val slop = viewConfiguration.touchSlop
                    val longPressMs = viewConfiguration.longPressTimeoutMillis

                    try {
                        withTimeout(longPressMs) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    break
                                }
                                val delta = change.position - down.position
                                if (abs(delta.x) > slop || abs(delta.y) > slop) {
                                    movedBeyondSlop = true
                                    break
                                }
                            }
                        }
                    } catch (_: PointerEventTimeoutCancellationException) {
                        longPressed = true
                    }

                    if (!longPressed) {
                        if (!movedBeyondSlop) {
                            when (targetItem) {
                                DockItem.Drawer -> latestOnOpenDrawer()
                                DockItem.Settings -> latestOnOpenSettings()
                                is DockItem.App -> latestOnLaunchApp(targetItem.app)
                                is DockItem.Shortcut -> latestOnLaunchShortcut(targetItem.kind)
                            }
                        }
                        return@awaitEachGesture
                    }

                    // Enter smooth long-press drag mode on the container
                    draggingId = targetItem.id
                    dragOffset = 0f
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            break
                        }
                        val moveDelta = change.positionChange()
                        change.consume()
                        dragOffset += if (vertical) moveDelta.y else moveDelta.x
                        val curItems = localItems
                        val curIdx = curItems.indexOfFirst { it.id == targetItem.id }
                        if (curIdx >= 0) {
                            if (dragOffset > stride * 0.55f && curIdx < curItems.lastIndex) {
                                val updated = curItems.toMutableList()
                                val moved = updated.removeAt(curIdx)
                                updated.add(curIdx + 1, moved)
                                localItems = updated
                                dragOffset -= stride
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (dragOffset < -stride * 0.55f && curIdx > 0) {
                                val updated = curItems.toMutableList()
                                val moved = updated.removeAt(curIdx)
                                updated.add(curIdx - 1, moved)
                                localItems = updated
                                dragOffset += stride
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        if (change.isConsumed && !change.pressed) {
                            cancelled = false
                            break
                        }
                    }

                    val finalIds = localItems.map { it.id }
                    draggingId = null
                    dragOffset = 0f
                    if (cancelled) {
                        localItems = latestDockItems
                    } else {
                        latestOnReorder(finalIds)
                    }
                }
            }

    val containerModifier =
        if (withGlassContainer) {
            modifier
                .butcherGlass(shape = containerShape, hazeState = hazeState)
                .then(gestureModifier)
                .padding(
                    horizontal = if (vertical) 6.dp else 12.dp,
                    vertical = if (vertical) 10.dp else 5.dp,
                )
        } else {
            modifier.then(gestureModifier)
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
                            val scale = if (isDragging) 1.18f else 1f
                            scaleX = scale
                            scaleY = scale
                        }.clip(RoundedCornerShape(8.dp))
                        .then(
                            if (isDragging) {
                                Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f))
                            } else {
                                Modifier
                            },
                        ),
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
                    modifier = Modifier.size(iconSize + 8.dp).clip(RoundedCornerShape(8.dp)),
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

@Composable
internal fun SpeedLimitBadge(
    speedLimit: Int,
    modifier: Modifier = Modifier,
    exceeded: Boolean = false,
    size: Dp = 38.dp,
    minimalist: Boolean = false,
) {
    val fontFamily = LocalButcherFontFamily.current
    if (minimalist) {
        val textColor = MaterialTheme.colorScheme.onSurface
        Box(
            modifier =
                modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.50f))
                    .border(1.6.dp, textColor.copy(alpha = 0.72f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = speedLimit.toString(),
                style =
                    TextStyle(
                        fontFamily = fontFamily,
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
                    fontFamily = fontFamily,
                    fontSize = (size.value * 0.38f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                ),
            color = Color(0xFF111827),
        )
    }
}

/**
 * Layout 2: Integrated Console —
 * Zero top bar (~85% open map). Single full-width crisp 8dp bottom frosted console bar with
 * Speed + Limit ALWAYS locked dead-center, Clock/Weather + Music on the left, and Draggable Dock on the right.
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
    val fontFamily = LocalButcherFontFamily.current
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val tempLabel =
        state.weather?.let {
            "${celsiusToDisplayTemp(it.temperatureC, state.settings.resolveUseFahrenheit())}°"
        }
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)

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

        // Single full-width frosted bottom console bar with Speed ALWAYS dead-center
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(74.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(8.dp),
                        hazeState = hazeState,
                    ).padding(horizontal = 20.dp),
        ) {
            // Left: Time/Date/Weather + Inline Music Strip
            Row(
                modifier = Modifier.align(Alignment.CenterStart).fillMaxWidth(0.39f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.clickable(onClick = onWeatherClick),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (clock.amPm.isNotEmpty()) "${clock.timeDigits} ${clock.amPm}" else clock.timeDigits,
                        style =
                            TextStyle(
                                fontFamily = fontFamily,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = clock.dateText,
                        style =
                            MaterialTheme.typography.labelMedium.copy(
                                letterSpacing = 0.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (tempLabel != null) {
                        Box(modifier = Modifier.width(1.dp).height(16.dp).background(dividerColor))
                        Text(
                            text = tempLabel,
                            style =
                                TextStyle(
                                    fontFamily = fontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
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
                }
            }

            // Dead-Center: Bold Digital Speed + Speed Limit Badge
            Row(
                modifier = Modifier.align(Alignment.Center).clickable(onClick = onTripClick),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = state.displaySpeed.toString(),
                        style =
                            TextStyle(
                                fontFamily = fontFamily,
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
                                letterSpacing = 0.8.sp,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 7.dp),
                    )
                }
                val limit = state.speedLimitDisplay
                if (limit != null) {
                    SpeedLimitBadge(speedLimit = limit, size = 38.dp)
                }
            }

            // Right: Integrated Borderless Draggable Dock
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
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
                    slotSize = 44.dp,
                    iconSize = 24.dp,
                    spacing = 8.dp,
                    withGlassContainer = false,
                )
            }
        }
    }
}

/**
 * Layout 3: Split-Deck Sidebar —
 * Continuous full-height left frosted column (296dp wide, crisp 10dp corners) divided by
 * hairlines into 4 balanced zones (Centered Clock/Weather | Bold Speed + Limit | Music Block | Bottom Dock).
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
    val fontFamily = LocalButcherFontFamily.current
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val tempLabel =
        state.weather?.let {
            "${celsiusToDisplayTemp(it.temperatureC, state.settings.resolveUseFahrenheit())}°"
        }
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(296.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(10.dp),
                        hazeState = hazeState,
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Section 1: Centered Clock + Date & Weather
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
                            fontFamily = fontFamily,
                            fontSize = 38.sp,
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
                        MaterialTheme.typography.labelLarge.copy(
                            letterSpacing = 0.8.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(dividerColor))

            // Section 2: Centered Bold Speedometer + Upper-Right Limit Sign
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
                                fontFamily = fontFamily,
                                fontSize = 62.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (state.useMph) "MPH" else "KM/H",
                        style =
                            MaterialTheme.typography.labelMedium.copy(
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val limit = state.speedLimitDisplay
                if (limit != null) {
                    SpeedLimitBadge(
                        speedLimit = limit,
                        size = 42.dp,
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
                slotSize = 46.dp,
                iconSize = 24.dp,
                spacing = 4.dp,
                withGlassContainer = false,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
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
 * Layout 4: Horizon Minimal —
 * Zero boxy gradient strips; pure borderless Light typography with crisp readability shadow
 * over untouched map, minimalist speed-limit ring above speed, borderless bottom-left music,
 * and one slim 8dp frosted dock bar.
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
    val fontFamily = LocalButcherFontFamily.current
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
                        Color.Black.copy(alpha = 0.88f)
                    } else {
                        Color.White.copy(alpha = 0.92f)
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
                    .padding(start = 8.dp, top = 6.dp),
        ) {
            Text(
                text = if (clock.amPm.isNotEmpty()) "${clock.timeDigits} ${clock.amPm}" else clock.timeDigits,
                style =
                    TextStyle(
                        fontFamily = fontFamily,
                        fontSize = 48.sp,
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
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f),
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
                modifier = Modifier.width(260.dp).padding(start = 8.dp, bottom = 8.dp),
            )
        }

        // Bottom-center: minimalist speed-limit ring ABOVE Light speed ABOVE slim 8dp dock strip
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
                        size = 40.dp,
                        minimalist = true,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                    text = state.displaySpeed.toString(),
                    style =
                        TextStyle(
                            fontFamily = fontFamily,
                            fontSize = 58.sp,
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
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.76f),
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
                slotSize = 46.dp,
                iconSize = 24.dp,
                spacing = 12.dp,
                containerShape = RoundedCornerShape(8.dp),
            )
        }
    }
}

/**
 * Layout 5: Vertical Driver Rail —
 * Far-left full-height 92dp crisp 10dp-corner frosted driver rail with 20sp clock + temp at top
 * and evenly spaced 30dp vertical draggable dock icons filling the full height, paired with
 * bespoke 10dp frosted bottom-left speed card (84dp tall) and bottom-right music card (340dp × 84dp).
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
    val fontFamily = LocalButcherFontFamily.current
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat)
    val tempLabel =
        state.weather?.let {
            "${celsiusToDisplayTemp(it.temperatureC, state.settings.resolveUseFahrenheit())}°"
        }
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)

    Box(modifier = Modifier.fillMaxSize()) {
        // Far-left full-height vertical driver rail
        Column(
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(92.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(10.dp),
                        hazeState = hazeState,
                    ).padding(vertical = 16.dp),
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
                            fontFamily = fontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (tempLabel != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tempLabel,
                        style =
                            MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Box(modifier = Modifier.width(44.dp).height(1.dp).background(dividerColor))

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
                slotSize = 56.dp,
                iconSize = 30.dp,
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
                    .padding(start = 108.dp)
                    .height(84.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(10.dp),
                        hazeState = hazeState,
                    ).clickable(onClick = onTripClick)
                    .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = state.displaySpeed.toString(),
                    style =
                        TextStyle(
                            fontFamily = fontFamily,
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (state.useMph) "MPH" else "KM/H",
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.9.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            val limit = state.speedLimitDisplay
            if (limit != null) {
                SpeedLimitBadge(speedLimit = limit, size = 44.dp, minimalist = true)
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
        AlbumArtBox(music = music, size = 42.dp, cornerRadius = 7.dp)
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
            AlbumArtBox(music = music, size = 46.dp, cornerRadius = 8.dp)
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
                        text = music.artist.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
    val fontFamily = LocalButcherFontFamily.current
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
                    fontFamily = fontFamily,
                    fontSize = 20.sp,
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
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = Lucide.SkipBack,
                contentDescription = "Previous",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(19.dp).clickable(onClick = onPrev),
            )
            Icon(
                imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                contentDescription = "Play or pause",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(23.dp).clickable(onClick = onPlayPause),
            )
            Icon(
                imageVector = Lucide.SkipForward,
                contentDescription = "Next",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(19.dp).clickable(onClick = onNext),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier.fillMaxWidth().height(6.dp),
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
    val fontFamily = LocalButcherFontFamily.current
    if (!music.hasListenerPermission) {
        Row(
            modifier =
                modifier
                    .height(84.dp)
                    .butcherGlass(
                        shape = RoundedCornerShape(10.dp),
                        hazeState = hazeState,
                    ).clickable(onClick = onOpenMediaAccess)
                    .padding(horizontal = 20.dp),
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
                .widthIn(min = 320.dp, max = 360.dp)
                .height(84.dp)
                .butcherGlass(
                    shape = RoundedCornerShape(10.dp),
                    hazeState = hazeState,
                ).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AlbumArtBox(music = music, size = 56.dp, cornerRadius = 8.dp)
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
                    IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Lucide.SkipBack,
                            contentDescription = "Previous",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(17.dp),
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
                            modifier = Modifier.size(17.dp),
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
                                fontFamily = fontFamily,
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
