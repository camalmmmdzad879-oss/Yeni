package com.example.feature.home.media

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import com.example.core.common.MediaSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional NotificationListenerService allowing SECRET VAULT to read active media
 * sessions (track title, artist, album art) and control playback cleanly when authorized.
 */
class VaultMediaListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        MediaSessionBridge.onServiceConnected(this)
    }

    override fun onListenerDisconnected() {
        MediaSessionBridge.onServiceDisconnected()
        super.onListenerDisconnected()
    }
}

object MediaSessionBridge {
    private val _state = MutableStateFlow(MediaSessionState())
    val state: StateFlow<MediaSessionState> = _state.asStateFlow()

    @Volatile
    private var activeController: MediaController? = null
    @Volatile
    private var listenerService: VaultMediaListenerService? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(playbackState: PlaybackState?) {
            publishCurrentState(isAccessGranted = true)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishCurrentState(isAccessGranted = true)
        }

        override fun onSessionDestroyed() {
            activeController = null
            publishCurrentState(isAccessGranted = true)
        }
    }

    fun onServiceConnected(service: VaultMediaListenerService) {
        listenerService = service
        refresh(service)
    }

    fun onServiceDisconnected() {
        activeController?.unregisterCallback(controllerCallback)
        activeController = null
        listenerService = null
        _state.value = MediaSessionState(isAccessGranted = false)
    }

    fun isNotificationAccessGranted(context: Context): Boolean {
        val enabled = runCatching {
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        }.getOrNull() ?: return false
        val component = ComponentName(context, VaultMediaListenerService::class.java).flattenToString()
        return enabled.contains(component) || enabled.contains(VaultMediaListenerService::class.java.name)
    }

    fun refresh(context: Context) {
        val granted = isNotificationAccessGranted(context)
        if (!granted) {
            _state.value = MediaSessionState(isAccessGranted = false)
            return
        }
        runCatching {
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                ?: return
            val component = ComponentName(context, VaultMediaListenerService::class.java)
            val sessions = manager.getActiveSessions(component)
            val preferred = sessions.firstOrNull {
                it.playbackState?.state == PlaybackState.STATE_PLAYING
            } ?: sessions.firstOrNull()

            if (preferred?.sessionToken != activeController?.sessionToken) {
                activeController?.unregisterCallback(controllerCallback)
                activeController = preferred
                activeController?.registerCallback(controllerCallback)
            }
            publishCurrentState(isAccessGranted = true)
        }.onFailure {
            _state.value = MediaSessionState(isAccessGranted = granted)
        }
    }

    private fun publishCurrentState(isAccessGranted: Boolean) {
        val controller = activeController
        if (controller == null) {
            _state.value = MediaSessionState(isAccessGranted = isAccessGranted, hasActiveSession = false)
            return
        }
        val metadata = controller.metadata
        val pb = controller.playbackState
        val isPlaying = pb?.state == PlaybackState.STATE_PLAYING || pb?.state == PlaybackState.STATE_BUFFERING
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        val art = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        _state.value = MediaSessionState(
            isAccessGranted = isAccessGranted,
            hasActiveSession = true,
            isPlaying = isPlaying,
            title = title.ifBlank { "Active Media Session" },
            artist = artist,
            sourcePackage = controller.packageName.orEmpty(),
            albumArt = art
        )
    }

    fun togglePlayPause(context: Context) {
        val controller = activeController
        if (controller != null) {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
            publishCurrentState(isAccessGranted = isNotificationAccessGranted(context))
        } else {
            sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
    }

    fun skipNext(context: Context) {
        val controller = activeController
        if (controller != null) {
            controller.transportControls.skipToNext()
        } else {
            sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
        }
    }

    fun skipPrevious(context: Context) {
        val controller = activeController
        if (controller != null) {
            controller.transportControls.skipToPrevious()
        } else {
            sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
    }

    private fun sendMediaKey(context: Context, keyCode: Int) {
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
    }
}
