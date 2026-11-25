---
id: 002.5
title: Own volumes - add and move in one transaction (finding 10)
wave: 002
depends_on: []
---

## Goal
Issue #198, finding 10: `addCustomVolume` and `moveToCustomVolume` read the series' volumes, then write several rows, outside a transaction. Two calls at once (two quick taps, or a sync batch landing meanwhile) read the same state: two volumes get the same position, or one move undoes the other; a failure halfway leaves a chapter in no volume or in two.

## Scope
In: `addCustomVolume` and `moveToCustomVolume` in `library/Volumes.kt` each run their read and all their writes in one immediate write transaction (`db.useWriterConnection { tx -> tx.immediateTransaction { ... } }`, as `createSmartPlaylist` in `SmartPlaylists.kt` does). Signatures and results unchanged.
Not in: `volumesOf`, the other volume functions (single-statement writes), backup of volumes (finding 4 is already fixed by #197), UI.

## Files
- `core/src/commonMain/kotlin/library/Volumes.kt`
- `core/src/commonTest/kotlin/library/VolumesTest.kt`

## Steps
Ground rules (every step):
- Work only in your feature worktree. Read `AGENTS.md` first. Never add source or scraping code (ADR 0003).
- Gradle is shared with parallel agents: always run it as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew ...` (worktrees have no `local.properties`). Never run `./gradlew --stop` or kill Kotlin daemons: other agents use them.
- Tests first: write the test, run it and see it fail for the reason the finding names, then fix. Tests use real in-memory libraries (`testLibrary()`, the `:testing` module) and hand-written fakes like the neighbouring tests; no mocking libraries (`mstack check` runs `no-mocks`).
- Comments: only `// why: ...` comments, KDoc on public items; no other comments. `:core` uses explicit API mode (`public`/`internal` on every declaration).
- Settings only through `pref`/`prefValue`/`set` on a `Pref`; never a function that only forwards to a public `Pref`.
- Commit per step with Conventional Commits (`fix(<area>): ...`), and end every commit message with a line `Refs #198` (your branch name may not carry the issue number, so the hook will not add it). Run `mstack check` before each commit.

Context: package `io.gitlab.marcosfariasdev.tyba.core.library`. Read `docs/adr/0088-volumes-without-source-support-and-own-volumes.md`, `Volumes.kt` (`addCustomVolume`, `moveToCustomVolume`, `CustomVolumeDao`), `SmartPlaylists.kt` (`createSmartPlaylist` for the transaction idiom and imports `androidx.room.immediateTransaction`, `androidx.room.useWriterConnection`) and `VolumesTest.kt` (the "Library storage" tests with `testLibrary()` and `SRC`).

1. Tests first, in `VolumesTest.kt`:
   - Concurrent adds: `withContext(Dispatchers.Default) { List(40) { i -> async { l.addCustomVolume(SRC, "sr", "V$i") } }.awaitAll() }`; the stored positions (`l.db.customVolumes().list(SRC, "sr").map { it.position }.sorted()`) are exactly `0..39`.
   - Concurrent moves: volumes A and B, and A holding ids `c1..c40`; move each `ci` from A to B in its own concurrent call (`async { l.moveToCustomVolume(SRC, "sr", b.id, listOf("c$i")) }` on `Dispatchers.Default`); afterwards B holds all forty ids (in any order) and A none.
   Run them several times (`--rerun` or repeat the body in a loop of 5) and confirm they fail today (duplicate positions / lost moves). If one does not fail reliably, raise the count, not the timing.
2. Fix: wrap the bodies of `addCustomVolume` and `moveToCustomVolume` in `db.useWriterConnection { tx -> tx.immediateTransaction { ... } }` (the read included), returning `made` from `addCustomVolume`. Add a `// why:` on one of them (the read decides the writes; two calls at once must not read the same state). Commit.
3. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:jvmTest --tests '*VolumesTest*' --tests '*ComicShelfTest*' --tests '*BackupTablesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:compileAndroidMain
```

## Risks
- The concurrency tests prove the race only probabilistically before the fix; after it they are deterministic (the writer is serialized). Keep them fast (in-memory DB).
- A transaction must not call a suspend function that waits on another writer (deadlock); these bodies only use `CustomVolumeDao`.
