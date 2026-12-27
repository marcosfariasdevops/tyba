# 0028: Torrents are an opt-in way to play, behind a layer of our own

Status: accepted

## Context
A torrent delivers a file; it is not a source of works. The person brings a magnet link or a `.torrent` file now, and an extension may name one later. It differs from every other request: the other participants see the device's address, and watching also uploads. Two engines ran behind one draft layer (#1638, `spikes/torrent-engine`). With a proxy or a tunnel on, TorrServer still announced the device to a UDP tracker, and jlibtorrent sent nothing outside.

## Decision
- The app talks to a torrent layer in its own terms: links, files, ranges, people, speed. Only an adapter knows the engine. Each adapter and the fake pass the same contract tests.
- The engine is jlibtorrent (MIT, over the BSD libtorrent), in the app's process, pinned by hash.
- Off by default. Turning it on says that others see the address and that watching uploads. While off, no engine runs and no port is open. A choice allows torrents only with a proxy or the tunnel.
- [ADR 0009](0009-one-app-network.md) holds: with a proxy, DNS-over-HTTPS or the tunnel on, the engine connects only through SOCKS5 and stops when that is down. What cannot go through is off, not sent directly.
- A link shows its files first; none is fetched until the person picks it.
- A downloaded file uploads until ratio 1.0, adjustable. A file only watched is deleted after playback, and its upload ends.
- The app ships no indexer, search or tracker list, and points at none ([ADR 0004](0004-extension-trust.md)). A torrent an extension names follows the same rules.
- Nothing about a torrent's content reaches crash reports or diagnostics.

The specification is in [docs/torrents.md](../torrents.md).

## Alternatives
- **TorrServer:** seeks faster, keeps a fixed cache and crashes apart, but leaks and weighs 25 MB against 7.
- **libtorrent4j:** the same library, without Linux arm64 and Intel Mac builds.
- **A helper over anacrolix/torrent:** a Go build in the repo, which ADR 0009 turned down.
- **A mandatory VPN:** the choice belongs to the person, who is told.

## Consequences
- A native crash in the engine takes the app down.
- Behind a proxy or the tunnel the DHT is off, so a magnet link without a tracker may find nobody.
- The engine cannot drop watched parts, so watching needs the whole file's room.
- Behind a proxy it keeps one UDP port open, which answered no probe.
- No iOS build: torrents are absent there.
- The engine was run on Linux x64 and on Android 10 and 15 x64 emulators. Windows, macOS and arm64 are unproven.
