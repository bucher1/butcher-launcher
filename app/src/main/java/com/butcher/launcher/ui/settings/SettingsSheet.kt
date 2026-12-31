@file:Suppress("DEPRECATION")

package com.butcher.launcher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcher.launcher.BuildConfig
import com.butcher.launcher.R
import com.butcher.launcher.core.apps.AppEntry
import com.butcher.launcher.core.apps.DockAppSlot
import com.butcher.launcher.core.apps.DockItem
import com.butcher.launcher.core.map.GccRegion
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ClockFormatPreference
import com.butcher.launcher.core.settings.GlassStylePreset
import com.butcher.launcher.core.settings.MAX_MUSIC_AUTO_HIDE_SECONDS
import com.butcher.launcher.core.settings.MAX_OVERSPEED_BUFFER_UNITS
import com.butcher.launcher.core.settings.MAX_WIDGET_SCALE
import com.butcher.launcher.core.settings.MIN_WIDGET_SCALE
import com.butcher.launcher.core.settings.MapStylePreset
import com.butcher.launcher.core.settings.SpeedUnitPreference
import com.butcher.launcher.core.settings.StatusBarStyle
import com.butcher.launcher.core.settings.StatusFontStyle
import com.butcher.launcher.core.settings.TempUnitPreference
import com.butcher.launcher.core.settings.WeatherProvider
import com.butcher.launcher.ui.dashboard.DashboardUiState
import com.butcher.launcher.ui.theme.LocalButcherGlassConfig
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Compass
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Navigation
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Phone
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.X
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.roundToInt

private val MUSIC_AUTO_HIDE_PRESETS = listOf(0, 5, 15, 30, 60, 120)

private val OemAccentPrimary = Color(0xFFF4F4F5)
private val OemOnAccent = Color(0xFF111214)
private val OemModalFill = Color(0xEB131417)
private val OemSidebarFill = Color(0x520E0F12)
private val OemCardFill = Color(0xFF1A1C20)
private val OemCardBorder = Color(0x1FFFFFFF)
private val OemDivider = Color(0x14FFFFFF)
private val OemChipFill = Color(0x14FFFFFF)

private enum class SettingsTab(
    val label: String,
    val subtitle: String,
    val headerDescription: String,
    val icon: ImageVector,
) {
    APPEARANCE(
        label = "Appearance",
        subtitle = "Glass, status & scale",
        headerDescription = "Tune smoked glass, top-left status bar, and widget sizes",
        icon = Lucide.Palette,
    ),
    MAP_NAVIGATION(
        label = "Map & Navigation",
        subtitle = "Style, camera & colors",
        headerDescription = "Configure visual map presets, vehicle marker, and driving camera",
        icon = Lucide.Compass,
    ),
    COCKPIT_UNITS(
        label = "Cockpit & Units",
        subtitle = "Units, weather & speed",
        headerDescription = "Adjust speed and temperature units, weather source, and speed-limit alerts",
        icon = Lucide.Globe,
    ),
    MEDIA_DOCK(
        label = "Media & Dock",
        subtitle = "Redirects & shortcuts",
        headerDescription = "Configure music auto-hide, monochrome dock icon redirects, and shortcuts",
        icon = Lucide.Music,
    ),
    SYSTEM_OFFLINE(
        label = "System & Offline",
        subtitle = "Offline maps & status",
        headerDescription = "Download GCC offline maps, verify permissions, and manage defaults",
        icon = Lucide.Download,
    ),
}

