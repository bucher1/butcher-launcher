package com.butcher.launcher.core.music

import android.service.notification.NotificationListenerService

/**
 * Bound by Android's notification manager so MediaSessionManager can observe
 * active media playback across Spotify, YouTube Music, Apple Music, etc.
 */
class ButcherMusicListenerService : NotificationListenerService()
