package com.butcher.launcher.ui.dashboard

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.butcher.launcher.R
import com.butcher.launcher.core.apps.AppEntry
import com.butcher.launcher.core.common.celsiusToDisplayTemp
import com.butcher.launcher.core.map.GccRegion
import com.butcher.launcher.core.map.OfflineMapTileCache
import com.butcher.launcher.core.music.MusicState
import com.butcher.launcher.core.music.formatSongTime
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ClockFormatPreference
import com.butcher.launcher.core.settings.MAX_WIDGET_SCALE
import com.butcher.launcher.core.settings.MIN_WIDGET_SCALE
import com.butcher.launcher.core.weather.WeatherSnapshot
import com.butcher.launcher.ui.drawer.AppDrawerSheet
import com.butcher.launcher.ui.map.ButcherMapView
import com.butcher.launcher.ui.map.MapCameraParams
import com.butcher.launcher.ui.settings.SettingsSheet
import com.butcher.launcher.ui.theme.GraphiteHairlineDark
import com.butcher.launcher.ui.theme.GraphiteHairlineLight
import com.butcher.launcher.ui.theme.LocalButcherDarkTheme
import com.butcher.launcher.ui.theme.butcherGlass
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.CloudDrizzle
import com.composables.icons.lucide.CloudFog
import com.composables.icons.lucide.CloudLightning
import com.composables.icons.lucide.CloudRain
import com.composables.icons.lucide.CloudSnow
import com.composables.icons.lucide.CloudSun
import com.composables.icons.lucide.Compass
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.LocateFixed
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Navigation
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Phone
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import com.composables.icons.lucide.Sun
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAP_CONTROLS_HIDE_MS = 6_000L

