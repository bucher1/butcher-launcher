package com.butcher.launcher.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import com.butcher.launcher.BuildConfig
import com.butcher.launcher.core.common.butcherUserAgent
import com.butcher.launcher.core.map.OfflineMapTileCache
import com.butcher.launcher.core.settings.MapStylePreset
import com.butcher.launcher.core.settings.VehicleIconStyle
import com.butcher.launcher.ui.theme.LocalButcherThemeSpec
import java.util.Locale

private const val TAG = "ButcherMapView"
private const val APPASSETS_HOST = "appassets.androidplatform.net"
private const val APPASSETS_ORIGIN = "https://$APPASSETS_HOST"
private const val OSM_PAGE_URL = "$APPASSETS_ORIGIN/assets/web/index.html?backend=osm"
private const val DARK_STYLE_URL = "$APPASSETS_ORIGIN/assets/map/standard-dark.json"
private const val LIGHT_STYLE_URL = "$APPASSETS_ORIGIN/assets/map/standard-light.json"
private const val FEMTO_DARK_STYLE_URL = "$APPASSETS_ORIGIN/assets/map/femto-dark.json"
private const val FEMTO_LIGHT_STYLE_URL = "$APPASSETS_ORIGIN/assets/map/femto-light.json"
private const val MARKER_POS_PERCENT = 24f
private const val BOTTOM_SAFE_FRACTION = 0.08f
private const val MAX_FATAL_RELOADS = 2
private val BROWSER_SCHEMES = setOf("http", "https")

internal data class MapCameraParams(
    val zoom: Float,
    val tiltDeg: Float,
    val northUp: Boolean,
    val show3dBuildings: Boolean,
)

internal data class MapColorOverrides(
    val vehicleHex: String = "",
    val roadMajorHex: String = "",
    val roadMinorHex: String = "",
    val backgroundHex: String = "",
    val waterHex: String = "",
    val buildingHex: String = "",
) {
    val hasAny: Boolean
        get() =
            vehicleHex.isNotBlank() ||
                roadMajorHex.isNotBlank() ||
                roadMinorHex.isNotBlank() ||
                backgroundHex.isNotBlank() ||
                waterHex.isNotBlank() ||
                buildingHex.isNotBlank()
}

private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

private fun sanitizeHex(raw: String): String = raw.trim().takeIf { HEX_COLOR_REGEX.matches(it) }.orEmpty()

private fun shiftHexLuminance(
    hex: String,
    delta: Int,
): String {
    val clean = hex.removePrefix("#")
    if (clean.length != 6) return hex
    val r = (clean.substring(0, 2).toInt(16) + delta).coerceIn(0, 255)
    val g = (clean.substring(2, 4).toInt(16) + delta).coerceIn(0, 255)
    val b = (clean.substring(4, 6).toInt(16) + delta).coerceIn(0, 255)
    return "#%02X%02X%02X".format(Locale.US, r, g, b)
}

/**
 * Full-screen MapLibre GL WebView with center-locked camera and dynamic preset recoloring.
 */
