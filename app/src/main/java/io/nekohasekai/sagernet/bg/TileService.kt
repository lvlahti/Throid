package io.nekohasekai.sagernet.bg

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import androidx.annotation.RequiresApi
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.aidl.ISagerNetService
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.ui.VpnRequestActivity
import android.net.VpnService as BaseVpnService
import android.service.quicksettings.TileService as BaseTileService

@RequiresApi(24)
class TileService : BaseTileService(), SagerConnection.Callback {
    companion object {
        internal data class TileDisplay(val tileState: Int, val label: String?)

        internal fun resolveTileDisplay(
            serviceState: BaseService.State,
            profileName: String?,
            hasActiveService: Boolean,
            killSwitchHolding: Boolean = false,
        ): TileDisplay {
            if (!hasActiveService) {
                return TileDisplay(Tile.STATE_INACTIVE, null)
            }
            if (killSwitchHolding && serviceState == BaseService.State.Stopped) {
                return TileDisplay(Tile.STATE_UNAVAILABLE, null)
            }
            return when (serviceState) {
                BaseService.State.Idle, BaseService.State.Stopped -> TileDisplay(Tile.STATE_INACTIVE, null)
                BaseService.State.Connecting -> TileDisplay(Tile.STATE_ACTIVE, null)
                BaseService.State.Connected -> TileDisplay(Tile.STATE_ACTIVE, profileName)
                BaseService.State.Stopping -> TileDisplay(Tile.STATE_UNAVAILABLE, null)
            }
        }

        fun requestSync(context: Context) {
            if (Build.VERSION.SDK_INT >= 24) {
                runCatching {
                    BaseTileService.requestListeningState(
                        context.applicationContext,
                        ComponentName(context.applicationContext, TileService::class.java),
                    )
                }
            }
        }
    }

    private val tileIcon by lazy { Icon.createWithResource(this, R.drawable.ic_renown_tile) }
    private var tapPending = false

    private val connection = SagerConnection(SagerConnection.CONNECTION_ID_TILE)
    override fun stateChanged(state: BaseService.State, profileName: String?, msg: String?) =
        updateTile(state, profileName)

    override fun onServiceConnected(service: ISagerNetService) {
        updateTile(
            BaseService.State.values().getOrNull(service.state) ?: BaseService.State.Stopped,
            service.profileName,
        )
        if (tapPending) {
            tapPending = false
            onClick()
        }
    }

    override fun onServiceDisconnected() = updateTile(BaseService.State.Stopped, null)

    override fun onBinderDied() = updateTile(BaseService.State.Stopped, null)

    override fun cbSelectorUpdate(id: Long) {
        // Also sent while stopped, where the tile names no profile.
        if (DataStore.baseService == null || !DataStore.serviceState.connected) return
        val profile = SagerDatabase.proxyDao.getById(id) ?: return
        updateTile(BaseService.State.Connected, profile.displayName())
    }

    override fun onStartListening() {
        super.onStartListening()
        // Sync immediately from in-process :bg state so the tile never lingers active after disconnect.
        val activeSvc = DataStore.baseService
        val immediateState = if (activeSvc == null) BaseService.State.Stopped else DataStore.serviceState
        val immediateProfile = activeSvc?.data?.proxy?.displayProfileName
        updateTile(
            immediateState,
            immediateProfile,
            hasActiveService = activeSvc != null,
            killSwitchHolding = activeSvc?.trafficBlocked == true,
        )
        if (connection.outdated) {
            connection.disconnect(this)
        }
        connection.connect(this, this)
    }

    override fun onStopListening() {
        connection.disconnect(this)
        super.onStopListening()
    }

    override fun onClick() {
        if (isLocked) unlockAndRun(this::toggle) else toggle()
    }

    private fun updateTile(
        serviceState: BaseService.State,
        profileName: String?,
        hasActiveService: Boolean = serviceState != BaseService.State.Idle,
        killSwitchHolding: Boolean = DataStore.baseService?.trafficBlocked == true,
    ) {
        qsTile?.apply {
            val display = resolveTileDisplay(serviceState, profileName, hasActiveService, killSwitchHolding)
            icon = tileIcon
            state = display.tileState
            label = when {
                killSwitchHolding && serviceState == BaseService.State.Stopped -> getString(R.string.kill_switch)
                else -> display.label ?: getString(R.string.app_name)
            }
            updateTile()
        }
    }

    private fun toggle() {
        val service = connection.service
        if (service == null) tapPending =
            true else BaseService.State.values().getOrElse(service.state) { BaseService.State.Stopped }.let { state ->
            when {
                state.canStop -> SagerNet.stopService()
                state == BaseService.State.Stopped -> start()
            }
        }
    }

    /** Without VPN consent the service could only stop again: the consent screen opens from the tile instead. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun start() {
        if (DataStore.serviceMode != Key.MODE_VPN || BaseVpnService.prepare(this) == null) {
            SagerNet.startService()
            return
        }
        val intent = Intent(this, VpnRequestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
