# Network and cache

How Tyba reaches the network (proxy, DNS-over-HTTPS, WireGuard tunnel) and when it uses its cache instead of asking a source.

## One network for the app

- `AppNetwork` holds the app's routing and DNS settings in common code; `networkModule` builds one per graph, and callers take it from Koin. Ktor callers, including Coil and the extension runtime, use `AppNetwork.httpClient(route, publicOnlyDns)`. The common `NetworkEngine` interface is implemented by `OkHttpNetworkEngine` in `jvmSharedMain`, with a base client for each route; the platform module binds its `NetworkEngine.Factory`; `TestGraph` binds `OkHttpNetworkEngine` unless a test passes `FakeNetworkEngine`, which records what the network asks of it and opens no socket. Media3, mpv's playlist fetch and the desktop's session media and download bridges use `AppNetwork.okHttp(relay)` to select the app client or a client configured for the peer relay. The proxy selectors and DNS read the current settings at each new connection, and applying new settings drops idle connections. An open connection, such as a video already playing, keeps its route until the next load.
- Each app applies the stored settings before its first request: `startAppNetwork` (from the desktop's `Main.kt` and Android's `AndroidStart`) hands `AppNetwork` the `TunnelControl` hooks, launches the start-up coroutine that applies the stored proxy and DoH (`NetworkPreferences.applyStored`) and then follows their changes (`NetworkPreferences.watch`), and starts the tunnel control. The caller of `startAppNetwork` does not wait for that coroutine; each connection does (`AppNetwork.awaitStored`: the OkHttp clients' interceptors, the loopback proxies' dials, a relayed tunnel's lookup, and the tunnel before it looks its server up), and fails closed with an `IOException` when the settings cannot be read. The same holds after the start: when following them fails, `AppNetwork.loseStored` fails every new connection and tells torrents and Telegram of a tunnel that is not up, and the settings are read again every 2 s (`keptUp`) until they apply. Common code never blocks a thread on a coroutine (no `runBlocking` in `commonMain`, a Konsist rule): the tunnel checks and the dials suspend, and only a platform's blocking thread waits for them in its own source set (an OkHttp interceptor, a loopback proxy's connection thread, the desktop's shutdown hook).
- The extension runtime and chat use `publicOnlyDns`: a public name keeps only its public addresses (the common `publicOnly` filter, [ADR 0004](adr/0004-extension-trust.md)). Address checks run on the common `IpAddress`.
- iOS (`DarwinNetworkEngine`) uses NSURLSession, which resolves and connects by itself. A request goes straight from it only with no tunnel, proxy, DoH or `publicOnlyDns`; else its session's only proxy, with no failover, is a loopback proxy of the engine (`ConnectionProxy` over the POSIX sockets of `ktor-network`), so TLS stays between NSURLSession and the host. The proxy listens on 127.0.0.1, takes a random login per run and at most 128 connections, and dials through `AppDialer`: one lookup by the chosen resolver, the `publicOnly` filter, then a connection to an address that passed; or the user's proxy, which gets the name. With `publicOnlyDns` it refuses an IP address no request names. A DoH query takes a proxy of its own that reaches the resolver alone. A dial that fails is an error, never a direct connection. Ktor keeps in memory whatever NSURLSession delivers, so `BoundedBodies` suspends the task of a body whose reader is 4 MiB behind and resumes it at 1 MiB; a film from a server that ignores ranges takes that much memory, what waits for the next collection of garbage (32 MiB at most) and what arrives before iOS suspends the task, which a very fast server makes large (over 200 MiB once, from the same machine). A background transfer of iOS takes no proxy of the app, so only a file on a direct route may go to it ([downloads](downloads.md#off-the-screen-on-ios)). NSURLSession does not say which way it went, so `scripts/ios/extension-proof.sh` compares the hosts asked for with those the proxy was asked to reach (`TrafficWatch`).
- Desktop mpv goes through a loopback bridge on 127.0.0.1 while a proxy, DoH or the tunnel is on, and until the stored settings apply (`ProxyBridge`, a single of `desktopModule`, opened by the bound `LoopbackProxies`: the request handling is common, the sockets are platform). It dials each `CONNECT` or plain request the way `AppNetwork` does, is protected by a random password per run, and sends plain requests one per connection. A client that sends no request within 30 s, or that leaves, ends its own connection only. This adds one loopback hop and one 407 round trip per connection. A playlist from a server can name any scheme, so mpv opens only HTTP and HTTPS, both through its curl, and only formats with no sockets of their own (`MpvArgs.kt`). An mpv without curl (Homebrew's, when older than 0.42 or built without it) opens only plain HTTP: every web source then goes through `SessionMediaBridge` below. libmpv's curl opens a host listed in `no_proxy` or `NO_PROXY` past any proxy, so the first load through one takes both out of the process's environment (`MpvPort.kt`); while the app connects directly, mpv follows the environment's own proxy variables. On Android `mediaUpstream` refuses `udp` and `rtmp`, and `askNoTimeServer` keeps Media3 from asking a time server over UDP for a live DASH stream ([Player](player.md#live-rewind)).
- An HTTP proxy that takes a connection and stays silent for 10 s after `CONNECT` fails that connection. On Android and the desktop the app binds and dials its loopback proxies by number, 127.0.0.1: the system's own loopback address may be `::1`.
- A native library that opens its own connections takes only a SOCKS5 proxy. It gets the proxy's or the tunnel's own address when that is SOCKS5; with an HTTP proxy, or DoH and no proxy, it gets a `LoopbackSocks`, a SOCKS5 server on 127.0.0.1 with a random login per run that dials as `AppNetwork` does, TCP only. A connection keeps the route it was dialed with, so whoever opened the server closes it, with everything it carries, on a change (`AppNetwork.changes`) and opens it again.
- ffprobe and ffmpeg fetch every manifest download through a `DownloadBridge` of their own, an HTTP proxy on 127.0.0.1 with a random password that opens each address with `AppNetwork.okHttp(relay)`. `http` is the only scheme they may open, HLS, DASH and the formats of their segments and subtitles are the only ones they may read (IMF, concat, RTSP and SDP open addresses of their own), and the bridge is their only proxy, so they dial no address a manifest names, at any depth (nested playlists, keys, init segments, DASH bases, redirects). The item itself has to be at an `http` or `https` address. Since the bridge sees each request, `https` addresses reach them as `http` with the TLS port written out: the bridge rewrites the scheme in redirects and in the text of HLS and DASH manifests (32 MiB at most), writes the number into a DASH timeline that repeats a segment to the end, leaves the rest of the manifest as it is, an address in another one's query included, and opens those origins with TLS. A body is a manifest only when it is whole and starts with `#EXTM3U`, `<?xml` or `<MPD`; any other, a part of a file above all, passes as it was sent, unless the server ignored the byte range and the bridge cuts it out ([downloads](downloads.md#downloader)). That rewriting only makes downloads work; an `https` address it misses fails, and never leaves another way. The bridge adds the item's headers per address (`requestHeadersFor`), so the arguments and the environment hold none. Cookies the servers set stay in the bridge for that download and follow their `Secure`, `Domain`, `Path` and host rules on the real addresses; ffmpeg neither gets nor sends any, and an item's own `Cookie` for an address goes alone. A 407 names the start of the range that was asked for, without which ffmpeg gives up a byte-range segment.
- mpv on iOS has no direct route and makes no TLS: `AppMpvRoute` gives each load a loopback proxy whose requests `TlsBridge` makes with a client of `AppNetwork`, or of the relay the source goes through, always over TLS, and with none the load ends in an error. mpv starts with a proxy address nobody answers, so nothing leaves before that. When iOS took the proxy's socket (`ReopenedProxy`), the player opens the media again through the new one. FFmpeg may open only `http` through the proxy (`protocol_whitelist`) and only formats without sockets of their own (`format_whitelist`: a playlist that names an RTSP address would else connect past the proxy). It cannot open `https` itself: that needs `httpproxy` on the list, and a playlist that names `httpproxy://` would be dialed directly. So an `https` address reaches it as `http` with the port written out (`withoutTls`): the bridge does it to redirects and to the addresses an HLS playlist or DASH manifest names, and one it misses does not open. An address that was plain `http` has no port or 80, which the bridge refuses. NSURLSession checks the certificates, so the ones the user trusts in iOS count. A manifest download on iOS has a proxy and a `TlsBridge` of its own, under the same rules ([downloads](downloads.md#downloader)).
- When media carries `ExtensionRequestHeaders`, or mpv has no curl, desktop mpv uses `SessionMediaBridge` instead, requiring the app's `AppNetwork` (a missing network fails closed): a loopback HTTP server on an ephemeral 127.0.0.1 port whose high-entropy per-resource routes fetch only registered URLs (no open proxy). mpv connects to it directly, not through `ProxyBridge` or an inherited external proxy, and receives no session headers or credentials. The bridge is also mpv's `http-proxy`, so an address from a playlist the bridge does not rewrite (PLS, EDL, an internet shortcut) reaches the bridge too, which refuses it. The bridge resolves headers per redirect hop with `requestHeadersFor` over `AppNetwork.okHttp(relay)` and automatic redirects disabled, bounds redirects, forwards Range and HEAD, asks for a range with no end in parts of 10 MiB (googlevideo.com refuses it whole), streams bodies, and rewrites HLS/DASH manifests (including DASH templates) to its own routes with bounded manifest reads and fail-closed XML/routing checks. The bridge cancels active calls and stops its server when playback stops or changes source.
- A file the app serves to its own players ([Player](player.md#pipeline), `MediaSource.servedBy`) comes from 127.0.0.1 on the desktop and from inside the app on Android; the engines open no other address for it, on any route.
- Device sync, mDNS, relay connections and watch together sessions go straight to the peer (on the LAN or at a manual or VPN address) and bypass all of this. While a proxy or the tunnel is on, this device neither relays nor lets the automatic relay route move a source; an explicit always-through route still works ([Device sync](sync.md)).

How one request picks its route, resolver and upstream (the tunnel replaces the proxy, and a proxy or tunnel means DoH is not used for app traffic):

```mermaid
flowchart TD
    C["Callers: AppNetwork.httpClient(route, publicOnlyDns)<br/>Coil, extension runtime, chat<br/>Media3 via AppNetwork.okHttp(relay)"] --> E["AppNetwork / OkHttpNetworkEngine<br/>settings read at each new connection"]
    E --> A{"Stored settings applied?<br/>awaitStored, waits for startAppNetwork"}
    A -- "could not be read, at the start or later" --> X0["IOException<br/>no direct fallback"]
    A -- yes --> L{"Route.LOCAL_ONLY?"}
    L -- "yes, proxy or tunnel active, or nonlocal host" --> X0
    L -- "yes, local destination and no proxy or tunnel" --> LD["Direct local connection, never select a proxy"]
    L -- no --> T{"Tunnel on and Route.APP?<br/>NetworkSettings.tunnel"}
    T -- yes --> U{"Tunnel up?<br/>ensureTunnel, waits up to 20 s"}
    U -- no --> X1["TunnelDownException<br/>no direct fallback<br/>typed through the extension runtime"]
    U -- yes --> S["wireproxy local SOCKS5<br/>name unresolved, resolved inside the tunnel"]
    T -- "no, or Route.OUTSIDE_TUNNEL" --> P{"Proxy on?<br/>device.net.proxy"}
    P -- yes --> PX["HTTP or SOCKS5 proxy<br/>SOCKS5 gets the name unresolved<br/>DoH not used"]
    PX -- "407 or rejected SOCKS5 login" --> X2["ProxyAuthException<br/>no retry without credentials<br/>typed through the extension runtime"]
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

How desktop mpv reaches the same route when `ExtensionRequestHeaders` routes it through `SessionMediaBridge` (non-session media keeps the direct or `ProxyBridge` path, and mpv never sends the bridge route through another proxy):

```mermaid
sequenceDiagram
    participant M as mpv
    participant B as SessionMediaBridge<br/>127.0.0.1 ephemeral port
    participant A as AppNetwork.okHttp(relay)
    participant U as Upstream media, proxy, relay or tunnel
    M->>B: GET or HEAD opaque /r or /t route (no session credentials)
    B->>B: validate registered route; HLS/DASH rewrite
    loop bounded redirects
        B->>A: request current hop with requestHeadersFor(hop)
        A->>U: connect through selected route
        U-->>A: response (Range/HEAD or manifest)
        A-->>B: status, headers, streamed body
    end
    B-->>M: stream 200/206 or rewritten manifest
    M->>B: GET or CONNECT any other address (B is its http-proxy)
    B-->>M: refused, nothing is dialed
    Note over B,M: close/stop/cancel cancels active calls and stops the server
```

How ffprobe and ffmpeg reach the same route during a manifest download through `DownloadBridge`:

```mermaid
sequenceDiagram
    participant F as ffprobe or ffmpeg<br/>may open http only
    participant B as DownloadBridge<br/>its http_proxy on 127.0.0.1
    participant A as AppNetwork.okHttp(relay)
    participant U as Upstream media, proxy, relay or tunnel
    F->>B: GET http://cdn.example:443/a.m3u8
    B-->>F: 407, then the same with Proxy-Authorization (random password per download)
    B->>A: GET https://cdn.example/a.m3u8 with the item's headers for it
    A->>U: connect through selected route
    U-->>A: playlist naming https://seg.example/1.ts
    A-->>B: response
    B-->>F: the playlist naming http://seg.example:443/1.ts
    Note over F,B: a redirect comes back rewritten the same way<br/>any scheme but http and https fails in ffmpeg or the bridge
    Note over B,A: 408, 429, 5xx and connection failures are tried 3 times<br/>cookies stay in the bridge, a missing part fails the download
```

How desktop mpv reaches the same route through the loopback bridge (`ProxyBridge` is used for non-session media only while `AppNetwork.routed` is true: a proxy, DoH or the tunnel is on, or the stored settings have not applied yet):

```mermaid
sequenceDiagram
    participant M as mpv
    participant B as ProxyBridge<br/>LoopbackProxies.open on 127.0.0.1
    participant N as AppNetwork<br/>dialLikeApp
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
    LV["LAN or VPN peers"] --> WT["Watch together connections"]
    SY --> BY["Direct sockets, not AppNetwork"]
    MD --> BY
    RL --> BY
    WT --> BY
    PT{"device.net.proxy set<br/>or device.net.tunnel on?"} -- yes --> OFF["This device offers no relay<br/>the automatic relay route is off<br/>an explicit always-through route still works"]
```

[Watch together](watch-together.md) uses direct LAN or VPN connections on its own listener.

## Peer connections

[Device sync](sync.md) and Watch together share `SyncSockets`, the `SyncTls` listeners and sockets of a device identity, the probe and the relay's splice, which the platform module binds in Koin. The Android and desktop implementation, `JsseSyncSockets` in `jvmSharedMain`, uses JSSE; the iOS one, `IosSyncSockets`, uses Network.framework, which connects and shakes hands in one step and leaves the check of the certificate to common code (`requireSelfSigned`). Both peers present a certificate over TLS 1.3. The transport checks its validity and self-signature. Common code checks the public key fingerprint against the paired device or invitation and handles new admissions ([ADR 0007](adr/0007-device-sync.md)).

Sync and watch frames use a four-byte big-endian length followed by UTF-8 JSON. The reader checks the size before reading the payload. When a peer accepts a relay request, the relay continues reading from the same buffered source so it keeps any tunnel bytes received with the final frame.

- Extension WebView sessions resolve `SourceRelay.proxyFor(extensionId)` once when the session opens. Direct sessions dial through `AppNetwork.dialWebViewUpstream` (stored settings, tunnel, proxy and public-only DNS checks); relayed sessions pass the allowlist-checked `WebViewProxy` dial to the retained `RelayProxy.dial`, and an unavailable peer fails closed with no direct fallback. `webview.load` uses the source's `Pacers` slot keyed by extension id, lowercase canonical host and peer device id, shares the source's rate limit with `http.fetch`, serializes per extension through a `Mutex` in `Pacers` (including the session update), and bounds the backend wait at 30 s. Inside that budget it applies initial request headers, awaits async page scripts and bounds opt-in intercepted response bodies as described in [extensions](extensions.md).
- Extension challenges and sign-in walls become typed `ExtensionChallengeException`s after the allowlisted final response, and `diagnoseSourceError` classifies wrapped `VERIFY`, `SIGN_IN`, `ALLOWLIST`, `RATE_LIMIT`, `TUNNEL_DOWN`, `PROXY_AUTH`, `WEBVIEW_UNAVAILABLE` and `OTHER` failures. `ProxyAuthException` and `TunnelDownException` stay typed through the QuickJS host fetch, so the shared `SourceRecovery` component can show the localized diagnostic and the matching action (the extension's allowlisted interactive WebView for a challenge, or Try again); opening reuses `WebViewPolicy` validation. `SourceRelay.looksBlocked` treats a typed challenge as block-like for the automatic peer route and does not treat policy rejections as blocks.

## Proxy

- HTTP or SOCKS5, host and port, optional username and password. Through SOCKS5 the target name goes to the proxy unresolved.
- The address and login are device-only (`device.net.proxy`, `device.net.proxy.user`, `device.net.proxy.password`): never synced. A backup carries the address in its Network section and the login in its Secrets section (encrypted backups only, [Backup](backup.md)). The login is sealed at rest where the platform has a secret store ([Secrets at rest](#secrets-at-rest)); the field is masked.
- Fails closed: an unreachable proxy fails the request, a 407 or rejected SOCKS5 login raises a `ProxyAuthException`. There is no direct fallback and no retry without credentials.

## DNS-over-HTTPS

- Presets: Cloudflare (standard, malware, family), Google, Quad9 (standard, with ECS, unfiltered), AdGuard (default, family, unfiltered), CleanBrowsing (security, adult, family), OpenDNS (standard, FamilyShield), or a custom https URL. Presets carry bootstrap addresses, so reaching the resolver needs no system lookup. DNS4EU and Control D work through a custom URL. An unknown saved value reads as Off.
- Names without a dot and local suffixes (`.local`, `.lan`, `.internal`, `.home.arpa`, `.localhost`) use the system resolver. A custom resolver with no valid URL fails every lookup.
- While a proxy is on, the proxy resolves names and DoH is not used.
- Lookups are not cached beyond connection reuse.
- The choice is synced and backed up (`net.doh`, `net.doh.url`). A preset or Off from a restore or a peer applies at once. A custom URL from a restore or a peer is held as pending: `device.net.doh.active` is the resolver in use, `device.net.doh.trusted` the custom URL this device accepted, and Settings > Network offers Use and Keep current. A URL typed on this device applies at once.

How a custom DoH URL from a peer or a restore waits for the user (a URL typed on this device applies at once through `NetworkPreferences.setCustomDohUrl`):

```mermaid
sequenceDiagram
    participant P as Peer or restore
    participant L as PrefStore
    participant W as NetworkPreferences.watch<br/>resolveDoh
    participant U as Settings Network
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
- Block detection (`BlockSwitch`): 3 consecutive 429 or 403 responses from one host move to the next server in round robin and retry the request once (a request with a one-shot body keeps its refusal; only later calls use the new server). Any other response resets that host's count.
- Filter by country or city (`device.net.tunnel.filter`) applies to a provider source only; imported `.conf` servers are used as listed. A filter matching nothing fails closed. Optional rotation (all off by default): each new playback session (`device.net.tunnel.rotate.video`), every N minutes (`device.net.tunnel.rotate.minutes`, waits until no video is open), a random server at start (`device.net.tunnel.rotate.start`). A new-session or timed rotation picks a random other server and only runs while the tunnel is up; the pick at start is random, and on imported files may be the current server.
- Fails closed: requests wait up to 20 s for the tunnel, then fail with `TunnelDownException`; one that waits when the tunnel is switched off goes on without it. Readiness is wireproxy's `/readyz`, polled every 250 ms for up to 15 s; the config sets `CheckAlive` (1.1.1.1, or 2606:4700:4700::1111 for an IPv6-only config, pinged every 10 s), so `/readyz` answers 200 only once a ping came back through the tunnel, and a server that never completes the handshake ends Failed instead of Up. wireproxy goes on pinging while it runs, though only the start needs it: 10 s halves its default pings and still leaves a start a second one when the first is lost. A server that drops ICMP to that address ends Failed too. A split-tunnel `.conf` (no literal `0.0.0.0/0` or `::/0` in `AllowedIPs`, which includes a default route split as `0.0.0.0/1, 128.0.0.0/1`) gets no ping and is ready as soon as wireproxy starts.
- Windscribe ports: some networks drop WireGuard on UDP 443 and 80 while the same server answers on another port. A Windscribe server whose readiness wait runs out (`TunnelNoAnswerException`) is tried on Windscribe's other WireGuard ports in the order 443, 80, 53, 123, 1194, 65142, starting with the port that answered last (`device.net.tunnel.windscribe.port`, else the generated config's). The port that answers is kept for the account, used first for every later start and server switch, and shown in Settings > Network next to the server count; a new or removed account forgets it. Only a missing answer moves to the next port: a run that exits fails at once, and with no answer on any port the tunnel is Failed after up to 90 s (6 ports, 15 s each). Imported `.conf` files and Mullvad relays keep their port.
- Names resolve inside the tunnel IPv4 first (`ResolveStrategy = ipv4`); IPv6 is used only for a name without an IPv4 address, since some providers (Windscribe) give an IPv6 interface address but carry no IPv6.
- All tunnel configs, account numbers and keys are device-only (`device.net.tunnel.*`), never synced and never in a backup. The provider server list is a device-only pref refreshed at most once a day; the first fetch leaves the tunnel (`Route.OUTSIDE_TUNNEL`), later ones go through it.
- wireproxy's output goes to `logs/wireproxy.log` in the app data directory (at most 256 KiB, exported and deleted with the error log). Each run starts with its server port and replaces the log, unless the run before it had no answer: it then adds to it, so the log keeps every port tried. It holds handshake retries, ping failures and errors, without the lines that name the hosts the app contacts. It holds no key. Past the cap it starts over, keeping the newest lines; deleting the logs while the tunnel runs takes effect for the file at its next start. When wireproxy exits before the tunnel is up, its last line, read to the end of its output, is the reason shown in Settings. wireproxy quotes a key it refuses, so a key stored without its base64 padding is padded in the config it gets.
- The `wireproxy` config holds the private key, so on Linux, Android and macOS it goes to the child process over stdin (`-c /dev/stdin`) and never touches the disk. On Windows, which has no `/dev/stdin`, it is a `wg-*.conf` file in the tunnel work dir created readable by the owner only from the start, with an owner-only ACL that holds the current user only (inherited entries removed), and deleted once the tunnel is up or the readiness wait fails or is cancelled. Every start first deletes any `wg-*.conf` an earlier run left behind.
- Each install uses one of a Mullvad account's 5 device slots until the provider is removed; Windscribe invalidates a key when Pro ends. Requests in flight during a server switch fail. A paused video counts as open, so timed rotation waits until it is closed.
- The binary (about 10 MB per ABI) is packaged per platform (Flatpak module, the AppImage, the Windows and macOS app resources, Android per ABI from `nativeLibraryDir`), pinned (v1.1.3) and checked by sha256 when the package is built, not at run time.
- Settings > Network has a "Learn more" page for the tunnel (`settings/tunnel`).

How the tunnel moves between states (`TunnelState`; `TunnelControl.apply` sets them and `WireproxyTunnel.launch` starts the child process and polls `/readyz` every 250 ms for up to 15 s while the state is Connecting; on iOS `LibraryTunnel` waits as long for the library's ping instead):

```mermaid
stateDiagram-v2
    [*] --> Off
    [*] --> Unavailable
    state "Off with no server or the tunnel off" as Off
    state "Unavailable with no WireGuard client in this build" as Unavailable
    state "Connecting while the stored settings apply and wireproxy starts with a random SOCKS5 login" as Connecting
    state "Up with SOCKS5 port on 127.0.0.1" as Up
    state "Failed with a message shown in Settings" as Failed
    Off --> Connecting : tunnel on and a server chosen
    Off --> Failed : provider filter matches no server, also from Unavailable or Up or Connecting
    Connecting --> Up : readyz answers 200 after a ping through the tunnel
    Connecting --> Connecting : no answer in 15 s from a Windscribe server, so its next port
    Connecting --> Failed : the stored settings cannot be read or no endpoint address or process exits or the config is refused or 15 s pass, on every port for Windscribe
    Up --> Connecting : server switch and in-flight requests fail
    Failed --> Connecting : another server or settings change, or on iOS the app runs again after a pause
    Connecting --> Off : tunnel turned off
    Up --> Off : tunnel turned off
    Failed --> Off : tunnel turned off
    note right of Connecting
        A request waits for Up
        and gives up after 20 s while still Connecting
        Failed or Unavailable fail it at once
        with TunnelDownException
        Turning the tunnel off lets it go on without one
    end note
```

How the active server is chosen and what moves it (`TunnelControl`; the prefs are `device.net.tunnel.*`):

```mermaid
flowchart TD
    SRC{"device.net.tunnel.source"} -- FILES --> FILES["Imported .conf files<br/>device.net.tunnel.servers"]
    SRC -- PROVIDER --> PROV["Mullvad or Windscribe account<br/>device.net.tunnel.provider and .relays"]
    PROV --> FLT["ServerFilter by country or city<br/>device.net.tunnel.filter"]
    FLT --> MATCH{"Any server matches?"}
    MATCH -- no --> FAIL["Target.NoMatch<br/>TunnelState.Failed, requests fail closed"]
    MATCH -- yes --> CUR
    FILES --> CUR["Current server<br/>FILES: device.net.tunnel.current<br/>PROVIDER: device.net.tunnel.provider.current"]
    CUR --> START["Tunnel.start(WireGuardConfig)<br/>Windscribe: the port that answered last first,<br/>device.net.tunnel.windscribe.port, then its other ports"]
    R1["App start<br/>device.net.tunnel.rotate.start"] -- random server --> CUR
    R2["New playback session<br/>device.net.tunnel.rotate.video"] -- random other server --> CUR
    R3["Every N minutes, once no video is open<br/>device.net.tunnel.rotate.minutes"] -- random other server --> CUR
    R4["3 consecutive 429 or 403 from one host<br/>BlockSwitch"] -- "next server, round robin, retry once" --> CUR
```

How the provider server list is fetched, and how a Mullvad device takes and frees one of the 5 slots:

```mermaid
sequenceDiagram
    participant U as Settings Network
    participant L as TunnelProviders
    participant T as TunnelControl
    participant M as Mullvad API
    participant P as Provider server list
    U->>L: TunnelProviders.addMullvad(accountNumber)
    opt the secret store refuses
        L-->>U: SECRET_NOT_STORED, nothing changes
    end
    opt an account is already stored
        L->>M: TunnelProviders.remove calls removeDevice to free its slot
    end
    L->>M: MullvadApi.login over Route.OUTSIDE_TUNNEL
    M-->>L: device id and addresses, or MAX_DEVICES_REACHED when 5 slots are taken
    L->>P: fetchProviderServers over Route.OUTSIDE_TUNNEL
    alt list fetch failed
        L->>M: removeDevice frees the slot
    else the secret store refuses to seal the account
        L->>M: removeDevice frees the slot
    else list stored
        L->>L: set TunnelRelaysPref with the fetch time, TunnelProviderPref and TunnelSourcePref PROVIDER
    end
    Note over L,P: once the tunnel is Up later fetches go through it
    T->>T: apply(Target.Provider) once the tunnel is Up
    T->>L: TunnelProviders.refreshRelays()
    opt the list is RELAY_REFRESH_MILLIS (24 h) old or older
        L->>P: fetchProviderServers through the tunnel
    end
    U->>L: TunnelProviders.remove()
    L->>M: removeDevice frees the slot
```

Where the binary comes from (`WireproxyTunnel` takes it from a `binary` lookup, and `available` is true when that file is executable):

| Platform | Source | Found at run time |
| --- | --- | --- |
| Flatpak | module `wireproxy` in `packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml`, sha256 per architecture | `/app/bin/wireproxy` |
| AppImage | `scripts/package/libmpv.sh`, sha256 per architecture | `wireproxy` on the `PATH` that `packaging/appimage/AppRun` sets |
| Windows | `FetchArchive` task in `desktopApp`, sha256 | `resources\wireproxy.exe` in the app folder through `-Dtyba.wireproxy` |
| macOS | `FetchArchive` task in `desktopApp`, sha256 per architecture | `resources/wireproxy` in the app folder through `-Dtyba.wireproxy` |
| Android | `FetchArchive` task in `androidApp`, sha256 per ABI | `libwireproxy.so` in `nativeLibraryDir` |
| Dev run | none | `wireproxy` on `PATH` |

iOS lets no app start a program, so the iOS app links wireproxy's code instead ([ADR 0009](adr/0009-one-app-network.md)): `iosApp/tunnel` is a Go module over wireproxy 1.1.3 and wireguard-go, which `scripts/ios/tunnel.sh` builds as a static library in an Xcode build phase, with the versions and hashes of its `go.mod` and `go.sum`.

- It takes the same config as the child process, in memory, and exports three C functions: `tyba_tunnel_start` waits until the server answers the `CheckAlive` ping and returns the SOCKS5 port, `tyba_tunnel_resume` opens the sockets again after iOS suspended the app, SOCKS5 on the same port, and agrees new keys with the server, which drops the old ones after 3 minutes, and `tyba_tunnel_stop` also ends a start that still waits.
- `LibraryTunnel` (common) is the `Tunnel` over it: it looks the endpoint up with the app's resolver, makes a login for each start, waits up to 15 s, and stops the library when a start is cancelled. The library picks the port. Swift gives Kotlin the three functions (`LinkedWireGuard.swift`, `WireGuardClient`).
- The sockets open again whenever the app runs after a pause: on return to the screen, when iOS starts or wakes it for a task or a transfer, and when playback goes on from the lock screen, the picture-in-picture window or after a call (`resumeTunnel`). Until then requests fail. A tunnel whose port cannot be taken again, that was still starting or that had failed starts anew (`TunnelControl.goOn`).
- The server's IPv4 address is preferred, so on a mobile network with IPv6 alone a server that has both may not be reached.
- What iOS does by itself does not use the tunnel. A download with the tunnel on therefore stays with the app off the screen ([downloads](downloads.md#off-the-screen-on-ios)), and a tracker's sign-in window has the system's own connection.
- One tunnel runs at a time. Its SOCKS5 port asks for the login and serves connections only (no `BIND`, no `UDP ASSOCIATE`). It writes no log, and the reason it gives for a refused config quotes no key. A packet size (`MTU`) outside 576 (1280 with IPv6) to 1668 bytes becomes the nearest one inside.
- wireproxy's own servers end the process on an error, and wireguard-go's `netstack` may when a tunnel closes under traffic. So the module has its own server and a changed copy of `netstack`.
- The licences are in `docs/licenses/tunnel-ios.txt`, which the app carries.

## Cache instead of the source

- A fresh cached page is the answer: within its window the source is not called; past it, the cached page is drawn and the fetch replaces it. A row stamped ahead of the device clock is not fresh.
- Two synced settings under Settings > Notifications & refresh > Refresh: **Reuse pages for** (Never, 15 min, 30 min default, 1 h, 3 h) covers channel tab first pages (with their cursor), Explore section first pages and, in memory only, the pages read on the way to a [neighbouring entry](library.md#shelves-and-series); **Reuse channel headers for** (Never, 6 h, 1 day default, 1 week) covers channel headers and Explore's section list. Never means always ask the source.
- Explore pages live in `channel_cache` with the source as owner (empty `creatorId`, keys `explore:sections` and `explore:feed:<section>`) and travel with the feed cache sync type, so a peer's fetch serves this device. A built-in source can keep its pages out of it (`BuiltInSources.keepsPages`), as Telegram does.
- Pull-style refreshes still ask the source: a channel page's refresh, feed refresh rounds, every page after the first that a list loads.
- Rebuildable files go to the platform cache dir (`CacheDir`: `$XDG_CACHE_HOME/tyba` or `~/.cache/tyba` on Linux, in the Flatpak `~/.var/app/<id>/cache/tyba`; `%LOCALAPPDATA%\Tyba\Cache` on Windows; `~/Library/Caches/Tyba` on macOS; Android's `cacheDir`): images (Coil, 256 MB), converted subtitles, podcast transcripts.
- Extension WebView session headers are attached at use time, not stored in cached results: Coil's interceptor adds missing `Cookie` and `User-Agent` only for image requests tagged with the owning extension id and allowed by its policy, and its network client re-resolves them on every redirect hop; `Pages.headers`, `Streams.playerHeaders` and `BookContent.headers` merge allowlisted session defaults for `webview` extensions when the extension set no explicit header (explicit values win, cookies must match every URL the header map is used for). Ktor download/fetch, EPUB and subtitle transfers and Android Media3 playback also resolve session headers per redirect hop and drop them for disallowed hosts or non-matching cookies while explicit extension headers are preserved. A redirect from HTTPS to HTTP fails a request of these clients, as it does by default in Ktor. Desktop mpv (source, extra audio, subtitles and HLS/DASH resources) routes `ExtensionRequestHeaders` through the direct loopback `SessionMediaBridge`, which keeps per-hop headers out of mpv and rewrites manifests, while its non-session media keeps the static explicit-header path; ffprobe and ffmpeg get every item's headers from the `DownloadBridge`. Clearing the session immediately stops those headers without resurrecting them from a cached page or download.
- At start and then once a day (`pruneCaches`, from `AppStartup`), `channel_cache` rows (by `fetchedAtMillis`), `text_variants` rows (the cached title and description of an item or a series per language, [docs/library.md](library.md#languages-and-titles), and what is remembered of an [RSS feed](#rss-feeds-that-did-not-change), by `fetchedAtMillis`) and the converted subtitle and podcast transcript files older than 30 days are pruned, except the cached series of a saved work, which holds its age rating; images stay under Coil's 256 MB limit. Search stays in memory (10 min), bounded to the last 64 lists.
- A new upload can take up to the page window to show on a channel page unless the user refreshes; the feed is unaffected.

### RSS feeds that did not change

A round asks for every due RSS feed, but reads and writes only one that changed (`RssFeeds.refresh` in `Rss.kt`, `FeedChecks.kt`, both in `sharedLogic/src/commonMain/kotlin/feed/`).

- Unchanged is a 304 to the `ETag` and `Last-Modified` of the last answer, sent back as they came, or a body with the same SHA-256. The second catches a server that ignores validators or changes a tag with the compression. A feed that writes the current time into its body changes every time and is read in full.
- What was read is a `FeedCheck`: parser version, body hash, number of rows, a hash of their ids and the time stamped on them, and the validators with the address that gave them. It is one `text_variants` row per feed (the feed URL as the series, an empty language), saved in the transaction that writes the feed rows. That table stays on the device: `channel_cache` syncs, and a peer would then take rows it lacks for written and show this device's validators to the server.
- The whole feed is read again when `FEED_PARSER_VERSION`, a smart playlist's rules or the hidden words changed, when a row it wrote is gone or stamped apart from the others (pruned, unfollowed and followed again, restored), when a peer's row brings other content (`SyncStore.apply` then drops the `FeedCheck`; new times alone keep it, or two synced devices would keep each other reading feeds in full), when a publish time was cut to the present, and when the user reloads one subscription.
- An unchanged round still sets the last refresh, clears the error, completes a pending baseline and counts as refreshed. Its rows are stamped as fetched once a week ([library.md](library.md#feed-refresh)), or every round when some have no publish time, since those are ordered by it.
- **Privacy.** A server can put an id into a validator and know a device again at another address. So no validator is sent, or kept from an answer, while a proxy or the tunnel is on or the stored settings have not applied (`AppNetwork.addressHidden`); the body hash still saves the parsing and the writing. On a direct route they last 24 hours, counted from the first answer when a server gives another one each time, then the feed is asked for without them, which also ends a server's wrong 304. One from a request during which the route changed is not kept. A validator goes only to the address that gave it, never to another hop of a redirect.

Image cache entries also belong to one extension: before Coil reads or writes its caches, the interceptor namespaces a tagged image's memory cache key extra and disk cache key by the owning extension id, including an explicit disk key or the default URL key, even when the session lookup adds no headers. Explicit memory keys are namespaced the same way, so two extensions never share a cached image for the same URL, while untagged and local image requests keep Coil's default keys. A merged `Pages.headers`, `Streams.playerHeaders` or `BookContent.headers` map keeps its `ExtensionRequestHeaders` context when shared defaults are empty but the session could still supply a default for a specific URL or redirect hop; empty sessions and sessions whose headers are all overridden by explicit values stay plain maps, and each hop still resolves headers against its own URL and the extension's policy.

Requests for one image that run at the same time share one download (`SharedDownloads` in `ui-core`), by that same disk cache key, so a picture is downloaded once however many views ask for it and never shared between two extensions. The first request downloads, the others wait and read the disk cache. When the first is cancelled, another starts the download again from its beginning; when it fails, only it fails and one other tries. A request that has waited out two failed downloads tries by itself, so a host that never answers fails every request within three timeouts, however many there are.

How opening a channel or Explore page decides between the cache and the source (`SourceCalls.read` in `extension/SourceCalls.kt` and `isFresh` in `SourceCache.kt`; `SourceCalls.cachedOrFetch` for the one-read case):

```mermaid
flowchart TD
    OPEN["Open a channel or Explore page"] --> KIND{"How is it asked?"}
    KIND -- "pull-style refresh or a page after the first" --> SRC["Call the source"]
    KIND -- "first page" --> ROW{"channel_cache row for<br/>source, owner and key?"}
    ROW -- "none or JSON no longer decodes" --> SRC
    ROW -- "found" --> WIN{"Which window?"}
    WIN -- "channel header or explore:sections" --> HDR["cache.reuseHeaders<br/>ReuseHeadersPref"]
    WIN -- "channel tab or explore:feed:section" --> PGS["cache.reusePages<br/>ReusePagesPref"]
    HDR --> AGE
    PGS --> AGE
    AGE{"isFresh: age = now - fetchedAtMillis<br/>is not negative and under the window,<br/>and the row is not older than titlesStaleBefore?"}
    AGE -- "yes" --> SERVE["Serve the row, no call to the source"]
    AGE -- "no: older, Never, or stamped ahead of the clock" --> DRAW["Draw the cached row<br/>Cached.fresh is false"]
    DRAW --> SRC
    SRC --> STORE["write: channel_cache put with the Clock"]
    STORE --> SHOW["Replace the drawn page in place"]
```

## Secrets at rest

Secret settings are sealed below `Pref` ([ADR 0023](adr/0023-secrets-sealed-at-rest.md)), so `PrefStore`'s `pref`, `prefState`, `prefValue` and `set` read and write them as before.

- Secret keys (`isSecretKey`, the one list): `device.net.tunnel.servers`, `device.net.tunnel.provider`, `device.net.proxy.user`, `device.net.proxy.password`, `device.trackers.<service>.account`, `device.ext.<id>.secret.<key>`, the extensions' WebView cookies `device.ext.<id>.webview.cookies` (a value that does not open reads as no cookies, so the user signs in to the site again), `device.sync.identity`, `device.telegram.key` and `device.telegram.session`. `SecretKeysTest` fails a setting whose key has a credential word in it (password, secret, token, account, identity, user, provider...) unless it is on the list or exempted there with a reason; the lock's PBKDF2 hash is exempt.
- `SecretVault` (common) seals and opens bytes bound to associated data, the setting's key, and reports its `store` (`SecretBackend`: `ANDROID_KEYSTORE`, `SYSTEM_KEYRING`, `KEYCHAIN`, `WINDOWS_DATA_PROTECTION`). `AesGcmVault` takes its store and does AES-256-GCM (random 96-bit nonce, 128-bit tag) under a 32-byte key a platform store keeps as bytes; a store with its own cipher, such as Android Keystore, implements `SecretVault` itself. A vault goes to `PrefStore(db, scope, secretVault)`; a platform module binds `SecretVault` when it has a store, and `coreModule` passes `getOrNull()`, so every platform has one: `iosModule` binds `keychainVault` (`iosApp`), `androidModule` binds `KeystoreVault`, and `desktopModule` binds the vault `desktopSecretVault` picks by OS (libsecret on Linux, the Keychain on macOS, DPAPI on Windows). Another desktop OS runs on plain text.
- Android (`androidApp`, `KeystoreVault`, bound in `androidModule`): AES-256-GCM in the Android Keystore under a non-exportable key (alias `tyba.secrets.v1`, purpose encrypt and decrypt, randomized encryption), in StrongBox when the device has one and in the TEE otherwise. The key is not bound to user authentication, since the tunnel and sync open secrets in background work. It is made on the first seal, never at start-up. A missing key (data restored to another device) or one the Keystore permanently invalidated is a lost key: what it sealed does not open, and the next seal makes a new key. Sealed bytes have the same layout as `AesGcmVault`'s; the nonce comes from the Keystore. Jetpack Security Crypto is not used (deprecated). Backups stay off (`allowBackup="false"` and the exclusion rules), and Keystore keys never leave the device anyway. Robolectric has no Keystore, so `KeystoreVaultTest` runs the vault over a software key; the real Keystore is a manual check on a device.
- Linux (`desktopApp`, `secrets/`): an `AesGcmVault` whose key is one libsecret item (schema `io.gitlab.marcosfariasdev.tyba.SecretVault`, attribute `purpose` = `settings-key`, Base64), read once per run and made on first use. In the Flatpak libsecret keeps it in the app's own keyring file (`~/.var/app/<id>/data/keyrings/`), encrypted under the per-app master secret `org.freedesktop.portal.Secret` hands it, so the manifest needs no `--talk-name`; outside the Flatpak the Secret Service (`org.freedesktop.secrets`: GNOME Keyring, KWallet) holds it. A locked collection prompts once; an item that stays locked (a dismissed prompt) is never overwritten. Two first starts make one key: the item is made under a lock file (`tyba-vault.lock` in `XDG_RUNTIME_DIR`, or in the data dir when that cannot be written and in the Flatpak, whose runtime dir is private to each run) and looked for again once the lock is held. Any failure to get the key (a dismissed prompt, a locked item, a Secret Service that does not start) makes the vault fail until the next run, without prompting or waiting on D-Bus again. At start a D-Bus check decides the state: no Secret portal backend in the Flatpak, no Secret Service running or activatable outside it, or no libsecret, means no vault (`PLAIN`). The start waits 3 s at most for that check, and no answer counts as a store, so secrets are refused rather than stored in plain text if there is none. libsecret rather than dbus-java: the portal passes the secret through a file descriptor, which dbus-java's JDK socket transport cannot carry.
- macOS (`desktopApp`, `secrets/KeychainVault.kt`): the key is a generic password item in the login Keychain (Security.framework over JNA; the unsigned portable app cannot use the data protection keychain, so switch to it once the app is signed). `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly` is set, but the file-based login keychain may ignore it (Apple TN3137), so it is not claimed as enforced. A denied or cancelled prompt makes the vault unavailable and is cached for the run, so it is asked once per run. Windows (`secrets/DpapiVault.kt`): the key is kept protected by DPAPI (current user; the entropy is a public constant that ties the blob to this use and keeps out no other program of the same user) in `vault.key` next to the database; a blob DPAPI says does not open (the data copied to another user or profile, damaged bytes: `ERROR_INVALID_DATA`, `ERROR_INVALID_PARAMETER` or `NTE_BAD_KEY_STATE`) is "key lost": the old `vault.key` is set aside as `vault.key.lost-<millis>` (the newest 3 kept, older ones deleted) and a new key is made, and opens try `vault.key` then those set-aside blobs so a key opens again if the data goes back to its user. Any other DPAPI error, such as a user profile that is not loaded, leaves `vault.key` in place and is a failed store, cached per run. On both, a failed store shows as `UNAVAILABLE`: secret writes are refused rather than stored in plain text.
- iOS (`iosApp`, `KeychainVault.kt` over `storedKeyVault`): the key is a generic password item, `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly` and not synchronizable, so it is in no iCloud Keychain and restores to no other device. Only "no such item" makes a key; any other status is `UNAVAILABLE` and asked again at the next use, and two are told apart: a device not unlocked since it started (`SecretFailure.LOCKED`) and an app signed without a keychain access group (`NOT_ENTITLED`). The query names no group, so the item goes to the app's own default one, which the profile that signs the `.ipa` gives; the simulator's build gets one from `iosApp/Tyba/Simulator.entitlements`.
- A sealed row is `sealed:1:` and the Base64 of what the vault sealed; the number is the format's version. `SecretSettings` seals on write and opens on read, and keeps opened values in memory by key and sealed text, so `prefRows` does not call the store again on every settings change.
- Start-up (`sealPlainSecrets`, first in `AppStartup.start`) seals the plain secret rows and sets `device.secrets.scrubPending` in one write transaction. While that mark is set it scrubs: `PRAGMA wal_checkpoint(TRUNCATE)`, `VACUUM` and the checkpoint again, so neither `tyba.db` nor its `-wal` keeps a plain copy. A checkpoint reports a reader holding the WAL as busy in its row rather than failing; then, or on a crash or an error, the mark stays and the next start scrubs again. Without a vault nothing is sealed.
- `SecretVaultException.reason` says why a seal or an open failed. Only `DOES_NOT_OPEN`, from a store that answered, means the value is lost; after any other reason it may open later.
- A sealed value that does not open (a reset keyring, data restored on another device, a value copied under another key) reads as unset, and `set` overwrites it. It is never deleted, so a store that comes back opens it again.
- `PrefStore.secretState` is the model a screen shows: `SEALED`, `PLAIN` (no store on this device: plain text, guarded by the platform's file isolation) or `UNAVAILABLE` (the store failed a seal or an open, until one succeeds again, or sealed rows exist and this device has no store), `failure`, why the store failed, `unreadable`, the keys whose sealed value does not open, and `withheld`, those the store cannot be asked for now, which may open later. `PrefStore.secretStore` names the vault's store, or null without one.
- Settings › Privacy & security › App lock has a Secrets row: it names the store when sealed, and shows a warning with an icon for `PLAIN` or `UNAVAILABLE`, which says to unlock the device for `LOCKED` and that the app's signature gives no access for `NOT_ENTITLED`. When `unreadable` is not empty, a note below the row lists the affected places grouped by the key's `secretGroup` (`device.net.` Network: proxy and tunnel, `device.trackers.` Trackers, `device.ext.` Extensions, `device.telegram.` Telegram, anything else Other), and the Network and Trackers sections mark the affected sign-in rows with a line to enter the sign-in again. A `withheld` sign-in is never listed there; its row says that it is kept and works again after the store is unlocked and tyba restarted.
- A write never goes in plain text where it should be sealed: with a vault, a failed seal throws `SecretVaultException` and writes nothing; without one, writing a key whose row is sealed throws too. The sync identity, which the app makes by itself, lasts for the run instead ([sync.md](sync.md#trust)). Setting the default still deletes the row. Where the user enters a secret for the network or an extension (the proxy login, an imported tunnel server, a provider account, an extension's secret), `secretRefusal` turns the exception into its reason: the settings stay as they were (a proxy address is not stored without its login, and an account the store would refuse registers no device), and the screen says it was not saved and why. A Secrets restore skips only the keys it cannot seal again and names them in `RestoreResult.skippedSecrets`. The WebView session writes its cookies through the same path; a seal that fails there is logged and nothing is written.

How a secret setting is read and written:

```mermaid
flowchart TD
    W["set(pref, value)"] --> K{"isSecretKey?"}
    K -->|"no"| P["plain row"]
    K -->|"yes"| V{"vault?"}
    V -->|"yes"| S["vault.seal(value, key)"]
    S -->|"sealed"| R["row sealed:1:..."]
    S -->|"throws"| E["SecretVaultException, nothing written"]
    V -->|"no"| O{"row already sealed?"}
    O -->|"yes"| E
    O -->|"no"| P
    G["prefValue, pref, prefRows"] --> Q{"row starts with sealed:1:?"}
    Q -->|"no"| A["the stored text"]
    Q -->|"yes"| B{"opens with the vault?"}
    B -->|"yes"| C["the opened value"]
    B -->|"no, or no vault"| U["unset: the default"]
```

## Decisions

- [0009: One app network for the proxy, DNS-over-HTTPS and tunnel](adr/0009-one-app-network.md)
- [0023: Secret settings are sealed at rest with a key from the platform's secret store](adr/0023-secrets-sealed-at-rest.md)

AI translation generations have a local history separate from the cache. Each event snapshots the work (its type, cover, address, age rating, creator and place in its series), field, language pair, provider, actual model and credential alias and version, without credential material. Cache entries point to their original event; replacing a cached result leaves earlier events intact. Deleting an event removes its cache entries, and clearing history removes all of them. A third table counts the requests of each day by provider and model. None of the three participates in sync or backup.
