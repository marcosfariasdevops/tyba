---
id: 001.2
title: Controller performs PlayerActions and exposes derived control state
wave: 001
depends_on: []
---

## Goal
`PlayerController` carries out a `PlayerAction` itself, instead of the `when (a)` in `ui/.../player/PlayerScreen.kt:224-241`, including volume steps, mute and frame-step, which call the engine directly today. The volume/mute rule, now written four times with two different behaviours (keyboard `PlayerScreen.kt:229-230`, drag `:269-274`, `VolumeControl` `:560-575`, `MusicPlayer.kt:214-225`), becomes one rule in core. The Controller also exposes the control state that `Controls` (`PlayerScreen.kt:356-546`) builds inline: audio options (original vs dubbed), the quality cap shown, one speed label (today `"${es.speed}×"` in `MusicPlayer.kt:207`, `"…removeSuffix(".0")×"` at `PlayerScreen.kt:436` and `"${es.speed}x"` at `:452`), and which menus apply (live, audio-only, translations). Both player screens render it.

## Scope
In scope (grill answer 5): the Controller performs TogglePlay, SeekBy, SeekToFraction, Volume, ToggleMute, FrameStep, Speed, ToggleSubtitles, Next, Previous. ToggleFullscreen, ToggleTheater, ToggleStats and Screenshot stay in the UI.

The one volume rule: the volume shown is 0 while muted; a step or a drag starts from the shown volume; setting a volume unmutes (the engines already do, see `Engine.kt:89`); the mute button toggles mute. Behaviour change: today a keyboard step while muted starts from the hidden volume (muted at 0.8, Up gives 0.85); it now gives 0.05, like the drag and the slider.

Not in scope:
- `ui/.../player/PlayerActions.kt`, `Media.kt` (sibling 001.3), `Pickers.kt` (`AudioOption`, the menus stay as they are), `PlayerKeys.kt`, `Shortcuts.kt` (the action set is unchanged).
- Labels that need string resources stay in the UI: core returns data (language tag, source label, original flag, height), the UI formats it with `stringResource` / `languageLabel`.
- Gestures, comments, chat, the side panel, the mini player.

## Files
- `core/src/commonMain/kotlin/player/Controls.kt` (new)
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonTest/kotlin/player/ControlsTest.kt` (new)
- `core/src/commonTest/kotlin/player/ControllerTest.kt`
- `testing/src/commonMain/kotlin/FakeEngine.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/player/MusicPlayer.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. `Controls.kt` (package `io.gitlab.marcosfariasdev.tyba.core.player`), pure:
   ```kotlin
   /** One audio choice: [id] is the language tag ("" when unknown), [label] the source's own name for it (null: the UI names it from [language]), [original] the source marks it as the original audio. */
   public data class AudioChoice(val id: String, val language: String?, val label: String?, val original: Boolean)

   /** What the player controls show, derived from the item and the engine. */
   public data class ControlState(
       val live: Boolean,
       val audioOnly: Boolean,
       val speed: Float,
       /** "1×", "1.25×": one format everywhere. */
       val speedLabel: String,
       /** The speed menu applies (not live). */
       val speedMenu: Boolean,
       /** The quality menu applies (not audio-only). */
       val qualityMenu: Boolean,
       val qualityHeights: List<Int>,
       /** The cap shown: null is Auto; else the highest available height at or below the pick (the pick itself when none is). */
       val qualityHeight: Int?,
       val audio: List<AudioChoice>,
       /** Two or more audio choices. */
       val audioMenu: Boolean,
       val translations: List<String>,
       /** Subtitle tracks or translations exist. */
       val subtitlesMenu: Boolean,
       /** The loop toggle applies (not live). */
       val loopMenu: Boolean,
       /** 0 while muted. */
       val volume: Float,
       /** Muted, or at volume 0: the controls show the muted icon. */
       val muted: Boolean,
   )

   public fun speedLabel(speed: Float): String = "${speed.toString().removeSuffix(".0")}×"
   /** The volume the controls show: 0 while muted. */
   public fun shownVolume(s: EngineState): Float = if (s.muted) 0f else s.volume
   public fun controlState(np: NowPlaying, s: EngineState): ControlState
   ```
   Port the derivations exactly from `PlayerScreen.kt:384-399` and the conditions at `:408`, `:427`, `:433`, `:440`, `:466`: `live = np.live || s.live`; `audio` from `audioLanguagesOf(streams)` else `s.audioTracks.map { it.language }`, with `label = audioLabelsOf(streams)[lang]` and `original = lang != null && lang == originalAudioOf(streams) && streams.streams.any { it.original }`; `translations = streams.translations` only when some subtitle has a `translateUrl`; `qualityHeights = qualityChoices(np, s)`; `qualityHeight` from `np.quality` (`Quality.Auto` -> null, `Quality.Max(h)` -> `heights.filter { it <= h }.maxOrNull() ?: h`); `subtitlesMenu = s.subtitleTracks.isNotEmpty() || translations.isNotEmpty()`.