@Composable
internal fun ButcherMapView(
    location: Location?,
    camera: MapCameraParams,
    tileCache: OfflineMapTileCache,
    online: Boolean,
    recenterNonce: Int,
    onMapTouch: () -> Unit,
    onFollowChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onBearingChange: (Float) -> Unit = {},
    bottomSafeFraction: Float = BOTTOM_SAFE_FRACTION,
    leftSafeFraction: Float = 0f,
    mapStylePreset: MapStylePreset = MapStylePreset.BUTCHER_DEFAULT,
    vehicleIconStyle: VehicleIconStyle = VehicleIconStyle.STEALTH_CAR,
    colorOverrides: MapColorOverrides = MapColorOverrides(),
    clockSyncNonce: Int = 0,
) {
    val context = LocalContext.current
    val themeSpec = LocalButcherThemeSpec.current
    val mapPalette = themeSpec.mapPalette
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnline by rememberUpdatedState(online)
    val currentLocation by rememberUpdatedState(location)
    val currentCamera by rememberUpdatedState(camera)
    val currentOnFollowChanged by rememberUpdatedState(onFollowChange)
    val currentOnBearingChanged by rememberUpdatedState(onBearingChange)
    val currentOnMapTouch by rememberUpdatedState(onMapTouch)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }
    var rendererGeneration by remember { mutableIntStateOf(0) }
    var fatalReloadCount by remember { mutableIntStateOf(0) }
    var lastHandledRecenterNonce by remember { mutableIntStateOf(recenterNonce) }

    val styleUrl =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> {
                if (mapPalette.useLightBase) LIGHT_STYLE_URL else DARK_STYLE_URL
            }

            MapStylePreset.FEMTO_OPENMAP,
            MapStylePreset.OLED_STEALTH,
            -> {
                if (mapPalette.useLightBase) FEMTO_LIGHT_STYLE_URL else FEMTO_DARK_STYLE_URL
            }
        }
    val usePresetAccent = true
    val customVehicle = sanitizeHex(colorOverrides.vehicleHex)
    val customRoadMajor = sanitizeHex(colorOverrides.roadMajorHex)
    val customRoadMinor = sanitizeHex(colorOverrides.roadMinorHex)
    val customBg = sanitizeHex(colorOverrides.backgroundHex)
    val customWater = sanitizeHex(colorOverrides.waterHex)
    val customBuilding = sanitizeHex(colorOverrides.buildingHex)
    val hasCustomRecolor =
        customRoadMajor.isNotEmpty() ||
            customRoadMinor.isNotEmpty() ||
            customBg.isNotEmpty() ||
            customWater.isNotEmpty() ||
            customBuilding.isNotEmpty()
    // Exact Femto ACCENT Material-3 Blue palette & OLED Stealth pure monochrome palette.
    val presetBgHex =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.bgHex
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#ECEEF4" else "#121318"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#F5F4F0" else "#040405"
        }
    val presetBuildingHex =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.buildingHex
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#E1E2E9" else "#363A46"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#E2E2E0" else "#17181C"
        }
    val baseAccentBg =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.accentBg
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#ECEEF4" else "#121318"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#F5F4F0" else "#040405"
        }
    val baseAccentWater =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.accentWater
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#DBE1FF" else "#29437A"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#DFE4EA" else "#0C0D0F"
        }
    val baseAccentLand =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.accentLand
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#E6E8EE" else "#1A1B20"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#EBEBE6" else "#090A0C"
        }
    val baseAccentRoadMajor =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.accentRoadMajor
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#FAF8FF" else "#C5C6D0"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#1C1C1E" else "#E5E7EB"
        }
    val baseAccentRoadMinor =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.accentRoadMinor
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#E1E2E9" else "#8F9099"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#9CA3AF" else "#2D3036"
        }
    val baseAccentRoadCasing =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.accentRoadCasing
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#757680" else "#1E1F25"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#D4D4D8" else "#020203"
        }
    val baseAccentBuilding =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.accentBuilding
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#E1E2E9" else "#363A46"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#E2E2E0" else "#17181C"
        }
    val baseAccentLabel =
        when (mapStylePreset) {
            MapStylePreset.BUTCHER_DEFAULT -> mapPalette.accentLabel
            MapStylePreset.FEMTO_OPENMAP -> if (mapPalette.useLightBase) "#1A1B20" else "#E3E2E9"
            MapStylePreset.OLED_STEALTH -> if (mapPalette.useLightBase) "#111113" else "#F4F4F5"
        }
    val sendBg = customBg.ifEmpty { baseAccentBg }
    val sendWater = customWater.ifEmpty { baseAccentWater }
    val sendLand = if (customBg.isNotEmpty()) shiftHexLuminance(customBg, 10) else baseAccentLand
    val sendRoadMajor = customRoadMajor.ifEmpty { baseAccentRoadMajor }
    val sendRoadMinor = customRoadMinor.ifEmpty { baseAccentRoadMinor }
    val sendRoadCasing = baseAccentRoadCasing
    val sendBuilding = customBuilding.ifEmpty { baseAccentBuilding }
    val sendLabel = baseAccentLabel
    val defaultMarker = mapPalette.markerHex
    val markerColor = customVehicle.ifEmpty { defaultMarker }
    val buildingColor = customBuilding.ifEmpty { presetBuildingHex }
    val effectiveBg = customBg.ifEmpty { presetBgHex }
    val bgColorInt = remember(effectiveBg) { effectiveBg.toColorInt() }
    val styleKey =
        "${themeSpec.preset.name}:${mapStylePreset.name}:$styleUrl:" +
            "$customBg:$customWater:$customRoadMajor:$customRoadMinor:$customBuilding"
    val currentMarkerColor by rememberUpdatedState(markerColor)
    val currentVehicleIconStyle by rememberUpdatedState(vehicleIconStyle)
    val currentBottomSafe by rememberUpdatedState(bottomSafeFraction)
    val currentLeftSafe by rememberUpdatedState(leftSafeFraction)
    var appliedStyleKey by remember { mutableStateOf("") }
    var initialLoadedStyleUrl by remember { mutableStateOf("") }
    val allowedTileHosts =
        remember {
            OfflineMapTileCache.hostsFromUrls(listOf(BuildConfig.MAP_TILE_HOST))
        }

    DisposableEffect(lifecycleOwner, webViewRef) {
        var pendingResume: Runnable? = null
        val observer =
            LifecycleEventObserver { _, event ->
                val view = webViewRef ?: return@LifecycleEventObserver
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        view.onResume()
                        view.resumeTimers()
                        pendingResume?.let { view.removeCallbacks(it) }
                        val pushResume =
                            Runnable {
                                if (webViewRef !== view) return@Runnable
                                view.evaluateJavascript("window.onHostResume && window.onHostResume()", null)
                                view.evaluateJavascript(
                                    "window.setVehicleIconStyle && " +
                                        "window.setVehicleIconStyle('${currentVehicleIconStyle.jsKey}')",
                                    null,
                                )
                                val fix = currentLocation
                                if (pageLoaded && fix != null) {
                                    val bearing = if (fix.hasBearing()) fix.bearing else 0f
                                    val cam = currentCamera
                                    val script =
                                        "window.updateCamera && window.updateCamera(" +
                                            "${fix.latitude}, ${fix.longitude}, $bearing, ${cam.zoom}, " +
                                            "${cam.tiltDeg}, $MARKER_POS_PERCENT, $currentBottomSafe, 0, " +
                                            "$currentLeftSafe, '$currentMarkerColor')"
                                    view.evaluateJavascript(script, null)
                                }
                            }
                        pendingResume = pushResume
                        pushResume.run()
                        view.postDelayed(pushResume, 350L)
                    }

                    Lifecycle.Event.ON_PAUSE -> {
                        pendingResume?.let { view.removeCallbacks(it) }
                        pendingResume = null
                        view.onPause()
                    }

                    else -> {}
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            val view = webViewRef
            if (view != null) {
                pendingResume?.let { view.removeCallbacks(it) }
            }
            pendingResume = null
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var wasOnline by remember { mutableStateOf(online) }
    LaunchedEffect(online, pageLoaded, webViewRef) {
        val transitionedOnline = online && !wasOnline
        wasOnline = online
        if (transitionedOnline) {
            fatalReloadCount = 0
            tileCache.resetLiveCircuitBreaker()
            if (pageLoaded) {
                webViewRef?.evaluateJavascript("window.refreshTiles && window.refreshTiles()", null)
            }
        }
    }

    LaunchedEffect(clockSyncNonce, pageLoaded, webViewRef) {
        if (clockSyncNonce <= 0) return@LaunchedEffect
        tileCache.resetLiveCircuitBreaker()
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.refreshTiles && window.refreshTiles()", null)
        }
    }

    LaunchedEffect(bgColorInt, webViewRef) {
        webViewRef?.setBackgroundColor(bgColorInt)
    }

    LaunchedEffect(pageLoaded, styleKey, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!pageLoaded) return@LaunchedEffect
        if (styleKey == appliedStyleKey) return@LaunchedEffect
        val isInitialPlainStyle =
            appliedStyleKey.isEmpty() &&
                !usePresetAccent &&
                !hasCustomRecolor &&
                styleUrl == initialLoadedStyleUrl
        appliedStyleKey = styleKey
        if (isInitialPlainStyle) return@LaunchedEffect
        val script =
            "window.setStyleUrl && window.setStyleUrl(" +
                "'$styleUrl'," +
                "'$sendBg'," +
                "'$sendWater'," +
                "'$sendLand'," +
                "'$sendRoadMajor'," +
                "'$sendRoadMinor'," +
                "'$sendRoadCasing'," +
                "'$sendBuilding'," +
                "'$sendLabel'," +
                "false)"
        view.evaluateJavascript(script, null)
    }

    LaunchedEffect(pageLoaded, camera.show3dBuildings, buildingColor, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!pageLoaded) return@LaunchedEffect
        view.evaluateJavascript(
            "window.setFeatures && window.setFeatures(${camera.show3dBuildings}, false, '$buildingColor')",
            null,
        )
    }

    LaunchedEffect(pageLoaded, camera.northUp, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!pageLoaded) return@LaunchedEffect
        view.evaluateJavascript(
            "window.setNorthUp && window.setNorthUp(${camera.northUp})",
            null,
        )
    }

    LaunchedEffect(pageLoaded, vehicleIconStyle, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!pageLoaded) return@LaunchedEffect
        view.evaluateJavascript(
            "window.setVehicleIconStyle && window.setVehicleIconStyle('${vehicleIconStyle.jsKey}')",
            null,
        )
    }

    LaunchedEffect(pageLoaded, recenterNonce, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!pageLoaded || recenterNonce == lastHandledRecenterNonce) return@LaunchedEffect
        lastHandledRecenterNonce = recenterNonce
        view.evaluateJavascript("window.setFollow && window.setFollow(true)", null)
        val fix = currentLocation
        if (fix != null) {
            val bearing = if (fix.hasBearing()) fix.bearing else 0f
            val cam = currentCamera
            val script =
                "window.updateCamera && window.updateCamera(" +
                    "${fix.latitude}, ${fix.longitude}, $bearing, ${cam.zoom}, ${cam.tiltDeg}, " +
                    "$MARKER_POS_PERCENT, $currentBottomSafe, 0, " +
                    "$currentLeftSafe, '$currentMarkerColor')"
            view.evaluateJavascript(script, null)
        }
    }

    LaunchedEffect(
        pageLoaded,
        location,
        camera.zoom,
        camera.tiltDeg,
        markerColor,
        bottomSafeFraction,
        leftSafeFraction,
        webViewRef,
    ) {
        val view = webViewRef ?: return@LaunchedEffect
        val fix = location ?: return@LaunchedEffect
        if (!pageLoaded) return@LaunchedEffect
        val bearing = if (fix.hasBearing()) fix.bearing else 0f
        val script =
            "window.updateCamera && window.updateCamera(" +
                "${fix.latitude}, ${fix.longitude}, $bearing, ${camera.zoom}, ${camera.tiltDeg}, " +
                "$MARKER_POS_PERCENT, $bottomSafeFraction, 0, $leftSafeFraction, '$markerColor')"
        view.evaluateJavascript(script, null)
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        currentOnMapTouch()
                    }
                },
    ) {
        key(rendererGeneration) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val mainHandler = Handler(Looper.getMainLooper())
                    val assetLoader =
                        WebViewAssetLoader
                            .Builder()
                            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                            .build()
                    val bridge =
                        ButcherMapBridge(
                            initialStyle = styleUrl.also { initialLoadedStyleUrl = it },
                            onFollow = { following ->
                                mainHandler.post { currentOnFollowChanged(following) }
                            },
                            onBearing = { bearingDeg ->
                                mainHandler.post { currentOnBearingChanged(bearingDeg) }
                            },
                            onMapReady = {
                                mainHandler.post { fatalReloadCount = 0 }
                            },
                            onFatalError = { detail ->
                                mainHandler.post {
                                    if (!currentOnline) {
                                        Log.d(TAG, "Ignoring offline map notice ($detail)")
                                        return@post
                                    }
                                    if (fatalReloadCount < MAX_FATAL_RELOADS) {
                                        fatalReloadCount++
                                        Log.w(TAG, "Map fatal ($detail), reloading attempt $fatalReloadCount")
                                        pageLoaded = false
                                        appliedStyleKey = ""
                                        webViewRef?.loadUrl(OSM_PAGE_URL)
                                    } else {
                                        Log.e(TAG, "Map fatal ($detail), max reloads reached")
                                    }
                                }
                            },
                        )
                    val client =
                        ButcherMapWebViewClient(
                            context = ctx,
                            assetLoader = assetLoader,
                            tileCache = tileCache,
                            allowedTileHosts = allowedTileHosts,
                            isOnline = { currentOnline },
                            onPageLoaded = {
                                appliedStyleKey = ""
                                pageLoaded = true
                            },
                            onRendererDeath = {
                                pageLoaded = false
                                appliedStyleKey = ""
                                webViewRef = null
                                rendererGeneration++
                            },
                        )
                    createConfiguredWebView(ctx, client, bridge, bgColorInt).also { webViewRef = it }
                },
                onRelease = { view ->
                    if (webViewRef === view) webViewRef = null
                    pageLoaded = false
                    appliedStyleKey = ""
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.destroy()
                },
            )
        }
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color(bgColorInt).copy(alpha = 0.92f),
                                    Color(bgColorInt).copy(alpha = 0.58f),
                                    Color(bgColorInt).copy(alpha = 0.20f),
                                    Color.Transparent,
                                ),
                        ),
                    ),
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createConfiguredWebView(
    context: Context,
    client: ButcherMapWebViewClient,
    bridge: ButcherMapBridge,
    bgColorInt: Int,
): WebView =
    WebView(context).apply {
        setBackgroundColor(bgColorInt)
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        defaultFocusHighlightEnabled = false
        isFocusable = false
        isFocusableInTouchMode = false
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.userAgentString = settings.userAgentString + " " + butcherUserAgent
        webViewClient = client
        addJavascriptInterface(bridge, "butcherBridge")
        loadUrl(OSM_PAGE_URL)
    }

