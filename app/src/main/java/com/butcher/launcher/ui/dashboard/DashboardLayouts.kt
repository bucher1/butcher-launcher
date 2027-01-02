package com.butcher.launcher.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.butcher.launcher.R
import com.butcher.launcher.core.apps.AppEntry
import com.butcher.launcher.core.apps.DockAppSlot
import com.butcher.launcher.core.apps.DockItem
import com.butcher.launcher.core.apps.DockShortcutKind
import com.butcher.launcher.core.settings.ClockFormatPreference
import com.butcher.launcher.ui.theme.butcherGlass
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Navigation
import com.composables.icons.lucide.Settings
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

internal data class ClockDisplayParts(
    val timeDigits: String,
    val amPm: String,
    val dayOfMonth: String,
    val weekdayName: String,
    val monthYear: String,
)

internal fun formatClockDisplayParts(
    nowEpochMs: Long,
    clockFormat: ClockFormatPreference,
    locale: Locale = Locale.getDefault(),
    timeZone: TimeZone = TimeZone.getDefault(),
): ClockDisplayParts {
    val use24h =
        when (clockFormat) {
            ClockFormatPreference.H24 -> true
            ClockFormatPreference.H12 -> false
        }
    val timeFmt = SimpleDateFormat(if (use24h) "HH:mm" else "h:mm", locale).apply { this.timeZone = timeZone }
    val periodFmt = SimpleDateFormat("a", locale).apply { this.timeZone = timeZone }
    val dayFmt = SimpleDateFormat("d", locale).apply { this.timeZone = timeZone }
    val weekdayFmt = SimpleDateFormat("EEEE", locale).apply { this.timeZone = timeZone }
    val monthYearFmt = SimpleDateFormat("MMMM yyyy", locale).apply { this.timeZone = timeZone }
    val dateObj = Date(nowEpochMs)
    val rawWeekday = weekdayFmt.format(dateObj)
    val weekday =
        rawWeekday.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
        }
    return ClockDisplayParts(
        timeDigits = timeFmt.format(dateObj),
        amPm = if (use24h) "" else periodFmt.format(dateObj).uppercase(locale),
        dayOfMonth = dayFmt.format(dateObj),
        weekdayName = weekday,
        monthYear = monthYearFmt.format(dateObj).uppercase(locale),
    )
}

@Composable
internal fun rememberClockDisplayParts(
    nowEpochMs: Long,
    clockFormat: ClockFormatPreference,
    locale: Locale = Locale.getDefault(),
): ClockDisplayParts {
    val use24h =
        when (clockFormat) {
            ClockFormatPreference.H24 -> true
            ClockFormatPreference.H12 -> false
        }
    val timeZone = TimeZone.getDefault()
    val timeZoneId = timeZone.id
    val timeFmt =
        remember(use24h, locale, timeZoneId) {
            SimpleDateFormat(if (use24h) "HH:mm" else "h:mm", locale).apply { this.timeZone = timeZone }
        }
    val periodFmt =
        remember(use24h, locale, timeZoneId) {
            SimpleDateFormat("a", locale).apply { this.timeZone = timeZone }
        }
    val dayFmt =
        remember(locale, timeZoneId) {
            SimpleDateFormat("d", locale).apply { this.timeZone = timeZone }
        }
    val weekdayFmt =
        remember(locale, timeZoneId) {
            SimpleDateFormat("EEEE", locale).apply { this.timeZone = timeZone }
        }
    val monthYearFmt =
        remember(locale, timeZoneId) {
            SimpleDateFormat("MMMM yyyy", locale).apply { this.timeZone = timeZone }
        }
    val dateObj = Date(nowEpochMs)
    val rawWeekday = weekdayFmt.format(dateObj)
    val weekday =
        rawWeekday.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
        }
    return ClockDisplayParts(
        timeDigits = timeFmt.format(dateObj),
        amPm = if (use24h) "" else periodFmt.format(dateObj).uppercase(locale),
        dayOfMonth = dayFmt.format(dateObj),
        weekdayName = weekday,
        monthYear = monthYearFmt.format(dateObj).uppercase(locale),
    )
}

/**
 * Unified reorderable dock where every icon — including App Drawer and Settings —
 * can be tapped or long-pressed and dragged smoothly into any position without snap-back flicker.
 */
