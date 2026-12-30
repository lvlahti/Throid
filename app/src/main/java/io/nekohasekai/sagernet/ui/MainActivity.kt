package io.nekohasekai.sagernet.ui

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.RemoteException
import android.os.SystemClock
import android.text.format.Formatter
import android.view.KeyEvent
import android.view.View
import android.widget.CheckBox
import android.widget.TextView
import androidx.activity.addCallback
import androidx.annotation.IdRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceDataStore
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.jakewharton.processphoenix.ProcessPhoenix
import io.nekohasekai.sagernet.BuildConfig
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.aidl.ISagerNetService
import io.nekohasekai.sagernet.aidl.SpeedDisplayData
import io.nekohasekai.sagernet.aidl.TrafficDataBatch
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.bg.SagerConnection
import io.nekohasekai.sagernet.bg.VpnAuthClient
import io.nekohasekai.sagernet.bg.root.RootClient
import io.nekohasekai.sagernet.bg.root.RootExtras
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.GroupRepo
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.RouteManager
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.database.SettingsMapper
import io.nekohasekai.sagernet.database.SettingsRegistry
import io.nekohasekai.sagernet.database.backup.BackupEntry
import io.nekohasekai.sagernet.database.preference.OnPreferenceDataStoreChangeListener
import io.nekohasekai.sagernet.databinding.LayoutMainBinding
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.alert
import io.nekohasekai.sagernet.ktx.isPreview
import io.nekohasekai.sagernet.ktx.launchCustomTab
import io.nekohasekai.sagernet.ktx.needReload
import io.nekohasekai.sagernet.ktx.onMainDispatcher
import io.nekohasekai.sagernet.ktx.readableMessage
import io.nekohasekai.sagernet.ktx.runOnDefaultDispatcher
import io.nekohasekai.sagernet.ktx.triggerFullRestart
import io.nekohasekai.sagernet.outbound.config.ExitThrough
import io.nekohasekai.sagernet.outbound.`import`.ProfileImport
import io.nekohasekai.sagernet.renown.connections.ConnectionsFragment
import io.nekohasekai.sagernet.renown.desktop.DesktopMenuController
import io.nekohasekai.sagernet.renown.desktop.DesktopMonitoringPanel
import io.nekohasekai.sagernet.renown.desktop.DesktopStartStopButton
import io.nekohasekai.sagernet.renown.otp.OtpManagerFragment
import io.nekohasekai.sagernet.renown.route.OfficialRoutePresets
import io.nekohasekai.sagernet.renown.stats.RuntimeStatsFragment
import io.nekohasekai.sagernet.renown.stats.TrafficHistoryFragment
import io.nekohasekai.sagernet.ui.route.RouteImports
import io.nekohasekai.sagernet.ui.settings.DnsSettingsFragment
import io.nekohasekai.sagernet.ui.settings.SettingChecks
import io.nekohasekai.sagernet.ui.settings.WarpSettingsFragment
import io.nekohasekai.sagernet.ui.settings.XrayGeoSettingsFragment
import io.nekohasekai.sagernet.ui.warp.WarpClient
import io.nekohasekai.sagernet.utils.LanAddresses
import io.nekohasekai.sagernet.utils.AppShortcuts
import io.nekohasekai.sagernet.utils.PlatformNotifications
import io.nekohasekai.sagernet.utils.WifiStateAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Throne Desktop-inspired main window for Renown on Android.
 *
 * Hosts:
 * - 5-menu Desktop Top Bar (Program, Settings, Groups, Routing, Tools) + square StartStopButton
 * - Compact connection & routing controls (Tun mode, Local proxy, 1-tap Bypass Iran, Route preset, WARP, AdBlock)
 * - Group tabs & desktop Server Table (ConfigurationFragment) or sub-screens (Settings, Routes, Groups, About)
 * - Integrated collapsible & resizable Monitoring Panel (Logs, Connections, Traffic Graph, Runtime Stats, Traffic History)
 * - Docked 3-column Desktop Status Bar (running profile/ping, inbound/route, live Proxy+Direct speeds)
 */