@Composable
internal fun DashboardScreen(
    state: DashboardUiState,
    tileCache: OfflineMapTileCache,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onResetAllSettings: () -> Unit,
    onToggleDockPin: (String) -> Unit,
    onResetDock: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onMusicPlayPause: () -> Unit,
    onMusicNext: () -> Unit,
    onMusicPrev: () -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onCacheGccCountry: (GccRegion) -> Unit,
    onRefreshGccSpeedLimits: (GccRegion) -> Unit,
    onCacheCurrentArea: (Int) -> Unit,
    onRefreshSpeedLimits: (Int) -> Unit,
    onUpdateAllNow: () -> Unit,
    onCancelMapCache: () -> Unit,
    onClearMapCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hazeState = rememberHazeState()
    var showDrawer by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var isFollowing by remember { mutableStateOf(true) }
    var recenterNonce by remember { mutableIntStateOf(0) }
    var mapTouchNonce by remember { mutableIntStateOf(0) }
    var showMapControls by remember { mutableStateOf(false) }

    LaunchedEffect(mapTouchNonce, isFollowing) {
        if (mapTouchNonce > 0 || !isFollowing) {
            showMapControls = true
            if (isFollowing) {
                delay(MAP_CONTROLS_HIDE_MS)
                showMapControls = false
            }
        }
    }

    val camera =
        MapCameraParams(
            zoom = state.settings.mapZoom,
            tiltDeg = state.settings.mapTiltDeg,
            northUp = state.settings.northUp,
            show3dBuildings = state.settings.show3dBuildings,
        )

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-bleed center-locked 3D map — registered as the Haze frosted-glass backdrop source.
        ButcherMapView(
            location = state.location,
            camera = camera,
            tileCache = tileCache,
            online = state.online,
            recenterNonce = recenterNonce,
            onMapTouch = { mapTouchNonce++ },
            onFollowChange = { following -> isFollowing = following },
            modifier = Modifier.fillMaxSize().hazeSource(hazeState),
        )

        val autoHideSec = state.settings.musicAutoHideSeconds
        var musicVisible by remember { mutableStateOf(true) }
        LaunchedEffect(
            state.music.isPlaying,
            state.music.hasActiveSession,
            state.music.hasListenerPermission,
            state.music.title,
            autoHideSec,
        ) {
            if (autoHideSec <= 0 || !state.music.hasListenerPermission || state.music.isPlaying) {
                musicVisible = true
            } else {
                musicVisible = true
                delay(autoHideSec * 1_000L)
                musicVisible = false
            }
        }

        // 2. Butcher Graphite HUD — clean smoked glass, zero Wi-Fi/cellular/Bluetooth/GPS icons.
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            // Compute responsive music bar width so it never overlaps the centered dock at any scale.
            val dockScale = state.settings.dockScale.coerceIn(MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            val musicScale = state.settings.musicScale.coerceIn(MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            val dockSlots = state.dockApps.size + 2
            val estimatedDockHalfWidth = (((dockSlots * 46 + (dockSlots - 1) * 8 + 24) / 2f) * dockScale).dp
            val availableMusicBaseDp = (maxWidth / 2 - estimatedDockHalfWidth - 12.dp).coerceAtLeast(180.dp)
            val musicMaxWidth = (availableMusicBaseDp / musicScale).coerceIn(160.dp, 380.dp)

            // Top-left: Single-line smoked glass pill (Clock · Date | Weather) + first-run GPS prompt
            Box(modifier = Modifier.align(Alignment.TopStart)) {
                ScaledWidget(scale = state.settings.statusBarScale) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GraphiteStatusBar(
                            nowEpochMs = state.nowEpochMs,
                            settings = state.settings,
                            weather = state.weather,
                            hazeState = hazeState,
                        )
                        if (!state.hasLocationPermission) {
                            GraphiteLocationPromptPill(
                                hazeState = hazeState,
                                onRequestLocationPermission = onRequestLocationPermission,
                            )
                        }
                    }
                }
            }

            // Top-right: Auto-hiding Map Controls (only visible for 6s after touching map or when panned)
            AnimatedVisibility(
                visible = showMapControls || !isFollowing,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                ScaledWidget(scale = state.settings.mapControlsScale) {
                    GraphiteMapControls(
                        isFollowing = isFollowing,
                        northUp = state.settings.northUp,
                        hazeState = hazeState,
                        onRecenter = {
                            recenterNonce++
                            isFollowing = true
                        },
                        onToggleNorthUp = {
                            onUpdateSettings { it.copy(northUp = !it.northUp) }
                        },
                        onZoomIn = {
                            onUpdateSettings { it.copy(mapZoom = (it.mapZoom + 0.5f).coerceAtMost(18.5f)) }
                        },
                        onZoomOut = {
                            onUpdateSettings { it.copy(mapZoom = (it.mapZoom - 0.5f).coerceAtLeast(12f)) }
                        },
                    )
                }
            }

            // Bottom-left: Compact horizontal music bar with live song timer (current & end)
            AnimatedVisibility(
                visible = musicVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomStart),
            ) {
                ScaledWidget(scale = musicScale) {
                    GraphiteMusicBar(
                        music = state.music,
                        hazeState = hazeState,
                        maxWidth = musicMaxWidth,
                        onPlayPause = onMusicPlayPause,
                        onNext = onMusicNext,
                        onPrev = onMusicPrev,
                        onOpenMediaAccess = onOpenMediaAccessSettings,
                    )
                }
            }

            // Bottom-center: 100% Center-locked unified Stadium Speedometer Pill + Slim Floating Dock
            Column(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ScaledWidget(scale = state.settings.speedometerScale) {
                    GraphiteSpeedPill(
                        speed = state.displaySpeed,
                        useMph = state.useMph,
                        speedLimit = state.speedLimitDisplay,
                        hazeState = hazeState,
                    )
                }
                ScaledWidget(scale = dockScale) {
                    GraphiteDockBar(
                        dockApps = state.dockApps,
                        monochromeIcons = state.settings.monochromeDockIcons,
                        hazeState = hazeState,
                        onLaunchApp = onLaunchApp,
                        onOpenDrawer = { showDrawer = true },
                        onOpenSettings = { showSettings = true },
                    )
                }
            }
        }
    }

    if (showDrawer) {
        AppDrawerSheet(
            apps = state.installedApps,
            pinnedPackages = state.pinnedPackages,
            onLaunchApp = onLaunchApp,
            onTogglePin = onToggleDockPin,
            onDismiss = { showDrawer = false },
        )
    }

    if (showSettings) {
        SettingsSheet(
            state = state,
            onUpdateSettings = onUpdateSettings,
            onResetAllSettings = onResetAllSettings,
            onResetDock = onResetDock,
            onRequestLocationPermission = onRequestLocationPermission,
            onOpenMediaAccessSettings = onOpenMediaAccessSettings,
            onCacheGccCountry = onCacheGccCountry,
            onRefreshGccSpeedLimits = onRefreshGccSpeedLimits,
            onCacheCurrentArea = onCacheCurrentArea,
            onRefreshSpeedLimits = onRefreshSpeedLimits,
            onUpdateAllNow = onUpdateAllNow,
            onCancelMapCache = onCancelMapCache,
            onClearMapCache = onClearMapCache,
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun ScaledWidget(
    scale: Float,
    content: @Composable () -> Unit,
) {
    val clamped = scale.coerceIn(MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
    val base = LocalDensity.current
    val scaled =
        remember(base, clamped) {
            Density(density = base.density * clamped, fontScale = base.fontScale)
        }
    CompositionLocalProvider(LocalDensity provides scaled, content = content)
}

@Composable
private fun GraphiteStatusBar(
    nowEpochMs: Long,
    settings: ButcherSettings,
    weather: WeatherSnapshot?,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isDark = LocalButcherDarkTheme.current
    val is24h =
        when (settings.clockFormat) {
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
    val dividerColor = if (isDark) GraphiteHairlineDark else GraphiteHairlineLight

    Row(
        modifier =
            modifier
                .butcherGlass(shape = RoundedCornerShape(22.dp), hazeState = hazeState)
                .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = timeDigits,
                style =
                    TextStyle(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-0.5).sp,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
            )
            if (amPm.isNotEmpty()) {
                Text(
                    text = amPm,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }

        if (settings.showDateWithClock) {
            Text(
                text = dateText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (settings.showWeather && weather != null) {
            Box(
                modifier =
                    Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(dividerColor),
            )
            val useF = settings.resolveUseFahrenheit()
            val tempDisplay = celsiusToDisplayTemp(weather.temperatureC, useF)
            val unit = if (useF) "°F" else "°C"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = weatherSymbolIcon(weather.symbolCode),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    modifier = Modifier.size(19.dp),
                )
                Text(
                    text = "$tempDisplay$unit",
                    style =
                        TextStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Light,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                )
            }
        }
    }
}

@Composable
private fun GraphiteSpeedPill(
    speed: Int,
    useMph: Boolean,
    speedLimit: Int?,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .butcherGlass(shape = RoundedCornerShape(50), hazeState = hazeState)
                .padding(
                    start = 26.dp,
                    end = if (speedLimit != null) 12.dp else 26.dp,
                    top = 9.dp,
                    bottom = 9.dp,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = speed.toString(),
                style =
                    TextStyle(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1.0).sp,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
            )
            Text(
                text = stringResource(if (useMph) R.string.unit_mph else R.string.unit_kmh).uppercase(Locale.US),
                fontSize = 11.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 7.dp),
            )
        }

        if (speedLimit != null) {
            val exceeded = speed > speedLimit
            Box(
                modifier =
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (exceeded) Color(0xFFDC2626) else Color.White)
                        .border(width = 4.dp, color = Color(0xFFDC2626), shape = CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = speedLimit.toString(),
                    style =
                        TextStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            color = if (exceeded) Color.White else Color(0xFF0F172A),
                        ),
                )
            }
        }
    }
}

