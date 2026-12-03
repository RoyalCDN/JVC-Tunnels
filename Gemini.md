# Gemini Guide — JVC Tunnel

## Summary
JVC Tunnel is a native Android VPN client using Kotlin, Jetpack Compose, Xray-core (`AndroidLibXrayLite`), `hev-socks5-tunnel`, Room, and Cloud Firestore.

## Module Structure
- `app/src/main/java/com/example/model/VpnModels.kt`: Domain models and enums (`VpnProtocol`, `VpnTransport`, `VpnSecurity`, `VpnServerConfig`, `Announcement`).
- `app/src/main/java/com/example/vpn/`: URI parsing (`ConfigurationParser.kt`), Xray JSON builder & core wrapper (`V2RayEngine.kt`), foreground `VpnService` (`VPNService.kt`), state manager (`VPNManager.kt`).
- `app/src/main/java/com/example/data/`: Room database (`DatabaseHelper.kt`), repositories (`ServerRepository.kt`, `AdminRepository.kt`, `AuthRepository.kt`), preferences (`SettingsDataStore.kt`).
- `app/src/main/java/com/example/ui/`: Material 3 Compose screens and ViewModels.

## Protocol Support Matrix
- **Protocols**: VLESS, VMess, Trojan, Shadowsocks
- **Transports**: TCP (including `headerType=http` host obfuscation), WebSocket (`ws`), gRPC (`grpc`), HTTPUpgrade (`httpupgrade`), XHTTP / SplitHTTP (`xhttp`)
- **Security**: None, TLS (with `alpn` and uTLS `chrome` fingerprint), REALITY (`pbk`, `sid`, `xtls-rprx-vision` flow)