3. `Controller.kt`:
   ```kotlin
   /** The controls' state; null while nothing plays. */
   public val controls: StateFlow<ControlState?>   // combine(nowPlaying, engine.state) { np, s -> np?.let { controlState(it, s) } }.stateIn(scope, SharingStarted.Eagerly, null)

   /** Carries out [a] when it acts on playback and returns true; returns false for the window's and the view's own actions (fullscreen, theater, stats, screenshot). */
   public fun perform(a: PlayerAction): Boolean

   /** Sets the volume (0..1, clamped); unmutes. */
   public fun setVolume(volume: Float)
   /** Steps from the shown volume ([shownVolume]). */
   public fun stepVolume(delta: Float)
   public fun toggleMute()
   /** One frame forward or back; ignored while playing. */
   public fun frameStep(forward: Boolean)
   ```
   `perform`: TogglePlay -> `togglePlay()`; SeekBy -> `seekBy`; SeekToFraction -> `seekToFraction`; Volume -> `stepVolume(a.delta)`; ToggleMute -> `toggleMute()`; FrameStep -> `frameStep(a.forward)`; Speed -> `stepSpeed(a.up)`; ToggleSubtitles -> `toggleSubtitles()`; Next / Previous -> `scope.launch { next() }` / `previous()`; the four UI actions -> `return false`. Use an exhaustive `when` so a new `PlayerAction` fails to compile until it is placed.
4. `FakeEngine.kt`: record frame steps (`public val frameSteps: MutableList<Boolean> = mutableListOf()`, appended in `frameStep`). Nothing else changes there.
5. UI, `PlayerScreen.kt`:
   - `.playerShortcuts { a -> ... }` (`:224-241`) becomes `if (!controller.perform(a)) when (a) { ToggleFullscreen -> ...; ToggleTheater -> ...; Screenshot -> shoot(); ToggleStats -> ...; else -> {} }`.
   - Drag volume (`:269-274`): `val v = ((dragVolume ?: shownVolume(es)) + f).coerceIn(0f, 1f); dragVolume = v; controller.setVolume(v)`.
   - `Controls`: read `val c = controller.controls.collectAsState().value ?: controlState(n, es)` and replace the inline derivations (`:384-399`) and the conditions with `c` fields. Audio menu options: `AudioOption(ch.id, ch.label ?: if (ch.original) stringResource(Res.string.player_audio_original, languageLabel(ch.language)) else languageLabel(ch.language))`. Quality label: `c.qualityHeight?.let { "${it}p" } ?: stringResource(Res.string.pickers_auto)`. Both speed labels (`:436`, `:452`) use `c.speedLabel`. Drop the `engine` parameter of `Controls` if nothing else in it needs the engine.
   - `VolumeControl` (`:560-575`) takes `c: ControlState` and `controller` instead of `es` and `engine`: icon from `c.muted`, slider value `c.volume`, `onValueChange = controller::setVolume`, button `controller::toggleMute`.
   - Remove imports that become unused (`audioLabelsOf`, `originalAudioOf`, `qualityChoices`, `PlayerEngine`, ...). Keep the two `PlayerActions(n, compact = ...)` calls unchanged (sibling 001.3 owns that file and keeps its signature).
