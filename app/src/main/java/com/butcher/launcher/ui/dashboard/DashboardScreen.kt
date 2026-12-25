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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.butcher.launcher.R
import com.butcher.launcher.core.apps.AppEntry
import com.butcher.launcher.core.apps.DockItem
import com.butcher.launcher.core.apps.DockShortcutKind
import com.butcher.launcher.core.common.celsiusToDisplayTemp
import com.butcher.launcher.core.common.mpsToDisplaySpeed
import com.butcher.launcher.core.map.GccRegion
import com.butcher.launcher.core.map.OfflineMapTileCache
import com.butcher.launcher.core.music.MusicState
import com.butcher.launcher.core.music.formatSongTime
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ClockFormatPreference
import com.butcher.launcher.core.settings.MAX_WIDGET_SCALE
import com.butcher.launcher.core.settings.MIN_WIDGET_SCALE
import com.butcher.launcher.core.weather.WeatherForecastSummary
import com.butcher.launcher.core.weather.WeatherSnapshot
import com.butcher.launcher.ui.drawer.AppDrawerSheet
import com.butcher.launcher.ui.map.ButcherMapView
import com.butcher.launcher.ui.map.MapCameraParams
import com.butcher.launcher.ui.settings.SettingsSheet
import com.butcher.launcher.ui.theme.GraphiteHairlineDark
import com.butcher.launcher.ui.theme.GraphiteHairlineLight
import com.butcher.launcher.ui.theme.LocalButcherDarkTheme
import com.butcher.launcher.ui.theme.butcherGlass
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.CloudDrizzle
import com.composables.icons.lucide.CloudFog
import com.composables.icons.lucide.CloudLightning
import com.composables.icons.lucide.CloudRain
import com.composables.icons.lucide.CloudSnow
import com.composables.icons.lucide.CloudSun
import com.composables.icons.lucide.Compass
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.House
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.LocateFixed
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Navigation
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Phone
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.X
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val MAP_CONTROLS_HIDE_MS = 6_000L

