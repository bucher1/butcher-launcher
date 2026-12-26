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
import com.butcher.launcher.ui.theme.LocalButcherThemeSpec

private const val TAG = "ButcherMapView"
private const val APPASSETS_HOST = "appassets.androidplatform.net"
private const val APPASSETS_ORIGIN = "https://$APPASSETS_HOST"
private const val OSM_PAGE_URL = "$APPASSETS_ORIGIN/assets/web/index.html?backend=osm"
private const val DARK_STYLE_URL = "$APPASSETS_ORIGIN/assets/map/standard-dark.json"
private const val LIGHT_STYLE_URL = "$APPASSETS_ORIGIN/assets/map/standard-light.json"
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
    bottomSafeFraction: Float = BOTTOM_SAFE_FRACTION,
    leftSafeFraction: Float = 0f,
    colorOverrides: MapColorOverrides = MapColorOverrides(),
) {
    val context = LocalContext.current
    val themeSpec = LocalButcherThemeSpec.current
    val mapPalette = themeSpec.mapPalette
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnline by rememberUpdatedState(online)
    val currentLocation by rememberUpdatedState(location)
    val currentCamera by rememberUpdatedState(camera)
    val currentOnFollowChanged by rememberUpdatedState(onFollowChange)
    val currentOnMapTouch by rememberUpdatedState(onMapTouch)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }
    var rendererGeneration by remember { mutableIntStateOf(0) }
    var fatalReloadCount by remember { mutableIntStateOf(0) }
    var lastHandledRecenterNonce by remember { mutableIntStateOf(recenterNonce) }

    val styleUrl = if (mapPalette.useLightBase) LIGHT_STYLE_URL else DARK_STYLE_URL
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
    val effectiveBg = customBg.ifEmpty { mapPalette.accentBg.ifEmpty { mapPalette.bgHex } }
    val effectiveWater = customWater.ifEmpty { mapPalette.accentWater }
    val effectiveLand = customBg.ifEmpty { mapPalette.accentLand }
    val effectiveRoadMajor = customRoadMajor.ifEmpty { mapPalette.accentRoadMajor }
    val effectiveRoadMinor = customRoadMinor.ifEmpty { mapPalette.accentRoadMinor }
    val effectiveBuilding = customBuilding.ifEmpty { mapPalette.accentBuilding.ifEmpty { mapPalette.buildingHex } }
    val markerColor = customVehicle.ifEmpty { mapPalette.markerHex }
    val buildingColor = customBuilding.ifEmpty { mapPalette.buildingHex }
    val bgColorInt = remember(effectiveBg) { effectiveBg.toColorInt() }
    val styleKey =
        "${themeSpec.preset.name}:$styleUrl:" +
            "$customBg:$customWater:$customRoadMajor:$customRoadMinor:$customBuilding"
    val currentMarkerColor by rememberUpdatedState(markerColor)
    val currentBottomSafe by rememberUpdatedState(bottomSafeFraction)
    val currentLeftSafe by rememberUpdatedState(leftSafeFraction)
    var appliedStyleKey by remember { mutableStateOf("") }
    var initialLoadedStyleUrl by remember { mutableStateOf("") }
    val allowedTileHosts =
        remember {
            OfflineMapTileCache.hostsFromUrls(listOf(BuildConfig.MAP_TILE_HOST))
        }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer =
            LifecycleEventObserver { _, event ->
                val view = webViewRef ?: return@LifecycleEventObserver
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        view.onResume()
                        view.resumeTimers()
                        val pushResume: () -> Unit = {
                            view.evaluateJavascript("window.onHostResume && window.onHostResume()", null)
                            val fix = currentLocation
                            if (pageLoaded && fix != null) {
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
                        pushResume()
                        view.postDelayed(pushResume, 350L)
                    }

                    Lifecycle.Event.ON_PAUSE -> {
                        view.onPause()
                    }

                    else -> {}
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var wasOnline by remember { mutableStateOf(online) }
    LaunchedEffect(online, pageLoaded, webViewRef) {
        val transitionedOnline = online && !wasOnline
        wasOnline = online
        if (transitionedOnline) {
            tileCache.resetLiveCircuitBreaker()
            if (pageLoaded) {
                webViewRef?.evaluateJavascript("window.refreshTiles && window.refreshTiles()", null)
            }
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
                mapPalette.accentBg.isEmpty() &&
                !hasCustomRecolor &&
                styleUrl == initialLoadedStyleUrl
        appliedStyleKey = styleKey
        if (isInitialPlainStyle) return@LaunchedEffect
        val sendBg = if (hasCustomRecolor) effectiveBg else mapPalette.accentBg
        val script =
            "window.setStyleUrl && window.setStyleUrl(" +
                "'$styleUrl'," +
                "'$sendBg'," +
                "'$effectiveWater'," +
                "'$effectiveLand'," +
                "'$effectiveRoadMajor'," +
                "'$effectiveRoadMinor'," +
                "'${mapPalette.accentRoadCasing}'," +
                "'$effectiveBuilding'," +
                "'${mapPalette.accentLabel}'," +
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
                            onFatalError = { detail ->
                                mainHandler.post {
                                    if (!currentOnline || (pageLoaded && tileCache.hasCachedTiles())) {
                                        Log.d(TAG, "Ignoring transient map notice ($detail) to prevent flash")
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
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
        onRendererDeath()
        return true
    }
}
