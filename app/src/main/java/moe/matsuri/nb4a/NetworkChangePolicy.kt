package moe.matsuri.nb4a

internal object NetworkChangePolicy {
    data class Snapshot(
        val interfaceName: String,
        val interfaceIndex: Int,
        val networkHandle: Long,
        val isExpensive: Boolean,
        val dnsServers: List<String>,
        val addresses: Set<String>,
    )

    data class ResetKey(
        val networkHandle: Long,
        val interfaceName: String,
        val addresses: Set<String>,
    )

    data class Evaluation(
        val shouldNotifyCore: Boolean,
        val shouldResetConnections: Boolean,
        val resetKey: ResetKey?,
    )

    class InterfaceTracker {
        private var reported = false
        private var last: Snapshot? = null

        /** Preserves [reported]: the first network returning after a loss is a switch too. */
        fun clear() {
            last = null
        }

        fun evaluate(next: Snapshot): Evaluation {
            val prev = last
            val sameInterface = prev != null &&
                prev.interfaceName == next.interfaceName &&
                prev.interfaceIndex == next.interfaceIndex &&
                prev.networkHandle == next.networkHandle

            if (sameInterface &&
                prev.isExpensive == next.isExpensive &&
                prev.dnsServers == next.dnsServers &&
                prev.addresses == next.addresses
            ) {
                return Evaluation(shouldNotifyCore = false, shouldResetConnections = false, resetKey = null)
            }

            // Existing sockets die when a previously bound local IP disappears/replaces (DHCP, CGNAT,
            // subnet roam) or when an addressless interface first acquires an IP. Simply adding a new
            // IPv6 privacy address alongside existing addresses must NOT kill active sockets.
            val addressesInvalidated = prev != null && (
                (prev.addresses - next.addresses).isNotEmpty() ||
                    (prev.addresses.isEmpty() && next.addresses.isNotEmpty())
                )
            val shouldReset = reported && (!sameInterface || addressesInvalidated)
            reported = true
            last = next
            return Evaluation(
                shouldNotifyCore = true,
                shouldResetConnections = shouldReset,
                resetKey = if (shouldReset) ResetKey(next.networkHandle, next.interfaceName, next.addresses) else null,
            )
        }
    }

    class ResetDeduplicator {
        private var lastResetKey: ResetKey? = null

        @Synchronized
        fun onNetworkLost() {
            lastResetKey = null
        }

        @Synchronized
        fun shouldApplyReset(key: ResetKey): Boolean {
            if (lastResetKey == key) return false
            lastResetKey = key
            return true
        }
    }
}
