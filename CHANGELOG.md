# Changelog

All notable changes to **Throid** are documented in this file.

## [1.2.5] - 2026-12-30

### Added — Daily Startup Update Popup, In-App GitHub Updater & Permanent Release Signing
- **Daily startup update check & popup (`UpdatePromptPolicy`, `UpdateManager`, `UpdateActivity`):** Defaults `updateCheckAuto` to `true`, checks GitHub once per day on app launch (without advancing `updateLastCheckAt` when offline), and displays an interactive popup when a newer version is available with **Update**, **No**, and a **Don't show again for this version** checkbox. Skipping applies strictly to that single release (`versionCode` / normalized tag), so any future newer release prompts automatically again.
- **Prominent Check for updates entry points:** Added direct **Check for updates** (`بررسی به‌روزرسانی‌ها`) triggers to the `Program` menu (`DesktopMenuController`), `Settings → Basic → General → Updates` (`settings_general.xml` + `GeneralSettingsFragment`, showing the current version), and `Command Palette` (`CommandPaletteDialog`), in addition to `About`.
- **Keep-a-Changelog release notes & branding:** Updated `ReleaseNotes.select()` to parse `## [x.y.z] - YYYY-MM-DD` headings alongside legacy `#### x.y.z` headings and replaced leftover `Throne` mentions in `update_*` translations (fa/ru/zh-rCN) with `Throid`.
- **Permanent Release APK signing (V1+V2+V3) & `renown-update.json`:** Configured permanent RSA-4096 PKCS12 release keystore secrets in GitHub Actions and enabled V1+V2+V3 signing in `buildSrc/src/main/kotlin/Helpers.kt` so `Throid Release` builds signed Release APKs (`com.lvlahti.renown`) and publishes `renown-update.json` for seamless verified in-app updates directly from GitHub without signature-mismatch / invalid-package errors.

## [1.2.4] - 2026-12-30

### Fixed — Half-Dead / Zombie VPN Tunnel Recovery
- **Reliable `underlyingNetwork` handoff (`BaseService.preInit()`):** Stopped silently dropping `DefaultNetworkListener` updates when `ConnectivityManager.getLinkProperties(network)` is briefly `null` during Wi-Fi ↔ cellular switches. Added off-thread bounded retry (8 attempts, cancelled atomically on newer events or loss), deduplicated `SagerNet.underlyingNetwork` (`@Volatile`) updates, immediate `VpnService.updateUnderlyingNetwork()` sync, and a health check trigger strictly when recovering from actual network loss while connected.
- **IP-change reset & loss-aware deduplication (`NativeInterface` + `NetworkChangePolicy`):** Added pure Kotlin `NetworkChangePolicy` so DHCP/CGNAT/roaming IP replacements (or addressless interfaces acquiring an IP) trigger `box.resetNetwork()` and a health check even on the same `Network`/interface, while adding an IPv6 privacy address alongside existing addresses updates the core without killing active sockets. Cleared the reset deduplication key on network loss so regaining the exact same `Network` handle resets stale sockets cleanly.
- **Light Doze & screen-wake recovery (`BaseService` + `PowerWakePolicy`):** Added pure Kotlin `PowerWakePolicy` and registered `ACTION_DEVICE_LIGHT_IDLE_MODE_CHANGED` (API 33+), `ACTION_SCREEN_OFF`, `ACTION_SCREEN_ON`, and `ACTION_USER_PRESENT`. Rescues boxes left paused if Deep Doze exit broadcasts are delayed on OEM ROMs (MIUI/HyperOS), defers Light Doze reset past screen-off maintenance windows until the user wakes the screen, and probes without blind resets after ≥15s screen sleep (with cooldown coalescing).
- **Offline-aware, default-on `TunnelHealthMonitor`:** Defaulted `renown_tunnel_health_monitor` to `true` in `SettingsRegistry`, lowered `CONFIRM_RETRY_MS` to 4s and probe timeout cap to 6s, skipped probes while offline (`hasUnderlyingNetwork() == false`) or Deep-Doze-paused without burning `ReconnectBudget`, and added a fast 4s interactive post-reset verification probe that escalates dead tunnels directly to a bounded full reconnect.

