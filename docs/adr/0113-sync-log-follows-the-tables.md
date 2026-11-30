# 0113: The sync log follows the tables

Status: accepted, 2026-11-29. Issue #361. Amends [0028](0028-device-sync.md) and [0031](0031-selective-sync.md); supersedes the Sync point of [0043](0043-history-retention.md). Amended by [0131](0131-review-rows-a-long-off-type-cannot-settle.md): distrusted rows the author rule does not remove await the user's review, unsent, instead of being trusted again.

## Context
- The triggers that log changes were installed only when sync started. A migration that rebuilds a table drops its triggers, and one that adds a column leaves triggers whose logged row lacks it, so writes went unlogged, or logged without the new column, until the next start. Rows logged before a column existed kept the stale row for good, and a peer could not insert them.
- SQLite runs a cascade before the parent's AFTER DELETE trigger, so a deleted parent's children were logged first. A parent edited later on another device won over the tombstone but came back empty, because the children's tombstones beat the older child rows.
- Rows from before sync were all seeded at timestamp 1, so on the first pairing the device id, not the time, picked between two devices' history.
- History retention deleted through the triggers, so a device with a short retention emptied the history of every other device.
- Tombstones expire after 90 days. A type left off longer than that, turned back on, sent back rows its peers had deleted meanwhile.

## Decision
- The triggers are installed when the database opens, once sync has its state row, as well as when sync starts. When a table's triggers were missing or stale, its log is reconciled with its rows first: an entry whose row only lacks keys (or has keys the table no longer has) gets the current row and a new number with its timestamp kept; an entry whose row was edited gets a new timestamp; a tombstone whose row is back becomes live, and an entry whose row is gone becomes a tombstone.
- A row's tombstone is logged before the row goes, so a parent's tombstone comes before its cascaded children's. When a parent edited here wins over a peer's tombstone, its children are logged anew so they win over the children's tombstones too.
- History-like tables (history, part progress, tracker records, tracked series, watch sessions, pending progress, updates) seed each row at its own time, capped at now; other tables still seed at 1.
- Retention is local to each device: its deletes leave no tombstone, so a peer keeps its rows. A peer's later edit brings a row back until the next prune. A manual removal or clear still travels.
- A type off longer than the tombstone lifetime, or with no recorded off time, is re-pulled without trusting the local copy: its live entries get timestamp 0, lose to any peer's row and are not sent. Local edits after turning the type on count as usual, and deletions made here while it was off still go out. A full pull also carries the rows the receiver wrote itself. A deletion needs proof from its author: once the first peer's full pull is in, a row still distrusted is removed, without a tombstone, only when that peer wrote it last (it wrote the row and no longer has it). Every other distrusted row, written here or by a third device, is trusted again with this device's next tick and new numbers, as a local edit, and goes out to every peer. The first peer to catch up settles every distrusted row of the type, so a later peer's full pull removes nothing and gets back what it deleted meanwhile.

## Alternatives
- **A device-wide re-pull from scratch** (drop the local tables first). Rejected: the data is gone until a peer answers.
- **Keep ADR 0043's synced retention.** Rejected: a device with a short retention empties the history of every other device.
- **Bump the database version so stale peers cannot connect.** Rejected: it forces every device to update together.

## Consequences
- A type turned back on after a long time never loses a row: the worst case is a row deleted elsewhere coming back, when its author was not the first peer to catch up, or when this device or a third device wrote it last. A fresh, empty peer's full pull removes nothing, and the local copy is sent to it. A prompt to review such rows, restoring or propagating them, is follow-up #425.
- Each device re-sends its whole log once after the update: the new trigger format reconciles every table and renumbers its entries, which peers skip as not newer.
- A renamed column's old key is ignored by the reconcile, which can hide an edit to that one column made while the triggers were missing.
