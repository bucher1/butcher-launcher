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
import com.butcher.launcher.ui.theme.LocalButcherThemeSpec
import kotlin.math.roundToInt

private const val TAG = "ButcherMapView"
private const val APPASSETS_HOST = "appassets.androidplatform.net"
private const val APPASSETS_ORIGIN = "https://$APPASSETS_HOST"
private const val OSM_PAGE_URL = "$APPASSETS_ORIGIN/assets/web/index.html?backend=osm"
private const val FEMTO_DARK_STYLE_URL = "$APPASSETS_ORIGIN/assets/map/femto-dark.json"
private const val MARKER_POS_PERCENT = 24f
private const val BOTTOM_SAFE_FRACTION = 0.08f
private const val MAX_FATAL_RELOADS = 2
private const val LOW_FPS_MEDIAN_FRAME_MS = 50
private const val LOW_FPS_MAX_ACTIVE_FRAME_MS = 500
private const val LOW_FPS_CONSECUTIVE_BURSTS = 2
private val BROWSER_SCHEMES = setOf("http", "https")

internal fun parseFrameMedianMs(detail: String): Int? =
    detail
        .split(',')
        .firstOrNull { it.trim().startsWith("median=") }
        ?.substringAfter('=')
        ?.trim()
        ?.toIntOrNull()

internal data class MapCameraParams(
    val zoom: Float,
    val tiltDeg: Float,
    val northUp: Boolean,
    val show3dBuildings: Boolean,
)

