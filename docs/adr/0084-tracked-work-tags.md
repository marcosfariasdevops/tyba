# 0084: Personal tags on tracked works

Status: accepted, 2026-11-25. Amends [0070](0070-tracking-lists.md). Issue #169.

## Context
The six statuses of [0070](0070-tracking-lists.md) say where a work stands, not what the user thinks of it. People also keep their own lists, such as "Best adaptations" or "Cozy", and Mihon's categories (#173) need somewhere to land on import.

## Decision
- **A tag is a name on tracked works.** `tracked.tags` holds a work's tags, one per line, as `subscriptions.tags` does. A work can have many tags. Only tracked works (series and comics) take tags, not channels or single items.
- **A tag exists while a work has it.** The user creates a tag by adding it to a work in the library dialog, where the tags already in use are offered. Renaming a tag renames it on every work, and renaming it to a tag that already exists merges the two. Deleting a tag takes it off every work. Each of these bumps the work's update time, so sync carries it.
- **Each tag is a view.** In Library, the tags follow the statuses under a Tags heading, with their counts. A tag opens the same poster grid as a status, filtered by the tag, with chips for the statuses next to the type chips, and actions to rename or delete the tag.
- **Sync and backup.** The column syncs with the row, under *History and progress* as 0070 says, and goes into the backup. An older backup reads no tags. With backup sections (#170), tags go with the Titles section.
- **Untracking drops the tags**, since they live on the row.
- Database 33 adds the column, which defaults to empty.

## Alternatives
- **A tag table and a work-to-tag table.** That allows a tag with no works and a tag order, but it adds two synced tables and their merge rules for a list the user builds by tagging works anyway.
- **Tags as playlists.** Playlists hold items, not works, as 0070 says for statuses.

## Consequences
- An empty tag cannot be kept: removing a tag from its last work removes the tag.
- Tags are compared exactly. "Cozy" and "cozy" are two tags, and the dialog offers the existing spelling.
