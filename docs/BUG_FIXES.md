# Audited Bugs, Security Hardening & Fixes

This document records every upstream bug, security vulnerability, and reliability defect identified during our comprehensive audit of `throneproj/ThroneForAndroid` (`031a0ab7`) and `throneproj/Throne` (`44e16c06`), together with root causes, targeted fixes, regression tests, and verification status.

---

## 1. Huawei PowerGenie Freeze & Android 15 `dataSync` 6-Hour FGS Timeout

- **Upstream Reference:** [ThroneForAndroid #187](https://github.com/throneproj/ThroneForAndroid/issues/187), [PR #195](https://github.com/throneproj/ThroneForAndroid/pull/195)
- **Root Cause:** `CoreService` declared `android:foregroundServiceType="dataSync"` and passed `FOREGROUND_SERVICE_TYPE_DATA_SYNC`. Huawei HAware/PowerGenie classifies `dataSync` apps as background sync apps and freezes them seconds after screen-off; Android 15+ also imposes a 6-hour daily foreground quota on `dataSync`.
- **Affected Components:** `app/src/main/AndroidManifest.xml`, `app/src/main/java/io/nekohasekai/sagernet/bg/CoreForeground.kt`
- **Implemented Fix:** Switched `CoreService` to `foregroundServiceType="specialUse"` with `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="core" />`, replaced `FOREGROUND_SERVICE_DATA_SYNC` with `FOREGROUND_SERVICE_SPECIAL_USE`, and updated `CoreForeground.promote()` to pass `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` on API 34+.
- **Verification:** Manifest merge & compile verified; device battery-saver runtime verification requires Huawei/Android 15 hardware (marked unverified on physical hardware).

---

## 2. Xray Custom Full Config `"throne-bridge"` Hijacking Traffic to `direct`

- **Upstream Reference:** [ThroneForAndroid #194](https://github.com/throneproj/ThroneForAndroid/issues/194)
- **Root Cause:** `Custom.routeXrayListenerRulesViaBridge()` matched every `socks`/`http`/`mixed` inbound in a provider's Xray full config — including dedicated direct-only secondary inbounds (e.g., `"socks-direct"`) — and appended `"throne-bridge"` to an unconditional `{"inboundTag": ["socks-direct", "dns-inbound"], "outboundTag": "direct"}` rule sitting above `balancerTag: Auto_Balancer`, routing 100% of user traffic `direct`.
- **Affected Components:** `app/src/main/java/io/nekohasekai/sagernet/outbound/types/Custom.kt`
- **Implemented Fix:** Detected `direct`/`freedom` outbound tags and skipped injecting `"throne-bridge"` into unconditional direct-only listener rules (rules with no destination/content filters routing solely to `direct`/`freedom`) whenever proxy or balancer rules exist in the config.
- **Regression Test:** `SecurityAndRegressionTest.xrayFullConfigBridgeDoesNotHijackDirectOnlyRule` (reproduces exact anonymized config from #194).
- **Verification:** Automated JUnit regression test.

---

## 3. Incorrect Lexicographical Sorting of IP Addresses in Connections View

- **Upstream Reference:** [Throne #2240](https://github.com/throneproj/Throne/issues/2240)
- **Root Cause:** Sorting IP address strings alphabetically orders `"10.0.0.10"` before `"10.0.0.2"`.
- **Affected Components:** `app/src/main/java/io/nekohasekai/sagernet/renown/connections/IpAddressComparator.kt`, `ConnectionsFragment.kt`
- **Implemented Fix:** Implemented byte-level numeric IPv4/IPv6 comparison (`IpAddressComparator`) without triggering DNS lookups, sorting IPv4 numerically before IPv6 and valid IPs before hostnames.
- **Regression Test:** `IpAddressComparatorTest`
- **Verification:** Automated JUnit regression test.

---

## 4. Plaintext Secrets Exposed via Android Cloud Backup (`allowBackup="true"`)

- **Upstream Reference:** Throid Security Audit (`AndroidManifest.xml`, `backup_rules.xml`, `backup_descriptor.xml`)
- **Root Cause:** `android:allowBackup="true"` explicitly included `sager_net.db` and `sager_net.db-wal` in `<cloud-backup>` and `<device-transfer>`, uploading plaintext proxy credentials, UUIDs, WireGuard/SSH private keys, WebDAV passwords, inbound passwords, and API secrets to cloud backup.
- **Affected Components:** `AndroidManifest.xml`, `res/xml/backup_rules.xml`, `res/xml/backup_descriptor.xml`
- **Implemented Fix:** Set `android:allowBackup="false"`, `android:fullBackupOnly="false"`, and explicitly excluded all databases and shared preferences in `backup_rules.xml` and `backup_descriptor.xml`.
- **Verification:** Manifest and resource merge verified.

---

## 5. Unredacted Core Configs Logged to Disk (`core.log`)

- **Upstream Reference:** Throid Security Audit (`ProxyInstance.kt`)
- **Root Cause:** `ProxyInstance.buildConfig()` called `Logs.d(config.coreConfig)` and `Logs.d(config.xrayConfig)` directly, persisting unredacted passwords, UUIDs, private keys, and secrets to `filesDir/core.log` when debug/trace logging was active.
- **Affected Components:** `app/src/main/java/io/nekohasekai/sagernet/bg/proto/ProxyInstance.kt`
- **Implemented Fix:** Passed both configs through `LogRedactor(hideDestinations = false).redact(...)` before logging.
- **Regression Test:** `SecurityAndRegressionTest.logRedactorStripsCredentialsFromSingBoxAndXrayConfigs`
- **Verification:** Automated JUnit test.

---

## 6. Global Cleartext HTTP Permitted (`network_security_config.xml`)

- **Upstream Reference:** Throid Security Audit
- **Root Cause:** `<base-config cleartextTrafficPermitted="true"/>` disabled Android cleartext protection app-wide.
- **Affected Components:** `app/src/main/res/xml/network_security_config.xml`
- **Implemented Fix:** Enforced `<base-config cleartextTrafficPermitted="false">` trusting system CAs, scoping cleartext strictly to `127.0.0.1`, `localhost`, and `ip-api.com`.
- **Verification:** Resource merge and Lint verified.

---

## 7. Clash YAML Deep Nesting DoS (`StackOverflowError`, CVE-2022-25857)

- **Upstream Reference:** Throid Security Audit (`ClashYaml.kt`)
- **Root Cause:** `StreamingRead.compose()` and `convert()` recursed over YAML structures without a nesting depth limit on SnakeYAML 1.30, allowing crafted deeply nested YAML subscriptions to crash the `:bg` process with `StackOverflowError`.
- **Affected Components:** `app/src/main/java/io/nekohasekai/sagernet/outbound/import/ClashYaml.kt`
- **Implemented Fix:** Added `MAX_NESTING_DEPTH = 64` guard in both `StreamingRead.compose()` and `convert()`, plus `LoaderOptions().maxAliasesForCollections = 50`.
- **Regression Test:** `SecurityAndRegressionTest.clashYamlRejectsExcessiveNestingWithoutStackOverflow`
- **Verification:** Automated JUnit regression test.

---

## 8. Exported `BootReceiver` and `QuickToggleShortcut` Input Hardening

- **Upstream Reference:** Throid Security Audit (`BootReceiver.kt`, `QuickToggleShortcut.kt`)
- **Root Cause:** `BootReceiver.onReceive()` matched `else -> true` for arbitrary Intent actions; `QuickToggleShortcut` wrote arbitrary `profile` IDs into `DataStore.selectedProxy` without checking DB existence.
- **Affected Components:** `BootReceiver.kt`, `QuickToggleShortcut.kt`
- **Implemented Fix:** Restricted `BootReceiver` strictly to `Intent.ACTION_BOOT_COMPLETED`; validated `profileId` exists in `SagerDatabase.proxyDao` in `QuickToggleShortcut`.
- **Verification:** Compile and code audit verified.

---

## 9. `MessageStore` Static `Snackbar` Activity Memory Leak

- **Upstream Reference:** Throid Audit (`MessageStore.kt`)
- **Root Cause:** Static `MessageStore.snackbar` held a strong reference to `Snackbar` (which retains `android.R.id.content` and the host `Activity`) and was never cleared on dismiss.
- **Affected Components:** `app/src/main/java/io/nekohasekai/sagernet/ui/MessageStore.kt`
- **Implemented Fix:** Stored `Snackbar` inside `WeakReference`, guarded against finishing/destroyed activities, and cleared the reference in `Snackbar.Callback.onDismissed`.
- **Verification:** Compile and code audit verified.

---

## 10. `ProxyService` Binder & CoroutineScope Leak on Destroy

- **Upstream Reference:** Throid Audit (`ProxyService.kt`)
- **Root Cause:** `ProxyService` did not override `onDestroy()`, leaking `data.binder`'s `CoroutineScope`, `RemoteCallbackList`, and `DataStore.baseService`.
- **Affected Components:** `app/src/main/java/io/nekohasekai/sagernet/bg/ProxyService.kt`
- **Implemented Fix:** Overrode `onDestroy()` to clear `DataStore.baseService` (if `=== this`) and call `data.binder.close()`.
- **Verification:** Compile verified.

---

## 11. `BaseService.stopRunner()` Premature Global Ref Clear & Empty `persistStats()`

- **Upstream Reference:** Throid Audit (`BaseService.kt`, `TrafficLooper.kt`)
- **Root Cause:** `DataStore.baseService = null; DataStore.vpnService = null` ran before the `if (data.state == State.Stopping) return` guard and before `killProcesses()` finished, racing with `protect(fd)` during teardown/restart. Additionally, `persistStats()` on `ACTION_SHUTDOWN` was an empty TODO stub.
- **Affected Components:** `BaseService.kt`, `TrafficLooper.kt`
- **Implemented Fix:** Deferred clearing `DataStore.baseService`/`vpnService` until after `killProcesses()` when `!startInPlace`, and implemented `persistStats()` via `TrafficLooper.flushToDatabase()`.
- **Verification:** Compile verified.

---

## 12. `ServiceNotification.show()` vs. `destroy()` Race Condition

- **Upstream Reference:** Throid Audit (`ServiceNotification.kt`)
- **Root Cause:** `show()` did not check `if (closed)` before calling `startForeground()`, and `destroy()` did not guard against duplicate `unregisterReceiver()`.
- **Affected Components:** `ServiceNotification.kt`
- **Implemented Fix:** Added `if (closed) return@useBuilder` inside `show()`, made `destroy()` idempotent, and wrapped `unregisterReceiver(this)` in `runCatching`.
- **Verification:** Compile verified.

---

## 13. `SagerDatabase` Query Executor & `NativeInterface` Callback Stall & `LogcatFragment` Process Leak

- **Affected Components:** `SagerDatabase.kt`, `NativeInterface.kt`, `LogcatFragment.kt`, `MainActivity.kt`
- **Implemented Fixes:**
  - Replaced `GlobalScope.launch` (`Dispatchers.Default`) Room query executor with `Dispatchers.IO.asExecutor()`.
  - Reduced `NativeInterface.checkDefaultInterfaceUpdate` retry stall and short-circuited when network capabilities vanish.
  - Closed `Process` streams and waited/destroyed the `logcat -c` subprocess in `LogcatFragment`.
  - Fixed `MainActivity.changeState()` capturing `previousState` before overwriting `DataStore.serviceState`.
- **Verification:** Compile and Lint verified.

---

## 14. Plaintext OTP Secrets on Disk (`renown_otp.json`) — v1.1.0

- **Audit Finding:** In v1.0.0, `OtpStore` saved TOTP/HOTP secrets in plaintext private JSON (`filesDir/renown_otp.json`) without cryptographic encryption or inter-process locking.
- **Affected Components:** `app/src/main/java/io/nekohasekai/sagernet/renown/otp/OtpStore.kt`
- **Implemented Fix:** Upgraded `OtpStore` to Android Keystore-backed **AES-256-GCM** (`renown_otp.enc`) with random 12-byte IV per write, OS `FileChannel.lock()` cross-process safety, and automatic verified migration + zero-wipe deletion of legacy plaintext `renown_otp.json`.
- **Verification:** `OtpStoreEncryptionTest` (JVM) + `RenownScreenshotTest.verifyKeystoreOtpPersistence` (real Android Keystore on API 34 emulator).

---

## 15. Screen-Off Tunnel Health Monitor Blind Spot & Unbounded Coroutine Scope — v1.1.0

- **Audit Finding:** `TunnelHealthMonitor` skipped all probes while the screen was off, never cancelled its internal coroutine scope, and only performed a single soft reset level.
- **Affected Components:** `TunnelHealthMonitor.kt`, `BaseService.kt`, `settings_general.xml`
- **Implemented Fix:** Implemented adaptive power-aware background cadence when screen is off (3× base interval, clamped 180s–300s), escalating recovery (`SOFT_RESET` via `resetNetwork()` → `FULL_RECONNECT` via `SagerNet.reloadService()`), sliding-window circuit breaker (max 3 full reconnects per 15 minutes), immediate probe trigger on Doze wake (`triggerImmediateCheck()`), owned `CoroutineScope` properly cancelled in `stop()`, and exposed interval configuration in General Settings.
- **Verification:** `TunnelHealthBackoffTest` (JVM unit & policy tests).

---

## 16. Silent Fallback on Incompatible Raw Desktop Routing Profiles — v1.1.0

- **Audit Finding:** Selecting or executing a raw JSON routing profile imported from Throne Desktop previously fell back silently to a structured fallback profile without informing the user.
- **Affected Components:** `RawRouteValidator.kt`, `ConfigGenerator.kt`, `RouteManager.kt`, `RouteFragment.kt`, `DesktopMenuController.kt`
- **Implemented Fix:** Validated raw desktop JSON profiles explicitly against Android sing-box capabilities. Compatible raw profiles now execute directly via `ConfigGenerator.buildRawRouteSection()`. Incompatible raw profiles (referencing desktop-only `process_path`, `tls_spoof`, `preferred_by`, local rule-sets, or unknown outbounds) fail explicitly with human-readable diagnostics and require explicit user confirmation before switching to Default.
- **Verification:** `OfficialRoutePresetsTest` (JVM tests covering valid compilation and invalid field rejection).

---

## 17. Theme Background Override & Service Lifecycle Leaks — v1.1.0

- **Affected Components:** `values/themes.xml`, `ProxyInstance.kt`, `VpnService.kt`
- **Implemented Fixes:**
  - Fixed `Theme.SagerNet.ThroneQDark` and `Theme.SagerNet.ThroneBlackSoft` inheriting DayNight light window backgrounds when system Day mode was active.
  - Cancelled `ProxyInstance.looperScope` during `close()` to prevent coroutine leaks across reconnects.
  - Guarded `VpnService.onDestroy()` with `if (DataStore.vpnService === this) DataStore.vpnService = null` to prevent an old dying service from nulling a newly started instance.
- **Verification:** Compile, Lint, and emulator verification.

---

## 18. Active Icon / Notification / Tile / UI State Remaining After Disconnect — v1.2.0

- **Root Causes:**
  1. `TrafficLooper` could broadcast/post a speed notification update concurrently with or after `ServiceNotification.destroy()`, and `ServiceNotification.destroy()` / `CoreForeground.detach()` lacked explicit `NotificationManagerCompat.cancel(...)`.
  2. Switching VPN/Proxy mode in `MainActivity` or `CommandPaletteDialog` called `SagerNet.reloadService()` instead of stopping the old service first, leaving a stale `VpnService` active.
  3. `TileService` lacked `requestSync()`, `onServiceDisconnected()`, `onBinderDied()`, and `connection.outdated` sync; `Widgets.snapshot()` trusted stale `DataStore.serviceState` when `DataStore.baseService == null`.
  4. `SagerConnection`, `VpnService`/`ProxyService`/`RootTunService` `onDestroy()`, `MainActivity.onBinderDied()`/`onResume()`, `ProfileRowHolder`, `DesktopMonitoringPanel`, and `RuntimeStatsFragment` retained active styling or stale telemetry after disconnect.
  5. Upstream `KillSwitch` can intentionally hold a blocking TUN when enabled without surfacing a clear UI state and one-tap disable.
- **Affected Components:** `ServiceNotification.kt`, `TrafficLooper.kt`, `ProxyInstance.kt`, `CoreForeground.kt`, `TileService.kt`, `Widgets.kt`, `SagerConnection.kt`, `BaseService.kt`, `VpnService.kt`, `ProxyService.kt`, `RootTunService.kt`, `SagerNet.kt`, `ISagerNetService.aidl`, `MainActivity.kt`, `ProfileRowHolder.kt`, `DesktopMonitoringPanel.kt`, `RuntimeStatsFragment.kt`, `DesktopMenuController.kt`, `CommandPaletteDialog.kt`.
- **Implemented Fix:** Added `ServiceNotification.NotificationGate`, `TrafficLooper.silenceNotifications()`, explicit notification cancellation, `TileService.resolveTileDisplay()` + `requestSync()`, `Widgets.resolveState()`, `MainActivity.switchServiceMode()` (`stopServiceAndWait()` before switching mode), binder-death/resume reconciliation, stopped-vs-running `ProfileRowHolder` indicators, `DesktopMonitoringPanel.onServiceStopped()`, `RuntimeStatsFragment` ping reset, and cross-process `isTrafficBlocked()` Kill Switch badge/disable action.
- **Regression Tests:** `DisconnectStateRegressionTest` (JVM) and `CoreServiceAndConnectivityTest.test03` notification-removal assertion.

---

## 19. Upstream Sync (`8b511421` / `e3bf8983`), Room v26 & Codebase Audit Fixes — v1.2.0

- **Upstream #194 update:** Adopted upstream `Custom.keepXrayClientListener()` / `xrayClientListenerIndex()` (dropping secondary/direct-only Xray listeners instead of patching routing rules); updated `SecurityAndRegressionTest`.
- **Room schema unification (v26):** Unified Throid v24 (`traffic_samples`) with upstream v24 (`resolve_route_only`) and v25 (`tls_fragment_method`, `gateway_mac_address_json`) using idempotent `PRAGMA table_info` checks and committed `26.json`.
- **Audit fixes:**
  - `TrafficHistoryFragment.confirmResetAll()` resets live counters via `ISagerNetService.resetTraffic` when running (with DB fallback) and clears `traffic_samples`.
  - `DesktopMonitoringPanel.refreshLogs()` preserves scroll position unless already near the bottom.
  - Replaced bare `.lowercase()` calls with `.lowercase(Locale.ROOT)` in `ConnectionsFragment`, `GroupSwitcherDialog`, and `CommandPaletteDialog`.
  - Replaced obsolete `ToolsFragment` / `nav_tools` with `BackupHostFragment` / `nav_backup` and updated `ProfileImports.showNewProfilePicker()` to read dynamically from `Protocols.ALL`.
  - Fixed stale upstream unit tests (`TestSettingsContractTest`, `ThrBackupTest`, `OfficialRoutePresetsTest`) and updated `androidTest` suites for `ICoreService.aidl` / `ProxyDao` API changes.
  - Fixed Android Lint errors caught during build: `RootTunService` `NetworkCapabilities.ownerUid` guarded on API 30 (`Build.VERSION_CODES.R`, fixing Android 10 crash), `BaseService.listenForActions()` migrated to `ContextCompat.registerReceiver(..., RECEIVER_EXPORTED)`, and `ServiceNotification.update()` explicit `SecurityException` handling.

---

## 20. UI & Visual Polish Audit Fixes — v1.2.0

- **Fixed-polarity Throne desktop themes:** Added `Theme.SagerNet.ThroneDarkBase` / `Theme.SagerNet.ThroneLightBase` (and dialog bases), `Widget.SagerNet.Button.ThroneQDark` / `ThroneBlackSoft`, and `?attr/thronePopupTheme`. Set explicit dark/light surface, text, control, and accent tokens on all 5 Throne theme pairs and removed dark `values-night/colors.xml` card overrides for `ThroneFlatGray`, `ThroneLightBlue`, and `ThroneSoftPink`.
- **System bar & toolbar contrast:** Guarded `Theme.applyAmoledOverlay()` from fixed-light Throne themes, added `Theme.isDarkTheme()` / `Theme.hasLightToolbar()`, made `ThemedActivity` resolve status/navigation bar contrast from overridable attributes (`?attr/throneToolbarBg` / `?attr/throneStatusBarBg` in `MainActivity`), switched `JsonEditorActivity` to `Theme.isDarkTheme()`, and updated `layout_route.xml` / `layout_group.xml` fast-scroll colors and `layout_runtime_stats.xml` button style.
- **No duplicate headers:** Added `ToolbarFragment.usesDesktopSubscreenBar`; `Settings`, `About`, `Backup`, and `Runtime Stats` hide their fragment app bar in `MainActivity` and show only the compact `desktop_subscreen_bar`, while action-toolbar screens show only their single app bar.
- **Group switcher & overflow math:** Hid `groupListButton` in desktop mode (avoiding duplicate button beside `btn_table_groups`), hid desktop-only table controls in picker mode, and fixed tab overflow width calculation to use `tabLayout.width`.
- **Cutout & bottom insets:** Applied `displayCutout()` horizontal insets across `MainActivity` desktop chrome and added optional `bottom` parameter to `applyListInsets()` so `MainActivity`-hosted fragments skip redundant nav-bar bottom padding above `desktop_status_bar`.
- **Color picker dialog:** Wrapped swatch grid in `ScrollView`, replaced white-only outline with contrast-aware outlining on dark/light surfaces, and highlighted the active theme swatch.
- **Localization, RTL, & charts:** Replaced hardcoded `← Servers`, `Route: Default ▾`, Settings sub-tabs, monitoring panel labels, and row drawer `Ping` with localized resources (en/fa/ru/zh-rCN) and RTL-mirrored `ic_desktop_back_14`; updated portrait menu button sizing, landscape/tablet ellipsis, status bar `/s` units, Live Graphs Tools menu entry, and dynamic chart legend placement.
- **Regression tests:** Added `ThemePolarityTest` (JVM).

---

## 21. Bypass Iran, Banking App VPN Detection, FakeDNS & Routing Audit — v1.2.2

- **Root Cause (Banking apps showing «وی‌پی‌ان‌تون رو خاموش کنید»):** Even when `Bypass Iran` (`geoip-ir`, `geosite-ir`) routed domestic traffic `direct` inside sing-box TUN, Android still exposed `NetworkCapabilities.TRANSPORT_VPN` on `tun0` to apps not excluded via `VpnService.Builder.addDisallowedApplication` (`tun.exclude_package`). Iranian banking and payment apps check `TRANSPORT_VPN` locally before opening any connection.
- **Additional Bugs Found:**
  1. `OfficialRoutePresets.ID_BYPASS_IRAN` omitted upstream `Bypass_Iran.json` LAN hostname rules (`domain_suffix`, `domain_regex`) and lacked an explicit separate `domain_suffix: ["ir"]` direct fallback for unlisted `.ir` domains or deferred rule-set starts.
  2. `ConfigGenerator.buildDnsSection()` emitted catch-all `query_type: ["A", "AAAA"] -> dns-fake` above `pre.dnsSites`, returning FakeIPs (`198.18.x.x`) for bypassed Iranian and LAN domains when FakeDNS was enabled.
  3. `ConfigGenerator.buildRawRouteSection()` hardcoded `Tags.TUN_IN` instead of `captureInbound` and omitted `excludedAppsRule()`.
  4. `RouteTester.buildRuleTestConfig()` omitted `bundledRuleSets = BundledRuleSets.install()`.
  5. `MainActivity.syncDesktopControls()`, `DesktopMenuController`, and `DesktopMonitoringPanel.refreshRuntime()` read `RouteManager.current()` instead of the selected profile's effective group route (`RouteManager.routeFor(groupId)`), falsely displayed `MODE_ROOT` as Local Proxy, and lacked a snackbar action to clear group route overrides.
  6. `VpnConsentTest.kt:56` hardcoded `beforeCount = 0` instead of reading `SagerDatabase.proxyDao.getByGroup(group.id).size`.
  7. `.github/workflows/{ci,release}.yml` and `buildScript/fetch_rulesets.sh` used `curl --retry 3` without `--retry-all-errors` or mirror/`git clone` fallbacks on transient GitHub HTTP 503s.
- **Implemented Fix:** Added `IranianAppPackages`, `SettingsRegistry.BYPASS_IRAN_APPS` (default `true`, safe `blockExcludedApps = false` when auto-enabled), `SettingsMapper.effectivePerApp()`, `KillSwitch` sync, UI toggles/menu action (`AppManagerActivity`, `DesktopMenuController`, `settings_routing.xml`), separate `.ir` suffix + LAN hostname rules and legacy 3-rule upgrade in `OfficialRoutePresets`, per-entry FakeDNS ordering in `ConfigGenerator`, raw route parity, `RouteTester` bundled rule-sets, effective route & `Root TUN` sync, `VpnConsentTest` fix + Bypass Iran emulator assertions, and 503 retry/fallback hardening.
- **Regression Tests:** Updated `OfficialRoutePresetsTest` and added `BypassIranAndRoutingAuditTest` (JVM) plus `CoreServiceAndConnectivityTest` emulator assertions for `shaparak.ir`, unlisted `.ir`, and `185.143.233.1`.

---

## 22. Converted Settings & Desktop-to-Android Controls Audit — v1.2.3

- **Bugs Found & Fixed:**
  1. `renown_tunnel_health_monitor` and `renown_tunnel_health_interval` were missing from `SettingsRegistry`, lacked numeric range validation (`30..600s`), and did not offer a reload banner on change.
  2. `DesktopMenuController` Program menu actions missed Android side-effects: `Auto-connect` skipped `BootReceiver.enabled`, `Allow LAN` wrote IPv4-only `"0.0.0.0"` instead of dual-stack `"::"` and stayed enabled when mixed inbound was disabled, and `Kill Switch` skipped Root cleanup / `networkActionsChanged()` / `enableTunRouting` reload.
  3. `MainActivity.cbWarpMode` and `DesktopMenuController` Exit-through menu skipped `WarpClient.isGenerated()` warning/link and immediate reload for active services; extracted `MainActivity.setWarpExitEnabled()`.
  4. `MainActivity.switchServiceMode()` skipped `SettingChecks.portConflict()`, `RootExtras.syncVpnServiceComponent()`, and Root cleanup when leaving Root mode.
  5. `MainActivity.onPreferenceDataStoreChanged()` did not refresh the status bar when `disable_mixed_inbound`, `inbound_socks_port`, or `inbound_address` changed.
  6. `SettingsFragment` always showed the `Root` sub-tab even without Root and hardcoded `mapFragmentToTabs()` indices; `RoutingSettingsFragment` hid group route overrides.
  7. `Theme.applyAmoledOverlay()` required `usingNightMode()` even on fixed-dark Throne themes (`Throne QDark`, `Throne BlackSoft`), and `AppearanceSettingsFragment` kept Night Mode / AMOLED switches enabled when inapplicable.
  8. `ConfigurationFragment.alwaysShowAddress` and `GroupFragment.compactCards` were `lazy`-cached; `ProfileRowHolder` ignored `alwaysShowAddress` when the Address column was hidden.
  9. `CoreApiClient` hardcoded `127.0.0.1` instead of respecting custom `core_box_clash_listen_addr`.
- **Additional Enhancement:** Added **Bypass Iran** toggle and **Per-App VPN Bypass** actions to `CommandPaletteDialog`.
- **Regression Tests:** Added `SettingsAuditRegressionTest`, expanded `ThemePolarityTest` and `CoreApiClientTest`.

---

## 23. Half-Dead / Zombie VPN Tunnel Recovery Audit — v1.2.4

- **Root Causes (VPN icon stays visible and app shows `Connected`, yet internet stops working until manual disconnect/reconnect):**
  1. `BaseService.preInit()` returned early and dropped `SagerNet.underlyingNetwork` / `VpnService.updateUnderlyingNetwork()` updates whenever `getLinkProperties(network)` was briefly `null` during Wi-Fi ↔ cellular transitions.
  2. `NativeInterface.checkDefaultInterfaceUpdate()` skipped `box.resetNetwork()` when local IP addresses were replaced on the same interface/network (DHCP, CGNAT, roaming) and never cleared `lastResetNetwork` in `clearInterface()`, suppressing resets when the same `Network` handle returned after loss.
  3. `BaseService` only reacted to Deep Doze (`ACTION_DEVICE_IDLE_MODE_CHANGED`), ignoring Light Doze (`ACTION_DEVICE_LIGHT_IDLE_MODE_CHANGED`), delayed Deep Doze exits on OEM ROMs (MIUI/HyperOS), and screen wake (`ACTION_SCREEN_ON` / `ACTION_USER_PRESENT`).
  4. `TunnelHealthMonitor` defaulted to `false` in `SettingsRegistry`, probed and burned its 15-minute `ReconnectBudget` while completely offline, did not skip Deep-Doze-paused boxes, and waited a full interval after `resetNetwork()` before escalating a still-dead tunnel.
- **Implemented Fix:** Marked `SagerNet.underlyingNetwork` `@Volatile`, extracted pure Kotlin `NetworkChangePolicy` and `PowerWakePolicy`, added off-thread bounded retry + loss-aware health check triggering in `BaseService.preInit()`, wired Light Doze & screen-wake receivers in `BaseService`, updated `NativeInterface` to sync `underlyingNetwork` and reset on invalidated IPs / post-loss regain, and upgraded `TunnelHealthMonitor` (default `true`, offline-aware, pause-aware, 4s confirm & interactive post-reset verification probe).
- **Regression Tests:** Added `NetworkChangePolicyTest` and `PowerWakePolicyTest`, expanded `TunnelHealthBackoffTest`, and updated `SettingsAuditRegressionTest`.

---

## 24. Daily Startup Update Popup, In-App GitHub Updater UI, Changelog Parsing & Permanent Release Signing — v1.2.5

- **Root Causes:**
  1. Updating `v1.2.3` → `v1.2.4` failed on HyperOS with **App not installed as package appears to be invalid** because no release signing secrets were configured in `lvlahti/Throid`; CI fell back to `assembleOssDebug` with a random ephemeral `debug.keystore` on every run (`v1.2.3` cert `a2bd8dbf...` ≠ `v1.2.4` cert `b48b8503...`) and omitted `renown-update.json`.
  2. Automatic daily update checking defaulted to `false` and only posted a background notification instead of showing a foreground startup popup with a strict per-version **Don't show again for this version** checkbox.
  3. The existing in-app GitHub updater (`UpdateActivity`) was only reachable inside `About`, missing from the `Program` menu, `Settings → Basic → General → Updates`, and `Command Palette`.
  4. `ReleaseNotes.select()` only matched `#### <version>` headings and returned empty release notes for Throid's Keep-a-Changelog `## [x.y.z] - YYYY-MM-DD` headings; several localized `update_*` strings still said `Throne`.
- **Implemented Fix:** Added pure `UpdatePromptPolicy` (24h cadence + strict per-version skip), defaulted `UPDATE_CHECK_AUTO` to `true`, added `UPDATE_SKIPPED_TAG` / `UPDATE_LAST_CHECK_AT`, wired `UpdateManager.checkOnStartup()` in `MainActivity`, added `MaterialCheckBox` (`dont_show_again`) and `No` / `Update` actions to `UpdateActivity` / `layout_update.xml`, added prominent `Check for updates` entry points in `DesktopMenuController`, `settings_general.xml` / `GeneralSettingsScreens.kt`, and `CommandPaletteDialog`, fixed `ReleaseNotes.select()`, updated localized strings (en/fa/ru/zh-rCN), enabled V1+V2+V3 signing in `Helpers.kt`, and configured permanent RSA-4096 PKCS12 release signing + `UPDATE_SIGNER_SHA256` secrets in GitHub Actions.
- **Regression Tests:** Added `UpdatePromptPolicyTest`, expanded `ReleaseNotesTest` and `SettingsAuditRegressionTest`.


