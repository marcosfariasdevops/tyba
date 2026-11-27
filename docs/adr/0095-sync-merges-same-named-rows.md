# 0095: Sync merges same-named groups, playlists and folders

Status: accepted, 2026-11-27. Issue #262. Amends [0028](0028-device-sync.md).

## Context
Sync merges rows by primary key, last writer wins (ADR 0028). User groups, user playlists and playlist folders take a random id (`newRowId()`), so the same group made on two devices, restored from the same backup, imported on both or renumbered by the v20 migration has two ids. Sync keeps both, and their members and entries double along. Locally a duplicate name is refused (`cleanName` and `nameTaken` in `Groups.kt`), but nothing checked rows that came from a peer.

## Decision
- **A natural key for three kinds of row**: a user group (no `autoCategory`), a user playlist (not built-in, not a source playlist) and a playlist folder. Two rows of the same kind are the same row when their names match trimmed and in any case, the rule `nameTaken` applies locally. Categories, built-in and source playlists keep their derived ids and are left alone.
- **The smaller id survives.** Every device that sees both rows picks the same one, without talking to the others.
- **Children move to the survivor**: every column the table registry (`Tables`) lists as a reference to the merged table, so group members, bans, exclusions and media links, playlist entries, smart exclusions and folder members. Members, bans and folder members end up as the union. Playlist entries keep the survivor's order, and the entries only the other playlist had follow in its order. A row that would point from the survivor to itself (a group leaving itself out) is dropped.
- **Scalar settings come from the survivor** (name, position, types, sources, all channels, rule, created time).
- **The other row is deleted**, so its tombstone and the moved children travel like any local edit.
- **When it runs**: in `SyncStore.apply` after a peer's rows are written, with the triggers back on, and in `SyncStore.start`, which merges the duplicates a database already has. It is not a schema migration, and a database that never syncs keeps its rows as they are.
- **Out of scope**: bookmarks and media links. Their names are not unique for the user, so a name says nothing about two rows being the same.

## Consequences
- An edit to the dropped row that a peer makes before it hears of the merge goes the way of any edit racing a delete: a new member there is removed with the row. Renaming the dropped row in that window keeps it as a separate row.
- A setting that stores a group or playlist id (such as the last group picked) can point at the dropped id, as it can after a delete.

## Alternatives
- Ids derived from the name at creation (`stableRowId("group\n" + name)`), kept through renames: rejected. Rows made before it still differ, a rename followed by a new row with the old name collides, and restore and import would need the same rule everywhere.
- A unique index on the name: rejected. A peer's row would fail the index and be skipped, and its children with it.