@Composable
internal fun SettingsSheet(
    state: DashboardUiState,
    hazeState: HazeState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onResetAllSettings: () -> Unit,
    onResetDock: () -> Unit,
    onToggleHiddenPackage: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onOpenSelfAppInfo: () -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    onCacheGccCountry: (GccRegion) -> Unit,
    onUpdateAllNow: () -> Unit,
    onCancelMapCache: () -> Unit,
    onClearMapCache: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember { mutableStateOf(SettingsTab.APPEARANCE) }
    var peeking by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    val tabContentScroll = rememberScrollState()
    val sidebarScroll = rememberScrollState()
    var lastScrolledTab by remember { mutableStateOf(activeTab) }
    var savedPeekScroll by remember { mutableIntStateOf(0) }
    var savedSidebarScroll by remember { mutableIntStateOf(0) }

    BackHandler {
        if (peeking) {
            peeking = false
        } else {
            onDismiss()
        }
    }

    val scrimAlpha by
        animateFloatAsState(
            targetValue = if (peeking) 0f else 0.50f,
            animationSpec = tween(durationMillis = 200),
            label = "settingsScrimAlpha",
        )
    val modalAlpha by
        animateFloatAsState(
            targetValue = if (peeking) 0f else 1f,
            animationSpec = tween(durationMillis = 180),
            label = "settingsModalAlpha",
        )
    val modalVisible = modalAlpha > 0.01f

    LaunchedEffect(activeTab) {
        if (activeTab != lastScrolledTab) {
            lastScrolledTab = activeTab
            savedPeekScroll = 0
            tabContentScroll.scrollTo(0)
        }
    }

    LaunchedEffect(peeking, modalVisible) {
        if (!peeking && modalVisible) {
            if (savedPeekScroll > 0) {
                withTimeoutOrNull(400L) {
                    snapshotFlow { tabContentScroll.maxValue }.first { it >= savedPeekScroll }
                }
                tabContentScroll.scrollTo(savedPeekScroll.coerceAtMost(tabContentScroll.maxValue))
            }
            if (savedSidebarScroll > 0) {
                withTimeoutOrNull(400L) {
                    snapshotFlow { sidebarScroll.maxValue }.first { it >= savedSidebarScroll }
                }
                sidebarScroll.scrollTo(savedSidebarScroll.coerceAtMost(sidebarScroll.maxValue))
            }
        }
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val isWideLayout = maxWidth >= 680.dp
            val sidebarWidth = if (maxWidth >= 880.dp) 220.dp else 192.dp
            val modalMaxWidth = (maxWidth - 24.dp).coerceIn(280.dp, 960.dp)
            val modalMaxHeight = (maxHeight - 24.dp).coerceIn(260.dp, 640.dp)

            if (!peeking) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = scrimAlpha))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss,
                            ),
                )
            }

            if (modalVisible) {
                val glass = LocalButcherGlassConfig.current
                val modalFillColor =
                    when (glass.style) {
                        GlassStylePreset.BUTCHER_SMOKED -> {
                            Color(0xEB15171B)
                        }

                        GlassStylePreset.FEMTO_FROSTED -> {
                            Color(0xE8212429)
                        }

                        GlassStylePreset.OBSIDIAN_DARK -> {
                            OemModalFill
                        }

                        GlassStylePreset.CUSTOM -> {
                            val custom = Color(glass.customColorArgb)
                            Color(
                                red = (custom.red * 0.42f + 0.05f).coerceIn(0.05f, 0.24f),
                                green = (custom.green * 0.42f + 0.05f).coerceIn(0.05f, 0.24f),
                                blue = (custom.blue * 0.42f + 0.05f).coerceIn(0.05f, 0.26f),
                                alpha = 0.92f,
                            )
                        }
                    }
                val modalShape = RoundedCornerShape(20.dp)
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .safeDrawingPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .widthIn(max = modalMaxWidth)
                            .fillMaxWidth()
                            .heightIn(max = modalMaxHeight)
                            .fillMaxHeight(0.92f)
                            .graphicsLayer { alpha = modalAlpha }
                            .shadow(
                                elevation = 24.dp,
                                shape = modalShape,
                                clip = true,
                                ambientColor = Color.Black.copy(alpha = 0.65f),
                                spotColor = Color.Black.copy(alpha = 0.72f),
                            ).hazeBlur(
                                input = HazeInput.Sources(hazeState),
                                style =
                                    HazeBlurStyle {
                                        backgroundColor(Color.Transparent)
                                        blurRadius(24.dp)
                                    },
                                performanceMode = HazePerformanceMode.Performance,
                            ).background(modalFillColor, modalShape)
                            .border(1.dp, Color.White.copy(alpha = 0.13f), modalShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                ) {
                    SettingsTopHeader(
                        activeTab = activeTab,
                        onPeek = {
                            savedPeekScroll = tabContentScroll.value
                            savedSidebarScroll = sidebarScroll.value
                            peeking = true
                        },
                        onDismiss = onDismiss,
                    )
                    OemHairlineDivider()

                    if (isWideLayout) {
                        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            SettingsSidebar(
                                activeTab = activeTab,
                                onSelectTab = { activeTab = it },
                                modifier =
                                    Modifier
                                        .width(sidebarWidth)
                                        .fillMaxHeight()
                                        .background(OemSidebarFill)
                                        .verticalScroll(sidebarScroll)
                                        .padding(horizontal = 10.dp, vertical = 12.dp),
                            )
                            Box(
                                modifier =
                                    Modifier
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(OemDivider),
                            )
                            Column(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .verticalScroll(tabContentScroll)
                                        .padding(horizontal = 22.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                SettingsTabBody(
                                    activeTab = activeTab,
                                    state = state,
                                    onUpdateSettings = onUpdateSettings,
                                    onResetDock = onResetDock,
                                    onToggleHiddenPackage = onToggleHiddenPackage,
                                    onRequestLocationPermission = onRequestLocationPermission,
                                    onOpenMediaAccessSettings = onOpenMediaAccessSettings,
                                    onOpenSelfAppInfo = onOpenSelfAppInfo,
                                    onOpenHomeLauncherSettings = onOpenHomeLauncherSettings,
                                    onCacheGccCountry = onCacheGccCountry,
                                    onUpdateAllNow = onUpdateAllNow,
                                    onCancelMapCache = onCancelMapCache,
                                    onClearMapCache = onClearMapCache,
                                    onRequestResetAll = { showResetDialog = true },
                                )
                            }
                        }
                    } else {
                        CompactSettingsTabBar(
                            activeTab = activeTab,
                            onSelectTab = { activeTab = it },
                        )
                        OemHairlineDivider()
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .verticalScroll(tabContentScroll)
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            SettingsTabBody(
                                activeTab = activeTab,
                                state = state,
                                onUpdateSettings = onUpdateSettings,
                                onResetDock = onResetDock,
                                onToggleHiddenPackage = onToggleHiddenPackage,
                                onRequestLocationPermission = onRequestLocationPermission,
                                onOpenMediaAccessSettings = onOpenMediaAccessSettings,
                                onOpenSelfAppInfo = onOpenSelfAppInfo,
                                onOpenHomeLauncherSettings = onOpenHomeLauncherSettings,
                                onCacheGccCountry = onCacheGccCountry,
                                onUpdateAllNow = onUpdateAllNow,
                                onCancelMapCache = onCancelMapCache,
                                onClearMapCache = onClearMapCache,
                                onRequestResetAll = { showResetDialog = true },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = peeking,
                enter = fadeIn(animationSpec = tween(180)),
                exit = fadeOut(animationSpec = tween(140)),
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .safeDrawingPadding()
                        .padding(top = 16.dp, end = 20.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(OemModalFill)
                            .border(1.2.dp, OemAccentPrimary.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .clickable { peeking = false }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Lucide.EyeOff,
                        contentDescription = null,
                        tint = OemAccentPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Return to Settings",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset all settings?") },
            text = { Text("This restores default glass, map, unit, and dock redirect preferences.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetAllSettings()
                        showResetDialog = false
                    },
                ) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SettingsTopHeader(
    activeTab: SettingsTab,
    onPeek: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_title).uppercase(Locale.US),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, OemCardBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = activeTab.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, OemCardBorder, RoundedCornerShape(999.dp))
                        .clickable(onClick = onPeek)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Lucide.Eye,
                    contentDescription = "Peek at dashboard",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "PEEK",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.9.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                )
            }
            Box(
                modifier =
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, OemCardBorder, CircleShape)
                        .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = "Close settings",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSidebar(
    activeTab: SettingsTab,
    onSelectTab: (SettingsTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SettingsTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val itemShape = RoundedCornerShape(12.dp)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(itemShape)
                        .background(
                            if (selected) {
                                OemAccentPrimary.copy(alpha = 0.12f)
                            } else {
                                Color.Transparent
                            },
                        ).then(
                            if (selected) {
                                Modifier.border(1.dp, OemAccentPrimary.copy(alpha = 0.28f), itemShape)
                            } else {
                                Modifier
                            },
                        ).clickable { onSelectTab(tab) }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(3.dp)
                            .height(24.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) OemAccentPrimary else Color.Transparent),
                )
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint =
                        if (selected) {
                            OemAccentPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(18.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color =
                            if (selected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = tab.subtitle,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSettingsTabBar(
    activeTab: SettingsTab,
    onSelectTab: (SettingsTab) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(OemSidebarFill)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val shape = RoundedCornerShape(999.dp)
            Row(
                modifier =
                    Modifier
                        .clip(shape)
                        .background(if (selected) OemAccentPrimary.copy(alpha = 0.15f) else OemChipFill)
                        .border(
                            width = 1.dp,
                            color = if (selected) OemAccentPrimary.copy(alpha = 0.65f) else OemCardBorder,
                            shape = shape,
                        ).clickable { onSelectTab(tab) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = if (selected) OemAccentPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = tab.label,
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.SettingsTabBody(
    activeTab: SettingsTab,
    state: DashboardUiState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onResetDock: () -> Unit,
    onToggleHiddenPackage: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onOpenSelfAppInfo: () -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    onCacheGccCountry: (GccRegion) -> Unit,
    onUpdateAllNow: () -> Unit,
    onCancelMapCache: () -> Unit,
    onClearMapCache: () -> Unit,
    onRequestResetAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = activeTab.label,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = activeTab.headerDescription,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    when (activeTab) {
        SettingsTab.APPEARANCE -> {
            AppearanceTab(
                settings = state.settings,
                onUpdateSettings = onUpdateSettings,
            )
        }

        SettingsTab.MAP_NAVIGATION -> {
            MapNavigationTab(
                settings = state.settings,
                onUpdateSettings = onUpdateSettings,
            )
        }

        SettingsTab.COCKPIT_UNITS -> {
            CockpitUnitsTab(
                settings = state.settings,
                onUpdateSettings = onUpdateSettings,
            )
        }

        SettingsTab.MEDIA_DOCK -> {
            MediaDockTab(
                state = state,
                onUpdateSettings = onUpdateSettings,
                onToggleHiddenPackage = onToggleHiddenPackage,
                onResetDock = onResetDock,
            )
        }

        SettingsTab.SYSTEM_OFFLINE -> {
            SystemOfflineTab(
                state = state,
                onUpdateSettings = onUpdateSettings,
                onRequestLocationPermission = onRequestLocationPermission,
                onOpenMediaAccessSettings = onOpenMediaAccessSettings,
                onOpenSelfAppInfo = onOpenSelfAppInfo,
                onOpenHomeLauncherSettings = onOpenHomeLauncherSettings,
                onCacheGccCountry = onCacheGccCountry,
                onUpdateAllNow = onUpdateAllNow,
                onCancelMapCache = onCancelMapCache,
                onClearMapCache = onClearMapCache,
                onRequestResetAll = onRequestResetAll,
            )
        }
    }
}

@Composable
private fun ColumnScope.AppearanceTab(
    settings: ButcherSettings,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
) {
    GlassCustomizerSection(settings = settings, onUpdateSettings = onUpdateSettings)

    OemSectionHeader(title = "STATUS BAR & TYPOGRAPHY")
    OemGroupedCard {
        OemSegmentedRow(
            title = "Top-Left Status Layout",
            subtitle = settings.statusBarStyle.subtitle,
            options = StatusBarStyle.entries,
            selected = settings.statusBarStyle,
            labelOf = { it.displayName },
            onSelect = { style -> onUpdateSettings { it.copy(statusBarStyle = style) } },
        )
        OemHairlineDivider()
        OemSegmentedRow(
            title = "Status Bar Font",
            subtitle = settings.statusFontStyle.subtitle,
            options = StatusFontStyle.entries,
            selected = settings.statusFontStyle,
            labelOf = { it.displayName },
            onSelect = { font -> onUpdateSettings { it.copy(statusFontStyle = font) } },
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OemSectionHeader(title = "UI & WIDGET SIZES")
        OemPillActionButton(
            label = "Reset Sizes",
            icon = Lucide.RotateCcw,
            onClick = {
                onUpdateSettings {
                    it.copy(
                        overallUiScale = 1.0f,
                        statusBarScale = 1.0f,
                        speedometerScale = 1.0f,
                        dockScale = 1.0f,
                        musicScale = 1.0f,
                        mapControlsScale = 1.0f,
                    )
                }
            },
        )
    }
    OemGroupedCard {
        WidgetScaleStepperRow(
            title = "Overall UI Scale",
            subtitle = "Scales every HUD element together",
            scale = settings.overallUiScale,
            onScaleChange = { s -> onUpdateSettings { it.copy(overallUiScale = s) } },
        )
        OemHairlineDivider()
        WidgetScaleStepperRow(
            title = "Clock, Date & Weather",
            scale = settings.statusBarScale,
            onScaleChange = { s -> onUpdateSettings { it.copy(statusBarScale = s) } },
        )
        OemHairlineDivider()
        WidgetScaleStepperRow(
            title = "Speedometer",
            scale = settings.speedometerScale,
            onScaleChange = { s -> onUpdateSettings { it.copy(speedometerScale = s) } },
        )
        OemHairlineDivider()
        WidgetScaleStepperRow(
            title = "Music Player",
            scale = settings.musicScale,
            onScaleChange = { s -> onUpdateSettings { it.copy(musicScale = s) } },
        )
        OemHairlineDivider()
        WidgetScaleStepperRow(
            title = "Dock",
            scale = settings.dockScale,
            onScaleChange = { s -> onUpdateSettings { it.copy(dockScale = s) } },
        )
        OemHairlineDivider()
        WidgetScaleStepperRow(
            title = "Map Controls",
            scale = settings.mapControlsScale,
            onScaleChange = { s -> onUpdateSettings { it.copy(mapControlsScale = s) } },
        )
    }
}

private data class MapSwatch(
    val label: String,
    val hex: String,
    val color: Color,
)

private val VEHICLE_SWATCHES =
    listOf(
        MapSwatch("White", "#F8FAFC", Color(0xFFF8FAFC)),
        MapSwatch("Cyan", "#22D3EE", Color(0xFF22D3EE)),
        MapSwatch("Blue", "#3B82F6", Color(0xFF3B82F6)),
        MapSwatch("Red", "#EF4444", Color(0xFFEF4444)),
        MapSwatch("Amber", "#F59E0B", Color(0xFFF59E0B)),
        MapSwatch("Green", "#22C55E", Color(0xFF22C55E)),
    )

private val ROAD_MAJOR_SWATCHES =
    listOf(
        MapSwatch("Silver", "#B8C2D1", Color(0xFFB8C2D1)),
        MapSwatch("Cyan", "#22D3EE", Color(0xFF22D3EE)),
        MapSwatch("Blue", "#3B82F6", Color(0xFF3B82F6)),
        MapSwatch("Amber", "#F59E0B", Color(0xFFF59E0B)),
        MapSwatch("Red", "#EF4444", Color(0xFFEF4444)),
        MapSwatch("Emerald", "#10B981", Color(0xFF10B981)),
    )

private val ROAD_MINOR_SWATCHES =
    listOf(
        MapSwatch("Slate", "#334155", Color(0xFF334155)),
        MapSwatch("Dim Blue", "#1E3A5F", Color(0xFF1E3A5F)),
        MapSwatch("Gray", "#4B5563", Color(0xFF4B5563)),
        MapSwatch("Steel", "#475569", Color(0xFF475569)),
        MapSwatch("Teal", "#164E63", Color(0xFF164E63)),
    )

private val MAP_BG_SWATCHES =
    listOf(
        MapSwatch("Obsidian", "#0B0D10", Color(0xFF0B0D10)),
        MapSwatch("Charcoal", "#12151A", Color(0xFF12151A)),
        MapSwatch("Navy", "#0C1320", Color(0xFF0C1320)),
        MapSwatch("Graphite", "#181A1E", Color(0xFF181A1E)),
        MapSwatch("Midnight", "#05070A", Color(0xFF05070A)),
    )

private val WATER_SWATCHES =
    listOf(
        MapSwatch("Navy", "#112840", Color(0xFF112840)),
        MapSwatch("Deep Sea", "#0B1A2B", Color(0xFF0B1A2B)),
        MapSwatch("Teal", "#0E3B43", Color(0xFF0E3B43)),
        MapSwatch("Slate", "#1B365D", Color(0xFF1B365D)),
        MapSwatch("Black", "#090B0E", Color(0xFF090B0E)),
    )

private val BUILDING_SWATCHES =
    listOf(
        MapSwatch("Steel", "#2E3238", Color(0xFF2E3238)),
        MapSwatch("Charcoal", "#1E2228", Color(0xFF1E2228)),
        MapSwatch("Blue", "#253042", Color(0xFF253042)),
        MapSwatch("Slate", "#3B4252", Color(0xFF3B4252)),
        MapSwatch("Stone", "#3A3532", Color(0xFF3A3532)),
    )

@Composable
private fun ColumnScope.MapNavigationTab(
    settings: ButcherSettings,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
) {
    OemSectionHeader(title = "MAP STYLE PRESET")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MapStylePreset.entries.forEach { preset ->
            MapStylePresetCard(
                preset = preset,
                selected = settings.mapStylePreset == preset,
                onClick = {
                    onUpdateSettings {
                        it.copy(
                            mapStylePreset = preset,
                            mapRoadMajorColorHex = "",
                            mapRoadMinorColorHex = "",
                            mapBackgroundColorHex = "",
                            mapWaterColorHex = "",
                            mapBuildingColorHex = "",
                        )
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }

    OemSectionHeader(title = "CAMERA & VIEW")
    OemGroupedCard {
        OemSwitchRow(
            title = "3D Buildings",
            subtitle = "Extrude building footprints on the map",
            checked = settings.show3dBuildings,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(show3dBuildings = enabled) } },
        )
        OemHairlineDivider()
        OemSwitchRow(
            title = "North-up Map",
            subtitle = "Lock map heading north instead of following driving direction",
            checked = settings.northUp,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(northUp = enabled) } },
        )
        OemHairlineDivider()
        OemSwitchRow(
            title = "Speed-Adaptive Zoom",
            subtitle = "Automatically zoom out slightly at highway speeds for better look-ahead",
            checked = settings.autoZoomBySpeed,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoZoomBySpeed = enabled) } },
        )
        OemHairlineDivider()
        OemStepperSliderRow(
            title = "Default Zoom",
            subtitle = "Base camera zoom level",
            value = settings.mapZoom.coerceIn(12f, 18.5f),
            valueRange = 12f..18.5f,
            steps = 12,
            stepDelta = 0.5f,
            formatValue = { String.format(Locale.US, "%.1f", it) },
            onValueCommit = { z -> onUpdateSettings { it.copy(mapZoom = z) } },
        )
        OemHairlineDivider()
        OemStepperSliderRow(
            title = "Map Tilt",
            subtitle = "3D camera tilt angle",
            value = settings.mapTiltDeg.coerceIn(0f, 60f),
            valueRange = 0f..60f,
            steps = 11,
            stepDelta = 5f,
            formatValue = { "${it.roundToInt()}°" },
            onValueCommit = { deg -> onUpdateSettings { it.copy(mapTiltDeg = deg) } },
        )
    }

    val hasCustom =
        settings.mapVehicleColorHex.isNotBlank() ||
            settings.mapRoadMajorColorHex.isNotBlank() ||
            settings.mapRoadMinorColorHex.isNotBlank() ||
            settings.mapBackgroundColorHex.isNotBlank() ||
            settings.mapWaterColorHex.isNotBlank() ||
            settings.mapBuildingColorHex.isNotBlank()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OemSectionHeader(title = "MAP LAYER COLORS")
        if (hasCustom) {
            OemPillActionButton(
                label = "Reset Colors",
                icon = Lucide.RotateCcw,
                onClick = {
                    onUpdateSettings {
                        it.copy(
                            mapVehicleColorHex = "",
                            mapRoadMajorColorHex = "",
                            mapRoadMinorColorHex = "",
                            mapBackgroundColorHex = "",
                            mapWaterColorHex = "",
                            mapBuildingColorHex = "",
                        )
                    }
                },
            )
        }
    }
    OemGroupedCard {
        MapSwatchRow(
            title = "Vehicle Cursor",
            selectedHex = settings.mapVehicleColorHex,
            swatches = VEHICLE_SWATCHES,
            onSelect = { hex -> onUpdateSettings { it.copy(mapVehicleColorHex = hex) } },
        )
        OemHairlineDivider()
        MapSwatchRow(
            title = "Main Roads / Highways",
            selectedHex = settings.mapRoadMajorColorHex,
            swatches = ROAD_MAJOR_SWATCHES,
            onSelect = { hex -> onUpdateSettings { it.copy(mapRoadMajorColorHex = hex) } },
        )
        OemHairlineDivider()
        MapSwatchRow(
            title = "Local Streets",
            selectedHex = settings.mapRoadMinorColorHex,
            swatches = ROAD_MINOR_SWATCHES,
            onSelect = { hex -> onUpdateSettings { it.copy(mapRoadMinorColorHex = hex) } },
        )
        OemHairlineDivider()
        MapSwatchRow(
            title = "Map Base (Land)",
            selectedHex = settings.mapBackgroundColorHex,
            swatches = MAP_BG_SWATCHES,
            onSelect = { hex -> onUpdateSettings { it.copy(mapBackgroundColorHex = hex) } },
        )
        OemHairlineDivider()
        MapSwatchRow(
            title = "Water",
            selectedHex = settings.mapWaterColorHex,
            swatches = WATER_SWATCHES,
            onSelect = { hex -> onUpdateSettings { it.copy(mapWaterColorHex = hex) } },
        )
        OemHairlineDivider()
        MapSwatchRow(
            title = "3D Buildings",
            selectedHex = settings.mapBuildingColorHex,
            swatches = BUILDING_SWATCHES,
            onSelect = { hex -> onUpdateSettings { it.copy(mapBuildingColorHex = hex) } },
        )
    }
}

@Composable
private fun MapStylePresetCard(
    preset: MapStylePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (bgColor, waterColor, roadMajor, roadMinor) =
        when (preset) {
            MapStylePreset.FEMTO_OPENMAP -> {
                MapPreviewColors(
                    bg = Color(0xFF121318),
                    water = Color(0xFF162A47),
                    major = Color(0xFFC5C6D0),
                    minor = Color(0xFF535866),
                )
            }

            MapStylePreset.BUTCHER_DEFAULT -> {
                MapPreviewColors(
                    bg = Color(0xFF111214),
                    water = Color(0xFF112840),
                    major = Color(0xFF7B8391),
                    minor = Color(0xFF2B2E34),
                )
            }

            MapStylePreset.OLED_STEALTH -> {
                MapPreviewColors(
                    bg = Color(0xFF040405),
                    water = Color(0xFF0C0D0F),
                    major = Color(0xFFC4C8D0),
                    minor = Color(0xFF333740),
                )
            }
        }
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier =
            modifier
                .height(92.dp)
                .clip(shape)
                .background(bgColor)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) OemAccentPrimary else OemCardBorder,
                    shape = shape,
                ).clickable(onClick = onClick),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val waterPath =
                Path().apply {
                    moveTo(size.width * 0.62f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height * 0.62f)
                    lineTo(size.width * 0.76f, size.height * 0.56f)
                    close()
                }
            drawPath(path = waterPath, color = waterColor)
            // Minor street grid
            drawLine(
                color = roadMinor,
                start = Offset(0f, size.height * 0.44f),
                end = Offset(size.width, size.height * 0.30f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = roadMinor,
                start = Offset(size.width * 0.18f, 0f),
                end = Offset(size.width * 0.34f, size.height),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = roadMinor,
                start = Offset(size.width * 0.74f, size.height * 0.20f),
                end = Offset(size.width * 0.90f, size.height),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // Major arterial highway
            drawLine(
                color = roadMajor,
                start = Offset(size.width * 0.56f, 0f),
                end = Offset(size.width * 0.42f, size.height),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Top palette swatch dots + selection badge
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(waterColor, roadMajor, roadMinor).forEach { dot ->
                    Box(
                        modifier =
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dot)
                                .border(0.6.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                    )
                }
            }
            if (selected) {
                Box(
                    modifier =
                        Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(OemAccentPrimary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Lucide.Check,
                        contentDescription = "Selected",
                        tint = OemOnAccent,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }

        // Bottom label scrim
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = preset.displayName,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class MapPreviewColors(
    val bg: Color,
    val water: Color,
    val major: Color,
    val minor: Color,
)

@Composable
private fun MapSwatchRow(
    title: String,
    selectedHex: String,
    swatches: List<MapSwatch>,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OemSelectablePill(
                label = "Default",
                selected = selectedHex.isBlank(),
                onClick = { onSelect("") },
            )
            swatches.forEach { swatch ->
                val isSelected = selectedHex.equals(swatch.hex, ignoreCase = true)
                OemSelectablePill(
                    label = swatch.label,
                    selected = isSelected,
                    leadingColor = swatch.color,
                    onClick = { onSelect(swatch.hex) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.CockpitUnitsTab(
    settings: ButcherSettings,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
) {
    OemSectionHeader(title = "UNITS & DISPLAY")
    OemGroupedCard {
        OemSegmentedRow(
            title = "Speed Unit",
            subtitle = "Speedometer, speed limits, and trip distance",
            options = SpeedUnitPreference.entries,
            selected = settings.speedUnit,
            labelOf = {
                when (it) {
                    SpeedUnitPreference.KMH -> "km/h"
                    SpeedUnitPreference.MPH -> "mph"
                }
            },
            onSelect = { pref -> onUpdateSettings { it.copy(speedUnit = pref) } },
        )
        OemHairlineDivider()
        OemSegmentedRow(
            title = "Temperature Unit",
            subtitle = "Top-left status bar and weather forecast",
            options = TempUnitPreference.entries,
            selected = settings.tempUnit,
            labelOf = {
                when (it) {
                    TempUnitPreference.CELSIUS -> "°C"
                    TempUnitPreference.FAHRENHEIT -> "°F"
                }
            },
            onSelect = { pref -> onUpdateSettings { it.copy(tempUnit = pref) } },
        )
        OemHairlineDivider()
        OemSegmentedRow(
            title = "Clock Format",
            subtitle = "Applies to top-left clock and hourly forecast",
            options = ClockFormatPreference.entries,
            selected = settings.clockFormat,
            labelOf = {
                when (it) {
                    ClockFormatPreference.H12 -> "12h"
                    ClockFormatPreference.H24 -> "24h"
                }
            },
            onSelect = { pref -> onUpdateSettings { it.copy(clockFormat = pref) } },
        )
        OemHairlineDivider()
        OemSwitchRow(
            title = "Show Date with Clock",
            subtitle = "Display weekday and date alongside the clock",
            checked = settings.showDateWithClock,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDateWithClock = enabled) } },
        )
        OemHairlineDivider()
        OemSwitchRow(
            title = "Show Live Trip Stats",
            subtitle = "Compact distance, time & avg speed above the speedometer",
            checked = settings.showTripWhenIdle,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(showTripWhenIdle = enabled) } },
        )
    }

    OemSectionHeader(title = "WEATHER")
    OemGroupedCard {
        OemSwitchRow(
            title = "Show Weather",
            subtitle = "Tap the weather readout on the home screen to open the forecast",
            checked = settings.showWeather,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(showWeather = enabled) } },
        )
        if (settings.showWeather) {
            OemHairlineDivider()
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Primary Weather Source",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WeatherProvider.entries.forEach { provider ->
                        val label =
                            when (provider) {
                                WeatherProvider.LIVE_METAR_OPEN_METEO -> "Live Airport + Auto"
                                WeatherProvider.OPEN_METEO_ECMWF -> "Open-Meteo (ECMWF)"
                                WeatherProvider.MET_NORWAY -> "MET Norway"
                            }
                        OemSelectablePill(
                            label = label,
                            selected = settings.weatherProvider == provider,
                            onClick = { onUpdateSettings { it.copy(weatherProvider = provider) } },
                        )
                    }
                }
                Text(
                    text = "Live Airport uses official NOAA METAR readings with 7-day offline cache & fallback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    OemSectionHeader(title = "SPEED LIMIT & OVERSPEED")
    OemGroupedCard {
        OemSwitchRow(
            title = "Show Road Speed Limit",
            subtitle = "Display OSM speed-limit sign beside the speedometer",
            checked = settings.showSpeedLimit,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(showSpeedLimit = enabled) } },
        )
        if (settings.showSpeedLimit) {
            OemHairlineDivider()
            val bufferPct = settings.overspeedBufferUnits.coerceIn(0, MAX_OVERSPEED_BUFFER_UNITS)
            val pctOptions = listOf(0, 5, 10, 15, 20, 25, 30)
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Overspeed Highlight",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Turn speed red above limit + tolerance (e.g. +20% on a 100 road triggers above 120).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    pctOptions.forEach { pct ->
                        OemSelectablePill(
                            label = if (pct == 0) "Off" else "+$pct%",
                            selected = bufferPct == pct,
                            onClick = { onUpdateSettings { it.copy(overspeedBufferUnits = pct) } },
                        )
                    }
                }
            }
        }
    }
}

