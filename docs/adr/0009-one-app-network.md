# 0009: One app network for the proxy, DNS-over-HTTPS and tunnel

Status: accepted

## Context
Users want to route Tyba through Tor, Orbot, a company proxy or a WireGuard server, and to keep their network's DNS from seeing which sites the app talks to. Requests start in many places: Ktor clients (feeds, RSS, repos, integrations, downloads, live chat), the extension runtime, Coil, Media3 on Android, and mpv, ffmpeg and ffprobe on the desktop. A setting that covers only some of them leaks the rest, which is worse than none because the user believes they are covered. Sources also block or rate-limit an IP, and a system VPN is device-wide and needs root or VpnService.

## Decision
- One OkHttp client, `AppNetwork.client`, sits under every JVM-side request. Its proxy selector and DNS read the settings at each new connection, so changes apply at once without a restart.
- Proxy: HTTP or SOCKS5 with optional login. DNS-over-HTTPS: named presets with bootstrap addresses, or a custom URL; local names use the system resolver; a proxy resolves names itself.
- Fail closed everywhere: an unreachable proxy, a rejected login, a down tunnel or an invalid custom resolver fails the request. There is no direct fallback.
- mpv and ffmpeg accept only an HTTP proxy and use the system resolver, so they reach the network through a loopback bridge on 127.0.0.1 that dials the way `AppNetwork` does, behind a random per-run password.
- An optional app-only WireGuard tunnel (`wireproxy`, a child process behind a `Tunnel` interface) replaces the proxy as upstream through a local SOCKS5 port. Servers come from imported files or from one Mullvad or Windscribe account, filtered by country or city, with optional rotation. Three consecutive 429 or 403 responses from a host move to the next server.
- Proxy, tunnel configs, account numbers and keys are device-only and never synced or backed up. The DoH choice is synced; a custom URL from a restore or peer waits for the user's approval. Device sync, mDNS and relays stay on the LAN.

## Alternatives
- Rebuilding clients on change or applying on restart: clients live for the whole session, and a restart-only setting leaks until it is applied.
- SOCKS for mpv and ffmpeg directly: neither speaks SOCKS for http(s) or DoH.
- A system VPN or VpnService: device-wide, needs privileges. wireguard-go through gomobile would add a Go/NDK build to the repo; Mullvad GotaTun needs a TUN device and a Rust build.
- Windscribe login by username and password: the API is unofficial.

## Consequences
- Desktop playback adds one loopback hop and one 407 round trip per connection while a proxy or DoH is on.
- DoH lookups are not cached beyond connection reuse.
- The tunnel adds one process (about 10 MB per ABI) and the endpoint lookup leaves the tunnel; requests in flight during a server switch fail.
- Each install uses one of a Mullvad account's 5 device slots until the provider is removed; Windscribe invalidates a key when Pro ends.
- A paused video counts as open, so timed rotation waits until it is closed.
