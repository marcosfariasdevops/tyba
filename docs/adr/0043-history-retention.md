# 0043: History retention and per-source recording

Status: accepted, 2026-11-22. Amends [0039](0039-history-by-device.md). Issue #103. The Sync point is superseded by [0113](0113-sync-log-follows-the-tables.md): retention is local to each device.

## Context
History only grows, and some sources are not worth remembering at all. Users want to bound it by age and to switch recording off for one source without pausing everything.

## Decision
- **Keep history for**: Forever (default), 7 days, 30 days, 90 days or 1 year, a synced setting (`history.keep`). Each source may set its own, or "Default" to follow it (`history.source.<id>.keep`).
- **Record history** per source (`history.source.<id>.record`, on by default). Off behaves like the global pause for that source only: no new rows, resume points or watch sessions; marking watched by hand still works; existing rows stay. The global pause still wins.
- **Pruning** runs at app start and once a day while the app runs. A row older than its source's effective retention, by its last-watched time, is deleted whole: the watched mark, the resume point and its part progress go. Watch sessions are not touched, so Stats keep their totals.
- **Sync.** Pruning is an ordinary row delete, so it reaches the other devices the way a manual removal does. Each device prunes with its own clock; the rules sync, so devices agree.
- **Clear this source's history** deletes the source's rows, part progress and watch sessions, like Clear history does for every source.
- Per-source rows list the installed extensions, keyed by extension id (the `source` of a history row).

## Alternatives
- **Prune by watch session age too.** Stats are a record of time spent, not of what is listed; bounding them is a separate decision.
- **A device-only retention.** A row deleted on one device would come back from another that kept it.

## Consequences
- A shorter retention deletes old rows for good, on every synced device, at the next prune.
- A source whose extension is uninstalled keeps its rows and its rules; pruning still applies them, but Settings no longer lists the source.
