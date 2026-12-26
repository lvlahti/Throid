package io.nekohasekai.sagernet.ui

import com.google.android.material.snackbar.Snackbar
import io.nekohasekai.sagernet.ktx.Logs
import java.lang.ref.WeakReference

object MessageStore {
    private var currentActivity: WeakReference<MainActivity>? = null
    private var snackbar: WeakReference<Snackbar>? = null

    fun setCurrentActivity(activity: MainActivity) {
        currentActivity = WeakReference(activity)
    }

    /** The recorded main window (it may be destroyed already; callers check). */
    fun getCurrentActivity(): MainActivity? = currentActivity?.get()

    fun showMessage(message: String) {
        val activity = currentActivity?.get()?.takeIf { !it.isFinishing && !it.isDestroyed } ?: return
        try {
            snackbar?.get()?.dismiss()
            val bar = activity.snackbar(message)
            bar.addCallback(object : Snackbar.Callback() {
                override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                    if (snackbar?.get() === transientBottomBar) snackbar = null
                }
            })
            snackbar = WeakReference(bar)
            bar.show()
        } catch (e: Exception) {
            Logs.w("Failed to show snackbar", e)
        }
    }
}
