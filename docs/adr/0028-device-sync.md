# 0028: Device sync is peer to peer, row by row, with no server

Status: accepted, 2026-11-20. Amends [0003](0003-extension-trust.md) and [0013](0013-restore-repo-trust.md). Issue #46. Amended by [0031](0031-selective-sync.md): each device picks the data types it syncs and can pause. Amended by [0039](0039-history-by-device.md): history and sessions record their device. Amended by [0102](0102-sync-on-battery.md): dial backoff, idle pings and batching, coordinated feed refresh. Amended by [0095](0095-sync-merges-same-named-rows.md): same-named groups, playlists and folders merge into the one with the smaller id. Amended by [0113](0113-sync-log-follows-the-tables.md): triggers at open, parent wins keep children, local retention, a type off past the tombstone lifetime re-pulls without trusting its copy.

## Context
The PRD has no server and no accounts, and named backups as "the future sync path". Users run tyba on several devices in any mix: two desktops, two phones, a tablet and a computer. Moving from one to another should feel seamless: the item and the queue the desktop was playing wait on the phone, settings match, and a feed the desktop refreshed shows on the phone without fetching it again. A backup file replaces data instead of merging it, and nobody wants to carry one around.

## Decision

### Topology
- **Every device is a full replica.** Two devices of one *sync group* that reach each other exchange what changed. There is no central server, relay or account. A device in the tray (desktop) is the always-on node; a headless node (NAS, Raspberry Pi) can come later.
- **Reach.** Devices find each other with mDNS (`_tyba._tcp`, jmDNS) on the local network. For a VPN that puts devices on one virtual network (Tailscale, ZeroTier, WireGuard, Headscale), which does not forward mDNS, a paired device can carry a manual address (`host` or `host:port`, a MagicDNS name works). No VPN-specific code.
- **Port** 47110 by default; a busy port falls back to a free one, which mDNS still announces.

### Trust
- **Identity.** Each device makes an EC P-256 key pair and a self-signed certificate on first use; its id is the SHA-256 fingerprint of the public key.
- **Pairing** is done once. One device picks the other from the discovered list, or types its address. Both connect over TLS without trusting the other yet, run a commit-then-reveal exchange of nonces bound to both certificates, and show the same 6-digit code. The user confirms on both that the codes match. A man in the middle cannot pick a key that matches a code it learns only after committing. QR codes need a camera library and wait (since [0030](0030-pairing-qr-and-network-check.md): a QR code of a link the system camera opens).
- **One sync group.** Pairing with any member joins the whole group: the member list (`sync_devices`) is itself synced, so the other members learn the new device. Removing a device deletes it for every member. Every connection after pairing is mutual TLS 1.3 that accepts only certificates in the list.
- **Extensions follow the group (amends 0003 and 0013).** A paired device is a device the user already trusts, so repos (with their pinned key), installed extensions and grants sync without the restore dialog. An extension row is applied only if its signature verifies against the pinned key of its repo and it passes the install rules: its id and version are the signed manifest's, it does not move an installed extension to another repo, and it is not older than the installed one. A repo whose key differs from the one pinned here is not applied. Manual installs (ADR 0009) stay on their device.

### Data
- **Row-level last writer wins.** SQLite triggers on each synced table write the primary key of every changed row to `sync_log`, with a hybrid timestamp (wall clock in ms, raised past the newest timestamp seen) and the writing device. Deletes stay as tombstones. A row from a peer replaces the local one when its (timestamp, device) is greater. Applying it writes the log entry with the original timestamp, so changes travel on through the group.
- **Delta by cursor.** Each device numbers its log entries (`seq`). A peer asks for everything after the last `seq` it got from that device, so a change made on C reaches A through B.
- **Global ids.** Rows with numeric ids (groups, playlists, playlist folders, bookmarks, media links (ADR 0071), queue entries) take random 63-bit ids, and a migration renumbers existing rows. Built-in playlists have fixed ids, and a synced playlist takes an id derived from its source and remote id, so two devices merge them instead of making two.
- **What syncs.** Synced settings (non-`device.` keys), subscriptions with their refresh times, groups and their members, media links (ADR 0071), playlists with their entries, folders and exclusions, bookmarks, history and part progress, watch sessions, the queue, repos, extensions and grants, and the feed cache (feed items, channel cache, item categories). A refresh on one device fills the others, and the smart refresh then sees those channels as fresh.
- **What stays.** Downloads (the files are local), extension storage, search history (already device-only), `device.` settings (lock, proxy, window) and the sync tables of this device (its key, peers, cursors).
- **Versions.** Devices exchange rows only when their database versions match. Otherwise the device list says to update the older one.
- **Tombstones** older than 90 days are dropped; a device away longer than that can bring back a row deleted meanwhile.

### Live state and handoff
- While two devices are connected, a change is sent within a second. The player already writes the position every 5 s.
- **Now playing** travels as a live message (item, position, playing or paused, device), not a row.
- **Handoff.** When a device opens with nothing playing and a peer has played something in the last 6 hours, its player gets that item and queue, paused at the peer's position. Pressing play there pauses the other device, which shows "Playing on <device>".
- **Android** syncs while the app is in the foreground and during the background new-upload check; Doze does not allow a server that runs all the time.

## Alternatives
- **Backup file exchange.** A restore replaces data instead of merging it, and has no live state.
- **cr-sqlite or Automerge.** Native extensions for every platform, or a document model that does not fit Room tables.
- **A relay or cloud account.** The PRD rules out a server.
- **Syncthing on the database file.** Two devices writing the same SQLite file corrupt it.
- **A PIN typed on the other device.** An attacker who relays the connection can brute-force a 6-digit code offline from what it relays. Comparing codes after a commitment does not have that problem.

## Consequences
- A device whose clock runs far ahead wins every conflict until the others catch up.
- Two devices editing the same row offline keep the later edit, and the queue edited on both keeps a mix of their rows.
- The first sync of a large feed cache sends a few MB, which is fine on a LAN.
- Restoring a backup on one device replaces the restored data on every device of the group: the restore is logged as new changes.
- While sync is on, a device announces its name and id on the local network and listens on its port. A device outside the group can learn that name, nothing else.
- Sync needs the INTERNET permission (Android has it) and multicast (`CHANGE_WIFI_MULTICAST_STATE`). The Flatpak already has `--share=network`.

## Amendment (2026-11-28): removals are recorded

- Removing a device writes it to the synced `sync_removed` table and deletes its `sync_devices` row.
- A member refuses a `sync_devices` row for a removed id, so a rename or hello on a member that has not seen the removal cannot bring it back.
- A member that learns of a removal closes that device's connection and forgets what it stored about it.
- Pairing with the device again clears the removal.
- The database version is 41, so every device updates together.

## Amendment (2026-11-28): synced extensions follow the install rules

An extension row is applied only if its signature verifies against the pinned key of its repo and it passes the install rules: its id and version are the signed manifest's, it does not move an installed extension to another repo, and it is not older than the installed one (issue #369).
