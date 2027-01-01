package com.butcher.launcher.ui.dashboard

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.get
import com.butcher.launcher.R
import com.butcher.launcher.core.music.MusicState
import com.butcher.launcher.core.music.formatSongTime
import com.butcher.launcher.ui.theme.LocalButcherGlassConfig
import com.butcher.launcher.ui.theme.butcherGlass
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlin.math.roundToLong

private val MUSIC_CARD_WIDTH = 436.dp
private val MUSIC_CARD_HEIGHT = 98.dp

private data class LiveTrackProgress(
    val hasDuration: Boolean,
    val displayProgress: Float,
    val elapsedText: String,
    val durationText: String,
    val remainingText: String,
    val isScrubbing: Boolean,
    val onScrubChange: (Float) -> Unit,
    val onScrubCommit: (Float) -> Unit,
    val onScrubCancel: () -> Unit,
)

@Composable
private fun rememberLiveTrackProgress(
    music: MusicState,
    onSeek: (Long) -> Unit,
): LiveTrackProgress {
    var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(music.isPlaying, music.positionUpdateElapsedMs) {
        nowElapsedMs = SystemClock.elapsedRealtime()
        while (music.isPlaying) {
            delay(1_000L)
            nowElapsedMs = SystemClock.elapsedRealtime()
        }
    }
    var scrubFraction by remember(music.title, music.durationMs) { mutableStateOf<Float?>(null) }
    var pendingSeekFraction by
        remember(music.title, music.durationMs, music.positionUpdateElapsedMs) {
            mutableStateOf<Float?>(null)
        }
    LaunchedEffect(pendingSeekFraction) {
        if (pendingSeekFraction != null) {
            delay(700L)
            pendingSeekFraction = null
        }
    }

    val currentPosMs = music.currentPositionMs(nowElapsedMs)
    val hasDuration = music.durationMs > 0L
    val liveProgress =
        if (hasDuration) {
            (currentPosMs.toFloat() / music.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    val overrideFraction = scrubFraction ?: pendingSeekFraction
    val displayProgress = overrideFraction ?: liveProgress
    val displayPosMs =
        if (hasDuration && overrideFraction != null) {
            (displayProgress * music.durationMs).roundToLong()
        } else {
            currentPosMs
        }

    val remainingMs = (music.durationMs - displayPosMs).coerceAtLeast(0L)
    return LiveTrackProgress(
        hasDuration = hasDuration,
        displayProgress = displayProgress,
        elapsedText = formatSongTime(displayPosMs),
        durationText = if (hasDuration) formatSongTime(music.durationMs) else "LIVE",
        remainingText = if (hasDuration) "-${formatSongTime(remainingMs)}" else "LIVE",
        isScrubbing = scrubFraction != null,
        onScrubChange = { frac -> scrubFraction = frac },
        onScrubCommit = { frac ->
            scrubFraction = null
            if (hasDuration) {
                pendingSeekFraction = frac
                onSeek((frac * music.durationMs).roundToLong())
            }
        },
        onScrubCancel = { scrubFraction = null },
    )
}

private val CrispLineHeightStyle =
    LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    )

private val ArabicLineHeightStyle =
    LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    )

private fun containsArabicScript(text: String): Boolean =
    text.any { ch ->
        val code = ch.code
        code in 0x0600..0x06FF || code in 0x0750..0x077F || code in 0x08A0..0x08FF
    }

private fun musicTitleStyle(
    color: Color,
    isArabic: Boolean = false,
): TextStyle =
    TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 18.sp,
        lineHeight = if (isArabic) 23.sp else 21.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
        color = color,
        textAlign = TextAlign.Left,
        textDirection = TextDirection.Content,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = if (isArabic) ArabicLineHeightStyle else CrispLineHeightStyle,
    )

private fun musicArtistStyle(
    color: Color,
    isArabic: Boolean = false,
): TextStyle =
    TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 14.sp,
        lineHeight = if (isArabic) 18.sp else 17.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp,
        color = color,
        textAlign = TextAlign.Left,
        textDirection = TextDirection.Content,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = if (isArabic) ArabicLineHeightStyle else CrispLineHeightStyle,
    )