private data class DockIconRedirectOption(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val selectedPackage: String,
    val autoResolvedLabel: String,
    val onPickPackage: (String) -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.MediaDockTab(
    state: DashboardUiState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onToggleHiddenPackage: (String) -> Unit,
    onResetDock: () -> Unit,
) {
    val autoHideSec = state.settings.musicAutoHideSeconds.coerceIn(0, MAX_MUSIC_AUTO_HIDE_SECONDS)
    var autoHideSliderSec by remember(autoHideSec) { mutableIntStateOf(autoHideSec) }

    OemSectionHeader(title = "MUSIC PLAYER BEHAVIOR")
    OemGroupedCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Music Auto-Hide Delay",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Hide the music bar after playback pauses, or pick Off to keep it visible.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = formatAutoHideDelay(autoHideSliderSec),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(OemAccentPrimary.copy(alpha = 0.16f))
                            .border(1.dp, OemAccentPrimary.copy(alpha = 0.40f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MUSIC_AUTO_HIDE_PRESETS.forEach { presetSec ->
                    OemSelectablePill(
                        label = formatAutoHideDelay(presetSec),
                        selected = autoHideSec == presetSec,
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    musicAutoHideSeconds = presetSec,
                                    musicAutoHideWhenIdle = presetSec > 0,
                                )
                            }
                        },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OemStepButton(
                    icon = Lucide.Minus,
                    contentDescription = "Decrease 1s",
                    enabled = autoHideSec > 0,
                    onClick = {
                        val next = (autoHideSec - 1).coerceAtLeast(0)
                        onUpdateSettings {
                            it.copy(musicAutoHideSeconds = next, musicAutoHideWhenIdle = next > 0)
                        }
                    },
                )
                Slider(
                    value = autoHideSliderSec.toFloat(),
                    onValueChange = { raw ->
                        autoHideSliderSec = raw.roundToInt().coerceIn(0, MAX_MUSIC_AUTO_HIDE_SECONDS)
                    },
                    onValueChangeFinished = {
                        val sec = autoHideSliderSec
                        onUpdateSettings {
                            it.copy(
                                musicAutoHideSeconds = sec,
                                musicAutoHideWhenIdle = sec > 0,
                            )
                        }
                    },
                    valueRange = 0f..MAX_MUSIC_AUTO_HIDE_SECONDS.toFloat(),
                    colors = oemSliderColors(),
                    modifier = Modifier.weight(1f),
                )
                OemStepButton(
                    icon = Lucide.Plus,
                    contentDescription = "Increase 1s",
                    enabled = autoHideSec < MAX_MUSIC_AUTO_HIDE_SECONDS,
                    onClick = {
                        val next = (autoHideSec + 1).coerceAtMost(MAX_MUSIC_AUTO_HIDE_SECONDS)
                        onUpdateSettings {
                            it.copy(musicAutoHideSeconds = next, musicAutoHideWhenIdle = next > 0)
                        }
                    },
                )
            }
        }
    }

    val appsByPkg = remember(state.installedApps) { state.installedApps.associateBy { it.packageName } }
    val slotApps =
        remember(state.dockItems) {
            state.dockItems.filterIsInstance<DockItem.App>().associate { it.slot to it.app }
        }
    val redirectOptions =
        buildList {
            add(
                DockIconRedirectOption(
                    id = "music",
                    title = "Music Icon",
                    icon = Lucide.Music,
                    selectedPackage = state.settings.dockMusicPackage,
                    autoResolvedLabel = slotApps[DockAppSlot.MUSIC]?.label ?: "Auto",
                    onPickPackage = { pkg -> onUpdateSettings { it.copy(dockMusicPackage = pkg) } },
                ),
            )
            add(
                DockIconRedirectOption(
                    id = "nav",
                    title = "Navigation Icon",
                    icon = Lucide.Navigation,
                    selectedPackage = state.settings.dockNavPackage,
                    autoResolvedLabel = slotApps[DockAppSlot.NAV]?.label ?: "Auto",
                    onPickPackage = { pkg -> onUpdateSettings { it.copy(dockNavPackage = pkg) } },
                ),
            )
            add(
                DockIconRedirectOption(
                    id = "browser",
                    title = "Browser Icon",
                    icon = Lucide.Globe,
                    selectedPackage = state.settings.dockBrowserPackage,
                    autoResolvedLabel = slotApps[DockAppSlot.BROWSER]?.label ?: "Auto",
                    onPickPackage = { pkg -> onUpdateSettings { it.copy(dockBrowserPackage = pkg) } },
                ),
            )
            if (state.settings.showDockPhone) {
                add(
                    DockIconRedirectOption(
                        id = "phone",
                        title = "Phone Icon",
                        icon = Lucide.Phone,
                        selectedPackage = state.settings.dockPhonePackage,
                        autoResolvedLabel = "System Dialer",
                        onPickPackage = { pkg -> onUpdateSettings { it.copy(dockPhonePackage = pkg) } },
                    ),
                )
            }
            if (state.settings.showDockVoice) {
                add(
                    DockIconRedirectOption(
                        id = "voice",
                        title = "Voice Icon",
                        icon = Lucide.Mic,
                        selectedPackage = state.settings.dockVoicePackage,
                        autoResolvedLabel = "Voice Assistant",
                        onPickPackage = { pkg -> onUpdateSettings { it.copy(dockVoicePackage = pkg) } },
                    ),
                )
            }
            if (state.settings.showDockVideo) {
                add(
                    DockIconRedirectOption(
                        id = "video",
                        title = "Video Icon",
                        icon = Lucide.Tv,
                        selectedPackage = state.settings.dockVideoPackage,
                        autoResolvedLabel = "YouTube / Video",
                        onPickPackage = { pkg -> onUpdateSettings { it.copy(dockVideoPackage = pkg) } },
                    ),
                )
            }
            if (state.settings.showDockVehicle) {
                add(
                    DockIconRedirectOption(
                        id = "vehicle",
                        title = "Vehicle Icon",
                        icon = Lucide.Car,
                        selectedPackage = state.settings.dockVehiclePackage,
                        autoResolvedLabel = "Car Info / Settings",
                        onPickPackage = { pkg -> onUpdateSettings { it.copy(dockVehiclePackage = pkg) } },
                    ),
                )
            }
        }
    var pickingRedirectId by remember { mutableStateOf<String?>(null) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OemSectionHeader(title = "DOCK ICON REDIRECTS")
        OemPillActionButton(
            label = "Reset Dock",
            icon = Lucide.RotateCcw,
            onClick = onResetDock,
        )
    }
    OemGroupedCard {
        redirectOptions.forEachIndexed { index, option ->
            if (index > 0) OemHairlineDivider()
            val currentLabel =
                if (option.selectedPackage.isBlank()) {
                    "Auto-detect (${option.autoResolvedLabel})"
                } else {
                    appsByPkg[option.selectedPackage]?.label ?: option.selectedPackage
                }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { pickingRedirectId = option.id }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.06f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = option.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = option.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = currentLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.07f))
                            .border(1.dp, OemCardBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Change",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    OemSectionHeader(title = "OPTIONAL DOCK SHORTCUTS")
    OemGroupedCard {
        OemSwitchRow(
            title = "Phone / Dialer",
            subtitle = "Quick shortcut to Bluetooth phone dialer",
            checked = state.settings.showDockPhone,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDockPhone = enabled) } },
        )
        OemHairlineDivider()
        OemSwitchRow(
            title = "Voice Assistant",
            subtitle = "Launch voice commands with one tap",
            checked = state.settings.showDockVoice,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDockVoice = enabled) } },
        )
        OemHairlineDivider()
        OemSwitchRow(
            title = "YouTube / Video",
            subtitle = "Quick launch YouTube or installed video player",
            checked = state.settings.showDockVideo,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDockVideo = enabled) } },
        )
        OemHairlineDivider()
        OemSwitchRow(
            title = "Vehicle / Car Info",
            subtitle = "Launch OBD / car info app or system settings",
            checked = state.settings.showDockVehicle,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDockVehicle = enabled) } },
        )
    }
    Text(
        text = "Tip: Long-press and drag any dock icon on the home screen to reorder.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    val hiddenApps =
        remember(state.installedApps, state.settings.hiddenPackages) {
            state.installedApps.filter { it.packageName in state.settings.hiddenPackages }
        }
    if (hiddenApps.isNotEmpty()) {
        OemSectionHeader(title = "HIDDEN DRAWER APPS")
        OemGroupedCard {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                hiddenApps.forEach { app ->
                    FilterChip(
                        selected = true,
                        onClick = { onToggleHiddenPackage(app.packageName) },
                        label = { Text("${app.label} ✕") },
                    )
                }
            }
        }
    }

    val activeRedirect = redirectOptions.firstOrNull { it.id == pickingRedirectId }
    if (activeRedirect != null) {
        DockRedirectAppPickerDialog(
            option = activeRedirect,
            installedApps = state.installedApps,
            onDismiss = { pickingRedirectId = null },
        )
    }
}

