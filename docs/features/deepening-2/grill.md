# Grill: deepening-2

Source: architecture review of 2026-11-18 (codebase-design vocabulary: deep modules, small interfaces, seams). Follows `docs/features/deepening/` (waves 001 and 002, all merged; do not redo them). The group membership rule is already merged as `Group.includes(source, member)` in `core/.../library/Feed.kt`, used by `filterFeed` and `SubscriptionsScreen`.

## Items

1. **search-session**: move the search state machine out of `ui/.../BrowseScreen.kt:78-222` (`SearchSession`, `apply`, `fetch`, `run`, the scope `LaunchedEffect`, `pendingSearch`) and the explore paging out of `ui/.../ExplorePane.kt:55-155` (`ExploreSession`, `rememberExplore`) into core holders made by `Library` factories, the same shape as `ChannelTabs` (StateFlows; `submit(query)`, scope change, `loadMore`). Cache freshness (`SearchCache.isFresh`) moves behind the seam: the UI never calls it. `Shell.pendingSearch` (`App.kt:240`, `Components.kt:123-132`) becomes a `submit(query)` call. Coroutine tests like `ChannelTabsTest`: stale generation dropped, all sources failed vs partial failure, scope grow fetches only the added source, scope shrink filters, repeated query hits the cache, explore paging and the All merge.
2. **extension-call**: one core module behind `openRuntime` (`core/.../extension/Repos.kt:119`) that runs a call against a source: open/close lifecycle, one "not installed" outcome, cancellation-safe error text, and the per-source batch pattern `refresh` hand-rolls (`Feed.kt:100-145`). Migrate the call sites in `library/{Browse,Channel,SyncedPlaylists,Feed,Avatars,AutoCategory}.kt`, `player/{TimedComments,Resolve,Segments}.kt`, `extension/Chat.kt`. One shared error-text helper replaces the `message ?: simpleName ?: "error"` copies in core.
3. **groups-read-model**: extend `GroupedSubscriptions` (`core/.../library/ReadModels.kt`) so it carries per-group members and counts (computed with `Group.includes`), replacing the recomputation in `GroupsScreen.kt:100,122-135,284,328` and `SubscriptionsScreen.kt`. One `sourceName(source, ...)` resolver (RSS gets the UI-supplied localised label; missing extension falls back to the id, or to the screen's missing label where it shows one today) replaces the copies in `SubscriptionsScreen.kt:151`, `GroupsScreen.kt`, `FeedScreen.kt:236`, `FailedSubscriptionsScreen.kt:55`, `ChannelScreen.kt:180`.
4. **prefs-rest**: express the remaining hand-written settings as `Pref`s: `integrations/Integrations.kt:44-66`, `download/DownloadSettings.kt:31-49`, `download/Manager.kt:72,167` (`currentLocation`, `moveTo`), `library/{History,AutoCategory}.kt`, `player/{TimedComments,Selection,Segments}.kt`, `extension/Images.kt`. Device-only becomes a property of the pref/key; `Backup.kt:139,196` and `SettingsDao.kt:17` read it instead of repeating `device.`.
5. **backup-mapping**: one mapping per table (entity to wire form and back) in `core/.../library/Backup.kt` with an explicit, commented list of excluded columns (download progress, attempts, ids, ...). A round-trip test fills every column of every table, exports, restores into an empty library and compares entities; adding a column without mapping or excluding it fails the test.
6. **download-split**: split `core/.../download/Manager.kt` into the queue/rows manager, an artifact-fetch module (chosen download + dir to file, subtitles, size; single, mux, manifest; subtitle conversion and fallback naming; `.part` rename; cancelled-row cleanup) and a download-store module (managed-path containment, move, delete). Row actions move to a pure function in `download/Rules.kt` (actions offered per `DownloadEntry`, plus a kept-bytes summary next to `archiveUsedBytes`); `ui/.../DownloadsSection.kt:65,88-130` maps them to strings and icons. Tests: artifact fetch against a fake HTTP client and a temp dir; store never deletes outside a download location; row actions as a table test in `RulesTest`.
7. **item-status**: a core lookup giving watched, progress and downloaded for an item (Library flows). `MediaEntry` (`ui/.../Media.kt:568-600`) reads it and drops those parameters; Feed (`FeedScreen.kt:122-125,215-221`), History (`HistorySection.kt:107-108`), Browse, Channel, RemotePlaylist and Playlist pages stop computing them.

## Questions and answers

1. **Scope**: all 7 items. The `AppNavigator` (nav state machine in `App.kt:157-200`) is out.
2. **Pref stored values**: at the default the key is deleted instead of written as `"false"` (as for highContrast). Reads unchanged, no migration. Device-only is a property of the pref; backup uses it in both directions.
3. **Missing extension**: one type and text everywhere: `ExtensionRejected("extension not installed: <source>")`. Other failures keep their current text.
4. **Unavailable downloads**: the UI's stricter rule wins: no retry for a FAILED row with `UNAVAILABLE_ERROR`. `nextStatus` refuses RESUME for it; a test pins it.
5. **Badges**: every list shows the same watched, progress and downloaded badges for the same item (visible change on Browse, Channel and playlist pages).
6. **Sessions location**: core, made by `Library` factories like `Library.channelTabs(...)`, tested in core.
7. **Waves**: wave 1 in parallel: extension-call, prefs-rest, backup-mapping, download-split. Wave 2 in parallel: search-session, groups-read-model, item-status.

## Assumptions

- backup-mapping uses prefs-rest's device-only property. If they overlap in `Backup.kt`, merge them into one item, or put backup-mapping in wave 2; the planner decides.
- download-split and prefs-rest both touch `Manager.kt` (72, 167): the planner avoids sibling overlap (move those lines into one item, or order them).
- Stored setting keys and values stay byte-identical except answer 2.
- Every item keeps `./gradlew` tests green (core, ui, desktop, harness); Android must still compile.
- Follow tyba `AGENTS.md` and `docs/adr/`. No ADR covers these internals.
