# 0092: WireGuard tunnel

Status: accepted, 2026-11-26. Issue #211. Builds on [0024](0024-proxy-and-dns-over-https.md); keeps [0003](0003-extension-trust.md), [0037](0037-source-relay.md).

## Context
Sources block or rate-limit an IP. A system VPN covers the whole device and needs root or VpnService.

## Decision
- **Userspace WireGuard through `wireproxy`** (Go, ISC, github.com/windtf/wireproxy, formerly whyvl/octeep), pinned to v1.1.3 and run as a child process behind a small `Tunnel` interface (start, switch server, local port).
- **`AppNetwork` uses its SOCKS5 port as the upstream**, so everything ADR 0024 covers goes through it: Ktor clients, extensions, Coil, Media3, and mpv and ffmpeg through the loopback bridge.
- **Device sync, mDNS and relay connections to peers stay on the LAN** and don't use it.
- **App traffic only**: no system VPN, no TUN device.
- **Names resolve inside the tunnel.** SOCKS5 gets the name unresolved, and wireproxy asks the config's `DNS`, or 1.1.1.1 when the file has none. Only the server's `Endpoint` name is resolved by the app, through `AppNetwork.lookup` (DoH or the system), because the Go binary has no resolver configuration on Android.
- **While the tunnel is on it replaces the proxy**, and DoH is used only for the endpoint.
- **Block detection:** 3 consecutive 429 or 403 responses from the same host move the app to the next server in round robin, then the call is retried once. 503 and network errors don't count. "Same source" is counted per request host at the network layer, which doesn't know the extension; a request with a one-shot body is not retried.
- **Fail closed:** no direct fallback while a tunnel is on but not up, and no automatic hop when a server fails to start. Requests wait up to 20 s for the tunnel, then fail with a `TunnelDownException`.
- **Configs are device-only prefs** `device.net.tunnel.*`, never in any backup (not even an encrypted one with Secrets) and never synced. While wireproxy starts, the private key sits in an owner-only file in the app cache; the file is deleted once the tunnel is up.
- **The local SOCKS5 port takes a random login per run**, like the loopback bridge.
- **Ready** means wireproxy's health endpoint (`-i`, `/readyz`) answers 200, polled every 250 ms for up to 15 s. The binary is started as `wireproxy -c <file> -i 127.0.0.1:<port>` (flags checked against the v1.1.3 README).
- **While the tunnel is on, this device neither relays nor uses relays**, as with a proxy (ADR 0037).

## Packaging
Prebuilt release tarballs verified by sha256: Flatpak module into `/app/bin/wireproxy`; portable Windows `lib/wireproxy.exe` and macOS `Contents/MacOS/wireproxy` with `-Dtyba.wireproxy`; Android per ABI as `lib/<abi>/libwireproxy.so`, extracted (`useLegacyPackaging`), not stripped, and exec'd from `nativeLibraryDir`, the only app folder Android lets an app exec from. Pinned values, checked against the release's `checksums.txt` on 2026-11-26:

| asset | sha256 |
|---|---|
| linux_amd64 | `e88c1d090740373fc606c1bafd81d9a5eadc642cce5667616e20e9d7a444f51c` |
| linux_arm64 | `370e00bd2167960d1ecd1c3c1439715bbaa94a0a110a2040468670c9af6021b6` |
| linux_arm | `19bbc5571f8f7a00e35f6f0d653201f25de2ce1a25659e4a45fb9e00929c954c` |
| linux_386 | `e24340318d5e9ea5f9e5746ec80370736d8712c76c5fa9868d449d69d2373244` |
| windows_amd64 | `bce041ea9fe0f8a3351301dcbe29cdf6a523bb25cf9c62f17ebb5699a8051d0f` |
| darwin_arm64 | `28d34342c48c309b628d9c06ab4efc05b82fba49821f360605c02139c02547a5` |
| darwin_amd64 | `5d89742a0f381d9508d3ad828a0d300dceee24fa49015427eaff42a23f7a50bd` |

## Alternatives
- Mullvad GotaTun (Rust, BSD-3, a BoringTun fork) drives a TUN device, so app-only use would need our own smoltcp and SOCKS layer and a Rust/NDK build. It is the planned replacement once it has a no-TUN mode or a bridge.
- Android VpnService or a system WireGuard: rejected, device-wide.
- wireguard-go through gomobile: rejected, it puts a Go/NDK build in this repo.
- Chaining the user's proxy behind the tunnel: not possible with wireproxy.

## Consequences
One extra process; about 10 MB per ABI; a Linux Go binary on Android (fallback: build with `GOOS=android`); the endpoint lookup leaves the tunnel; requests in flight during a switch fail; QR import is follow-up #224.

## Update (2026-11-26): providers
- Besides imported files, the tunnel can use every server of one Mullvad or Windscribe account, filtered by country or city, with optional rotation. See [ADR 0094](0094-wireguard-providers.md).
