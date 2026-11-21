# Grill: deepening-3

Source: architecture review of 2026-11-20 (codebase-design vocabulary: deep modules, small interfaces, seams). Umbrella issue #48. Follows `docs/features/deepening/` and `docs/features/deepening-2/`, which are all merged; do not redo them.

## Items

1. **table-registry**: backup (`Backup.kt` `BACKED_UP` / `NOT_BACKED_UP`), device sync (`SyncSchema.kt` `SYNCED_TABLES`) and renumbering (`Renumber.kt` `RENUMBERED`) each list tables. One registry entry per Room table records its backup role, its sync role (keep condition, apply order, or local with a reason) and its id policy. A schema test walks the newest Room schema JSON and fails on a table with no sync decision, a synced child before its parent, or a synced table with a numeric id and no id policy. `BackupMappingTest` keeps its column check.
2. **item-actions**: `ItemMenu` (`ui/.../Media.kt`) and `PlayerActions` (`ui/.../player/PlayerActions.kt`) each decide the offered actions, toggle state, download offer and feedback. Deepen core `ItemActions` into a module that lists the offered actions with their state and performs one, returning a feedback event. Both renderers map actions to icons and labels and events to their notice surface.
3. **sync-session**: the protocol in `SyncService.kt` (`runSync`, the private `Connection`) only runs over an `SSLSocket`. It moves into a session that speaks `Message` over a duplex channel. TLS, discovery and pairing stay in the service shell. Two adapters: the TLS socket, and an in-memory pipe for tests. New tests cover paging with `more`, resuming from persisted cursors, version mismatch, a peer's `Bye`, and a cut connection.
4. **navigator**: `select`, `switchTo`, `lastDestination`, `inSettings`, the Settings placement and collapsing the player on navigation move out of `App.kt` into a plain navigator class. `NavController` is its adapter; `Shell` shrinks to what the navigator does not cover. Tests drive command sequences without Compose.
5. **visibility**: ADR 0026's per-surface rules are applied by hand at about 9 sites (`Feed.kt`, `NewUploads.kt`, `SmartPlaylists.kt` with its own `HiddenMatcher`, `Creators.kt`, `SearchSession.kt`, `ExploreSession.kt`, `ChannelTabs.kt`, Up next in `Distractions.kt`). One module takes a named surface and an item and decides. The feed keeps its post-SQL over-fetch.
6. **player-state**: `PlayerScreen.kt:179-452` holds view-mode state and rules (key fallthrough after `controller.perform`, the bookmark guard, collapse leaves fullscreen first, notice-to-snackbar policy). They move to a plain holder next to `ControlsAutoHide`, tested with `FakeEngine`.
7. **app-fixture**: `UiShots.kt` `env()` / `seed()` and `ui/jvmTest/.../TestHost.kt` each build the app graph. One fixture in `:testing` (or the ui test sources, wherever both can reach it) builds it and seeds named scenarios through `Library` instead of raw DAOs. UiShots and the ui tests use it.

## Decisions

1. **Scope**: all 7 items. Nothing here contradicts an ADR. The navigator was left out of deepening-2 for that round only.
2. **Formats are frozen**: the backup wire format (`BACKUP_VERSION = 1`), the sync wire protocol and its version, Room schema (no new version), stored setting keys and values all stay byte-identical.
3. **Behaviour is frozen** except for decision 4: visibility follows ADR 0026 exactly as it works today (a channel page shows words; hidden channels never touch the Feed, notifications or smart playlists).
4. **Item feedback**: the menu and the player show the same text for the same action. Lists show it through `Notices`, the player through its snackbar. Where the two download labels differ today, the menu's wording wins.
5. **Navigator location**: `ui` commonMain, since navigation belongs to the UI; plain Kotlin with no Compose types in its interface; tested in `ui/jvmTest`.
6. **Waves**: wave 1 in parallel: table-registry, sync-session, visibility, item-actions, navigator. Wave 2: player-state (after item-actions, because both touch the player) and app-fixture (last, because each wave-1 item may touch `UiShots.kt`).
7. **Gradle runs one at a time** across worktrees (`flock /tmp/tyba-gradle.lock ./gradlew ...`): the machine has memory for one build.
8. Each item keeps `./gradlew check` green; Android still compiles.
