package io.nekohasekai.sagernet

import io.nekohasekai.sagernet.database.SettingsRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAuditRegressionTest {

    @Test
    fun tunnelHealthAndBypassIranAppsAreRegisteredWithValidContracts() {
        assertSame(SettingsRegistry.TUNNEL_HEALTH_MONITOR, SettingsRegistry.find("renown_tunnel_health_monitor"))
        assertSame(SettingsRegistry.TUNNEL_HEALTH_INTERVAL, SettingsRegistry.find("renown_tunnel_health_interval"))
        assertSame(SettingsRegistry.BYPASS_IRAN_APPS, SettingsRegistry.find("bypass_iran_apps"))

        assertEquals(true, SettingsRegistry.TUNNEL_HEALTH_MONITOR.default)
        assertEquals(SettingsRegistry.Scope.Phone, SettingsRegistry.TUNNEL_HEALTH_MONITOR.scope)
        assertTrue(SettingsRegistry.TUNNEL_HEALTH_MONITOR.reload)

        assertEquals(60, SettingsRegistry.TUNNEL_HEALTH_INTERVAL.default)
        assertEquals(SettingsRegistry.Scope.Phone, SettingsRegistry.TUNNEL_HEALTH_INTERVAL.scope)
        assertTrue(SettingsRegistry.TUNNEL_HEALTH_INTERVAL.reload)
        assertEquals(30, SettingsRegistry.TUNNEL_HEALTH_INTERVAL.decode("30"))
        assertEquals(600, SettingsRegistry.TUNNEL_HEALTH_INTERVAL.decode("600"))
        assertNull(SettingsRegistry.TUNNEL_HEALTH_INTERVAL.decode("0"))
        assertNull(SettingsRegistry.TUNNEL_HEALTH_INTERVAL.decode("29"))
        assertNull(SettingsRegistry.TUNNEL_HEALTH_INTERVAL.decode("601"))
        assertNull(SettingsRegistry.TUNNEL_HEALTH_INTERVAL.decode("abc"))

        assertEquals(true, SettingsRegistry.BYPASS_IRAN_APPS.default)
        assertEquals(SettingsRegistry.Scope.Phone, SettingsRegistry.BYPASS_IRAN_APPS.scope)
        assertTrue(SettingsRegistry.BYPASS_IRAN_APPS.reload)
    }

    @Test
    fun lanAndLoopbackAddressesMatchDualStackContract() {
        assertEquals("::", SettingsRegistry.LAN_ADDRESS)
        assertEquals("127.0.0.1", SettingsRegistry.LOOPBACK_ADDRESS)
        assertNotNull(SettingsRegistry.find("inbound_address"))
    }

    @Test
    fun updateAutoCheckAndSkipSettingsAreRegistered() {
        assertSame(SettingsRegistry.UPDATE_CHECK_AUTO, SettingsRegistry.find("updateCheckAuto"))
        assertEquals(true, SettingsRegistry.UPDATE_CHECK_AUTO.default)
        assertSame(SettingsRegistry.UPDATE_SKIPPED_TAG, SettingsRegistry.find("updateSkippedTag"))
        assertSame(SettingsRegistry.UPDATE_LAST_CHECK_AT, SettingsRegistry.find("updateLastCheckAt"))
    }
}