/**
 * Full-screen MapLibre GL WebView with center-locked camera and Butcher Default styling.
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
    speedMps: Float = 0f,
    mapStylePreset: MapStylePreset = MapStylePreset.FEMTO_OPENMAP,
    clockSyncNonce: Int = 0,
    isObscured: Boolean = false,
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
    val currentIsObscured by rememberUpdatedState(isObscured)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }
    var rendererGeneration by remember { mutableIntStateOf(0) }
    var fatalReloadCount by remember { mutableIntStateOf(0) }
    var lowFpsBuildingsThrottled by remember { mutableStateOf(false) }
    var consecutiveSlowBursts by remember { mutableIntStateOf(0) }
    var lastHandledRecenterNonce by remember { mutableIntStateOf(recenterNonce) }
    var lastHandledClockSyncNonce by remember { mutableIntStateOf(clockSyncNonce) }

    val styleUrl =
        when (mapStylePreset) {
            MapStylePreset.FEMTO_OPENMAP -> FEMTO_DARK_STYLE_URL
        }
    val sendBg = "#121318"
    val sendWater = "#162A47"
    val sendLand = "#1A1B20"
    val sendRoadMajor = "#C5C6D0"
    val sendRoadMinor = "#535866"
    val sendRoadCasing = "#1E1F25"
    val sendBuilding = "#363A46"
    val sendLabel = "#E3E2E9"
    val markerColor = mapPalette.markerHex
    val buildingColor = sendBuilding
    val bgColorInt = remember(sendBg) { sendBg.toColorInt() }
    val styleKey = "${themeSpec.preset.name}:${mapStylePreset.name}:$styleUrl"
    val cursorSpeedFactor =
        (((speedMps * 3.6f - 30f) / 90f).coerceIn(0f, 1f) * 20f).roundToInt() / 20f
    val quantizedSpeedMps =
        if (speedMps.isFinite() && speedMps >= 0f) (speedMps * 2f).roundToInt() / 2f else 0f
    val currentMarkerColor by rememberUpdatedState(markerColor)
    val currentBottomSafe by rememberUpdatedState(bottomSafeFraction)
    val currentLeftSafe by rememberUpdatedState(leftSafeFraction)
    val currentCursorSpeedFactor by rememberUpdatedState(cursorSpeedFactor)
    var appliedStyleKey by remember { mutableStateOf("") }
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
                        if (currentIsObscured) return@LifecycleEventObserver
                        view.onResume()
                        view.resumeTimers()
                        pendingResume?.let { view.removeCallbacks(it) }
                        val pushResume =
                            Runnable {
                                if (webViewRef !== view) return@Runnable
                                view.evaluateJavascript(
                                    "window.onHostResume && window.onHostResume();" +
                                        "window.setCursorSpeed && window.setCursorSpeed($currentCursorSpeedFactor)",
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

    LaunchedEffect(isObscured, pageLoaded, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (isObscured) {
            view.onPause()
            view.pauseTimers()
        } else {
            view.onResume()
            view.resumeTimers()
            if (pageLoaded) {
                view.evaluateJavascript(
                    "window.onHostResume && window.onHostResume();" +
                        "window.setCursorSpeed && window.setCursorSpeed($currentCursorSpeedFactor)",
                    null,
                )
                val fix = currentLocation
                if (fix != null) {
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
        if (clockSyncNonce <= 0 || clockSyncNonce == lastHandledClockSyncNonce) return@LaunchedEffect
        if (!pageLoaded) return@LaunchedEffect
        lastHandledClockSyncNonce = clockSyncNonce
        tileCache.resetLiveCircuitBreaker()
        webViewRef?.evaluateJavascript("window.refreshTiles && window.refreshTiles()", null)
    }

    LaunchedEffect(bgColorInt, webViewRef) {
        webViewRef?.setBackgroundColor(bgColorInt)
    }

    LaunchedEffect(pageLoaded, styleKey, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!pageLoaded) return@LaunchedEffect
        if (styleKey == appliedStyleKey) return@LaunchedEffect
        appliedStyleKey = styleKey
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

    LaunchedEffect(camera.show3dBuildings) {
        lowFpsBuildingsThrottled = false
        consecutiveSlowBursts = 0
    }

    val effectiveShow3dBuildings = camera.show3dBuildings && !lowFpsBuildingsThrottled
    LaunchedEffect(pageLoaded, effectiveShow3dBuildings, buildingColor, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!pageLoaded) return@LaunchedEffect
        view.evaluateJavascript(
            "window.setFeatures && window.setFeatures($effectiveShow3dBuildings, false, '$buildingColor')",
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

    LaunchedEffect(pageLoaded, isObscured, cursorSpeedFactor, quantizedSpeedMps, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!pageLoaded || isObscured) return@LaunchedEffect
        view.evaluateJavascript(
            "window.setCursorSpeed && window.setCursorSpeed($cursorSpeedFactor);" +
                "window.setSpeedMps && window.setSpeedMps($quantizedSpeedMps)",
            null,
        )
    }

    LaunchedEffect(pageLoaded, recenterNonce, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!pageLoaded || recenterNonce == lastHandledRecenterNonce) return@LaunchedEffect
        lastHandledRecenterNonce = recenterNonce
        val fix = currentLocation
        if (fix != null) {
            val bearing = if (fix.hasBearing()) fix.bearing else 0f
            val cam = currentCamera
            val script =
                "window.updateCamera && window.updateCamera(" +
                    "${fix.latitude}, ${fix.longitude}, $bearing, ${cam.zoom}, ${cam.tiltDeg}, " +
                    "$MARKER_POS_PERCENT, $currentBottomSafe, 0, " +
                    "$currentLeftSafe, '$currentMarkerColor');" +
                    "window.setFollow && window.setFollow(true)"
            view.evaluateJavascript(script, null)
        } else {
            view.evaluateJavascript("window.setFollow && window.setFollow(true)", null)
        }
    }

    LaunchedEffect(
        pageLoaded,
        isObscured,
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
        if (!pageLoaded || isObscured) return@LaunchedEffect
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
                            initialStyle = styleUrl,
                            onFollow = { following ->
                                mainHandler.post { currentOnFollowChanged(following) }
                            },
                            onBearing = { bearingDeg ->
                                mainHandler.post { currentOnBearingChanged(bearingDeg) }
                            },
                            onMapReady = {
                                mainHandler.post { fatalReloadCount = 0 }
                            },
                            onFrameSample = { detail ->
                                val medianMs = parseFrameMedianMs(detail)
                                if (medianMs != null) {
                                    mainHandler.post {
                                        if (currentIsObscured ||
                                            !currentCamera.show3dBuildings ||
                                            lowFpsBuildingsThrottled
                                        ) {
                                            return@post
                                        }
                                        if (medianMs in (LOW_FPS_MEDIAN_FRAME_MS + 1)..LOW_FPS_MAX_ACTIVE_FRAME_MS) {
                                            consecutiveSlowBursts++
                                            if (consecutiveSlowBursts >= LOW_FPS_CONSECUTIVE_BURSTS) {
                                                Log.w(
                                                    TAG,
                                                    "Low WebGL FPS (median=${medianMs}ms), throttling 3D buildings",
                                                )
                                                lowFpsBuildingsThrottled = true
                                            }
                                        } else {
                                            consecutiveSlowBursts = 0
                                        }
                                    }
                                }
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
                                lowFpsBuildingsThrottled = false
                                consecutiveSlowBursts = 0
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
        val horizonHeightDp = (140f + (camera.tiltDeg.coerceIn(0f, 60f) / 60f) * 64f).dp
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(horizonHeightDp)
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color(bgColorInt).copy(alpha = 0.96f),
                                    Color(bgColorInt).copy(alpha = 0.70f),
                                    Color(bgColorInt).copy(alpha = 0.30f),
                                    Color(bgColorInt).copy(alpha = 0.08f),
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
        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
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
    private val onFrameSample: (String) -> Unit,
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

            "frames" -> {
                onFrameSample(detail)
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
