# Stream relay: load a blocked source through a paired device

Issue: #74 (https://gitlab.com/marcosFariasDev/tyba/-/work_items/74)
Branch: `feat/74-stream-relay`

## Goal
A source that blocks one device loads, plays and downloads through another paired device that is not blocked.

## Approach
[ADR 0037](../../docs/adr/0037-stream-relay.md). A byte tunnel over a new mutual-TLS sync connection (`Tunnel`/`TunnelOpen`, protocol 3), public hosts on 80/443 only; on the requesting side a loopback HTTP CONNECT proxy per peer, used by that source's OkHttp client, the player and downloads; a per-source route (off, automatic, always through a device) with one automatic retry on a block.

## Steps
- [x] ADR 0037, plan.
- [x] Core: `Tunnel` messages, protocol 3, relay switch, accepting side (members only, public address and port check, AppNetwork dial, limit of 16, per-peer count). Tests over loopback sockets.
- [x] Core: loopback CONNECT proxy whose upstream is a tunnel to a peer; `AppNetwork` client for a route. Tests.
- [ ] Core: per-source route, block detection, automatic retry through a connected relaying peer with the extension; extension fetcher, player and downloads of that source's items use the route. Tests.
- [ ] Desktop and Android: mpv/ffmpeg and Media3 use the route's proxy for that source's items; Android relays only on unmetered networks.
- [ ] UI: relay switch and tunnel counts in Settings › Devices; route per source; "Through <device>" in the player. Strings in every locale.
- [ ] GLOSSARY, STATE.md, PRD, docs.
