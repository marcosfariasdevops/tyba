# Device sync without a server: LAN and VPN, pairing, handoff

Issue: #46 (https://gitlab.com/marcosFariasDev/tyba/-/work_items/46)
Branch: `feat/46-device-sync`

## Goal
The user's devices (any mix of desktops, phones and tablets) keep one library: settings, subscriptions, playlists, history, the queue, extensions and the feed cache. Opening another device shows what the last one was playing, paused at the same spot. No server; LAN by mDNS, VPNs by manual address.

## Approach
[ADR 0028](../../docs/adr/0028-device-sync.md). Triggers record changed primary keys in `sync_log` with a hybrid timestamp; peers pull log entries after a cursor and apply row-level last-writer-wins. Transport is length-prefixed JSON frames over mutual TLS with pinned certificates; pairing compares a 6-digit code bound to both certificates.

## Steps
- [ ] ADR 0028, glossary, plan.
- [ ] Core: random ids and DB migration 20 (renumbering, fixed built-in and remote playlist ids), sync tables, triggers, seeding, hybrid clock, `changesSince`/`apply` with FK repair and extension signature check. Tests with two in-memory databases.
- [ ] Core: device identity (key pair, certificate), pairing code exchange, frame protocol, session (hello, version check, delta pull, live push, now playing). Tests over loopback sockets.
- [ ] Discovery: jmDNS announce and browse, manual addresses; the sync service started by both apps (Android: foreground and the new-upload worker; multicast lock).
- [ ] UI: Settings › Devices (this device's name, pair, code confirmation, device list with status, address, remove).
- [ ] Handoff: prepare a peer's item paused; pause on remote play with a "Playing on" notice.
- [ ] STATE.md, PRD, manual test list.