@Composable
internal fun DashboardScreen(
    state: DashboardUiState,
    tileCache: OfflineMapTileCache,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onResetAllSettings: () -> Unit,
    onToggleDockPin: (String) -> Unit,
    onToggleDrawerPin: (String) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onResetDock: () -> Unit,
    onToggleHiddenPackage: (String) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onOpenSelfAppInfo: () -> Unit,
    onUninstallApp: (String) -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    onCompleteOnboarding: () -> Unit,
    onResetTrip: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchDockShortcut: (DockShortcutKind) -> Unit,
    onMusicPlayPause: () -> Unit,
    onMusicNext: () -> Unit,
    onMusicPrev: () -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onCacheGccCountry: (GccRegion) -> Unit,
    onUpdateAllNow: () -> Unit,
    onCancelMapCache: () -> Unit,
    onClearMapCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hazeState = rememberHazeState()
    var showDrawer by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showWeatherForecast by remember { mutableStateOf(false) }
    var showTripStats by remember { mutableStateOf(false) }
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
            val dockScale = state.settings.dockScale.coerceIn(MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            val musicScale = state.settings.musicScale.coerceIn(MIN_WIDGET_SCALE, MAX_WIDGET_SCALE)
            val dockSlots = state.dockItems.size + 2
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
                            onWeatherClick = {
                                if (state.weatherForecast != null) {
                                    showWeatherForecast = true
                                }
                            },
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

            // Middle-right: Auto-hiding vertical Map Controls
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

            // Bottom-left: Compact horizontal music bar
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

            // Bottom-center: Center-locked Speedometer Pill + Slim Floating Dock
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
                        overspeedBufferUnits = state.settings.overspeedBufferUnits,
                        hazeState = hazeState,
                        onClick = { showTripStats = true },
                    )
                }
                ScaledWidget(scale = dockScale) {
                    GraphiteDockBar(
                        dockItems = state.dockItems,
                        monochromeIcons = state.settings.monochromeDockIcons,
                        hazeState = hazeState,
                        onLaunchApp = onLaunchApp,
                        onLaunchShortcut = onLaunchDockShortcut,
                        onReorderDock = onReorderDock,
                        onOpenDrawer = { showDrawer = true },
                        onOpenSettings = { showSettings = true },
                    )
                }
            }
        }
    }

    if (!state.settings.onboardingCompleted) {
        PermissionsOnboardingDialog(
            hasLocationPermission = state.hasLocationPermission,
            hasMediaPermission = state.music.hasListenerPermission,
            isDefaultHomeLauncher = state.isDefaultHomeLauncher,
            onRequestLocationPermission = onRequestLocationPermission,
            onOpenMediaAccessSettings = onOpenMediaAccessSettings,
            onOpenSelfAppInfo = onOpenSelfAppInfo,
            onOpenHomeLauncherSettings = onOpenHomeLauncherSettings,
            onComplete = onCompleteOnboarding,
        )
    }

    if (showWeatherForecast && state.weatherForecast != null) {
        WeatherForecastDialog(
            weather = state.weather,
            summary = state.weatherForecast,
            useFahrenheit = state.settings.resolveUseFahrenheit(),
            onDismiss = { showWeatherForecast = false },
        )
    }

    if (showTripStats) {
        TripStatsDialog(
            tripStats = state.tripStats,
            useMph = state.useMph,
            onResetTrip = onResetTrip,
            onDismiss = { showTripStats = false },
        )
    }

    if (showDrawer) {
        val dockAppPackages =
            remember(state.dockItems) {
                state.dockItems
                    .filterIsInstance<DockItem.App>()
                    .map { it.app.packageName }
                    .toSet()
            }
        AppDrawerSheet(
            apps = state.installedApps,
            dockAppPackages = dockAppPackages,
            drawerPinnedPackages = state.settings.drawerPinnedPackages,
            hiddenPackages = state.settings.hiddenPackages,
            onLaunchApp = onLaunchApp,
            onToggleDockPin = onToggleDockPin,
            onToggleDrawerPin = onToggleDrawerPin,
            onToggleHide = onToggleHiddenPackage,
            onOpenAppInfo = onOpenAppInfo,
            onUninstallApp = onUninstallApp,
            onDismiss = { showDrawer = false },
        )
    }

    if (showSettings) {
        SettingsSheet(
            state = state,
            onUpdateSettings = onUpdateSettings,
            onResetAllSettings = onResetAllSettings,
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
    onWeatherClick: () -> Unit,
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
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onWeatherClick)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = weatherSymbolIcon(weather.symbolCode),
                    contentDescription = "Weather forecast",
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
    overspeedBufferUnits: Int,
    hazeState: HazeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animatedSpeed by animateFloatAsState(
        targetValue = speed.toFloat(),
        animationSpec = tween(durationMillis = 340, easing = LinearOutSlowInEasing),
        label = "speedometer_interp",
    )
    val shownSpeed = animatedSpeed.roundToInt().coerceAtLeast(0)

    Row(
        modifier =
            modifier
                .butcherGlass(shape = RoundedCornerShape(50), hazeState = hazeState)
                .clickable(onClick = onClick)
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
                text = shownSpeed.toString(),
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
            val exceeded = overspeedBufferUnits > 0 && speed > speedLimit + overspeedBufferUnits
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
    Column(
        modifier =
            modifier
                .butcherGlass(shape = RoundedCornerShape(18.dp), hazeState = hazeState)
                .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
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
    dockItems: List<DockItem>,
    monochromeIcons: Boolean,
    hazeState: HazeState,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchShortcut: (DockShortcutKind) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val slotStridePx = with(density) { 54.dp.toPx() }

    var localItems by remember { mutableStateOf(dockItems) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }

    val latestDockItems by rememberUpdatedState(dockItems)
    val latestOnReorder by rememberUpdatedState(onReorderDock)

    LaunchedEffect(dockItems, draggingId) {
        if (draggingId == null) {
            localItems = dockItems
        }
    }

    Row(
        modifier =
            modifier
                .butcherGlass(shape = RoundedCornerShape(20.dp), hazeState = hazeState)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Fixed far-left: App Drawer
        IconButton(onClick = onOpenDrawer, modifier = Modifier.size(46.dp)) {
            Icon(
                imageVector = Lucide.LayoutGrid,
                contentDescription = stringResource(R.string.drawer_title),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                modifier = Modifier.size(20.dp),
            )
        }

        // Draggable middle icons (Apps & Optional Shortcuts)
        localItems.forEach { item ->
            key(item.id) {
                val isDragging = draggingId == item.id
                Box(
                    modifier =
                        Modifier
                            .size(46.dp)
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                translationX = if (isDragging) dragOffsetX else 0f
                                val scale = if (isDragging) 1.16f else 1f
                                scaleX = scale
                                scaleY = scale
                            }.clip(CircleShape)
                            .then(
                                if (isDragging) {
                                    Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                                } else {
                                    Modifier
                                },
                            ).clickable(enabled = draggingId == null) {
                                when (item) {
                                    is DockItem.App -> onLaunchApp(item.app)
                                    is DockItem.Shortcut -> onLaunchShortcut(item.kind)
                                }
                            }.pointerInput(item.id, slotStridePx) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingId = item.id
                                        dragOffsetX = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDragEnd = {
                                        val finalIds = localItems.map { it.id }
                                        draggingId = null
                                        dragOffsetX = 0f
                                        latestOnReorder(finalIds)
                                    },
                                    onDragCancel = {
                                        draggingId = null
                                        dragOffsetX = 0f
                                        localItems = latestDockItems
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX += dragAmount.x
                                        val currentIndex = localItems.indexOfFirst { it.id == item.id }
                                        if (currentIndex >= 0) {
                                            if (dragOffsetX > slotStridePx * 0.55f &&
                                                currentIndex < localItems.lastIndex
                                            ) {
                                                val updated = localItems.toMutableList()
                                                val moved = updated.removeAt(currentIndex)
                                                updated.add(currentIndex + 1, moved)
                                                localItems = updated
                                                dragOffsetX -= slotStridePx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (dragOffsetX < -slotStridePx * 0.55f && currentIndex > 0) {
                                                val updated = localItems.toMutableList()
                                                val moved = updated.removeAt(currentIndex)
                                                updated.add(currentIndex - 1, moved)
                                                localItems = updated
                                                dragOffsetX += slotStridePx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                )
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    DockItemIcon(item = item, monochromeIcons = monochromeIcons)
                }
            }
        }

        // Fixed far-right: Settings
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
private fun DockItemIcon(
    item: DockItem,
    monochromeIcons: Boolean,
) {
    when (item) {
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

@Composable
private fun PermissionsOnboardingDialog(
    hasLocationPermission: Boolean,
    hasMediaPermission: Boolean,
    isDefaultHomeLauncher: Boolean,
    onRequestLocationPermission: () -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onOpenSelfAppInfo: () -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    onComplete: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var triedMediaAccess by remember { mutableStateOf(false) }
    var waitingForRestrictedUnlock by remember { mutableStateOf(false) }
    val latestHasMedia by rememberUpdatedState(hasMediaPermission)
    val latestOpenMedia by rememberUpdatedState(onOpenMediaAccessSettings)

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME && waitingForRestrictedUnlock && !latestHasMedia) {
                    waitingForRestrictedUnlock = false
                    latestOpenMedia()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Dialog(
        onDismissRequest = onComplete,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(24.dp),
                    ).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Welcome to Butcher Launcher",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Grant these permissions so GPS speed, media controls, and the home button work right away.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OnboardingPermissionRow(
                icon = Lucide.MapPin,
                title = "GPS Location",
                subtitle = "Live map tracking, speedometer & local weather",
                granted = hasLocationPermission,
                actionLabel = "Grant",
                onAction = onRequestLocationPermission,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OnboardingPermissionRow(
                    icon = Lucide.Bell,
                    title = "Media & Notification Access",
                    subtitle = "Shows current track, artwork & playback controls",
                    granted = hasMediaPermission,
                    actionLabel = "Grant",
                    onAction = {
                        triedMediaAccess = true
                        onOpenMediaAccessSettings()
                    },
                )
                if (!hasMediaPermission && triedMediaAccess) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text =
                                "Blocked as a restricted setting? Tap Open App Info → ⋮ (top right) → " +
                                    "Allow restricted settings, then press Back.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                        )
                        OutlinedButton(
                            onClick = {
                                waitingForRestrictedUnlock = true
                                onOpenSelfAppInfo()
                            },
                        ) {
                            Text("Open App Info")
                        }
                    }
                }
            }

            OnboardingPermissionRow(
                icon = Lucide.House,
                title = "Default Home Launcher",
                subtitle = "Opens Butcher automatically when pressing Home",
                granted = isDefaultHomeLauncher,
                actionLabel = "Set Default",
                onAction = onOpenHomeLauncherSettings,
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onComplete) {
                    Text("Skip for now")
                }
                Button(onClick = onComplete) {
                    Text("Continue to Launcher")
                }
            }
        }
    }
}

@Composable
private fun OnboardingPermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (granted) {
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Lucide.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "Granted",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        } else {
            OutlinedButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun WeatherForecastDialog(
    weather: WeatherSnapshot?,
    summary: WeatherForecastSummary,
    useFahrenheit: Boolean,
    onDismiss: () -> Unit,
) {
    val unit = if (useFahrenheit) "°F" else "°C"
    val locale = LocalLocale.current.platformLocale
    val hourFmt = remember(locale) { SimpleDateFormat("ha", locale) }
    val dayFmt = remember(locale) { SimpleDateFormat("EEE, d MMM", locale) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(24.dp),
                    ).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (weather != null) {
                            Icon(
                                imageVector = weatherSymbolIcon(weather.symbolCode),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = "${celsiusToDisplayTemp(weather.temperatureC, useFahrenheit)}$unit",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Light,
                            )
                        } else {
                            Text(
                                text = "Weather Forecast",
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                    }
                    val sourceCaption =
                        summary.stationId?.let { "Live Airport ($it) · 7-day offline cache" }
                            ?: "7-day offline forecast cache"
                    Text(
                        text = sourceCaption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Lucide.X, contentDescription = "Close forecast")
                }
            }

            if (summary.hourly.isNotEmpty()) {
                Text(
                    text = "Next Hours",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(summary.hourly, key = { it.timeEpochMs }) { entry ->
                        Column(
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = hourFmt.format(Date(entry.timeEpochMs)).lowercase(locale),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Icon(
                                imageVector = weatherSymbolIcon(entry.symbolCode),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "${celsiusToDisplayTemp(entry.temperatureC, useFahrenheit)}°",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            if (summary.daily.isNotEmpty()) {
                Text(
                    text = "5-Day Forecast",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary.daily.forEachIndexed { idx, day ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (idx == 0) "Today" else dayFmt.format(Date(day.dayEpochMs)),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = weatherSymbolIcon(day.symbolCode),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = "${celsiusToDisplayTemp(day.minTempC, useFahrenheit)}°",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = " / ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${celsiusToDisplayTemp(day.maxTempC, useFahrenheit)}$unit",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TripStatsDialog(
    tripStats: TripStats,
    useMph: Boolean,
    onResetTrip: () -> Unit,
    onDismiss: () -> Unit,
) {
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowElapsed = SystemClock.elapsedRealtime()
            delay(1_000L)
        }
    }
    val elapsedMs = (nowElapsed - tripStats.startedAtElapsedMs).coerceAtLeast(0L)
    val elapsedSec = elapsedMs / 1_000.0
    val distanceText =
        if (useMph) {
            String.format(Locale.US, "%.1f mi", tripStats.distanceMeters / 1609.344)
        } else {
            String.format(Locale.US, "%.1f km", tripStats.distanceMeters / 1000.0)
        }
    val speedUnit = if (useMph) "mph" else "km/h"
    val avgMps = if (elapsedSec >= 5.0) (tripStats.distanceMeters / elapsedSec).toFloat() else 0f
    val avgDisplay = mpsToDisplaySpeed(avgMps, useMph)
    val maxDisplay = mpsToDisplaySpeed(tripStats.maxSpeedMps, useMph)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(24.dp),
                    ).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Trip Computer",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Lucide.X, contentDescription = "Close trip stats")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TripMetricTile(label = "Distance", value = distanceText, modifier = Modifier.weight(1f))
                TripMetricTile(
                    label = "Duration",
                    value = formatTripDuration(elapsedMs),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TripMetricTile(label = "Avg Speed", value = "$avgDisplay $speedUnit", modifier = Modifier.weight(1f))
                TripMetricTile(label = "Max Speed", value = "$maxDisplay $speedUnit", modifier = Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onResetTrip,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(imageVector = Lucide.RotateCcw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reset Trip")
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Done")
                }
            }
        }
    }
}

@Composable
private fun TripMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun formatTripDuration(elapsedMs: Long): String {
    val totalSec = (elapsedMs / 1_000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%dh %02dm", hours, mins)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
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

private fun outlineIconForShortcut(kind: DockShortcutKind): ImageVector =
    when (kind) {
        DockShortcutKind.PHONE -> Lucide.Phone
        DockShortcutKind.VOICE -> Lucide.Mic
        DockShortcutKind.VIDEO -> Lucide.Tv
        DockShortcutKind.VEHICLE -> Lucide.Car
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