@Composable
internal fun UnifiedDraggableDock(
    dockItems: List<DockItem>,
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
    val density = LocalDensity.current
    val startPadPx =
        with(density) {
            if (withGlassContainer) {
                (if (vertical) 10.dp else 12.dp).toPx()
            } else {
                0f
            }
        }
    val slotPx = with(density) { slotSize.toPx() }.coerceAtLeast(1f)
    val spacingPx = with(density) { spacing.toPx() }.coerceAtLeast(0f)

    var localItems by remember { mutableStateOf(dockItems) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var pendingCommitIds by remember { mutableStateOf<List<String>?>(null) }

    val latestDockItems by rememberUpdatedState(dockItems)
    val latestOnReorder by rememberUpdatedState(onReorderDock)
    val latestOnLaunchApp by rememberUpdatedState(onLaunchApp)
    val latestOnLaunchShortcut by rememberUpdatedState(onLaunchShortcut)
    val latestOnOpenDrawer by rememberUpdatedState(onOpenDrawer)
    val latestOnOpenSettings by rememberUpdatedState(onOpenSettings)

    // Only sync upstream dockItems when not dragging and not waiting for our own DataStore commit,
    // preventing the 1–3 frame snap-back flicker immediately after finger release.
    LaunchedEffect(dockItems) {
        if (draggingId != null) return@LaunchedEffect
        val pending = pendingCommitIds
        if (pending == null || dockItems.map { it.id } == pending) {
            localItems = dockItems
            pendingCommitIds = null
        }
    }

    // Safety net: clear pendingCommitIds if upstream did not change (e.g. dropped in same slot).
    LaunchedEffect(pendingCommitIds) {
        if (pendingCommitIds != null) {
            delay(600L)
            pendingCommitIds = null
            if (draggingId == null) {
                localItems = latestDockItems
            }
        }
    }

    val gestureModifier =
        Modifier.pointerInput(vertical, fillWidth, fillHeight, slotPx, spacingPx, startPadPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val items = localItems
                if (items.isEmpty()) return@awaitEachGesture
                val evenlySpaced = if (vertical) fillHeight else fillWidth
                val totalPx = if (vertical) size.height.toFloat() else size.width.toFloat()
                val actualStridePx: Float
                val actualStartPx: Float
                if (evenlySpaced) {
                    val gapPx = ((totalPx - items.size * slotPx) / (items.size + 1)).coerceAtLeast(0f)
                    actualStridePx = (slotPx + gapPx).coerceAtLeast(1f)
                    actualStartPx = gapPx / 2f
                } else {
                    actualStridePx = (slotPx + spacingPx).coerceAtLeast(1f)
                    actualStartPx = startPadPx - spacingPx / 2f
                }
                val rawCoord = if (vertical) down.position.y else down.position.x
                val startIdx =
                    ((rawCoord - actualStartPx) / actualStridePx)
                        .toInt()
                        .coerceIn(0, items.lastIndex)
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

                draggingId = targetItem.id
                dragOffset = 0f
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)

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
                        if (dragOffset > actualStridePx * 0.55f && curIdx < curItems.lastIndex) {
                            val updated = curItems.toMutableList()
                            val moved = updated.removeAt(curIdx)
                            updated.add(curIdx + 1, moved)
                            localItems = updated
                            dragOffset -= actualStridePx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (dragOffset < -actualStridePx * 0.55f && curIdx > 0) {
                            val updated = curItems.toMutableList()
                            val moved = updated.removeAt(curIdx)
                            updated.add(curIdx - 1, moved)
                            localItems = updated
                            dragOffset += actualStridePx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }

                val finalIds = localItems.map { it.id }
                val unchanged = finalIds == latestDockItems.map { it.id }
                if (!unchanged) {
                    pendingCommitIds = finalIds
                }
                draggingId = null
                dragOffset = 0f
                if (!unchanged) {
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
    iconSize: Dp = 24.dp,
) {
    val iconTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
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
            val slotIcon =
                when (item.slot) {
                    DockAppSlot.MUSIC -> Lucide.Music
                    DockAppSlot.NAV -> Lucide.Navigation
                    DockAppSlot.BROWSER -> Lucide.Globe
                }
            Icon(
                imageVector = slotIcon,
                contentDescription = item.app.label,
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
internal fun SpeedLimitBadge(
    speedLimit: Int,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .shadow(
                    elevation = 5.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.42f),
                    spotColor = Color.Black.copy(alpha = 0.52f),
                ).clip(CircleShape)
                .background(Color(0xFFF3F4F6))
                .border(3.6.dp, Color(0xFFDC2626), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = speedLimit.toString(),
            style =
                TextStyle(
                    fontSize = (size.value * 0.38f).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle =
                        LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.Both,
                        ),
                ),
            color = Color(0xFF111827),
            maxLines = 1,
        )
    }
}
