package com.dali951.chargeflow.service

import com.dali951.chargeflow.data.prefs.AodActivationMode
import org.junit.Assert.assertEquals
import org.junit.Test

class AodStateMachineTest {

    @Test
    fun powerButtonInsideAodDismissesWithoutWakeLoop() {
        val sm = AodStateMachine()
        assertEquals(
            AodAction.LAUNCH,
            sm.onPowerConnected(AodActivationMode.ALWAYS_WHEN_CHARGING, isLockedOrScreenOff = false, inQuietSchedule = false),
        )
        // Pressing physical power button while AOD is visible -> dismiss & suppress re-launch
        assertEquals(
            AodAction.DISMISS,
            sm.onScreenOff(isPlugged = true, mode = AodActivationMode.ALWAYS_WHEN_CHARGING, aodInForeground = true, inQuietSchedule = false),
        )
        // Subsequent screen-off before unlock must stay suppressed
        assertEquals(
            AodAction.NONE,
            sm.onScreenOff(isPlugged = true, mode = AodActivationMode.ALWAYS_WHEN_CHARGING, aodInForeground = false, inQuietSchedule = false),
        )
        // Once user unlocks, next lock re-enables AOD
        sm.onUserPresent()
        assertEquals(
            AodAction.LAUNCH,
            sm.onScreenOff(isPlugged = true, mode = AodActivationMode.ALWAYS_WHEN_CHARGING, aodInForeground = false, inQuietSchedule = false),
        )
    }

    @Test
    fun lockedOnlyModeWaitsForScreenOffWhenPluggedUnlocked() {
        val sm = AodStateMachine()
        assertEquals(
            AodAction.NONE,
            sm.onPowerConnected(AodActivationMode.LOCKED_AND_CHARGING, isLockedOrScreenOff = false, inQuietSchedule = false),
        )
        assertEquals(
            AodAction.LAUNCH,
            sm.onScreenOff(isPlugged = true, mode = AodActivationMode.LOCKED_AND_CHARGING, aodInForeground = false, inQuietSchedule = false),
        )
    }

    @Test
    fun autoHideStaysHiddenUntilUnlockOrReplug() {
        val sm = AodStateMachine()
        sm.onPowerConnected(AodActivationMode.ALWAYS_WHEN_CHARGING, false, false)
        sm.onAutoHidden()
        assertEquals(
            AodAction.NONE,
            sm.onScreenOff(isPlugged = true, mode = AodActivationMode.ALWAYS_WHEN_CHARGING, aodInForeground = false, inQuietSchedule = false),
        )
        assertEquals(
            AodAction.LAUNCH,
            sm.onPowerConnected(AodActivationMode.ALWAYS_WHEN_CHARGING, false, false),
        )
    }

    @Test
    fun scheduleDismissesLiveAodButNeverPreviewAndNeverWakesOnExit() {
        val sm = AodStateMachine()
        assertEquals(AodAction.DISMISS, sm.onScheduleTick(inQuietSchedule = true, aodInForeground = true, isPreview = false))
        assertEquals(AodAction.NONE, sm.onScheduleTick(inQuietSchedule = true, aodInForeground = true, isPreview = true))
        assertEquals(AodAction.NONE, sm.onScheduleTick(inQuietSchedule = false, aodInForeground = false, isPreview = false))
    }
}