## [1.2.3] - 2026-12-30

### Fixed — Converted Settings & Desktop-to-Android Controls Audit
- **Registered & validated `TunnelHealthMonitor` settings:** Added `TUNNEL_HEALTH_MONITOR` and `TUNNEL_HEALTH_INTERVAL` (`30..600s`, `reload = true`) to `SettingsRegistry` and `DataStore`, wired numeric range validation and `Ns` summary formatting in `GeneralSettingsFragment`, and cleaned up redundant `app:defaultValue` / `useSimpleSummaryProvider` XML attributes.
- **Desktop Menu & `MainActivity` parity:**
  - `Program → Auto-connect` now syncs `BootReceiver.enabled`.
  - `Program → Allow LAN` now uses `DataStore.allowLanAccess`, dual-stack `SettingsRegistry.LAN_ADDRESS` (`"::"`), and disables itself when the mixed inbound is disabled.
  - `Program → Kill Switch` now matches `GeneralSettingsFragment` (Root cleanup when stopped, `networkActionsChanged()`, and reload prompt when `enableTunRouting` is on).
  - `Routing → Exit through` and the WARP checkbox now share `MainActivity.setWarpExitEnabled()`, warning when WARP is not registered (with a direct Settings link) and reloading active services cleanly.
  - `MainActivity.switchServiceMode()` now checks `SettingChecks.portConflict()`, syncs `RootExtras.syncVpnServiceComponent()`, and cleans up Root rules when leaving Root mode.
  - `MainActivity.onPreferenceDataStoreChanged()` now updates the bottom status bar when `disable_mixed_inbound`, `inbound_socks_port`, or `inbound_address` changes.
- **Settings workstation navigation & route override clarity:** `SettingsFragment` now hides the `Root` sub-tab when Root does not apply and derives `mapFragmentToTabs()` dynamically (fixing off-by-one/missing mappings for `Backup` / `All Settings`); `RoutingSettingsFragment` shows both global and group-override route names when they differ.
- **Theme, Night Mode & AMOLED interactions:** Added pure `Theme.supportsNightMode()`, `supportsAmoledOverlay()`, and `shouldApplyAmoledOverlay()` helpers; fixed AMOLED Black applying on fixed-dark Throne themes (`Throne QDark` / `Throne BlackSoft`) even during daytime, and disabled inapplicable Night Mode / AMOLED controls in `AppearanceSettingsFragment`.
- **Dynamic Appearance preferences:** Changed `ConfigurationFragment.alwaysShowAddress` and `GroupFragment.compactCards` from `lazy` to dynamic getters, and displayed `host` next to the profile name in `ProfileRowHolder` when `alwaysShowAddress` is enabled and the Address column is hidden (without modifying table column widths).
- **Custom Clash API listen host (`CoreApiClient`):** Added `resolveConnectHost()` so non-default `core_box_clash_listen_addr` values (including IPv6 loopback) are honored instead of hardcoding `127.0.0.1`.
- **Command Palette:** Added quick actions for **Bypass Iran** toggle and **Per-App VPN Bypass**.

## [1.2.2] - 2026-12-30

