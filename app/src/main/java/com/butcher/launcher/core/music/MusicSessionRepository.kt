package com.butcher.launcher.core.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import androidx.core.content.getSystemService
import com.butcher.launcher.core.common.ProcessSingleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

internal class MusicSessionRepository private constructor(
    private val context: Context,
) {
    private val sessionManager: MediaSessionManager? = context.applicationContext.getSystemService()
    private val listenerComponent = ComponentName(context.applicationContext, ButcherMusicListenerService::class.java)

    @Volatile
    private var activeController: MediaController? = null

    fun hasNotificationListenerAccess(): Boolean {
        val enabled =
            Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ) ?: return false
        return enabled.contains(listenerComponent.flattenToString()) ||
            enabled.contains(listenerComponent.flattenToShortString())
    }

    fun openListenerSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun stateFlow(): Flow<MusicState> =
        callbackFlow {
            val manager = sessionManager
            if (manager == null || !hasNotificationListenerAccess()) {
                activeController = null
                trySend(MusicState(hasListenerPermission = false))
                awaitClose {}
                return@callbackFlow
            }

            var watched: MediaController? = null
            val controllerCallback =
                object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) {
                        trySend(snapshot(watched))
                    }

                    override fun onMetadataChanged(metadata: MediaMetadata?) {
                        trySend(snapshot(watched))
                    }
                }

            fun bindPrimary(controllers: List<MediaController>?) {
                watched?.unregisterCallback(controllerCallback)
                val primary = selectPrimary(controllers.orEmpty())
                watched = primary
                activeController = primary
                primary?.registerCallback(controllerCallback)
                trySend(snapshot(primary))
            }

            val sessionsListener =
                MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
                    bindPrimary(controllers)
                }

            try {
                manager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
                bindPrimary(manager.getActiveSessions(listenerComponent))
            } catch (_: SecurityException) {
                activeController = null
                trySend(MusicState(hasListenerPermission = false))
            }

            awaitClose {
                watched?.unregisterCallback(controllerCallback)
                activeController = null
                try {
                    manager.removeOnActiveSessionsChangedListener(sessionsListener)
                } catch (_: Exception) {
                    // Already removed.
                }
            }
        }.flowOn(Dispatchers.Main.immediate)

    fun togglePlayPause() {
        val ctrl = activeController ?: return
        val state = ctrl.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
            ctrl.transportControls.pause()
        } else {
            ctrl.transportControls.play()
        }
    }

    fun skipNext() {
        activeController?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        activeController?.transportControls?.skipToPrevious()
    }

    private fun selectPrimary(controllers: List<MediaController>): MediaController? {
        if (controllers.isEmpty()) return null
        return controllers.firstOrNull {
            val st = it.playbackState?.state
            st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
        } ?: controllers.firstOrNull {
            !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank()
        } ?: controllers.first()
    }

    private fun snapshot(controller: MediaController?): MusicState {
        if (controller == null) {
            return MusicState(hasListenerPermission = true, hasActiveSession = false)
        }
        val metadata = controller.metadata
        val title =
            metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: ""
        val artist =
            metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?: ""
        val artwork =
            metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val playback = controller.playbackState
        val st = playback?.state
        val playing = st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
        val positionMs = playback?.position?.coerceAtLeast(0L) ?: 0L
        val lastUpdateMs = playback?.lastPositionUpdateTime ?: 0L
        val speed = playback?.playbackSpeed ?: 1f
        return MusicState(
            hasListenerPermission = true,
            isPlaying = playing,
            hasActiveSession = title.isNotBlank() || playing,
            title = title,
            artist = artist,
            packageName = controller.packageName,
            artwork = artwork,
            positionMs = positionMs,
            durationMs = durationMs,
            positionUpdateElapsedMs = lastUpdateMs,
            playbackSpeed = speed,
        )
    }

    companion object {
        private val holder = ProcessSingleton(::MusicSessionRepository)

        fun get(context: Context): MusicSessionRepository = holder.get(context)
    }
}
