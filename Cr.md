# Code Review Checklist — JVC Tunnel

## VPN Tunnel & Networking
- [ ] `VpnService.Builder` excludes `packageName` (`addDisallowedApplication`) to prevent routing loops.
- [ ] Local SOCKS5 inbound (`127.0.0.1:10808`) has `udp = true` and `ip = "127.0.0.1"`, with `hev-socks5-tunnel` (`tunnel.ipv4: 10.1.0.2`) and `AndroidLibXrayLite` native TUN fallback intact.
- [ ] DNS queries on port 53 route to `"dns-out"` with `queryStrategy = "UseIPv4"`.
- [ ] Protocols (`VLESS`, `VMESS`, `TROJAN`, `SHADOWSOCKS`) and transports (`TCP`, `WS`, `GRPC`, `HTTPUPGRADE`, `XHTTP`) produce valid Xray JSON outbounds and pass URI round-trip tests.

## Persistence & Security Rules
- [ ] Room schema version bumped whenever `@Entity` columns change.
- [ ] Any new Firestore fields or enum values exist in `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`, and repository mappers.
- [ ] No hardcoded API keys, passwords, or secrets committed to the repository.
- [ ] No `signInAnonymously()` or `signInWithEmailAndPassword()` calls in `app/src/main/`.

## Verification
- [ ] `gradle :app:testDebugUnitTest` passes cleanly.
- [ ] `gradle assembleDebug` completes without errors.
