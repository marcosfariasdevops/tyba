# Grill: deepening

Source: codebase-design review (deep modules, small interfaces). Six refactors.

## Items

1. **typed-prefs**: `Pref<T>` in core library (key, default, enc, dec). `Library.pref(p): Flow<T>` (unset or undecodable gives the default); `Library.set(p, v)` (default deletes the key). Keep the legacy `MOBILE` to `PHONE` alias and the `device.*` backup exclusion. Migrate core Appearance, Accessibility, DataSaver, Interface, FeedDensity and SearchKeys, and UI `*Settings.kt` and `Language.kt`. Add a Compose `rememberPref` helper. Fold the per-setting tests into one `PrefTest`.
2. **close-library-db** (after 1): a `library.subscriptions` module (all, failed, of, subscribe in one transaction, remove, importAll); `groupedSubscriptions()` and `installedExtensions()` read models. Replace every `library.db.*` in `ui/src/commonMain` (for example `SubscriptionsScreen.kt:200` deletes through the DAO; `GroupsScreen.kt:92-95,257-260` repeat one combine). Then make `Library.db` internal.
3. **engine-contract**: an abstract `EngineContract` test suite for `PlayerEngine` (mute across load, `Ended` once, started gate). Make Media3 and mpv agree. Setting the volume unmutes inside the engine, so the UI drops `engine.setMuted(false); engine.setVolume(v)` (`PlayerScreen.kt:272,571`, `MusicPlayer.kt:223`). One shared `FakeEngine`.
4. **playback-planner** (after 1 and 3): split `PlayerController.start`. `Library.resolveMedia(item, part)`, shared with download `Manager.resolveForDownload` (`Manager.kt:340`) and its audio pick (`Manager.kt:248`). `Library.playbackPrefs(item)` is the only reader of `player.*` settings. A pure `plan(resolved, prefs, sysLang): MediaSource` with table tests. `launchLoad` cancellation stays in the controller.
5. **channel-tabs**: move the paging state machine out of `ChannelScreen.kt:106-215` into a plain `ChannelTabs` state holder (StateFlows, `select`, `loadMore`; cached page then fetch, `distinctBy` merge, default tab) with coroutine tests.
6. **platform-seams** (after 3): split `PlayerPlatform` (keep engine and `VideoSurface`; `WindowMode` for fullscreen and picture-in-picture; `Screenshots` with a core-owned `screenshotName`). In `DownloadHost`, a nullable `ManifestFetcher` replaces the `supportsManifests` flag.

## Questions and answers

1. **Scope**: only the 6 items. The `MediaEntry` parameter refactor and the `App.kt` split are out.
2. **Mute on a new video**: mute carries over to the next video on both engines; Media3 stops resetting it in `load`. Setting the volume unmutes, inside the engine.
3. **Shared FakeEngine**: a new KMP module `:testing` holds `FakeEngine` and `testLibrary()`. Only test source sets depend on it (core commonTest, ui jvmTest, desktop jvmTest). Nothing test-only ships in the app.
4. **highContrast storage**: it stops storing `"false"` and deletes the key at the default, like every other setting. Reads are unchanged; no migration.
5. **Desktop metered bug**: `DesktopDownloadHost.unmetered()` always returns `true`, so the Wi-Fi-only rule for archive downloads (`Manager.kt:214`) never applies on desktop, although `trackMetered` keeps `library.metered` current. Fix it in item 6: `unmetered() = !library.metered.value`, with a test.
6. **Wave order**: wave 1 in parallel: typed-prefs, engine-contract, channel-tabs. Wave 2 in parallel: close-library-db, playback-planner, platform-seams.

## Assumptions

- Stored setting keys and values stay byte-identical, except highContrast (answer 4).
- Every item keeps `./gradlew` tests green (core, ui, desktop, harness). Android code must still compile.
- Follow tyba `AGENTS.md` and `docs/adr/`. No ADR covers these internals, so no new ADR is needed unless a plan changes a documented decision.
