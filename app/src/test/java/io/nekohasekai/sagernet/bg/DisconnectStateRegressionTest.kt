package io.nekohasekai.sagernet.bg

import android.service.quicksettings.Tile
import io.nekohasekai.sagernet.appwidget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * Unit regression tests covering the disconnect-state & notification-race fixes:
 * - ServiceNotification.NotificationGate prevents late speed updates from re-posting after destroy().
 * - TileService.resolveTileDisplay renders active strictly when a live service is Connecting/Connected.
 * - Widgets.resolveState forces Stopped when DataStore.baseService is null.
 */
class DisconnectStateRegressionTest {

    @Test
    fun notificationGateSuppressesUpdatesAfterDestroy() {
        val gate = ServiceNotification.NotificationGate()
        val posted = AtomicInteger(0)
        val closed = AtomicInteger(0)

        assertTrue(gate.runIfOpen { posted.incrementAndGet() })
        assertEquals(1, posted.get())
        assertFalse(gate.closed)

        assertTrue(gate.closeOnce { closed.incrementAndGet() })
        assertTrue(gate.closed)
        assertEquals(1, closed.get())

        // Duplicate close is ignored
        assertFalse(gate.closeOnce { closed.incrementAndGet() })
        assertEquals(1, closed.get())

        // Late speed/notification updates must never run after close
        assertFalse(gate.runIfOpen { posted.incrementAndGet() })
        assertEquals(1, posted.get())
    }

    @Test
    fun tileDisplayOnlyActiveWhenServiceIsLiveAndRunning() {
        val connected = TileService.resolveTileDisplay(
            serviceState = BaseService.State.Connected,
            profileName = "Frankfurt",
            hasActiveService = true,
        )
        assertEquals(Tile.STATE_ACTIVE, connected.tileState)
        assertEquals("Frankfurt", connected.label)

        val connecting = TileService.resolveTileDisplay(
            serviceState = BaseService.State.Connecting,
            profileName = "Frankfurt",
            hasActiveService = true,
        )
        assertEquals(Tile.STATE_ACTIVE, connecting.tileState)
        assertNull(connecting.label)

        // Stale Connected state without an active service reference must render INACTIVE
        val stale = TileService.resolveTileDisplay(
            serviceState = BaseService.State.Connected,
            profileName = "Frankfurt",
            hasActiveService = false,
        )
        assertEquals(Tile.STATE_INACTIVE, stale.tileState)
        assertNull(stale.label)

        val stopped = TileService.resolveTileDisplay(
            serviceState = BaseService.State.Stopped,
            profileName = "Frankfurt",
            hasActiveService = true,
        )
        assertEquals(Tile.STATE_INACTIVE, stopped.tileState)
        assertNull(stopped.label)

        val stopping = TileService.resolveTileDisplay(
            serviceState = BaseService.State.Stopping,
            profileName = "Frankfurt",
            hasActiveService = true,
        )
        assertEquals(Tile.STATE_UNAVAILABLE, stopping.tileState)
        assertNull(stopping.label)

        val killSwitchHolding = TileService.resolveTileDisplay(
            serviceState = BaseService.State.Stopped,
            profileName = "Frankfurt",
            hasActiveService = true,
            killSwitchHolding = true,
        )
        assertEquals(Tile.STATE_UNAVAILABLE, killSwitchHolding.tileState)
        assertNull(killSwitchHolding.label)
    }

    @Test
    fun widgetResolveStateReturnsStoppedWithoutActiveService() {
        assertEquals(BaseService.State.Stopped, Widgets.resolveState(BaseService.State.Connected, false))
        assertEquals(BaseService.State.Stopped, Widgets.resolveState(BaseService.State.Connecting, false))
        assertEquals(BaseService.State.Stopped, Widgets.resolveState(BaseService.State.Idle, true))
        assertEquals(BaseService.State.Stopped, Widgets.resolveState(BaseService.State.Stopped, true))
        assertEquals(BaseService.State.Connected, Widgets.resolveState(BaseService.State.Connected, true))
        assertEquals(BaseService.State.Connecting, Widgets.resolveState(BaseService.State.Connecting, true))
        assertEquals(BaseService.State.Stopping, Widgets.resolveState(BaseService.State.Stopping, true))
    }

    @Test
    fun serviceNotificationDeclaresGateBeforeInit() {
        val file = listOf(
            java.io.File("src/main/java/io/nekohasekai/sagernet/bg/ServiceNotification.kt"),
            java.io.File("app/src/main/java/io/nekohasekai/sagernet/bg/ServiceNotification.kt"),
        ).firstOrNull { it.exists() } ?: error("ServiceNotification.kt not found")
        val source = file.readText()
        val gateIdx = source.indexOf("private val gate = NotificationGate()")
        val initIdx = source.indexOf("init {")
        assertTrue("Expected gate declaration before init block (gateIdx=$gateIdx, initIdx=$initIdx)", gateIdx in 0 until initIdx)
    }
}
