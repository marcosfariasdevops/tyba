# Network and cache

How Tyba reaches the network (proxy, DNS-over-HTTPS, WireGuard tunnel) and when it uses its cache instead of asking a source.

## One network for the app

- `AppNetwork` holds the app's routing and DNS settings in common code. Ktor callers, including Coil and the extension runtime, use `appHttpClient(route, publicOnlyDns)`. The common `NetworkEngine` interface is implemented by `OkHttpNetworkEngine` in `jvmSharedMain`, with a base client for each route. Media3 uses `AppNetwork.okHttp(relay)` to select the app client or a client configured for the peer relay. The proxy selectors and DNS read the current settings at each new connection, and applying new settings drops idle connections. An open connection, such as a video already playing, keeps its route until the next load.
- The extension runtime and chat use `publicOnlyDns`: a public name keeps only its public addresses (the common `publicOnly` filter, ADR 0004). Address checks run on the common `IpAddress`.
- Desktop mpv, ffmpeg and ffprobe go through a loopback bridge on 127.0.0.1 while a proxy, DoH or the tunnel is on (`openLoopbackProxy`: the request handling is common, the sockets are platform). It dials each `CONNECT` or plain request the way `AppNetwork` does, is protected by a random password per run, and sends plain requests one per connection. This adds one loopback hop and one 407 round trip per connection.
- Device sync, mDNS and relay connections to peers stay on the LAN and bypass all of this. While a proxy or the tunnel is on, this device neither relays nor lets the automatic relay route move a source; an explicit always-through route still works ([Device sync](sync.md)).

How one request picks its route, resolver and upstream (the tunnel replaces the proxy, and a proxy or tunnel means DoH is not used):

```mermaid
flowchart TD
    C["Callers: appHttpClient(route, publicOnlyDns)<br/>Coil, extension runtime, chat<br/>Media3 via AppNetwork.okHttp(relay)"] --> E["AppNetwork / OkHttpNetworkEngine<br/>settings read at each new connection"]
    E --> T{"Tunnel on and Route.APP?<br/>NetworkSettings.tunnel"}
    T -- yes --> U{"Tunnel up?<br/>ensureTunnel, waits up to 20 s"}
    U -- no --> X1["TunnelDownException<br/>no direct fallback"]
    U -- yes --> S["wireproxy local SOCKS5<br/>name unresolved, resolved inside the tunnel"]
    T -- "no, or Route.OUTSIDE_TUNNEL" --> P{"Proxy on?<br/>device.net.proxy"}
    P -- yes --> PX["HTTP or SOCKS5 proxy<br/>SOCKS5 gets the name unresolved<br/>DoH not used"]
    PX -- "407 or rejected SOCKS5 login" --> X2["ProxyAuthException<br/>no retry without credentials"]
    P -- no --> D{"Name"}
    D -- "IP literal, no dot or local suffix" --> SYS["System resolver"]
    D -- "public name" --> R{"net.doh preset or custom URL?"}
    R -- Off --> SYS
    R -- "preset or custom" --> DOH["DnsOverHttps<br/>presets carry bootstrap addresses"]
    SYS --> F["publicOnly filter<br/>only when publicOnlyDns is set"]
    DOH --> F
    F --> SRC["Source"]
    S --> SRC
    PX --> SRC
```

How desktop mpv and ffmpeg reach the same route through the loopback bridge (`ProxyBridge` is used only while `NetworkSettings.routed` is true):

```mermaid
sequenceDiagram
    participant M as mpv or ffmpeg
    participant B as ProxyBridge<br/>openLoopbackProxy on 127.0.0.1
    participant N as AppNetwork.engine<br/>dialLikeApp
    participant U as Proxy, tunnel or DoH address
    M->>B: CONNECT host:443
    B-->>M: 407 Proxy Authentication Required
    M->>B: CONNECT host:443 with Proxy-Authorization (random password per run)
    B->>N: dial(host, 443)
    N->>U: connect the way AppNetwork does
    U-->>N: connected
    B-->>M: 200 Connection established
    M->>U: bytes through the bridge
    Note over B,M: a dial failure answers 502, a rejected proxy login 502 Proxy Authentication Failed
```

What bypasses all of it, and what a proxy or tunnel turns off:

```mermaid
flowchart LR
    L["LAN peers"] --> SY["Device sync: SyncTls listener"]
    L --> MD["mDNS discovery: _tyba._tcp.local."]
    L --> RL["Relay connections between paired devices"]
    L --> WT["Watch together connections"]
    SY --> BY["Direct sockets, not AppNetwork"]
    MD --> BY
    RL --> BY
    WT --> BY
    PT{"device.net.proxy set<br/>or device.net.tunnel on?"} -- yes --> OFF["This device offers no relay<br/>the automatic relay route is off<br/>an explicit always-through route still works"]
```

[Watch together](watch-together.md) uses direct LAN or VPN connections on its own listener.

## Peer connections

[Device sync](sync.md) and Watch together share the `SyncTls` listener and socket interfaces. The Android and desktop implementation in `jvmSharedMain` uses JSSE. Both peers present a certificate over TLS 1.3. The transport checks its validity and self-signature. Common code checks the public key fingerprint against the paired device or invitation and handles new admissions ([ADR 0007](adr/0007-device-sync.md)).

Sync and watch frames use a four-byte big-endian length followed by UTF-8 JSON. The reader checks the size before reading the payload. When a peer accepts a relay request, the relay continues reading from the same buffered source so it keeps any tunnel bytes received with the final frame.

## Proxy