private class ButcherMapBridge(
    private val initialStyle: String,
    private val onFollow: (Boolean) -> Unit,
    private val onBearing: (Float) -> Unit,
    private val onMapReady: () -> Unit,
    private val onFatalError: (String) -> Unit,
) {
    @JavascriptInterface
    fun tileHost(): String = BuildConfig.MAP_TILE_HOST

    @JavascriptInterface
    fun terrainTileJsonUrl(): String = BuildConfig.MAP_TERRAIN_TILEJSON_URL

    @JavascriptInterface
    fun initialStyleUrl(): String = initialStyle

    @JavascriptInterface
    fun onMapEvent(
        kind: String,
        detail: String,
    ) {
        when (kind) {
            "follow" -> {
                onFollow(detail.equals("true", ignoreCase = true))
            }

            "bearing" -> {
                detail.toFloatOrNull()?.takeIf { it.isFinite() }?.let(onBearing)
            }

            "ready", "tile" -> {
                onMapReady()
            }

            "fatal" -> {
                onFatalError(detail)
            }

            "error" -> {
                Log.w(TAG, "Map event [error]: $detail")
            }

            else -> {}
        }
    }
}

private class ButcherMapWebViewClient(
    private val context: Context,
    private val assetLoader: WebViewAssetLoader,
    private val tileCache: OfflineMapTileCache,
    private val allowedTileHosts: Set<String>,
    private val isOnline: () -> Boolean,
    private val onPageLoaded: () -> Unit,
    private val onRendererDeath: () -> Unit,
) : androidx.webkit.WebViewClientCompat() {
    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean {
        if (request.url.host == APPASSETS_HOST) return false
        if (request.isForMainFrame && request.hasGesture() && request.url.scheme in BROWSER_SCHEMES) {
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Exception) {
                Log.w(TAG, "No activity for ${request.url.scheme}: link")
            }
        }
        return true
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? =
        assetLoader.shouldInterceptRequest(request.url)
            ?: tileCache
                .takeIf { request.method.equals("GET", ignoreCase = true) }
                ?.interceptOrNull(
                    url = request.url.toString(),
                    allowedHosts = allowedTileHosts,
                    online = isOnline(),
                )

    override fun onPageFinished(
        view: WebView,
        url: String,
    ) {
        onPageLoaded()
    }

    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean {
        Log.w(TAG, "WebView renderer gone (crashed=${detail.didCrash()}), rebuilding")
        onRendererDeath()
        return true
    }
}
