---
id: 002.4
title: Skip segments core - fetch from segment extensions, per-category action, skip decision
wave: 002
depends_on: [001.1]
---

## Goal
The app side of the `segments` hook (grill §5): find installed extensions that declare `segments` and cover the item's source, fetch and merge their segments, keep a per-category action (skip / ask / ignore, default skip) in settings, and decide at a playback position whether to skip, ask or do nothing.

## Scope
In: `Segments.kt` and its test.
Not in: calling it during playback, the "Skipped · Undo" toast and the ask prompt (controller 003.1 and player UI 004.1), the Settings UI (003.3), drawing on the seek bar (003.2). No real segment extension (grill §5).

## Files
- `core/src/commonMain/kotlin/player/Segments.kt`
- `core/src/commonTest/kotlin/player/SegmentsTest.kt`

## Steps
Context from 001.1: `io.gitlab.marcosfariasdev.tyba.extensionapi.{Segment(startSeconds, endSeconds, category), SegmentCategory, Capability.SEGMENTS, Manifest.segmentSources}`, `ExtensionRuntime.segments(source, itemId, url)`. Existing core: `library.db.extensions().observeInstalled()` / `installed(id)`, `InstalledExtension.parsedManifest()` and `Library.openRuntime(id): ExtensionRuntime?` (both in `core/src/commonMain/kotlin/extension/Repos.kt`; the runtime is `AutoCloseable`, close it), `PlayItem`. Package `io.gitlab.marcosfariasdev.tyba.core.player`, explicit `public`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. Actions:
   ```kotlin
   public enum class SegmentAction { SKIP, ASK, IGNORE }
   public fun segmentSettingKey(c: SegmentCategory): String = "segments.${c.name.lowercase()}"
   public fun Library.segmentActions(): Flow<Map<SegmentCategory, SegmentAction>>   // every category present; missing/garbage = SKIP
   public suspend fun Library.setSegmentAction(c: SegmentCategory, a: SegmentAction)
   ```
   Build the flow from `db.settings().observe(key)` for each category (`combine`).
2. Fetching:
   ```kotlin
   /** Segments for [item] from every installed extension that declares SEGMENTS and lists item.source in segmentSources.
    *  A failing extension contributes nothing. Result sorted by start, exact duplicates removed. */
   public suspend fun Library.fetchSegments(item: PlayItem): List<Segment>
   ```
   Read the installed list once (`db.extensions().observeInstalled().first()`), filter by parsed manifest, call each extension (`openRuntime(id)?.use { it.segments(item.source, item.itemId, item.url) }`) and catch `Exception` per extension (rethrow `CancellationException`). Drop segments with `endSeconds <= startSeconds`.
3. Decision (pure, called on every position tick):
   ```kotlin
   public sealed interface SkipDecision {
       public data object None : SkipDecision
       public data class Skip(val segment: Segment, val toMillis: Long) : SkipDecision
       public data class Ask(val segment: Segment) : SkipDecision
   }
   /** The first segment containing [positionMillis] (start <= pos < end - 500 ms) that is not in [handled] and whose action is not IGNORE. */
   public fun decideSkip(positionMillis: Long, segments: List<Segment>, actions: Map<SegmentCategory, SegmentAction>, handled: Set<Segment>): SkipDecision
   ```
   `toMillis = (endSeconds * 1000).toLong()`. The caller adds a segment to `handled` once it skipped, asked, or the user undid, so a segment fires once per load (seeking back into it does not re-skip; assumption).
4. `SegmentsTest.kt`:
   - `decideSkip`: inside → Skip with end; ASK → Ask; IGNORE → None; handled → None; the last 500 ms → None; overlapping segments → the first by start.
   - `segmentActions` defaults to SKIP for all seven and round-trips a change (`testLibrary()`).
   - `fetchSegments`: install two signed extensions into `testLibrary()` the way `core/src/commonTest/kotlin/library/FeedTest.kt` `refreshMixed` does (a `Keys()` from `core/src/commonTest/kotlin/extension/Fixtures.kt`, `Repo`, `InstalledExtension` with the manifest JSON from `lenientJson.encodeToString(manifest)` and `keys.sign(...)`): one with `capabilities = setOf(Capability.SEGMENTS), segmentSources = listOf("youtube")` returning two segments, one covering another source; plus one whose bundle throws. For a `PlayItem(source = "youtube", …)` the result is the first extension's segments, sorted. Extension ids must match `[a-z0-9][a-z0-9.-]*` and be distinct (`manifest().copy(id = "seg.a", …)`).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*SegmentsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- `openRuntime` re-verifies the signature on every call; fine for one call per item. Do not cache runtimes here.
- An extension that hangs blocks the fetch; wrap each call in `withTimeoutOrNull(10_000)`.
