# Agents Guide — JVC Tunnel

This repository contains **JVC Tunnel**, an Android VPN client built with Kotlin, Jetpack Compose (Material 3), Xray-core (`AndroidLibXrayLite`), `hev-socks5-tunnel`, Room, and Cloud Firestore.

## Architecture Overview
- **UI Layer (`app/src/main/java/com/example/ui/`)**: Compose screens (`DashboardScreen`, `ServerListScreen`, `LogsScreen`, `SettingsScreen`, `AdminPanelScreen`) using MVVM (`MainViewModel`, `AdminViewModel`).
- **VPN Engine (`app/src/main/java/com/example/vpn/`)**:
  - `ConfigurationParser`: Parses `vless://`, `vmess://`, `trojan://`, `ss://`, Base64 batches, and builds share URIs.
  - `V2RayEngine`: Initializes `Libv2ray` core environment (`geoip.dat`, `geosite.dat`), builds Xray-core JSON configs (`socks-in` / `tun-in`, `dns-out`, outbound protocol & stream settings), and manages `CoreController`.
  - `JvcVpnService` (`VPNService.kt`): Manages Android `VpnService` TUN interface (`10.1.0.1/30`), attaches `hev-socks5-tunnel` (`TProxyService`) with automatic fallback to `AndroidLibXrayLite` native TUN, and streams telemetry.
- **Data & Sync (`app/src/main/java/com/example/data/`)**:
  - `DatabaseHelper`: Room database (`cached_servers`, `local_folders`, `local_subscriptions`, `local_history`, `vpn_logs`, `local_announcements`).
  - `ServerRepository` & `AdminRepository`: Cloud Firestore real-time sync using named database `R.string.firestore_database_id` plus offline Room caching.

## Engineering Rules
1. Always keep `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`, and Kotlin repositories strictly synchronized.
2. Never hardcode secrets, passwords, or private keys in source code or Gradle files.
3. Regular VPN usage must work directly without requiring a Google account login; Admin cloud mutations verify verified admin auth (`sovannloch@gmail.com`).
4. Run `gradle :app:testDebugUnitTest` and `gradle assembleDebug` to verify changes.