### Fixed — Bypass Iran, Banking App VPN Detection & Routing Audit
- **Auto-exclude Iranian banking & domestic apps from Android VPN (`IranianAppPackages`):** Added curated Iranian banking, payment/wallet, telecom, e-gov, and domestic app detection (plus safe `ir.*` and bank SDK prefixes, never excluding browsers, VPNs, or Throid itself). When **Bypass Iran** is active and `bypass_iran_apps` is enabled (default `true`), installed matching apps are passed to `tun.exclude_package` / `VpnService.Builder.addDisallowedApplication` and mirrored in `KillSwitch` so banking apps no longer see `TRANSPORT_VPN` and refuse to open. Auto-bypass sets `blockExcludedApps = false` when user manual per-app mode is off to avoid dropping unidentified sockets on OEM Android 10+ ROMs.
- **Per-App VPN UI & Settings:** Added `bypass_iran_apps` toggle in Routing Settings and the Desktop Routing menu, a `Per-App VPN Bypass…` shortcut in the Routing menu, and a **Select Iranian & banking apps** action in `AppManagerActivity`.
- **Hardened `Bypass Iran` preset (`OfficialRoutePresets`):** Matched upstream `Bypass_Iran.json` private LAN `domain_suffix` and `domain_regex` rules, and added a separate explicit `domain_suffix: ["ir"]` direct rule (keeping `Bypass Iran (geoip-ir, geosite-ir)` intact and separate so `geoip-ir` IP-literal matching is unaffected). Unmodified legacy 3-rule saved `Bypass Iran` profiles upgrade automatically on activation.
- **FakeDNS + Direct DNS ordering (`ConfigGenerator`):** Moved the catch-all FakeIP rule (`A`/`AAAA -> dns-fake`) below direct DNS rules (`geosite-ir`, `.ir`, private LAN) so bypassed Iranian/LAN domains resolve real ISP IPs instead of FakeIPs (`198.18.x.x`), while preserving FakeIP for non-direct rules placed above direct rules.
- **Raw route parity & `RouteTester`:** Updated `ConfigGenerator.buildRawRouteSection()` to use `captureInbound` (supporting Root TPROXY) and emit `excludedAppsRule()`; updated `RouteTester` to install `BundledRuleSets` so offline route tests use local `geoip-ir`/`geosite-ir` sets.
- **UI Route & Mode Sync:** Synced `MainActivity`, `DesktopMenuController`, and `DesktopMonitoringPanel` to read the selected profile's effective group route (`RouteManager.routeFor(groupId)`), fixed `MODE_ROOT` displaying as Local Proxy (`Root TUN`), and added a **Use global route** snackbar action when a group keeps its own route override.
- **CI & Release Reliability:** Fixed `VpnConsentTest` reading stale hardcoded `beforeCount = 0`; added emulator `testRoute` assertions for `shaparak.ir`, unlisted `.ir` domains, and Iranian IP `185.143.233.1`; hardened `fetch_rulesets.sh`, `ci.yml`, and `release.yml` with `--retry 6 --retry-delay 5 --retry-all-errors`, jsDelivr mirror fallback, and `git clone --depth 1` fallbacks for transient GitHub HTTP 503s.

## [1.2.1] - 2026-12-26

### Fixed — `:bg` Startup Crash on Connect
- Fixed a `NullPointerException` in `ServiceNotification` (`:bg` process crash on connect leading to Android `process is bad`) caused by declaring `gate` (`NotificationGate`) below the `init` block that runs `show()` immediately via `Dispatchers.Main.immediate`.

## [1.2.0] - 2026-12-26

### Changed — Upstream Sync (`ThroneForAndroid` v2.1.2+HEAD & `ThroneCore` `e3bf8983`)
- Synced 48 upstream commits from `throneproj/ThroneForAndroid` (`031a0ab7` → `8b511421`) and updated pinned `throneproj/Throne` core to `e3bf89835c5a3a95b21aa8b72981c7d2f7a45323` (`sing-box v1.15.0-beta.5` / `throneproj/sing-box v1.11.16-0.20261224121630-2cfd02932e41`, `throneproj/xray-core v1.251015.1-0.20261223140228-6347fce92e09`, Go `1.27.5`).
- Added upstream protocols & features while preserving Throid's desktop chrome, monitoring panel, 5 themes, raw routes, and security hardening: **IKEv2**, **SSTP**, **MASQUE IP**, **DNSTT**, **MasterDNS**, **Direct**, **Kill Switch**, **Actions by Network**, **Root TUN / TPROXY**, **IP Lists**, `BackupHostFragment`, dynamic `Protocols.ALL` picker in `ProfileImports`, and LAN address display in status bar (#214).
- Unified Room database schema at **v26** (`traffic_samples`, `resolve_route_only`, `tls_fragment_method`, `gateway_mac_address_json`) with idempotent `PRAGMA table_info` migrations (`MIGRATION_23_24`, `MIGRATION_24_25`, `MIGRATION_25_26`) and committed `26.json`.
- Updated `ConfigGenerator.buildRawRouteSection()` to use upstream `pre.dnsSites` and remote rule-set `http_clients`.
- Upgraded SnakeYAML to `2.7` (`ClashYaml` `loaderOptions()` + streaming nesting depth guard), adopted upstream #194 `Custom.keepXrayClientListener()` / `xrayClientListenerIndex()`, and kept both `CrashReportStore` and `CoreLog` fatal crash files in `LogExport`.
- Updated `.github/workflows/{ci,release}.yml` to Go `1.27.5`, `script/go_core.sh` tag sourcing/hashing, and built-in preset rule-set fetching (`buildScript/fetch_rulesets.sh`).

