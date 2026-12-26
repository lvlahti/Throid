# Upstream References & Sync Strategy

Throid is an independent GPL-3.0 derivative project built with transparent tracking of upstream commits so bug fixes and core improvements can be integrated cleanly.

## Pinned Upstream Revisions

| Repository | Role | Pinned Commit Hash | Date / Version |
| --- | --- | --- | --- |
| [`throneproj/Throne`](https://github.com/throneproj/Throne) | Primary UX/feature reference & `ThroneCore.aar` Go core source (`core/mobile`) | `e3bf89835c5a3a95b21aa8b72981c7d2f7a45323` | Dec 2026 (sing-box `v1.15.0-beta.5` / `throneproj/sing-box v1.11.16-0.20261224121630-2cfd02932e41`, `throneproj/xray-core v1.251015.1-0.20261223140228-6347fce92e09`, Go `1.27.5`) |
| [`throneproj/ThroneForAndroid`](https://github.com/throneproj/ThroneForAndroid) | Secondary technical foundation (Android VpnService, AIDL, Room schema, config builders) | `8b511421431c6a7e6d7fd93c8d42cca822c4085c` | v2.1.2+HEAD (Dec 2026) |
| [`throneproj/routeprofiles`](https://github.com/throneproj/routeprofiles) | Bundled routing profiles & rule-set catalog (`srslist.h`) | `rule-set` / `profile` branches | Fetched at build time |
| [`SagerNet/sing-box-dashboard`](https://github.com/SagerNet/sing-box-dashboard) | Bundled local WebView dashboard | `gh-pages` branch | Fetched at build time |

The pinned `ThroneCore` commit hash is recorded in `nb4a.properties` (`THRONE_CORE_REF`) and embedded into `BuildConfig.THRONE_CORE_REF` (visible and copyable in **Settings / About**).

## Syncing Future Upstream Improvements

1. **Core Updates (`ThroneCore.aar`)**: Update `THRONE_CORE_REF` in `nb4a.properties`, verify `core/mobile` API compatibility, rebuild `ThroneCore.aar` and `sing-box.json`, and run unit + integration checks.
2. **Android Fixes (`ThroneForAndroid`)**: Because Throid's independent features live under `io.nekohasekai.sagernet.renown.*`, upstream protocol editors, `ConfigGenerator`, and `VpnService` fixes can be cherry-picked cleanly with minimal merge conflicts.
3. **License & Attribution Hygiene**: Never strip upstream copyright headers or `AUTHORS` entries when syncing or refactoring files.
