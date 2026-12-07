package com.dali951.chargeflow.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AodNotificationItem(
    val packageName: String,
    val count: Int,
)

data class MediaPlaybackState(
    val packageName: String,
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val artwork: Bitmap? = null,
)

/**
 * Powers real unlocked AOD notification badges and live MediaSession playback controls.
 */
class ChargeFlowNotificationListener : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publishMedia()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publishMedia()
        override fun onSessionDestroyed() = refreshMediaSessions()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        instance = this
        refreshNotifications()
        startMediaListening()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
        stopMediaListening()
        instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    private fun startMediaListening() {
        runCatching {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionManager = msm
            val cn = ComponentName(this, ChargeFlowNotificationListener::class.java)
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn)
            bindBestController(msm.getActiveSessions(cn))
        }
    }

    private fun stopMediaListening() {
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
        _mediaState.value = null
    }

    private fun refreshMediaSessions() {
        runCatching {
            val cn = ComponentName(this, ChargeFlowNotificationListener::class.java)
            val list = mediaSessionManager?.getActiveSessions(cn).orEmpty()
            bindBestController(list)
        }
    }

    private fun bindBestController(controllers: List<MediaController>) {
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        val chosen = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.playbackState?.state in listOf(
                PlaybackState.STATE_PAUSED,
                PlaybackState.STATE_BUFFERING,
            ) && !it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank()
        }
        activeController = chosen
        chosen?.registerCallback(controllerCallback)
        publishMedia()
    }

    private fun publishMedia() {
        val c = activeController
        if (c == null) {
            _mediaState.value = null
            return
        }
        val meta = c.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: ""
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val state = c.playbackState?.state ?: PlaybackState.STATE_NONE
        val isPlaying = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        if (title.isBlank() && !isPlaying) {
            _mediaState.value = null
            return
        }
        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        _mediaState.value = MediaPlaybackState(
            packageName = c.packageName,
            title = title.ifBlank { c.packageName },
            artist = artist,
            isPlaying = isPlaying,
            artwork = art,
        )
    }

    private fun refreshNotifications() {
        val list = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val ownPkg = packageName
        val filtered = list.filter { sbn ->
            val flags = sbn.notification.flags
            val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
            val isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
            val isForeground = (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
            sbn.packageName != ownPkg && !isOngoing && !isGroupSummary && !isForeground && sbn.isClearable
        }
        val grouped = filtered.groupBy { it.packageName }
            .map { (pkg, items) -> AodNotificationItem(pkg, items.size) }
            .sortedByDescending { it.count }
        _notifications.value = grouped
    }

    companion object {
        @Volatile
        private var instance: ChargeFlowNotificationListener? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _notifications = MutableStateFlow<List<AodNotificationItem>>(emptyList())
        val notifications: StateFlow<List<AodNotificationItem>> = _notifications.asStateFlow()

        private val _mediaState = MutableStateFlow<MediaPlaybackState?>(null)
        val mediaState: StateFlow<MediaPlaybackState?> = _mediaState.asStateFlow()

        fun togglePlayPause() {
            val c = instance?.activeController ?: return
            val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
            if (playing) c.transportControls.pause() else c.transportControls.play()
        }

        fun skipNext() {
            instance?.activeController?.transportControls?.skipToNext()
        }

        fun skipPrevious() {
            instance?.activeController?.transportControls?.skipToPrevious()
        }
    }
}
