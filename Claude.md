# Claude Guide — JVC Tunnel

## Project Context
**JVC Tunnel** (`com.aistudio.jvctunnel.kvrxmp`, namespace `com.example`) is a Kotlin + Jetpack Compose Android VPN app powered by Xray-core (`app/libs/libv2ray.aar`) and `hev-socks5-tunnel` (`com.zaneschepke:hevtunnel`).

## Key Build & Test Commands
- Compile Kotlin & build debug APK: `gradle assembleDebug`
- Run unit & Robolectric tests: `gradle :app:testDebugUnitTest`
- Test Firestore security rules locally (requires emulator on `127.0.0.1:8085`):
  `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`
- Compile `hev-socks5-tunnel` native libraries (when rebuilding `.so` from source):
  `bash Complie-hevtun.sh`

## Code Conventions
- Keep UI in Jetpack Compose Material 3 with bilingual English/Khmer support (`Strings.kt`).
- Keep `V2RayEngine.buildXrayConfigJson`, `ConfigurationParser`, `VpnServerConfig`, `CachedServerEntity`, and `firestore.rules` aligned whenever adding VPN protocols, transports, or schema fields.
- Exclude app package (`addDisallowedApplication(packageName)`) on `VpnService.Builder` so Xray outbound sockets never loop back into the TUN device.
