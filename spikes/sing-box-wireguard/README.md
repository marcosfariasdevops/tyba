# Spike: sing-box as the WireGuard engine (#1178)

Throwaway. It runs Tyba's tunnel through sing-box (a `mixed` inbound with a username and password, and a `wireguard` endpoint) next to wireproxy, the engine Tyba ships, and compares binary size, start time, memory and failure reporting. The decision is in [ADR 0009](../../docs/adr/0009-one-app-network.md).

## Setup

- Engines: sing-box 1.14.9 as released (linux-amd64, every build tag), sing-box 1.14.9 built from the release tag with only `with_gvisor,with_wireguard` (the smallest build that has the endpoint; Go 1.27.5, the release's `-trimpath -s -w` flags), and wireproxy 1.1.3, the version Tyba pins.
- Configs: wireproxy gets what `WireGuardConfig.wireproxyConfig` writes (`CheckAlive`, `ResolveStrategy = ipv4`, a SOCKS5 login); sing-box gets the same interface and peer, DNS to 1.1.1.1 inside the tunnel, `ipv4_only`, and the same login on its `mixed` inbound (see `sing_box_config` in measure.py).
- Peer: a second sing-box with a `wireguard` endpoint listening on 127.0.0.1, which forwards what it receives to the host. No root, TUN device or provider account. A local HTTP server on the host's address is the destination; the readiness probes reach the internet through the peer.
- Host: Fedora 45 VM, x86_64, 10 CPUs, warm page cache, 10 runs per engine, medians.

Downloads, each in its own empty directory and checked before use:

```sh
gh release download v1.14.9 -R SagerNet/sing-box -p 'sing-box-1.14.9-linux-amd64.tar.gz' -p 'sing-box-1.14.9-android-arm64.tar.gz'
gh attestation verify sing-box-1.14.9-linux-amd64.tar.gz -R SagerNet/sing-box   # Sigstore provenance, build.yml on stable, 45705f2
gh release download v1.1.3 -R windtf/wireproxy -p 'wireproxy_linux_*.tar.gz' -p checksums.txt
sha256sum -c --ignore-missing checksums.txt                                       # wireproxy publishes checksums only
git clone --depth 1 --branch v1.14.9 https://github.com/SagerNet/sing-box.git    # HEAD is 45705f2, the attested revision
cd sing-box && CGO_ENABLED=0 go build -trimpath -tags with_gvisor,with_wireguard,badlinkname,tfogo_checklinkname0 \
    -ldflags "$(cat release/LDFLAGS) -s -w -buildid=" -o sing-box-min ./cmd/sing-box   # GOOS=android GOARCH=arm64 for Android
python3 -I measure.py --sing-box "sing-box minimal=<bin>" --sing-box "sing-box release=<bin>" --wireproxy <bin> --runs 10
```

## Results

The full output, with each failure's last log lines, is in [results-linux-amd64.md](results-linux-amd64.md) (clients give up after 30 s, sing-box logs at INFO) and [results-failures-linux-amd64.md](results-failures-linux-amd64.md) (`--failures-only --client-timeout 200 --log-level debug`, which shows each engine's own timeout and sing-box's handshake retries).

| | wireproxy 1.1.3 | sing-box minimal | sing-box release |
|---|---|---|---|
| linux-amd64 binary | 10.4 MB (4.1 MB gzip) | 41.6 MB (14.9 MB gzip) | 82.0 MB (27.8 MB gzip) |
| android-arm64 binary | 9.6 MB (linux-arm64, static) | 43.6 MB (14.4 MB gzip) | 83.4 MB (25.8 MB gzip) |
| Listening after spawn | 5.6 ms | 26.6 ms | 31.5 ms |
| First answer through the tunnel | 7.6 ms | 31.9 ms | 33.1 ms |
| RSS idle | 13.1 MiB | 39.1 MiB | 55.2 MiB |
| RSS after a 16 MiB download | 46.7 MiB | 49.0 MiB | 65.7 MiB |

The release sing-box also ships `libcronet.so` (12.4 MB) for its naive outbound. Start times are to the SOCKS port and to the first HTTP answer from the host through the local peer; Tyba's readiness check is not comparable across engines (wireproxy pings 1.1.1.1 for `/readyz`, 82 ms; sing-box has none unless its Clash API runs, whose delay test could replace `CheckAlive` at the cost of a second listener, so the spike fetches a 204 page through the tunnel, 266 ms, DNS included).

Failure reporting:

| Failure | wireproxy | sing-box |
|---|---|---|
| Malformed private key | exits 1 at once: `invalid base64 string` | exits 1 at once: `decode private key: illegal base64 data` |
| Silent endpoint or wrong server key | keeps running, `/readyz` not ready, `CheckAlive` ping timeouts at ERROR, handshake retries at DEBUG; a connection waits 127 s, then SOCKS reply 4 | keeps running, handshake retries at DEBUG only; a connection waits 127 s, then SOCKS reply 1 and `operation timed out` at ERROR |
| Closed port behind the tunnel | SOCKS reply 5 (connection refused) in 1 ms, nothing logged | SOCKS reply 1 in 1 to 4 ms, `connection was refused` at ERROR |
| Unknown name | SOCKS reply 4 after 5 s, cause not logged | SOCKS reply 1 in 93 ms, `NXDOMAIN` at ERROR |

Both run wireguard-go on gVisor's netstack, so a dead tunnel behaves the same: the 127 s is gVisor's TCP connect timeout, and only Tyba's 15 s readiness deadline tells the user sooner. sing-box logs why each connection failed; wireproxy answers with more specific SOCKS codes but logs only its ping failures. Neither logs a failed handshake above DEBUG.

## Android

Unmeasured: no device or emulator was run. From the release and the source:

- The CLI path stays what Tyba does for wireproxy: the android-arm64 release binary (an NDK PIE) goes into `jniLibs` per ABI and runs from `nativeLibraryDir`. Each ABI then carries 26 to 29 MB compressed instead of 4 MB (14 MB with the minimal build, which Tyba would then have to build with Go), about 90 MB more in the universal APK. `useLegacyPackaging` also extracts it at install, so the device stores 83 MB (44 MB minimal) instead of 9.6 MB.
- `libbox` (in-process) is published only inside SagerNet's own apps: the release has no AAR, and building one needs Go, the NDK and SagerNet's gomobile fork (`make lib_android`), the Go build ADR 0009 keeps out. Its `PlatformInterface` has 27 methods shaped around `VpnService` (`OpenTun`, interface and neighbour monitors), most of which a proxy-only app would stub.

## Not measured

Throughput and latency against a real provider (no WireGuard credentials here), the Windscribe cases of this milestone, Android start time and memory, Windows and macOS, battery, behaviour across a network change or a server switch, and a long run. The memory figures are one process on one host.
