---
id: 001.4
title: Coordinated feed refresh with a synced lease
wave: 001
depends_on: []
---

## Goal
Refs #226. Devices of a group avoid refreshing the same feed twice. A round writes a synced lease. A background round is skipped while another device's lease is valid. A device on battery skips a background round when the group finished one within the background-check interval. Rounds the user starts always run.

## Scope
In scope: the `refresh_lease` entity and DAO (database 38, auto-migration), its table-registry entry (synced, FEED type), `RefreshTrigger`, the lease check in `Refresh.round`, `Library.onBattery`, the background callers (startup round, desktop timer, Android worker), Android's battery reading.
Not in scope: network policy (002.1). The lease applies only while sync is on (`SyncOnPref`) and the FEED type is on (`SyncType.FEED.onPref`); otherwise rounds behave as today.

## Files
- `core/src/commonMain/kotlin/library/RefreshLease.kt` (new)
- `core/src/commonMain/kotlin/library/Refresh.kt`
- `core/src/commonMain/kotlin/library/Database.kt`
- `core/src/commonMain/kotlin/library/Tables.kt`
- `core/src/commonMain/kotlin/library/Library.kt`
- `core/src/commonMain/kotlin/library/Startup.kt`
- `core/schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase/38.json` (generated)
- `core/src/commonTest/kotlin/library/RefreshLeaseTest.kt` (new)
- `core/src/commonTest/kotlin/library/RefreshTest.kt`
- `core/src/commonTest/kotlin/library/MigrationTest.kt`
- `desktopApp/src/main/kotlin/Uploads.kt`
- `androidApp/src/main/kotlin/notify/AndroidUploads.kt`
- `androidApp/src/main/kotlin/download/AndroidDownloads.kt`

## Steps
Context: read `AGENTS.md`, `docs/features/sync-battery/grill.md`, `docs/adr/0028-device-sync.md` ("Versions"), `docs/adr/0090-a-backup-table-owns-its-backup-behaviour.md`, `Refresh.kt` whole, `Tables.kt` (the `Table(...)` list), `Database.kt` (entities, `DB_VERSION`, `autoMigrations`), `NewUploads.kt` (`BackgroundCheck`, `BackgroundCheckPref`), `MigrationTest.kt` (`fileAt`, `v36To37KeepsSizes`), `RefreshTest.kt`, `TableRegistryTest.kt`, `BackupTablesTest.kt`. Do not edit `sync/SyncHost.kt` or `sync/SyncService.kt` (other plans of this wave own them). `:core` uses explicit API mode. Comments: only `// why:` plus KDoc. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step with `Refs #226`.

1. `RefreshLease.kt`, package `...core.library`:
   ```kotlin
   /** Who refreshes the group's feed (ADR 0092): one row, synced last-writer-wins. [untilMillis]: the round's claim ends then; [finishedAtMillis]: when the group's last complete round ended. */
   @Entity(tableName = "refresh_lease")
   public data class RefreshLease(@PrimaryKey val id: Int = 0, val deviceId: String, val startedAtMillis: Long, val untilMillis: Long, val finishedAtMillis: Long? = null)
   @Dao public interface RefreshLeaseDao {
       @Query("SELECT * FROM refresh_lease WHERE id = 0") public suspend fun get(): RefreshLease?
       @Upsert public suspend fun put(l: RefreshLease)
   }
   /** [USER]: the user asked (pull to refresh, Refresh all, a new subscription); [BACKGROUND]: start-up and the periodic check. */
   public enum class RefreshTrigger { USER, BACKGROUND }
   internal const val LEASE_MILLIS: Long = 15 * 60_000L
   /** Whether this device runs the round. */
   internal fun leaseAllows(lease: RefreshLease?, me: String, now: Long, trigger: RefreshTrigger, onBattery: Boolean, intervalMillis: Long): Boolean
   ```
   Rules, in this order:
   1. USER: true.
   2. `lease != null && lease.deviceId != me && lease.untilMillis > now`: false (another device refreshes now).
   3. `onBattery && lease?.finishedAtMillis != null && now - lease.finishedAtMillis < intervalMillis`: false.
   4. Otherwise true.
