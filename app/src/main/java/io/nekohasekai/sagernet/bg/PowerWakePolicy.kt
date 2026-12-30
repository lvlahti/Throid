package io.nekohasekai.sagernet.bg

internal class PowerWakePolicy(
    private val screenOffProbeMinMs: Long = SCREEN_OFF_PROBE_MIN_MS,
    private val wakeProbeCooldownMs: Long = WAKE_PROBE_COOLDOWN_MS,
) {
    companion object {
        const val SCREEN_OFF_PROBE_MIN_MS = 15_000L
        const val WAKE_PROBE_COOLDOWN_MS = 15_000L
    }

    data class WakeActions(
        val pauseBox: Boolean = false,
        val wakeBox: Boolean = false,
        val resetNetwork: Boolean = false,
        val triggerHealthCheck: Boolean = false,
    )

    private var inLightIdle = false
    private var lightIdleResetPending = false
    private var screenOffAtMs = 0L
    private var lastWakeProbeAtMs = 0L

    fun reset() {
        inLightIdle = false
        lightIdleResetPending = false
        screenOffAtMs = 0L
        lastWakeProbeAtMs = 0L
    }

    fun onDeepIdleChanged(
        isDeviceIdle: Boolean,
        boxCurrentlyPaused: Boolean,
        wakeResetConnections: Boolean,
        nowMs: Long,
    ): WakeActions {
        if (isDeviceIdle) {
            return WakeActions(pauseBox = !boxCurrentlyPaused)
        }
        if (!boxCurrentlyPaused) return WakeActions()
        lightIdleResetPending = false
        screenOffAtMs = 0L
        lastWakeProbeAtMs = nowMs
        return WakeActions(
            wakeBox = true,
            resetNetwork = wakeResetConnections,
            triggerHealthCheck = true,
        )
    }

    fun onLightIdleChanged(
        isLightIdle: Boolean,
        isInteractive: Boolean,
        wakeResetConnections: Boolean,
        nowMs: Long,
    ): WakeActions {
        if (isLightIdle) {
            inLightIdle = true
            lightIdleResetPending = true
            return WakeActions()
        }
        val wasInLight = inLightIdle
        inLightIdle = false
        if ((wasInLight || lightIdleResetPending) && isInteractive) {
            lightIdleResetPending = false
            screenOffAtMs = 0L
            lastWakeProbeAtMs = nowMs
            return WakeActions(
                resetNetwork = wakeResetConnections,
                triggerHealthCheck = true,
            )
        }
        // Maintenance window while screen is still off: keep lightIdleResetPending=true for user wake.
        return WakeActions()
    }

    fun onScreenOff(nowMs: Long) {
        if (screenOffAtMs == 0L) screenOffAtMs = nowMs
    }

    fun onScreenInteractive(
        isDeviceIdle: Boolean,
        isLightIdle: Boolean,
        boxCurrentlyPaused: Boolean,
        wakeResetConnections: Boolean,
        nowMs: Long,
    ): WakeActions {
        if (isDeviceIdle) return WakeActions()
        if (boxCurrentlyPaused) {
            // Delayed ACTION_DEVICE_IDLE_MODE_CHANGED exit on OEM ROMs: wake immediately.
            lightIdleResetPending = false
            screenOffAtMs = 0L
            lastWakeProbeAtMs = nowMs
            return WakeActions(
                wakeBox = true,
                resetNetwork = wakeResetConnections,
                triggerHealthCheck = true,
            )
        }
        if (lightIdleResetPending && !isLightIdle) {
            lightIdleResetPending = false
            screenOffAtMs = 0L
            lastWakeProbeAtMs = nowMs
            return WakeActions(
                resetNetwork = wakeResetConnections,
                triggerHealthCheck = true,
            )
        }
        val sleptMs = if (screenOffAtMs > 0L) (nowMs - screenOffAtMs).coerceAtLeast(0L) else 0L
        screenOffAtMs = 0L
        val cooldownElapsed = lastWakeProbeAtMs == 0L || (nowMs - lastWakeProbeAtMs) >= wakeProbeCooldownMs
        if (sleptMs >= screenOffProbeMinMs && cooldownElapsed) {
            lastWakeProbeAtMs = nowMs
            // Probe without blind resetNetwork() so active background audio/calls aren't disrupted
            // when the tunnel is healthy; if OEM sleep killed the tunnel, TunnelHealthMonitor heals it.
            return WakeActions(triggerHealthCheck = true)
        }
        return WakeActions()
    }
}
