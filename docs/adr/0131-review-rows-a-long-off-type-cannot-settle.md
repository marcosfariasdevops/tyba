# 0131: Review the rows a long-off type cannot settle

Status: accepted, 2026-11-30. Issue #425. Amends [0113](0113-sync-log-follows-the-tables.md).

## Context
- A type turned back on after the tombstone lifetime is re-pulled without trusting its local copy (ADR 0113). Once a peer's full pull is in, a row that peer wrote last and no longer has was deleted by its author and goes.
- Every other distrusted row, written here or by a third device, was trusted again and sent. A row deleted elsewhere meanwhile came back on every device, and nobody was asked.
- Nothing on the device can tell those rows apart: the tombstone that would have said so expired.

## Decision
- **The rows wait.** After the first peer's full pull, a distrusted row that the author rule does not remove awaits review: it stays here and is not sent. Its log entry keeps its author and takes timestamp -1, below every real one, so any peer's row or tombstone still wins over it and settles it, and the senders, which send only timestamps above 0, leave it out. It waits with no expiry, across restarts.
- **One notice per type** on the Devices page (What this device syncs): how many rows, the type, and the devices that last changed them (this device, a paired device, or a removed one). It offers Restore all, Delete all (confirmed first) and Review, a list in the adaptive dialog (ADR 0126) to restore or delete each row.
- **Restore** trusts the row again with this device's next tick and a new number, as a local edit, so it goes out to every peer. **Delete** deletes it here through the triggers, so it and the children its delete cascades to leave tombstones and the delete travels.
- **Proof still settles rows.** A later peer's full pull removes, without a tombstone, a row under review that it wrote last and no longer has. A local edit of a row under review logs it anew and sends it; a local delete sends its tombstone.

## Alternatives
- **Trust them again silently** (ADR 0113 as it was). Rejected: a row deleted elsewhere comes back without a word.
- **Delete them.** Rejected: a row written here or by a third device would be lost with no proof it was deleted.
- **One prompt per row, or one per peer.** Rejected: a long-off History can hold thousands of rows. Per type matches the switches the user turned, and the list still decides row by row.
- **A system notification.** Not now: the rows only wait, nothing is lost while they do, and the Devices page is where the type was turned back on.
- **A column or table for the review state.** Rejected: a database migration for a state the log's timestamp already expresses.

## Consequences
- Until the user answers, peers do not get the rows under review, and a peer that deleted one keeps it deleted.
- A fresh, empty peer's full pull still removes nothing; this device's rows of the type wait for review instead of going to it.
- The review state lives only in the log's timestamp: a build without this decision would neither list nor send rows at timestamp -1, so they would stay unsent until edited here or overwritten by a peer.