### Fixed — Disconnect Icon & Active-State Desynchronization
- Added `ServiceNotification.NotificationGate` synchronizing `show()`/`update()`/`destroy()`, removed stale notifications via `stopForeground(STOP_FOREGROUND_REMOVE)` + `NotificationManagerCompat.cancel(notificationId)`, and restored `listenPostSpeed` lifecycle sync.
- Added `TrafficLooper.silenceNotifications()` invoked first in `ProxyInstance.close()` and gated speed/notification/widget broadcasts on `!stopping && data.state == Connected`.
- Hardened `CoreForeground.detach()` to cancel `NOTIFICATION_ID` when holders become empty and removed `onTimeout()`.
- Added `TileService.resolveTileDisplay()`, `TileService.requestSync()`, `onServiceDisconnected()`, `onBinderDied()`, in-process `:bg` sync, `connection.outdated` check, and Kill Switch unavailable state.
- Added `Widgets.resolveState()` so home-screen widgets always render `Stopped` when `DataStore.baseService == null`.
- Reset `DataStore.serviceState = Idle` on `SagerConnection` disconnect/death in main process and guarded `VpnService`/`ProxyService`/`RootTunService` `onDestroy()` cleanup with reference checks and tile/widget sync.
- Added `MainActivity.switchServiceMode()` to call `stopServiceAndWait()` before switching VPN/Proxy mode (preventing zombie `VpnService`), reset state in `onBinderDied()`, reconciled live state in `onResume()`, and surfaced paused-by-network & Kill Switch blocking status (with one-tap disable).
- Updated `ProfileRowHolder` so `throneRunningMark`, bold name, left indicator, and `throneRunningRow` apply strictly when `started == true`; added `DesktopMonitoringPanel.onServiceStopped()` and reset `RuntimeStatsFragment.lastLatencyText` when disconnected.

### Fixed — Codebase Audit
- `TrafficHistoryFragment.confirmResetAll()` resets live traffic counters via `ISagerNetService.resetTraffic` when running (with DB fallback) and clears `traffic_samples`.
- `DesktopMonitoringPanel.refreshLogs()` only auto-scrolls if already at the bottom.
- Normalized `.lowercase(Locale.ROOT)` in `ConnectionsFragment`, `GroupSwitcherDialog`, and `CommandPaletteDialog`.
- Updated `CommandPaletteDialog` to use `switchServiceMode()`, `startSelectedProfile()`, `R.id.nav_backup`, and `simple_list_item_1`.
- Replaced obsolete `ToolsFragment` / `nav_tools` references with `BackupHostFragment` / `nav_backup` and exposed `NetworkActionsFragment`, `RootSettingsFragment`, and `IpListsActivity` in Desktop Settings.

