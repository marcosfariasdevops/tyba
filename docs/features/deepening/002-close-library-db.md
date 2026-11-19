---
id: 002.1
title: Close Library.db behind a subscriptions module and read models
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
The UI stops reaching into Room. A `library.subscriptions` module owns subscription reads and writes (subscribe in one transaction), small read models replace the repeated DAO combines, every `library.db.*` call leaves `ui/src/commonMain`, and `Library.db` becomes `internal`.

## Scope
In scope:
- New `Subscriptions` class exposed as `Library.subscriptions`: `all`, `failed`, `of`, `subscribe` (rows and memberships in one transaction), `remove`, `importAll`.
- Read models: `groupedSubscriptions()`, `installedExtensions()`, plus `groups()`, `extensionRepos()`, `grants()` for the screens that need only those.
- Replace every `library.db.*` in `ui/src/commonMain` (001.1 already removed the `settings()` ones). Known sites: `GroupsScreen.kt:92-95` and `:257-260` (the same combine twice), `SubscribeDialog.kt:45`, `SubscriptionsScreen.kt:91-94` and `:200` (deletes through the DAO), `FeedScreen.kt:116-119`, `ExtensionSettings.kt:83-87`, `ChannelScreen.kt` (`observeInstalled`), `BrowseScreen.kt:126,134`, `FailedSubscriptionsScreen.kt:37-38`, `ExtensionIcon.kt:39,45`, `Language.kt` (`observeInstalled`), `PlaylistOrigin.kt:50`, `DataSettings.kt` (`observeFailed`). Re-grep: `grep -rn 'library\.db' ui/src/commonMain`.
- `Library.db` becomes `internal`; fix the tests outside core that used it.

Not in scope (wave-2 siblings own these files; do not edit them): `Controller.kt`, `Manager.kt`, `Host.kt`, `App.kt`, `PlayerScreen.kt`, `PlayerPlatform.kt`, `ui/src/jvmTest/kotlin/TestHost.kt`, `ui/src/jvmTest/kotlin/FakeHost.kt`, `ui/src/jvmTest/kotlin/VideoSurfaceIdentityTest.kt`, `desktop/src/jvmTest/kotlin/shots/ShotsPlatform.kt`, `desktop/src/jvmTest/kotlin/shots/ShotsHost.kt`, desktop `Main.kt`. Core code keeps using `db` internally (it stays visible inside `:core` and its tests).

## Files
- `core/src/commonMain/kotlin/library/Library.kt`
- `core/src/commonMain/kotlin/library/Subscriptions.kt`
- `core/src/commonMain/kotlin/library/ReadModels.kt`
- `core/src/commonMain/kotlin/library/Subscribe.kt` (delete; its function moves into Subscriptions)
- `core/src/commonMain/kotlin/library/Channel.kt`
- `core/src/commonMain/kotlin/library/Merge.kt`
- `core/src/commonMain/kotlin/library/Imports.kt`
- `core/src/commonMain/kotlin/library/Opml.kt`
- `core/src/commonTest/kotlin/library/SubscriptionsTest.kt`
- `core/src/commonTest/kotlin/library/SubscribeTest.kt`
- `core/src/commonTest/kotlin/library/AvatarsTest.kt`
- `core/src/commonTest/kotlin/library/BrowseTest.kt`
- `core/src/commonTest/kotlin/library/ChannelTest.kt`
- `core/src/commonTest/kotlin/library/MergeTest.kt`
- `ui/src/commonMain/kotlin/GroupsScreen.kt`
- `ui/src/commonMain/kotlin/SubscribeDialog.kt`
- `ui/src/commonMain/kotlin/SubscriptionsScreen.kt`
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/commonMain/kotlin/ChannelScreen.kt`
- `ui/src/commonMain/kotlin/BrowseScreen.kt`
- `ui/src/commonMain/kotlin/FailedSubscriptionsScreen.kt`
- `ui/src/commonMain/kotlin/ExtensionIcon.kt`
- `ui/src/commonMain/kotlin/Language.kt`
- `ui/src/commonMain/kotlin/PlaylistOrigin.kt`
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/jvmTest/kotlin/ScreensSemanticsTest.kt`
- `ui/src/jvmTest/kotlin/LayoutSectionsTest.kt`
- `ui/src/jvmTest/kotlin/FailedSubscriptionsTest.kt`
- `ui/src/jvmTest/kotlin/PlaylistOriginTest.kt`
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. `core/src/commonMain/kotlin/library/Subscriptions.kt`:
   ```kotlin
   public class Subscriptions internal constructor(private val library: Library) {
       public fun all(): Flow<List<Subscription>>                              // db.subscriptions().observe()
       public fun failed(): Flow<List<Subscription>>                           // observeFailed()
       public fun of(source: String, creatorId: String): Flow<Subscription?>   // body of today's Library.subscription()
       /**
        * Creates [newGroups], writes the row (when missing) and the memberships of [groupIds] (allChannels = false only)
        * plus the new groups in one transaction, then starts the uploads fetch. Returns the created group ids.
        */
       public suspend fun subscribe(source: String, creator: CreatorRef, groupIds: Set<Long>, newGroups: List<String> = emptyList()): List<Long>
       /** Feed items and memberships go with the row through the foreign-key cascade. */
       public suspend fun remove(source: String, creatorId: String)
       public suspend fun importAll(subs: List<Subscription>, groups: List<Pair<String, List<SubKey>>> = emptyList(), skipped: Int = 0): ImportResult  // today's mergeImport
   }
   ```
   In `Library.kt`: `public val subscriptions: Subscriptions by lazy { Subscriptions(this) }` and change `public val db` to `internal val db` (constructor parameter stays, so `Library(db, ...)` still works everywhere).
   `subscribe`: one transaction via `library.db.useWriterConnection { tx -> tx.immediateTransaction { ... } }` (the pattern in `Queue.kt`), creating groups with the same rules as `createGroup` (name cleaning and the name-taken check; refactor `Groups.kt` helpers to take part in the transaction only if needed, else inline the DAO calls); then, outside the transaction, the existing `Library.subscribe(source, creator)` from `Browse.kt` (uploads fetch). Delete the `// shortcut: not one transaction` comment and `Subscribe.kt`.
   Move `Library.subscription` and `Library.unsubscribe` out of `Channel.kt` into `of`/`remove`; move `mergeImport` (Merge.kt) into `importAll` (keep `Merge.kt` helpers it needs, or delete the file if empty) and switch `Imports.kt`/`Opml.kt` to `subscriptions.importAll(...)`.
