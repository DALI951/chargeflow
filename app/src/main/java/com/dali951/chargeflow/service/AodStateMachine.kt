package com.dali951.chargeflow.service

import com.dali951.chargeflow.data.prefs.AodActivationMode

enum class AodAction { NONE, LAUNCH, DISMISS }

data class AodSuppressionState(
    val userPressedPowerOnAod: Boolean = false,
    val userDismissedUnlocked: Boolean = false,
    val autoHiddenForWake: Boolean = false,
)

/**
 * Pure-Kotlin state machine governing AOD ChargingActivity launch, screen-lock re-trigger,
 * hardware power-button loop avoidance, double-tap dismiss, hide-after timeout, and schedule gating.
 */
class AodStateMachine(initial: AodSuppressionState = AodSuppressionState()) {

    var state: AodSuppressionState = initial
        private set

    fun onPowerConnected(
        mode: AodActivationMode,
        isLockedOrScreenOff: Boolean,
        inQuietSchedule: Boolean,
    ): AodAction {
        state = AodSuppressionState()
        if (inQuietSchedule || mode == AodActivationMode.NEVER) return AodAction.NONE
        return when (mode) {
            AodActivationMode.ALWAYS_WHEN_CHARGING -> AodAction.LAUNCH
            AodActivationMode.LOCKED_AND_CHARGING ->
                if (isLockedOrScreenOff) AodAction.LAUNCH else AodAction.NONE
            AodActivationMode.NEVER -> AodAction.NONE
        }
    }

    fun onPowerDisconnected(): AodAction {
        state = AodSuppressionState()
        return AodAction.DISMISS
    }

    fun onScreenOff(
        isPlugged: Boolean,
        mode: AodActivationMode,
        aodInForeground: Boolean,
        inQuietSchedule: Boolean,
    ): AodAction {
        if (!isPlugged) return AodAction.NONE
        // User pressed the physical power button while already looking at AOD -> turn screen off, DO NOT re-wake!
        if (aodInForeground) {
            state = state.copy(userPressedPowerOnAod = true)
            return AodAction.DISMISS
        }
        if (mode == AodActivationMode.NEVER || inQuietSchedule || state.autoHiddenForWake || state.userPressedPowerOnAod) {
            return AodAction.NONE
        }
        // User locked the phone from launcher / another app while plugged in -> show AOD.
        state = state.copy(userDismissedUnlocked = false)
        return AodAction.LAUNCH
    }

    fun onUserPresent() {
        state = state.copy(userPressedPowerOnAod = false, autoHiddenForWake = false)
    }

    fun onUserDismissed() {
        state = state.copy(userDismissedUnlocked = true)
    }

    fun onAutoHidden() {
        state = state.copy(autoHiddenForWake = true)
    }

    fun onScheduleTick(
        inQuietSchedule: Boolean,
        aodInForeground: Boolean,
        isPreview: Boolean,
    ): AodAction {
        // Actively dismiss an open non-preview AOD when entering Hide From.
        // Exiting at Hide Until does NOT abruptly wake a sleeping screen.
        if (inQuietSchedule && aodInForeground && !isPreview) {
            return AodAction.DISMISS
        }
        return AodAction.NONE
    }
}
