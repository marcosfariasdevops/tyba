# Torrent engine spike

Throwaway code for #1638. It runs two engines, [jlibtorrent](https://github.com/frostwire/frostwire-jlibtorrent) 2.1.3.5 and [TorrServer](https://github.com/YouROK/TorrServer) MatriX.149, behind one layer of Tyba's own, against a swarm on this machine with a generated video. Nothing here touches a public torrent.

**Result: jlibtorrent.** With a proxy or a tunnel on, TorrServer told a UDP tracker the device's own address. jlibtorrent sent nothing outside the route in the settings its adapter now uses.

## Parts

- `src/main/kotlin/layer`: the draft of the layer, which names no engine. `LoopbackServer.kt` stands in for #1629.
- `src/main/kotlin/jlibtorrent` and `src/main/kotlin/torrserver`: one adapter each.
- `src/main/kotlin/trial`: the same checks for either engine.
- `lab`: tracker, SOCKS5 proxy, a WireGuard server, players and packet capture.

Run `sh lab/fetch.sh`, `sh build.sh`, then `sh run.sh check <engine> <magnet or file> <original file>`. `lab/leak.sh` needs root, `tcpdump`, `wireguard-go` and `wg`; `lab/play.py` needs `mpv`.

## Measured, Linux x86_64, 2026-12-24

One participant, 1080p video at 5 Mbit/s, 40 ms of delay each way, through a SOCKS5 proxy. Two or three runs each, so read them as sizes and not as a benchmark.

| | jlibtorrent | TorrServer |
|---|---|---|
| Engine ready | 0.06 s | 5.2 s, of which most is a failed look-up of the public address (no internet in the lab) |
| First frame, 40 / 7.5 Mbit/s | 0.7 to 1.8 / 1.2 to 2.5 s | 0.6 to 0.9 / 1.0 s |
| Seek to data not there yet, 40 Mbit/s | 0.8 to 3.2 s | 0.8 to 1.1 s |
| Seek to data not there yet, 7.5 Mbit/s | 3.4 to 7.1 s | 2.9 to 4.0 s |
| Memory, app process and engine | 96 MB | 158 + 116 MB |
| Download size per platform | 6 to 7 MB | 25 MB compressed, 63 MB on disk |
| Temporary data | grows up to the whole file | stays in a 64 MB cache |
| 43 reads at random places and a whole download | bytes equal | bytes equal, but one run did not finish its download in 45 s and the cause was not looked for |

## Traffic outside the route

Each case ran in its own network namespace with every packet captured. The torrent has HTTP, UDP and WebSocket trackers, a web seed and a participant's address. Without a proxy the capture showed all of them, so it does see a leak.

| Case | jlibtorrent | TorrServer (`--proxymode full`) |
|---|---|---|
| SOCKS5 proxy | none | tracker announce over UDP, DNS, public address look-up |
| SOCKS5 proxy that carries UDP | none, once the DHT is off | not run |
| `wireproxy` over a real WireGuard | none | as with the proxy |
| Proxy down | none | as with the proxy |
| `wireproxy` stopped, or its server unreachable | none | not run |
| Blocked, and proxy, blocked, proxy while reading | none, and reading goes on | as with the proxy |

- With UDP allowed, jlibtorrent looked up the DHT's first names outside the proxy. The adapter keeps the DHT off behind any proxy.
- `wireproxy` 1.1.3 does carry UDP over SOCKS5, which its documentation does not say.
- Fixing the public address by option removes that look-up from TorrServer, not the tracker announce or the DNS.
- jlibtorrent keeps one UDP port open on every interface behind a proxy. It answered neither a DHT nor a uTP probe. TorrServer keeps a TCP one open.

## What the second engine changed in the layer

- A hybrid torrent had a different id in each engine. The layer now defines it: the v1 info hash when there is one.
- The engines number files differently, and TorrServer lists the padding files. The layer names a file by its path and leaves padding out.
- One changes the route in place, the other needs a new process. The layer asks for the change and says that open torrents survive it.

## jlibtorrent needs

- Once all it wanted has arrived and the others hang up, it never goes back to them, so the next episode waits for ever. The adapter adds the torrent again from its saved state, without checking the data.
- Deadlines alone made a seek take 12 s. The adapter keeps a short urgent window, a short request queue, and lets the reader that moved last lead.
- It cannot drop watched parts, so a long file does not play through with a temporary space smaller than the file. Choosing it gave that up: such a file does not start (#1642).

## Android

`lab/android.sh` ran the jlibtorrent half on GitHub's emulators, as a plain program without an app: Android 10 (4 KB pages) and Android 15 (16 KB pages), both x86_64. On both, the same reads and downloads came out equal to the files. The capture counted what went to the ports of the swarm and its trackers, and look-ups of the lab's names, not everything as on Linux. Outside the proxy: 0 through the proxy and 0 with the proxy down, against 44,171 and 64,917 on the direct run, which shows that the capture saw them.

## Not tested

Windows, macOS and arm64 (their builds exist and were only inspected), a real phone, the Flatpak, the public network with many participants, WebTorrent with a tracker that answers, IPv6, and playing to the end of a long film.

Left for the app's own adapter (#1640) and playback (#1642):

- Going from direct to a proxy or the tunnel with a torrent open. This adapter would keep the WebSocket trackers it had.
- An HTTP proxy and DNS-over-HTTPS, through a loopback SOCKS5 server.
- A player on Android: the emulators only read and downloaded.
- How many people are left behind a proxy. The lab had one.
