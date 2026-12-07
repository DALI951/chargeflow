package com.dali951.chargeflow.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Plays battery limit / overheat alert tones on USAGE_ALARM with transient audio focus
 * and an automatic 30-second safety stop cap.
 */
object AlarmPlayer {

    private const val MAX_ALARM_DURATION_MS = 30_000L
    private const val PREVIEW_DURATION_MS = 5_000L

    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var audioManager: AudioManager? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isPreview = MutableStateFlow(false)
    val isPreview: StateFlow<Boolean> = _isPreview.asStateFlow()

    private val stopRunnable = Runnable { stop() }

    @Synchronized
    fun start(context: Context, toneUriString: String?, preview: Boolean = false) {
        stop()
        val appCtx = context.applicationContext
        val uri = toneUriString?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager = am
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { }
            .build()
        focusRequest = req
        runCatching { am.requestAudioFocus(req) }

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(appCtx, uri)
                isLooping = true
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            _isPlaying.value = true
            _isPreview.value = preview
            val cap = if (preview) PREVIEW_DURATION_MS else MAX_ALARM_DURATION_MS
            handler.postDelayed(stopRunnable, cap)
        }.onFailure {
            stop()
        }
    }

    @Synchronized
    fun stop() {
        handler.removeCallbacks(stopRunnable)
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
        focusRequest?.let { req ->
            runCatching { audioManager?.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
        _isPlaying.value = false
        _isPreview.value = false
    }

    fun resolveToneTitle(context: Context, uriString: String?): String {
        val uri = uriString?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return "Default"
        val title = runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
        return if (uriString.isNullOrBlank()) {
            if (!title.isNullOrBlank()) "Default ($title)" else "Default"
        } else {
            title?.takeIf { it.isNotBlank() } ?: "Custom"
        }
    }
}

class AlarmStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        AlarmPlayer.stop()
        val notifId = intent?.getIntExtra(EXTRA_NOTIF_ID, -1) ?: -1
        if (notifId > 0) {
            NotificationHelper.cancelAlert(context, notifId)
        }
    }

    companion object {
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
