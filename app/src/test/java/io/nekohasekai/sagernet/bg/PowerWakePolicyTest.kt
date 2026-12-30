package io.nekohasekai.sagernet.bg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerWakePolicyTest {

    @Test
    fun deepDozePauseAndWakeHonorWakeResetPreference() {
        val policy = PowerWakePolicy()
        val pause = policy.onDeepIdleChanged(
            isDeviceIdle = true,
            boxCurrentlyPaused = false,
            wakeResetConnections = true,
            nowMs = 1_000L,
        )
        assertTrue(pause.pauseBox)
        assertFalse(pause.wakeBox)

        val wakeWithReset = policy.onDeepIdleChanged(
            isDeviceIdle = false,
            boxCurrentlyPaused = true,
            wakeResetConnections = true,
            nowMs = 10_000L,
        )
        assertTrue(wakeWithReset.wakeBox)
        assertTrue(wakeWithReset.resetNetwork)
        assertTrue(wakeWithReset.triggerHealthCheck)

        val wakeNoReset = policy.onDeepIdleChanged(
            isDeviceIdle = false,
            boxCurrentlyPaused = true,
            wakeResetConnections = false,
            nowMs = 50_000L,
        )
        assertTrue(wakeNoReset.wakeBox)
        assertFalse(wakeNoReset.resetNetwork)
        assertTrue(wakeNoReset.triggerHealthCheck)
    }

    @Test
    fun delayedDeepDozeExitIsRescuedByScreenInteractive() {
        val policy = PowerWakePolicy()
        val rescued = policy.onScreenInteractive(
            isDeviceIdle = false,
            isLightIdle = false,
            boxCurrentlyPaused = true,
            wakeResetConnections = true,
            nowMs = 20_000L,
        )
        assertTrue(rescued.wakeBox)
        assertTrue(rescued.resetNetwork)
        assertTrue(rescued.triggerHealthCheck)
    }

    @Test
    fun lightDozeDefersResetDuringMaintenanceWindowUntilUserWake() {
        val policy = PowerWakePolicy()
        val enter = policy.onLightIdleChanged(
            isLightIdle = true,
            isInteractive = false,
            wakeResetConnections = true,
            nowMs = 1_000L,
        )
        assertEquals(PowerWakePolicy.WakeActions(), enter)

        // Maintenance window while screen is still off must NOT reset early.
        val maint = policy.onLightIdleChanged(
            isLightIdle = false,
            isInteractive = false,
            wakeResetConnections = true,
            nowMs = 5_000L,
        )
        assertEquals(PowerWakePolicy.WakeActions(), maint)

        // Turning the screen back on executes the pending Light Doze reset + health check.
        val wake = policy.onScreenInteractive(
            isDeviceIdle = false,
            isLightIdle = false,
            boxCurrentlyPaused = false,
            wakeResetConnections = true,
            nowMs = 20_000L,
        )
        assertFalse(wake.wakeBox)
        assertTrue(wake.resetNetwork)
        assertTrue(wake.triggerHealthCheck)
    }

    @Test
    fun lightDozeExitWhileInteractiveResetsImmediately() {
        val policy = PowerWakePolicy()
        policy.onLightIdleChanged(isLightIdle = true, isInteractive = false, wakeResetConnections = true, nowMs = 1_000L)

        val exit = policy.onLightIdleChanged(
            isLightIdle = false,
            isInteractive = true,
            wakeResetConnections = true,
            nowMs = 6_000L,
        )
        assertFalse(exit.pauseBox)
        assertFalse(exit.wakeBox)
        assertTrue(exit.resetNetwork)
        assertTrue(exit.triggerHealthCheck)
    }

    @Test
    fun shortScreenOffDoesNotProbe() {
        val policy = PowerWakePolicy()
        policy.onScreenOff(nowMs = 1_000L)
        val wake = policy.onScreenInteractive(
            isDeviceIdle = false,
            isLightIdle = false,
            boxCurrentlyPaused = false,
            wakeResetConnections = true,
            nowMs = 10_000L,
        )
        assertEquals(PowerWakePolicy.WakeActions(), wake)
    }

    @Test
    fun longerScreenOffTriggersProbeWithoutBlindReset() {
        val policy = PowerWakePolicy()
        policy.onScreenOff(nowMs = 1_000L)
        val wake = policy.onScreenInteractive(
            isDeviceIdle = false,
            isLightIdle = false,
            boxCurrentlyPaused = false,
            wakeResetConnections = true,
            nowMs = 20_000L,
        )
        assertFalse(wake.wakeBox)
        assertFalse(wake.resetNetwork)
        assertTrue(wake.triggerHealthCheck)
    }

    @Test
    fun rapidScreenOnAndUserPresentCoalesceByCooldown() {
        val policy = PowerWakePolicy()
        policy.onScreenOff(nowMs = 1_000L)
        val first = policy.onScreenInteractive(
            isDeviceIdle = false,
            isLightIdle = false,
            boxCurrentlyPaused = false,
            wakeResetConnections = true,
            nowMs = 30_000L,
        )
        assertTrue(first.triggerHealthCheck)

        val second = policy.onScreenInteractive(
            isDeviceIdle = false,
            isLightIdle = false,
            boxCurrentlyPaused = false,
            wakeResetConnections = true,
            nowMs = 32_000L,
        )
        assertEquals(PowerWakePolicy.WakeActions(), second)
    }

    @Test
    fun screenInteractiveWhileStillInDeepIdleDoesNothing() {
        val policy = PowerWakePolicy()
        val wake = policy.onScreenInteractive(
            isDeviceIdle = true,
            isLightIdle = false,
            boxCurrentlyPaused = true,
            wakeResetConnections = true,
            nowMs = 10_000L,
        )
        assertEquals(PowerWakePolicy.WakeActions(), wake)
    }
}
