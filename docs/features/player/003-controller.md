---
id: 003.1
title: Player controller (resolve, resume, history, segments, queue, speed, live) and app wiring
wave: 003
depends_on: [002.1, 002.2, 002.3, 002.4, 002.5, 002.6]
---

## Goal
The one global player (grill §6): a `PlayerController` in `:core` that turns a `PlayItem` into playback (RSS enclosure, or extension `detail` + `streams` + segments), resumes, records history, skips segments, advances the queue, remembers speed, handles live (grill §2, §4, §5, §11, assumptions); and the wiring that gives `App` one controller and one platform per process, with an overlay slot for the full player and a mini-player slot (stubs here, built in 004.1 and 004.3).

## Scope
In: `Controller.kt` + test, `PlayerUi.kt` (UI holder + CompositionLocal), `App.kt` (new signature, overlay, back), stub `PlayerScreen.kt` and `MiniPlayer.kt`, desktop `Main.kt`, Android `MainActivity.kt`.
Not in: the real player screen, mini-player, feed changes, pickers, seek bar, history tab, settings (wave 003 siblings and wave 004). Feed taps still open the browser until 004.2.

## Files
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt`
- `ui/src/commonMain/kotlin/player/PlayerUi.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/player/MiniPlayer.kt`
- `ui/src/commonMain/composeResources/values/strings_player_stub.xml`
- `ui/src/commonMain/composeResources/values/strings_miniplayer_stub.xml`
- `ui/src/commonMain/kotlin/App.kt`
- `desktop/src/jvmMain/kotlin/Main.kt`
- `android/src/main/kotlin/MainActivity.kt`

## Steps
Context (merged before this wave): 001.1 `PlayItem`, `PlayerEngine`/`EngineState`/`EngineEvent`/`MediaSource`, `PlayerPlatform`, test `FakeEngine` (`loaded`, `seeks`, `cap`, `navigation`, mutable `state`/`events`). 002.1 `Quality`, `defaultQuality()`, `heightsOf`, `audioLanguagesOf`, `hasAdaptive`, `pickAudioLanguage`, `buildSource`, `podcastStreams`. 002.2 `recordProgress`, `resumePosition`, `historyPaused`. 002.3 `queue()`, `takeNext()`, `playNext()`. 002.4 `fetchSegments`, `segmentActions()`, `decideSkip`, `SkipDecision`. 002.5 `DesktopPlayerPlatform(scope, window: () -> WindowState?)` (`desktop/src/jvmMain/kotlin/player/DesktopPlayerPlatform.kt`). 002.6 `AndroidPlayerPlatform.get(context)` and `.attach(activity)` (`android/src/main/kotlin/player/AndroidPlayerPlatform.kt`). Read those files before starting. Existing: `Library.openRuntime(source)` (`core/.../extension/Repos.kt`), `RSS_SOURCE`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. `Controller.kt` (package `io.gitlab.marcosfariasdev.tyba.core.player`, explicit `public`):
   ```kotlin
   public const val SPEED_SETTING: String = "player.speed"
   public const val AUDIO_ONLY_SETTING: String = "player.audioOnly"
   public val SPEEDS: List<Float> = (1..12).map { it * 0.25f }   // 0.25..3.0

   public data class NowPlaying(
       val item: PlayItem,
       val loading: Boolean = true,
       val error: String? = null,
       val detail: Detail? = null,          // extensionapi.Detail: description, chapters
       val streams: Streams? = null,
       val segments: List<Segment> = emptyList(),
       val live: Boolean = false,
       val quality: Quality = DEFAULT_QUALITY,
       val audioLanguage: String? = null,
       val audioOnly: Boolean = false,
   )

   public sealed interface PlayerNotice {
       public data class Skipped(val segment: Segment) : PlayerNotice    // "Skipped: sponsor · Undo"
       public data class AskSkip(val segment: Segment) : PlayerNotice    // "Skip sponsor?"
       public data class Failed(val message: String) : PlayerNotice
   }

   public class PlayerController(
       private val library: Library,
       public val engine: PlayerEngine,
       private val scope: CoroutineScope,                      // main-thread scope; every engine call runs in it
       private val systemLanguage: () -> String = { java.util.Locale.getDefault().language },
   ) {
       public val nowPlaying: StateFlow<NowPlaying?>
       public val notices: SharedFlow<PlayerNotice>
       public fun open(item: PlayItem)                 // scope.launch { play(item) }
       public suspend fun play(item: PlayItem)
       public fun togglePlay(); public fun seekTo(ms: Long); public fun seekBy(deltaMs: Long)
       public fun seekToFraction(f: Float)             // 0..1 of duration ('0'–'9' keys)
       public fun goLive()
       public fun setSpeed(speed: Float)              // ignored for live; clamped to SPEEDS; persisted
       public fun stepSpeed(up: Boolean)              // next/previous entry of SPEEDS
       public fun setQuality(q: Quality)             // current item only (the default lives in Settings)
       public fun setAudioLanguage(lang: String?)    // separate streams: reload at the current position; adaptive: engine.selectAudio by matching track
       public fun setAudioOnly(on: Boolean)          // persisted; reloads at the current position
       public fun acceptSkip(segment: Segment); public fun undoSkip(segment: Segment)
       public suspend fun next(); public suspend fun previous()
       public suspend fun close()                    // save progress, engine.stop(), nowPlaying = null
       internal suspend fun onState(s: EngineState)  // called for every engine state; tests call it directly
       internal suspend fun onEvent(e: EngineEvent)
   }
   public fun qualityChoices(np: NowPlaying?, s: EngineState): List<Int> = if (s.videoHeights.isNotEmpty()) s.videoHeights else np?.streams?.let(::heightsOf).orEmpty()
   ```
   Behaviour:
   - `init`: launch collectors `engine.state.collect { onState(it) }`, `engine.events.collect { onEvent(it) }`, and `library.queue().collect { engine.setQueueNavigation(hasPrevious = played.isNotEmpty(), hasNext = it.isNotEmpty()) }`.
   - `play(item)`: save progress of the current item; push the current item on an in-memory `played` stack (cap 50) unless it came from `previous()`; set `NowPlaying(item, loading = true)`; reset the handled-segments set. Resolve: `RSS_SOURCE` → `podcastStreams(item)`, no detail, no segments; else `library.openRuntime(item.source)?.use { rt -> detail = runCatching { rt.detail(item.itemId) }.getOrNull(); rt.streams(item.itemId) }` (null runtime → `Failed("No extension for <source>")`), and segments via `fetchSegments(item)` concurrently (`coroutineScope { async { … } }`). Live = `streams.live || item.type == LIVE`. Start = `if (live) 0 else library.resumePosition(item)`. Quality = `defaultQuality().first()`, audio language = `pickAudioLanguage(audioLanguagesOf(streams), systemLanguage())`, audio only = setting. `engine.load(buildSource(...))`, then `engine.setSpeed(if (live) 1f else savedSpeed)`, `engine.play()`. Any exception (not cancellation) → `nowPlaying.error`, `Failed(message)`.
   - `onState(s)`: while an item is loaded and not live: every 5 s of `library.clock()` while playing, and on every playing → paused edge, `recordProgress(item, s.positionMillis, s.durationMillis, live)`. Segments: `decideSkip(s.positionMillis, segments, actions, handled)` (actions from `segmentActions()` collected into a field) → `Skip`: add to handled, `engine.seekTo(toMillis)`, emit `Skipped`; `Ask`: add to handled, emit `AskSkip`. Live: record once on load (position 0) so it shows in History.
   - `onEvent(Ended)`: `recordProgress(item, duration, duration, false)` (marks finished), then `next()`. `NextRequested` → `next()`; `PreviousRequested` → `previous()`.
   - `next()`: `library.takeNext()?.let { play(it) }` (empty queue: nothing). `previous()`: position > 5 s or empty `played` → `seekTo(0)`; else `library.playNext(current)`, pop `played` and play it without pushing.
   - `acceptSkip(seg)` → `seekTo(end)`; `undoSkip(seg)` → `seekTo(start)` (the segment stays handled, so it does not re-skip).
   - `close()`: save progress, `engine.stop()`, `nowPlaying = null`.
2. `ControllerTest.kt` (`runTest`; `PlayerController(testLibrary(...), FakeEngine(), backgroundScope)`; drive with `play(...)`, `onState(...)`, `onEvent(...)` directly; RSS items avoid extensions): RSS item loads its URL as progressive with `startMillis` from an existing history row (60 s) and 0 when the row is finished; progress is recorded on a playing → paused edge and not while history is paused; `Ended` marks finished and plays the queued next item, `navigation` reflects the queue; `previous()` within 5 s returns to the prior item and puts the current one back at the queue head; an extension item: install one signed extension into `testLibrary()` the way `core/src/commonTest/kotlin/library/FeedTest.kt` `refreshMixed` does, with id `seg.ext`, capabilities `DETAIL, STREAMS, SEGMENTS`, `segmentSources = listOf("seg.ext")`, whose bundle returns a detail with one chapter, one progressive stream and a sponsor segment 10–20 s; `play(PlayItem(source = "seg.ext", …))` exposes the detail and segments in `nowPlaying`, then `onState(position = 12 s, playing)` seeks to its end and emits `Skipped`, ASK emits `AskSkip` and does not seek, `undoSkip` seeks back and it does not fire again; live (`type = LIVE`) loads with start 0 and speed stays 1 after `setSpeed(2f)`; `setSpeed` persists and is applied on the next load; `stepSpeed` clamps at 0.25 and 3.0.
3. `ui/src/commonMain/kotlin/player/PlayerUi.kt`:
   ```kotlin
   class PlayerUi(val library: Library, val controller: PlayerController, val platform: PlayerPlatform) {
       var expanded by mutableStateOf(false)
       fun open(item: PlayItem) { controller.open(item); expanded = true }
   }
   val LocalPlayerUi = staticCompositionLocalOf<PlayerUi> { error("PlayerUi not provided") }
   ```
4. Stubs with the final signatures (004.1 and 004.3 replace the bodies, not the signatures):
   - `PlayerScreen.kt`: `@Composable fun PlayerScreen(player: PlayerUi, onCollapse: () -> Unit)`: `platform.VideoSurface(Modifier.fillMaxWidth().aspectRatio(16f / 9f))`, the title from `controller.nowPlaying`, an `IconButton` (content description from a string resource) calling `onCollapse`.
   - `MiniPlayer.kt`: `@Composable fun MiniPlayer(player: PlayerUi, modifier: Modifier = Modifier)`: a `ListItem` with the title, a play/pause `IconButton` (`controller.togglePlay()`), click → `player.expanded = true`.
   Strings: `ui/src/commonMain/composeResources/values/strings_player_stub.xml` (keys `player_stub_*`, used only by `PlayerScreen.kt`) and `strings_miniplayer_stub.xml` (keys `miniplayer_stub_*`, used only by `MiniPlayer.kt`). Two files on purpose: 004.1 deletes the first and 004.3 the second, in parallel.
5. `App.kt`: signature `fun App(library: Library, player: PlayerUi)`. Wrap the content in `CompositionLocalProvider(LocalPlayerUi provides player)`. Inside the `NavigationSuiteScaffold` content: a `Column` with the `NavHost` in `Modifier.weight(1f)` and, below it, `MiniPlayer(player)` when `nowPlaying != null && !player.expanded`. Over everything (a `Box` around the scaffold): when `player.expanded && nowPlaying != null`, a full-size `Surface { PlayerScreen(player, onCollapse = { player.expanded = false }) }`, plus `BackHandler(enabled = player.expanded) { player.expanded = false }` (`androidx.compose.ui.backhandler.BackHandler`, `@OptIn(ExperimentalComposeUiApi::class)`; the dependency came with 001.1). When `platform.inPictureInPicture` is true, render only `platform.VideoSurface(Modifier.fillMaxSize())` instead of all of the above (the PiP window shows just the video). Keep `AutoBackupEffect(library)` and the rest of the navigation unchanged.
6. `desktop/src/jvmMain/kotlin/Main.kt`:
   ```kotlin
   fun main() {
       val library = openLibrary(desktopDataDir())
       val scope = MainScope()
       var windowState: WindowState? = null
       val platform = DesktopPlayerPlatform(scope) { windowState }
       val player = PlayerUi(library, PlayerController(library, platform.engine, scope), platform)
       application {
           val state = rememberWindowState(size = DpSize(1280.dp, 800.dp)).also { windowState = it }
           Window(onCloseRequest = { platform.engine.release(); exitApplication() }, state = state, title = "Tyba") { App(library, player) }
       }
   }
   ```
7. `android/src/main/kotlin/MainActivity.kt`: next to the process-level `library`, a process-level `player: PlayerUi?` created once: `AndroidPlayerPlatform.get(applicationContext)` and `PlayerUi(lib, PlayerController(lib, platform.engine, MainScope()), platform)`. In `onCreate`: `platform.attach(this)` (every activity instance), then `setContent { App(lib, p) }`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ControllerTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :desktop:jvmTest
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/PlayerScreen.kt ui/src/commonMain/kotlin/player/MiniPlayer.kt
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
```

## Risks
- Engine calls must stay on the main thread: every engine call goes through `scope` (Main on both apps). Room calls are suspend and switch to IO themselves.
- The controller is per process. On Android a system-started `PlaybackService` without an activity has no controller; queue buttons then do nothing until the app opens (acceptable for v1).
- Wave 003 siblings (003.2–003.5) must not touch these files; 004 plans replace only the stub bodies and their strings.
- `previous()` history is in memory only (lost on restart), by design.
