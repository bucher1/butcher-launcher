package com.butcher.launcher.ui.dashboard

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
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
import com.butcher.launcher.core.apps.DockShortcutKind
import com.butcher.launcher.core.common.celsiusToDisplayTemp
import com.butcher.launcher.core.map.GccRegion
import com.butcher.launcher.core.map.OfflineMapTileCache
import com.butcher.launcher.core.settings.ButcherSettings
import com.butcher.launcher.core.settings.ClockFormatPreference
import com.butcher.launcher.core.weather.WeatherForecastSummary
import com.butcher.launcher.core.weather.WeatherSnapshot
import com.butcher.launcher.ui.drawer.AppDrawerSheet
import com.butcher.launcher.ui.map.ButcherMapView
import com.butcher.launcher.ui.map.MapCameraParams
import com.butcher.launcher.ui.settings.SettingsSheet
import com.butcher.launcher.ui.theme.LocalButcherGlassConfig
import com.butcher.launcher.ui.theme.butcherGlass
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.CloudDrizzle
import com.composables.icons.lucide.CloudFog
import com.composables.icons.lucide.CloudLightning
import com.composables.icons.lucide.CloudMoon
import com.composables.icons.lucide.CloudMoonRain
import com.composables.icons.lucide.CloudRain
import com.composables.icons.lucide.CloudRainWind
import com.composables.icons.lucide.CloudSnow
import com.composables.icons.lucide.CloudSun
import com.composables.icons.lucide.CloudSunRain
import com.composables.icons.lucide.House
import com.composables.icons.lucide.LocateFixed
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Navigation
import com.composables.icons.lucide.Phone
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.Wind
import com.composables.icons.lucide.X
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAP_CONTROLS_HIDE_MS = 6_000L
internal const val WINDY_THRESHOLD_KMH = 24

