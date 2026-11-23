---
id: 001.6
title: Typed playback markers observed over the now-playing flow
wave: 001
depends_on: []
---

## Goal
`core/src/commonMain/kotlin/diagnostics/Diagnostics.kt:65-73` `watchPlayback` marks free strings and decides whether to mark "playback closed" by scanning the history's text (`text.startsWith("playback")`); toggling audio-only on the playing item emits "playback opened" twice without a close; and diagnostics imports `PlayerController` (`:9`). Replace it with typed playback markers and an observer over `Flow<NowPlaying?>` that remembers whether a playback is open. The marker texts in the report stay exactly as today (ADR 0063).

## Scope
In scope:
- New `core/src/commonMain/kotlin/diagnostics/PlaybackMarkers.kt`: the marker type, the pure transition rule, the observer.
- `Diagnostics.kt`: `watchPlayback(nowPlaying: Flow<NowPlaying?>, scope)` uses them. Behaviour fix (grill decision 3): an audio-only toggle while an item plays marks "playback closed" then the new "playback opened..." instead of two opens.
- Texts frozen: `"playback opened"`, `"playback opened (audio only)"`, `"playback closed"`.

Transition kept for now: the two app entry points call `Diagnostics.watchPlayback(controller, scope)` (`desktopApp/src/main/kotlin/Main.kt:91`, `androidApp/src/main/kotlin/MainActivity.kt:68`), and those files belong to sibling 001.7 in this wave. So `Diagnostics` keeps a one-line overload `watchPlayback(controller: PlayerController, scope) = watchPlayback(controller.nowPlaying, scope)` with KDoc saying the entry points move to the flow form in 002.1; plan 002.1 deletes it and its `PlayerController` import. Everything else in `diagnostics` must not import `PlayerController`.

Not in scope: `MemoryHistory.kt`, `MemoryReport.kt` (`currentSession` stays, the report format is frozen), `DiagnosticsUi.kt`, `core/.../player/*` (001.3), the entry points (001.7), `download/Watcher.kt` (the download manager's own `watchPlayback` is another thing).

## Files
- `core/src/commonMain/kotlin/diagnostics/PlaybackMarkers.kt`
- `core/src/commonMain/kotlin/diagnostics/Diagnostics.kt`
- `core/src/commonTest/kotlin/diagnostics/PlaybackMarkersTest.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mst start`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #139` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine), and never `scripts/shots.sh`. Comments follow the repo policy: only `// why:` comments and KDoc on public or internal API.
2. `PlaybackMarkers.kt` (package `io.gitlab.marcosfariasdev.tyba.core.diagnostics`):
   ```kotlin
   /** What the player did, as the memory history marks it (ADR 0063); [text] is the marker's text in the report, frozen. */
   public enum class PlaybackMarker(public val text: String) {
       OPENED("playback opened"),
       OPENED_AUDIO_ONLY("playback opened (audio only)"),
       CLOSED("playback closed"),
   }

   /** What a playback marker looks at: which item plays, and whether as audio only. */
   internal data class Playing(val source: String, val itemId: String, val audioOnly: Boolean)

   /**
    * The markers for the player moving from [before] to [after] (null: nothing plays). An item opening marks OPENED or OPENED_AUDIO_ONLY;
    * nothing playing after something played marks CLOSED; the same item switching audio-only marks CLOSED then the new open; another item
    * replacing one marks only its open, as before. Nothing when they are equal.
    */
   internal fun playbackMarkers(before: Playing?, after: Playing?): List<PlaybackMarker>

   /** Marks each change of [nowPlaying] with [mark]; remembers what it saw open, so a close is marked only after an open in this run. */
   internal suspend fun observePlayback(nowPlaying: Flow<NowPlaying?>, mark: (PlaybackMarker) -> Unit)
   ```
   `observePlayback`: `nowPlaying.map { n -> n?.let { Playing(it.item.source, it.item.itemId, it.audioOnly) } }.distinctUntilChanged()`, a local `var open: Playing? = null`, for each value `playbackMarkers(open, it).forEach(mark); open = it`. The first value null marks nothing (nothing was open in this run), which is what the history scan at `Diagnostics.kt:69` approximated.
3. `Diagnostics.kt`:
   ```kotlin
   /** Marks each item that opens in the player, whether it plays video, and the player closing. */
   public fun watchPlayback(nowPlaying: Flow<NowPlaying?>, scope: CoroutineScope) {
       scope.launch { observePlayback(nowPlaying) { mark(it.text) } }
   }
   /** The entry points' form until 002.1 moves them to [watchPlayback] with the flow. */
   public fun watchPlayback(controller: PlayerController, scope: CoroutineScope): Unit = watchPlayback(controller.nowPlaying, scope)
   ```
   Replace `:65-73`. The `currentSession` scan and the string literals leave this file. Keep `mark(text: String)` public (other callers mark screens, decoders, memory trims).
4. `PlaybackMarkersTest.kt`: keep `aRunThatStartsWithNothingPlayingMarksNoCloseEvenAfterAnEarlierRunPlayed` but call `Diagnostics.watchPlayback(c.nowPlaying, backgroundScope)`. Add:
   - `transitions`: a table over `playbackMarkers`: null->null []; null->A [OPENED]; null->A(audio) [OPENED_AUDIO_ONLY]; A->null [CLOSED]; A->A []; A->A(audio) [CLOSED, OPENED_AUDIO_ONLY]; A(audio)->A [CLOSED, OPENED]; A->B [OPENED]; A->B(audio) [OPENED_AUDIO_ONLY].
   - `textsAreTheReportsOwn`: the three `text` values equal the literals in Scope.
   - `anAudioOnlyToggleClosesThenOpens`: with a `MutableStateFlow<NowPlaying?>` fed null, A, A.copy(audioOnly = true), null through `Diagnostics.watchPlayback(flow, backgroundScope)`, with `runCurrent()` after each value (a StateFlow keeps only the latest): `markers()` is `[APP_START, "playback opened", "playback closed", "playback opened (audio only)", "playback closed"]`.
   - `loadingStatesOfOneItemMarkOnce`: A loading then A loaded (same item, `loading` differs): one "playback opened".
5. Run the acceptance commands; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*PlaybackMarkersTest*' --tests '*MemoryHistoryTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*DiagnosticsTest*'
flock /tmp/tyba-gradle.lock ./gradlew check
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
test -f core/src/commonMain/kotlin/diagnostics/PlaybackMarkers.kt
! grep -n 'startsWith("playback")' core/src/commonMain/kotlin/diagnostics/Diagnostics.kt
! grep -n '"playback ' core/src/commonMain/kotlin/diagnostics/Diagnostics.kt
! grep -rn 'PlayerController' core/src/commonMain/kotlin/diagnostics --include=*.kt | grep -v 'Diagnostics.kt'
test "$(grep -c 'PlayerController' core/src/commonMain/kotlin/diagnostics/Diagnostics.kt)" -le 2
```

## Risks
- The observer runs on the scope it is given (the main scope in the apps): it must not block; `mark` writes the history file as before.
- Behaviour change by design: an audio-only toggle now reads as close-then-open in the report, so the report's marker jumps line up with the real reload.
- The overload with `PlayerController` is temporary; 002.1 removes it with the two call sites. Do not add new callers of it.
- Siblings: 001.3 owns `core/.../player/*`; 001.7 owns `desktopApp/src/main/kotlin/Main.kt` and `androidApp/src/main/kotlin/MainActivity.kt`. Do not edit them.
