---
id: 001.2
title: A backup table owns its section, wire shape, export and merge rule; one pref routing; format 5
wave: 001
depends_on: []
---

## Goal
What a backup does with one table is spread over four unconnected places in `core/src/commonMain/kotlin/library/`:
the nullable field on `Backup` (`Backup.kt:318-364`), the section filter `Backup.only()` (`Backup.kt:506-526`), the export `readBackupTables` (`Backup.kt:528-579`), the per-table restore blocks in `BackupRestore.kt` (`restoreTitles` `:124-162`, `restoreHistory` `:219-243`, `restorePlaylists` `:252-289`, the settings loop `:104-114`, `restoreSecrets`, `restoreStore`, `reinstallExtensions`), plus `Backup.held` (`Backup.kt:360-363`) and the column registry in `Tables.kt` (`BackupRole`). Adding a table means touching all of them.

Deepen this into one **Backup table** module per carried table: it owns its section, its wire shape, its export, and its restore rule for merge and replace. Export, restore, the section filter and "what the file holds" loop over the list of tables. A new table is one entry in that list (plus its `Tables.kt` row, which exists already). The rule for every table is the same: a table absent from the file keeps the local rows; a present table is merged or replaced.

In the same change, **pref routing** is decided once: one function says which backup section a settings key belongs to (App settings, Personalization, Network, Secrets, or none), and export, restore and the test fixtures ask it. Today it is `backupSectionOf`/`deviceSection` (`BackupRestore.kt:41-57`), the `device()` helper (`Backup.kt:543`), the PERSONALIZATION/NETWORK loop (`BackupRestore.kt:108-114`) and the separate `LOCK_KEYS`/`PROXY_LOGIN_KEYS` checks.

The backup format becomes 5 (grill: the format may change freely, older files may be rejected). This plan writes ADR 0090 and the GLOSSARY entry **Backup table**.

## Scope
In scope:
- New `BackupTables.kt`: the `BackupTable` type, the registry `BackupTables.all` in restore order, every table module, the pref routing (`backupSectionOf`), the key sets.
- `Backup.kt`: the format-5 `Backup` wire class; export, `encodeBackup`, `decode` rewritten over the tables; the `B*` row classes and their `toWire`/`toEntity` mappers stay here (they are the row shapes inside each table). `only()`, `held`, `readBackupTables` go.
- `BackupRestore.kt`: `restoreBackup` loops over the tables; the per-table bodies move into the modules (in `BackupTables.kt`); `RestorePreview`, `RestoreResult`, `ExtensionRestore`, `RestoreMode`, `BackupSection`, `DEFAULT_BACKUP_SECTIONS`, `previewRestore` keep their public signatures.
- `testing/src/jvmMain/kotlin/ModulePrefs.kt`: asks the routing for the SECRETS case.
- Tests: new `BackupTablesTest.kt` and `PrefRoutingTest.kt`; `BackupTest.kt`, `BackupSectionsTest.kt`, `EncryptedBackupTest.kt`, `SeriesTest.kt` (library), `HistoryDevicesTest.kt` adapted to format 5.
- `docs/adr/0090-a-backup-table-owns-its-backup-behaviour.md` (new), `GLOSSARY.md` (one entry).

Public interface that must not change (the UI, `ModulePrefs`, other tests and sibling 001.3 call it): `Library.exportBackup(sections, password)`, `Library.previewRestore(bytes, password)`, `Library.restoreBackup(preview, trusted, sections, mode)`, `Library.restoreBackup(bytes, mode)`, `RestorePreview.sections`, `RestorePreview.createdAtMillis`, `RestorePreview.repos`, `RestoreResult`, `BackupRejected`, `WrongBackupPassword`, `isEncryptedBackup`, `backupSectionOf(key): BackupSection?`, `autoBackupIfDue`, `backupFileName`, `BACKUP_VERSION` (value becomes 5).