@Composable
private fun DockRedirectAppPickerDialog(
    option: DockIconRedirectOption,
    installedApps: List<AppEntry>,
    onDismiss: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val filteredApps =
        remember(installedApps, search) {
            val trimmed = search.trim()
            if (trimmed.isEmpty()) {
                installedApps
            } else {
                installedApps.filter {
                    it.label.contains(trimmed, ignoreCase = true) ||
                        it.packageName.contains(trimmed, ignoreCase = true)
                }
            }
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose App for ${option.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (installedApps.size > 8) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        placeholder = { Text("Search apps…") },
                        leadingIcon = { Icon(imageVector = Lucide.Search, contentDescription = null) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val isAutoSelected = option.selectedPackage.isBlank()
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isAutoSelected) {
                                        OemAccentPrimary.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
                                    },
                                ).clickable {
                                    option.onPickPackage("")
                                    onDismiss()
                                }.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-detect (Default)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = option.autoResolvedLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isAutoSelected) {
                            Icon(
                                imageVector = Lucide.Check,
                                contentDescription = "Selected",
                                tint = OemAccentPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    filteredApps.forEach { app ->
                        val selected = app.packageName == option.selectedPackage
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) {
                                            OemAccentPrimary.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                                        },
                                    ).clickable {
                                        option.onPickPackage(app.packageName)
                                        onDismiss()
                                    }.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Lucide.Check,
                                    contentDescription = "Selected",
                                    tint = OemAccentPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.SystemOfflineTab(
    state: DashboardUiState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onOpenSelfAppInfo: () -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    onCacheGccCountry: (GccRegion) -> Unit,
    onUpdateAllNow: () -> Unit,
    onCancelMapCache: () -> Unit,
    onClearMapCache: () -> Unit,
    onRequestResetAll: () -> Unit,
) {
    val cache = state.cacheState
    var selectedGcc by remember { mutableStateOf(GccRegion.BAHRAIN) }
    val storageFraction =
        if (cache.maxCacheBytes > 0L) {
            (cache.stats.totalBytes.toFloat() / cache.maxCacheBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    OemSectionHeader(title = "OFFLINE MAPS & SPEED LIMITS")
    OemGroupedCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Offline Storage",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "${formatStorageSize(cache.stats.totalBytes)} / ${formatStorageSize(cache.maxCacheBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LinearProgressIndicator(
                progress = { storageFraction },
                color = OemAccentPrimary,
                trackColor = Color.White.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
            )
            Text(
                text =
                    when {
                        state.isUnmeteredWifi -> {
                            "Unmetered Wi-Fi — clock, weather, speed limits & offline maps auto-sync on connect."
                        }

                        state.settings.allowMeteredDownloads -> {
                            "Unlimited hotspot downloads enabled — updates of any size allowed."
                        }

                        state.online && state.metered -> {
                            "Mobile hotspot — updates under 500 MB auto-sync; larger batches wait for Wi-Fi."
                        }

                        else -> {
                            "Auto-syncs on Wi-Fi connect, or on mobile hotspots for updates under 500 MB."
                        }
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.lastAutoSync.syncedAtEpochMs > 0L) {
                val minsAgo = ((state.nowEpochMs - state.lastAutoSync.syncedAtEpochMs).coerceAtLeast(0L)) / 60_000L
                val ageText =
                    when {
                        minsAgo < 1L -> "Just now"
                        minsAgo < 60L -> "${minsAgo}m ago"
                        else -> "${minsAgo / 60L}h ago"
                    }
                val viaText = if (state.lastAutoSync.viaWifi) "Wi-Fi" else "Hotspot"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Lucide.Check,
                        contentDescription = null,
                        tint = Color(0xFF4ADE80),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "Last auto-sync via $viaText · $ageText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                    )
                }
            }
        }
        OemHairlineDivider()
        OemSwitchRow(
            title = "Allow Large Downloads on Hotspot",
            subtitle = "Allow automatic updates over 500 MB on metered mobile hotspots",
            checked = state.settings.allowMeteredDownloads,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(allowMeteredDownloads = enabled) } },
        )
        OemHairlineDivider()
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "GCC Countries (Map + Speed Limits)",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GccRegion.entries.forEach { region ->
                    val isCached = region.id in cache.cachedGccRegions
                    OemSelectablePill(
                        label = if (isCached) "${region.displayName} ✓" else region.displayName,
                        selected = region == selectedGcc,
                        onClick = { selectedGcc = region },
                    )
                }
            }
            Text(
                text =
                    if (cache.speedLimitsLoaded) {
                        "Offline map & road speed limits: Ready"
                    } else {
                        "Offline map & road speed limits: Select a country to download"
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            cache.speedLimitError?.let { slError ->
                Text(
                    text = slError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            cache.lastError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (cache.isCaching) {
                val targetLabel = cache.cachingLabel ?: "Map"
                if (cache.cachingSpeedLimitsPhase) {
                    LinearProgressIndicator(
                        color = OemAccentPrimary,
                        trackColor = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Downloading $targetLabel speed limits…",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = onCancelMapCache) {
                            Text(stringResource(R.string.cache_cancel))
                        }
                    }
                } else {
                    val fraction =
                        if (cache.total > 0) {
                            (cache.completed.toFloat() / cache.total.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                    val pct = (fraction * 100f).roundToInt()
                    LinearProgressIndicator(
                        progress = { fraction },
                        color = OemAccentPrimary,
                        trackColor = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Downloading $targetLabel: ${formatStorageSize(cache.bytesProcessed)} · $pct%",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = onCancelMapCache) {
                            Text(stringResource(R.string.cache_cancel))
                        }
                    }
                }
            } else {
                val nowMs = state.nowEpochMs
                val isSelectedCached = selectedGcc.id in cache.cachedGccRegions
                val freshnessMs = 5L * 24L * 60L * 60L * 1000L
                val selectedUpdatedMs = cache.regionUpdatedEpochMs[selectedGcc.id] ?: 0L
                val ageMs =
                    if (selectedUpdatedMs > 0L) {
                        (nowMs - selectedUpdatedMs).coerceAtLeast(0L)
                    } else {
                        Long.MAX_VALUE
                    }
                val speedLimitsHealthy = cache.speedLimitsLoaded && cache.speedLimitError == null
                val isFresh = isSelectedCached && speedLimitsHealthy && ageMs < freshnessMs
                val anyCachedRegionStale =
                    cache.cachedGccRegions.any { id ->
                        val ts = cache.regionUpdatedEpochMs[id] ?: 0L
                        ts <= 0L || (nowMs - ts).coerceAtLeast(0L) >= freshnessMs
                    } || !speedLimitsHealthy
                val daysRemaining = (((freshnessMs - ageMs) / (24L * 60L * 60L * 1000L)) + 1L).coerceIn(1L, 5L)

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isFresh) {
                        OutlinedButton(onClick = {}, enabled = false) {
                            Icon(imageVector = Lucide.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("${selectedGcc.displayName} Up to Date (${daysRemaining}d)")
                        }
                    } else {
                        val actionVerb = if (isSelectedCached) "Update" else "Download"
                        val actionIcon = if (isSelectedCached) Lucide.RefreshCw else Lucide.Download
                        Button(
                            onClick = { onCacheGccCountry(selectedGcc) },
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = OemAccentPrimary,
                                    contentColor = OemOnAccent,
                                ),
                        ) {
                            Icon(imageVector = actionIcon, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("$actionVerb ${selectedGcc.displayName} (~${selectedGcc.estimatedMb} MB)")
                        }
                    }
                    if (cache.cachedGccRegions.isNotEmpty() && anyCachedRegionStale) {
                        OutlinedButton(
                            onClick = onUpdateAllNow,
                            enabled = state.online && !cache.autoUpdating,
                        ) {
                            Icon(
                                imageVector = Lucide.RefreshCw,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (cache.autoUpdating) "Checking…" else "Check Updates")
                        }
                    }
                    if (cache.stats.fileCount > 0 || cache.speedLimitsLoaded) {
                        OutlinedButton(onClick = onClearMapCache) {
                            Icon(
                                imageVector = Lucide.Trash2,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.cache_clear))
                        }
                    }
                }
            }
        }
    }

    OemSectionHeader(title = "PERMISSIONS")
    OemGroupedCard {
        PermissionRow(
            icon = Lucide.MapPin,
            title = "GPS Location",
            subtitle =
                if (state.hasLocationPermission) {
                    "Live map tracking, speedometer & local weather active"
                } else {
                    "Required for GPS speedometer, live map & local weather"
                },
            granted = state.hasLocationPermission,
            actionLabel = if (state.hasLocationPermission) null else "Grant",
            onAction = onRequestLocationPermission,
        )
        OemHairlineDivider()
        PermissionRow(
            icon = Lucide.Bell,
            title = "Notification & Media Access",
            subtitle =
                if (state.music.hasListenerPermission) {
                    "Music track info & playback controls active"
                } else {
                    "Required to display now-playing music & controls"
                },
            granted = state.music.hasListenerPermission,
            actionLabel = if (state.music.hasListenerPermission) "Manage" else "Grant",
            onAction = onOpenMediaAccessSettings,
        )
        if (!state.music.hasListenerPermission) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.04f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Android 13+ sideloaded APK? Open App Info → ⋮ (top right) → Allow restricted settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                )
                OutlinedButton(onClick = onOpenSelfAppInfo) {
                    Text("App Info")
                }
            }
        }
        OemHairlineDivider()
        PermissionRow(
            icon = Lucide.House,
            title = "Default Home Launcher",
            subtitle =
                if (state.isDefaultHomeLauncher) {
                    "Butcher opens automatically when pressing Home"
                } else {
                    "Set Butcher as your car's default home screen"
                },
            granted = state.isDefaultHomeLauncher,
            actionLabel = if (state.isDefaultHomeLauncher) "Change" else "Set Default",
            onAction = onOpenHomeLauncherSettings,
        )
    }

    OemSectionHeader(title = "ABOUT & RESET")
    OemGroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "Butcher Launcher ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text =
                        "Apache 2.0 · Maps by OpenFreeMap / OpenStreetMap · " +
                            "Weather by NOAA METAR, Open-Meteo & MET Norway",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onRequestResetAll,
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
            ) {
                Icon(imageVector = Lucide.RotateCcw, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reset All")
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) OemAccentPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    if (granted) {
                        Row(
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0xFF22C55E).copy(alpha = 0.16f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Lucide.Check,
                                contentDescription = null,
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = "Active",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF4ADE80),
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (actionLabel != null) {
            if (granted) {
                OutlinedButton(onClick = onAction) {
                    Text(actionLabel)
                }
            } else {
                Button(
                    onClick = onAction,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = OemAccentPrimary,
                            contentColor = OemOnAccent,
                        ),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun OemSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun OemGroupedCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(OemCardFill)
                .border(1.dp, OemCardBorder, shape),
        content = content,
    )
}

@Composable
private fun OemHairlineDivider() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OemDivider),
    )
}

