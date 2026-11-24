---
id: 001.3
title: Player options read model performed through the Controller
wave: 001
depends_on: []
---

## Goal
`ui/.../player/PlayerScreen.kt:536-591` builds the options menu rows inline (`optionRows = buildList`): quality, speed, audio language (the original is checked before a pick, `:569-570`), sleep timer, audio only, skip silence and normalize (read in the UI with `library.pref(SkipSilencePref)` / `NormalizeVolumePref` at `:539-540`, written by the Controller), loop. `MusicPlayer.kt:194-223` builds its own speed menu (`SpeedMenu` with `SPEEDS`) and shows the loop button unguarded, also for live. Next and previous are wrapped in `scope.launch` at 10 UI sites (`PlayerScreen.kt:624,629,647,652`, `MusicPlayer.kt:206,214`, `PipOverlay.kt:73,80`, `MiniPlayer.kt:77`, `DesktopShell.kt:291`).

Deepen into a core options read model next to `Controls.kt` (`controlState`): rows that carry an id, their checked state and a command; the Controller exposes it as a flow and performs the commands (`perform(PlayerCommand)`, beside `perform(PlayerAction)`). Next and previous become non-suspending at the UI seam (`controller.perform(PlayerAction.Next)`, which already launches on the controller's scope, `Controller.kt:292-293`). PlayerScreen, MusicPlayer, PipOverlay, the mini players render the same rules; the UI only maps ids and commands to icons and strings.

## Scope
In scope:
- New `core/src/commonMain/kotlin/player/Options.kt`: the row model, the pure rule `playerOptions(...)`, the commands.
- `Controller.kt`: `options: StateFlow<List<OptionRow>?>` and `perform(c: PlayerCommand)`. Nothing else in the Controller changes (sibling plan 002.1 reworks `start`/`reload` later; keep the diff small and away from them).
- `PlayerScreen.kt`: the options sheet renders `controller.options`; the two skip pairs use `perform`; the UI-only rows stay in the UI.
- `MusicPlayer.kt`: loop and speed only when the model has them (behaviour fix, grill decision 3: no loop or speed for live); speed choices from the model.
- `PipOverlay.kt`, `MiniPlayer.kt`, `DesktopShell.kt`: next/previous via `perform`.
- `Pickers.kt`: `SpeedMenu` renders a SPEED row; `SLEEP_EXTEND_MINUTES` moves to core.
- `PlayerOptions.kt` (ui): label helpers for commands.

UI-only rows (the model does not hold them, they depend on the screen): comments mode, theater, bookmark, screenshot, stats. Behaviour of PlayerScreen's menu is unchanged: same rows, same order, same checked marks, same labels.

Not in scope (do not edit): `PlayerActions.kt`, `Controls.kt` (`ControlState` stays as is), `Shortcuts.kt`/`PlayerAction`, `SleepTimer.kt`, `FakeEngine.kt`, `core/.../diagnostics/*` (001.6), `core/.../sync/*` (001.7). `start()`, `reload()`, `NowPlaying` stay untouched (002.1).

## Files
- `core/src/commonMain/kotlin/player/Options.kt`
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonTest/kotlin/player/OptionsTest.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/player/MusicPlayer.kt`
- `ui/src/commonMain/kotlin/player/PipOverlay.kt`
- `ui/src/commonMain/kotlin/player/MiniPlayer.kt`
- `ui/src/commonMain/kotlin/player/Pickers.kt`
- `ui/src/commonMain/kotlin/player/PlayerOptions.kt`
- `ui/src/commonMain/kotlin/DesktopShell.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mst start`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #139` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (other agents share the machine), and never `scripts/shots.sh`. Comments follow the repo policy: only `// why:` comments and KDoc on public or internal API.
2. `Options.kt` (package `io.gitlab.marcosfariasdev.tyba.core.player`), pure:
   ```kotlin
   /** How many minutes the sleep timer's Extend adds. */
   public const val SLEEP_EXTEND_MINUTES: Int = 5

   /** A change the options menu asks of the player; [PlayerController.perform] carries it out. */
   public sealed interface PlayerCommand {
       public data class SetQuality(val quality: Quality) : PlayerCommand
       public data class SetSpeed(val speed: Float) : PlayerCommand
       /** [choice]'s id "" plays the default track. */
       public data class SetAudio(val choice: AudioChoice) : PlayerCommand
       public data object SleepOff : PlayerCommand
       public data class SleepIn(val minutes: Int) : PlayerCommand
       public data object SleepAtEnd : PlayerCommand
       public data class SleepExtend(val minutes: Int) : PlayerCommand
       public data class SetAudioOnly(val on: Boolean) : PlayerCommand
       public data class SetSkipSilence(val on: Boolean) : PlayerCommand
       public data class SetNormalizeVolume(val on: Boolean) : PlayerCommand
       public data class SetLoop(val on: Boolean) : PlayerCommand
   }

   /** Which setting a row is; the UI names it and gives it an icon. */
   public enum class OptionId { QUALITY, SPEED, AUDIO_LANGUAGE, SLEEP_TIMER, AUDIO_ONLY, SKIP_SILENCE, NORMALIZE_VOLUME, LOOP }

   /** One choice of a menu row: what picking it does, and whether it is the current one. */
   public data class OptionChoice(val command: PlayerCommand, val checked: Boolean)

   /** One row of the player's options menu. */
   public sealed interface OptionRow {
       public val id: OptionId
       /** Opens a list of [choices]. */
       public data class Menu(override val id: OptionId, val choices: List<OptionChoice>) : OptionRow
       /** A switch; [command] flips it. */
       public data class Toggle(override val id: OptionId, val on: Boolean, val command: PlayerCommand) : OptionRow
   }

   /** The options rows for what plays now, in menu order; only the rows that apply. */
   public fun playerOptions(np: NowPlaying, c: ControlState, loop: Boolean, sleep: SleepState, skipSilence: Boolean, normalizeVolume: Boolean): List<OptionRow>
   ```
   Rules, ported from `PlayerScreen.kt:563-585`, in this order:
   - QUALITY when `c.qualityMenu`: `SetQuality(Quality.Auto)` checked when `np.quality == Quality.Auto`, then `c.qualityHeights.sortedDescending()` as `SetQuality(Quality.Max(h))` checked when `np.quality == Quality.Max(h)`.
   - SPEED when `c.speedMenu`: `SPEEDS` as `SetSpeed(sp)` checked when `sp == c.speed`.
   - AUDIO_LANGUAGE when `c.audioMenu`: `c.audio` as `SetAudio(ch)`; checked id is `np.audioLanguage ?: c.audio.firstOrNull { it.original }?.id` (keep the `// why:` at `:569`).
   - SLEEP_TIMER always: `SleepOff` checked when `sleep == SleepState.Off`; `SLEEP_MINUTES` as `SleepIn(m)` never checked; `SleepAtEnd` checked when `sleep == SleepState.EndOfItem`; `SleepExtend(SLEEP_EXTEND_MINUTES)` (never checked) only when `sleep is SleepState.Counting`.
   - Toggles: AUDIO_ONLY (`np.audioOnly`, `SetAudioOnly(!np.audioOnly)`), SKIP_SILENCE (`skipSilence`, `SetSkipSilence(!skipSilence)`), NORMALIZE_VOLUME (`normalizeVolume`, `SetNormalizeVolume(!normalizeVolume)`), then LOOP only when `c.loopMenu` (`loop`, `SetLoop(!loop)`).
3. `Controller.kt`:
   ```kotlin
   /** The options menu's rows; null while nothing plays. */
   public val options: StateFlow<List<OptionRow>?>
   /** Carries out an options command. */
   public fun perform(c: PlayerCommand)
   ```
   `options` = `combine(controls, nowPlaying, loop, sleepTimer.state, combine(library.pref(SkipSilencePref), library.pref(NormalizeVolumePref), ::Pair)) { c, np, l, s, (skip, norm) -> if (c == null || np == null) null else playerOptions(np, c, l, s, skip, norm) }.stateIn(scope, SharingStarted.Eagerly, null)`; declare it after `sleepTimer` (`:155`) so the property it reads is initialised. `perform(c)`: exhaustive `when`: SetQuality -> `setQuality`; SetSpeed -> `setSpeed`; SetAudio -> `setAudioLanguage(c.choice.id.ifEmpty { null })`; SleepOff -> `sleepTimer.cancel()`; SleepIn -> `sleepTimer.start(c.minutes)`; SleepAtEnd -> `sleepTimer.endOfItem()`; SleepExtend -> `sleepTimer.extend(c.minutes)`; SetAudioOnly -> `setAudioOnly`; SetSkipSilence -> `setSkipSilence`; SetNormalizeVolume -> `setNormalizeVolume`; SetLoop -> `setLoop`. Place both near `perform(a: PlayerAction)` (`:281-297`). Do not touch `start`, `reload`, `NowPlaying`.
4. UI labels, `ui/.../player/PlayerOptions.kt`: add
   ```kotlin
   /** What a menu row shows for [command]: "Auto", "720p", "Normal", "1.25×", the audio name, "Off", "10 minutes", "End of item", "+5 minutes". */
   @Composable internal fun choiceLabel(command: PlayerCommand): String
   ```
   using today's strings: `pickers_auto`, `"${h}p"`, `pickers_normal` for 1f else `speedLabel(sp)`, audio as at `PlayerScreen.kt:548-550` (`ch.label ?: if (ch.original) player_audio_original(languageLabel(ch.language)) else languageLabel(ch.language)`), `player_sleep_off`, `player_sleep_minutes`, `player_sleep_end_of_item`, `player_sleep_extend`. Toggle commands never reach it (return "").
5. `PlayerScreen.kt` `Controls` (`:505-...`): read `val options = controller.options.collectAsState().value.orEmpty()`; remove the `skipSilence`/`normalize` pref reads (`:539-540`) and the local `audio` mapping if nothing else needs it. Build `optionRows` by walking `options`: Menu -> `OptRow.Sub(icon(id), title(id), value, choices.map { OptRow.Choice(choiceLabel(it.command), it.checked) { controller.perform(it.command) } })`; Toggle -> `OptRow.Toggle(icon(id), title(id), on) { controller.perform(command) }`. Icons and titles per id exactly as today (QUALITY `HighQuality`/`player_quality`, SPEED `Speed`/`player_speed`, AUDIO_LANGUAGE `RecordVoiceOver`/`player_audio_language`, SLEEP_TIMER `Bedtime`/`player_sleep_timer`, AUDIO_ONLY `Headphones`/`player_audio_only`, SKIP_SILENCE `GraphicEq`/`player_skip_silence`, NORMALIZE_VOLUME `Equalizer`/`player_normalize_volume`, LOOP `Repeat`/`player_loop`). Row values as today: QUALITY `qualityLabel`, SPEED `c.speedLabel`, AUDIO_LANGUAGE the checked choice's label, SLEEP_TIMER `sleepLabel`. Splice the UI rows where they are today: the comments Sub right before SLEEP_TIMER, `OptRow.Divider` right before AUDIO_ONLY, theater after the last toggle, then `Divider`, bookmark, screenshot, stats (`:586-590`). The result must equal today's list for every state. The four skip buttons (`:624,629,647,652`) become `controller.perform(PlayerAction.Previous)` / `controller.perform(PlayerAction.Next)`. Remove imports that become unused (`SPEEDS`, `SLEEP_MINUTES`, `SkipSilencePref`, `NormalizeVolumePref`, `SLEEP_EXTEND_MINUTES` from ui, ...). Keep both `PlayerActions(n, compact = ...)` calls unchanged.
6. `MusicPlayer.kt` `Transport` (`:194-223`): collect `controller.options`; show the loop button only when it holds a LOOP Toggle (its `on` is the state, its `command` the click) and the speed button only when it holds a SPEED Menu; `SpeedMenu` gets that row. Skip buttons via `perform` (`:206,214`); drop the `rememberCoroutineScope` at `:197` if unused, and the `SPEEDS` import.
   `Pickers.kt`: `SpeedMenu(expanded: Boolean, onDismiss: () -> Unit, row: OptionRow.Menu, onPick: (PlayerCommand) -> Unit)` lists `row.choices` with `choiceLabel` and `checked`; delete `SLEEP_EXTEND_MINUTES` here (`:54-55`, now in core). `PipOverlay.kt:73,80`, `MiniPlayer.kt:77`, `DesktopShell.kt:291`: `perform(PlayerAction.Previous/Next)`; drop a `scope` that becomes unused (`MiniPlayer.kt:56` still closes the player with it at `:78`, keep that one).
7. Tests.
   - New `OptionsTest.kt` (one table over `playerOptions` with `controlState(np, EngineState(...))`): on-demand video lists QUALITY, SPEED, SLEEP_TIMER, AUDIO_ONLY, SKIP_SILENCE, NORMALIZE_VOLUME, LOOP in that order; live (`np.live` or `s.live`) has no SPEED and no LOOP; audio-only has no QUALITY; two audio tracks add AUDIO_LANGUAGE after SPEED; quality Auto checks Auto, `Max(720)` checks 720p, heights listed highest first; speed 1.25 checks only 1.25; audio with no pick checks the original, with `audioLanguage = "de"` checks de; sleep Off checks Off, Counting adds `SleepExtend(5)`, EndOfItem checks `SleepAtEnd`; toggles carry the flipped value (`SetLoop(true)` while off).
   - `ControllerTest.kt`: `optionsFollowThePlayer`: `options` null before `open`, rows after; `perform(SetLoop(true))` -> the LOOP toggle is on; `perform(SetSpeed(1.5f))` -> FakeEngine speed 1.5 and the 1.5 choice checked; `perform(SetSkipSilence(true))` -> the pref is true and the toggle on; `perform(SleepIn(10))` -> `sleepTimer.state` Counting; `perform(SleepOff)` -> Off. `liveHasNoLoopOrSpeed`: a live item's options have neither. `nextIsNonSuspendingAtTheSeam`: with two queued items, `perform(PlayerAction.Next)` then `advanceUntilIdle()` plays the second (reuse the queue setup of `endedAdvancesQueueAndPreviousGoesBack`). Use `runCurrent()`/`advanceUntilIdle()` before reading `options`.
8. Run the acceptance commands; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*OptionsTest*' --tests '*ControllerTest*' --tests '*ControlsTest*' --tests '*SleepTimerTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*Player*' --tests '*PipOverlayTest*' --tests '*FloatingPlayer*'
flock /tmp/tyba-gradle.lock ./gradlew check
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
test -f core/src/commonMain/kotlin/player/Options.kt
! grep -rnE 'scope\.launch \{ *(player\.)?controller\.(next|previous)\(\)' ui/src/commonMain
! grep -nE 'SkipSilencePref|NormalizeVolumePref|SLEEP_MINUTES|SPEEDS' ui/src/commonMain/kotlin/player/PlayerScreen.kt ui/src/commonMain/kotlin/player/MusicPlayer.kt
! grep -n 'SLEEP_EXTEND_MINUTES = ' ui/src/commonMain/kotlin/player/Pickers.kt
grep -q 'controller.options' ui/src/commonMain/kotlin/player/MusicPlayer.kt
grep -q 'fun perform(c: PlayerCommand)' core/src/commonMain/kotlin/player/Controller.kt
```

## Risks
- `options` is `stateIn(..., Eagerly, null)` on the controller scope; UI falls back to an empty list for the first frame (the menu is closed then). In `runTest` read it after `runCurrent()`.
- `combine` takes at most five flows typed; nest the two prefs as shown.
- Behaviour change by design: MusicPlayer hides loop and speed while a live item plays.
- `perform(Next/Previous)` runs on the controller's scope instead of the screen's: it outlives the screen, as `EngineEvent.NextRequested` already does.
- 002.1 (wave 002) rewrites `start`/`reload` in the same `Controller.kt`; keep this plan's Controller edits to the new members.
- Siblings: 001.6 owns `core/.../diagnostics/*`; 001.7 owns `core/.../sync/*`, `Library.kt`, the app entry points (`desktopApp/.../Main.kt`, `androidApp/.../MainActivity.kt`); 001.4 owns `LibraryScreen.kt`, `SettingsScreen.kt`, `BookmarkPages.kt`, `AdaptiveLayout.kt`; 001.5 owns `FeedScreen.kt`, `SubscriptionsScreen.kt`. Do not edit them, nor `PlayerActions.kt`, `FakeEngine.kt`, `UiShots.kt`.
