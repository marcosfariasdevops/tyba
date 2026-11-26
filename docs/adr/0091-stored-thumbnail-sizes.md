# 0091: Stored thumbnail sizes

Status: accepted, 2026-11-26. Issue #213. Builds on [0090](0090-a-backup-table-owns-its-backup-behaviour.md) and [0028](0028-device-sync.md); keeps [0003](0003-extension-trust.md).

## Context
A stored thumbnail URL can expire and answer 404. The thumbnail quality setting applied only at fetch time, so a stored item kept the size picked then, and a quality change reached it only after a refresh.

## Decision
- **Every row that stores `thumbnail` also stores the source's sizes** (API 1.16.0, `Item.thumbnails`) as a JSON column `thumbnails` (database 37): feed items, updates, history, queue, playlist items, downloads and bookmarks. `ItemRow.thumbnails` and `PlayItem.thumbnails` carry it, and every conversion that copies `thumbnail` copies the sizes with it.
- **The size is picked at display time** from the current thumbnail quality (Data saver and the heavy-load step-down included), so a quality change applies to stored items without a refresh. A permanent failure steps down to the next smaller stored size. `thumbnail` stays as the single fallback for rows with no sizes.
- **Source URLs are never rewritten** (ADR 0003).
- **Backup and sync carry the column** under each table's existing role (ADR 0090, 0028): the six mapped tables list `thumbnails`; `feed_items` stays a cache that the next refresh refetches; sync copies columns generically.
- A JSON value that does not read gives no sizes, so the row keeps its single thumbnail.

## Alternatives
- Keep only the URL picked at fetch time. A quality change needs a refresh, and an expired URL has no smaller size to fall back to.
- A separate table of sizes. A join per card for a few hundred bytes a row.

## Consequences
- Peers sync only at the same database version, so every device must upgrade.
- Rows stored before 37 have no sizes until the item is stored again.
- The column is JSON text on feed rows, a few hundred bytes each; it is not indexed.
