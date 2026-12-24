package com.butcher.launcher.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.butcher.launcher.BuildConfig
import com.butcher.launcher.R
import com.butcher.launcher.core.map.GccRegion
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ClockFormatPreference
import com.butcher.launcher.core.settings.MAX_MUSIC_AUTO_HIDE_SECONDS
import com.butcher.launcher.core.settings.MAX_WIDGET_SCALE
import com.butcher.launcher.core.settings.MIN_WIDGET_SCALE
import com.butcher.launcher.core.settings.SpeedUnitPreference
import com.butcher.launcher.core.settings.TempUnitPreference
import com.butcher.launcher.core.settings.ThemeMode
import com.butcher.launcher.core.settings.WeatherProvider
import com.butcher.launcher.ui.dashboard.DashboardUiState
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Map
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsTab(
    val label: String,
    val icon: ImageVector,
) {
    APPEARANCE("Appearance", Lucide.Palette),
    CLOCK_UNITS("Clock & Units", Lucide.Globe),
    MUSIC_DOCK("Music & Dock", Lucide.Music),
    OFFLINE_MAP("Offline Map", Lucide.Map),
    SYSTEM("System", Lucide.Info),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSheet(
    state: DashboardUiState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onResetAllSettings: () -> Unit,
    onResetDock: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onCacheGccCountry: (GccRegion) -> Unit,
    onRefreshGccSpeedLimits: (GccRegion) -> Unit,
    onCacheCurrentArea: (Int) -> Unit,
    onRefreshSpeedLimits: (Int) -> Unit,
    onUpdateAllNow: () -> Unit,
    onCancelMapCache: () -> Unit,
    onClearMapCache: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Opens fully expanded on first tap so all 5 tabs and controls are immediately visible on wide screens.
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    var activeTab by remember { mutableStateOf(SettingsTab.APPEARANCE) }
    var showResetDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 860.dp,
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 420.dp, max = 560.dp)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Lucide.X, contentDescription = "Close settings")
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(
                    modifier = Modifier.width(190.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SettingsTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        },
                                    ).clickable { activeTab = tab }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint =
                                    if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color =
                                    if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                            )
                        }
                    }
                }

                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (activeTab) {
                        SettingsTab.APPEARANCE -> {
                            AppearanceTab(
                                settings = state.settings,
                                onUpdateSettings = onUpdateSettings,
                            )
                        }

                        SettingsTab.CLOCK_UNITS -> {
                            ClockUnitsTab(
                                settings = state.settings,
                                onUpdateSettings = onUpdateSettings,
                            )
                        }

                        SettingsTab.MUSIC_DOCK -> {
                            MusicDockTab(
                                state = state,
                                onUpdateSettings = onUpdateSettings,
                                onOpenMediaAccessSettings = onOpenMediaAccessSettings,
                                onResetDock = onResetDock,
                            )
                        }

                        SettingsTab.OFFLINE_MAP -> {
                            OfflineMapTab(
                                state = state,
                                onUpdateSettings = onUpdateSettings,
                                onCacheGccCountry = onCacheGccCountry,
                                onRefreshGccSpeedLimits = onRefreshGccSpeedLimits,
                                onCacheCurrentArea = onCacheCurrentArea,
                                onRefreshSpeedLimits = onRefreshSpeedLimits,
                                onUpdateAllNow = onUpdateAllNow,
                                onCancelMapCache = onCancelMapCache,
                                onClearMapCache = onClearMapCache,
                            )
                        }

                        SettingsTab.SYSTEM -> {
                            SystemTab(
                                hasLocationPermission = state.hasLocationPermission,
                                onRequestLocationPermission = onRequestLocationPermission,
                                onRequestResetAll = { showResetDialog = true },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset all settings?") },
            text = { Text("This restores default appearance, units, and map preferences.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetAllSettings()
                        showResetDialog = false
                    },
                ) {
                    Text("Reset")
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
private fun ColumnScope.AppearanceTab(
    settings: ButcherSettings,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
) {
    SettingSwitchRow(
        title = "Auto Day / Night Theme",
        subtitle = "Switch automatically between Dark and Light at local sunrise & sunset",
        checked = settings.autoDayNightTheme,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoDayNightTheme = enabled) } },
    )
    if (!settings.autoDayNightTheme) {
        SettingChoiceRow(
            title = "Theme",
            options = ThemeMode.entries,
            selected = settings.themeMode,
            labelOf = {
                when (it) {
                    ThemeMode.DARK -> "Dark"
                    ThemeMode.LIGHT -> "Light"
                    ThemeMode.SYSTEM -> "System"
                }
            },
            onSelect = { mode -> onUpdateSettings { it.copy(themeMode = mode) } },
        )
    }
    SettingSwitchRow(
        title = "Minimal Outline Dock Icons",
        subtitle = "Use sleek silver-gray vector icons instead of colorful app icons",
        checked = settings.monochromeDockIcons,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(monochromeDockIcons = enabled) } },
    )
    SettingSwitchRow(
        title = "3D Buildings",
        subtitle = "Extrude building footprints on the map",
        checked = settings.show3dBuildings,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(show3dBuildings = enabled) } },
    )
    SettingSwitchRow(
        title = "North-up Map",
        subtitle = "Lock map heading north instead of following driving direction",
        checked = settings.northUp,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(northUp = enabled) } },
    )
    Column {
        val tiltSliderState =
            rememberSliderState(
                value = settings.mapTiltDeg,
                steps = 11,
                trackRange = 0f..60f,
            )
        LaunchedEffect(settings.mapTiltDeg) {
            if (tiltSliderState.value != settings.mapTiltDeg) {
                tiltSliderState.value = settings.mapTiltDeg
            }
        }
        Text(
            text = "Map Tilt: ${tiltSliderState.value.roundToInt()}°",
            style = MaterialTheme.typography.titleSmall,
        )
        Slider(
            state = tiltSliderState,
            onValueChange = { deg -> tiltSliderState.value = deg },
            onValueChangeFinished = {
                val deg = tiltSliderState.value
                onUpdateSettings { it.copy(mapTiltDeg = deg) }
            },
        )
    }
    Column {
        val zoomSliderState =
            rememberSliderState(
                value = settings.mapZoom,
                steps = 9,
                trackRange = 13f..18f,
            )
        LaunchedEffect(settings.mapZoom) {
            if (zoomSliderState.value != settings.mapZoom) {
                zoomSliderState.value = settings.mapZoom
            }
        }
        Text(
            text = String.format(Locale.US, "Default Zoom: %.1f", zoomSliderState.value),
            style = MaterialTheme.typography.titleSmall,
        )
        Slider(
            state = zoomSliderState,
            onValueChange = { z -> zoomSliderState.value = z },
            onValueChangeFinished = {
                val z = zoomSliderState.value
                onUpdateSettings { it.copy(mapZoom = z) }
            },
        )
    }
    Text(
        text = "Widget Sizes",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    WidgetScaleSlider(
        label = "Clock, Date & Weather",
        scale = settings.statusBarScale,
        onScaleChange = { s -> onUpdateSettings { it.copy(statusBarScale = s) } },
    )
    WidgetScaleSlider(
        label = "Speedometer",
        scale = settings.speedometerScale,
        onScaleChange = { s -> onUpdateSettings { it.copy(speedometerScale = s) } },
    )
    WidgetScaleSlider(
        label = "Dock",
        scale = settings.dockScale,
        onScaleChange = { s -> onUpdateSettings { it.copy(dockScale = s) } },
    )
    WidgetScaleSlider(
        label = "Music Player",
        scale = settings.musicScale,
        onScaleChange = { s -> onUpdateSettings { it.copy(musicScale = s) } },
    )
    WidgetScaleSlider(
        label = "Map Controls",
        scale = settings.mapControlsScale,
        onScaleChange = { s -> onUpdateSettings { it.copy(mapControlsScale = s) } },
    )
    OutlinedButton(
        onClick = {
            onUpdateSettings {
                it.copy(
                    statusBarScale = 1.0f,
                    speedometerScale = 1.0f,
                    dockScale = 1.0f,
                    musicScale = 1.0f,
                    mapControlsScale = 1.0f,
                )
            }
        },
    ) {
        Icon(imageVector = Lucide.RotateCcw, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Reset Widget Sizes")
    }
}

@Composable
private fun ColumnScope.ClockUnitsTab(
    settings: ButcherSettings,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
) {
    SettingChoiceRow(
        title = "Speed Unit",
        options = SpeedUnitPreference.entries,
        selected = settings.speedUnit,
        labelOf = {
            when (it) {
                SpeedUnitPreference.AUTO -> "Auto"
                SpeedUnitPreference.KMH -> "km/h"
                SpeedUnitPreference.MPH -> "mph"
            }
        },
        onSelect = { pref -> onUpdateSettings { it.copy(speedUnit = pref) } },
    )
    SettingChoiceRow(
        title = "Temperature Unit",
        options = TempUnitPreference.entries,
        selected = settings.tempUnit,
        labelOf = {
            when (it) {
                TempUnitPreference.AUTO -> "Auto"
                TempUnitPreference.CELSIUS -> "°C"
                TempUnitPreference.FAHRENHEIT -> "°F"
            }
        },
        onSelect = { pref -> onUpdateSettings { it.copy(tempUnit = pref) } },
    )
    SettingChoiceRow(
        title = "Clock Format",
        options = ClockFormatPreference.entries,
        selected = settings.clockFormat,
        labelOf = {
            when (it) {
                ClockFormatPreference.AUTO -> "System"
                ClockFormatPreference.H12 -> "12h"
                ClockFormatPreference.H24 -> "24h"
            }
        },
        onSelect = { pref -> onUpdateSettings { it.copy(clockFormat = pref) } },
    )
    SettingSwitchRow(
        title = "Show Date with Clock",
        subtitle = "Display weekday and date alongside the clock",
        checked = settings.showDateWithClock,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDateWithClock = enabled) } },
    )
    SettingSwitchRow(
        title = "Show Weather",
        subtitle = "Cached offline for 7 days, auto-updates when stale",
        checked = settings.showWeather,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(showWeather = enabled) } },
    )
    if (settings.showWeather) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SettingChoiceRow(
                title = "Primary Weather Source",
                options = WeatherProvider.entries,
                selected = settings.weatherProvider,
                labelOf = {
                    when (it) {
                        WeatherProvider.OPEN_METEO_ECMWF -> "Open-Meteo (ECMWF)"
                        WeatherProvider.MET_NORWAY -> "MET Norway"
                    }
                },
                onSelect = { provider -> onUpdateSettings { it.copy(weatherProvider = provider) } },
            )
            Text(
                text = "Falls back automatically to the other source if unavailable; keeps cache if network drops.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    SettingSwitchRow(
        title = "Show Road Speed Limit",
        subtitle = "Display OSM speed-limit sign beside the speedometer",
        checked = settings.showSpeedLimit,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(showSpeedLimit = enabled) } },
    )
}