@Composable
private fun OemPillActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, OemCardBorder, RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
        )
    }
}

@Composable
private fun OemSelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingColor: Color? = null,
) {
    val shape = RoundedCornerShape(9.dp)
    Row(
        modifier =
            Modifier
                .clip(shape)
                .background(if (selected) OemAccentPrimary.copy(alpha = 0.16f) else OemChipFill)
                .border(
                    width = if (selected) 1.2.dp else 1.dp,
                    color = if (selected) OemAccentPrimary.copy(alpha = 0.72f) else OemCardBorder,
                    shape = shape,
                ).clickable(onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingColor != null) {
            Box(
                modifier =
                    Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(leadingColor)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            )
        }
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            maxLines = 1,
        )
    }
}

@Composable
private fun <T> OemSegmentedRow(
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
        Row(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E0F12))
                    .border(1.dp, OemCardBorder, RoundedCornerShape(10.dp))
                    .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isSelected) OemAccentPrimary else Color.Transparent)
                            .clickable { onSelect(option) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labelOf(option),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) OemOnAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun OemSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = OemOnAccent,
                    checkedTrackColor = OemAccentPrimary,
                    uncheckedThumbColor = Color(0xFFD4D6DC),
                    uncheckedTrackColor = Color(0xFF2A2C32),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.14f),
                ),
        )
    }
}

