package com.butcher.launcher.ui.dashboard

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                onSeek((frac * music.durationMs).roundToLong())
            }
        },
        onScrubCancel = { scrubFraction = null },
    )
}

/**
 * Unified left-side full-bleed album artwork music card, sized cleanly to sit
 * between the top-left clock/weather and bottom-left speedometer with zero overlap.
 */
@Composable
internal fun FullBleedMusicCard(
    music: MusicState,
    hazeState: HazeState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onOpenMediaAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalButcherGlassConfig.current
    val cardShape = RoundedCornerShape(glass.cornerRadiusDp.dp)

    if (!music.hasListenerPermission) {
        MediaPermissionPromptCard(
            hazeState = hazeState,
            onOpenMediaAccess = onOpenMediaAccess,
            modifier = modifier.width(364.dp),
        )
        return
    }

    val progress = rememberLiveTrackProgress(music = music, onSeek = onSeek)
    val artworkBitmap = remember(music.artwork) { music.artwork?.asImageBitmap() }
    val borderAlpha = glass.borderAlpha.coerceIn(0f, 0.45f)

    Box(
        modifier =
            modifier
                .width(364.dp)
                .height(296.dp)
                .butcherGlass(shape = cardShape, hazeState = hazeState)
                .clip(cardShape),
    ) {
        if (artworkBitmap != null) {
            Image(
                bitmap = artworkBitmap,
                contentDescription = music.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF282B32), Color(0xFF15171B)),
                            ),
                        ),
                contentAlignment = Alignment.TopCenter,
            ) {
                Icon(
                    imageVector = Lucide.Music,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.24f),
                    modifier = Modifier.padding(top = 28.dp).size(52.dp),
                )
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops =
                                arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.06f),
                                    0.48f to Color.Black.copy(alpha = 0.48f),
                                    0.74f to Color.Black.copy(alpha = 0.84f),
                                    1.0f to Color.Black.copy(alpha = 0.95f),
                                ),
                        ),
                    ),
        )

        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = music.title.ifBlank { "Playing" },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (music.artist.isNotBlank()) {
                    Text(
                        text = music.artist,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color.White.copy(alpha = 0.78f),
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                SlimProgressTrack(
                    progress = progress.displayProgress,
                    activeColor = Color.White,
                    trackColor = Color.White.copy(alpha = 0.30f),
                    seekEnabled = progress.hasDuration,
                    isScrubbing = progress.isScrubbing,
                    onScrubChange = progress.onScrubChange,
                    onScrubCommit = progress.onScrubCommit,
                    onScrubCancel = progress.onScrubCancel,
                    modifier = Modifier.fillMaxWidth().height(32.dp),
                )
                TrackTimeRow(
                    elapsedText = progress.elapsedText,
                    durationText = progress.durationText,
                    textColor = Color.White.copy(alpha = 0.80f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrev, modifier = Modifier.size(46.dp)) {
                    Icon(
                        imageVector = Lucide.SkipBack,
                        contentDescription = "Previous",
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(52.dp)) {
                    Icon(
                        imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                        contentDescription = if (music.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(46.dp)) {
                    Icon(
                        imageVector = Lucide.SkipForward,
                        contentDescription = "Next",
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        if (borderAlpha > 0.005f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = (borderAlpha * 1.05f).coerceAtMost(0.42f)),
                            shape = cardShape,
                        ),
            )
        }
    }
}

@Composable
private fun TrackTimeRow(
    elapsedText: String,
    durationText: String,
    textColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = elapsedText,
            style =
                TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    color = textColor,
                ),
            maxLines = 1,
        )
        Text(
            text = durationText,
            style =
                TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    color = textColor,
                ),
            maxLines = 1,
        )
    }
}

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
 * Concept 1: Modern horizontal split frosted-glass card with square cover art on the left,
 * crisp track info + scrubber on the right, and a bold circular Play/Pause button.
 */
