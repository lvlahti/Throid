package io.nekohasekai.sagernet.bg

import android.app.Service
import android.content.Intent
import io.nekohasekai.sagernet.database.DataStore

class ProxyService : Service(), BaseService.Interface {
    override val data = BaseService.Data(this)
    override fun createNotification(profileName: String): ServiceNotification =
        ServiceNotification(this, profileName, "service-proxy", true)

    // Apps that use the proxy would be left without a connection.
    override val canPause: Boolean get() = false

    override fun onBind(intent: Intent) = super.onBind(intent)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        super<BaseService.Interface>.onStartCommand(intent, flags, startId)

    override fun onDestroy() {
        val isCurrent = DataStore.baseService === this
        if (isCurrent) DataStore.baseService = null
        if (!data.superseded) {
            runCatching { data.notification?.destroy() }
            data.notification = null
            runCatching {
                androidx.core.app.NotificationManagerCompat.from(this).cancel(ServiceNotification.notificationId)
            }
            if (isCurrent && DataStore.serviceState.canStop) {
                DataStore.serviceState = BaseService.State.Stopped
            }
            io.nekohasekai.sagernet.appwidget.Widgets.push(this)
            TileService.requestSync(this)
        }
        super.onDestroy()
        data.binder.close()
    }
}