2. `Database.kt`: add `RefreshLease::class` to `entities`, `public abstract fun refreshLease(): RefreshLeaseDao`, `DB_VERSION = 38`, `AutoMigration(from = 37, to = 38)`. Building `:core` (KSP) writes `core/schemas/.../38.json`; commit it.
3. `Tables.kt`: after `channel_cache`, add `Table("refresh_lease", BackupRole.Left("which device refreshes the group's feed now; sync state"), SyncRole.Synced(SyncType.FEED))`. If `TableRegistryTest` or `BackupTablesTest.everyTableHasACase` needs a matching case (for example a `BackupTables` entry or a seed row), add the least they require and list those test files in the commit.
4. `Library.kt`: `// why: Android sets it from the battery; the desktop counts as plugged in` then `public val onBattery: MutableStateFlow<Boolean> = MutableStateFlow(false)` next to `metered`.
5. `Refresh.kt`:
   - `RefreshResult` gains `val leftToPeer: Boolean = false`.
   - `Library.refresh(mode = SMART, trigger: RefreshTrigger = RefreshTrigger.USER, onProgress = {})` and `refreshLater(mode = SMART, trigger = USER)`. Thread `trigger` through `Refresh.round` and `later`. `retryAt` rounds use USER.
   - In `round`, after the `catchUp`: `val me = if (lib.prefValue(SyncOnPref) && lib.prefValue(SyncType.FEED.onPref)) lib.deviceSync.identity().id else null`. When `me != null`:
     - read `lease = lib.db.refreshLease().get()`;
     - if `!leaseAllows(lease, me, now, trigger, lib.onBattery.value, lib.prefValue(BackgroundCheckPref).minutes * 60_000)`, return `RefreshResult(0, emptyMap(), 0, leftToPeer = true)` without a round (state goes back to idle in the existing `finally`);
     - otherwise `put(RefreshLease(0, me, now, now + LEASE_MILLIS, lease?.finishedAtMillis))`.
   - After `round?.finish(...)`, when `me != null`: `put(lease.copy(untilMillis = clock(), finishedAtMillis = if (!stopped) clock() else previous))`. Use `NonCancellable` so a cancelled round still releases its lease.
6. Callers:
   - `Startup.kt` first round: `refresh(RefreshMode.SMART, RefreshTrigger.BACKGROUND)`.
   - `desktopApp/.../Uploads.kt`: `library.refreshLater(RefreshMode.SMART, RefreshTrigger.BACKGROUND)`.
   - `UploadsWorker.doWork`: before the round set `lib.onBattery.value = !isCharging(applicationContext)`, then `lib.refresh(RefreshMode.SMART, RefreshTrigger.BACKGROUND)`.
   - `AndroidDownloads.library(...)`: set `onBattery` once at open the same way.
   - Helper `isCharging(context)` in `AndroidUploads.kt`: `context.getSystemService(BatteryManager::class.java)?.isCharging == true`.
   - Every other caller keeps the USER default.
7. Tests:
   - `RefreshLeaseTest` (pure): `aUserRoundAlwaysRuns`, `anotherDevicesValidLeaseSkipsABackgroundRound`, `anExpiredLeaseLetsTheRoundRun`, `myOwnLeaseDoesNotBlockMe`, `onBatteryARecentGroupRoundSkips`, `pluggedInARecentGroupRoundStillRuns`, `noLeaseRuns`.
   - `RefreshTest`:
     - `aBackgroundRoundLeavesTheFeedToTheDeviceHoldingTheLease`: test library with `SyncOnPref` true, put a lease of "other" until now + 10 min, one subscription; BACKGROUND gives `leftToPeer` and the subscription is not refreshed; USER refreshes it.
     - `aRoundWritesTheLeaseAndStampsItsEnd`: after a USER round the lease has this device's id, `untilMillis <= now` and `finishedAtMillis` set.
     - `withSyncOffNoLeaseIsWritten`.
   - `MigrationTest.v37To38AddsTheRefreshLease`: `fileAt(37) {}`, open with `.tyba()`, `db.refreshLease().get() == null`, put and get one.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*RefreshLeaseTest*' --tests '*RefreshTest*' --tests '*MigrationTest*' --tests '*TableRegistryTest*' --tests '*BackupTablesTest*' --tests '*SyncSessionTest*' --tests '*FeedTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:compileAndroidMain :ui:compileKotlinJvm :desktopApp:compileKotlin :androidApp:compileDebugKotlin
```

## Risks
- Database 38: peers sync only at equal versions, so every device must update.
- Two devices that start at the same moment while offline from each other both refresh; that is harmless.
- `deviceSync.identity()` makes a key on first use; with sync on it already exists.
- The sync triggers for the new table are installed by `SyncStore.start` from `Tables.synced`; check that a peer gets the lease in `SyncSessionTest` terms if in doubt.
