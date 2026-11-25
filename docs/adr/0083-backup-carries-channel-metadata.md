# 0083: Backup carries upload gap, description and tags

Status: accepted, 2026-11-25. Supersedes the backup line of [0033](0033-group-rules.md).

## Context
[0033](0033-group-rules.md) left descriptions and tags out of backups, since the next sweep fetches them again. But restore upserts each subscription from the backup, so it also wiped them, and the upload gap, on the device that restores (#168). Until the next sweep, every channel read as "Rarely" in the feed's frequency filter, and rule groups on description or tags lost members. On a fresh device the gap only comes back once the source returns 3 or more uploads.

## Decision
- **Each backup subscription carries `uploadGapMillis`, `description` and `tags`.** All optional, so the format version stays 3.
- **Restore keeps the local value of a field the backup lacks** (null: an older backup, or not known when it was made). The last refresh and its error never travel and are kept from the local row.

## Alternatives
- **Only keep the local values, back up nothing.** A fresh device would still wait for the sweep, and for 3 uploads per channel.

## Consequences
- A restore no longer changes the frequency filter or rule-group members on the device that restores.
- A newer local value is not replaced by a backup's null.