Behaviour changes (list them in the commit body and in the ADR):
1. Format 5. A file of format 1 to 4 is rejected with the existing `BackupRejected("Unsupported backup version N")`. The wire shape is `{"version":5,"createdAtMillis":..,"sections":[..],"tables":{"<table name>": <table wire>, ...}}`. A table is present when its name is a key of `tables`.
2. Export writes only the tables of the picked sections (before: every field, emptied); the section filter is "the table's section is picked", not a hand-kept copy() list.
3. Own volumes (`custom_volumes`) merge by id with the newer `updatedAtMillis` winning (before: the backup's row always won, `BackupRestore.kt:149-152`). Replace still swaps them.
4. `backupSectionOf(key)` returns `BackupSection.SECRETS` for the proxy login and app lock keys (before: null). Those keys still travel only in the Secrets section of an encrypted file.
5. A table the reader does not know (a newer app's) is ignored; a known table that does not decode rejects the whole file before anything is written (as today).
No other user-visible change: every merge and replace rule of ADR 0085 stays as it is.

Not in scope (siblings own these files in wave 001; do not edit them):
- `Imports.kt`, `ImportsTest.kt`, `ui/.../DataSettings.kt`, `ui/.../BackupDialogs.kt` (001.3 adds `Library.openFile`, which calls `previewRestore`, `isEncryptedBackup` and `WrongBackupPassword`; keep them as they are).
- `SectionWalk.kt`, `Volumes.kt`, `VolumesTest.kt`, `download/Manager.kt`, `SeriesManagerTest.kt` (001.1). `VolumesTest`'s backup tests go through the public API and must pass unchanged.
- `BrowseCatalog.kt`, `BrowseCatalogTest.kt` (001.4).
- `Tables.kt` and `TableRegistryTest.kt`: unchanged; the new test cross-checks against `Tables.all` instead.
- `core/src/commonTest/kotlin/library/PrefRegistry.kt`: unchanged (it is the Pref registry the new routing test reads; branch #194 also edits it).
- `BackupCrypto.kt`, `MihonBackup.kt`, `MihonImport.kt`: unchanged.
- `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`: the batch lead updates them.

## Files
- `core/src/commonMain/kotlin/library/BackupTables.kt`
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonMain/kotlin/library/BackupRestore.kt`
- `testing/src/jvmMain/kotlin/ModulePrefs.kt`
- `core/src/commonTest/kotlin/library/BackupTablesTest.kt`
- `core/src/commonTest/kotlin/library/PrefRoutingTest.kt`
- `core/src/commonTest/kotlin/library/BackupTest.kt`
- `core/src/commonTest/kotlin/library/BackupSectionsTest.kt`
- `core/src/commonTest/kotlin/library/EncryptedBackupTest.kt`
- `core/src/commonTest/kotlin/library/SeriesTest.kt`
- `core/src/commonTest/kotlin/library/HistoryDevicesTest.kt`
- `docs/adr/0090-a-backup-table-owns-its-backup-behaviour.md`
- `GLOSSARY.md`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step; end each commit message with a `Refs #196` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Keep every existing `// why:` comment that still applies, moved next to the code it explains. Read ADR 0085 (`docs/adr/0085-backup-sections-and-merge.md`) and 0086 first: they are the rules each table keeps.

2. Pref routing, in `BackupTables.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`). Move here from `BackupRestore.kt`: `PROXY_KEY`, `PROXY_LOGIN_KEYS`, `LOCK_KEYS` (with its `// why:`), `PERSONALIZATION_KEYS` (with its `// why:`). Replace `backupSectionOf` and `deviceSection` with ONE public function:
   ```kotlin
   /**
    * The backup section a setting travels in (ADR 0085, 0086): Secrets for the proxy login and the app lock, App settings for a synced key,
    * Personalization or Network for the device keys listed for them, null for one never backed up. Export and restore ask only this.
    */
   public fun backupSectionOf(key: String): BackupSection? = when {
       key in PROXY_LOGIN_KEYS || key in LOCK_KEYS -> BackupSection.SECRETS
       PrefScope.of(key) == PrefScope.SYNCED -> BackupSection.SETTINGS
       key.endsWith(".density") || PERSONALIZATION_KEYS.any { key == it || key.startsWith(if (it.endsWith(".")) it else "$it.") } -> BackupSection.PERSONALIZATION
       key == "${DEVICE_PREFIX}net.proxy" || key.startsWith("${DEVICE_PREFIX}relay.") -> BackupSection.NETWORK
       else -> null
   }
   ```
   Check the `.density` branch keeps today's meaning: today it only applies to keys that start with `device.` (`deviceSection` returns null first for other keys); a synced key ending in `.density` must still be SETTINGS, which the order above gives. Delete `deviceSection` and fix its callers (they all move into table modules in step 4).
   In `testing/src/jvmMain/kotlin/ModulePrefs.kt:78`, `travels` becomes `backupSectionOf(p.key).let { it != null && it != BackupSection.SECRETS }` (a plain `exportBackup()` never holds Secrets), with a `// why:` saying so. Import `BackupSection` if needed.
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*PrefTest*' --tests '*Backup*'` (still format 4 here) and commit.

3. The Backup table type, in `BackupTables.kt`:
   ```kotlin
   /** How a restore joins a present table with this device's rows (ADR 0085, 0090). */
   internal enum class MergeRule {
       /** The row with the newer update time wins, by key. */
       NEWER,
       /** The union, by key; a key on both keeps the local row. */
       UNION,
       /** Rows are matched (by name, category, built-in...) and a match gets the union of its children; the local fields stay. */
       MATCH,
       /** The backup's rows are added after the local ones. */
       APPEND,
       /** The backup's values win for the keys it holds; other keys stay. */
       BACKUP_WINS,
   }

   /** What an export carries from one table to the next (indexes other tables refer to). */
   internal class ExportRun {
       /** media_links id -> index in the mediaLinks table, set by that table. */
       var mediaLinkIndex: Map<Long, Int> = emptyMap()
       /** playlist_folders id -> index in the folders table. */
       var folderIndex: Map<Long, Int> = emptyMap()
   }

   /** What a restore carries from one table to the next, and what it reports. */
   internal class RestoreRun(val createdAtMillis: Long, val trusted: Set<String>) {
       /** Subscriptions present after the subscriptions table; null when the file has none, then groups use the local ones. */
       var present: Set<SubKey>? = null
       /** This device's id of each backup media link, by index; null for one not restored. */
       var mediaLinkIds: List<Long?> = emptyList()
       /** This device's id of each backup folder, by index. */
       var folderIds: List<Long> = emptyList()
       var droppedGrants: Int = 0
       val extensions: MutableList<ExtensionRestore> = mutableListOf()
   }

   /**
    * One table a backup carries (ADR 0090): its [name] in the file's `tables`, its [section], its wire shape [serializer], the Room tables it
    * holds ([roomTables]), its export and its restore. [replaceKeepsLocal]: a replace still keeps the local rows (downloads, repos, extensions).
    */
   internal abstract class BackupTable<W>(
       val name: String, val section: BackupSection, val serializer: KSerializer<W>, val roomTables: Set<String>, val rule: MergeRule,
       val replaceKeepsLocal: Boolean = false,
   ) {
       abstract suspend fun export(lib: Library, run: ExportRun): W
       /** Runs inside the restore's one write transaction. */
       abstract suspend fun restore(lib: Library, value: W, replace: Boolean, run: RestoreRun)
       /** Runs after that transaction commits (reinstalls, the extension store). */
       open suspend fun afterCommit(lib: Library, value: W, replace: Boolean, run: RestoreRun) {}
   }
   ```
   Add a helper for the plain row tables, so most modules are one call:
   ```kotlin
   /** A table of rows matched by [key]: [MergeRule.NEWER] by [time] or [MergeRule.UNION]; replace deletes every local row first. */
   internal fun <E, W, K> rowTable(
       name: String, section: BackupSection, room: String, wire: KSerializer<W>, rule: MergeRule,
       list: suspend Library.() -> List<E>, toWire: (E) -> W, toEntity: (W, RestoreRun) -> E, key: (E) -> K, time: ((E) -> Long)?,
       deleteAll: suspend Library.() -> Unit, write: suspend Library.(List<E>) -> Unit,
   ): BackupTable<List<W>>
   ```
   Semantics: export `list().map(toWire)`; restore: entities = `value.map { toEntity(it, run) }.distinctBy(key)`; replace -> `deleteAll()` then `write(entities)`; merge -> `local = list().associateBy(key)`, NEWER writes the rows whose key is not local or whose `time` is greater than the local row's, UNION writes the rows whose key is not local. `serializer` of the table is `ListSerializer(wire)`.
   Commit.

4. The table modules, in `BackupTables.kt`, as `internal object BackupTables { val all: List<BackupTable<*>> = listOf(...) }` in this order (it is both export and restore order; a table that refers to another comes after it). Move each body from `BackupRestore.kt`/`Backup.kt` as it is; the column comes from the line named. Keep the same DAO calls the current code uses.
   | # | name | section | roomTables | rule | today's code |
   |---|---|---|---|---|---|
   | 1 | `subscriptions` | TITLES | subscriptions | MATCH (keep local, fill what it lacks via `filledFrom`; replace deletes only the local ones the file lacks, so the feed does not cascade away) | `BackupRestore.kt:125-139`; sets `run.present` (replace: the file's keys; merge: file's + local) |
   | 2 | `mediaLinks` | TITLES | media_links, media_link_members | MATCH by name | `restoreMediaLinks` `:172-193`, export `mediaLinksToWire`; sets `run.mediaLinkIds`, export sets `run.mediaLinkIndex` |
   | 3 | `groups` | TITLES | user_groups, group_members, group_bans, group_exclusions, group_media_links | MATCH by category, else name | `restoreGroups` `:198-217`, export `Backup.kt:529-536,550`; uses `run.present ?: local subscription keys` and `run.mediaLinkIds`; export uses `run.mediaLinkIndex` |
   | 4 | `externalIds` | TITLES | external_ids | UNION by (localKey, scheme) | `:142-143`; `toEntity` stamps `run.createdAtMillis` |
   | 5 | `tracked` | TITLES | tracked | NEWER `updatedAtMillis` by (source, seriesId) | `:144-148` |
   | 6 | `customVolumes` | TITLES | custom_volumes | NEWER `updatedAtMillis` by (source, seriesId, id) (behaviour change 3) | `:149-152` |
   | 7 | `pendingProgress` | TITLES | pending_progress | UNION by its primary key (check the `@Entity`) | `:153-156` (`insertIgnore`) |
   | 8 | `trackerRecords` | TITLES | tracker_records | NEWER `updatedAtMillis` by (source, seriesId, service) | `:157-161` |
   | 9 | `history` | HISTORY | history | NEWER `lastWatchedAtMillis` by (source, itemId) | `:220-225` |
   | 10 | `partProgress` | HISTORY | part_progress | NEWER `updatedAtMillis` by (source, itemId, partId) | `:226-227` |
   | 11 | `watchSessions` | HISTORY | watch_sessions | UNION by (source, itemId, startedAtMillis) | `:228-232` |
   | 12 | `updates` | HISTORY | updates | UNION, and a mark read on either side stays read | `:233-238` |
   | 13 | `downloads` | HISTORY | downloads | UNION, `replaceKeepsLocal = true`; status DONE when the file exists, else MISSING | `:239-242` |
   | 14 | `folders` | PLAYLISTS | playlist_folders | MATCH by name; replace `deleteAllFolders()` | `:258-259`; sets `run.folderIds`, export sets `run.folderIndex` |
   | 15 | `playlists` | PLAYLISTS | playlists, playlist_items, playlist_folder_members, smart_exclusions | MATCH (built-in, source playlist, name); replace `deleteAll()` | `:253-273`, export `Backup.kt:537-541,556`; uses `run.folderIds`/`run.folderIndex` |
   | 16 | `bookmarks` | PLAYLISTS | bookmarks | UNION by (source, itemId, positionMillis) | `:274-278` |
   | 17 | `queue` | PLAYLISTS | queue | APPEND; the local current item stays current | `:279-288` |
   | 18 | `trust` | EXTENSIONS | repos, grants | MATCH; `replaceKeepsLocal = true` (repos are only added; `restoreTrust` replaces grants itself) | wire `@Serializable internal data class BTrust(val repos: List<BRepo> = emptyList(), val grants: List<BGrant> = emptyList())`; restore calls `lib.restoreTrust(lib.db.extensions(), value.repos, value.grants, run.trusted, run.createdAtMillis, replace)` and adds its result to `run.droppedGrants`; export `Backup.kt:551-552` |
   | 19 | `extensions` | EXTENSIONS | extensions | UNION, `replaceKeepsLocal = true` | export `Backup.kt:544,569`; `restore` does nothing; `afterCommit` = `reinstallExtensions` (`:310-327`), adding to `run.extensions` |
   | 20 | `settings` | SETTINGS | settings | BACKUP_WINS | `:104-107` |
   | 21 | `personalization` | PERSONALIZATION | settings | BACKUP_WINS | `:108-114` |
   | 22 | `network` | NETWORK | settings | BACKUP_WINS | `:108-114` |
   | 23 | `secrets` | SECRETS | settings, extension_store | BACKUP_WINS | wire `BSecrets`; export `Backup.kt:570-575`; restore `restoreSecrets` `:295-304`; `afterCommit` = `restoreStore` (`:330-342`) |
   Tables 20-22 are one private function `settingsTable(name, section)`: export the settings rows with `backupSectionOf(key) == section` as `Map<String, String>`; restore: replace deletes the local rows with `backupSectionOf(key) == section` (for SETTINGS keep the existing `db.settings().deleteSynced()` if it is equivalent), then writes only the entries with `backupSectionOf(k) == section` (the backup is untrusted input: a key of another section, the lock or the sync identity is never written; keep the `// why:` from `:111`). In `restoreSecrets`, keep the proxy-login-only-onto-its-proxy rule and the lock-failures reset; write only keys with `backupSectionOf(k) == BackupSection.SECRETS` that are in the right set.
   The order inside a section must keep today's results: subscriptions before media links before groups; folders before playlists.
   Commit.

5. Format 5 in `Backup.kt`:
   ```kotlin
   /** ... 4: sections (ADR 0085), and Secrets in an encrypted file (ADR 0086). 5: one entry per Backup table (ADR 0090); older files are not read. */
   public const val BACKUP_VERSION: Int = 5

   /** A backup file: the [sections] it holds and, by table name, each table it carries (ADR 0090). A table absent from [tables] is left alone by a restore. */
   @Serializable internal data class Backup(val version: Int, val createdAtMillis: Long, val sections: Set<BackupSection>, val tables: Map<String, JsonElement> = emptyMap())
   ```
   Delete the old fields, `held`, `only()`, `readBackupTables`. Export (`readBackup`, keep the one read transaction and its `// why:`):
   `Backup(BACKUP_VERSION, clock(), sections, BackupTables.all.filter { it.section in sections }.associate { t -> t.name to json.encodeToJsonElement(t.serializer, t.export(this, run)) })` (write a small generic helper so the `BackupTable<*>` star projection type-checks, for example `private suspend fun <W> BackupTable<W>.exported(lib: Library, run: ExportRun): JsonElement`).
   Decode (`decode(bytes, password)`): after gunzip, read the version first: `json.parseToJsonElement(text).jsonObject["version"]?.jsonPrimitive?.intOrNull`; text that is not a JSON object throws `BackupRejected("Unreadable backup: ...")`; anything but `BACKUP_VERSION` (missing included) throws `BackupRejected("Unsupported backup version $v")` (keep the message shape; `rejectsBadInput` checks 99). Then decode `Backup`, and decode every present table the reader knows into a value right away (a `SerializationException` or `IllegalArgumentException` becomes `BackupRejected("Unreadable backup: ...")`), so a bad file is refused before any write. Keep the decoded values in an internal type the preview holds, for example
   ```kotlin
   /** A table of the file with its decoded value. */
   internal class Present<W>(val table: BackupTable<W>, val value: W) {
       suspend fun restore(lib: Library, replace: Boolean, run: RestoreRun) = table.restore(lib, value, replace, run)
       suspend fun afterCommit(lib: Library, replace: Boolean, run: RestoreRun) = table.afterCommit(lib, value, replace, run)
   }
   internal class DecodedBackup(val createdAtMillis: Long, val sections: Set<BackupSection>, val tables: List<Present<*>>)
   ```
   with `tables` in `BackupTables.all` order. A file that is not encrypted loses SECRETS from `sections` and every table whose section is SECRETS (keep the `// why:` from `Backup.kt:615`). Size limits and the gzip handling stay.
   `BackupRestore.kt`: `RestorePreview` holds the `DecodedBackup`; `sections` = its sections; `repos` = `compareRepos(<the trust table's repos, or empty>)`. `restoreBackup(preview, trusted, sections, mode)`:
   ```
   pick = sections intersect decoded.sections
   run = RestoreRun(decoded.createdAtMillis, trusted)
   in one write transaction: for each present table whose section is in pick, in order: restore(this, replace, run)
   ensureBuiltins()
   for each present table whose section is in pick, in order: afterCommit(this, replace, run)
   return RestoreResult(run.droppedGrants, run.extensions)
   ```
   Update the KDoc of `restoreBackup` (absent table = untouched; present = merged or replaced, by its rule).
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*Backup*'`; failures in tests that hand-write old JSON are expected and fixed in step 7.
   Commit.

6. New tests.
   - `core/src/commonTest/kotlin/library/PrefRoutingTest.kt`:
     - `everyPrefLandsInAtMostOneSettingsTable`: for each `p` in `AllPrefs` (from `PrefRegistry.kt`): the number of tables in `BackupTables.all` whose roomTables contain `"settings"` and whose section equals `backupSectionOf(p.key)` is 1 when `backupSectionOf(p.key) != null`, else 0.
     - `eachPrefIsInTheSectionItBelongsTo`: synced prefs (`p.scope == PrefScope.SYNCED`) are SETTINGS; `AppLockPref`, `LockTimeoutPref`, `LockSecretPref`, `LockSecretKindPref`, `LockRecoveryPref`, `ProxyUserPref`, `ProxyPasswordPref` are SECRETS; `ThemeModePref` is PERSONALIZATION; `ProxyPref` and `relayRoutePref(SAMPLE_ID)` are NETWORK; `LockFailuresPref`, `LockRetryAtPref`, `IdentityPref`, `AutoBackupFolderPref`, `DownloadLocationPref` are null. (Import them as `PrefRegistry.kt` does.)
     - `restoreRefusesKeysOutsideTheirSection`: hand-write a format-5 file (gzip of the JSON text, as `BackupTest.gzip` does) with sections `SETTINGS, PERSONALIZATION, NETWORK` and tables `settings: {"device.theme.mode": "\"DARK\"", "a.synced": "1"}`, `personalization: {"device.lock.secret": "x", "device.sync.identity": "y", "theme": "z", "device.theme.mode": "\"DARK\""}`, `network: {"device.net.proxy.user": "u"}`. After `restoreBackup(bytes)` only `a.synced` and `device.theme.mode` are stored; check `device.lock.secret`, `device.sync.identity` (use `IdentityPref.key`), `theme` (written through personalization), `device.net.proxy.user` are absent.
   - `core/src/commonTest/kotlin/library/BackupTablesTest.kt`:
     - `everyMappedRoomTableIsCarriedByExactlyOneBackupTable`: the union of `roomTables` over `BackupTables.all` minus `"settings"` (carried by four, by key) equals `Tables.all.filter { it.backup is BackupRole.Mapped }.map { it.name } - "settings"`, with no Room table in two tables; and every table name in `BackupTables.all` is unique.
     - A parametrized round trip, one case per table, run under MERGE and REPLACE. Build two libraries' worth of data with disjoint keys: `seed()` fills every table like `BackupMappingTest.roundTripEveryColumn` does (lines 17-51; move that seeding into a shared `internal suspend fun Library.seedEveryTable(tag: String)` in this file and make `BackupMappingTest` call it, or copy it if moving it would change `BackupMappingTest`'s assertions: then leave `BackupMappingTest` alone), and `seed("b")` gives other names and ids. For each table name keep a `rows: suspend Library.() -> Set<Any>` that projects the table's rows without local ids (`id = 0`, `playlistId = 0`, ...) and without fields a restore re-derives (download status, `addedAtMillis` of repos, the queue's `current`, a subscription's `lastRefreshMillis`/`lastError`). Then, for every table T with a case:
       1. present, REPLACE: `dst.seed("b")`; restore `src.exportBackup()` with REPLACE; `rows_T(dst) == rows_T(src)`, or `rows_T(dst) == rows_T(src) + rows_T(b)` when `T.replaceKeepsLocal`.
       2. present, MERGE: same with MERGE; `rows_T(dst) == rows_T(src) + rows_T(b)` (keys are disjoint, so every rule gives the union).
       3. absent, both modes: take the exported bytes, `decode` them (internal), drop T's name from `tables`, `encodeBackup` again; restore into `dst.seed("b")`: `rows_T(dst) == rows_T(b)`.
       4. section filtering: `decode(src.exportBackup(DEFAULT_BACKUP_SECTIONS - T.section))` has no table named T (skip for SECRETS, which is never in a default export) and restoring it leaves `rows_T(dst)` as it was.
       Tables whose case needs a network or a password are covered elsewhere: `extensions` (reinstall, `RestoreTrustTest`), `secrets` (`EncryptedBackupTest`). Keep an explicit `coveredElsewhere = mapOf("extensions" to "...", "secrets" to "...")` and a test `everyTableHasACase`: `BackupTables.all.map { it.name }.toSet() == cases.keys + coveredElsewhere.keys`, so a new table cannot skip the round trip.
       Write it as one `@Test` per check that loops over the cases and collects failures with the table name (kotlin.test has no parametrized runner), for example `val failures = cases.mapNotNull { (name, c) -> runCatching { ... }.exceptionOrNull()?.let { "$name: ${it.message}" } }; assertTrue(failures.isEmpty(), failures.joinToString("\n"))`.
     - `aFileBeforeFormat5IsRejected`: a gzip of `{"version":4,"createdAtMillis":1,"sections":["TITLES"]}` -> `previewRestore` throws `BackupRejected` whose message contains `Unsupported backup version 4`.
     - `anUnknownTableIsIgnored`: a format-5 file with `tables: {"fromTheFuture": [1,2], "subscriptions": [{"source":"rss","creatorId":"a","name":"A"}]}` and section TITLES restores the subscription.
     - `aKnownTableThatDoesNotDecodeRejectsTheFileBeforeAnyWrite`: `tables: {"subscriptions": [{"source":"rss","creatorId":"a","name":"A"}], "history": "nope"}` with TITLES and HISTORY: `previewRestore` throws `BackupRejected`, and the library has no subscription.
     - `ownVolumesMergeByTheNewerUpdate`: local volume id `v` with `updatedAtMillis = 10`, title "Local"; backup's `v` with 5 and "Old", and `w` with 20: after a merge `v` is "Local" and `w` is there; after a replace, `v` is "Old".
   Commit.

7. Adapt the existing tests to format 5. Rule: a test whose point is reading an older format is deleted; a test that only used a hand-written old file to set up a state is rewritten as a format-5 file (or built through the DAOs and `exportBackup`) with the same assertions.
   - `BackupTest.kt`: `backupFormatIsFour` -> `backupFormatIsFive` (`assertEquals(5, BACKUP_VERSION)`). Delete `format2CreatorsAreNotRead`, `anOlderBackupWithoutUploadGapDescriptionAndTagsKeepsTheLocalOnes` (rewrite instead as `aBackupWithoutUploadGapDescriptionAndTagsKeepsTheLocalOnes` with a format-5 `subscriptions` row lacking those fields, REPLACE mode, same assertions), `restoresBackupWithoutHistoryKey`, `restoreWithoutPlaylistsKeepsLocal`, `restoreWithoutBookmarksKeepsLocal` (the absent-table case of `BackupTablesTest` replaces them), `anOlderBackupReadsNoPagesForItsDownloads`. Rewrite `aLinkWithAMemberWhoseSubscriptionIsNotInTheBackupStillRestoresWhole` (`:112`) and `deviceKeysNeverTravel` (`:272`) as format-5 files; `rejectsBadInput` keeps its version-99 case.
   - `BackupSectionsTest.kt`: delete `aFileBeforeFormat4HoldsTheSectionsItHadThen`; rewrite `aCraftedBackupCannotWriteDeviceStateThroughPersonalization` (`:133`) as format 5 (`tables.personalization`, `tables.network`).
   - `EncryptedBackupTest.kt:105-113` `aFileThatIsNotEncryptedCannotCarrySecrets`: format 5 with `tables.secrets`.
   - `SeriesTest.kt:351` `anOlderBackupWithoutKindReadsAsChannel` -> `aSubscriptionWithoutKindReadsAsChannel`, format 5.
   - `HistoryDevicesTest.kt:79` `anOlderBackupRestoresWithNoDevice` -> `aBackupWithoutDevicesRestoresWithNoDevice`, format 5.
   Then run the acceptance test command and fix until green. Commit.

8. ADR and glossary.
   - `docs/adr/0090-a-backup-table-owns-its-backup-behaviour.md`, in the style of 0085 (`# 0090: A backup table owns its backup behaviour`, `Status: accepted, 2026-11-25. Issue #196. Amends [0085](0085-backup-sections-and-merge.md) (format 5; older files are not read) and [0088](0088-volumes-without-source-support-and-own-volumes.md) (own volumes merge by the newer update).`, then `## Context`, `## Decision`, `## Alternatives`, `## Consequences`). Decision bullets: one Backup table per carried table, owning its section, wire shape, export and merge rule; the file is `version`, `createdAtMillis`, `sections`, `tables` by name; absent table keeps the local rows, present is merged or replaced by its rule (name the five rules); a table the reader does not know is ignored; one function routes every setting key to a section, Secrets explicit (ADR 0086); format 5, files of format 1 to 4 are rejected (the app is alpha). Alternatives: keep one field per table on the file (four places to change per table); a generic table copy by Room schema (merge rules differ per table and some tables travel inside others). Consequences: adding a table is one module plus its `Tables.kt` row, and `BackupTablesTest.everyTableHasACase` asks for its round trip; backups made before this version must be remade.
   - `GLOSSARY.md`: add after **Chapter download** (end of `## Language`):
     ```
     **Backup table**:
     One table a backup carries, with its section, its shape in the file, its export and how a restore merges or replaces it: the newer row wins, the union, a match by name, appended, or the backup's values win. A table the file lacks is never touched (ADR 0090).
     _Avoid_: backup field, backup section (a section holds several tables)
     ```
   Commit.

9. Run every acceptance command; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*Backup*' --tests '*PrefRoutingTest*' --tests '*PrefTest*' --tests '*RestoreTrustTest*' --tests '*TableRegistryTest*' --tests '*.SeriesTest' --tests '*HistoryDevicesTest*' --tests '*VolumesTest*' --tests '*TrackingTest*' --tests '*PendingProgressTest*' --tests '*ExternalIdsTest*' --tests '*GroupExclusionsTest*' --tests '*GroupMediaLinksTest*' --tests '*MatchesTest*' --tests '*LockSecretTest*' --tests '*ReposTest*' --tests '*ManualTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*BackupDialogsTest*' --tests '*UiPrefsTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:test --tests '*DesktopPrefsTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
grep -q 'BACKUP_VERSION: Int = 5' core/src/commonMain/kotlin/library/Backup.kt
! grep -nE 'fun Backup\.only|readBackupTables|val held|fun deviceSection|deviceSection\(' core/src/commonMain/kotlin/library/Backup.kt core/src/commonMain/kotlin/library/BackupRestore.kt core/src/commonMain/kotlin/library/BackupTables.kt
! grep -nE 'private suspend fun Library\.restore(Titles|History|Playlists)' core/src/commonMain/kotlin/library/BackupRestore.kt
test -f docs/adr/0090-a-backup-table-owns-its-backup-behaviour.md
grep -q '^\*\*Backup table\*\*:' GLOSSARY.md
```

## Risks
- The largest change of the batch: every restore rule moves. Move bodies as they are and let `BackupSectionsTest` (merge rules), `BackupMappingTest` (every column), `EncryptedBackupTest` and `RestoreTrustTest` catch drift; do not "improve" a rule on the way (the only intended rule change is own volumes, behaviour change 3).
- Star projections: `List<BackupTable<*>>` cannot call `export`/`restore` with a typed value directly; route through a generic helper (`BackupTable<W>.exported`, `Present<W>`) so no unchecked cast is needed.
- Cross-table state (`run.present`, `run.mediaLinkIds`, `run.folderIds`) depends on the list order; the `everyMappedRoomTable...` test does not check order, the round-trip test does (a group restored before its media links loses its links).
- `ModulePrefs.checkModulePrefs` runs for core, ui and desktop prefs; the Secrets change in step 2 must keep `PrefTest`, `UiPrefsTest` and `DesktopPrefsTest` green.
- 001.3 calls `previewRestore`, `isEncryptedBackup`, `WrongBackupPassword` and tests with bytes from `exportBackup`; their signatures and exceptions must stay, or 001.3's tests break after both merge.
- Users' existing backup files stop restoring. Accepted in the grill (alpha); the ADR says so.
