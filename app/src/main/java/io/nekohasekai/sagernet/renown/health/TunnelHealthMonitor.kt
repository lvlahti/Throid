package io.nekohasekai.sagernet.renown.health

import android.net.NetworkCapabilities
import android.os.SystemClock
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.bg.proto.ProxyInstance
import io.nekohasekai.sagernet.bg.proto.urlTestCurrent
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.StoredProfiles
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.outbound.config.exitsThroughVpn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Automatic VPN Tunnel Health Monitoring and Recovery (upstream ThroneForAndroid #184).
 *
 * v1.1 improvements:
 * - Continues monitoring when the display is off using a power-aware relaxed background cadence
 *   (3x base interval, clamped 180s–300s) instead of blindly skipping all screen-off checks.
 * - Escalating recovery: soft `resetNetwork()` first; if soft reset fails to restore connectivity,
 *   escalates to a full tunnel reconnect protected by a sliding-window circuit breaker so offline
 *   networks never trigger uncontrolled reconnection loops or drain battery.
 * - Owns and cleanly cancels its CoroutineScope on `stop()`.
 *
 * v1.2.4 improvements:
 * - Offline-aware: skips probes and clears partial failures without burning [ReconnectBudget]
 *   whenever no underlying internet network is available.
 * - Pause-aware: skips probing while the box is paused for Deep Doze.
 * - Fast post-reset verification probe when interactive so a truly dead tunnel escalates promptly
 *   to a bounded full reconnect instead of hanging for another full interval.
 */
class TunnelHealthMonitor(
    private val data: BaseService.Data,
    private val onFullReconnect: () -> Unit = { SagerNet.reloadService() },
    externalScope: CoroutineScope? = null,
    private val hasUnderlyingNetwork: () -> Boolean = ::defaultHasUnderlyingNetwork,
    private val isScreenInteractive: () -> Boolean = ::defaultIsScreenInteractive,
    private val probeTunnel: suspend (ProxyInstance) -> Boolean = ::defaultProbeTunnel,
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val wakeSettleMs: Long = WAKE_SETTLE_MS,
    private val postResetVerifyMs: Long = POST_RESET_VERIFY_MS,
) {

    enum class RecoveryAction {
        NONE,
        RESET_NETWORK,
        FULL_RECONNECT,
    }

    data class RecoveryDecision(
        val action: RecoveryAction,
        val nextDelayMs: Long,
    )

    /**
     * Pure deterministic state machine for adaptive cadence, escalating recovery,
     * and circuit-breaker backoff. Fully testable on JVM without Android framework mocks.
     */
    class ReconnectBudget {
        private val timestamps = ArrayDeque<Long>()

        @Synchronized
        fun tryAcquire(nowMs: Long, limit: Int, windowMs: Long): Boolean {
            while (timestamps.isNotEmpty() && nowMs - timestamps.first() >= windowMs) {
                timestamps.removeFirst()
            }
            if (timestamps.size >= limit) return false
            timestamps.addLast(nowMs)
            return true
        }
    }

    class BackoffPolicy(
        private val baseIntervalMs: Long = DEFAULT_INTERVAL_MS,
        private val maxIntervalMs: Long = MAX_INTERVAL_MS,
        private val failureThreshold: Int = FAILURE_THRESHOLD,
        private val maxFullReconnectsPerWindow: Int = MAX_FULL_RECONNECTS_PER_WINDOW,
        private val circuitWindowMs: Long = CIRCUIT_WINDOW_MS,
        private val reconnectBudget: ReconnectBudget = ReconnectBudget(),
    ) {
        var consecutiveFailures: Int = 0
            private set
        var recoveryCount: Int = 0
            private set
        private var softResetAttemptedSinceLastSuccess: Boolean = false

        /** Interval to wait before the next healthy probe, adapting to screen interactive state. */
        fun healthyIntervalMs(screenInteractive: Boolean): Long {
            if (screenInteractive) return baseIntervalMs
            return (baseIntervalMs * BACKGROUND_INTERVAL_MULTIPLIER)
                .coerceIn(MIN_BACKGROUND_INTERVAL_MS, MAX_BACKGROUND_INTERVAL_MS)
        }

        fun onProbeSuccess(screenInteractive: Boolean = true): Long {
            consecutiveFailures = 0
            recoveryCount = 0
            softResetAttemptedSinceLastSuccess = false
            return healthyIntervalMs(screenInteractive)
        }

        /** Offline guard: clears transient failures without burning [reconnectBudget]. */
        fun onNetworkUnavailable(screenInteractive: Boolean = true): Long {
            consecutiveFailures = 0
            softResetAttemptedSinceLastSuccess = false
            return healthyIntervalMs(screenInteractive)
        }

        /** Called when a quick verification probe after [RecoveryAction.RESET_NETWORK] still fails. */
        fun onPostResetVerifyFailed(nowMs: Long, screenInteractive: Boolean = true): RecoveryDecision {
            return if (reconnectBudget.tryAcquire(nowMs, maxFullReconnectsPerWindow, circuitWindowMs)) {
                softResetAttemptedSinceLastSuccess = false
                RecoveryDecision(RecoveryAction.FULL_RECONNECT, healthyIntervalMs(screenInteractive))
            } else {
                recoveryCount++
                val shift = (recoveryCount - 1).coerceAtMost(4)
                val nextDelay = (healthyIntervalMs(screenInteractive) shl shift).coerceAtMost(maxIntervalMs)
                RecoveryDecision(RecoveryAction.NONE, nextDelay)
            }
        }

        /** Backwards-compatible helper preserved for existing tests. */
        fun onProbeFailure(): Pair<Boolean, Long> {
            val d = onProbeFailureDecision(nowMs = System.currentTimeMillis(), screenInteractive = true)
            return (d.action != RecoveryAction.NONE) to d.nextDelayMs
        }

        fun onProbeFailureDecision(
            nowMs: Long,
            screenInteractive: Boolean = true,
        ): RecoveryDecision {
            consecutiveFailures++
            if (consecutiveFailures < failureThreshold) {
                return RecoveryDecision(RecoveryAction.NONE, CONFIRM_RETRY_MS)
            }

            consecutiveFailures = 0
            recoveryCount++
            val shift = (recoveryCount - 1).coerceAtMost(4)
            val baseForMode = healthyIntervalMs(screenInteractive)
            val nextDelay = (baseForMode shl shift).coerceAtMost(maxIntervalMs)

            val action = if (!softResetAttemptedSinceLastSuccess) {
                softResetAttemptedSinceLastSuccess = true
                RecoveryAction.RESET_NETWORK
            } else if (reconnectBudget.tryAcquire(nowMs, maxFullReconnectsPerWindow, circuitWindowMs)) {
                // Reset soft-reset flag so next cycle tries soft reset again before another full reconnect.
                softResetAttemptedSinceLastSuccess = false
                RecoveryAction.FULL_RECONNECT
            } else {
                // Circuit breaker tripped: fall back to low-cost resetNetwork with capped backoff.
                RecoveryAction.RESET_NETWORK
            }

            return RecoveryDecision(action, nextDelay)
        }
    }

    companion object {
        const val KEY_ENABLED = "renown_tunnel_health_monitor"
        const val KEY_INTERVAL_SEC = "renown_tunnel_health_interval"
        const val DEFAULT_INTERVAL_SEC = 60
        const val MIN_INTERVAL_SEC = 30
        const val DEFAULT_INTERVAL_MS = DEFAULT_INTERVAL_SEC * 1000L
        const val BACKGROUND_INTERVAL_MULTIPLIER = 3L
        const val MIN_BACKGROUND_INTERVAL_MS = 180_000L
        const val MAX_BACKGROUND_INTERVAL_MS = 300_000L
        const val MAX_INTERVAL_MS = 15 * 60 * 1000L
        const val CONFIRM_RETRY_MS = 4_000L
        const val WAKE_SETTLE_MS = 1_500L
        const val POST_RESET_VERIFY_MS = 4_000L
        const val PROBE_TIMEOUT_CAP_MS = 6_000
        const val FAILURE_THRESHOLD = 2
        const val MAX_FULL_RECONNECTS_PER_WINDOW = 3
        const val CIRCUIT_WINDOW_MS = 15 * 60 * 1000L

        // ProxyInstance is recreated by each reconnect, but this budget survives in the service process.
        private val processReconnectBudget = ReconnectBudget()

        fun isEnabled(): Boolean = DataStore.tunnelHealthMonitor

        fun intervalSeconds(): Int = DataStore.tunnelHealthInterval.coerceIn(MIN_INTERVAL_SEC, 600)

        private fun defaultHasUnderlyingNetwork(): Boolean {
            val net = SagerNet.underlyingNetwork ?: return false
            return try {
                val caps = SagerNet.connectivity.getNetworkCapabilities(net) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } catch (_: SecurityException) {
                true
            } catch (_: Throwable) {
                false
            }
        }

        private fun defaultIsScreenInteractive(): Boolean =
            runCatching { SagerNet.power.isInteractive }.getOrDefault(true)

        private suspend fun defaultProbeTunnel(proxy: ProxyInstance): Boolean = runCatching {
            val latency = urlTestCurrent(
                proxy.box,
                proxy.core,
                DataStore.testUrl,
                DataStore.urlTestTimeoutMs.coerceAtMost(PROBE_TIMEOUT_CAP_MS),
                StoredProfiles().exitsThroughVpn(proxy.profile.id),
                DataStore.urlTestCheckStall,
            )
            latency > 0
        }.getOrDefault(false)
    }

    private val ownsScope = externalScope == null
    private val scope: CoroutineScope = externalScope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)
    private var job: Job? = null

    /** Request an immediate probe (e.g. after Doze exit or Wi-Fi <-> Mobile transition). */
    fun triggerImmediateCheck() {
        wakeSignal.trySend(Unit)
    }

    fun start() {
        job?.cancel()
        if (!isEnabled()) return
        val baseMs = intervalSeconds() * 1000L
        val policy = BackoffPolicy(baseIntervalMs = baseMs, reconnectBudget = processReconnectBudget)
        job = scope.launch {
            var nextDelay = baseMs
            while (isActive) {
                val wokenBySignal = withTimeoutOrNull(nextDelay) {
                    wakeSignal.receive()
                } != null
                if (wokenBySignal && wakeSettleMs > 0L) {
                    delay(wakeSettleMs)
                    while (wakeSignal.tryReceive().isSuccess) {
                        // Drain extra coalesced wake signals fired during settle window.
                    }
                }
                if (!isActive || !isEnabled()) break
                if (data.state != BaseService.State.Connected) {
                    nextDelay = baseMs
                    continue
                }
                val interactive = isScreenInteractive()
                if (!hasUnderlyingNetwork()) {
                    nextDelay = policy.onNetworkUnavailable(screenInteractive = interactive)
                    continue
                }
                val proxy = data.proxy ?: continue
                if (!proxy.isInitialized()) continue
                val box = proxy.boxOrNull ?: continue
                if (data.idlePaused(box)) {
                    nextDelay = policy.healthyIntervalMs(screenInteractive = false)
                    continue
                }

                val ok = probeTunnel(proxy)

                // A stopped or replaced instance must never request recovery for its successor.
                if (!isActive || data.proxy !== proxy || data.state != BaseService.State.Connected) break
                if (ok) {
                    nextDelay = policy.onProbeSuccess(screenInteractive = interactive)
                } else if (!hasUnderlyingNetwork()) {
                    nextDelay = policy.onNetworkUnavailable(screenInteractive = interactive)
                } else {
                    val decision = policy.onProbeFailureDecision(
                        nowMs = elapsedRealtimeMs(),
                        screenInteractive = interactive,
                    )
                    nextDelay = decision.nextDelayMs
                    when (decision.action) {
                        RecoveryAction.NONE -> Unit
                        RecoveryAction.RESET_NETWORK -> {
                            Logs.w("TunnelHealthMonitor: consecutive probes failed (interactive=$interactive); resetting upstream connections")
                            runCatching { proxy.boxOrNull?.resetNetwork() }
                                .onFailure { Logs.w("TunnelHealthMonitor resetNetwork failed", it) }
                            if (interactive && postResetVerifyMs >= 0L) {
                                if (postResetVerifyMs > 0L) delay(postResetVerifyMs)
                                if (!isActive || data.proxy !== proxy || data.state != BaseService.State.Connected) break
                                if (data.idlePaused(box)) {
                                    nextDelay = policy.healthyIntervalMs(screenInteractive = false)
                                    continue
                                }
                                if (!hasUnderlyingNetwork()) {
                                    nextDelay = policy.onNetworkUnavailable(screenInteractive = isScreenInteractive())
                                    continue
                                }
                                val recovered = probeTunnel(proxy)
                                if (!isActive || data.proxy !== proxy || data.state != BaseService.State.Connected) break
                                val currentInteractive = isScreenInteractive()
                                if (recovered) {
                                    Logs.i("TunnelHealthMonitor: soft reset restored tunnel")
                                    nextDelay = policy.onProbeSuccess(screenInteractive = currentInteractive)
                                } else if (!hasUnderlyingNetwork()) {
                                    nextDelay = policy.onNetworkUnavailable(screenInteractive = currentInteractive)
                                } else {
                                    val postDecision = policy.onPostResetVerifyFailed(
                                        nowMs = elapsedRealtimeMs(),
                                        screenInteractive = currentInteractive,
                                    )
                                    nextDelay = postDecision.nextDelayMs
                                    if (postDecision.action == RecoveryAction.FULL_RECONNECT) {
                                        Logs.w("TunnelHealthMonitor: soft reset did not restore tunnel; requesting bounded full reconnect")
                                        runCatching { onFullReconnect() }
                                            .onFailure { Logs.w("TunnelHealthMonitor full reconnect failed", it) }
                                        break
                                    }
                                }
                            }
                        }
                        RecoveryAction.FULL_RECONNECT -> {
                            Logs.w("TunnelHealthMonitor: soft reset did not restore tunnel; requesting bounded full reconnect")
                            runCatching { onFullReconnect() }
                                .onFailure { Logs.w("TunnelHealthMonitor full reconnect failed", it) }
                            break
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        if (ownsScope) {
            scope.cancel()
        }
    }
}
