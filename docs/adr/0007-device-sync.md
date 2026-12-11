# 0007: Device sync is peer to peer, row by row, with no server

Status: accepted

## Context
The product has no server and no accounts. Users run tyba on several devices in any mix and expect the queue, settings and feed to follow them. A backup file replaces data instead of merging it, so it cannot be the sync path. Behaviour is in [Device sync](../sync.md).

## Decision
- **Every device is a full replica.** Devices of one sync group that reach each other exchange what changed. Discovery is mDNS, with a manual address for VPNs. There is no relay server, cloud or VPN-specific code.
- **Trust.** Each device has an EC P-256 key and a self-signed certificate; its id is the SHA-256 fingerprint of the public key. Pairing runs a commit-then-reveal nonce exchange bound to both certificates and both users confirm the same 6-digit code, so a man in the middle cannot match a code it learns after committing. Pairing with one member joins the whole group (the member list `sync_devices` syncs; removals are recorded in `sync_removed`). After pairing every connection is mutual TLS 1.3 accepting only listed certificates.
- **Extensions follow the group.** Repos (with their pinned key), extensions and grants sync without the restore dialog, since a paired device is trusted. An extension row applies only if its signature verifies against its repo's pinned key and it passes the install rules (id and version are the signed manifest's, no move to another repo, not older than installed). Manual installs stay local.
- **Row-level last writer wins.** SQLite triggers write each changed row's key to `sync_log` with a hybrid timestamp and the writing device; deletes are tombstones (dropped after 90 days). A peer's row wins on a greater (timestamp, device). Peers pull by per-device `seq` cursor. Rows with numeric ids use random 63-bit ids. Devices sync only when their database versions match, and protocol 4 is current.
- **The log follows the tables.** Triggers are installed when the database opens and reconciled with the rows when stale. A tombstone is logged before the row goes, and a winning parent re-logs its children. History-like tables seed at their own time. Retention deletes are local and leave no tombstone. A type off past the tombstone lifetime is re-pulled without trusting the local copy; rows only the author rule cannot settle await user review at timestamp -1, unsent.
- **Selective, per device.** Each device switches data types and Handoff on or off, and can pause; switches are `device.` settings and never travel. Off means neither sent nor applied; turning on re-pulls in full and re-sends.
- **Same-named rows merge.** User groups, user playlists and playlist folders with the same trimmed, case-insensitive name merge into the row with the smaller id, with children moved and unioned. Bookmarks and media links are not merged by name.
- **Battery.** Dial backoff, idle pings, network policy, battery saver and a synced refresh lease limit cost.
- **Android reachability** is opt-in: a `connectedDevice` foreground service, not `dataSync` (limited to 6 hours a day on Android 15).
- **Stream relay.** A paired device can carry one source's traffic through a TLS-pinned tunnel on the sync port, limited to public hosts on ports 80 and 443, when a source blocks the requesting device. The route is per source and fails closed.
- Live state (now playing) travels as a message, not a row, and powers handoff.

## Alternatives
- **Backup file exchange:** replaces instead of merging, no live state.
- **cr-sqlite or Automerge:** native extensions per platform or a document model that does not fit Room.
- **A relay or cloud account:** ruled out by the product.
- **Syncthing on the database file:** two writers corrupt SQLite.
- **A PIN typed on the other device:** brute-forceable offline from a relayed connection.
- **A full VPN exit node for blocked sources:** all traffic, needs a VPN app, not per source.

## Consequences
- A device whose clock runs far ahead wins every conflict until the others catch up.
- Two offline edits of one row keep the later; an edit racing a same-name merge goes the way of an edit racing a delete.
- A device away longer than 90 days can bring back a row deleted meanwhile, which review catches for turned-off types.
- A restore on one device propagates to the group.
- While sync is on, a device announces its name and id and listens on its port.
- A reachable phone costs battery; the notification shows it.
- The relaying device's upload caps relayed streams, and it needs the INTERNET and multicast permissions.
- Devices on different database versions or protocols must update together.