@Composable
private fun OemStepperSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepDelta: Float,
    formatValue: (Float) -> String,
    onValueCommit: (Float) -> Unit,
    subtitle: String = "",
    steps: Int = 0,
) {
    var sliderValue by
        remember(value) {
            mutableFloatStateOf(value.coerceIn(valueRange.start, valueRange.endInclusive))
        }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = formatValue(sliderValue),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OemStepButton(
                icon = Lucide.Minus,
                contentDescription = "Decrease $title",
                enabled = sliderValue > valueRange.start + 0.001f,
                onClick = {
                    val next = (sliderValue - stepDelta).coerceIn(valueRange.start, valueRange.endInclusive)
                    sliderValue = next
                    onValueCommit(next)
                },
            )
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it.coerceIn(valueRange.start, valueRange.endInclusive) },
                onValueChangeFinished = { onValueCommit(sliderValue) },
                valueRange = valueRange,
                steps = steps,
                colors = oemSliderColors(),
                modifier = Modifier.weight(1f),
            )
            OemStepButton(
                icon = Lucide.Plus,
                contentDescription = "Increase $title",
                enabled = sliderValue < valueRange.endInclusive - 0.001f,
                onClick = {
                    val next = (sliderValue + stepDelta).coerceIn(valueRange.start, valueRange.endInclusive)
                    sliderValue = next
                    onValueCommit(next)
                },
            )
        }
    }
}