### Fixed — UI & Visual Polish Audit
- Gave all 5 Throne desktop themes fixed Material polarity bases (`Theme.SagerNet.ThroneDarkBase` / `Theme.SagerNet.ThroneLightBase` + dialog bases), high-contrast dark theme button/accent tokens (`Widget.SagerNet.Button.ThroneQDark`, `Widget.SagerNet.Button.ThroneBlackSoft`), matching overflow popup themes (`?attr/thronePopupTheme`), and removed dark night-mode card overrides for fixed-light themes (`ThroneFlatGray`, `ThroneLightBlue`, `ThroneSoftPink`).
- Guarded AMOLED overlay from overriding fixed-light Throne themes, updated `ThemedActivity` / `MainActivity` to derive status bar and navigation bar icon contrast from `?attr/throneToolbarBg` / `?attr/throneStatusBarBg`, added `Theme.hasLightToolbar()` for toolbar tinting, and switched `JsonEditorActivity` to `Theme.isDarkTheme()`.
- Switched `layout_route.xml` / `layout_group.xml` fast-scroll thumb colors to `?attr/throneRunningMark` / `?attr/throneBorder` and `layout_runtime_stats.xml` button style to `?attr/materialButtonOutlinedStyle`.
- Eliminated duplicate headers/back buttons inside `MainActivity` via `ToolbarFragment.usesDesktopSubscreenBar` (`Settings`, `About`, `Backup`, `Runtime Stats` use the compact subscreen bar; toolbar-action screens keep their single app bar).
- Removed the duplicate group list overflow button beside `btn_table_groups` in desktop mode, hid desktop-only table buttons in profile-picker mode, and fixed tab overflow width calculation to measure `tabLayout.width`.
- Added display-cutout (`displayCutout()`) horizontal insets across `MainActivity` desktop chrome and avoided double bottom inset padding inside `MainActivity`-hosted fragments via `applyListInsets(bottom = activity !is MainActivity)`.
- Wrapped `ColorPickerPreference` swatch grid in a `ScrollView`, replaced white-only outlines with contrast-aware outlines on dark/light surfaces, and highlighted the active theme swatch.
- Localized desktop Settings sub-tabs, monitoring panel labels, row drawer `Ping`, and `Back to Servers` button with RTL-mirrored `ic_desktop_back_14`; made portrait top-bar menu buttons `wrap_content`, added ellipsis/padding on landscape/tablet menu buttons, added `/s` throughput units to status bar speeds, added Live Graphs to the Tools menu, and measured chart legends dynamically to avoid colliding with peak labels.
- Fixed upstream stale unit tests (`TestSettingsContractTest`, `ThrBackupTest`, `OfficialRoutePresetsTest`) and added `DisconnectStateRegressionTest`.

## [1.1.2] - 2026-12-10

- Use the renamed GitHub repository `lvlahti/Throid` for update checks, release notes, About and Help links, and source attribution.
- Preserve the existing application ID, signing compatibility requirements, updater manifest filename, and stored configuration.
- Check that tracked source and documentation do not refer to the obsolete repository slug in CI.

## [1.1.1] - 2026-12-10

- Rebrand the application and APKs to Throid; verify packaged and installed launcher labels.
- Fix the Connections API crash and crash-report restart loop; harden monitoring, reconnection, traffic history and OTP handling.
- Pass unit tests, Android Lint, APK checks and emulator instrumentation.

## [1.1.0] - 2026-12-09

Major **Throne Desktop UI Overhaul, Green Throid Branding, Bypass Iran & Stability Update** (`VERSION_CODE=110`).