private fun musicTimestampStyle(
    color: Color,
    emphasized: Boolean,
): TextStyle =
    TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 12.5.sp,
        lineHeight = 14.sp,
        fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
        color = color,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = CrispLineHeightStyle,
    )

@Composable
private fun MediaPermissionPromptCard(
    hazeState: HazeState,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(LocalButcherGlassConfig.current.cornerRadiusDp.dp)
    Row(
        modifier =
            modifier
                .butcherGlass(shape = cardShape, hazeState = hazeState)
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
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Sleek wide OEM music card combining full-height edge-to-edge glowing album art on the left,
 * title/artist paired with minimal mid-right transport controls, and a full-width scrubber below.
 */
@Composable
internal fun CompactInlineMusicCard(
    music: MusicState,
    hazeState: HazeState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
    onExpand: () -> Unit = {},
) {
    val glass = LocalButcherGlassConfig.current
    val cardShape = RoundedCornerShape(glass.cornerRadiusDp.dp)
    if (!music.hasListenerPermission) {
        MediaPermissionPromptCard(
            hazeState = hazeState,
            onOpenMediaAccess = onOpenMediaAccess,
            modifier = modifier.width(MUSIC_CARD_WIDTH),
        )
        return
    }
    val progress = rememberLiveTrackProgress(music = music, onSeek = onSeek)
    val artworkBitmap = remember(music.artwork) { music.artwork?.takeUnless { it.isRecycled }?.asImageBitmap() }
    val rawArtworkGlow = remember(music.artwork) { extractVibrantArtworkAccent(music.artwork) }
    val artworkGlowColor by
        animateColorAsState(
            targetValue = rawArtworkGlow ?: Color.Transparent,
            animationSpec = tween(durationMillis = 450),
            label = "musicArtworkGlow",
        )
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val hasGlow = artworkGlowColor.alpha > 0.005f

    Box(
        modifier =
            modifier
                .width(MUSIC_CARD_WIDTH)
                .height(MUSIC_CARD_HEIGHT)
                .butcherGlass(shape = cardShape, hazeState = hazeState)
                .clip(cardShape)
                .clickable(onClick = onExpand)
                .drawBehind {
                    if (hasGlow) {
                        val bloomCenter = Offset(x = MUSIC_CARD_HEIGHT.toPx() * 0.94f, y = size.height / 2f)
                        val bloomRadius = 185.dp.toPx()
                        drawRect(
                            brush =
                                Brush.radialGradient(
                                    colors =
                                        listOf(
                                            artworkGlowColor.copy(alpha = artworkGlowColor.alpha * 0.38f),
                                            artworkGlowColor.copy(alpha = artworkGlowColor.alpha * 0.16f),
                                            artworkGlowColor.copy(alpha = artworkGlowColor.alpha * 0.05f),
                                            Color.Transparent,
                                        ),
                                    center = bloomCenter,
                                    radius = bloomRadius,
                                ),
                        )
                    }
                },
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(MUSIC_CARD_HEIGHT)
                        .fillMaxHeight()
                        .background(Color(0xFF1F2228)),
                contentAlignment = Alignment.Center,
            ) {
                if (artworkBitmap != null) {
                    Image(
                        bitmap = artworkBitmap,
                        contentDescription = music.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.CenterEnd)
                                .width(26.dp)
                                .fillMaxHeight()
                                .background(
                                    Brush.horizontalGradient(
                                        colors =
                                            listOf(
                                                Color.Transparent,
                                                Color(0xFF131417).copy(alpha = 0.74f),
                                            ),
                                    ),
                                ),
                    )
                } else {
                    Icon(
                        imageVector = Lucide.Music,
                        contentDescription = null,
                        tint = onSurfaceMuted.copy(alpha = 0.6f),
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 7.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        val titleText = music.title.ifBlank { "Playing" }
                        Text(
                            text = titleText,
                            style =
                                musicTitleStyle(
                                    color = onSurface,
                                    isArabic = containsArabicScript(titleText),
                                ),
                            maxLines = 1,
                            softWrap = false,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        repeatDelayMillis = 2_200,
                                        initialDelayMillis = 1_800,
                                        spacing = MarqueeSpacing(28.dp),
                                        velocity = 28.dp,
                                    ),
                        )
                        if (music.artist.isNotBlank()) {
                            Text(
                                text = music.artist,
                                style =
                                    musicArtistStyle(
                                        color = onSurface.copy(alpha = 0.72f),
                                        isArabic = containsArabicScript(music.artist),
                                    ),
                                maxLines = 1,
                                softWrap = false,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            repeatDelayMillis = 2_400,
                                            initialDelayMillis = 2_000,
                                            spacing = MarqueeSpacing(28.dp),
                                            velocity = 24.dp,
                                        ),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Lucide.SkipBack,
                                contentDescription = "Previous",
                                tint = onSurface.copy(alpha = 0.86f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = onPlayPause, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                                contentDescription = if (music.isPlaying) "Pause" else "Play",
                                tint = onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Lucide.SkipForward,
                                contentDescription = "Next",
                                tint = onSurface.copy(alpha = 0.86f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    SlimProgressTrack(
                        progress = progress.displayProgress,
                        activeColor = onSurface,
                        trackColor = onSurface.copy(alpha = 0.22f),
                        seekEnabled = progress.hasDuration,
                        isScrubbing = progress.isScrubbing,
                        onScrubChange = progress.onScrubChange,
                        onScrubCommit = progress.onScrubCommit,
                        onScrubCancel = progress.onScrubCancel,
                        modifier = Modifier.fillMaxWidth().height(14.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = progress.elapsedText,
                            style =
                                musicTimestampStyle(
                                    color =
                                        if (progress.isScrubbing) {
                                            onSurface
                                        } else {
                                            onSurface.copy(alpha = 0.82f)
                                        },
                                    emphasized = progress.isScrubbing,
                                ),
                            maxLines = 1,
                        )
                        if (progress.hasDuration) {
                            Text(
                                text = progress.durationText,
                                style =
                                    musicTimestampStyle(
                                        color = onSurface.copy(alpha = 0.64f),
                                        emphasized = false,
                                    ),
                                maxLines = 1,
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFEF4444)),
                                )
                                Text(
                                    text = "LIVE",
                                    style =
                                        TextStyle(
                                            fontFamily = FontFamily.Default,
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.8.sp,
                                            color = onSurface.copy(alpha = 0.72f),
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            lineHeightStyle = CrispLineHeightStyle,
                                        ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun extractVibrantArtworkAccent(bitmap: Bitmap?): Color? {
    if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
    val needsSoftwareCopy = bitmap.config == Bitmap.Config.HARDWARE || bitmap.config == null
    val readable =
        if (needsSoftwareCopy) {
            try {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } catch (_: Exception) {
                null
            }
        } else {
            bitmap
        } ?: return null

    val steps = 10
    val hsv = FloatArray(3)
    var rWeighted = 0.0
    var gWeighted = 0.0
    var bWeighted = 0.0
    var totalWeight = 0.0
    var fallbackR = 0L
    var fallbackG = 0L
    var fallbackB = 0L
    var fallbackCount = 0

    return try {
        for (iy in 0 until steps) {
            val y = ((iy + 0.5f) / steps * readable.height).toInt().coerceIn(0, readable.height - 1)
            for (ix in 0 until steps) {
                val x = ((ix + 0.5f) / steps * readable.width).toInt().coerceIn(0, readable.width - 1)
                val pixel = readable[x, y]
                if (android.graphics.Color.alpha(pixel) < 160) continue
                val r = android.graphics.Color.red(pixel)
                val g = android.graphics.Color.green(pixel)
                val b = android.graphics.Color.blue(pixel)
                android.graphics.Color.colorToHSV(pixel, hsv)
                if (hsv[2] >= 0.14f) {
                    fallbackR += r
                    fallbackG += g
                    fallbackB += b
                    fallbackCount++
                }
                if (hsv[1] < 0.20f || hsv[2] < 0.16f) continue
                val weight = (hsv[1] * hsv[1] * (0.4f + hsv[2])).toDouble()
                rWeighted += r * weight
                gWeighted += g * weight
                bWeighted += b * weight
                totalWeight += weight
            }
        }
        when {
            totalWeight > 0.0 -> {
                val avgRgb =
                    android.graphics.Color.rgb(
                        (rWeighted / totalWeight).toInt().coerceIn(0, 255),
                        (gWeighted / totalWeight).toInt().coerceIn(0, 255),
                        (bWeighted / totalWeight).toInt().coerceIn(0, 255),
                    )
                android.graphics.Color.colorToHSV(avgRgb, hsv)
                hsv[1] = hsv[1].coerceIn(0.55f, 0.85f)
                hsv[2] = hsv[2].coerceIn(0.72f, 0.95f)
                Color(android.graphics.Color.HSVToColor(hsv))
            }

            fallbackCount > 0 -> {
                val avgRgb =
                    android.graphics.Color.rgb(
                        (fallbackR / fallbackCount).toInt().coerceIn(0, 255),
                        (fallbackG / fallbackCount).toInt().coerceIn(0, 255),
                        (fallbackB / fallbackCount).toInt().coerceIn(0, 255),
                    )
                android.graphics.Color.colorToHSV(avgRgb, hsv)
                hsv[1] = hsv[1].coerceIn(0.12f, 0.35f)
                hsv[2] = hsv[2].coerceIn(0.68f, 0.85f)
                Color(android.graphics.Color.HSVToColor(hsv))
            }

            else -> {
                null
            }
        }
    } catch (_: Exception) {
        null
    } finally {
        if (needsSoftwareCopy && !readable.isRecycled) {
            readable.recycle()
        }
    }
}

@Composable
internal fun ExpandedCarPlayMusicOverlay(
    music: MusicState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = rememberLiveTrackProgress(music = music, onSeek = onSeek)
    val artworkBitmap = remember(music.artwork) { music.artwork?.takeUnless { it.isRecycled }?.asImageBitmap() }
    val rawAccent = remember(music.artwork) { extractVibrantArtworkAccent(music.artwork) }
    val accentColor by
        animateColorAsState(
            targetValue = rawAccent ?: Color(0xFF2B3445),
            animationSpec = tween(durationMillis = 500),
            label = "expandedMusicAccent",
        )
    val backdropInteraction = remember { MutableInteractionSource() }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color(0xFF0C0D11))
                .clickable(
                    interactionSource = backdropInteraction,
                    indication = null,
                    onClick = {},
                ).drawBehind {
                    drawRect(
                        brush =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        accentColor.copy(alpha = 0.52f),
                                        accentColor.copy(alpha = 0.24f),
                                        Color(0xFF0C0D11).copy(alpha = 0.94f),
                                    ),
                                center = Offset(size.width * 0.28f, size.height * 0.48f),
                                radius = size.width * 0.62f,
                            ),
                    )
                    drawRect(
                        brush =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        accentColor.copy(alpha = 0.34f),
                                        Color.Transparent,
                                    ),
                                center = Offset(size.width * 0.78f, size.height * 0.52f),
                                radius = size.width * 0.45f,
                            ),
                    )
                }.padding(horizontal = 32.dp, vertical = 22.dp),
    ) {
        IconButton(
            onClick = onDismiss,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
        ) {
            Icon(
                imageVector = Lucide.ChevronLeft,
                contentDescription = "Back to map",
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }

        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(36.dp),
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val titleText = music.title.ifBlank { "Not Playing" }
                val titleIsArabic = containsArabicScript(titleText)
                Text(
                    text = titleText,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 28.sp,
                            lineHeight = if (titleIsArabic) 36.sp else 32.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            textDirection = TextDirection.Content,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = if (titleIsArabic) ArabicLineHeightStyle else CrispLineHeightStyle,
                        ),
                    maxLines = 1,
                    softWrap = false,
                    modifier =
                        Modifier
                            .fillMaxWidth(0.92f)
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                repeatDelayMillis = 2_200,
                                initialDelayMillis = 1_600,
                                spacing = MarqueeSpacing(36.dp),
                                velocity = 30.dp,
                            ),
                )

                if (music.artist.isNotBlank()) {
                    val artistIsArabic = containsArabicScript(music.artist)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = music.artist,
                        style =
                            TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 19.sp,
                                lineHeight = if (artistIsArabic) 25.sp else 23.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.86f),
                                textAlign = TextAlign.Center,
                                textDirection = TextDirection.Content,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = if (artistIsArabic) ArabicLineHeightStyle else CrispLineHeightStyle,
                            ),
                        maxLines = 1,
                        softWrap = false,
                        modifier =
                            Modifier
                                .fillMaxWidth(0.88f)
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    repeatDelayMillis = 2_400,
                                    initialDelayMillis = 1_800,
                                    spacing = MarqueeSpacing(32.dp),
                                    velocity = 26.dp,
                                ),
                    )
                }

                if (music.album.isNotBlank()) {
                    val albumIsArabic = containsArabicScript(music.album)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = music.album,
                        style =
                            TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 16.sp,
                                lineHeight = if (albumIsArabic) 22.sp else 20.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White.copy(alpha = 0.62f),
                                textAlign = TextAlign.Center,
                                textDirection = TextDirection.Content,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = if (albumIsArabic) ArabicLineHeightStyle else CrispLineHeightStyle,
                            ),
                        maxLines = 1,
                        softWrap = false,
                        modifier =
                            Modifier
                                .fillMaxWidth(0.86f)
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    repeatDelayMillis = 2_600,
                                    initialDelayMillis = 2_000,
                                    spacing = MarqueeSpacing(32.dp),
                                    velocity = 24.dp,
                                ),
                    )
                }

                Spacer(modifier = Modifier.height(34.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                ) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(64.dp)) {
                        Icon(
                            imageVector = Lucide.SkipBack,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    IconButton(onClick = onPlayPause, modifier = Modifier.size(72.dp)) {
                        Icon(
                            imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                            contentDescription = if (music.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(64.dp)) {
                        Icon(
                            imageVector = Lucide.SkipForward,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(0.88f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = progress.elapsedText,
                        style =
                            musicTimestampStyle(
                                color = Color.White.copy(alpha = if (progress.isScrubbing) 1f else 0.78f),
                                emphasized = progress.isScrubbing,
                            ).copy(fontSize = 14.sp, lineHeight = 16.sp),
                        maxLines = 1,
                    )
                    SlimProgressTrack(
                        progress = progress.displayProgress,
                        activeColor = Color.White,
                        trackColor = Color.White.copy(alpha = 0.24f),
                        seekEnabled = progress.hasDuration,
                        isScrubbing = progress.isScrubbing,
                        onScrubChange = progress.onScrubChange,
                        onScrubCommit = progress.onScrubCommit,
                        onScrubCancel = progress.onScrubCancel,
                        modifier = Modifier.weight(1f).height(24.dp),
                    )
                    Text(
                        text = progress.remainingText,
                        style =
                            musicTimestampStyle(
                                color = Color.White.copy(alpha = if (progress.hasDuration) 0.68f else 0.72f),
                                emphasized = !progress.hasDuration,
                            ).copy(fontSize = 14.sp, lineHeight = 16.sp),
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier =
                    Modifier
                        .fillMaxHeight(0.82f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF1B1D23))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (artworkBitmap != null) {
                    Image(
                        bitmap = artworkBitmap,
                        contentDescription = music.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Lucide.Music,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
        }
    }
}
