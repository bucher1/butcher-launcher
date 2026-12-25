package com.butcher.launcher.ui.dashboard

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.butcher.launcher.core.weather.WeatherForecastSummary
import com.butcher.launcher.core.weather.WeatherSnapshot
import com.butcher.launcher.ui.drawer.AppDrawerSheet
import com.butcher.launcher.ui.map.ButcherMapView
import com.butcher.launcher.ui.map.MapCameraParams
import com.butcher.launcher.ui.settings.SettingsSheet
import com.butcher.launcher.ui.theme.LocalButcherThemeSpec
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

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
    onMusicSeek: (Long) -> Unit,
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

    val onRecenter: () -> Unit = {
        onUpdateSettings { it.copy(mapZoom = ButcherSettings().mapZoom) }
        recenterNonce++
        isFollowing = true
    }
    val onToggleNorthUp: () -> Unit = {
        onUpdateSettings { it.copy(northUp = !it.northUp) }
    }
    val onZoomIn: () -> Unit = {
        onUpdateSettings { it.copy(mapZoom = (it.mapZoom + 0.5f).coerceAtMost(18.5f)) }
    }
    val onZoomOut: () -> Unit = {
        onUpdateSettings { it.copy(mapZoom = (it.mapZoom - 0.5f).coerceAtLeast(12f)) }
    }
    val onWeatherClick: () -> Unit = {
        if (state.weatherForecast != null) {
            showWeatherForecast = true
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        val mapBottomSafe = 0.04f
        val mapLeftSafe = 0f

        // 1. Full-bleed center-locked 3D map — registered as the Haze frosted-glass backdrop source.
        ButcherMapView(
            location = state.location,
            camera = camera,
            tileCache = tileCache,
            online = state.online,
            recenterNonce = recenterNonce,
            onMapTouch = { mapTouchNonce++ },
            onFollowChange = { following -> isFollowing = following },
            bottomSafeFraction = mapBottomSafe,
            leftSafeFraction = mapLeftSafe,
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

        // 2. Flagship v0.3 Monochrome Bottom Console + Borderless Top-Left Status
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Box(modifier = Modifier.align(Alignment.TopStart)) {
                ScaledWidget(scale = state.settings.effectiveScale(state.settings.statusBarScale)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BorderlessTopStatus(
                            nowEpochMs = state.nowEpochMs,
                            settings = state.settings,
                            weather = state.weather,
                            onWeatherClick = onWeatherClick,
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

            AnimatedVisibility(
                visible = showMapControls || !isFollowing,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                ScaledWidget(scale = state.settings.effectiveScale(state.settings.mapControlsScale)) {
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

            Box(modifier = Modifier.align(Alignment.BottomStart)) {
                ScaledWidget(scale = state.settings.effectiveScale(state.settings.speedometerScale)) {
                    SplitSpeedometerCard(
                        speedFloat = state.displaySpeedFloat,
                        speedInt = state.displaySpeed,
                        useMph = state.useMph,
                        speedLimit = state.speedLimitDisplay,
                        overspeedBufferUnits = state.settings.overspeedBufferUnits,
                        hazeState = hazeState,
                        onClick = { showTripStats = true },
                    )
                }
            }

            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                SplitMediaDockCard(
                    state = state,
                    musicVisible = musicVisible,
                    hazeState = hazeState,
                    onTripClick = { showTripStats = true },
                    onLaunchApp = onLaunchApp,
                    onLaunchShortcut = onLaunchDockShortcut,
                    onReorderDock = onReorderDock,
                    onOpenDrawer = { showDrawer = true },
                    onOpenSettings = { showSettings = true },
                    onMusicPlayPause = onMusicPlayPause,
                    onMusicNext = onMusicNext,
                    onMusicPrev = onMusicPrev,
                    onMusicSeek = onMusicSeek,
                    onOpenMediaAccess = onOpenMediaAccessSettings,
                )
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
            onToggleDockPin = onToggleDockPin,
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
internal fun ScaledWidget(
    scale: Float,
    content: @Composable () -> Unit,
) {
    val clamped = scale.coerceIn(0.65f, 1.85f)
    val base = LocalDensity.current
    val scaled =
        remember(base, clamped) {
            Density(density = base.density * clamped, fontScale = base.fontScale)
        }
    CompositionLocalProvider(LocalDensity provides scaled, content = content)
}

@Composable
internal fun BorderlessTopStatus(
    nowEpochMs: Long,
    settings: ButcherSettings,
    weather: WeatherSnapshot?,
    onWeatherClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val themeSpec = LocalButcherThemeSpec.current
    val clock = rememberClockDisplayParts(nowEpochMs, settings.clockFormat)
    val scrimColor =
        if (themeSpec.isDark) {
            Color(0xFF0C0F14).copy(alpha = 0.72f)
        } else {
            Color(0xFFF1F5F9).copy(alpha = 0.78f)
        }

    Column(
        modifier =
            modifier
                .background(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(scrimColor, Color.Transparent),
                        ),
                    shape = RoundedCornerShape(16.dp),
                ).padding(start = 6.dp, end = 24.dp, top = 4.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = clock.timeDigits,
                style =
                    TextStyle(
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
            )
            if (clock.amPm.isNotEmpty()) {
                Text(
                    text = clock.amPm,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }

        if (settings.showDateWithClock) {
            Text(
                text = clock.dateText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (settings.showWeather && weather != null) {
            val useF = settings.resolveUseFahrenheit()
            val tempDisplay = celsiusToDisplayTemp(weather.temperatureC, useF)
            val unit = if (useF) "°F" else "°C"
            Row(
                modifier =
                    Modifier
                        .padding(top = 3.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onWeatherClick)
                        .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = weatherSymbolIcon(weather.symbolCode),
                    contentDescription = "Weather forecast",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "$tempDisplay$unit",
                    style =
                        TextStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                )
            }
        }
    }
}

@Composable
internal fun SplitSpeedometerCard(
    speedFloat: Float,
    speedInt: Int,
    useMph: Boolean,
    speedLimit: Int?,
    overspeedBufferUnits: Int,
    hazeState: HazeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animatedSpeed by animateFloatAsState(
        targetValue = speedFloat,
        animationSpec = tween(durationMillis = 620, easing = LinearEasing),
        label = "speedometer_radial_glide",
    )
    val shownSpeed = animatedSpeed.roundToInt().coerceAtLeast(0)
    val exceeded =
        speedLimit != null && overspeedBufferUnits > 0 && speedInt > speedLimit + overspeedBufferUnits
    val activeColor = if (exceeded) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface
    val inactiveTickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    val cardShape = RoundedCornerShape(18.dp)
    val gaugeCeiling =
        if (useMph) {
            maxOf(100f, (speedLimit?.toFloat() ?: 80f) * 1.4f)
        } else {
            maxOf(160f, (speedLimit?.toFloat() ?: 120f) * 1.4f)
        }
    val progressFraction = (animatedSpeed / gaugeCeiling).coerceIn(0f, 1f)
    val isMoving = animatedSpeed >= 0.5f

    Row(
        modifier =
            modifier
                .widthIn(min = if (speedLimit != null) 292.dp else 224.dp)
                .height(160.dp)
                .butcherGlass(shape = cardShape, hazeState = hazeState)
                .clickable(onClick = onClick)
                .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
    ) {
        Box(
            modifier = Modifier.size(width = 184.dp, height = 140.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height * 0.56f
                val outerR = minOf(size.width, size.height) * 0.485f
                val totalTicks = 60
                val startDeg = 144f
                val sweepDeg = 252f
                val activeTickCount = (progressFraction * totalTicks).roundToInt()

                for (i in 0..totalTicks) {
                    val frac = i.toFloat() / totalTicks.toFloat()
                    val rad = (startDeg + frac * sweepDeg) * PI / 180.0
                    val cosA = cos(rad).toFloat()
                    val sinA = sin(rad).toFloat()
                    val isMajor = i % 10 == 0
                    val tickLen = if (isMajor) 11.5.dp.toPx() else 8.5.dp.toPx()
                    val innerR = outerR - tickLen
                    val isLit = isMoving && i <= activeTickCount
                    drawLine(
                        color = if (isLit) activeColor else inactiveTickColor,
                        start = Offset(cx + innerR * cosA, cy + innerR * sinA),
                        end = Offset(cx + outerR * cosA, cy + outerR * sinA),
                        strokeWidth = if (isLit) 1.75.dp.toPx() else 1.35.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Crisp radial pointer at interpolated speed (cleanly tucked at 0)
                val needleRad = (startDeg + progressFraction * sweepDeg) * PI / 180.0
                val nCos = cos(needleRad).toFloat()
                val nSin = sin(needleRad).toFloat()
                val needleOuter = outerR + (if (isMoving) 6.dp else 2.dp).toPx()
                val needleInner = outerR - (if (isMoving) 18.dp else 10.dp).toPx()
                if (isMoving) {
                    drawLine(
                        color = activeColor.copy(alpha = 0.24f),
                        start = Offset(cx + needleInner * nCos, cy + needleInner * nSin),
                        end = Offset(cx + needleOuter * nCos, cy + needleOuter * nSin),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawLine(
                    color = if (isMoving) activeColor else activeColor.copy(alpha = 0.65f),
                    start = Offset(cx + needleInner * nCos, cy + needleInner * nSin),
                    end = Offset(cx + needleOuter * nCos, cy + needleOuter * nSin),
                    strokeWidth = (if (isMoving) 2.4.dp else 1.8.dp).toPx(),
                    cap = StrokeCap.Round,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 14.dp),
            ) {
                Text(
                    text = shownSpeed.toString(),
                    style =
                        TextStyle(
                            fontSize = 58.sp,
                            lineHeight = 58.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.8).sp,
                            fontFeatureSettings = "tnum",
                            color = activeColor,
                        ),
                )
                Text(
                    text = stringResource(if (useMph) R.string.unit_mph else R.string.unit_kmh).uppercase(Locale.US),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.4.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                )
            }
        }

        if (speedLimit != null) {
            SpeedLimitBadge(speedLimit = speedLimit, size = 58.dp)
        }
    }
}

@Composable
internal fun SplitMediaDockCard(
    state: DashboardUiState,
    musicVisible: Boolean,
    hazeState: HazeState,
    onTripClick: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchShortcut: (DockShortcutKind) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onMusicPlayPause: () -> Unit,
    onMusicNext: () -> Unit,
    onMusicPrev: () -> Unit,
    onMusicSeek: (Long) -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val themeSpec = LocalButcherThemeSpec.current
    val showMusic =
        !state.music.hasListenerPermission || (state.music.hasActiveSession && musicVisible)
    val showTrip = !showMusic && state.settings.showTripWhenIdle

    val cardShape = RoundedCornerShape(18.dp)
    val innerShape = RoundedCornerShape(12.dp)
    val innerBg =
        if (themeSpec.isDark) {
            Color.White.copy(alpha = 0.065f)
        } else {
            Color.White.copy(alpha = 0.45f)
        }
    val innerBorder = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.11f)

    Column(
        modifier =
            modifier
                .width(336.dp)
                .height(160.dp)
                .butcherGlass(shape = cardShape, hazeState = hazeState)
                .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(innerShape)
                    .background(innerBg)
                    .border(width = 0.8.dp, color = innerBorder, shape = innerShape)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            ScaledWidget(scale = state.settings.effectiveScale(state.settings.musicScale)) {
                when {
                    showMusic -> {
                        ConsoleMusicSection(
                            music = state.music,
                            onPlayPause = onMusicPlayPause,
                            onNext = onMusicNext,
                            onPrev = onMusicPrev,
                            onSeek = onMusicSeek,
                            onOpenMediaAccess = onOpenMediaAccess,
                        )
                    }

                    showTrip -> {
                        ConsoleTripStatsSection(
                            tripStats = state.tripStats,
                            useMph = state.useMph,
                            onClick = onTripClick,
                        )
                    }

                    else -> {
                        ConsoleIdleMediaPlaceholder(onClick = onTripClick)
                    }
                }
            }
        }

        ScaledWidget(scale = state.settings.effectiveScale(state.settings.dockScale)) {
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
                spacing = 8.dp,
                withGlassContainer = false,
            )
        }
    }
}

@Composable
private fun ConsoleIdleMediaPlaceholder(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Lucide.Music,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "No media playing",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Tap for trip stats",
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ConsoleTripStatsSection(
    tripStats: TripStats,
    useMph: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(tripStats.startedAtElapsedMs) {
        while (true) {
            nowElapsed = SystemClock.elapsedRealtime()
            delay(5_000L)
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
    val totalMin = (elapsedMs / 60_000L).coerceAtLeast(0L)
    val timeText =
        if (totalMin >= 60L) {
            "${totalMin / 60L}h ${totalMin % 60L}m"
        } else {
            "${totalMin}m"
        }
    val avgMps = if (elapsedSec >= 5.0) (tripStats.distanceMeters / elapsedSec).toFloat() else 0f
    val avgDisplay = mpsToDisplaySpeed(avgMps, useMph)
    val speedUnit = if (useMph) "mph" else "km/h"

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        ConsoleTripMetric(value = distanceText, label = "DISTANCE")
        ConsoleTripMetric(value = timeText, label = "TIME")
        ConsoleTripMetric(value = "$avgDisplay $speedUnit", label = "AVG")
    }
}

@Composable
private fun ConsoleTripMetric(
    value: String,
    label: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style =
                TextStyle(
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            maxLines = 1,
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun ConsoleMusicSection(
    music: MusicState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val themeSpec = LocalButcherThemeSpec.current
    var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(music.isPlaying, music.positionUpdateElapsedMs) {
        nowElapsedMs = SystemClock.elapsedRealtime()
        while (music.isPlaying) {
            delay(1_000L)
            nowElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    var scrubFraction by remember(music.title, music.durationMs) { mutableStateOf<Float?>(null) }

    if (!music.hasListenerPermission) {
        Row(
            modifier =
                modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenMediaAccess)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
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
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        return
    }

    val artworkBitmap = remember(music.artwork) { music.artwork?.asImageBitmap() }
    val currentPosMs = music.currentPositionMs(nowElapsedMs)
    val hasDuration = music.durationMs > 0L
    val liveProgress =
        if (hasDuration) {
            (currentPosMs.toFloat() / music.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    val displayProgress = scrubFraction ?: liveProgress
    val displayPosMs =
        if (hasDuration && scrubFraction != null) {
            (displayProgress * music.durationMs).roundToLong()
        } else {
            currentPosMs
        }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (artworkBitmap != null) {
            Image(
                bitmap = artworkBitmap,
                contentDescription = music.title,
                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(9.dp)),
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Lucide.Music,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = music.title.ifBlank { "Playing" },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (music.artist.isNotBlank()) {
                        Text(
                            text = music.artist,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Lucide.SkipBack,
                            contentDescription = "Previous",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(onClick = onPlayPause, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                            contentDescription = if (music.isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Lucide.SkipForward,
                            contentDescription = "Next",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            SlimProgressTrack(
                progress = displayProgress,
                activeColor = themeSpec.accent,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                seekEnabled = hasDuration,
                isScrubbing = scrubFraction != null,
                onScrubChange = { frac -> scrubFraction = frac },
                onScrubCommit = { frac ->
                    scrubFraction = null
                    if (hasDuration) {
                        onSeek((frac * music.durationMs).roundToLong())
                    }
                },
                onScrubCancel = { scrubFraction = null },
                modifier = Modifier.fillMaxWidth().height(12.dp),
            )
            val timeSummary =
                if (hasDuration) {
                    "${formatSongTime(displayPosMs)} / ${formatSongTime(music.durationMs)}"
                } else {
                    "${formatSongTime(displayPosMs)} / LIVE"
                }
            Text(
                text = timeSummary,
                style =
                    TextStyle(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Normal,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    ),
            )
        }
    }
}

@Composable
internal fun SlimProgressTrack(
    progress: Float,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    seekEnabled: Boolean = false,
    isScrubbing: Boolean = false,
    onScrubChange: (Float) -> Unit = {},
    onScrubCommit: (Float) -> Unit = {},
    onScrubCancel: () -> Unit = {},
) {
    val latestOnChange by rememberUpdatedState(onScrubChange)
    val latestOnCommit by rememberUpdatedState(onScrubCommit)
    val latestOnCancel by rememberUpdatedState(onScrubCancel)
    var lastDragFraction by remember { mutableFloatStateOf(progress) }

    val seekModifier =
        if (seekEnabled) {
            Modifier
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        if (size.width > 0) {
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            latestOnCommit(frac)
                        }
                    }
                }.pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (size.width > 0) {
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                lastDragFraction = frac
                                latestOnChange(frac)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (size.width > 0) {
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                lastDragFraction = frac
                                latestOnChange(frac)
                            }
                        },
                        onDragEnd = {
                            latestOnCommit(lastDragFraction)
                        },
                        onDragCancel = {
                            latestOnCancel()
                        },
                    )
                }
        } else {
            Modifier
        }

    Canvas(modifier = modifier.then(seekModifier)) {
        val centerY = size.height / 2f
        val strokePx = 3.dp.toPx()
        val thumbRadius = (if (isScrubbing) 6.5.dp else 4.5.dp).toPx()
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
        if (clamped > 0f || isScrubbing) {
            drawLine(
                color = activeColor,
                start = Offset(0f, centerY),
                end = Offset(fillEndX, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            if (isScrubbing) {
                drawCircle(
                    color = activeColor,
                    radius = thumbRadius,
                    center = Offset(fillEndX, centerY),
                )
            }
        }
    }
}

@Composable
internal fun GraphiteMapControls(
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
                .butcherGlass(shape = RoundedCornerShape(14.dp), hazeState = hazeState)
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
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 580.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(14.dp),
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
                        text =
                            "Grant these permissions so GPS speed, media controls, " +
                                "and the home button work right away.",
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
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(14.dp),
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
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(14.dp),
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
                    TripMetricTile(
                        label = "Avg Speed",
                        value = "$avgDisplay $speedUnit",
                        modifier = Modifier.weight(1f),
                    )
                    TripMetricTile(
                        label = "Max Speed",
                        value = "$maxDisplay $speedUnit",
                        modifier = Modifier.weight(1f),
                    )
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
            color = MaterialTheme.colorScheme.onSurface,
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
internal fun GraphiteLocationPromptPill(
    hazeState: HazeState,
    onRequestLocationPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .butcherGlass(shape = RoundedCornerShape(8.dp), hazeState = hazeState)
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

internal fun outlineIconForShortcut(kind: DockShortcutKind): ImageVector =
    when (kind) {
        DockShortcutKind.PHONE -> Lucide.Phone
        DockShortcutKind.VOICE -> Lucide.Mic
        DockShortcutKind.VIDEO -> Lucide.Tv
        DockShortcutKind.VEHICLE -> Lucide.Car
    }

internal fun outlineIconForApp(app: AppEntry): ImageVector {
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

internal fun weatherSymbolIcon(symbolCode: String): ImageVector {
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