### Added — Throne Desktop UI Overhaul (Portrait, Landscape, Tablet & Persian RTL)
- **Desktop Top Bar & 5-Menu Hierarchy** (`DesktopMenuController`, `layout_main.xml`, `layout-land/layout_main.xml`, `layout-sw600dp/layout_main.xml`): Replaced the Material FAB + hidden-drawer primary navigation with Throne Desktop's recognizable **Program**, **Settings**, **Groups**, **Routing**, and **Tools** dropdown menus alongside a compact square mode-ring **Start/Stop** button (`DesktopStartStopButton`).
- **Compact Desktop Controls**: Direct top-bar toggles for **Tun mode**, **Local proxy**, **1-tap Bypass Iran**, **Routing profile picker**, **WARP**, and **AdBlock**.
- **Responsive Multi-Column Server Table** (`ServerTableConfig`, `ProfileRowHolder`, `layout_profile.xml`, `layout_profile_compact.xml`, `layout_profile_list.xml`): Synchronized horizontal scrolling, sticky clickable sortable column headers (`Type`, `Name`, `Address`, `Port`, `Latency`, `Exit IP`, `Speed`, `Traffic`, `Status`), configurable column visibility & compact row density, inline Funnel filter bar, alternating row shading, active `✓` row highlight, pinned row tint, multi-select, long-press context menu, and expandable inline row detail drawer.
- **Integrated Collapsible & Resizable Monitoring Panel** (`DesktopMonitoringPanel`, `layout_monitoring_panel.xml`, `LiveSpeedChartView`, `TimeSeriesChartView`): Docked lower diagnostic workstation with drag splitter handle and instant tabs for **Logs**, **Connections**, **Traffic Graph**, **Runtime Stats**, and **Traffic History** — usable without leaving the server table.
- **Desktop Settings Workstation** (`SettingsFragment`, `layout_settings_desktop.xml`, `layout-sw600dp/layout_settings_desktop.xml`, `layout_preference_category.xml`): Reorganized all settings to mirror Throne Desktop's 5 dialogs (**Basic Settings**, **Routing Settings**, **Tun Settings**, **Preset Settings**, **Integration**) with sub-tabs, Qt `QGroupBox`-style category headers, and a tablet two-pane rail.
- **Desktop Status Bar** (`layout_desktop_statusbar.xml`): Shows running profile, inbound `host:port`, live Proxy/Direct upload & download speeds, and tap-to-ping.
- **Full Persian (`fa`) RTL localization** for all desktop menus, columns, controls, monitoring tabs, and settings labels.

### Added — Official Routing Presets & One-Tap Bypass Iran
- **Zero-Setup Official Routing Presets** (`OfficialRoutePresets`): Built-in offline support for all 8 official `throneproj/routeprofiles` presets — **Default**, **Bypass Iran**, **Bypass China**, **Bypass Russia**, **Proxy China Blocked**, **Proxy Russia Blocked**, **Proxy Antizapret**, and **Proxy Refilter** — preserving exact upstream rule-sets and rule order (`hijack-dns`, `ip_is_private -> direct`, `geoip-ir` / `geosite-ir -> direct`).
- **Prominent 1-Tap Bypass Iran Control**: Directly on the main top bar and in the Routing menu with clear active visual state; activates immediately without manual download or setup.
- **Raw Desktop Routing Validation & Zero Silent Fallback** (`RawRouteValidator`, `ConfigGenerator.buildRawRouteSection`, `RouteManager`): Compatible Throne Desktop raw JSON routing profiles now compile and execute directly on Android sing-box; profiles using desktop-only fields (`process_path`, `tls_spoof`, `preferred_by`, local rule-sets) fail explicitly with clear diagnostics and require explicit user confirmation before switching to Default.

### Changed — Green Throid logo

- Updated the launcher, adaptive, round, themed, splash, About, TV, notification, and Quick Settings artwork. The README uses the same green crown.

### Fixed — Android VPN consent and service startup

- Connect opens the Android VPN consent screen from the active app. Denial leaves Tun mode selected and a subsequent tap can request consent again.
- Service startup failures and device restrictions now have distinct messages. Cold core binding uses the resumed activity and preserves coroutine cancellation.
- VPN profiles using a bare Direct outbound start with a valid DNS configuration.
- The monitoring panel reserves room for profile rows in short landscape windows. The table applies display cutout insets to the shared header and row viewport, removes legacy 80dp FAB bottom padding so scrolled-to-bottom landscape lists remain readable, and avoids double-applying bottom navigation bar insets inside `MainActivity`.

