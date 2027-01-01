package com.butcher.launcher.core.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import androidx.core.content.getSystemService
import com.butcher.launcher.core.common.ProcessSingleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart

internal class MusicSessionRepository private constructor(
    private val context: Context,
) {
    private val sessionManager: MediaSessionManager? = context.applicationContext.getSystemService()
    private val listenerComponent = ComponentName(context.applicationContext, ButcherMusicListenerService::class.java)
    private val permissionRefreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Volatile
    private var activeController: MediaController? = null

    @Volatile
    private var lastObservedPermission: Boolean? = null

    fun notifyPermissionChanged() {
        permissionRefreshes.tryEmit(Unit)
    }

    fun refreshIfNeeded() {
        val hasPerm = hasNotificationListenerAccess()
        if (hasPerm != lastObservedPermission || (hasPerm && activeController == null)) {
            permissionRefreshes.tryEmit(Unit)
        }
    }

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

    @OptIn(ExperimentalCoroutinesApi::class)
    fun stateFlow(): Flow<MusicState> =
        permissionRefreshes
            .onStart { emit(Unit) }
            .flatMapLatest { rawStateFlow() }

    private fun rawStateFlow(): Flow<MusicState> =
        callbackFlow {
            val manager = sessionManager
            val hasAccess = hasNotificationListenerAccess()
            lastObservedPermission = hasAccess
            if (manager == null || !hasAccess) {
                activeController = null
                trySend(MusicState(hasListenerPermission = false))
                awaitClose {}
                return@callbackFlow
            }

            var watchedBindings: List<Pair<MediaController, MediaController.Callback>> = emptyList()

            fun emitPrimary() {
                val primary = selectPrimary(watchedBindings.map { it.first })
                activeController = primary
                trySend(snapshot(primary))
            }

            var rebindActiveSessions: (MediaSession.Token?) -> Unit = {}

            fun createCallback(token: MediaSession.Token): MediaController.Callback =
                object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) {
                        emitPrimary()
                    }

                    override fun onMetadataChanged(metadata: MediaMetadata?) {
                        emitPrimary()
                    }

                    override fun onSessionDestroyed() {
                        rebindActiveSessions(token)
                    }
                }

            fun bindSessions(controllers: List<MediaController>?) {
                watchedBindings.forEach { (controller, cb) ->
                    try {
                        controller.unregisterCallback(cb)
                    } catch (_: Exception) {
                        // Already unregistered.
                    }
                }
                val list = controllers.orEmpty()
                watchedBindings =
                    list.mapNotNull { controller ->
                        val cb = createCallback(controller.sessionToken)
                        try {
                            controller.registerCallback(cb)
                            controller to cb
                        } catch (_: Exception) {
                            // Session released concurrently.
                            null
                        }
                    }
                emitPrimary()
            }

            rebindActiveSessions = { destroyedToken ->
                try {
                    val active =
                        manager
                            .getActiveSessions(listenerComponent)
                            .filter { destroyedToken == null || it.sessionToken != destroyedToken }
                    bindSessions(active)
                } catch (_: SecurityException) {
                    activeController = null
                    trySend(MusicState(hasListenerPermission = false))
                } catch (_: Exception) {
                    bindSessions(emptyList())
                }
            }

            val sessionsListener =
                MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
                    bindSessions(controllers)
                }

            try {
                manager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
                bindSessions(manager.getActiveSessions(listenerComponent))
            } catch (_: SecurityException) {
                activeController = null
                trySend(MusicState(hasListenerPermission = false))
            }

            awaitClose {
                watchedBindings.forEach { (controller, cb) ->
                    try {
                        controller.unregisterCallback(cb)
                    } catch (_: Exception) {
                        // Already unregistered.
                    }
                }
                watchedBindings = emptyList()
                activeController = null
                try {
                    manager.removeOnActiveSessionsChangedListener(sessionsListener)
                } catch (_: Exception) {
                    // Already removed.
                }
            }
        }.flowOn(Dispatchers.Main.immediate)

    private fun resolveActiveController(): MediaController? {
        activeController?.let { return it }
        val manager = sessionManager ?: return null
        if (!hasNotificationListenerAccess()) return null
        return try {
            selectPrimary(manager.getActiveSessions(listenerComponent)).also {
                activeController = it
            }
        } catch (_: Exception) {
            null
        }
    }

    fun togglePlayPause() {
        val ctrl = resolveActiveController() ?: return
        try {
            val state = ctrl.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                ctrl.transportControls.pause()
            } else {
                ctrl.transportControls.play()
            }
        } catch (_: Exception) {
            // Media session closed concurrently.
        }
    }

    fun skipNext() {
        val ctrl = resolveActiveController() ?: return
        try {
            ctrl.transportControls.skipToNext()
        } catch (_: Exception) {
            // Media session closed concurrently.
        }
    }

    fun skipPrevious() {
        val ctrl = resolveActiveController() ?: return
        try {
            ctrl.transportControls.skipToPrevious()
        } catch (_: Exception) {
            // Media session closed concurrently.
        }
    }

    fun seekTo(positionMs: Long) {
        val ctrl = resolveActiveController() ?: return
        try {
            val durationMs = ctrl.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            val clamped =
                if (durationMs > 0L) {
                    positionMs.coerceIn(0L, durationMs)
                } else {
                    positionMs.coerceAtLeast(0L)
                }
            ctrl.transportControls.seekTo(clamped)
        } catch (_: Exception) {
            // Media session closed concurrently.
        }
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
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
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
            album = album,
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