@Composable
internal fun DashboardScreen(
    state: DashboardUiState,
    tileCache: OfflineMapTileCache,
    onUpdateSettings: ((ButcherSettings) -> ButcherSettings) -> Unit,
    onResetAllSettings: () -> Unit,
    onToggleDrawerPin: (String) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onResetDock: () -> Unit,
    onToggleHiddenPackage: (String) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onOpenSelfAppInfo: () -> Unit,
    onUninstallApp: (String) -> Unit,
    onOpenHomeLauncherSettings: () -> Unit,
    onCompleteOnboarding: () -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchDockShortcut: (DockShortcutKind) -> Unit,
    onMusicPlayPause: () -> Unit,
    onMusicNext: () -> Unit,
    onMusicPrev: () -> Unit,
    onMusicSeek: (Long) -> Unit,
    onOpenMediaAccessSettings: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onCacheGccCountry: (GccRegion) -> Unit,
    onRefreshWeather: () -> Unit,
    onUpdateAllNow: () -> Unit,
    onCancelMapCache: () -> Unit,
    onClearMapCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hazeState = rememberHazeState()
    var showDrawer by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showWeatherForecast by remember { mutableStateOf(false) }
    var showExpandedMusic by remember { mutableStateOf(false) }
    var showScreensaver by remember { mutableStateOf(false) }
    var isFollowing by remember { mutableStateOf(true) }
    var recenterNonce by remember { mutableIntStateOf(0) }
    var mapTouchNonce by remember { mutableIntStateOf(0) }
    var showMapControls by remember { mutableStateOf(false) }
    var manualZoomOffset by remember { mutableFloatStateOf(0f) }
    val zoomController = remember { SpeedAdaptiveZoomController() }
    var heldAutoZoom by remember { mutableFloatStateOf(state.settings.mapZoom) }

    LaunchedEffect(state.settings.mapZoom) {
        manualZoomOffset = 0f
        zoomController.reset(state.settings.mapZoom)
        heldAutoZoom = state.settings.mapZoom
    }

    LaunchedEffect(mapTouchNonce, isFollowing) {
        if (mapTouchNonce > 0 || !isFollowing) {
            showMapControls = true
            if (isFollowing) {
                delay(MAP_CONTROLS_HIDE_MS)
                showMapControls = false
            }
        }
    }

    val targetBaseZoom = (state.settings.mapZoom + manualZoomOffset).coerceIn(12f, 18.5f)
    val autoZoomActive = state.settings.autoZoomBySpeed && isFollowing && manualZoomOffset == 0f
    val rawTargetZoom =
        effectiveSpeedAdaptiveZoom(
            baseZoom = targetBaseZoom,
            speedMps = state.speedMps,
            autoZoomEnabled = autoZoomActive,
        )
    LaunchedEffect(rawTargetZoom, autoZoomActive, recenterNonce) {
        if (!autoZoomActive) {
            zoomController.reset(rawTargetZoom)
            heldAutoZoom = rawTargetZoom
            return@LaunchedEffect
        }
        val now = SystemClock.elapsedRealtime()
        heldAutoZoom = zoomController.update(rawTargetZoom, now)
        val waitMs = zoomController.remainingHoldMs(now)
        if (waitMs > 0L) {
            delay(waitMs)
            heldAutoZoom = zoomController.update(rawTargetZoom, SystemClock.elapsedRealtime())
        }
    }
    val effectiveZoom = if (autoZoomActive) heldAutoZoom else rawTargetZoom
    val effectiveTiltDeg =
        effectiveHighwayPitchDeg(
            baseTiltDeg = state.settings.mapTiltDeg,
            speedMps = state.speedMps,
            adaptiveEnabled = state.settings.autoZoomBySpeed && isFollowing,
        )
    val camera =
        MapCameraParams(
            zoom = effectiveZoom,
            tiltDeg = effectiveTiltDeg,
            northUp = state.settings.northUp,
            show3dBuildings = state.settings.show3dBuildings,
        )

    val onRecenter: () -> Unit = {
        manualZoomOffset = 0f
        val recenterZoom =
            effectiveSpeedAdaptiveZoom(
                baseZoom = state.settings.mapZoom,
                speedMps = state.speedMps,
                autoZoomEnabled = state.settings.autoZoomBySpeed,
            )
        zoomController.reset(recenterZoom)
        heldAutoZoom = recenterZoom
        isFollowing = true
        recenterNonce++
    }
    val onToggleNorthUp: () -> Unit = {
        mapTouchNonce++
        onUpdateSettings { it.copy(northUp = !it.northUp) }
    }
    val onZoomIn: () -> Unit = {
        mapTouchNonce++
        val next = (state.settings.mapZoom + manualZoomOffset + 0.5f).coerceAtMost(18.5f)
        manualZoomOffset = next - state.settings.mapZoom
    }
    val onZoomOut: () -> Unit = {
        mapTouchNonce++
        val next = (state.settings.mapZoom + manualZoomOffset - 0.5f).coerceAtLeast(12f)
        manualZoomOffset = next - state.settings.mapZoom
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
            onBearingChange = {},
            bottomSafeFraction = mapBottomSafe,
            leftSafeFraction = mapLeftSafe,
            speedMps = state.speedMps,
            mapStylePreset = state.settings.mapStylePreset,
            clockSyncNonce = state.clockSyncNonce,
            isObscured = showExpandedMusic || showScreensaver,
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
            } else if (!state.music.hasActiveSession) {
                musicVisible = false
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
            val showLeftMusic =
                !state.music.hasListenerPermission || (state.music.hasActiveSession && musicVisible)

            // Left HUD stack: unified top-left time/date/weather, music card tucked lower
            // above the speedometer, and bottom-left Classic Stacked speedometer.
            Column(
                modifier = Modifier.align(Alignment.TopStart).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start,
            ) {
                ScaledWidget(scale = state.settings.effectiveScale(state.settings.statusBarScale)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CompactTopStatusPill(
                            nowEpochMs = state.nowEpochMs,
                            settings = state.settings,
                            weather = state.weather,
                            hazeState = hazeState,
                            onClockClick = { showScreensaver = true },
                            onWeatherClick = onWeatherClick,
                        )
                        if (!state.hasLocationPermission) {
                            GraphiteLocationPromptPill(
                                hazeState = hazeState,
                                onRequestLocationPermission = onRequestLocationPermission,
                            )
                        } else if (state.isSpoofFiltered) {
                            GpsInterferencePill(hazeState = hazeState)
                        } else if (!state.hasLiveGpsFix) {
                            GpsAcquiringPill(hazeState = hazeState)
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    SpeedometerCardHost(
                        state = state,
                        hazeState = hazeState,
                    )
                    AnimatedVisibility(
                        visible = showLeftMusic,
                        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
                    ) {
                        ScaledWidget(scale = state.settings.effectiveScale(state.settings.musicScale)) {
                            CompactInlineMusicCard(
                                music = state.music,
                                hazeState = hazeState,
                                onPlayPause = onMusicPlayPause,
                                onNext = onMusicNext,
                                onPrev = onMusicPrev,
                                onSeek = onMusicSeek,
                                onOpenMediaAccess = onOpenMediaAccessSettings,
                                onExpand = { showExpandedMusic = true },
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

            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                SplitMediaDockCard(
                    state = state,
                    hazeState = hazeState,
                    onLaunchApp = onLaunchApp,
                    onLaunchShortcut = onLaunchDockShortcut,
                    onReorderDock = onReorderDock,
                    onOpenDrawer = { showDrawer = true },
                    onOpenSettings = { showSettings = true },
                )
            }
        }

        AnimatedVisibility(
            visible = showExpandedMusic,
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(180)),
        ) {
            ExpandedCarPlayMusicOverlay(
                music = state.music,
                onPlayPause = onMusicPlayPause,
                onNext = onMusicNext,
                onPrev = onMusicPrev,
                onSeek = onMusicSeek,
                onDismiss = { showExpandedMusic = false },
            )
        }

        AnimatedVisibility(
            visible = showScreensaver,
            enter = fadeIn(animationSpec = tween(260)),
            exit = fadeOut(animationSpec = tween(200)),
        ) {
            StealthClockScreensaverOverlay(
                state = state,
                onDismiss = { showScreensaver = false },
            )
        }

        if (showSettings) {
            SettingsSheet(
                state = state,
                hazeState = hazeState,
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

    if (state.showFirstLaunchOnboarding) {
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
            useMph = state.useMph,
            clockFormat = state.settings.clockFormat,
            online = state.online,
            nowEpochMs = state.nowEpochMs,
            isRefreshing = state.isWeatherRefreshing,
            onRefresh = onRefreshWeather,
            onDismiss = { showWeatherForecast = false },
        )
    }

    if (showDrawer) {
        AppDrawerSheet(
            apps = state.installedApps,
            drawerPinnedPackages = state.settings.drawerPinnedPackages,
            hiddenPackages = state.settings.hiddenPackages,
            onLaunchApp = onLaunchApp,
            onToggleDrawerPin = onToggleDrawerPin,
            onToggleHide = onToggleHiddenPackage,
            onOpenAppInfo = onOpenAppInfo,
            onUninstallApp = onUninstallApp,
            onDismiss = { showDrawer = false },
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
internal fun CompactTopStatusPill(
    nowEpochMs: Long,
    settings: ButcherSettings,
    weather: WeatherSnapshot?,
    hazeState: HazeState,
    onClockClick: () -> Unit,
    onWeatherClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clock = rememberClockDisplayParts(nowEpochMs, settings.clockFormat, LocalLocale.current.platformLocale)
    val pillShape = RoundedCornerShape(LocalButcherGlassConfig.current.cornerRadiusDp.dp)
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val isNightFallback = isLocalNightHour(nowEpochMs)
    val weatherVisual =
        if (settings.showWeather && weather != null) {
            resolveWeatherVisual(
                symbolCode = weather.symbolCode,
                isNightFallback = isNightFallback,
                windSpeedKmh = weather.windSpeedKmh,
            )
        } else {
            null
        }
    val ambientWeatherGlow by
        animateColorAsState(
            targetValue = weatherVisual?.tint ?: Color.Transparent,
            animationSpec = tween(durationMillis = 450),
            label = "statusWeatherGlow",
        )

    val femtoNumeralStyle =
        TextStyle(
            fontSize = 36.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = (-0.8).sp,
            fontFeatureSettings = "tnum",
            color = MaterialTheme.colorScheme.onSurface,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle =
                LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
        )

    Row(
        modifier =
            modifier
                .heightIn(min = 68.dp)
                .butcherGlass(shape = pillShape, hazeState = hazeState)
                .clip(pillShape)
                .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClockClick)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (settings.showDateWithClock) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = clock.dayOfMonth,
                        style = femtoNumeralStyle,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        Text(
                            text = clock.weekdayName,
                            style =
                                TextStyle(
                                    fontSize = 15.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = clock.monthYear,
                            style =
                                TextStyle(
                                    fontSize = 10.5.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.7.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = clock.timeDigits,
                    style = femtoNumeralStyle,
                    maxLines = 1,
                    softWrap = false,
                )
                if (clock.amPm.isNotEmpty()) {
                    Text(
                        text = clock.amPm,
                        style =
                            TextStyle(
                                fontSize = 12.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.3.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.60f),
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                        modifier = Modifier.padding(bottom = 4.dp),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        if (weather != null && weatherVisual != null) {
            val useF = settings.resolveUseFahrenheit()
            val tempDisplay = celsiusToDisplayTemp(weather.temperatureC, useF)
            val unit = if (useF) "°F" else "°C"
            Box(
                modifier =
                    Modifier
                        .width(1.dp)
                        .height(42.dp)
                        .background(dividerColor),
            )
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onWeatherClick)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .drawBehind {
                                if (ambientWeatherGlow.alpha > 0.005f) {
                                    drawCircle(
                                        brush =
                                            Brush.radialGradient(
                                                colors =
                                                    listOf(
                                                        ambientWeatherGlow.copy(
                                                            alpha = ambientWeatherGlow.alpha * 0.16f,
                                                        ),
                                                        ambientWeatherGlow.copy(
                                                            alpha = ambientWeatherGlow.alpha * 0.05f,
                                                        ),
                                                        Color.Transparent,
                                                    ),
                                                center = center,
                                                radius = size.minDimension * 0.5f,
                                            ),
                                        radius = size.minDimension * 0.5f,
                                        center = center,
                                    )
                                }
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = weatherVisual.icon,
                        contentDescription = weatherVisual.label,
                        tint = weatherVisual.tint,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(
                        text = "$tempDisplay$unit",
                        style =
                            TextStyle(
                                fontSize = 25.sp,
                                lineHeight = 26.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                fontFeatureSettings = "tnum",
                                color = MaterialTheme.colorScheme.onSurface,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle =
                                    LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.Both,
                                    ),
                            ),
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = weatherVisual.label,
                        style =
                            TextStyle(
                                fontSize = 13.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.2.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.64f),
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedometerCardHost(
    state: DashboardUiState,
    hazeState: HazeState,
) {
    ScaledWidget(scale = state.settings.effectiveScale(state.settings.speedometerScale)) {
        ClassicStackedSpeedometerCard(
            speedFloat = state.displaySpeedFloat,
            speedInt = state.displaySpeed,
            useMph = state.useMph,
            speedLimit = state.speedLimitDisplay,
            overspeedBufferUnits = state.settings.overspeedBufferUnits,
            hazeState = hazeState,
        )
    }
}

@Composable
internal fun rememberSmoothSpeed(speedFloat: Float): Int {
    val target = if (speedFloat.isFinite()) speedFloat.coerceAtLeast(0f) else 0f
    val anim = remember { Animatable(target) }
    LaunchedEffect(target) {
        val delta = target - anim.value
        if (abs(delta) < 0.05f) {
            anim.snapTo(target)
        } else {
            val durationMs =
                when {
                    target <= 0.1f -> 220
                    abs(delta) >= 18f -> 950
                    delta < 0f -> 520
                    else -> 980
                }
            anim.animateTo(
                targetValue = target,
                animationSpec = tween<Float>(durationMillis = durationMs, easing = LinearEasing),
            )
        }
    }
    return anim.value.roundToInt().coerceAtLeast(0)
}

@Composable
internal fun ClassicStackedSpeedometerCard(
    speedFloat: Float,
    speedInt: Int,
    useMph: Boolean,
    speedLimit: Int?,
    overspeedBufferUnits: Int,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val shownSpeed = rememberSmoothSpeed(speedFloat)
    val overspeedThreshold =
        speedLimit?.let { limit -> (limit * (1.0 + overspeedBufferUnits / 100.0)).roundToInt() }
    val exceeded =
        overspeedThreshold != null && overspeedBufferUnits > 0 && speedInt > overspeedThreshold
    val activeColor by
        animateColorAsState(
            targetValue = if (exceeded) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface,
            animationSpec = tween(durationMillis = 200),
            label = "speedColor",
        )
    val overspeedBorderColor by
        animateColorAsState(
            targetValue = if (exceeded) Color(0xFFEF4444).copy(alpha = 0.55f) else Color.Transparent,
            animationSpec = tween(durationMillis = 200),
            label = "speedOverspeedBorder",
        )
    val cardShape = RoundedCornerShape(LocalButcherGlassConfig.current.cornerRadiusDp.dp)

    Row(
        modifier =
            modifier
                .height(96.dp)
                .widthIn(min = if (speedLimit != null) 118.dp else 68.dp)
                .butcherGlass(shape = cardShape, hazeState = hazeState)
                .then(
                    if (overspeedBorderColor.alpha > 0.01f) {
                        Modifier.border(width = 1.2.dp, color = overspeedBorderColor, shape = cardShape)
                    } else {
                        Modifier
                    },
                ).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Column(
            modifier = Modifier.widthIn(min = 46.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = shownSpeed.toString(),
                style =
                    TextStyle(
                        fontSize = 54.sp,
                        lineHeight = 52.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-1.5).sp,
                        fontFeatureSettings = "tnum",
                        color = activeColor,
                        textAlign = TextAlign.Center,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle =
                            LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both,
                            ),
                    ),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = stringResource(if (useMph) R.string.unit_mph else R.string.unit_kmh).uppercase(Locale.US),
                style =
                    TextStyle(
                        fontSize = 11.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                maxLines = 1,
            )
        }

        if (speedLimit != null) {
            SpeedLimitBadge(speedLimit = speedLimit, size = 48.dp)
        }
    }
}

@Composable
internal fun SplitMediaDockCard(
    state: DashboardUiState,
    hazeState: HazeState,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchShortcut: (DockShortcutKind) -> Unit,
    onReorderDock: (List<String>) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(LocalButcherGlassConfig.current.cornerRadiusDp.dp)
    val dockMinWidth = (state.dockItems.size * 56 + 24).coerceAtLeast(336).dp

    ScaledWidget(scale = state.settings.effectiveScale(state.settings.dockScale)) {
        Box(
            modifier =
                modifier
                    .width(dockMinWidth)
                    .butcherGlass(shape = cardShape, hazeState = hazeState)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            UnifiedDraggableDock(
                dockItems = state.dockItems,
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
            Modifier.pointerInput(true) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (size.width <= 0) return@awaitEachGesture
                    val startFrac = (down.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    lastDragFraction = startFrac
                    latestOnChange(startFrac)
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        lastDragFraction = frac
                        latestOnChange(frac)
                    }
                    if (cancelled) {
                        latestOnCancel()
                    } else {
                        latestOnCommit(lastDragFraction)
                    }
                }
            }
        } else {
            Modifier
        }

    Canvas(modifier = modifier.then(seekModifier)) {
        val centerY = size.height / 2f
        val strokePx = 2.6.dp.toPx()
        val thumbRadius = (if (isScrubbing) 5.5.dp else 3.8.dp).toPx()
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
            drawCircle(
                color = activeColor,
                radius = thumbRadius,
                center = Offset(fillEndX, centerY),
            )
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
                .butcherGlass(
                    shape =
                        RoundedCornerShape(
                            (LocalButcherGlassConfig.current.cornerRadiusDp - 4f).coerceAtLeast(8f).dp,
                        ),
                    hazeState = hazeState,
                ).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconButton(onClick = onRecenter) {
            Icon(
                imageVector = Lucide.LocateFixed,
                contentDescription = stringResource(R.string.map_recenter),
                tint =
                    if (isFollowing) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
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
                modifier = Modifier.graphicsLayer { rotationZ = -45f },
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
                            "Grant these permissions once so GPS speed, media controls, and Home work right away. " +
                                "You can manage permissions anytime in Settings → System & Offline.",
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
    useMph: Boolean,
    clockFormat: ClockFormatPreference,
    online: Boolean,
    nowEpochMs: Long,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val unit = if (useFahrenheit) "°F" else "°C"
    val locale = LocalLocale.current.platformLocale
    val timeZoneId = TimeZone.getDefault().id
    val use24h = clockFormat == ClockFormatPreference.H24
    val hourFmt = remember(use24h, locale, timeZoneId) { SimpleDateFormat(if (use24h) "HH:00" else "ha", locale) }
    val dayFmt = remember(locale, timeZoneId) { SimpleDateFormat("EEE, d MMM", locale) }
    val sourceSubtitle =
        remember(weather?.fetchedAtEpochMs, online, nowEpochMs) {
            formatWeatherSourceSubtitle(
                fetchedAtEpochMs = weather?.fetchedAtEpochMs,
                online = online,
                nowEpochMs = nowEpochMs,
            )
        }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .heightIn(max = 460.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (weather != null) {
                                val headerVisual =
                                    resolveWeatherVisual(
                                        symbolCode = weather.symbolCode,
                                        isNightFallback = isLocalNightHour(nowEpochMs),
                                        windSpeedKmh = weather.windSpeedKmh,
                                    )
                                Icon(
                                    imageVector = headerVisual.icon,
                                    contentDescription = headerVisual.label,
                                    tint = headerVisual.tint,
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    text = "${celsiusToDisplayTemp(weather.temperatureC, useFahrenheit)}$unit",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = headerVisual.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    text = "Weather Forecast",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            }
                        }
                        if (sourceSubtitle.isNotEmpty()) {
                            Text(
                                text = sourceSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onRefresh, enabled = !isRefreshing && online) {
                            Icon(
                                imageVector = Lucide.RefreshCw,
                                contentDescription = "Refresh weather",
                                tint =
                                    MaterialTheme.colorScheme.onSurface.copy(
                                        alpha = if (isRefreshing || !online) 0.38f else 0.85f,
                                    ),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Lucide.X, contentDescription = "Close forecast")
                        }
                    }
                }

                val metricItems =
                    buildList {
                        weather?.apparentTempC?.let { feelsC ->
                            add("Feels Like" to "${celsiusToDisplayTemp(feelsC, useFahrenheit)}°")
                        }
                        weather?.humidityPct?.let { hum ->
                            add("Humidity" to "$hum%")
                        }
                        weather?.windSpeedKmh?.let { windKmh ->
                            val windVal = (if (useMph) windKmh * 0.621371 else windKmh).roundToInt()
                            val windUnit = if (useMph) "mph" else "km/h"
                            add("Wind" to "$windVal $windUnit")
                        }
                    }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1.15f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (metricItems.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                metricItems.forEach { (label, value) ->
                                    Column(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                                ).padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = value,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }

                        if (summary.hourly.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Next Hours",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(summary.hourly, key = { it.timeEpochMs }) { entry ->
                                        Column(
                                            modifier =
                                                Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                                    ).padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            val isCurrentHour =
                                                entry.timeEpochMs / 3_600_000L == nowEpochMs / 3_600_000L
                                            Text(
                                                text =
                                                    if (isCurrentHour) {
                                                        "Now"
                                                    } else {
                                                        hourFmt.format(Date(entry.timeEpochMs)).lowercase(locale)
                                                    },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            val entryVisual =
                                                resolveWeatherVisual(
                                                    symbolCode = entry.symbolCode,
                                                    isNightFallback = isLocalNightHour(entry.timeEpochMs),
                                                    windSpeedKmh = entry.windSpeedKmh,
                                                )
                                            Icon(
                                                imageVector = entryVisual.icon,
                                                contentDescription = entryVisual.label,
                                                tint = entryVisual.tint,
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
                        }
                    }

                    if (summary.daily.isNotEmpty()) {
                        Column(
                            modifier = Modifier.weight(0.85f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "This Week",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                summary.daily.forEachIndexed { idx, day ->
                                    Row(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                                                ).padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (idx == 0) "Today" else dayFmt.format(Date(day.dayEpochMs)),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                            modifier = Modifier.weight(1f),
                                        )
                                        val dayVisual = resolveWeatherVisual(day.symbolCode, isNightFallback = false)
                                        Icon(
                                            imageVector = dayVisual.icon,
                                            contentDescription = dayVisual.label,
                                            tint = dayVisual.tint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "${celsiusToDisplayTemp(day.minTempC, useFahrenheit)}°",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = " / ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "${celsiusToDisplayTemp(day.maxTempC, useFahrenheit)}$unit",
                                            style = MaterialTheme.typography.bodySmall,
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
    }
}

internal fun formatWeatherSourceSubtitle(
    fetchedAtEpochMs: Long?,
    online: Boolean,
    nowEpochMs: Long,
): String {
    val ageLabel =
        fetchedAtEpochMs
            ?.takeIf { it > 0L }
            ?.let { ts ->
                val mins = ((nowEpochMs - ts).coerceAtLeast(0L) / 60_000L)
                when {
                    mins < 1L -> "Just updated"
                    mins < 60L -> "Updated ${mins}m ago"
                    mins < 24L * 60L -> "Updated ${mins / 60L}h ago"
                    else -> "Updated ${mins / (24L * 60L)}d ago"
                }
            }.orEmpty()
    val parts =
        buildList {
            if (!online) add("Offline cache")
            if (ageLabel.isNotBlank()) add(ageLabel)
        }
    return parts.joinToString(" · ")
}

@Composable
private fun GpsInterferencePill(hazeState: HazeState) {
    Row(
        modifier =
            Modifier
                .butcherGlass(shape = RoundedCornerShape(999.dp), hazeState = hazeState)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF59E0B)),
        )
        Text(
            text = "GPS INTERFERENCE",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GpsAcquiringPill(hazeState: HazeState) {
    Row(
        modifier =
            Modifier
                .butcherGlass(shape = RoundedCornerShape(999.dp), hazeState = hazeState)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444)),
        )
        Text(
            text = "GPS",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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

internal data class WeatherVisualSpec(
    val icon: ImageVector,
    val label: String,
    val tint: Color,
)

internal fun isLocalNightHour(epochMs: Long): Boolean =
    try {
        val hour = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).hour
        hour !in 6..18
    } catch (_: Exception) {
        false
    }

internal fun resolveWeatherVisual(
    symbolCode: String,
    isNightFallback: Boolean = false,
    windSpeedKmh: Double? = null,
): WeatherVisualSpec {
    val code = symbolCode.lowercase(Locale.US)
    val isNight =
        when {
            "night" in code -> true
            "day" in code -> false
            else -> isNightFallback
        }
    val isWindy =
        windSpeedKmh != null && windSpeedKmh.isFinite() && windSpeedKmh.roundToInt() >= WINDY_THRESHOLD_KMH
    return when {
        "thunder" in code -> {
            WeatherVisualSpec(Lucide.CloudLightning, "Storm", Color(0xFFFCD34D))
        }

        "sleet" in code -> {
            WeatherVisualSpec(Lucide.CloudSnow, "Sleet", Color(0xFFBAE6FD))
        }

        "snow" in code -> {
            WeatherVisualSpec(Lucide.CloudSnow, "Snowy", Color(0xFFE0F2FE))
        }

        "rainshowers" in code -> {
            WeatherVisualSpec(
                icon = if (isNight) Lucide.CloudMoonRain else Lucide.CloudSunRain,
                label = "Showers",
                tint = if (isNight) Color(0xFF93C5FD) else Color(0xFF7DD3FC),
            )
        }

        "heavyrain" in code -> {
            WeatherVisualSpec(Lucide.CloudRainWind, "Heavy Rain", Color(0xFF60A5FA))
        }

        "lightrain" in code -> {
            WeatherVisualSpec(
                icon = if (isNight) Lucide.CloudMoonRain else Lucide.CloudDrizzle,
                label = "Light Rain",
                tint = Color(0xFF93C5FD),
            )
        }

        "rain" in code -> {
            WeatherVisualSpec(
                icon = if (isNight) Lucide.CloudMoonRain else Lucide.CloudRain,
                label = "Rainy",
                tint = Color(0xFF60A5FA),
            )
        }

        "drizzle" in code -> {
            WeatherVisualSpec(Lucide.CloudDrizzle, "Drizzle", Color(0xFF93C5FD))
        }

        "dust" in code || "sand" in code -> {
            WeatherVisualSpec(Lucide.Wind, "Dusty", Color(0xFFE2B878))
        }

        "haze" in code -> {
            WeatherVisualSpec(Lucide.CloudFog, "Hazy", Color(0xFFD6CBB8))
        }

        "fog" in code -> {
            WeatherVisualSpec(Lucide.CloudFog, "Foggy", Color(0xFFCBD5E1))
        }

        isWindy -> {
            WeatherVisualSpec(Lucide.Wind, "Windy", Color(0xFFBAE6FD))
        }

        "clearsky" in code -> {
            if (isNight) {
                WeatherVisualSpec(Lucide.Moon, "Clear", Color(0xFFCBD5E1))
            } else {
                WeatherVisualSpec(Lucide.Sun, "Sunny", Color(0xFFFBBF24))
            }
        }

        "fair" in code -> {
            if (isNight) {
                WeatherVisualSpec(Lucide.CloudMoon, "Mostly Clear", Color(0xFFCBD5E1))
            } else {
                WeatherVisualSpec(Lucide.CloudSun, "Mostly Clear", Color(0xFFFDE68A))
            }
        }

        "partlycloudy" in code -> {
            if (isNight) {
                WeatherVisualSpec(Lucide.CloudMoon, "Partly Cloudy", Color(0xFFB8C4D8))
            } else {
                WeatherVisualSpec(Lucide.CloudSun, "Partly Cloudy", Color(0xFFF3E4B8))
            }
        }

        else -> {
            if (isNight) {
                WeatherVisualSpec(Lucide.CloudMoon, "Cloudy", Color(0xFFA8B3C5))
            } else {
                WeatherVisualSpec(Lucide.Cloud, "Cloudy", Color(0xFFD1D5DB))
            }
        }
    }
}
