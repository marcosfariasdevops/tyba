# 0009: One app network for the proxy, DNS-over-HTTPS and tunnel

Status: accepted

## Context
Users want to route Tyba through Tor, Orbot, a company proxy or a WireGuard server, and to keep their network's DNS from seeing which sites the app talks to. Requests start in many places: Ktor clients, the extension runtime, Coil, Media3 on Android, and mpv, ffmpeg and ffprobe on the desktop. A setting that covers only some of them leaks the rest, which is worse than none because the user believes they are covered. Sources also block or rate-limit an IP, and a system VPN is device-wide and needs privileges.

## Decision
- One app network, `AppNetwork`, applies the current routing and DNS settings to each new connection, so changes apply without a restart.
- Fail closed everywhere: an unreachable proxy, a rejected login, a down tunnel or an invalid resolver fails the request. There is no direct fallback.
- mpv and ffmpeg cannot use SOCKS or DoH, so they reach the network through a loopback bridge that dials the way `AppNetwork` does.
- An optional app-only WireGuard tunnel, a wireproxy child process behind a `Tunnel` interface, replaces the proxy as upstream and rotates servers when a host blocks.
- Proxy and tunnel secrets are device-only and never synced or backed up. The DoH choice is synced, but a custom URL from a restore or peer waits for the user's approval. Device sync and watch together connect to peers directly (on the LAN or at a manual or VPN address) and bypass the proxy and tunnel.

Proxy types, resolver presets, tunnel sources, rotation and limits are in [docs/network.md](../network.md).

## Alternatives
- Rebuilding clients on change or applying on restart: clients live for the whole session, and a restart-only setting leaks until it is applied.
- SOCKS for mpv and ffmpeg directly: neither speaks SOCKS for http(s) or DoH.
- A system VPN or VpnService: device-wide, needs privileges. wireguard-go or sing-box's libbox through gomobile, or Mullvad GotaTun, would add a Go or Rust build to the repo.
- sing-box instead of wireproxy (#1178): the same wireguard-go on gVisor, failing alike, but 42 to 82 MB against 10, 39 MiB idle against 13, readiness only through the Clash API, a config format that changes between versions. Worth it only for another protocol or failover.
- Windscribe login by username and password: the API is unofficial.

## Consequences
- Desktop playback adds a loopback hop while a proxy or DoH is on.
- DoH lookups are not cached beyond connection reuse.
- The tunnel adds one process per platform, and requests in flight during a server switch fail.
- Provider accounts limit how many installs can register.
