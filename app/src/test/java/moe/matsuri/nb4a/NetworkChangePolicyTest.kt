package moe.matsuri.nb4a

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkChangePolicyTest {

    private fun snap(
        iface: String = "wlan0",
        index: Int = 10,
        handle: Long = 100L,
        expensive: Boolean = false,
        dns: List<String> = listOf("8.8.8.8"),
        addrs: Set<String> = setOf("192.168.1.50/24"),
    ) = NetworkChangePolicy.Snapshot(
        interfaceName = iface,
        interfaceIndex = index,
        networkHandle = handle,
        isExpensive = expensive,
        dnsServers = dns,
        addresses = addrs,
    )

    @Test
    fun initialReportNotifiesCoreWithoutReset() {
        val tracker = NetworkChangePolicy.InterfaceTracker()
        val eval = tracker.evaluate(snap())
        assertTrue(eval.shouldNotifyCore)
        assertFalse(eval.shouldResetConnections)
        assertNull(eval.resetKey)
    }

    @Test
    fun interfaceSwitchResetsConnections() {
        val tracker = NetworkChangePolicy.InterfaceTracker()
        tracker.evaluate(snap(iface = "wlan0", index = 10, handle = 100L))

        val eval = tracker.evaluate(snap(iface = "rmnet_data0", index = 21, handle = 200L, expensive = true, addrs = setOf("10.10.0.5/32")))
        assertTrue(eval.shouldNotifyCore)
        assertTrue(eval.shouldResetConnections)
        assertNotNull(eval.resetKey)
        assertEquals(200L, eval.resetKey?.networkHandle)
    }

    @Test
    fun capabilityStormWithIdenticalSnapshotIsSkipped() {
        val tracker = NetworkChangePolicy.InterfaceTracker()
        val s = snap()
        tracker.evaluate(s)

        val eval = tracker.evaluate(s)
        assertFalse(eval.shouldNotifyCore)
        assertFalse(eval.shouldResetConnections)
        assertNull(eval.resetKey)
    }

    @Test
    fun meteringAndDnsOnlyChangesNotifyWithoutReset() {
        val tracker = NetworkChangePolicy.InterfaceTracker()
        tracker.evaluate(snap(expensive = false, dns = listOf("1.1.1.1")))

        val eval = tracker.evaluate(snap(expensive = true, dns = listOf("8.8.8.8", "8.8.4.4")))
        assertTrue(eval.shouldNotifyCore)
        assertFalse(eval.shouldResetConnections)
        assertNull(eval.resetKey)
    }

    @Test
    fun dhcpOrCgnatIpReplacementOnSameInterfaceResetsConnections() {
        val tracker = NetworkChangePolicy.InterfaceTracker()
        tracker.evaluate(snap(addrs = setOf("10.20.0.2/24")))

        val eval = tracker.evaluate(snap(addrs = setOf("10.20.0.99/24")))
        assertTrue(eval.shouldNotifyCore)
        assertTrue(eval.shouldResetConnections)
        assertEquals(setOf("10.20.0.99/24"), eval.resetKey?.addresses)
    }

    @Test
    fun addresslessInterfaceAcquiringFirstIpResetsConnections() {
        val tracker = NetworkChangePolicy.InterfaceTracker()
        tracker.evaluate(snap(addrs = emptySet()))

        val eval = tracker.evaluate(snap(addrs = setOf("192.168.1.50/24")))
        assertTrue(eval.shouldNotifyCore)
        assertTrue(eval.shouldResetConnections)
    }

    @Test
    fun addingIpv6PrivacyAddressAlongsideExistingDoesNotResetConnections() {
        val tracker = NetworkChangePolicy.InterfaceTracker()
        tracker.evaluate(snap(addrs = setOf("192.168.1.50/24")))

        val eval = tracker.evaluate(snap(addrs = setOf("192.168.1.50/24", "2001:db8::1234/64")))
        assertTrue(eval.shouldNotifyCore)
        assertFalse(eval.shouldResetConnections)
        assertNull(eval.resetKey)
    }

    @Test
    fun networkLossAndRegainWithSameHandleAndIpResetsConnections() {
        val tracker = NetworkChangePolicy.InterfaceTracker()
        val dedup = NetworkChangePolicy.ResetDeduplicator()
        val first = snap()
        tracker.evaluate(first)
        // Simulate a prior switch reset on the same key before loss.
        val switchSnap = snap(iface = "rmnet_data0", index = 22, handle = 200L, addrs = setOf("10.0.0.5/32"))
        val switchEval = tracker.evaluate(switchSnap)
        assertTrue(switchEval.shouldResetConnections)
        assertTrue(dedup.shouldApplyReset(switchEval.resetKey!!))

        // Loss clears last snapshot and reset dedup key while preserving reported = true.
        tracker.clear()
        dedup.onNetworkLost()

        val regained = tracker.evaluate(switchSnap)
        assertTrue(regained.shouldNotifyCore)
        assertTrue(regained.shouldResetConnections)
        assertTrue(dedup.shouldApplyReset(regained.resetKey!!))
    }

    @Test
    fun resetDeduplicatorSuppressesDuplicateResetsAcrossListeners() {
        val dedup = NetworkChangePolicy.ResetDeduplicator()
        val key = NetworkChangePolicy.ResetKey(100L, "wlan0", setOf("192.168.1.50/24"))
        assertTrue(dedup.shouldApplyReset(key))
        assertFalse(dedup.shouldApplyReset(key))
        assertTrue(dedup.shouldApplyReset(key.copy(addresses = setOf("192.168.1.51/24"))))
    }
}
