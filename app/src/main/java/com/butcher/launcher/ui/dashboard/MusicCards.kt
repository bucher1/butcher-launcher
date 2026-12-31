package com.butcher.launcher.ui.dashboard

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.get
import com.butcher.launcher.R
import com.butcher.launcher.core.music.MusicState
import com.butcher.launcher.core.music.formatSongTime
import com.butcher.launcher.ui.theme.LocalButcherGlassConfig
import com.butcher.launcher.ui.theme.butcherGlass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlin.math.roundToLong

private data class LiveTrackProgress(
    val hasDuration: Boolean,
    val displayProgress: Float,
    val elapsedText: String,
    val durationText: String,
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

    return LiveTrackProgress(
        hasDuration = hasDuration,
        displayProgress = displayProgress,
        elapsedText = formatSongTime(displayPosMs),
        durationText = if (hasDuration) formatSongTime(music.durationMs) else "LIVE",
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

private val NotoSansArabicFamily =
    FontFamily(
        Font(R.font.noto_sans_arabic_medium, FontWeight.Medium),
        Font(R.font.noto_sans_arabic_bold, FontWeight.Bold),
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
        fontFamily = if (isArabic) NotoSansArabicFamily else FontFamily.SansSerif,
        fontSize = 20.sp,
        lineHeight = if (isArabic) 28.sp else 24.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp,
        color = color,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = if (isArabic) ArabicLineHeightStyle else CrispLineHeightStyle,
    )

private fun musicArtistStyle(
    color: Color,
    isArabic: Boolean = false,
): TextStyle =
    TextStyle(
        fontFamily = if (isArabic) NotoSansArabicFamily else FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = if (isArabic) 22.sp else 19.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
        color = color,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = if (isArabic) ArabicLineHeightStyle else CrispLineHeightStyle,
    )

private fun musicTimestampStyle(
    color: Color,
    emphasized: Boolean,
): TextStyle =
    TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.5.sp,
        lineHeight = 16.sp,
        fontWeight = if (emphasized) FontWeight.Bold else FontWeight.SemiBold,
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
 * Polished OEM Compact Stacked music bar: framed album art on the left, clean Arabic-safe
 * typography beside pill-anchored transport controls, and an inline timestamp + scrubber row.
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
) {
    val glass = LocalButcherGlassConfig.current
    val cardShape = RoundedCornerShape(glass.cornerRadiusDp.dp)
    if (!music.hasListenerPermission) {
        MediaPermissionPromptCard(
            hazeState = hazeState,
            onOpenMediaAccess = onOpenMediaAccess,
            modifier = modifier.width(464.dp),
        )
        return
    }
    val progress = rememberLiveTrackProgress(music = music, onSeek = onSeek)
    val artworkBitmap = remember(music.artwork) { music.artwork?.asImageBitmap() }
    val rawArtworkGlow = remember(music.artwork) { extractMutedArtworkAccent(music.artwork) }
    val artworkGlowColor by
        animateColorAsState(
            targetValue = rawArtworkGlow ?: Color.Transparent,
            animationSpec = tween(durationMillis = 450),
            label = "musicArtworkGlow",
        )
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val artShape = RoundedCornerShape(11.dp)

    Box(
        modifier =
            modifier
                .width(464.dp)
                .height(118.dp)
                .butcherGlass(shape = cardShape, hazeState = hazeState)
                .clip(cardShape)
                .drawBehind {
                    if (artworkGlowColor.alpha > 0.005f) {
                        val glowCenter = Offset(x = 64.dp.toPx(), y = size.height / 2f)
                        val glowRadius = 118.dp.toPx()
                        drawRect(
                            brush =
                                Brush.radialGradient(
                                    colors =
                                        listOf(
                                            artworkGlowColor.copy(alpha = artworkGlowColor.alpha * 0.14f),
                                            artworkGlowColor.copy(alpha = artworkGlowColor.alpha * 0.05f),
                                            Color.Transparent,
                                        ),
                                    center = glowCenter,
                                    radius = glowRadius,
                                ),
                        )
                    }
                },
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(92.dp)
                        .clip(artShape)
                        .background(Color(0xFF1F2228))
                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), artShape),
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
                        tint = onSurfaceMuted.copy(alpha = 0.6f),
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                                        repeatDelayMillis = 1_800,
                                        initialDelayMillis = 1_200,
                                        velocity = 30.dp,
                                    ),
                        )
                        if (music.artist.isNotBlank()) {
                            Text(
                                text = music.artist,
                                style =
                                    musicArtistStyle(
                                        color = onSurface.copy(alpha = 0.82f),
                                        isArabic = containsArabicScript(music.artist),
                                    ),
                                maxLines = 1,
                                softWrap = false,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            repeatDelayMillis = 2_000,
                                            initialDelayMillis = 1_500,
                                            velocity = 26.dp,
                                        ),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(onClick = onPrev, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Lucide.SkipBack,
                                contentDescription = "Previous",
                                tint = onSurface.copy(alpha = 0.86f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onPlayPause,
                            modifier =
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(onSurface.copy(alpha = 0.15f)),
                        ) {
                            Icon(
                                imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                                contentDescription = if (music.isPlaying) "Pause" else "Play",
                                tint = onSurface,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Lucide.SkipForward,
                                contentDescription = "Next",
                                tint = onSurface.copy(alpha = 0.86f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = progress.elapsedText,
                        style =
                            musicTimestampStyle(
                                color =
                                    if (progress.isScrubbing) {
                                        onSurface
                                    } else {
                                        onSurface.copy(alpha = 0.96f)
                                    },
                                emphasized = true,
                            ),
                        maxLines = 1,
                    )
                    SlimProgressTrack(
                        progress = progress.displayProgress,
                        activeColor = onSurface,
                        trackColor = onSurface.copy(alpha = 0.24f),
                        seekEnabled = progress.hasDuration,
                        isScrubbing = progress.isScrubbing,
                        onScrubChange = progress.onScrubChange,
                        onScrubCommit = progress.onScrubCommit,
                        onScrubCancel = progress.onScrubCancel,
                        modifier = Modifier.weight(1f).height(24.dp),
                    )
                    if (progress.hasDuration) {
                        Text(
                            text = progress.durationText,
                            style =
                                musicTimestampStyle(
                                    color = onSurface.copy(alpha = 0.76f),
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
                                        fontFamily = FontFamily.SansSerif,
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

private fun extractMutedArtworkAccent(bitmap: Bitmap?): Color? {
    if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
    if (bitmap.config == Bitmap.Config.HARDWARE) return null
    val steps = 8
    val hsv = FloatArray(3)
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0
    return try {
        for (iy in 0 until steps) {
            val y = ((iy + 0.5f) / steps * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
            for (ix in 0 until steps) {
                val x = ((ix + 0.5f) / steps * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                val pixel = bitmap[x, y]
                if (android.graphics.Color.alpha(pixel) < 180) continue
                android.graphics.Color.colorToHSV(pixel, hsv)
                if (hsv[1] < 0.18f || hsv[2] < 0.18f) continue
                rSum += android.graphics.Color.red(pixel)
                gSum += android.graphics.Color.green(pixel)
                bSum += android.graphics.Color.blue(pixel)
                count++
            }
        }
        if (count == 0) {
            null
        } else {
            val avgRgb =
                android.graphics.Color.rgb(
                    (rSum / count).toInt(),
                    (gSum / count).toInt(),
                    (bSum / count).toInt(),
                )
            android.graphics.Color.colorToHSV(avgRgb, hsv)
            hsv[1] = hsv[1].coerceIn(0.26f, 0.50f)
            hsv[2] = hsv[2].coerceIn(0.45f, 0.66f)
            Color(android.graphics.Color.HSVToColor(hsv))
        }
    } catch (_: Exception) {
        null
    }
}