@Composable
private fun ColumnScope.MusicDockTab(
    state: DashboardUiState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onResetDock: () -> Unit,
) {
    val autoHideSec = state.settings.musicAutoHideSeconds.coerceIn(0, MAX_MUSIC_AUTO_HIDE_SECONDS)
    val autoHideSliderState =
        rememberSliderState(
            value = autoHideSec.toFloat(),
            steps = MAX_MUSIC_AUTO_HIDE_SECONDS - 1,
            trackRange = 0f..MAX_MUSIC_AUTO_HIDE_SECONDS.toFloat(),
        )
    LaunchedEffect(autoHideSec) {
        val target = autoHideSec.toFloat()
        if (autoHideSliderState.value != target) {
            autoHideSliderState.value = target
        }
    }
    Column {
        val displaySec = autoHideSliderState.value.roundToInt().coerceIn(0, MAX_MUSIC_AUTO_HIDE_SECONDS)
        Text(
            text = "Music Auto-Hide Delay: ${formatAutoHideDelay(displaySec)}",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = "Slide to Off (0s) to keep the music bar always visible, or pick any 1-second delay.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            state = autoHideSliderState,
            onValueChange = { raw -> autoHideSliderState.value = raw },
            onValueChangeFinished = {
                val sec = autoHideSliderState.value.roundToInt().coerceIn(0, MAX_MUSIC_AUTO_HIDE_SECONDS)
                onUpdateSettings {
                    it.copy(
                        musicAutoHideSeconds = sec,
                        musicAutoHideWhenIdle = sec > 0,
                    )
                }
            },
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Media Notification Access", style = MaterialTheme.typography.titleSmall)
            Text(
                text = if (state.music.hasListenerPermission) "Granted" else "Required to show track & controls",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onOpenMediaAccessSettings) {
            Text(if (state.music.hasListenerPermission) "Manage" else "Grant")
        }
    }
    OutlinedButton(onClick = onResetDock) {
        Icon(imageVector = Lucide.RotateCcw, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Reset Dock Apps to Defaults")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.OfflineMapTab(
    state: DashboardUiState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onCacheGccCountry: (GccRegion) -> Unit,
    onRefreshGccSpeedLimits: (GccRegion) -> Unit,
    onCacheCurrentArea: (Int) -> Unit,
    onRefreshSpeedLimits: (Int) -> Unit,
    onUpdateAllNow: () -> Unit,
    onCancelMapCache: () -> Unit,
    onClearMapCache: () -> Unit,
) {
    val cache = state.cacheState
    var selectedGcc by remember { mutableStateOf(GccRegion.BAHRAIN) }

    // 1. Offline Cache Storage Bar
    val usedMb = cache.stats.totalBytes / (1024.0 * 1024.0)
    val maxMb = cache.maxCacheBytes / (1024.0 * 1024.0)
    val storageFraction =
        if (cache.maxCacheBytes > 0L) {
            (cache.stats.totalBytes.toFloat() / cache.maxCacheBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    val filesText = pluralStringResource(R.plurals.cache_file_count, cache.stats.fileCount, cache.stats.fileCount)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Offline Storage",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = String.format(Locale.US, "%.1f / %.0f MB (%s)", usedMb, maxMb, filesText),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { storageFraction },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text =
                if (state.online && state.metered) {
                    "Metered hotspot detected — heavy background updates paused to save data."
                } else {
                    "Auto-updates on Wi-Fi only when stale; skips heavy downloads on mobile hotspots."
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    // 2. GCC Countries (Bahrain first — separate Map & Speed Limit caching)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "GCC Countries (Map & Speed Limits)",
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GccRegion.entries.forEach { region ->
                val isCached = region.id in cache.cachedGccRegions
                FilterChip(
                    selected = region == selectedGcc,
                    onClick = { selectedGcc = region },
                    label = {
                        Text(if (isCached) "${region.displayName} ✓" else region.displayName)
                    },
                )
            }
        }
        if (!cache.isCaching) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { onCacheGccCountry(selectedGcc) }) {
                    Icon(imageVector = Lucide.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Cache ${selectedGcc.displayName} Map")
                }
                OutlinedButton(
                    onClick = { onRefreshGccSpeedLimits(selectedGcc) },
                    enabled = !cache.speedLimitRefreshing,
                ) {
                    Icon(imageVector = Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("${selectedGcc.displayName} Speed Limits")
                }
            }
        }
    }

    // 3. Current Area Radius
    val radiusOptions = listOf(25, 50, 100)
    SettingChoiceRow(
        title = "Current Area Cache Radius",
        options = radiusOptions,
        selected = state.settings.cacheRadiusKm,
        labelOf = { "$it km" },
        onSelect = { km -> onUpdateSettings { it.copy(cacheRadiusKm = km) } },
    )

    Text(
        text =
            when {
                cache.speedLimitRefreshing -> "Road speed limits: Updating…"
                cache.speedLimitsLoaded -> "Road speed limits: Ready offline"
                else -> "Road speed limits: Not cached yet"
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
        val fraction =
            if (cache.total > 0) {
                (cache.completed.toFloat() / cache.total.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val targetLabel = cache.cachingLabel ?: "Map"
            Text(
                text = "Downloading $targetLabel: ${cache.completed} / ${cache.total}",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = onCancelMapCache) {
                Text(stringResource(R.string.cache_cancel))
            }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { onCacheCurrentArea(state.settings.cacheRadiusKm) },
                enabled = state.location != null,
            ) {
                Icon(imageVector = Lucide.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.cache_current_area, state.settings.cacheRadiusKm))
            }
            OutlinedButton(onClick = { onRefreshSpeedLimits(state.settings.cacheRadiusKm) }) {
                Icon(imageVector = Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Local Speed Limits")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onUpdateAllNow,
                enabled = state.online && !cache.autoUpdating,
            ) {
                Icon(imageVector = Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (cache.autoUpdating) "Updating…" else "Update All Now")
            }
            if (cache.stats.fileCount > 0 || cache.speedLimitsLoaded) {
                OutlinedButton(onClick = onClearMapCache) {
                    Icon(imageVector = Lucide.Trash2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.cache_clear))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SystemTab(
    hasLocationPermission: Boolean,
    onRequestLocationPermission: () -> Unit,
    onRequestResetAll: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Location Permission", style = MaterialTheme.typography.titleSmall)
            Text(
                text = if (hasLocationPermission) "Granted" else "Needed for GPS speedometer & live map",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!hasLocationPermission) {
            Button(onClick = onRequestLocationPermission) {
                Text("Grant")
            }
        }
    }
    OutlinedButton(
        onClick = {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Exception) {
                // Device does not expose ACTION_HOME_SETTINGS.
            }
        },
    ) {
        Text("Set as Default Home Launcher")
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Butcher Launcher ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text =
                "Apache 2.0 · Maps by OpenFreeMap / OpenStreetMap · " +
                    "Weather by Open-Meteo (ECMWF) & MET Norway (see NOTICE for credits)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    OutlinedButton(onClick = onRequestResetAll) {
        Icon(imageVector = Lucide.RotateCcw, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Reset All Settings")
    }
}

@Composable
private fun <T> SettingChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(labelOf(option)) },
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun WidgetScaleSlider(
    label: String,
    scale: Float,
    onScaleChange: (Float) -> Unit,
) {
    val clamped = scale.coerceIn(MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
    val sliderState =
        rememberSliderState(
            value = clamped,
            steps = 14,
            trackRange = MIN_WIDGET_SCALE..MAX_WIDGET_SCALE,
        )
    LaunchedEffect(clamped) {
        if (sliderState.value != clamped) {
            sliderState.value = clamped
        }
    }
    val percent = (((sliderState.value * 20f).roundToInt() / 20f) * 100f).roundToInt()
    Column {
        Text(
            text = "$label: $percent%",
            style = MaterialTheme.typography.titleSmall,
        )
        Slider(
            state = sliderState,
            onValueChange = { raw -> sliderState.value = raw },
            onValueChangeFinished = {
                val snapped = (sliderState.value * 20f).roundToInt() / 20f
                onScaleChange(snapped.coerceIn(MIN_WIDGET_SCALE, MAX_WIDGET_SCALE))
            },
        )
    }
}

private fun formatAutoHideDelay(seconds: Int): String =
    when {
        seconds <= 0 -> "Off"
        seconds < 60 -> "${seconds}s"
        seconds % 60 == 0 -> "${seconds / 60}m"
        else -> "${seconds / 60}m ${seconds % 60}s"
    }