@Composable
internal fun HorizontalSplitMusicCard(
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
            modifier = modifier.width(420.dp),
        )
        return
    }
    val progress = rememberLiveTrackProgress(music = music, onSeek = onSeek)
    val artworkBitmap = remember(music.artwork) { music.artwork?.asImageBitmap() }
    val borderAlpha = glass.borderAlpha.coerceIn(0f, 0.45f)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier =
            modifier
                .width(420.dp)
                .height(148.dp)
                .butcherGlass(shape = cardShape, hazeState = hazeState)
                .clip(cardShape),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(120.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF23262C)),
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
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = music.title.ifBlank { "Playing" },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (music.artist.isNotBlank()) {
                        Text(
                            text = music.artist,
                            fontSize = 13.5.sp,
                            color = onSurfaceMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    SlimProgressTrack(
                        progress = progress.displayProgress,
                        activeColor = onSurface,
                        trackColor = onSurface.copy(alpha = 0.25f),
                        seekEnabled = progress.hasDuration,
                        isScrubbing = progress.isScrubbing,
                        onScrubChange = progress.onScrubChange,
                        onScrubCommit = progress.onScrubCommit,
                        onScrubCancel = progress.onScrubCancel,
                        modifier = Modifier.fillMaxWidth().height(20.dp),
                    )
                    TrackTimeRow(
                        elapsedText = progress.elapsedText,
                        durationText = progress.durationText,
                        textColor = onSurfaceMuted,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Lucide.SkipBack,
                            contentDescription = "Previous",
                            tint = onSurface.copy(alpha = 0.88f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(onSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        IconButton(onClick = onPlayPause, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                                contentDescription = if (music.isPlaying) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Lucide.SkipForward,
                            contentDescription = "Next",
                            tint = onSurface.copy(alpha = 0.88f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        if (borderAlpha > 0.005f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = (borderAlpha * 1.05f).coerceAtMost(0.42f)),
                            shape = cardShape,
                        ),
            )
        }
    }
}

/**
 * Concept 2: Modern EV/CarPlay-inspired card with a floating square album cover over a
 * soft blurred ambient artwork backdrop and clean minimalist controls.
 */
@Composable
internal fun AmbientArtMusicCard(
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
            modifier = modifier.width(296.dp),
        )
        return
    }
    val progress = rememberLiveTrackProgress(music = music, onSeek = onSeek)
    val artworkBitmap = remember(music.artwork) { music.artwork?.asImageBitmap() }
    val borderAlpha = glass.borderAlpha.coerceIn(0f, 0.45f)

    Box(
        modifier =
            modifier
                .width(296.dp)
                .height(312.dp)
                .butcherGlass(shape = cardShape, hazeState = hazeState)
                .clip(cardShape),
    ) {
        if (artworkBitmap != null) {
            Image(
                bitmap = artworkBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(28.dp),
                alpha = 0.36f,
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.18f), Color.Black.copy(alpha = 0.72f)),
                        ),
                    ),
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(144.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF23262C)),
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
                        tint = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = music.title.ifBlank { "Playing" },
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (music.artist.isNotBlank()) {
                    Text(
                        text = music.artist,
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.76f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                SlimProgressTrack(
                    progress = progress.displayProgress,
                    activeColor = Color.White,
                    trackColor = Color.White.copy(alpha = 0.28f),
                    seekEnabled = progress.hasDuration,
                    isScrubbing = progress.isScrubbing,
                    onScrubChange = progress.onScrubChange,
                    onScrubCommit = progress.onScrubCommit,
                    onScrubCancel = progress.onScrubCancel,
                    modifier = Modifier.fillMaxWidth().height(26.dp),
                )
                TrackTimeRow(
                    elapsedText = progress.elapsedText,
                    durationText = progress.durationText,
                    textColor = Color.White.copy(alpha = 0.76f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrev, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Lucide.SkipBack,
                        contentDescription = "Previous",
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                        contentDescription = if (music.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Lucide.SkipForward,
                        contentDescription = "Next",
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        if (borderAlpha > 0.005f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = (borderAlpha * 1.05f).coerceAtMost(0.42f)),
                            shape = cardShape,
                        ),
            )
        }
    }
}

/**
 * Concept 3: Sleek wide bottom ticker capsule with rounded-square album art,
 * title/artist + standard horizontal seek bar, and 3 compact transport icons on the right.
 */
@Composable
internal fun SlimTickerMusicCard(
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
            modifier = modifier.width(460.dp),
        )
        return
    }
    val progress = rememberLiveTrackProgress(music = music, onSeek = onSeek)
    val artworkBitmap = remember(music.artwork) { music.artwork?.asImageBitmap() }
    val borderAlpha = glass.borderAlpha.coerceIn(0f, 0.45f)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier =
            modifier
                .width(520.dp)
                .height(92.dp)
                .butcherGlass(shape = cardShape, hazeState = hazeState)
                .clip(cardShape),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF23262C)),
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
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = music.title.ifBlank { "Playing" },
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (music.artist.isNotBlank()) {
                    Text(
                        text = music.artist,
                        fontSize = 12.sp,
                        color = onSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SlimProgressTrack(
                    progress = progress.displayProgress,
                    activeColor = onSurface,
                    trackColor = onSurface.copy(alpha = 0.25f),
                    seekEnabled = progress.hasDuration,
                    isScrubbing = progress.isScrubbing,
                    onScrubChange = progress.onScrubChange,
                    onScrubCommit = progress.onScrubCommit,
                    onScrubCancel = progress.onScrubCancel,
                    modifier = Modifier.fillMaxWidth().height(16.dp),
                )
                TrackTimeRow(
                    elapsedText = progress.elapsedText,
                    durationText = progress.durationText,
                    textColor = onSurfaceMuted,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrev, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Lucide.SkipBack,
                        contentDescription = "Previous",
                        tint = onSurface.copy(alpha = 0.90f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(42.dp)) {
                    Icon(
                        imageVector = if (music.isPlaying) Lucide.Pause else Lucide.Play,
                        contentDescription = if (music.isPlaying) "Pause" else "Play",
                        tint = onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Lucide.SkipForward,
                        contentDescription = "Next",
                        tint = onSurface.copy(alpha = 0.90f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        if (borderAlpha > 0.005f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = (borderAlpha * 1.05f).coerceAtMost(0.42f)),
                            shape = cardShape,
                        ),
            )
        }
    }
}
