# 0037: A paired device can relay a source's traffic

Status: accepted, 2026-11-22. Amends [0028](0028-device-sync.md). Issue #74.

## Context
Some sources block a device by its address: a region lock, a rate limit after many requests, or a bot check on a cloud or VPN address. Another device of the same user, on another network or connection, is often not blocked. ADR 0028 connects the user's devices but carries only data, so the blocked device has no way to borrow the other one's connection.

Only looking up the stream on the other device is not enough: many sources sign their media URLs for the address that asked for them, so the blocked device would be refused when it fetched the media. The bytes have to go through the other device too.

## Decision

### The tunnel
- **A relay is a byte tunnel over a new sync connection.** The device that wants the relay dials the peer's sync port with mutual TLS, as for sync. Instead of the sync hello it sends `Message.Tunnel(host, port)`; the peer answers `Message.TunnelOpen` or `Message.Bye(reason)`, and after `TunnelOpen` the socket carries raw bytes both ways until either side closes it. One tunnel per upstream connection.
- **Only group members.** The peer accepts a tunnel only from a device in `sync_devices`, after the TLS handshake pinned its certificate; never during pairing.
- **Only the public internet, on 80 and 443.** The relaying device resolves the host itself and refuses loopback, private, link-local, carrier-grade NAT (100.64.0.0/10, which Tailscale uses), unique-local and multicast addresses, and any port but 80 and 443. A paired device can therefore not reach the relay's own network or its other services.
- **The relaying device dials like itself**: through its own proxy and DNS-over-HTTPS settings (`AppNetwork`, ADR 0024).
- **Bandwidth.** The tunnel copies bytes and does not buffer more than a socket buffer each way. TLS to the source stays end to end between the requesting device and the source: the relay sees host names and sizes, not content.

### On the relaying device
- **"Let my devices stream through this one"** (`device.sync.relay`, off by default). Off answers every tunnel with `Bye("relay off")`.
- **Android** relays only on an unmetered network, and only while sync runs (in the foreground, or in the background with "Keep this device reachable", ADR 0038).
- At most 16 tunnels at once; more are refused.
- The device list shows, on the relaying device, how many tunnels each peer has open.

### On the requesting device
- **A route per source** (`device.relay.<extension id>`): **off**, **automatic** (the default once relay is available), or **always through** a chosen device. It is a `device.` setting: which device is blocked differs per device.
- **What goes through the relay**: every request of that source, so the address stays the same from lookup to playback: the extension's HTTP requests, the player loading that source's items (Media3 on Android, mpv on the desktop), and the downloads of its items. Other sources and the app's own requests stay direct.
- **How**: a loopback HTTP `CONNECT` proxy on 127.0.0.1 with a random password per run (like the desktop bridge of ADR 0024) whose upstream is a tunnel to the chosen peer. OkHttp clients for that source take it as their proxy; mpv gets it as `http-proxy` and ffmpeg through the environment.
- **Automatic**: when a request of a source fails the way a block looks (HTTP 403 or 429, or an extension error saying it is blocked, a region lock, sign-in to confirm not a bot), the app retries that operation once through a connected peer that relays and has the extension installed, preferring the one that worked last for the source. When it works, the source stays on that peer for the rest of the run, and its items play and download through it. The player says "Through <device>".
- **Fail closed.** A route set to always through a device that is not connected fails the request with "<device> is not connected"; it never falls back to a direct request the user chose to avoid.

### Protocol
`Tunnel` and `TunnelOpen` are new messages; the protocol number goes to 3. A peer on an older protocol answers the tunnel with a version mismatch and is not offered as a relay.

## Amendment (2026-11-22, implementation)
- **How a device learns who relays.** A session carries a new `Message.Offer(relay, extensions, port)` both ways, sent at start and whenever it changes: whether the sender relays now (switch on and, on Android, an unmetered network), the extension ids installed there, and its listening port. The tunnel connection dials the address the peer's sync session comes from, on that port. The ADR named the extension check but not how the requester learns it; the installed list is per device, so it has to come from the peer.
- **The relaying side resolves, then dials the address it checked**, also through its own proxy, so a name cannot resolve to a public address for the check and a private one for the dial.
- **The retry wraps one extension call** (`callSource`): the route is read when the call starts, so a route through an absent device fails before any request. Batch calls over many items are not retried.

## Amendment (2026-11-22, proxy and pace)
- **A device with a proxy set does not relay.** To check that a target is public, the relaying device has to resolve the name itself, and that lookup would leave the device outside its proxy, against [0024](0024-proxy-and-dns-over-https.md) (a proxy covers every request). So while a proxy is set the device offers no relay and answers a tunnel with `Bye("proxy set")`; the relay row in Settings says why. This replaces "dials like itself, through its own proxy".
- **A device with a proxy set does not ask for the relay on its own either.** A peer's requests leave from the peer's address, around this device's proxy, so the automatic route never moves a source while a proxy is set here, and a source it moved before comes back to direct. A route the user set to always go through one device still does.
- **The relayed route keeps its own request pace.** A server limits the address that asks, so the pacer of a source is per host and per route: the 429s that slowed a source's direct requests do not slow its retry through a peer.

## Alternatives
- **Look up on the peer, fetch directly.** Fails for sources that bind media URLs to the address that asked.
- **Send the media through the sync session's frames.** Head-of-line blocking: a video would stall sync and handoff on the same connection, and the frames would have to be base64 JSON.
- **A full VPN exit node (Tailscale exit node).** Works without tyba, and the docs mention it, but sends all the device's traffic, needs a VPN app on both devices, and is not per source.
- **SOCKS5 on the loopback side.** mpv and ffmpeg speak only HTTP proxies (ADR 0024).

## Consequences
- The relaying device's upload caps the stream: fine on a LAN, slower over a VPN from outside.
- The relaying device uses data and battery for another device; it is opt-in and off on metered Android networks.
- The source sees the relaying device's address and, for the user, the two devices look like one.
- A desktop in the tray is the natural relay; a phone relays only while sync runs there.