3. `core/src/commonMain/kotlin/library/ReadModels.kt`:
   ```kotlin
   /** What the groups screens, the group editor and the feed filter all combine. */
   public data class GroupedSubscriptions(
       val groups: List<Group>,
       val members: List<GroupMember>,
       val subscriptions: List<Subscription>,
       val extensions: List<InstalledExtension>,
   )
   public fun Library.groupedSubscriptions(): Flow<GroupedSubscriptions>   // combine of the four observes
   public fun Library.installedExtensions(): Flow<List<InstalledExtension>>
   public fun Library.groups(): Flow<List<Group>>
   public fun Library.extensionRepos(): Flow<List<Repo>>
   public fun Library.grants(): Flow<List<Grant>>
   ```
4. UI: replace each `library.db.*` site. `GroupsScreen.kt` (both places) and `FeedScreen.kt` read `groupedSubscriptions()` once (`collectAsState(null)` where the screen needs "not loaded yet"; keep each screen's current null/empty semantics). `SubscriptionsScreen.kt:200` uses `library.subscriptions.remove(...)` (memberships and feed items now go too, through the cascade, matching the other unsubscribe paths). `SubscribeDialog.kt` uses `groups()` and `subscriptions.subscribe(...)`; `ChannelScreen.kt` and `FailedSubscriptionsScreen.kt` use `subscriptions.of/remove`; extension lists use `installedExtensions()`; `ExtensionSettings.kt` uses `extensionRepos()`, `installedExtensions()`, `grants()`; `DataSettings.kt` uses `subscriptions.failed()`.
5. Tests outside `:core` cannot see `db` any more:
   - ui tests (`ScreensSemanticsTest`, `LayoutSectionsTest`, `FailedSubscriptionsTest`, `PlaylistOriginTest`): `val db = testDatabase(); val lib = testLibrary(db)` (the ui `testLibrary(db)` wrapper and `testDatabase()` from `:testing` exist since 001.2), then seed with `db.subscriptions()...`.
   - `UiShots.kt`: `Env` gets `val db: TybaDatabase` (the database `env()` builds); `e.library.db.close()` becomes `e.db.close()`; settings writes become `e.library.set(<Pref>, value)` where 001.1 added a pref, else `e.db.settings().put(...)`.
6. Core tests: new `SubscriptionsTest.kt`: `subscribe` writes row + memberships + new groups, skips allChannels groups, and leaves nothing behind when a new group name is taken (transaction rolls back); `remove` drops the row, its memberships and feed items; `of` emits on change; `failed` lists only rows with `lastError`; `importAll` keeps today's merge results. Port `SubscribeTest.kt` and update `AvatarsTest`, `BrowseTest`, `ChannelTest`, `MergeTest` to the moved functions.
7. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*SubscriptionsTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
grep -q 'internal val db' core/src/commonMain/kotlin/library/Library.kt
! grep -rnE 'library\.db\b' ui/src/commonMain
! grep -rnE '\bdb\.(subscriptions|groups|extensions|settings|feed|history|queue|downloads|playlists|channelCache|itemCategories|partProgress)\(\)' ui/src/commonMain
test ! -e core/src/commonMain/kotlin/library/Subscribe.kt
```

## Risks
- Creating groups inside the transaction: `createGroup` may call suspend helpers that open their own connection; inside `immediateTransaction` use the DAOs directly or Room will block on the writer connection.
- `SubscriptionsScreen.kt:200` changes from a bare DAO delete to `remove`; both delete the same row, the cascade already handled memberships, so the visible behaviour is the same.
- A public inline function in core that touches `db` would stop compiling once `db` is internal; there is none today. If one appears, mark the needed member `@PublishedApi internal`.
- 002.2 and 002.3 edit core and ui files in parallel; stay inside the files listed here.