- HTTP or SOCKS5, host and port, optional username and password. Through SOCKS5 the target name goes to the proxy unresolved.
- The address and login are device-only (`device.net.proxy`, `device.net.proxy.user`, `device.net.proxy.password`): never synced. A backup carries the address in its Network section and the login in its Secrets section (encrypted backups only, [Backup](backup.md)). The login is plain text in the local table; the field is masked.
- Fails closed: an unreachable proxy fails the request, a 407 or rejected SOCKS5 login raises a `ProxyAuthException`. There is no direct fallback and no retry without credentials.

## DNS-over-HTTPS

- Presets: Cloudflare (standard, malware, family), Google, Quad9 (standard, with ECS, unfiltered), AdGuard (default, family, unfiltered), CleanBrowsing (security, adult, family), OpenDNS (standard, FamilyShield), or a custom https URL. Presets carry bootstrap addresses, so reaching the resolver needs no system lookup. DNS4EU and Control D work through a custom URL. An unknown saved value reads as Off.
- Names without a dot and local suffixes (`.local`, `.lan`, `.internal`, `.home.arpa`, `.localhost`) use the system resolver. A custom resolver with no valid URL fails every lookup.
- While a proxy is on, the proxy resolves names and DoH is not used.
- Lookups are not cached beyond connection reuse.
- The choice is synced and backed up (`net.doh`, `net.doh.url`). A preset or Off from a restore or a peer applies at once. A custom URL from a restore or a peer is held as pending: `device.net.doh.active` is the resolver in use, `device.net.doh.trusted` the custom URL this device accepted, and Settings > Network offers Use and Keep current. A URL typed on this device applies at once.

How a custom DoH URL from a peer or a restore waits for the user (a URL typed on this device applies at once through `setCustomDohUrl`):

```mermaid
sequenceDiagram
    participant P as Peer or restore
    participant L as Library prefs
    participant W as watchNetwork<br/>resolveDoh
    participant U as Settings, Network
    P->>L: net.doh is CUSTOM and net.doh.url is the new URL
    L->>W: dohResolution()
    W->>W: URL differs from device.net.doh.trusted, so it is pending
    W-->>U: pendingDohUrl() shows the URL
    Note over W: device.net.doh.active stays the resolver in use
    alt Use
        U->>L: confirmDohUrl() sets device.net.doh.trusted
        L->>W: dohResolution()
        W->>L: apply the URL and set device.net.doh.active
    else Keep current
        U->>L: keepCurrentDoh() writes net.doh and net.doh.url back from device.net.doh.active
    end
```

## WireGuard tunnel

- An optional userspace tunnel (`wireproxy`, pinned, run as a child process) replaces the proxy as the upstream through its local SOCKS5 port (random login per run). App traffic only: no system VPN, no TUN device. Names resolve inside the tunnel; only the server endpoint name is resolved by the app (DoH or system).
- Sources: imported `.conf` files, or every server of one Mullvad account (registered as a device through the API) or one Windscribe account (from one imported generated config). One source is active (`device.net.tunnel.source`).
- Block detection: 3 consecutive 429 or 403 responses from one host move to the next server in round robin and retry once.
- Filter by country or city (`device.net.tunnel.filter`); a filter matching nothing fails closed. Optional rotation (all off by default): each new playback session, every N minutes (waits until no video is open), a random server at start.
- Fails closed: requests wait up to 20 s for the tunnel, then fail with `TunnelDownException`. Readiness is wireproxy's `/readyz`, polled every 250 ms for up to 15 s.
- All tunnel configs, account numbers and keys are device-only (`device.net.tunnel.*`), never synced and never in a backup. The provider server list is a device-only pref refreshed at most once a day; the first fetch leaves the tunnel (`Route.OUTSIDE_TUNNEL`), later ones go through it.
- Each install uses one of a Mullvad account's 5 device slots until the provider is removed; Windscribe invalidates a key when Pro ends. Requests in flight during a server switch fail. A paused video counts as open, so timed rotation waits until it is closed.
- The binary (about 10 MB per ABI) is packaged per platform (Flatpak module, portable Windows and macOS, Android per ABI from `nativeLibraryDir`), verified by sha256.
- Settings > Network has a "Learn more" page for the tunnel (`settings/tunnel`).

## Cache instead of the source

- A fresh cached page is the answer: within its window the source is not called; past it, the cached page is drawn and the fetch replaces it. A row stamped ahead of the device clock is not fresh.
- Two synced settings under Settings > Updates > Smart updates: **Reuse pages for** (Never, 15 min, 30 min default, 1 h, 3 h) covers channel tab first pages (with their cursor) and Explore section first pages; **Reuse channel headers for** (Never, 6 h, 1 day default, 1 week) covers channel headers and Explore's section list. Never means always ask the source.
- Explore pages live in `channel_cache` with the source as owner (empty `creatorId`, keys `explore:sections` and `explore:feed:<section>`) and travel with the feed cache sync type, so a peer's fetch serves this device.
- Pull-style refreshes still ask the source: a channel page's refresh, feed refresh rounds, every page after the first.
- Rebuildable files go to the platform cache dir (`Library.cacheDir`: `$XDG_CACHE_HOME/tyba`, in the Flatpak `~/.var/app/<id>/cache/tyba`; Android's `cacheDir`): images (Coil, 256 MB), converted subtitles, podcast transcripts.
- Once a day, `channel_cache` rows and cache files older than 30 days are pruned. Search stays in memory (10 min), bounded to the last 64 lists.
- A new upload can take up to the page window to show on a channel page unless the user refreshes; the feed is unaffected.

## Decisions

- [0009: One app network for the proxy, DNS-over-HTTPS and tunnel](adr/0009-one-app-network.md)
