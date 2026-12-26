package com.butcher.launcher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.butcher.launcher.BuildConfig
import com.butcher.launcher.R
import com.butcher.launcher.core.apps.DockItem
import com.butcher.launcher.core.map.GccRegion
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ClockFormatPreference
import com.butcher.launcher.core.settings.MAX_MUSIC_AUTO_HIDE_SECONDS
import com.butcher.launcher.core.settings.MAX_OVERSPEED_BUFFER_UNITS
import com.butcher.launcher.core.settings.MAX_WIDGET_SCALE
import com.butcher.launcher.core.settings.MIN_WIDGET_SCALE
import com.butcher.launcher.core.settings.MusicCardStyle
import com.butcher.launcher.core.settings.SpeedUnitPreference
import com.butcher.launcher.core.settings.TempUnitPreference
import com.butcher.launcher.core.settings.ThemePreset
import com.butcher.launcher.core.settings.WeatherProvider
import com.butcher.launcher.ui.dashboard.DashboardUiState
import com.butcher.launcher.ui.theme.themeSpecFor
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Compass
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Map
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import java.util.Locale
import kotlin.math.roundToInt

private val MUSIC_AUTO_HIDE_PRESETS = listOf(0, 15, 30, 60, 120)

private enum class SettingsTab(
    val label: String,
    val icon: ImageVector,
) {
    THEMES("Colors", Lucide.Palette),
    DISPLAY_MAP("Display & Map", Lucide.Compass),
    CLOCK_UNITS("Clock & Units", Lucide.Globe),
    MUSIC_DOCK("Music & Dock", Lucide.Music),
    OFFLINE_MAP("Offline Map", Lucide.Map),
    PERMISSIONS("Permissions", Lucide.Shield),
    SYSTEM("System", Lucide.Info),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSheet(
    state: DashboardUiState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onResetAllSettings: () -> Unit,
    onToggleDockPin: (String) -> Unit,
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
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    var activeTab by remember { mutableStateOf(SettingsTab.THEMES) }
    val tabContentScroll = rememberScrollState()
    LaunchedEffect(activeTab) { tabContentScroll.scrollTo(0) }
    var showResetDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 880.dp,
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
                    modifier =
                        Modifier
                            .width(190.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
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
                            .verticalScroll(tabContentScroll),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (activeTab) {
                        SettingsTab.THEMES -> {
                            ThemesTab(
                                settings = state.settings,
                                onUpdateSettings = onUpdateSettings,
                            )
                        }

                        SettingsTab.DISPLAY_MAP -> {
                            DisplayMapTab(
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
                                onToggleDockPin = onToggleDockPin,
                                onToggleHiddenPackage = onToggleHiddenPackage,
                                onResetDock = onResetDock,
                            )
                        }

                        SettingsTab.OFFLINE_MAP -> {
                            OfflineMapTab(
                                state = state,
                                onUpdateSettings = onUpdateSettings,
                                onCacheGccCountry = onCacheGccCountry,
                                onUpdateAllNow = onUpdateAllNow,
                                onCancelMapCache = onCancelMapCache,
                                onClearMapCache = onClearMapCache,
                            )
                        }

                        SettingsTab.PERMISSIONS -> {
                            PermissionsTab(
                                hasLocationPermission = state.hasLocationPermission,
                                hasMediaPermission = state.music.hasListenerPermission,
                                isDefaultHomeLauncher = state.isDefaultHomeLauncher,
                                onRequestLocationPermission = onRequestLocationPermission,
                                onOpenMediaAccessSettings = onOpenMediaAccessSettings,
                                onOpenSelfAppInfo = onOpenSelfAppInfo,
                                onOpenHomeLauncherSettings = onOpenHomeLauncherSettings,
                            )
                        }

                        SettingsTab.SYSTEM -> {
                            SystemTab(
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
            text = { Text("This restores default colors, units, and map preferences.") },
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
private fun ColumnScope.ThemesTab(
    settings: ButcherSettings,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
) {
    SettingSwitchRow(
        title = "Auto Day / Night Presets",
        subtitle = "Switch automatically between your chosen Day & Night presets at sunrise & sunset",
        checked = settings.autoDayNightTheme,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoDayNightTheme = enabled) } },
    )

    if (!settings.autoDayNightTheme) {
        PresetSwatchSection(
            title = "Color Presets",
            subtitle = "Styles the map roads, water, chevron, and frosted glass HUD together.",
            selected = settings.themePreset,
            onSelect = { preset -> onUpdateSettings { it.copy(themePreset = preset) } },
        )
    } else {
        PresetSwatchSection(
            title = "Day Preset",
            subtitle = "Active from sunrise to sunset.",
            selected = settings.dayThemePreset,
            onSelect = { preset -> onUpdateSettings { it.copy(dayThemePreset = preset) } },
        )
        PresetSwatchSection(
            title = "Night Preset",
            subtitle = "Active from sunset to sunrise.",
            selected = settings.nightThemePreset,
            onSelect = { preset -> onUpdateSettings { it.copy(nightThemePreset = preset) } },
        )
    }
    GlassCustomizerSection(settings = settings, onUpdateSettings = onUpdateSettings)
    MapColorsSection(settings = settings, onUpdateSettings = onUpdateSettings)
}

private data class MapColorSwatch(
    val label: String,
    val hex: String,
)

private val ROAD_SWATCHES =
    listOf(
        MapColorSwatch("Silver", "#B8C2D1"),
        MapColorSwatch("Slate", "#334155"),
        MapColorSwatch("Dim Blue", "#1E3A5F"),
        MapColorSwatch("Steel", "#475569"),
        MapColorSwatch("Cyan", "#22D3EE"),
        MapColorSwatch("Blue", "#3B82F6"),
        MapColorSwatch("Teal", "#164E63"),
        MapColorSwatch("Amber", "#F59E0B"),
        MapColorSwatch("Red", "#EF4444"),
        MapColorSwatch("Emerald", "#10B981"),
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapColorsSection(
    settings: ButcherSettings,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
) {
    val hasOverrides =
        settings.mapVehicleColorHex.isNotBlank() ||
            settings.mapRoadMajorColorHex.isNotBlank() ||
            settings.mapRoadMinorColorHex.isNotBlank() ||
            settings.mapBackgroundColorHex.isNotBlank() ||
            settings.mapWaterColorHex.isNotBlank() ||
            settings.mapBuildingColorHex.isNotBlank()
    val isFemtoPreset =
        settings.mapBackgroundColorHex.equals("#14161A", ignoreCase = true) &&
            settings.mapWaterColorHex.equals("#112840", ignoreCase = true) &&
            settings.mapRoadMajorColorHex.equals("#B8C2D1", ignoreCase = true) &&
            settings.mapRoadMinorColorHex.equals("#2A303A", ignoreCase = true) &&
            settings.mapBuildingColorHex.equals("#2E3238", ignoreCase = true) &&
            settings.mapVehicleColorHex.equals("#F8FAFC", ignoreCase = true)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f))
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Map Colors",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Override individual map layers or keep Default to follow your theme preset.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilterChip(
                selected = isFemtoPreset,
                onClick = {
                    onUpdateSettings {
                        it.copy(
                            mapBackgroundColorHex = "#14161A",
                            mapWaterColorHex = "#112840",
                            mapRoadMajorColorHex = "#B8C2D1",
                            mapRoadMinorColorHex = "#2A303A",
                            mapBuildingColorHex = "#2E3238",
                            mapVehicleColorHex = "#F8FAFC",
                        )
                    }
                },
                label = { Text("Femto") },
            )
        }

        MapColorSwatchRow(
            title = "Vehicle Icon",
            selectedHex = settings.mapVehicleColorHex,
            swatches =
                listOf(
                    MapColorSwatch("White", "#F8FAFC"),
                    MapColorSwatch("Cyan", "#22D3EE"),
                    MapColorSwatch("Blue", "#3B82F6"),
                    MapColorSwatch("Red", "#EF4444"),
                    MapColorSwatch("Amber", "#F59E0B"),
                    MapColorSwatch("Green", "#22C55E"),
                ),
            onSelect = { hex -> onUpdateSettings { it.copy(mapVehicleColorHex = hex) } },
        )
        MapColorSwatchRow(
            title = "Main Roads / Highways",
            selectedHex = settings.mapRoadMajorColorHex,
            swatches = ROAD_SWATCHES,
            onSelect = { hex -> onUpdateSettings { it.copy(mapRoadMajorColorHex = hex) } },
        )
        MapColorSwatchRow(
            title = "Local Streets",
            selectedHex = settings.mapRoadMinorColorHex,
            swatches = ROAD_SWATCHES,
            onSelect = { hex -> onUpdateSettings { it.copy(mapRoadMinorColorHex = hex) } },
        )
        MapColorSwatchRow(
            title = "Map Base / Land",
            selectedHex = settings.mapBackgroundColorHex,
            swatches =
                listOf(
                    MapColorSwatch("Obsidian", "#0B0D10"),
                    MapColorSwatch("Charcoal", "#12151A"),
                    MapColorSwatch("Navy", "#0C1320"),
                    MapColorSwatch("Graphite", "#181A1E"),
                    MapColorSwatch("Midnight", "#05070A"),
                ),
            onSelect = { hex -> onUpdateSettings { it.copy(mapBackgroundColorHex = hex) } },
        )
        MapColorSwatchRow(
            title = "Water",
            selectedHex = settings.mapWaterColorHex,
            swatches =
                listOf(
                    MapColorSwatch("Navy", "#112840"),
                    MapColorSwatch("Deep Sea", "#0B1A2B"),
                    MapColorSwatch("Teal", "#0E3B43"),
                    MapColorSwatch("Slate", "#1B365D"),
                    MapColorSwatch("Black", "#090B0E"),
                ),
            onSelect = { hex -> onUpdateSettings { it.copy(mapWaterColorHex = hex) } },
        )
        MapColorSwatchRow(
            title = "3D Buildings",
            selectedHex = settings.mapBuildingColorHex,
            swatches =
                listOf(
                    MapColorSwatch("Steel", "#2E3238"),
                    MapColorSwatch("Charcoal", "#1E2228"),
                    MapColorSwatch("Blue", "#253042"),
                    MapColorSwatch("Slate", "#3B4252"),
                    MapColorSwatch("Stone", "#3A3532"),
                ),
            onSelect = { hex -> onUpdateSettings { it.copy(mapBuildingColorHex = hex) } },
        )

        if (hasOverrides) {
            OutlinedButton(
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
            ) {
                Icon(
                    imageVector = Lucide.RotateCcw,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reset Map Colors")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapColorSwatchRow(
    title: String,
    selectedHex: String,
    swatches: List<MapColorSwatch>,
    onSelect: (String) -> Unit,
) {
    val isKnownSwatch = swatches.any { selectedHex.equals(it.hex, ignoreCase = true) }
    val isCustomActive = selectedHex.isNotBlank() && !isKnownSwatch
    var showCustomInput by remember { mutableStateOf(false) }
    var hexDraft by remember(selectedHex) { mutableStateOf(selectedHex.ifBlank { "#" }) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedHex.isBlank() && !showCustomInput,
                onClick = {
                    showCustomInput = false
                    onSelect("")
                },
                label = { Text("Default") },
            )
            swatches.forEach { swatch ->
                FilterChip(
                    selected = selectedHex.equals(swatch.hex, ignoreCase = true) && !showCustomInput,
                    onClick = {
                        showCustomInput = false
                        onSelect(swatch.hex)
                    },
                    label = { Text(swatch.label) },
                )
            }
            FilterChip(
                selected = showCustomInput || isCustomActive,
                onClick = { showCustomInput = !showCustomInput },
                label = { Text(if (isCustomActive) "Custom ($selectedHex)" else "Custom") },
            )
        }
        if (showCustomInput) {
            val normalized = hexDraft.trim().let { if (it.startsWith("#")) it else "#$it" }
            val isValidHex = normalized.matches(Regex("^#[0-9a-fA-F]{6}$"))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = hexDraft,
                    onValueChange = { hexDraft = it.take(7) },
                    singleLine = true,
                    placeholder = { Text("#RRGGBB") },
                    isError = hexDraft.length > 1 && !isValidHex,
                    modifier = Modifier.width(140.dp),
                )
                OutlinedButton(
                    onClick = {
                        onSelect(normalized.uppercase())
                        showCustomInput = false
                    },
                    enabled = isValidHex,
                ) {
                    Text("Apply")
                }
            }
        }
    }
}