### Fixed — Security, Reliability & Real Time-Series History
- **Android Keystore AES-256-GCM Encrypted OTP Storage** (`OtpStore`): Migrated OTP secrets from plaintext `renown_otp.json` to hardware-backed Keystore AES-256-GCM (`renown_otp.enc`) with OS `FileChannel.lock()` cross-process safety and automatic verified migration + zero-wipe deletion of legacy plaintext files.
- **Power-Aware Background Tunnel Health Monitor** (`TunnelHealthMonitor`, `BaseService`): Removed the screen-off blind skip; uses adaptive background cadence (3× base interval, 180s–300s), escalating soft `resetNetwork()` → `FULL_RECONNECT` with a sliding-window circuit breaker (max 3 reconnects / 15m), immediate Doze-wake probe trigger, and proper `CoroutineScope` cancellation.
- **Real Persistent Time-Series Traffic History** (`TrafficSampleEntity`, Room DB v24 `MIGRATION_23_24`, `TrafficLooper`, `TrafficHistoryFragment`): Records genuine 5-minute bucketed Proxy/Direct traffic deltas (`traffic_samples`) with 30-day pruning, clearly separating time-series charts (`1H`, `24H`, `7D`, `30D`) from lifetime cumulative counters.
- **Theme & Lifecycle Fixes**: Fixed light-mode background override on `Theme.SagerNet.ThroneQDark` and `Theme.SagerNet.ThroneBlackSoft`; cancelled `ProxyInstance.looperScope` on `close()`; guarded `VpnService.onDestroy()` against clearing a newer service instance.

### Removed — Repository Cleanup
- Removed 12 obsolete legacy UI & branding files (`ServiceButton.kt`, `FabProgressBehavior.kt`, `StatsBar.kt`, `layout_stats_bar_content.xml`, `layout-land/layout_stats_bar_content.xml`, `stats_bar_menu.xml`, `main_drawer_menu.xml`, `fab_focus_ring.xml`, `ic_renown_foreground.xml`, `ic_renown_monochrome.xml`, `ic_throne_tile.xml`, `ic_qu_shadowsocks_foreground.xml`).

### Added — Verification & CI
- Expanded JVM unit/security/routing/table/binding tests to **63 tests** (`CoreServiceBindPolicyTest`, `OfficialRoutePresetsTest`, `OtpStoreEncryptionTest`, `TrafficTimeSeriesTest`, `ServerTableConfigTest`, expanded `TunnelHealthBackoffTest`).
- Added 4 Android 14 KVM emulator instrumentation suites in GitHub Actions (`ci.yml`): `VpnConsentTest` (denial, retry, accept, live VPN tunnel, disconnect, reconnect, pre/post-consent imports), `CoreServiceAndConnectivityTest` (cold CoreService bind, config import, real HTTP CONNECT traffic, Bypass Iran `sing-box` route evaluation, VpnService AIDL), `ServerTableLayoutTest` (12-profile vertical layout, header/cell alignment, compact/normal modes, portrait/landscape bottom scroll, monitoring panel collapse/expand), and `RenownScreenshotTest` (desktop UI, Bypass Iran 1-tap, Keystore OTP, and authentic screenshots).

## [1.0.0] - 2026-12-09

Initial production-ready release of **Throid**, an independent GPL-3.0 Android port of **Throne Desktop** built on the native Android & `ThroneCore` foundation of **Throne for Android** (`031a0ab7`) and **Throne Desktop** (`44e16c06`).

