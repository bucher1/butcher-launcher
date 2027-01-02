package com.butcher.launcher.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcher.launcher.core.common.celsiusToDisplayTemp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

private val SCREENSAVER_CLOCK_COLOR = Color(0xFFC4C8D0)
private val SCREENSAVER_SUBTLE_COLOR = Color(0xFF7D838E)
private val SCREENSAVER_TELEMETRY_COLOR = Color(0xFF8C929E)
private val SCREENSAVER_ICON_COLOR = Color(0xFF737984)

private val DRIFT_STEPS_DP =
    listOf(
        0 to 0,
        5 to -3,
        8 to 2,
        4 to 5,
        -4 to 4,
        -8 to 1,
        -6 to -4,
        -2 to -5,
        3 to -2,
    )

internal fun screensaverDriftOffsetDp(epochMs: Long): Pair<Int, Int> {
    val stepCount = DRIFT_STEPS_DP.size
    val minuteBucket = (((epochMs / 60_000L) % stepCount).toInt() + stepCount) % stepCount
    return DRIFT_STEPS_DP[minuteBucket]
}

internal fun formatScreensaverMusicText(
    isPlaying: Boolean,
    title: String,
    artist: String,
): String? {
    if (!isPlaying) return null
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return null
    val cleanArtist = artist.trim()
    return if (cleanArtist.isNotEmpty()) "$cleanTitle — $cleanArtist" else cleanTitle
}

@Composable
internal fun StealthClockScreensaverOverlay(
    state: DashboardUiState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDismiss)

    val locale = LocalLocale.current.platformLocale
    val timeZoneId = TimeZone.getDefault().id
    val clock = rememberClockDisplayParts(state.nowEpochMs, state.settings.clockFormat, locale)
    val fullDateFmt = remember(locale, timeZoneId) { SimpleDateFormat("EEEE, MMMM d", locale) }
    val fullDateText = fullDateFmt.format(Date(state.nowEpochMs)).uppercase(locale)

    val (rawDriftX, rawDriftY) = screensaverDriftOffsetDp(state.nowEpochMs)
    val driftX by
        animateDpAsState(
            targetValue = rawDriftX.dp,
            animationSpec = tween(durationMillis = 1_200),
            label = "screensaverDriftX",
        )
    val driftY by
        animateDpAsState(
            targetValue = rawDriftY.dp,
            animationSpec = tween(durationMillis = 1_200),
            label = "screensaverDriftY",
        )

    val smoothSpeed = rememberSmoothSpeed(state.displaySpeedFloat)
    val speedUnit = if (state.useMph) "mph" else "km/h"

    val playingMusicText =
        formatScreensaverMusicText(
            isPlaying = state.music.isPlaying,
            title = state.music.title,
            artist = state.music.artist,
        )

    val weather = state.weather
    val weatherVisual =
        if (state.settings.showWeather && weather != null) {
            resolveWeatherVisual(
                symbolCode = weather.symbolCode,
                isNightFallback = isLocalNightHour(state.nowEpochMs),
                windSpeedKmh = weather.windSpeedKmh,
            )
        } else {
            null
        }

    val dismissInteraction = remember { MutableInteractionSource() }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = dismissInteraction,
                    indication = null,
                    onClick = onDismiss,
                ),
    ) {
        // Centerpiece: Pure OLED Stealth Clock & Full Date (Concept 1 style, no exit hint).
        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(
                            x = driftX.roundToPx(),
                            y = (driftY - 12.dp).roundToPx(),
                        )
                    },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = clock.timeDigits,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 112.sp,
                            lineHeight = 112.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-2.5).sp,
                            fontFeatureSettings = "tnum",
                            color = SCREENSAVER_CLOCK_COLOR,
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
                if (clock.amPm.isNotEmpty()) {
                    Text(
                        text = clock.amPm,
                        style =
                            TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 22.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 1.sp,
                                color = SCREENSAVER_SUBTLE_COLOR,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                        modifier = Modifier.padding(start = 8.dp, top = 12.dp),
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = fullDateText,
                style =
                    TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 18.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 2.6.sp,
                        color = SCREENSAVER_SUBTLE_COLOR,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                maxLines = 1,
                softWrap = false,
            )
        }

        // Subtle Bottom Telemetry Strip (Concept 2 style: Speed | Playing Music | Weather).
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MinimalSpeedGaugeIcon(
                    tint = SCREENSAVER_ICON_COLOR,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "$smoothSpeed $speedUnit",
                    style =
                        TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 15.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                            color = SCREENSAVER_TELEMETRY_COLOR,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (playingMusicText != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Lucide.Music,
                            contentDescription = null,
                            tint = SCREENSAVER_ICON_COLOR,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = playingMusicText,
                            style =
                                TextStyle(
                                    fontFamily = FontFamily.Default,
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = SCREENSAVER_TELEMETRY_COLOR,
                                    textDirection = TextDirection.Content,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                            maxLines = 1,
                            softWrap = false,
                            modifier =
                                Modifier.basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    repeatDelayMillis = 2_400,
                                    initialDelayMillis = 1_600,
                                    spacing = MarqueeSpacing(32.dp),
                                    velocity = 26.dp,
                                ),
                        )
                    }
                }
            }

            if (weather != null && weatherVisual != null) {
                val useF = state.settings.resolveUseFahrenheit()
                val tempDisplay = celsiusToDisplayTemp(weather.temperatureC, useF)
                val unit = if (useF) "°F" else "°C"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = weatherVisual.icon,
                        contentDescription = null,
                        tint = weatherVisual.tint.copy(alpha = 0.72f),
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "$tempDisplay$unit · ${weatherVisual.label}",
                        style =
                            TextStyle(
                                fontFamily = FontFamily.Default,
                                fontSize = 15.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                color = SCREENSAVER_TELEMETRY_COLOR,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalSpeedGaugeIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.5.dp.toPx()
        val inset = strokePx
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        drawArc(
            color = tint,
            startAngle = 145f,
            sweepAngle = 250f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        val center = Offset(size.width / 2f, size.height * 0.56f)
        drawLine(
            color = tint,
            start = center,
            end = Offset(size.width * 0.74f, size.height * 0.30f),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = tint,
            radius = strokePx * 0.75f,
            center = center,
        )
    }
}
