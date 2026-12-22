# 0025: Settings are rows of the Room database, not a DataStore file

Status: accepted

## Context
The Jetpack multiplatform choice for key-value settings is DataStore Preferences, on Android and the JVM. Tyba's settings are not a side file: they live in the `settings` table of `tyba.db`, where device sync ([ADR 0007](0007-device-sync.md)) logs each change to a synced key (not the `device.` ones) through its SQLite triggers like any other row, and a backup restore ([ADR 0008](0008-backup.md)) writes them in one transaction with the other tables. The Android documentation itself points to Room when data needs partial updates or referential integrity. The counts and the full comparison are in issue #1013.

## Decision
- Settings stay a Room table behind `Pref` and `PrefStore`. Callers read and write through `pref`, `prefState`, `prefValue`, `set` and `rememberPref`; a few classes in `sharedLogic` use `SettingsDao` directly, for raw rows and for writes in one transaction with other tables.
- A setting's change commits in the same SQLite transaction as its `sync_log` entry, and a peer's change in the same transaction as the rest of the page `SyncStore.apply` writes; the cursor advances after the page commits, so a crash re-pulls that page.
- Writes that span settings and other tables stay one transaction: a restore, and an extension's removal with its WebView cookies and user agent.
- Saved views are settings too, one row per view, not a table: a table would need a database version, and devices sync only at the same one.
- Secrets are sealed per value below `Pref` ([ADR 0023](0023-secrets-sealed-at-rest.md)), which does not depend on the store.

## Alternatives
- **DataStore Preferences for every setting:** it has no triggers and no transaction shared with Room, so each write becomes two commits, the file and then the change log. A crash between them leaves a change that never syncs unless a start-up pass diffs the whole file against the log; a restore or an uninstall can apply in half. Sync, its review of unsettled rows, backup and the table registry would need a second path for one data type, and callers would gain nothing, since `Pref` stays.
- **DataStore for device-only settings, Room for synced ones:** two stores to observe and back up, and device-only keys still take part in restores, uninstalls and the secrets scrub.

## Consequences
- Settings change with Room's schema migrations and the sync protocol version.
- A settings write re-reads the table for `PrefStore`'s in-memory copy; a DataStore file would be rewritten whole instead.
- Revisit if DataStore can share a transaction with Room, or settings stop syncing.
