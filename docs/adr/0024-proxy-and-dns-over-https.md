# 0024: One app network for the proxy and DNS-over-HTTPS

Status: accepted, 2026-11-20.

## Context
Users want to route tyba through Tor, Orbot or a company proxy, and to keep their network's DNS from seeing which sites the app talks to. The app sends requests from several places: the Ktor clients in `:core` (feeds, RSS, repos, integrations, downloads, live chat), the extension runtime, Coil for images, Media3 on Android, and mpv, ffmpeg and ffprobe on the desktop. A setting that covers only some of them leaks the rest, which is worse than no setting, because the user believes they are covered.

## Decision
- **One OkHttp client, `AppNetwork.client`, under every request on the JVM side.** Its `ProxySelector` and `Dns` read the current settings at each new connection, so a change applies at once, without a restart; idle connections are dropped on a change. Ktor clients wrap it (`appHttpClient()`), Coil gets a Ktor fetcher on it, and Media3 uses `OkHttpDataSource` on it.
- **Proxy: HTTP or SOCKS5, host and port.** Through SOCKS5 the target name goes to the proxy unresolved, so Tor resolves it. The proxy's own host is resolved by the system.
- **DNS-over-HTTPS: Cloudflare, Google, Quad9, or a custom https URL**, with OkHttp's `okhttp-dnsoverhttps` (Apache-2.0, same version as OkHttp). The presets carry bootstrap addresses, so reaching the resolver needs no system lookup. Names without a dot and local suffixes (`.local`, `.lan`, `.internal`, `.home.arpa`, `.localhost`) still use the system resolver, because a public resolver cannot know them. While a proxy is on, it resolves names and DoH is not used.
- **Fail closed.** A proxy that cannot be reached fails the request; there is no direct fallback. A custom resolver with no valid URL fails every lookup instead of asking the system.
- **The desktop player and downloader go through a loopback bridge.** mpv and ffmpeg accept only an HTTP proxy and ask the system resolver, so while a proxy or DoH is on they get `http-proxy` (mpv) or `http_proxy`/`https_proxy` (ffmpeg, through the environment, keeping it out of the process list) pointing at a proxy on 127.0.0.1. It dials each `CONNECT` or plain request the way `AppNetwork` does. A random password per run keeps other local programs from borrowing it. Plain requests are sent one per connection, so a kept-alive connection cannot carry a request to another host.
- **The proxy is device-only (`device.net.proxy`), the resolver choice is backed up (`net.doh`, `net.doh.url`).** A proxy address such as 127.0.0.1:9050 belongs to one device's setup.

## Alternatives
- **Rebuild the clients on a change, or apply on restart.** Rejected: several clients are created at start and held for the app's life; a restart-only setting is easy to forget and leaves the current session leaking.
- **Pass the SOCKS proxy to mpv and ffmpeg directly.** Not possible: neither speaks SOCKS for http(s), and neither can use DoH.
- **Proxy authentication.** Left out at first (see the update below). Tor and Orbot need none.

## Consequences
- A connection already open (a video playing) keeps its route until the next load.
- DoH lookups are not cached beyond OkHttp's connection reuse, so each new connection asks the resolver once.
- With a proxy or DoH on, desktop playback adds one loopback hop and, per connection, one 407 round trip before the bridge's password is sent.

## Amendment (2026-11-20)
- Mullvad was a preset until Mullvad announced the end of its DNS-over-HTTPS service; it was removed. A saved Mullvad choice no longer decodes and reads as Off (the system resolver), like any unknown value.

## Amendment (2026-11-20): service variants
- Cloudflare and Quad9 each run several services, which differ in what they block. Each one is now its own preset, with its own URL and bootstrap addresses taken from the provider's docs: Cloudflare (no filtering), Cloudflare malware (`security.cloudflare-dns.com`, 1.1.1.2), Cloudflare family (`family.cloudflare-dns.com`, 1.1.1.3, malware and adult sites); Quad9 (`dns.quad9.net`, 9.9.9.9, malware blocking), Quad9 with ECS (`dns11.quad9.net`, 9.9.9.11), Quad9 unfiltered (`dns10.quad9.net`, 9.9.9.10). Google runs only one service.
- Presets are stored by name, so the existing `CLOUDFLARE`, `GOOGLE` and `QUAD9` values keep their meaning and no saved choice changes.
- AdGuard (default: ads and trackers; family; unfiltered), CleanBrowsing (security, adult, family) and OpenDNS (standard: phishing; FamilyShield: phishing and adult) are presets too. Settings picks a service, then its filtering; picking a service takes its first entry.
- Each bootstrap address was checked to answer DoH for its host. The plain-DNS addresses of AdGuard and OpenDNS do; CleanBrowsing's security and adult addresses mostly do not, so all three CleanBrowsing filters, which share `doh.cleanbrowsing.org` and differ by path, use the family filter's addresses (IPv4 only for security, whose path redirects over those IPv6 addresses).
- DNS4EU and Control D stay reachable through a custom URL.

## Update (2026-11-20): proxy authentication
- A proxy may have a username and password (`device.net.proxy.user`, `device.net.proxy.password`). Like the address they are device-only, so never in a backup; they are plain text in the local table, as no keystore is shared by Android and the desktop. The password field is masked and the login is cleared with the proxy.
- HTTP: OkHttp's `proxyAuthenticator` answers a 407 with Basic credentials, once. SOCKS5: the JDK asks one process-wide `Authenticator`, which `AppNetwork` installs and which answers only for SOCKS5 on the configured proxy's port. Both serve the shared client, so Media3 on Android is covered, and the desktop bridge's own upstream dial, so mpv and ffmpeg are too (the bridge sends `Proxy-Authorization` on its `CONNECT`).
- Fail closed: a 407 that stays, or a SOCKS5 login the proxy rejects, fails the request with a `ProxyAuthException` ("The HTTP proxy rejected the username or password"); there is no retry without credentials and no direct fallback. The bridge answers its client `502 Proxy Authentication Failed`.

## Update (2026-11-26): WireGuard tunnel
- An optional built-in WireGuard tunnel can replace the proxy as `AppNetwork`'s upstream; while it is on, DoH is used only to resolve the server endpoint.
- It fails closed like the proxy. See [ADR 0092](0092-wireguard-tunnel.md).

## Amendment (2026-11-28): a custom resolver from elsewhere waits
- The resolver choice still syncs and is backed up; a preset or Off from a restore or a peer applies at once.
- A custom URL from a restore or a peer is held as pending: `device.net.doh.active` keeps the resolver in use and `device.net.doh.trusted` holds the custom URL this device accepted. Settings > Network shows the URL with Use and Keep current.
- A URL typed on this device applies at once.
