# 0007: Device sync is peer to peer, row by row, with no server

Status: accepted

## Context
The product has no server and no accounts. Users run tyba on several devices in any mix and expect the queue, settings and feed to follow them. A backup file replaces data instead of merging it, so it cannot be the sync path. Behaviour, protocol and limits are in [docs/sync.md](../sync.md).

## Decision
- Every device is a full replica. Devices of one sync group exchange what changed directly; there is no relay server, cloud or VPN-specific code.
- Trust is per device: a self-signed key identifies it, pairing needs both users to confirm the same code, and every later connection is mutual TLS that accepts only listed devices.
- Android and desktop use JSSE, and iOS Network.framework, behind a common transport interface for mutual TLS 1.3. Common code checks the peer identity after the handshake.
- Sync is row by row with last writer wins, driven by a change log that the database triggers write. Deletes are tombstones. Last writer wins has two exceptions. In `follow_states` higher generation wins, then a completed baseline, then the later baseline time. In `inbox_events` an acknowledgement wins over a pending row, and the earlier one over the later; an undo follows the later write.
- Extensions follow the group without the restore dialog, but each one still passes the signature and install rules.
- Sync is selective per device, and the switches never travel.
- A paired device may carry one source's traffic when that source blocks the requesting device. The route is per source and fails closed.

## Alternatives
- **Backup file exchange:** replaces instead of merging, no live state.
- **cr-sqlite or Automerge:** native extensions or a document model that does not fit Room.
- **A relay or cloud account:** ruled out by the product.
- **Syncthing on the database file:** two writers corrupt SQLite.
- **ktor-network-tls:** it would need the mutual authentication and self-signed certificate handling revalidated, which both platforms already share through JSSE.
- **A PIN typed on the other device:** brute-forceable offline from a relayed connection.
- **A full VPN exit node for blocked sources:** all traffic, needs a VPN app, not per source.

## Consequences
- A device whose clock runs far ahead wins every conflict until the others catch up.
- A device away for long can bring back a row deleted meanwhile; review catches it for turned-off types.
- A restore on one device propagates to the group.
- A reachable phone costs battery; the notification shows it.
- Devices on different database versions or protocols must update together.
