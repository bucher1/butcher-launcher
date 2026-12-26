package com.butcher.launcher

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.butcher.launcher.ui.dashboard.DashboardScreen
import com.butcher.launcher.ui.dashboard.HomeViewModel
import com.butcher.launcher.ui.theme.ButcherGlassConfig
import com.butcher.launcher.ui.theme.ButcherTheme
import com.butcher.launcher.ui.theme.LocalButcherDarkTheme

class MainActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels()

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            viewModel.notifyLocationPermissionChanged()
        }

    override fun onStart() {
        super.onStart()
        viewModel.setForeground(true)
    }

    override fun onStop() {
        viewModel.setForeground(false)
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBarsImmersive()
        }
    }

    private fun hideSystemBarsImmersive() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemBarsImmersive()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            ButcherTheme(
                themePreset = state.settings.themePreset,
                dayThemePreset = state.settings.dayThemePreset,
                nightThemePreset = state.settings.nightThemePreset,
                autoDayNight = state.settings.autoDayNightTheme,
                locationLat = state.location?.latitude,
                locationLon = state.location?.longitude,
                nowEpochMs = state.nowEpochMs,
                glassConfig =
                    ButcherGlassConfig(
                        style = state.settings.glassStyle,
                        customColorArgb = state.settings.customGlassColorArgb,
                        opacity = state.settings.glassOpacity,
                        blurDp = state.settings.glassBlurDp,
                        borderAlpha = state.settings.glassBorderAlpha,
                        cornerRadiusDp = state.settings.cardCornerRadiusDp,
                    ),
            ) {
                val isDark = LocalButcherDarkTheme.current
                LaunchedEffect(isDark) {
                    val barStyle =
                        if (isDark) {
                            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                            )
                        }
                    enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                    hideSystemBarsImmersive()
                }
                DashboardScreen(
                    state = state,
                    tileCache = viewModel.mapCacheManager.cache,
                    onUpdateSettings = viewModel::updateSettings,
                    onResetAllSettings = viewModel::resetAllSettings,
                    onToggleDockPin = viewModel::toggleDockPin,
                    onToggleDrawerPin = viewModel::toggleDrawerPin,
                    onReorderDock = viewModel::reorderDock,
                    onResetDock = viewModel::resetDock,
                    onToggleHiddenPackage = viewModel::toggleHiddenPackage,
                    onOpenAppInfo = viewModel::openAppInfo,
                    onOpenSelfAppInfo = viewModel::openSelfAppInfo,
                    onUninstallApp = viewModel::uninstallApp,
                    onOpenHomeLauncherSettings = viewModel::openHomeLauncherSettings,
                    onCompleteOnboarding = viewModel::completeOnboarding,
                    onResetTrip = viewModel::resetTrip,
                    onLaunchApp = viewModel::launchApp,
                    onLaunchDockShortcut = viewModel::launchDockShortcut,
                    onMusicPlayPause = viewModel.musicRepo::togglePlayPause,
                    onMusicNext = viewModel.musicRepo::skipNext,
                    onMusicPrev = viewModel.musicRepo::skipPrevious,
                    onMusicSeek = viewModel.musicRepo::seekTo,
                    onMusicSeekBy = viewModel.musicRepo::seekBy,
                    onOpenMediaAccessSettings = {
                        try {
                            startActivity(viewModel.musicRepo.openListenerSettingsIntent())
                        } catch (_: Exception) {
                            // Device does not expose notification listener settings.
                        }
                    },
                    onRequestLocationPermission = {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    },
                    onCacheGccCountry = viewModel::cacheGccCountry,
                    onUpdateAllNow = viewModel::updateAllNow,
                    onCancelMapCache = viewModel::cancelMapCache,
                    onClearMapCache = viewModel::clearMapCache,
                )
            }
        }
    }
}
