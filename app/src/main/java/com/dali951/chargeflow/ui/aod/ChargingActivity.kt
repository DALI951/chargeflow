package com.dali951.chargeflow.ui.aod

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.dali951.chargeflow.ChargeFlowApp
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.service.BatteryMonitorService
import com.dali951.chargeflow.service.ChargeFlowNotificationListener
import com.dali951.chargeflow.service.ChargingTriggerJobService
import com.dali951.chargeflow.ui.components.aod.AodScreenContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class ChargingActivity : ComponentActivity() {

    private val app by lazy { application as ChargeFlowApp }
    private var previewModeState = mutableStateOf(false)
    private val previewMode: Boolean get() = previewModeState.value
    private var torchEnabledState = mutableStateOf(false)
    private var lastInteractionMsState = mutableLongStateOf(System.currentTimeMillis())
    private var isPowerSavingPausedState = mutableStateOf(false)
    private var isDimmedState = mutableStateOf(false)
    private var rearFlashCameraId: String? = null

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            if (intent?.action == ACTION_DISMISS_AOD && !previewMode) {
                finishWithoutAnimation()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isPrev = intent.getBooleanExtra(EXTRA_PREVIEW_MODE, false)
        previewModeState.value = isPrev
        isCurrentPreview = isPrev

        configureLockScreenWindow()
        hideSystemBars()
        resolveTorchCamera()

        ContextCompat.registerReceiver(
            this,
            dismissReceiver,
            IntentFilter(ACTION_DISMISS_AOD),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        setContent {
            val prefs by app.prefsRepo.preferences.collectAsState()
            val snapshot by app.liveSnapshot.collectAsState()
            val effectiveCap by app.effectiveCapacityMah.collectAsState()
            val activeSession by app.database.dao().observeActiveSession().collectAsState(initial = null)
            val notifications by ChargeFlowNotificationListener.notifications.collectAsState()
            val mediaState by ChargeFlowNotificationListener.mediaState.collectAsState()

            var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
            var shiftStep by remember { mutableLongStateOf(0L) }
            var burnX by remember { mutableFloatStateOf(0f) }
            var burnY by remember { mutableFloatStateOf(0f) }

            val isDimmed = isDimmedState.value
            val isPowerSavingPaused = isPowerSavingPausedState.value

            // Refresh clock + live battery + inactivity timers (Power Saving, Dim, Hide After)
            LaunchedEffect(prefs.powerSavingSeconds, prefs.dimAfterSeconds, prefs.hideAfterSeconds, previewMode) {
                while (true) {
                    nowMs = System.currentTimeMillis()
                    val snap = withContext(Dispatchers.IO) {
                        if (app.isServiceRunning.value) {
                            app.readCurrentSnapshot()
                        } else {
                            app.telemetryRecorder.sampleAndRecord().snapshot
                        }
                    }

                    // Auto-dismiss live AOD when unplugged even in zero-notification mode
                    if (!previewMode && !snap.isPlugged) {
                        if (!app.isServiceRunning.value) {
                            ChargingTriggerJobService.schedule(this@ChargingActivity)
                        }
                        finishWithoutAnimation()
                        break
                    }
                    val idleSec = (nowMs - lastInteractionMsState.longValue) / 1000L

                    isPowerSavingPausedState.value = !previewMode &&
                        prefs.powerSavingSeconds > 0 &&
                        idleSec >= prefs.powerSavingSeconds

                    val shouldDim = !previewMode && prefs.dimAfterSeconds > 0 && idleSec >= prefs.dimAfterSeconds
                    if (shouldDim != isDimmedState.value) {
                        isDimmedState.value = shouldDim
                        applyWindowBrightness(if (shouldDim) 0.04f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
                    }

                    if (!previewMode && prefs.hideAfterSeconds > 0 && idleSec >= prefs.hideAfterSeconds) {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        sendBroadcast(Intent(BatteryMonitorService.ACTION_AOD_AUTO_HIDDEN).setPackage(packageName))
                        finishWithoutAnimation()
                        break
                    }

                    delay(if (isPowerSavingPausedState.value) 2_000L else 500L)
                }
            }

            // OLED burn-in smooth Lissajous pixel shift every 60 seconds
            LaunchedEffect(prefs.burnInProtection) {
                if (!prefs.burnInProtection) {
                    burnX = 0f; burnY = 0f
                    return@LaunchedEffect
                }
                while (true) {
                    delay(60_000L)
                    shiftStep++
                    val t = shiftStep * 0.62
                    burnX = (sin(t) * 12.0).toFloat()
                    burnY = (cos(t * 0.73 + PI / 4.0) * 18.0).toFloat()
                }
            }

            val animOffX by animateDpAsState(burnX.dp, tween(1200), label = "bx")
            val animOffY by animateDpAsState(burnY.dp, tween(1200), label = "by")
            val contentAlpha by animateFloatAsState(if (isDimmed) 0.42f else 1f, tween(600), label = "dim")

            val etaMs = remember(snapshot, effectiveCap, activeSession) {
                val avgCur = activeSession?.takeIf { it.sampleCount >= 4 }?.let {
                    if (it.isCharge) it.avgAbsCurrentMa else -it.avgAbsCurrentMa
                }
                BatteryFormatters.estimateRemainingMs(snapshot, effectiveCap, avgCur)
            }
            val chargeDurMs = activeSession?.takeIf { it.isCharge }?.durationMs(nowMs)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(prefs.doubleTapToExit) {
                        detectTapGestures(
                            onTap = { wakeInteraction() },
                            onDoubleTap = {
                                if (prefs.doubleTapToExit || previewMode) {
                                    exitByUser()
                                }
                            },
                        )
                    },
            ) {
                AodScreenContent(
                    snapshot = snapshot,
                    prefs = prefs,
                    nowMs = nowMs,
                    estimateMs = etaMs,
                    chargingDurationMs = chargeDurMs,
                    notifications = notifications,
                    mediaState = mediaState,
                    isTorchOn = torchEnabledState.value,
                    animate = !isPowerSavingPaused,
                    isPreviewBanner = previewMode,
                    onMoreInfo = { openMainDetails() },
                    onToggleTorch = { toggleTorch() },
                    onLaunchCamera = { launchCamera() },
                    onMediaPrev = {
                        wakeInteraction()
                        ChargeFlowNotificationListener.skipPrevious()
                    },
                    onMediaToggle = {
                        wakeInteraction()
                        ChargeFlowNotificationListener.togglePlayPause()
                    },
                    onMediaNext = {
                        wakeInteraction()
                        ChargeFlowNotificationListener.skipNext()
                    },
                    modifier = Modifier
                        .offset(x = animOffX, y = animOffY)
                        .alpha(contentAlpha),
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val isPrev = intent.getBooleanExtra(EXTRA_PREVIEW_MODE, false)
        previewModeState.value = isPrev
        isCurrentPreview = isPrev
        wakeInteraction()
    }

    override fun onResume() {
        super.onResume()
        isForeground = true
        lastPausedNonFinishingElapsedMs = 0L
        isCurrentPreview = previewMode
        wakeInteraction()
        hideSystemBars()
    }

    private fun wakeInteraction() {
        lastInteractionMsState.longValue = System.currentTimeMillis()
        isPowerSavingPausedState.value = false
        if (isDimmedState.value) {
            isDimmedState.value = false
            applyWindowBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        }
    }

    override fun onPause() {
        isForeground = false
        if (!isFinishing) {
            lastPausedNonFinishingElapsedMs = SystemClock.elapsedRealtime()
        }
        super.onPause()
    }

    override fun onDestroy() {
        isForeground = false
        isCurrentPreview = false
        if (torchEnabledState.value) {
            setTorch(false)
        }
        runCatching { unregisterReceiver(dismissReceiver) }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        super.onBackPressed()
        if (!previewMode) {
            sendBroadcast(Intent(BatteryMonitorService.ACTION_AOD_USER_DISMISSED).setPackage(packageName))
        }
    }

    private fun configureLockScreenWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun applyWindowBrightness(brightness: Float) {
        val lp = window.attributes
        lp.screenBrightness = brightness
        window.attributes = lp
    }

    private fun exitByUser() {
        if (!previewMode) {
            sendBroadcast(Intent(BatteryMonitorService.ACTION_AOD_USER_DISMISSED).setPackage(packageName))
        }
        finishWithoutAnimation()
    }

    private fun finishWithoutAnimation() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun openMainDetails() {
        if (!previewMode) {
            sendBroadcast(Intent(BatteryMonitorService.ACTION_AOD_USER_DISMISSED).setPackage(packageName))
        }
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val launchMain = {
            startActivity(
                Intent(this, com.dali951.chargeflow.MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                },
            )
            finishWithoutAnimation()
        }
        if (km.isKeyguardLocked) {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = launchMain()
                },
            )
        } else {
            launchMain()
        }
    }

    private fun resolveTorchCamera() {
        runCatching {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            rearFlashCameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }
    }

    private fun toggleTorch() = setTorch(!torchEnabledState.value)

    private fun setTorch(on: Boolean) {
        val id = rearFlashCameraId ?: return
        runCatching {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm.setTorchMode(id, on)
            torchEnabledState.value = on
        }
    }

    private fun launchCamera() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val action = if (km.isKeyguardLocked) {
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
        } else {
            MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
        }
        runCatching {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            runCatching {
                startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    companion object {
        const val EXTRA_PREVIEW_MODE = "extra_preview_mode"
        const val ACTION_DISMISS_AOD = "com.dali951.chargeflow.DISMISS_AOD"

        @Volatile
        var isForeground: Boolean = false
            private set

        @Volatile
        var isCurrentPreview: Boolean = false
            private set

        @Volatile
        private var lastPausedNonFinishingElapsedMs: Long = 0L

        /** Accounts for onPause() firing slightly before ACTION_SCREEN_OFF on physical power-button press. */
        fun isActiveOrJustPausedForScreenOff(): Boolean {
            if (isForeground) return true
            val pausedAt = lastPausedNonFinishingElapsedMs
            return pausedAt > 0L && (SystemClock.elapsedRealtime() - pausedAt) in 0L..1_500L
        }

        fun launchPreview(context: Context) {
            context.startActivity(
                Intent(context, ChargingActivity::class.java).apply {
                    putExtra(EXTRA_PREVIEW_MODE, true)
                },
            )
        }
    }
}