6. UI, `MusicPlayer.kt`: in `MusicPlayer` collect `controller.controls` once (fallback `controlState(n, es)`) and pass the `ControlState` to `Transport` and `Volume`; the speed button shows `c.speedLabel`; `Volume` (`:214-225`) uses `c.muted`, `c.volume`, `controller::setVolume`, `controller::toggleMute`. No engine calls remain in this file.
7. Tests.
   - New `ControlsTest.kt`, one table over `controlState`: on-demand vs live (`np.live` or `s.live`): `speedMenu`, `loopMenu`; audio-only: `qualityMenu` false; quality Auto -> null, `Max(1080)` with heights [360, 720] -> 720, `Max(240)` with [360, 720] -> 240; audio choices from `Streams` with an original and a dubbed track (labels from the source, `original` flags) and from engine tracks when the streams list none; `audioMenu` with one vs two choices; translations only with a `translateUrl`; `subtitlesMenu` from tracks or translations; `speedLabel` for 1f, 1.25f, 2f (`"1×"`, `"1.25×"`, `"2×"`); volume and muted for (0.8, muted), (0.8, not muted), (0, not muted).
   - `ControllerTest.kt` (FakeEngine, existing `setup()`): `performRunsPlaybackActions`: each of the ten actions changes the FakeEngine as expected (play/pause, `seeks`, speed step, subtitle selection, next/previous through the queue as in `endedAdvancesQueueAndPreviousGoesBack`), and the four UI actions return false and change nothing. `volumeRule`: muted at 0.8, `perform(Volume(0.05f))` -> volume 0.05, unmuted; not muted at 0.5 -> 0.55; clamps at 0 and 1; `toggleMute` twice restores; `setVolume` unmutes. `frameStepOnlyWhilePaused`: `frameSteps` empty while playing, `[true]` after pause. `controlsFollowState`: `controls` is null before `open`, non-null after, and `speedLabel` follows `setSpeed`.
8. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*ControllerTest*' --tests '*ControlsTest*' --tests '*ShortcutsTest*' --tests '*FakeEngineContractTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
test -f core/src/commonMain/kotlin/player/Controls.kt
grep -q 'controller.perform(' ui/src/commonMain/kotlin/player/PlayerScreen.kt
! grep -rnE 'engine\.(setVolume|setMuted|frameStep)\(' ui/src/commonMain
! grep -nE 'removeSuffix\("\.0"\)|es\.speed\}' ui/src/commonMain/kotlin/player/PlayerScreen.kt ui/src/commonMain/kotlin/player/MusicPlayer.kt
! grep -nE 'audioLabelsOf|originalAudioOf|qualityChoices' ui/src/commonMain/kotlin/player/PlayerScreen.kt
```

## Risks
- `controls` uses `stateIn(scope, SharingStarted.Eagerly, null)` on the controller's scope (the main thread in the app, `backgroundScope` in tests): in `runTest`, call `runCurrent()` / `advanceUntilIdle()` before reading it. The UI's fallback `controlState(n, es)` covers the first frame.
- The keyboard volume step while muted changes behaviour (see Scope); `PlayerGesturesTest` drives the drag path, which keeps its behaviour.
- `perform(Next)` / `perform(Previous)` launch on the controller's scope instead of the screen's `rememberCoroutineScope`: they now outlive the screen, which matches `EngineEvent.NextRequested`.
- Sibling 001.1 owns `extension/*`, `library/Backup.kt`, `DataSettings.kt`, `ExtensionSettings.kt`, `ManualInstall.kt`, `RemotePlaylistScreen.kt`; sibling 001.3 owns `Media.kt`, `player/PlayerActions.kt`, `DownloadsSection.kt`, `PlaylistsSection.kt`, `library/ItemActions.kt`. Do not edit them.
