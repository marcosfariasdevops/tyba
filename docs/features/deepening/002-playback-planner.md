---
id: 002.2
title: Playback planner (resolveMedia, playbackPrefs, pure plan) and the download host seam
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Split `PlayerController.start` (core `player/Controller.kt`) into three parts: `Library.resolveMedia` finds what an item plays (shared with the download manager), `Library.playbackPrefs()` is the one reader of the `player.*` settings, and a pure `plan(...)` turns both into a `MediaSource` and the choices around it, covered by table tests. The controller keeps the side effects and `launchLoad` cancellation.

This plan also owns the `DownloadHost` part of the grill's item 6 (platform-seams), because it edits `Manager.kt` like the resolve change does and two wave-2 siblings cannot share a file: a nullable `ManifestFetcher` replaces `supportsManifests` + `fetchManifest`, and the desktop host stops claiming it is always unmetered.

## Scope
In scope:
- `Library.resolveMedia(item, part, ...)`: local download, else RSS enclosure, else the extension (detail + streams, the part's streams for a parts item). `DownloadManager`'s default `resolve` and its audio-language pick (`Manager.kt` ~248) use it; delete `Library.resolveForDownload` (`Manager.kt` ~340).
- `PlaybackPrefs` + `Library.playbackPrefs()`; `Controller.kt` reads no setting directly any more (writes go through `Library.set` and the prefs from 001.1).
- `plan(...)`, pure, with table tests.
- `ManifestFetcher` in `Host.kt`; desktop `unmetered() = !metered.value` with a test.

Not in scope: changing what the controller exposes (`PlayerController` constructor, public methods, `NowPlaying` fields stay), the UI, `PlayerPlatform` (002.3), `Library.db` visibility and subscriptions (002.1). Keep `Library.musicAudioOnly()` / `setMusicAudioOnly()` signatures (`PlaybackSettings.kt` calls them). Do not edit files outside the list; `TestHost.kt` and `ShotsPlatform.kt` belong to 002.3, `UiShots.kt` to 002.1.

## Files
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonMain/kotlin/player/Resolve.kt`
- `core/src/commonMain/kotlin/player/Plan.kt`
- `core/src/commonMain/kotlin/player/PlayerPrefs.kt`
- `core/src/commonMain/kotlin/player/Selection.kt`
- `core/src/commonMain/kotlin/download/Manager.kt`
- `core/src/commonMain/kotlin/download/Host.kt`
- `core/src/commonTest/kotlin/player/PlanTest.kt`
- `core/src/commonTest/kotlin/player/ResolveTest.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt`
- `core/src/commonTest/kotlin/download/ManagerTest.kt`
- `core/src/commonTest/kotlin/download/FakeHost.kt`
- `android/src/main/kotlin/download/AndroidDownloadHost.kt`
- `desktop/src/jvmMain/kotlin/download/DesktopDownloadHost.kt`
- `desktop/src/jvmMain/kotlin/Main.kt`
- `desktop/src/jvmTest/kotlin/download/DesktopDownloadHostTest.kt`
- `ui/src/jvmTest/kotlin/FakeHost.kt`
- `desktop/src/jvmTest/kotlin/shots/ShotsHost.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. Prefs. In `player/PlayerPrefs.kt` (created by 001.1 with `AudioLanguagePref`, `CaptionsLanguagePref`) add `SpeedPref` (`SPEED_SETTING`, stored as today: `v.toString()`, read `toFloatOrNull()?.coerceIn(SPEEDS.first(), SPEEDS.last())`, default 1f), `AudioOnlyPref = boolPref(AUDIO_ONLY_SETTING, false)`, `MusicAudioOnlyPref = boolPref(MUSIC_AUDIO_ONLY_SETTING, false)`, `SubtitlesLanguagePref = stringPref(SUBTITLES_SETTING)`. Note `Library.set` deletes the key at the default where the controller used to store `"false"`, `"1.0"` or `""`; reads are unchanged, so that is fine. Then:
   ```kotlin
   /** Everything the player reads from settings, read once per load. */
   public data class PlaybackPrefs(
       val quality: Quality,            // playbackQuality(): metered override, else the default
       val audioQuality: AudioQuality,  // playbackAudioQuality()
       val savedAudio: String?,         // AUDIO_SETTING: ORIGINAL_AUDIO, a tag, or null when unset/empty
       val audioOnly: Boolean,
       val musicAudioOnly: Boolean,
       val captions: String?,           // CAPTIONS_SETTING: a tag, APP_LANGUAGE, or null when unset/empty
       val lastSubtitles: String,       // SUBTITLES_SETTING, "" = off
       val speed: Float,
   )
   public suspend fun Library.playbackPrefs(): PlaybackPrefs
   ```
   (The grill wrote `playbackPrefs(item)`; nothing here depends on the item: music detection needs the detail and happens in `plan`. Leave the parameter out.) Reimplement `musicAudioOnly()`/`setMusicAudioOnly()` in `Controller.kt` over `MusicAudioOnlyPref`.
3. `player/Resolve.kt`:
   ```kotlin
   /** What an item plays. [streams] subtitles are not prepared yet. */
   public data class ResolvedMedia(val detail: Detail?, val streams: Streams, val partIndex: Int?, val local: LocalMedia?)

   /**
    * The finished download when there is one (not [forDownload]), else the RSS enclosure, else the extension:
    * detail ([reuse] when given) and the streams of part [part] (else the resumed part, else the first) for a parts item.
    * [forDownload]: skips local media and parts and asks for the item's own streams, as the downloader always did.
    */
   public suspend fun Library.resolveMedia(item: PlayItem, part: Int? = null, reuse: Detail? = null, forDownload: Boolean = false): ResolvedMedia
   ```
   Move the body from `start` (the `localMedia` / `RSS_SOURCE` / `openRuntime(item.source, item.sourceId)` branches and the part pick through `resumePart`). Segments stay in the controller: it starts `fetchSegments` in parallel and cancels it when `partIndex != null`, as today.
4. `player/Plan.kt`, pure (no suspend, no Library):
   ```kotlin
   public data class PlaybackPlan(
       /** When [translation] is set it is the last entry of source.subtitles, not yet prepared. */
       val source: MediaSource,
       val audioLanguage: String?,
       val audioOnly: Boolean,
       /** "" = captions off. */
       val subtitleLanguage: String,
       val translation: Subtitle?,
       val quality: Quality,
       val audioQuality: AudioQuality,
       val live: Boolean,
       /** 1f for live. */
       val speed: Float,
   )
   public fun plan(item: PlayItem, resolved: ResolvedMedia, prefs: PlaybackPrefs, sysLang: String, startMillis: Long, translatedLabel: (String) -> String = { it }): PlaybackPlan
   /** The audio language to play; the player and the downloader share it. */
   public fun pickAudio(streams: Streams, saved: String?, sysLang: String): String? =
       pickAudioLanguage(audioLanguagesOf(streams), sysLang, originalAudioOf(streams), saved)
   ```
   Move from `start`: live detection, the audio-language pick, the audio-only rule (`local?.audioOnly == true || prefs.audioOnly || (isMusic(item, detail) && prefs.musicAudioOnly)`), the captions rule (with its `// why:` comment), the translated-track decision, `titled(...)` (move it here as an internal function, the controller's `reload` uses it too), and `buildSource(...)`. Put `pickAudio` in `Selection.kt` if that reads better.
5. `Controller.kt` `start` becomes: save progress / history push / reset state (unchanged); `coroutineScope { val seg = async { segments }; val r = library.resolveMedia(item, partIndex, reuse) ... }`; prepare `r.streams.subtitles` (`prepared(...)`, unchanged); `val prefs = library.playbackPrefs()`; resume position (part-aware, unchanged); `val p = plan(titledItem..., r.copy(streams = prepared), prefs, systemLanguage(), start, translatedLabel)`; if `p.translation != null` prepare it and swap it into `p.source.subtitles`; set `subtitleLanguage`, `preparedTranslation`; `engine.load`, `engine.setSpeed(p.speed)`, `engine.play()`; publish `NowPlaying` with the same fields as today. `launchLoad`, `reload`, the error path and every public method stay in the controller. Replace each `library.db.settings().put(Setting(X, v))` with `library.set(XPref, v)` (inside `scope.launch` as now) and delete `savedSpeed()`.
6. Download side. `Manager.kt`: default `resolve = { library.resolveMedia(it, forDownload = true).let { r -> r.detail to r.streams } }`; the audio pick in `process` becomes `pickAudio(streams, library.playbackPrefs().savedAudio, systemLanguage())` (downloads now follow the audio language the user picked, like the player); delete `resolveForDownload`.
   `Host.kt`:
   ```kotlin
   /** Saves an HLS/DASH manifest (desktop: ffmpeg). Same contract as the old DownloadHost.fetchManifest. */
   public fun interface ManifestFetcher {
       public suspend fun fetch(url: String, headers: Map<String, String>, maxHeight: Int?, audioOnly: Boolean, out: File, onProgress: (bytes: Long) -> Unit)
   }
   // in DownloadHost, replacing supportsManifests and fetchManifest:
   /** Null where manifests cannot be saved (Android): manifest-only items are "Download unavailable". */
   public val manifests: ManifestFetcher?
   ```
   `Manager.kt`: `supportsManifests` (public, the UI reads it) = `host.manifests != null`; `chooseDownload(..., host.manifests != null)`; the Manifest branch calls `host.manifests!!.fetch(...)`. Android host: `override val manifests: ManifestFetcher? = null`, drop its `fetchManifest`. Desktop host: `override val manifests = ManifestFetcher { url, headers, maxHeight, audioOnly, out, onProgress -> ...today's fetchManifest body... }`.
   Test doubles: core `FakeHost(dir, manifests: Boolean = false)` exposes `override val manifests` as a recording fetcher when true, null otherwise (rename its existing `manifests` list to `fetched` and update `ManagerTest`); ui `FakeHost.kt` and desktop `ShotsHost.kt` get `override val manifests = ManifestFetcher { _, _, _, _, _, _ -> }`.
7. Desktop metered fix (grill answer 5). `DesktopDownloadHost(dataDir: File, private val metered: StateFlow<Boolean>, ffmpeg: String = "ffmpeg", ffprobe: String = "ffprobe")` with `override fun unmetered() = !metered.value`; delete the `// shortcut:` comment. `Main.kt`: `DesktopDownloadHost(desktopDataDir(), library.metered)`. New `desktop/src/jvmTest/kotlin/download/DesktopDownloadHostTest.kt`: a `MutableStateFlow(false)` gives `unmetered() == true`, `true` gives `false`; and `manifests != null`.
8. Tests. `PlanTest.kt`, one table test per rule with small `Streams` fixtures and a `PlaybackPrefs` default helper: audio-only pref; music item with `musicAudioOnly`; local download marked audio-only; saved `ORIGINAL_AUDIO`; saved tag present vs absent (falls back to system, then original); captions unset -> `lastSubtitles`; captions `APP_LANGUAGE` with spoken language different from / equal to the system's / unknown; captions language with no own track but a translation -> `translation` set and last in `source.subtitles`; live -> speed 1f and `startMillis` 0; quality cap picks the right stream (one case is enough, `buildSource` has its own tests in SelectionTest). `ResolveTest.kt`: RSS item -> enclosure, no extension call; local download wins; `forDownload` skips local media. Keep `ControllerTest` and `ManagerTest` green, adapting only what moved (the fake host rename; settings asserts may read via `prefValue`).
9. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*PlanTest*' --tests '*ResolveTest*' --tests '*ControllerTest*' --tests '*ManagerTest*'
./gradlew :desktop:jvmTest --tests '*DesktopDownloadHostTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
! grep -n 'settings()' core/src/commonMain/kotlin/player/Controller.kt
! grep -rn 'resolveForDownload' core/src
! grep -nE 'supportsManifests|fun fetchManifest' core/src/commonMain/kotlin/download/Host.kt
! grep -n 'unmetered() = true' desktop/src/jvmMain/kotlin/download/DesktopDownloadHost.kt
grep -q 'fun plan(' core/src/commonMain/kotlin/player/Plan.kt
```

## Risks
- `start` is long and order-sensitive (progress save before the new item, `updateNavigation`, `_nowPlaying` reset, `subtitleApplied`, `preparedTranslation`); move code, do not rewrite it. `ControllerTest` is the safety net.
- Prepared subtitles must still land in `NowPlaying.streams`: `reload()` rebuilds the source from them.
- Downloads now honour the saved audio language (before: system language, else original). That is the point of sharing the pick; say so in the commit message.
- `SpeedPref` deleting the key at 1.0 instead of storing "1.0": same read result.
- `UiShots.kt` constructs `ShotsHost` and `DesktopDownloadHost` is only built in `Main.kt`; if another constructor call shows up, grep `DesktopDownloadHost(` before changing the signature.
