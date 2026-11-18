---
id: 001.3
title: Per-part watch progress - database v9 (part_progress table, history part columns), history API and backup
wave: 001
depends_on: []
---

## Goal
Grill 3, storage half: an item with parts or episodes stays one history (and library) item, and each part keeps its own progress. Add the table, the history columns, the history functions the player (002.2) and the UI call, and carry the data through backup/restore. No player or UI change here.

## Scope
In: Room entities, DAO, database version and auto-migration, the exported schema, `History.kt`, `Backup.kt`, tests.
Not in: `Api.kt` (001.1 adds `Detail.parts`; this plan does not need it), the controller (002.2), the UI (002.2), `PlayItem.kt` (001.1 touches it this wave).

## Files
- `core/src/commonMain/kotlin/library/Entities.kt`
- `core/src/commonMain/kotlin/library/Database.kt`
- `core/src/commonMain/kotlin/library/PartProgressDao.kt` (new)
- `core/src/commonMain/kotlin/library/History.kt`
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/9.json` (generated, commit it)
- `core/src/commonTest/kotlin/library/MigrationTest.kt`, `HistoryTest.kt`, `BackupTest.kt`

## Steps
1. `Entities.kt`:
   - `HistoryEntry` gains, after `finished`: `val partId: String? = null`, `val partIndex: Int? = null`, `val partCount: Int? = null`, `val partsKind: String? = null` ("parts" or "episodes", the API's lowercase names). They describe the part last watched; `positionMillis`/`durationMillis` stay that part's.
   - New entity:
     ```kotlin
     @Entity(tableName = "part_progress", primaryKeys = ["source", "itemId", "partId"])
     public data class PartProgress(
         val source: String, val itemId: String, val partId: String,
         val positionMillis: Long = 0, val durationMillis: Long? = null, val finished: Boolean = false, val updatedAtMillis: Long,
     )
     ```
2. `PartProgressDao.kt`: `@Upsert upsert`, `@Insert(REPLACE) insertAll`, `get(source, itemId, partId)`, `forItem(source, itemId): List`, `observeForItem(source, itemId): Flow<List>`, `list()`, `deleteForItem(source, itemId)`, `deleteAll()`.
3. `Database.kt`: add `PartProgress::class`, `version = 9`, `AutoMigration(from = 8, to = 9)`, `public abstract fun partProgress(): PartProgressDao`. Build once (`./gradlew :core:kspKotlinJvm` or any core compile) so Room writes `core/schemas/.../9.json`; commit it.
4. `History.kt`:
   ```kotlin
   /** Where an item's parts stand: [index] of [count], kind "parts"/"episodes". */
   public data class PartRef(val id: String, val index: Int, val count: Int, val kind: String)
   /** No-op while history is paused. Upserts the part's row and the item's history row (partId/index/count/kind set;
    *  finished = this is the last part and it is finished, so feeds show the whole item watched only at the end). */
   public suspend fun Library.recordPartProgress(item: PlayItem, part: PartRef, positionMillis: Long, durationMillis: Long?)
   /** partId -> progress for one item. */
   public suspend fun Library.partProgress(source: String, itemId: String): Map<String, PartProgress>
   public fun Library.observePartProgress(source: String, itemId: String): Flow<Map<String, PartProgress>>
   /** The part to resume: the history row's partId; if that part is finished, the next id in [partIds]; null when there is no row or the id is gone. */
   public suspend fun Library.resumePart(item: PlayItem, partIds: List<String>): String?
   /** Like resumePositionOf, for one part (0 when finished or under RESUME_MIN_MILLIS). */
   public suspend fun Library.resumePartPosition(item: PlayItem, partId: String): Long
   ```
   `removeFromHistory` also deletes the item's part rows; `clearHistory` deletes all part rows. Keep `recordProgress` unchanged (it writes null part columns, which is right for plain items).
5. `Backup.kt`: `BHistory` gains the four part fields (defaults null); the backup gains `val partProgress: List<BPartProgress> = emptyList()` (`source, itemId, partId, positionMillis, durationMillis, finished, updatedAtMillis`); export writes them; restore deletes and re-inserts them next to history. Older backups still restore.
6. Tests:
   - `MigrationTest`: `v8To9KeepsHistoryAndAddsPartProgress` in the file's pattern (`fileAt(8) { INSERT INTO history ... }`, open, read the row back with null part fields, upsert a `PartProgress`).
   - `HistoryTest`: recording part 2 of 3 sets the history row's part fields and not `finished`; finishing part 3 of 3 sets `finished`; `resumePart` returns the next id after a finished part; paused history writes nothing; `removeFromHistory` removes part rows.
   - `BackupTest`: part progress survives export + restore.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*MigrationTest*' --tests '*HistoryTest*' --tests '*BackupTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain :ui:compileKotlinJvm
test -f core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/9.json
grep -q 'version = 9' core/src/commonMain/kotlin/library/Database.kt
grep -q 'AutoMigration(from = 8, to = 9)' core/src/commonMain/kotlin/library/Database.kt
grep -q 'tableName = "part_progress"' core/src/commonMain/kotlin/library/Entities.kt
grep -q 'fun Library.recordPartProgress' core/src/commonMain/kotlin/library/History.kt
grep -q 'fun Library.resumePart' core/src/commonMain/kotlin/library/History.kt
```

## Risks
- Another branch may also bump the database to 9. Before finishing, `git merge dev`; if dev is already at 9, move this to the next free version, regenerate the schema and rename the migration test.
- Room auto-migration adds nullable columns without a default; if KSP asks for `@ColumnInfo(defaultValue = "NULL")`, add it.
- `HistoryEntry`'s constructor is positional in `Backup.kt` and tests; append the new fields last so existing calls keep compiling.