### Added — Independent Identity & Throne Desktop UI/UX
- Independent package identity `com.lvlahti.renown`, original app branding, and dual deep-link support (`renown://` and `throne://`).
- Original Throid royal crown-shield adaptive icon, monochrome themed icon, notification/Quick Settings tile icon, TV banner, and splash screen.
- All 5 authentic Throne Desktop themes (**QDarkStyle Dark Slate** default, **BlackSoft**, **FlatGray**, **LightBlue**, **SoftPink**) alongside system Day/Night, AMOLED overlay, and Monet dynamic color.
- Mode-colored status ring on `ServiceButton` matching Throne Desktop's `StartStopButton` (VPN Crimson, Proxy Blue, Connecting Amber, Idle Royal Gold).
- Home screen Throne Desktop Quick-Control Strip: 1-tap VPN/Proxy mode toggle, Routing Profile switcher, Exit-Through (Direct/WARP) chip, AdBlock toggle, searchable Quick Group Switcher (solving upstream #191), and Command Palette trigger.

### Added — Throne Desktop Feature Parity
- **Native Active Connections Viewer** (`ConnectionsFragment` + `CoreApiClient`) querying the local loopback sing-box/Clash API with real-time filtering, numeric IPv4/IPv6 sorting (fixing Desktop #2240), connection inspection, and close/close-all actions.
- **Native Runtime Stats Screen** (`RuntimeStatsFragment`) displaying live profile/group/mode/uptime, routing/WARP exit state, Proxy & Direct speeds, Core CPU & RAM, active connection count, DB size, and protection status.
- **Traffic History Statistics** (`TrafficHistoryFragment`) supporting per-profile and per-group traffic totals (Desktop #2221), proportional usage bars, quick stats enable/disable switch (Android #189), and counter reset.
- **Built-in OTP Manager** (`OtpManagerFragment`, `TotpGenerator`, `OtpStore`) implementing RFC 6238 TOTP & RFC 4226 HOTP, `otpauth://` URI import, 1-tap copy, and automatic `{{otp:Name}}` placeholder expansion in OpenVPN/OpenConnect MFA prompts (`VpnAuthRuntime`).
- **Command Palette** (`CommandPaletteDialog`) providing instant multi-token fuzzy search across profiles, groups, quick actions, and navigation screens.
- **Automatic VPN Tunnel Health Monitor** (`TunnelHealthMonitor`) implementing upstream Android #184 with screen-on gating and bounded exponential backoff recovery.
- Universal APK generation alongside `arm64-v8a`, `armeabi-v7a`, and `x86_64` ABI-split APKs.

### Fixed — Security, Reliability & Upstream Bugs
- **Huawei / Android 15 FGS crash (PR #195 / #187)**: Changed `CoreService` foreground service type from `dataSync` to `specialUse` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE=core`.
- **Xray Custom Full Config `"throne-bridge"` hijack (Issue #194)**: Prevented `Custom.routeXrayListenerRulesViaBridge` from injecting `"throne-bridge"` into unconditional direct-only listener rules when proxy/balancer rules exist.
- **Cloud Backup Secret Exposure**: Set `android:allowBackup="false"` and excluded `sager_net.db` from `backup_rules.xml` and `backup_descriptor.xml`.
- **Plaintext Config Secret Logging**: Redacted generated sing-box and Xray configs via `LogRedactor` before writing debug logs in `ProxyInstance`.
- **Cleartext Traffic Scoping**: Hardened `network_security_config.xml` to disallow cleartext by default outside loopback (`127.0.0.1`, `localhost`) and `ip-api.com`.
- **YAML Nesting Depth DoS (CVE-2022-25857)**: Enforced `MAX_NESTING_DEPTH = 64` and alias cap in `ClashYaml`.
- **Component Validation**: Hardened `BootReceiver` action checks and `QuickToggleShortcut` profile ID validation.
- **Memory & Resource Leaks**: Fixed `MessageStore` static `Snackbar` Activity leak, added `ProxyService.onDestroy()` binder cleanup, and closed subprocess streams in `LogcatFragment` log clear.
- **Service Lifecycle Races**: Fixed premature `DataStore.baseService`/`vpnService` nulling in `BaseService.stopRunner()`, added `closed` check in `ServiceNotification.show()`, implemented `BaseService.persistStats()` via `TrafficLooper.flushToDatabase()`, reduced blocking sleep stall in `NativeInterface.checkDefaultInterfaceUpdate()`, fixed Room query executor to use `Dispatchers.IO`, and fixed `MainActivity.changeState()` passing overwritten `previousState` to `ServiceButton`.

### Added — Tests, CI/CD & Documentation
- Comprehensive unit, security, and regression test suites (`TotpGeneratorTest`, `IpAddressComparatorTest`, `CoreApiClientTest`, `TunnelHealthBackoffTest`, `SecurityAndRegressionTest`, `CommandPaletteFilterTest`).
- GitHub Actions CI (`ci.yml`) and tag-triggered Release (`release.yml`) workflows building `ThroneCore.aar` from pinned upstream source, running unit tests & lint, and generating SHA-256 checksums.
- Complete documentation suite under `docs/` plus `SECURITY.md`, `CONTRIBUTING.md`, and `THIRD_PARTY_NOTICES.md`.