@Composable
private fun PresetSwatchSection(
    title: String,
    subtitle: String,
    selected: ThemePreset,
    onSelect: (ThemePreset) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val rows = ThemePreset.entries.chunked(2)
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { preset ->
                    ThemePresetCard(
                        preset = preset,
                        selected = selected == preset,
                        onClick = { onSelect(preset) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ThemePresetCard(
    preset: ThemePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = themeSpecFor(preset)
    val borderColor =
        if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        }
    val bgColor =
        if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
        }
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(14.dp))
                .background(bgColor)
                .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Mini swatch: map bg + road accent stripe + glass dot
        Box(
            modifier =
                Modifier
                    .size(width = 40.dp, height = 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(spec.swatchMapBg)
                    .border(1.dp, spec.glassHairline, RoundedCornerShape(8.dp)),
        ) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(spec.swatchRoad),
            )
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(spec.accent),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = preset.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
            Text(
                text = preset.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Icon(
                imageVector = Lucide.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ColumnScope.DisplayMapTab(
    settings: ButcherSettings,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
) {
    SettingSwitchRow(
        title = "Minimal Outline Dock Icons",
        subtitle = "Use sleek monochrome vector icons instead of colorful app icons",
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
        text = "UI & Widget Sizes",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        text = "Scale the entire dashboard together, or fine-tune individual widgets below.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    WidgetScaleSlider(
        label = "Overall UI Scale (All Elements)",
        scale = settings.overallUiScale,
        onScaleChange = { s -> onUpdateSettings { it.copy(overallUiScale = s) } },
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
                    overallUiScale = 1.0f,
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

@OptIn(ExperimentalLayoutApi::class)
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
        subtitle = "Cached offline for 7 days; tap weather pill for 5-day forecast",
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
                        WeatherProvider.LIVE_METAR_OPEN_METEO -> "Live Airport + ECMWF"
                        WeatherProvider.OPEN_METEO_ECMWF -> "Open-Meteo"
                        WeatherProvider.MET_NORWAY -> "MET Norway"
                    }
                },
                onSelect = { provider -> onUpdateSettings { it.copy(weatherProvider = provider) } },
            )
            Text(
                text = "Live Airport uses official NOAA METAR readings with 7-day ECMWF offline cache & auto-fallback.",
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
    if (settings.showSpeedLimit) {
        val currentPct = settings.overspeedBufferUnits
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = "Overspeed Highlight", style = MaterialTheme.typography.titleSmall)
            Text(
                text =
                    "Turn speed red above limit + tolerance " +
                        "(e.g. +20% on a 100 road triggers above 120).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 5, 10, 15, 20, 25, 30).forEach { pct ->
                    FilterChip(
                        selected = currentPct == pct,
                        onClick = { onUpdateSettings { it.copy(overspeedBufferUnits = pct) } },
                        label = { Text(if (pct == 0) "Off" else "+$pct%") },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.MusicDockTab(
    state: DashboardUiState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onToggleDockPin: (String) -> Unit,
    onToggleHiddenPackage: (String) -> Unit,
    onResetDock: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f))
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Music Player Style",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = state.settings.musicCardStyle.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MusicCardStyle.entries.forEach { style ->
                FilterChip(
                    selected = state.settings.musicCardStyle == style,
                    onClick = { onUpdateSettings { it.copy(musicCardStyle = style) } },
                    label = { Text(style.displayName) },
                )
            }
        }
    }
    SettingSwitchRow(
        title = "Speedometer on Right",
        subtitle = "Move the speedometer (and optional trip strip) above the bottom-right dock",
        checked = state.settings.speedometerOnRight,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(speedometerOnRight = enabled) } },
    )
    val autoHideSec = state.settings.musicAutoHideSeconds.coerceIn(0, MAX_MUSIC_AUTO_HIDE_SECONDS)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f))
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Music Auto-Hide Delay",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Hide the music bar after playback pauses, or pick Off to keep it visible.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = formatAutoHideDelay(autoHideSec),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MUSIC_AUTO_HIDE_PRESETS.forEach { presetSec ->
                FilterChip(
                    selected = autoHideSec == presetSec,
                    onClick = {
                        onUpdateSettings {
                            it.copy(
                                musicAutoHideSeconds = presetSec,
                                musicAutoHideWhenIdle = presetSec > 0,
                            )
                        }
                    },
                    label = { Text(formatAutoHideDelay(presetSec)) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(
                onClick = {
                    val next = (autoHideSec - 1).coerceAtLeast(0)
                    onUpdateSettings {
                        it.copy(musicAutoHideSeconds = next, musicAutoHideWhenIdle = next > 0)
                    }
                },
                enabled = autoHideSec > 0,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(imageVector = Lucide.Minus, contentDescription = "Decrease 1s", modifier = Modifier.size(15.dp))
            }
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
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(
                onClick = {
                    val next = (autoHideSec + 1).coerceAtMost(MAX_MUSIC_AUTO_HIDE_SECONDS)
                    onUpdateSettings {
                        it.copy(musicAutoHideSeconds = next, musicAutoHideWhenIdle = next > 0)
                    }
                },
                enabled = autoHideSec < MAX_MUSIC_AUTO_HIDE_SECONDS,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(imageVector = Lucide.Plus, contentDescription = "Increase 1s", modifier = Modifier.size(15.dp))
            }
        }
    }

    SettingSwitchRow(
        title = "Show Live Trip Stats",
        subtitle = "Show compact distance, time & avg speed above the speedometer. Tap to open full trip stats.",
        checked = state.settings.showTripWhenIdle,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(showTripWhenIdle = enabled) } },
    )

    val pinnedDockApps =
        remember(state.dockItems) {
            state.dockItems.filterIsInstance<DockItem.App>().map { it.app }
        }
    val pinnedPackageSet =
        remember(pinnedDockApps) {
            pinnedDockApps.map { it.packageName }.toSet()
        }
    val availableToAdd =
        remember(state.installedApps, pinnedPackageSet) {
            state.installedApps
                .filter { it.packageName !in pinnedPackageSet }
                .sortedBy { it.label.lowercase(Locale.US) }
        }
    var showAddAppsPicker by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Dock Apps (${pinnedDockApps.size} / 8)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Tap an app below to remove it from the dock, or add any installed app in the same place.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (pinnedDockApps.isEmpty()) {
            Text(
                text = "No apps on dock yet — tap Add App below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                pinnedDockApps.forEach { app ->
                    FilterChip(
                        selected = true,
                        onClick = { onToggleDockPin(app.packageName) },
                        label = { Text("${app.label} ✕") },
                    )
                }
            }
        }
        if (availableToAdd.isNotEmpty()) {
            OutlinedButton(onClick = { showAddAppsPicker = !showAddAppsPicker }) {
                Icon(
                    imageVector = if (showAddAppsPicker) Lucide.Minus else Lucide.Plus,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (showAddAppsPicker) "Hide App Picker" else "Add App to Dock")
            }
            if (showAddAppsPicker) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    availableToAdd.forEach { app ->
                        FilterChip(
                            selected = false,
                            onClick = { onToggleDockPin(app.packageName) },
                            label = { Text("+ ${app.label}") },
                        )
                    }
                }
            }
        }
    }

    Text(
        text = "Optional Dock Shortcuts",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        text = "Hold and drag any dock icon (including Apps & Settings) on the home screen to reorder.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SettingSwitchRow(
        title = "Phone / Dialer",
        subtitle = "Quick shortcut to Bluetooth phone dialer",
        checked = state.settings.showDockPhone,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDockPhone = enabled) } },
    )
    SettingSwitchRow(
        title = "Voice Assistant",
        subtitle = "Launch voice commands with one tap",
        checked = state.settings.showDockVoice,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDockVoice = enabled) } },
    )
    SettingSwitchRow(
        title = "YouTube / Video",
        subtitle = "Quick launch YouTube or installed video player",
        checked = state.settings.showDockVideo,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDockVideo = enabled) } },
    )
    SettingSwitchRow(
        title = "Vehicle / Car Info",
        subtitle = "Launch OBD / car info app or system settings",
        checked = state.settings.showDockVehicle,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(showDockVehicle = enabled) } },
    )

    val hiddenApps =
        remember(state.installedApps, state.settings.hiddenPackages) {
            state.installedApps.filter { it.packageName in state.settings.hiddenPackages }
        }
    if (hiddenApps.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Hidden Drawer Apps (tap to unhide)",
                style = MaterialTheme.typography.titleSmall,
            )
            FlowRow(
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

    OutlinedButton(onClick = onResetDock) {
        Icon(imageVector = Lucide.RotateCcw, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Reset Dock Order & Defaults")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.OfflineMapTab(
    state: DashboardUiState,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onCacheGccCountry: (GccRegion) -> Unit,
    onUpdateAllNow: () -> Unit,
    onCancelMapCache: () -> Unit,
    onClearMapCache: () -> Unit,
) {
    val cache = state.cacheState
    var selectedGcc by remember { mutableStateOf(GccRegion.BAHRAIN) }

    val storageFraction =
        if (cache.maxCacheBytes > 0L) {
            (cache.stats.totalBytes.toFloat() / cache.maxCacheBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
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
                text = "${formatStorageSize(cache.stats.totalBytes)} / ${formatStorageSize(cache.maxCacheBytes)}",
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
                when {
                    state.settings.allowMeteredDownloads -> {
                        "Mobile hotspot downloads enabled — map & speed-limit updates allowed on metered connections."
                    }

                    state.online && state.metered -> {
                        "Metered hotspot detected — heavy background updates paused to save data."
                    }

                    else -> {
                        "Auto-updates on Wi-Fi only when stale; enable the toggle below to update over a phone hotspot."
                    }
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    SettingSwitchRow(
        title = "Allow Downloads on Mobile Hotspot",
        subtitle = "Temporarily unlock automatic map & speed-limit updates over metered mobile hotspots",
        checked = state.settings.allowMeteredDownloads,
        onCheckedChange = { enabled -> onUpdateSettings { it.copy(allowMeteredDownloads = enabled) } },
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "GCC Countries (Map + Speed Limits)",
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
    }

    Text(
        text =
            when {
                cache.speedLimitsLoaded -> "Offline map & road speed limits: Ready"
                else -> "Offline map & road speed limits: Select a country to download"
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
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
        val isSelectedCached = selectedGcc.id in cache.cachedGccRegions
        val fiveDaysMs = 5L * 24L * 60L * 60L * 1000L
        val isFresh =
            cache.lastUpdatedEpochMs > 0L &&
                (System.currentTimeMillis() - cache.lastUpdatedEpochMs) < fiveDaysMs
        val isSelectedUpToDate = isSelectedCached && isFresh
        val actionVerb = if (isSelectedCached) "Update" else "Download"
        Button(
            onClick = { onCacheGccCountry(selectedGcc) },
            enabled = !isSelectedUpToDate,
        ) {
            Icon(
                imageVector = if (isSelectedUpToDate) Lucide.Check else Lucide.Download,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                if (isSelectedUpToDate) {
                    "${selectedGcc.displayName} Up to Date"
                } else {
                    "$actionVerb ${selectedGcc.displayName} (~${selectedGcc.estimatedMb} MB)"
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!isFresh) {
                OutlinedButton(
                    onClick = onUpdateAllNow,
                    enabled = state.online && !cache.autoUpdating,
                ) {
                    Icon(imageVector = Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (cache.autoUpdating) "Updating…" else "Update All Now")
                }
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
private fun ColumnScope.PermissionsTab(
    hasLocationPermission: Boolean,
    hasMediaPermission: Boolean,
    isDefaultHomeLauncher: Boolean,
    onRequestLocationPermission: () -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onOpenSelfAppInfo: () -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
) {
    Text(
        text = "Check and grant every permission Butcher Launcher needs in one place.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    PermissionStatusCard(
        icon = Lucide.MapPin,
        title = "GPS Location",
        subtitle =
            if (hasLocationPermission) {
                "Granted — live map tracking, speedometer & local weather active"
            } else {
                "Required for GPS speedometer, live map & local weather"
            },
        granted = hasLocationPermission,
        actionLabel = if (hasLocationPermission) null else "Grant",
        onAction = onRequestLocationPermission,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PermissionStatusCard(
            icon = Lucide.Bell,
            title = "Notification & Media Access",
            subtitle =
                if (hasMediaPermission) {
                    "Granted — music track info & playback controls active"
                } else {
                    "Required to display now-playing music & controls"
                },
            granted = hasMediaPermission,
            actionLabel = if (hasMediaPermission) "Manage" else "Grant",
            onAction = onOpenMediaAccessSettings,
        )
        if (!hasMediaPermission) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Android 13+ sideloaded APK? Tap Open App Info → ⋮ (top right) → Allow restricted settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                )
                OutlinedButton(onClick = onOpenSelfAppInfo) {
                    Text("Open App Info")
                }
            }
        }
    }

    PermissionStatusCard(
        icon = Lucide.House,
        title = "Default Home Launcher",
        subtitle =
            if (isDefaultHomeLauncher) {
                "Active — Butcher opens when you press Home"
            } else {
                "Set Butcher as your car's default home screen"
            },
        granted = isDefaultHomeLauncher,
        actionLabel = if (isDefaultHomeLauncher) "Change" else "Set Default",
        onAction = onOpenHomeLauncherSettings,
    )
}

@Composable
private fun PermissionStatusCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                    )
                    if (granted) {
                        Row(
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Lucide.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Granted",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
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
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SystemTab(onRequestResetAll: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Butcher Launcher ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text =
                "Apache 2.0 · Maps by OpenFreeMap / OpenStreetMap · " +
                    "Weather by NOAA METAR, Open-Meteo (ECMWF) & MET Norway",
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

@OptIn(ExperimentalLayoutApi::class)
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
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
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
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
