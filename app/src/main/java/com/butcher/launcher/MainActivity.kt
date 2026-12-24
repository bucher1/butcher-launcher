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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.butcher.launcher.ui.dashboard.DashboardScreen
import com.butcher.launcher.ui.dashboard.HomeViewModel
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            ButcherTheme(themeMode = state.settings.themeMode) {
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
                }
                DashboardScreen(
                    state = state,
                    tileCache = viewModel.mapCacheManager.cache,
                    onUpdateSettings = viewModel::updateSettings,
                    onResetAllSettings = viewModel::resetAllSettings,
                    onToggleDockPin = viewModel::toggleDockPin,
                    onResetDock = viewModel::resetDock,
                    onLaunchApp = viewModel::launchApp,
                    onMusicPlayPause = viewModel.musicRepo::togglePlayPause,
                    onMusicNext = viewModel.musicRepo::skipNext,
                    onMusicPrev = viewModel.musicRepo::skipPrevious,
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
                    onCacheBahrain = viewModel::cacheBahrain,
                    onCacheCurrentArea = viewModel::cacheCurrentArea,
                    onRefreshSpeedLimits = viewModel::refreshSpeedLimits,
                    onCancelMapCache = viewModel::cancelMapCache,
                    onClearMapCache = viewModel::clearMapCache,
                )
            }
        }
    }
}