@Composable
private fun WidgetScaleStepperRow(
    title: String,
    scale: Float,
    onScaleChange: (Float) -> Unit,
    subtitle: String = "",
) {
    OemStepperSliderRow(
        title = title,
        subtitle = subtitle,
        value = scale.coerceIn(MIN_WIDGET_SCALE, MAX_WIDGET_SCALE),
        valueRange = MIN_WIDGET_SCALE..MAX_WIDGET_SCALE,
        steps = 14,
        stepDelta = 0.05f,
        formatValue = { "${(it * 100f).roundToInt()}%" },
        onValueCommit = { raw ->
            val snapped = (raw * 20f).roundToInt() / 20f
            onScaleChange(snapped.coerceIn(MIN_WIDGET_SCALE, MAX_WIDGET_SCALE))
        },
    )
}

@Composable
private fun OemStepButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color.White.copy(alpha = if (enabled) 0.08f else 0.03f))
                .border(1.dp, OemCardBorder, RoundedCornerShape(7.dp))
                .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.92f else 0.32f),
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun oemSliderColors() =
    SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = OemAccentPrimary,
        inactiveTrackColor = Color.White.copy(alpha = 0.18f),
    )

private fun formatAutoHideDelay(seconds: Int): String =
    when {
        seconds <= 0 -> "Off"
        seconds < 60 -> "${seconds}s"
        seconds % 60 == 0 -> "${seconds / 60}m"
        else -> "${seconds / 60}m ${seconds % 60}s"
    }

private fun formatStorageSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else if (mb >= 100.0) {
        String.format(Locale.US, "%.0f MB", mb)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}