class MainActivity : ThemedActivity(),
    SagerConnection.Callback,
    OnPreferenceDataStoreChangeListener {

    companion object {
        /** Texts to import (the QR scanner): URLs and deep links one by one, the rest as one import. */
        const val EXTRA_IMPORT_TEXTS = "importTexts"

        /** Settings › General's "hide from recent apps", for the app's task from any of its activities. */
        fun applyHideFromRecentApps(context: Context, hide: Boolean) {
            try {
                val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                activityManager.appTasks.firstOrNull()?.setExcludeFromRecents(hide)
            } catch (e: Exception) {
                Logs.w("Failed to set excludeFromRecents: ${e.message}")
            }
        }
    }

    lateinit var binding: LayoutMainBinding
    private var currentMainFragment: ToolbarFragment? = null

    private lateinit var desktopMenu: DesktopMenuController
    private lateinit var monitoringPanel: DesktopMonitoringPanel
    private lateinit var startStopButton: DesktopStartStopButton
    private lateinit var cbTunMode: CheckBox
    private lateinit var cbProxyMode: CheckBox
    private lateinit var btnBypassIran: TextView
    private lateinit var btnRoutePicker: TextView
    private lateinit var cbWarpMode: CheckBox
    private lateinit var cbAdblockMode: CheckBox
    private lateinit var statusRunning: TextView
    private lateinit var statusInbound: TextView
    private lateinit var statusSpeed: TextView
    private lateinit var subscreenBar: View
    private lateinit var subscreenTitle: TextView

    private var syncingControls = false
    private var lastPingMs: Int? = null

    override fun statusBarColorAttr(): Int = R.attr.throneToolbarBg

    override fun navigationBarColorAttr(): Int = R.attr.throneStatusBarBg

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connectionRequest.restoreState()
        MessageStore.setCurrentActivity(this)

        binding = LayoutMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Apply top, bottom, and horizontal display-cutout/system bar insets cleanly to the desktop chrome
        val topBar = binding.root.findViewById<View>(R.id.desktop_topbar)
        val controlStrip = binding.root.findViewById<View>(R.id.desktop_control_strip)
        val subscreenChrome = binding.root.findViewById<View>(R.id.desktop_subscreen_bar)
        val statusBar = binding.root.findViewById<View>(R.id.desktop_status_bar)
        val initTopPad = topBar.paddingTop
        val initTopLeft = topBar.paddingLeft
        val initTopRight = topBar.paddingRight
        val initControlLeft = controlStrip?.paddingLeft ?: 0
        val initControlRight = controlStrip?.paddingRight ?: 0
        val initSubLeft = subscreenChrome?.paddingLeft ?: 0
        val initSubRight = subscreenChrome?.paddingRight ?: 0
        val initStatusBottom = statusBar.paddingBottom
        val initStatusLeft = statusBar.paddingLeft
        val initStatusRight = statusBar.paddingRight
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            topBar.updatePadding(
                left = initTopLeft + bars.left,
                top = initTopPad + bars.top,
                right = initTopRight + bars.right,
            )
            if (controlStrip != null && controlStrip.parent === binding.root) {
                controlStrip.updatePadding(
                    left = initControlLeft + bars.left,
                    right = initControlRight + bars.right,
                )
            }
            subscreenChrome?.updatePadding(
                left = initSubLeft + bars.left,
                right = initSubRight + bars.right,
            )
            statusBar.updatePadding(
                left = initStatusLeft + bars.left,
                right = initStatusRight + bars.right,
                bottom = initStatusBottom + bars.bottom,
            )
            insets
        }

        desktopMenu = DesktopMenuController(this) { syncDesktopControls() }
        monitoringPanel = DesktopMonitoringPanel(
            activity = this,
            root = binding.root.findViewById(R.id.monitoring_panel_root),
            scope = lifecycleScope,
        )

        bindDesktopChrome()

        if (savedInstanceState == null) {
            displayFragmentWithId(R.id.nav_configuration)
        } else {
            currentMainFragment =
                supportFragmentManager.findFragmentById(R.id.fragment_holder) as? ToolbarFragment
            syncSubscreenBar(currentMainFragment)
        }

        onBackPressedDispatcher.addCallback {
            if (supportFragmentManager.findFragmentById(R.id.fragment_holder) is ConfigurationFragment) {
                moveTaskToBack(true)
            } else {
                displayFragmentWithId(R.id.nav_configuration)
            }
        }

        // Until the service tells its state, the one known before a rotation holds.
        changeState(
            if (savedInstanceState == null) BaseService.State.Idle else DataStore.serviceState,
            animate = false,
        )
        syncDesktopControls()
        connection.connect(this, this)
        DataStore.configurationStore.registerChangeListener(this)

        SagerDatabase.openFailure?.let { failure ->
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.database_open_failed)
                .setMessage(getString(R.string.database_open_failed_text, failure.readableMessage))
                .setCancelable(false)
                // A connection goes on: the :bg process has the file open already.
                .setPositiveButton(R.string.dashboard_retry) { _, _ ->
                    ProcessPhoenix.triggerRebirth(this, Intent(this, MainActivity::class.java))
                }
                .setNeutralButton(R.string.database_start_empty) { _, _ ->
                    triggerFullRestart(this) { SagerDatabase.setFileAside() }
                }
                .show()
            return
        }

        if (savedInstanceState == null) intent?.let(::handleImportIntent)
        SubscriptionReportDialog.observe(this)

        if (savedInstanceState == null) {
            firstStart.start()
            if (intent?.getBooleanExtra(PlatformNotifications.EXTRA_WIFI_PERMISSION, false) == true) wifiFlow.run()
            io.nekohasekai.sagernet.update.UpdateManager.checkOnStartup(this)
        }
        runOnDefaultDispatcher { AppShortcuts.publish(applicationContext) }

        if (isPreview && DataStore.previewHintDismissedVersion != BuildConfig.VERSION_NAME) {
            MaterialAlertDialogBuilder(this)
                .setTitle(BuildConfig.VERSION_NAME)
                .setMessage(R.string.preview_version_hint)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.preview_hint_dont_show_again) { _, _ ->
                    DataStore.previewHintDismissedVersion = BuildConfig.VERSION_NAME
                }
                .show()
        }
    }

    private fun bindDesktopChrome() {
        val root = binding.root
        startStopButton = root.findViewById(R.id.btn_start_stop)
        cbTunMode = root.findViewById(R.id.cb_tun_mode)
        cbProxyMode = root.findViewById(R.id.cb_proxy_mode)
        btnBypassIran = root.findViewById(R.id.btn_bypass_iran)
        btnRoutePicker = root.findViewById(R.id.btn_route_picker)
        cbWarpMode = root.findViewById(R.id.cb_warp_mode)
        cbAdblockMode = root.findViewById(R.id.cb_adblock_mode)
        statusRunning = root.findViewById(R.id.status_running)
        statusInbound = root.findViewById(R.id.status_inbound)
        statusSpeed = root.findViewById(R.id.status_speed)
        subscreenBar = root.findViewById(R.id.desktop_subscreen_bar)
        subscreenTitle = root.findViewById(R.id.subscreen_title)

        // 5 Throne Desktop top-bar menus
        root.findViewById<View>(R.id.btn_menu_program).setOnClickListener { desktopMenu.showProgramMenu(it) }
        root.findViewById<View>(R.id.btn_menu_settings).setOnClickListener { desktopMenu.showSettingsMenu(it) }
        root.findViewById<View>(R.id.btn_menu_groups).setOnClickListener { desktopMenu.showGroupsMenu(it) }
        root.findViewById<View>(R.id.btn_menu_routing).setOnClickListener { desktopMenu.showRoutingMenu(it) }
        root.findViewById<View>(R.id.btn_menu_tools).setOnClickListener { desktopMenu.showToolsMenu(it) }

        startStopButton.setOnClickListener { toggleService() }

        root.findViewById<View>(R.id.btn_back_to_servers).setOnClickListener {
            displayFragmentWithId(R.id.nav_configuration)
        }

        // Tun mode / Local proxy checkboxes (stop old service before switching mode to avoid zombie VpnService)
        cbTunMode.setOnCheckedChangeListener { _, isChecked ->
            if (syncingControls) return@setOnCheckedChangeListener
            switchServiceMode(if (isChecked) Key.MODE_VPN else Key.MODE_PROXY)
        }
        cbProxyMode.setOnCheckedChangeListener { _, isChecked ->
            if (syncingControls) return@setOnCheckedChangeListener
            switchServiceMode(if (isChecked) Key.MODE_PROXY else Key.MODE_VPN)
        }

        // Dedicated 1-tap Bypass Iran toggle (Section 8)
        btnBypassIran.setOnClickListener {
            desktopMenu.toggleBypassIran()
        }
        btnBypassIran.setOnLongClickListener {
            desktopMenu.showQuickRoutingPresetPicker()
            true
        }

        // Official & custom routing profile dropdown picker
        btnRoutePicker.setOnClickListener {
            desktopMenu.showQuickRoutingPresetPicker()
        }

        // WARP toggle
        cbWarpMode.setOnCheckedChangeListener { _, isChecked ->
            if (syncingControls) return@setOnCheckedChangeListener
            setWarpExitEnabled(isChecked)
        }

        // AdBlock toggle
        cbAdblockMode.setOnCheckedChangeListener { _, isChecked ->
            if (syncingControls) return@setOnCheckedChangeListener
            if (DataStore.adblockEnable != isChecked) {
                DataStore.adblockEnable = isChecked
                needReload()
                syncDesktopControls()
            }
        }

        // Status bar interactions (matching Throne Desktop label_running / label_inbound)
        statusRunning.setOnClickListener {
            val killBlocking = runCatching { connection.service?.isTrafficBlocked == true }.getOrDefault(false)
            if (killBlocking && DataStore.serviceState == BaseService.State.Stopped) {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.kill_switch_blocking)
                    .setPositiveButton(R.string.kill_switch_disable) { _, _ ->
                        SagerNet.killSwitchOff()
                        syncDesktopControls()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            } else if (DataStore.serviceState.connected) {
                runStatusBarLatencyTest()
            } else {
                toggleService()
            }
        }
        statusInbound.setOnClickListener {
            desktopMenu.showQuickRoutingPresetPicker()
        }
    }

    fun syncDesktopControls() {
        lifecycleScope.launch {
            val state = DataStore.serviceState
            val paused = pausedOn(state)
            val killBlocking = state == BaseService.State.Stopped &&
                runCatching { connection.service?.isTrafficBlocked == true }.getOrDefault(false)
            val (routeName, bypassIranActive, runningLabel, inboundLabel) = withContext(Dispatchers.IO) {
                val profile = runCatching { SagerDatabase.proxyDao.getById(DataStore.selectedProxy) }.getOrNull()
                val route = runCatching { profile?.let { RouteManager.routeFor(it.groupId) } ?: RouteManager.current() }.getOrNull()
                val rName = route?.name?.ifBlank { "Default" } ?: "Default"
                val isIr = OfficialRoutePresets.isBypassIran(route)
                val group = profile?.let { runCatching { SagerDatabase.groupDao.getById(it.groupId) }.getOrNull() }
                val runningStr = when {
                    state == BaseService.State.Connected -> {
                        val g = group?.displayName()?.takeIf { it.isNotBlank() }?.let { "[$it] " } ?: ""
                        val p = profile?.displayName()?.ifBlank { "Profile" } ?: "Connected"
                        val ping = lastPingMs?.let { " · ${it}ms" } ?: ""
                        "$g$p$ping"
                    }
                    state == BaseService.State.Connecting -> getString(R.string.connecting)
                    state == BaseService.State.Stopping -> getString(R.string.stopping)
                    killBlocking -> getString(R.string.kill_switch_blocking)
                    paused.isNotEmpty() -> getString(R.string.network_actions_paused, paused)
                    else -> {
                        val p = profile?.displayName()?.takeIf { it.isNotBlank() }
                        if (p != null) "${getString(R.string.desktop_status_not_running)} · $p"
                        else getString(R.string.desktop_status_not_running)
                    }
                }
                val inbound = if (DataStore.mixedInboundDisabled) {
                    "Mixed: Off"
                } else {
                    val listen = DataStore.inboundAddress.ifBlank { "127.0.0.1" }
                    val lan = if (state.connected) {
                        LanAddresses.list(listen).firstOrNull()?.ip
                    } else null
                    val addr = if (lan != null) "$lan:${DataStore.inboundSocksPort}" else "$listen:${DataStore.inboundSocksPort}"
                    getString(R.string.stats_mixed, addr)
                }
                val inbStr = "$inbound\nRoute: $rName"
                Quad(rName, isIr, runningStr, inbStr)
            }

            syncingControls = true
            val mode = DataStore.serviceMode
            cbTunMode.isChecked = mode == Key.MODE_VPN || mode == Key.MODE_ROOT
            cbProxyMode.isChecked = mode == Key.MODE_PROXY
            cbWarpMode.isChecked = DataStore.exitThrough == ExitThrough.WARP
            cbAdblockMode.isChecked = DataStore.adblockEnable

            btnBypassIran.text = getString(
                if (bypassIranActive) R.string.desktop_bypass_iran_on else R.string.desktop_bypass_iran
            )
            btnBypassIran.setBackgroundResource(
                if (bypassIranActive) R.drawable.bg_desktop_pill_active else R.drawable.bg_desktop_pill
            )
            btnRoutePicker.text = "${getString(R.string.desktop_route_badge, routeName)} ▾"
            btnRoutePicker.setBackgroundResource(
                if (!routeName.equals("Default", ignoreCase = true)) R.drawable.bg_desktop_pill_active else R.drawable.bg_desktop_pill
            )
            statusRunning.text = runningLabel
            statusInbound.text = inboundLabel
            startStopButton.refreshModeRing()
            syncingControls = false
        }
    }

    private fun runStatusBarLatencyTest() {
        val service = connection.service ?: return
        statusRunning.text = getString(R.string.connection_test_testing)
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { service.urlTest() } }
            res.onSuccess { ms ->
                lastPingMs = ms
                snackbar(getString(R.string.connection_test_available, ms)).show()
            }.onFailure { err ->
                lastPingMs = null
                snackbar(err.readableMessage).show()
            }
            syncDesktopControls()
        }
    }

    override fun onResume() {
        super.onResume()
        MessageStore.setCurrentActivity(this)
        // No editor lies above this window any more; one that the launcher icon closed has not said so.
        if (DataStore.editedProfile != 0L) DataStore.editedProfile = 0L
        val liveService = connection.service
        val liveState = if (liveService != null) {
            runCatching { BaseService.State.entries.getOrNull(liveService.state) }.getOrNull() ?: BaseService.State.Idle
        } else if (DataStore.serviceState.canStop) {
            BaseService.State.Idle
        } else {
            DataStore.serviceState
        }
        if (liveState != DataStore.serviceState) {
            changeState(liveState, animate = false)
        }
        DataStore.serviceError.takeIf { it.isNotEmpty() }?.let(::showServiceError)
        syncDesktopControls()
        monitoringPanel.refreshNow()

        if (DataStore.hideFromRecentApps) {
            applyHideFromRecentApps(DataStore.hideFromRecentApps)
        }
        // Core settings may have been changed over this screen (SettingsScreenActivity).
        refreshNavMenu(DataStore.apiDashboardEnabled)
        // Recreated behind an open sign-in, this screen is paused again before the posted call.
        binding.root.post(::cbVpnAuthUpdate)
    }

    override fun onPostResume() {
        super.onPostResume()
        val restoredFragment =
            supportFragmentManager.findFragmentById(R.id.fragment_holder) as? ToolbarFragment
        if (restoredFragment != null && restoredFragment !== currentMainFragment) {
            currentMainFragment = restoredFragment
            syncSubscreenBar(restoredFragment)
        }
    }

    fun applyHideFromRecentApps(hide: Boolean) = applyHideFromRecentApps(this, hide)

    /** Preserved for compatibility with CoreSettingsScreens.kt when toggling API dashboard. */
    fun refreshNavMenu(@Suppress("UNUSED_PARAMETER") dashboard: Boolean) {
        syncDesktopControls()
    }

    /** Open Desktop Settings directly to one of Throne Desktop's 5 dialog tabs. */
    fun openDesktopSettings(tabIndex: Int) {
        displayFragment(SettingsFragment.forDesktopTab(tabIndex))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // An import would go into the database in memory and be lost with it.
        if (SagerDatabase.openFailure != null) return

        if (intent.getBooleanExtra(PlatformNotifications.EXTRA_WIFI_PERMISSION, false)) {
            wifiFlow.run()
            return
        }
        handleImportIntent(intent)
    }

    private fun handleImportIntent(intent: Intent) {
        intent.getStringArrayListExtra(EXTRA_IMPORT_TEXTS)?.let {
            SubscribeFlows.importTexts(this, it)
            return
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> openLink(intent.data ?: return)
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (stream != null) {
                    openFile(stream)
                } else {
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.let { SubscribeFlows.importText(this, it) }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val streams = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                if (streams.size == 1) openFile(streams[0]) else SubscribeFlows.importUris(this, streams)
            }
        }
    }

    private fun openLink(uri: Uri) {
        val scheme = uri.scheme?.lowercase()
        if (scheme == "content" || scheme == "file") return openFile(uri)
        val link = uri.toString()
        val wrapped = ProfileImport.unwrapSubscriptionLink(link)
        if (wrapped.url.isNotEmpty()) displayFragmentWithId(R.id.nav_group)
        if (!wrapped.none || scheme == "clash" || scheme == "throne" && !uri.host.equals("add", ignoreCase = true)) {
            SubscribeFlows.importText(this, link)
        } else {
            lifecycleScope.launch(Dispatchers.Default) { importProfile(uri) }
        }
    }

    private fun openFile(uri: Uri) {
        runOnDefaultDispatcher {
            val gid = GroupRepo.currentId()
            if (!BackupEntry.open(this@MainActivity, uri)) SubscribeFlows.importUris(this@MainActivity, listOf(uri), gid)
        }
    }

    fun importRouteLink(text: String) {
        RouteImports.importLink(this, text) { displayFragmentWithId(R.id.nav_route) }
    }

    /** Opens one settings sub-screen inside the desktop Settings workstation. */
    fun openSettingsScreen(fragmentClass: String, title: CharSequence) {
        displayFragment(SettingsFragment.forScreen(fragmentClass, title))
    }

    fun urlTest(): Int {
        if (!DataStore.serviceState.connected || connection.service == null) {
            error("not started")
        }
        return connection.service!!.urlTest()
    }

    /** A profile link opened from outside: confirmed, then imported into the current group. */
    suspend fun importProfile(uri: Uri) {
        val link = uri.toString()
        val result = try {
            ProfileImport.parse(link, SettingsMapper.xrayVlessPreference(), SettingsMapper.buildContext())
        } catch (e: Exception) {
            onMainDispatcher { alert(e.readableMessage).show() }
            return
        }
        for (message in result.messages) Logs.w(message)
        val profile = result.outbounds.firstOrNull()
        if (profile == null) {
            val report = result.report()
            onMainDispatcher {
                if (report.hasProblems()) {
                    report.offerLinkedSubscriptions()
                    SubscriptionReportDialog.show(this@MainActivity, getString(R.string.validation_import_title), report.text(), report.actions)
                } else {
                    alert(getString(R.string.no_proxies_found)).show()
                }
            }
            return
        }

        onMainDispatcher {
            MaterialAlertDialogBuilder(this@MainActivity).setTitle(R.string.profile_import)
                .setMessage(getString(R.string.profile_import_message, profile.displayName()))
                .setPositiveButton(R.string.yes) { _, _ ->
                    displayFragmentWithId(R.id.nav_configuration)
                    SubscribeFlows.importText(this@MainActivity, link)
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    @SuppressLint("CommitTransaction")
    fun displayFragment(fragment: ToolbarFragment) {
        currentMainFragment = fragment
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_holder, fragment)
            .commitAllowingStateLoss()
        syncSubscreenBar(fragment)
    }

    private fun syncSubscreenBar(fragment: ToolbarFragment?) {
        val onServers = fragment is ConfigurationFragment
        val showBar = !onServers && fragment?.usesDesktopSubscreenBar == true
        subscreenBar.isVisible = showBar
        monitoringPanel.setVisible(onServers)
        if (showBar) {
            subscreenTitle.text = when (fragment) {
                is SettingsFragment -> getString(R.string.settings)
                is RouteFragment -> getString(R.string.menu_route)
                is GroupFragment -> getString(R.string.menu_group)
                is AboutFragment -> getString(R.string.menu_about)
                is ConnectionsFragment -> getString(R.string.menu_connections)
                is RuntimeStatsFragment -> getString(R.string.menu_runtime_stats)
                is TrafficHistoryFragment -> getString(R.string.menu_traffic_history)
                is OtpManagerFragment -> getString(R.string.menu_otp_manager)
                is LogcatFragment -> getString(R.string.menu_log)
                is DashboardFragment -> getString(R.string.menu_dashboard)
                is BackupHostFragment -> getString(R.string.settings_backup)
                is LiveGraphsFragment -> getString(R.string.live_graphs)
                else -> ""
            }
        }
    }

    private fun refreshConfigurationProfileState() {
        val fragment = currentMainFragment
            ?: supportFragmentManager.findFragmentById(R.id.fragment_holder)
        (fragment as? ConfigurationFragment)?.refreshProfileState()
    }

    /** Preserved no-op hook for ProfileListFragment scroll callback (status bar stays docked on desktop). */
    fun driveBottomBar(@Suppress("UNUSED_PARAMETER") scrollDy: Int) = Unit

    fun displayFragmentWithId(@IdRes id: Int): Boolean {
        when (id) {
            R.id.nav_configuration -> displayFragment(ConfigurationFragment())
            R.id.nav_group -> displayFragment(GroupFragment())
            R.id.nav_route -> displayFragment(RouteFragment())
            R.id.nav_settings -> displayFragment(SettingsFragment())
            R.id.nav_connections -> displayFragment(ConnectionsFragment())
            R.id.nav_runtime_stats -> displayFragment(RuntimeStatsFragment())
            R.id.nav_traffic_history -> displayFragment(TrafficHistoryFragment())
            R.id.nav_otp_manager -> displayFragment(OtpManagerFragment())
            R.id.nav_traffic -> displayFragment(DashboardFragment())
            R.id.nav_backup -> displayFragment(BackupHostFragment())
            R.id.nav_logcat -> displayFragment(LogcatFragment())
            R.id.nav_live_graphs -> displayFragment(LiveGraphsFragment())
            R.id.nav_faq -> {
                launchCustomTab("https://github.com/lvlahti/Throid/tree/main/docs")
                return false
            }
            R.id.nav_about -> displayFragment(AboutFragment())
            else -> return false
        }
        return true
    }

    private fun changeState(
        state: BaseService.State,
        msg: String? = null,
        @Suppress("UNUSED_PARAMETER") animate: Boolean = false,
    ) {
        val previousState = DataStore.serviceState
        DataStore.serviceState = state
        ReloadHint.serviceIs(state)
        if (state == BaseService.State.Connected && previousState != BaseService.State.Connected) {
            RuntimeStatsFragment.connectedSinceElapsedMs = SystemClock.elapsedRealtime()
            lastPingMs = null
        } else if (!state.connected && state != BaseService.State.Connecting) {
            RuntimeStatsFragment.connectedSinceElapsedMs = 0L
            lastPingMs = null
            statusSpeed.text = "Proxy: 0 B/s\nDirect: 0 B/s"
            monitoringPanel.onServiceStopped()
        }
        refreshConfigurationProfileState()
        when (val fragment = currentMainFragment ?: supportFragmentManager.findFragmentById(R.id.fragment_holder)) {
            is RouteFragment -> fragment.onServiceStateChanged()
            is DashboardFragment -> fragment.onServiceStateChanged()
        }

        shownState = state
        startStopButton.setServiceState(state)
        syncDesktopControls()
        monitoringPanel.refreshNow()

        if (state == BaseService.State.Connecting) errorBar?.dismiss()
        if (msg == null) return
        if (msg == DataStore.serviceError) showServiceError(msg) else snackbar(getString(R.string.vpn_error, msg)).show()
    }

    private var shownState: BaseService.State? = null

    private fun pausedOn(state: BaseService.State): String = if (state != BaseService.State.Stopped) "" else try {
        connection.service?.pausedOn.orEmpty()
    } catch (_: RemoteException) {
        ""
    }

    private var errorBar: Snackbar? = null
    private var errorShown = ""

    private fun showServiceError(message: String) {
        if (errorBar?.isShownOrQueued == true && errorShown == message) return
        errorShown = message
        val bar = snackbar(message).setDuration(Snackbar.LENGTH_INDEFINITE)
        when (DataStore.serviceErrorKind) {
            BaseService.Failure.DNS.name -> bar.setAction(R.string.settings_dns) {
                openSettingsScreen(DnsSettingsFragment::class.java.name, getString(R.string.settings_dns))
            }

            BaseService.Failure.GEO.name -> bar.setAction(R.string.xray_geo_assets_action) {
                openSettingsScreen(XrayGeoSettingsFragment::class.java.name, getString(R.string.xray_geo_assets))
            }
            BaseService.Failure.RULE_SETS.name -> bar.setAction(R.string.rule_set_deferred_action) { confirmStartWithoutRuleSets() }
            else -> bar.setAction(R.string.menu_log) {
                if (currentMainFragment is ConfigurationFragment) {
                    monitoringPanel.selectTab(DesktopMonitoringPanel.TAB_LOGS)
                } else {
                    displayFragmentWithId(R.id.nav_logcat)
                }
            }
        }
        errorBar = bar.addCallback(object : Snackbar.Callback() {
            override fun onDismissed(transientBottomBar: Snackbar, event: Int) {
                if (event == DISMISS_EVENT_SWIPE || event == DISMISS_EVENT_ACTION) {
                    DataStore.serviceError = ""
                }
            }
        }).also { it.show() }
    }

    private fun confirmStartWithoutRuleSets() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.rule_set_deferred_title)
            .setMessage(R.string.rule_set_deferred_message)
            .setPositiveButton(R.string.connect) { _, _ ->
                if (DataStore.serviceState.canStop) return@setPositiveButton
                DataStore.startWithoutRuleSets = System.currentTimeMillis()
                startFromUi()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun showGroup(id: Long) {
        (supportFragmentManager.findFragmentById(R.id.fragment_holder) as? ConfigurationFragment)?.showGroup(id)
    }

    override fun snackbarInternal(text: CharSequence): Snackbar =
        Snackbar.make(binding.coordinator, text, Snackbar.LENGTH_LONG)

    override fun stateChanged(state: BaseService.State, profileName: String?, msg: String?) {
        changeState(state, msg, true)
    }

    val connection = SagerConnection(SagerConnection.CONNECTION_ID_MAIN_ACTIVITY_FOREGROUND, true)
    override fun onServiceConnected(service: ISagerNetService) = changeState(DataStore.serviceState)
    override fun onServiceDisconnected() = changeState(BaseService.State.Idle)
    override fun onBinderDied() {
        changeState(BaseService.State.Idle, animate = false)
        connection.disconnect(this)
        connection.connect(this, this)
    }

    fun startSelectedProfile() = startFromUi()

    fun toggleBypassIranQuick() = desktopMenu.toggleBypassIran()

    fun setWarpExitEnabled(enabled: Boolean) {
        if (enabled) DataStore.exitThrough = ExitThrough.WARP
        else if (DataStore.isWarpExit) DataStore.exitThrough = ExitThrough.SERVER
        syncDesktopControls()
        if (enabled && !WarpClient.isGenerated()) {
            snackbar(getString(R.string.warp_not_generated))
                .setAction(R.string.settings) {
                    openSettingsScreen(WarpSettingsFragment::class.java.name, getString(R.string.exit_through))
                }
                .show()
        } else if (DataStore.serviceState.started) {
            SagerNet.reloadService()
        }
    }

    fun switchServiceMode(targetMode: String) {
        if (DataStore.serviceMode == targetMode) {
            syncDesktopControls()
            return
        }
        val conflict = SettingChecks.portConflict(mapOf(SettingsRegistry.SERVICE_MODE.key to targetMode))
        if (conflict.isNotEmpty()) {
            syncDesktopControls()
            snackbar(conflict).show()
            return
        }
        val wasRunning = DataStore.serviceState.canStop
        val wasRoot = DataStore.rootMode
        lifecycleScope.launch {
            if (wasRunning) {
                withContext(Dispatchers.IO) { SagerNet.stopServiceAndWait() }
            }
            RootExtras.syncVpnServiceComponent(this@MainActivity, targetMode)
            DataStore.serviceMode = targetMode
            if (wasRoot && targetMode != Key.MODE_ROOT && RootClient.notDenied) {
                withContext(Dispatchers.IO) { runCatching { RootClient.cleanup() }.onFailure { Logs.w(it) } }
            }
            onBinderDied()
            syncDesktopControls()
            if (wasRunning) startSelectedProfile()
        }
    }

    private val connectionRequest = VpnConnectionRequest(this) { message ->
        message?.let { snackbar(it).show() }
    }

    private val firstStart = FirstStartPrompts(this)
    private val wifiFlow = WifiPermissionFlow(this)

    fun toggleService() {
        if (DataStore.serviceState.canStop) SagerNet.stopService() else startFromUi()
    }

    private fun startFromUi() {
        if (DataStore.wifiPermissionAsked || WifiStateAccess.status(this) == WifiStateAccess.Status.OK) {
            return launchConnect()
        }
        lifecycleScope.launch {
            val usesWifi = withContext(Dispatchers.IO) {
                runCatching {
                    val groupId = ProfileManager.getProfile(DataStore.selectedProxy)?.groupId ?: -1L
                    RouteManager.routeFor(groupId).rules.any { rule ->
                        !rule.disabled && (rule.wifi_ssid.any { it.isNotBlank() } || rule.wifi_bssid.any { it.isNotBlank() })
                    }
                }.getOrDefault(false)
            }
            if (usesWifi) {
                DataStore.wifiPermissionAsked = true
                wifiFlow.run { launchConnect() }
            } else {
                launchConnect()
            }
        }
    }

    private fun launchConnect() = connectionRequest.start()

    override fun cbSpeedUpdate(stats: SpeedDisplayData) {
        val pUp = Formatter.formatShortFileSize(this, stats.txRateProxy)
        val pDn = Formatter.formatShortFileSize(this, stats.rxRateProxy)
        val dUp = Formatter.formatShortFileSize(this, stats.txRateDirect)
        val dDn = Formatter.formatShortFileSize(this, stats.rxRateDirect)
        statusSpeed.text = "Proxy: ↑$pUp/s ↓$pDn/s\nDirect: ↑$dUp/s ↓$dDn/s"
        monitoringPanel.pushLiveSpeed(stats.rxRateProxy, stats.txRateProxy, stats.rxRateDirect, stats.txRateDirect)
    }

    override suspend fun cbTrafficUpdate(data: TrafficDataBatch) {
        ProfileManager.postUpdate(data.items)
    }

    /**
     * A sign-in an endpoint of the running profile waits for opens over the app by itself; the notification covers the rest.
     * An open prompt comes back as it is, and the next sign-in waits its turn.
     */
    override fun cbVpnAuthUpdate() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val state = VpnAuthClient.state.value ?: return
        val open = VpnAuthActivity.openTag?.takeIf { state.challenge(it)?.expired() == false || state.failure(it) != null }
        val tag = open ?: VpnAuthClient.unprompted()?.tag ?: return
        startActivity(VpnAuthActivity.intent(this, tag))
    }

    override fun cbSelectorUpdate(id: Long) {
        // The service stored the selection already: a late update written here would undo a newer pick.
        DataStore.configurationStore.changedElsewhere(SettingsRegistry.PROFILE_ID.key)
        refreshConfigurationProfileState()
        syncDesktopControls()
    }

    override fun onPreferenceDataStoreChanged(store: PreferenceDataStore, key: String) {
        when (key) {
            SettingsRegistry.SERVICE_MODE.key -> {
                onBinderDied()
                syncDesktopControls()
            }
            SettingsRegistry.CURRENT_ROUTE_ID.key,
            SettingsRegistry.ADBLOCK_ENABLE.key,
            SettingsRegistry.EXIT_THROUGH.key,
            SettingsRegistry.KILL_SWITCH.key,
            SettingsRegistry.DISABLE_MIXED_INBOUND.key,
            SettingsRegistry.INBOUND_SOCKS_PORT.key,
            SettingsRegistry.INBOUND_ADDRESS.key -> syncDesktopControls()
            SettingsRegistry.PROXY_APPS.key, SettingsRegistry.BYPASS_MODE.key, SettingsRegistry.INDIVIDUAL.key,
            SettingsRegistry.BYPASS_IRAN_APPS.key,
            SettingsRegistry.CUSTOM_INBOUND.key, SettingsRegistry.DNS_OBJECT.key -> {
                if (key == SettingsRegistry.BYPASS_IRAN_APPS.key) syncDesktopControls()
                if (DataStore.serviceState.canStop) {
                    snackbar(getString(R.string.need_reload)).setAction(R.string.apply) {
                        SagerNet.reloadService()
                    }.show()
                }
            }
        }
    }

    override fun onStart() {
        connection.updateConnectionId(SagerConnection.CONNECTION_ID_MAIN_ACTIVITY_FOREGROUND)
        if (connection.outdated) onBinderDied()
        super.onStart()
    }

    override fun onStop() {
        connection.updateConnectionId(SagerConnection.CONNECTION_ID_MAIN_ACTIVITY_BACKGROUND)
        super.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        DataStore.configurationStore.unregisterChangeListener(this)
        connection.disconnect(this)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && SagerNet.isTv) {
            toggleService()
            return true
        }
        if (super.onKeyDown(keyCode, event)) return true
        val fragment =
            supportFragmentManager.findFragmentById(R.id.fragment_holder) as? ToolbarFragment
        return fragment != null && fragment.onKeyDown(keyCode, event)
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