@Composable
private fun GraphiteMusicBar(
    music: MusicState,
    hazeState: HazeState,
    maxWidth: Dp,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(music.isPlaying, music.positionUpdateElapsedMs) {
        nowElapsedMs = SystemClock.elapsedRealtime()
        while (music.isPlaying) {
            delay(1_000L)
            nowElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier =
            modifier
                .widthIn(min = 180.dp.coerceAtMost(maxWidth), max = maxWidth)
                .butcherGlass(shape = shape, hazeState = hazeState),
    ) {
        if (!music.hasListenerPermission) {
            Row(
                modifier =
                    Modifier
                        .clickable(onClick = onOpenMediaAccess)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Lucide.Music,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.music_grant_access),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        } else if (!music.hasActiveSession) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                    fontWeight = FontWeight.Light,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val artworkBitmap = remember(music.artwork) { music.artwork?.asImageBitmap() }
            val currentPosMs = music.currentPositionMs(nowElapsedMs)
            val hasDuration = music.durationMs > 0L
            val progress =
                if (hasDuration) {
                    (currentPosMs.toFloat() / music.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }

            val compact = maxWidth < 250.dp
            Row(
                modifier = Modifier.padding(horizontal = if (compact) 10.dp else 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
            ) {
                if (!compact) {
                    if (artworkBitmap != null) {
                        Image(
                            bitmap = artworkBitmap,
                            contentDescription = music.title,
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
                        )
                    } else {
                        Box(
                            modifier =
                                Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Lucide.Music,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = music.title.ifBlank { "Playing" },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (music.artist.isNotBlank()) {
                                Text(
                                    text = music.artist,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Light,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!compact) {
                                IconButton(onClick = onPrev, modifier = Modifier.size(38.dp)) {
                                    Icon(
                                        imageVector = Lucide.SkipBack,
                                        contentDescription = "Previous",
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            IconButton(onClick = onPlayPause, modifier = Modifier.size(40.dp)) {
                                Icon(
                                    imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                                    contentDescription = if (music.isPlaying) "Pause" else "Play",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    imageVector = Lucide.SkipForward,
                                    contentDescription = "Next",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(7.dp))
                    SlimProgressTrack(
                        progress = progress,
                        activeColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatSongTime(currentPosMs),
                            style =
                                TextStyle(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Normal,
                                    fontFeatureSettings = "tnum",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                        )
                        Text(
                            text = if (hasDuration) formatSongTime(music.durationMs) else "LIVE",
                            style =
                                TextStyle(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Normal,
                                    fontFeatureSettings = "tnum",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlimProgressTrack(
    progress: Float,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val centerY = size.height / 2f
        val strokePx = 2.dp.toPx()
        val thumbRadius = 3.5.dp.toPx()
        val clamped = progress.coerceIn(0f, 1f)
        val maxEndX = (size.width - thumbRadius).coerceAtLeast(thumbRadius)
        val fillEndX = (size.width * clamped).coerceIn(thumbRadius, maxEndX)
        drawLine(
            color = trackColor,
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
        if (clamped > 0f) {
            drawLine(
                color = activeColor,
                start = Offset(0f, centerY),
                end = Offset(fillEndX, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = activeColor,
                radius = thumbRadius,
                center = Offset(fillEndX, centerY),
            )
        }
    }
}

@Composable
private fun GraphiteMapControls(
    isFollowing: Boolean,
    northUp: Boolean,
    hazeState: HazeState,
    onRecenter: () -> Unit,
    onToggleNorthUp: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .butcherGlass(shape = RoundedCornerShape(18.dp), hazeState = hazeState)
                .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!isFollowing) {
            IconButton(onClick = onRecenter) {
                Icon(
                    imageVector = Lucide.LocateFixed,
                    contentDescription = stringResource(R.string.map_recenter),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        IconButton(onClick = onToggleNorthUp) {
            Icon(
                imageVector = Lucide.Navigation,
                contentDescription =
                    stringResource(if (northUp) R.string.map_north_up else R.string.map_heading_up),
                tint =
                    if (northUp) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        IconButton(onClick = onZoomIn) {
            Icon(
                imageVector = Lucide.Plus,
                contentDescription = stringResource(R.string.map_zoom_in),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        IconButton(onClick = onZoomOut) {
            Icon(
                imageVector = Lucide.Minus,
                contentDescription = stringResource(R.string.map_zoom_out),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun GraphiteDockBar(
    dockApps: List<AppEntry>,
    monochromeIcons: Boolean,
    hazeState: HazeState,
    onLaunchApp: (AppEntry) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .butcherGlass(shape = RoundedCornerShape(20.dp), hazeState = hazeState)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onOpenDrawer, modifier = Modifier.size(46.dp)) {
            Icon(
                imageVector = Lucide.LayoutGrid,
                contentDescription = stringResource(R.string.drawer_title),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                modifier = Modifier.size(20.dp),
            )
        }
        dockApps.forEach { app ->
            IconButton(onClick = { onLaunchApp(app) }, modifier = Modifier.size(46.dp)) {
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
        IconButton(onClick = onOpenSettings, modifier = Modifier.size(46.dp)) {
            Icon(
                imageVector = Lucide.Settings,
                contentDescription = stringResource(R.string.settings_title),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun GraphiteLocationPromptPill(
    hazeState: HazeState,
    onRequestLocationPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .butcherGlass(shape = RoundedCornerShape(18.dp), hazeState = hazeState)
                .clickable(onClick = onRequestLocationPermission)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Lucide.LocateFixed,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.location_grant_access),
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun outlineIconForApp(app: AppEntry): ImageVector {
    val id = "${app.packageName} ${app.label}".lowercase(Locale.US)
    return when {
        "maps" in id || "waze" in id || "nav" in id || "osmand" in id || "sygic" in id -> Lucide.Navigation

        "dialer" in id || "phone" in id || "telecom" in id || "contact" in id -> Lucide.Phone

        "music" in id || "spotify" in id || "youtube" in id || "audio" in id ||
            "soundcloud" in id || "tidal" in id || "podcast" in id || "radio" in id -> Lucide.Music

        "chrome" in id || "browser" in id || "firefox" in id || "opera" in id || "edge" in id -> Lucide.Globe

        "whatsapp" in id || "telegram" in id || "message" in id || "sms" in id || "mms" in id -> Lucide.MessageSquare

        "car" in id || "obd" in id || "torque" in id || "hvac" in id || "auto" in id -> Lucide.Car

        else -> Lucide.Compass
    }
}

private fun weatherSymbolIcon(symbolCode: String): ImageVector {
    val code = symbolCode.lowercase(Locale.US)
    return when {
        "thunder" in code -> Lucide.CloudLightning
        "snow" in code || "sleet" in code -> Lucide.CloudSnow
        "rain" in code -> Lucide.CloudRain
        "drizzle" in code -> Lucide.CloudDrizzle
        "fog" in code -> Lucide.CloudFog
        "clearsky_night" in code || "fair_night" in code -> Lucide.Moon
        "clearsky" in code -> Lucide.Sun
        "partlycloudy_day" in code || "fair_day" in code -> Lucide.CloudSun
        else -> Lucide.Cloud
    }
}
