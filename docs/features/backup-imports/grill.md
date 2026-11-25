# Grill: backup and imports batch (#181)

Items: #172 auto-backup interval and copies to keep; #173 import a Mihon backup; #174 stale verify-tyba series journey. Follow-up filed: #182 (tracker login and sync), out of this batch.

Checked first: no code for any of the three on any local or remote branch, worktree or stash (2026-11-25).

## #172 Auto-backup
- **Defaults**: interval 24h (slider 6h, 12h, 24h, 2 days, weekly); copies to keep 10 (slider 1-30). Existing users get pruning to 10 on the next run.
- Pruning runs only after a successful write and only deletes files matching `tyba-backup-*.json.gz` in the auto-backup folder, oldest first.
- **Sections**: auto-backup has its own saved section picks (the #170 picker in the auto-backup card). Default: every section except Secrets. Secrets is not offered at all (ADR 0086: auto-backups never carry Secrets and are never encrypted).
- Removes the `shortcut:` in `Backup.kt`.

## #173 Mihon import
- As the issue says (own protobuf parser, `.tachibk` gzip'd protobuf, merge never replace, lives with `Imports.kt`), plus:
- **Repo indexes**: fetching the backup's repos' `index.min.json` needs explicit consent on the mapping screen each import ("Fetch source list" with the repos listed; not saved). Skipping falls back to name match, then the user picks or skips.
- **Follow**: imported works are tracked and followed; one "Follow new chapters" switch on the mapping screen, on by default.
- **Read chapters and page progress are stored offline, not fetched at import.** No chapter list is loaded during the import (no load on the sources). They go to a pending table keyed by work + chapter URL + chapter number. They are applied whenever the work's chapter list is loaded anyway (opening the work's page, or the normal refresh of a followed work): match by chapter URL, then by number. Matched rows are applied and deleted; unmatched rows stay and are retried on later loads; all are deleted when the tracked work is removed.
- The tracked work's progress (count of read chapters) is set at import from Mihon's data, so Library shows it before any apply.
- The pending table is in backup and syncs with the Tracking section.
- **Trackers**: each Mihon tracker link becomes an `external_ids` row (ADR 0072: `anilist:<id>`, `mal:<id>`, other known schemes; origin USER, confirmed). The tracker record itself (service, remote id, status, score, chapters read, start and finish dates) is stored as-is for #182 to reconcile later. The tracked work takes score and dates from the tracker record; status comes from the category mapping, and from the tracker record only when the category maps to "no status".
- **No login, no network to trackers, no push** in this batch (#182). No "Link to tracker" search either (#182).
- Mihon history (read dates) is not imported.

## #174 series journey
- Rewrite `.claude/skills/verify-tyba/journeys/series.journey` from "click Follow" on to the library dialog flow: Add to library, Save, "Follow Fixture Show", Subscribe, then the button shows Following (as `media-links.journey` does).
- Delete strings no longer used (`series_follow`, `series_follow_title` if unused) in every locale; keep `series_following`.

## Delivery
- One batch, one merge request into `dev` (umbrella #181). Wave 001: the three in parallel (disjoint files). Each feature's commit ends with `Closes #<n>`.

## Assumptions
- A Tyba extension's `domains` and the Mihon source `baseUrl` host compare ignoring `www.` and the scheme.
- New tables take the next database version; if two features both need one, the planner orders them or puts the migration in one.
