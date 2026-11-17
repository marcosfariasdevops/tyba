---
id: 002.5
title: Desktop engine on libmpv (mpv_kmp), desktop PlayerPlatform, screenshot permission
wave: 002
depends_on: [001.1]
---

## Goal
`PlayerEngine` and `PlayerPlatform` for the desktop on the spike's path (ADR 0001, `spikes/desktop-player-mpv`): mpv_kmp 0.1.0, render API in software into a Compose canvas, separate A/V joined as an `edl://` URL, plus screenshots into `~/Pictures/tyba/` with the matching Flatpak permission recorded in ADR 0001 (grill §8, §10).

## Scope
In: the engine, the platform object, pure mpv helpers with a JVM test, the Flatpak finish-arg, the ADR 0001 addendum.
Not in: wiring into `Main.kt`/`App` (003.1 does it; do not edit `desktop/src/jvmMain/kotlin/Main.kt`), hardware decoding / OpenGL (grill §10, manual checklist), MPRIS/media keys, UI.

## Files
- `desktop/src/jvmMain/kotlin/player/MpvArgs.kt`
- `desktop/src/jvmMain/kotlin/player/MpvEngine.kt`
- `desktop/src/jvmMain/kotlin/player/DesktopPlayerPlatform.kt`
- `desktop/src/jvmTest/kotlin/player/MpvArgsTest.kt`
- `packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml`
- `docs/adr/0001-stack.md`

## Steps
Read first: `spikes/desktop-player-mpv/src/main/kotlin/Main.kt` and `spikes/desktop-player-mpv/RESULT.md` (what worked and why). Context from 001.1: `io.gitlab.marcosfariasdev.tyba.core.player.{PlayerEngine, EngineState, EngineEvent, MediaSource, Track, PlaybackStats}` and `io.gitlab.marcosfariasdev.tyba.ui.player.PlayerPlatform` (read both files in full; implement every member as its KDoc says). `:desktop` already depends on `libs.mpv.kmp.core`, `libs.mpv.kmp.compose`, `libs.jna`, and has `jvmTest` with kotlin-test. Package `io.gitlab.marcosfariasdev.tyba.desktop.player`. mpv_kmp API used (from its jar): `Mpv(MpvConfig(other = mapOf(...)))` (companion `invoke`), `LocalMpvPlayer(mpv, scope) {}` with `.mpv`, `MpvComposeView(modifier, player = player) { /* overlay */ }`, and on `Mpv`: `load(url)`, `commandString(cmd)`, `setProperty(name, value)`, `getProperty(name): String?`, `seekTo(seconds)`, `play()`, `pause()`, `stop()`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. `MpvArgs.kt` (pure, `internal`, no mpv import, so the test does not load libmpv):
   - `edlOf(vararg urls: String): String`: copy the spike's `edlOf` exactly (`edl://!new_stream;!no_clip;!no_chapters;%<bytes>%<url>` joined by `;`), with its `why:` comment.
   - `headerArgs(headers: Map<String, String>): Pair<String?, List<String>>`: the `User-Agent` value (case-insensitive key) and the other headers as `"Key: Value"` strings.
   - `data class MpvTrack(val id: String, val type: String, val lang: String?, val title: String?, val height: Int?, val externalFilename: String?)` and `parseTracks(get: (String) -> String?): List<MpvTrack>` reading `track-list/count` and `track-list/N/{id,type,lang,title,demux-h,external-filename}`.
   - `pickVideoTrack(tracks: List<MpvTrack>, maxHeight: Int?): String?`: id of the highest `height <= maxHeight` video track (highest overall when `maxHeight == null`; lowest when none fits; null without video tracks).
   - `quoted(s: String): String`: mpv command-line quoting (`"` + escape `\` and `"` + `"`); used for every URL/path passed to `commandString`.
2. `MpvEngine.kt`: `class MpvEngine(private val scope: CoroutineScope) : PlayerEngine`.
   - Create once per process: call `forceCNumericLocale()` (copy from the spike with its `why:` comment) before `Mpv(...)`; config `other = mapOf("cache" to "yes", "keep-open" to "yes", "screenshot-format" to "png")`; `val player = LocalMpvPlayer(mpv, scope) {}`.
   - `load(source)`: set headers (`user-agent`; `change-list http-header-fields clr ""` then one `change-list http-header-fields append <quoted>` per header), `alang` to `source.audioLanguage ?: ""`, `sid` to `no`, `vid` to `no` if `source.audioOnly` else `auto`, sub files (`change-list sub-files clr ""`, then `append` each subtitle URL), `start` to `+<seconds>` (or `""` for 0/live); then `mpv.load(url)` where url = `edlOf(source.url, source.audioUrl)` when `audioUrl != null`, else `source.url`. Remember the source; reset the "ended emitted" flag.
   - State: a coroutine on `scope` polls every 250 ms (`Dispatchers.Default`) and publishes `EngineState` into a `MutableStateFlow`: `time-pos`, `duration`, `demuxer-cache-duration`, `pause`, `paused-for-cache`, `eof-reached`, `speed`, `volume` (0–100 → 0–1), `mute`, tracks from `parseTracks` (`videoHeights` = distinct video heights descending, `audioTracks`/`subtitleTracks` as `Track(id, title ?: label from the matching `source.subtitles` entry by external-filename, lang)`), `aid`/`sid` as selected ids (`no` → null), stats (`video-params/w`, `video-params/h`, `video-codec`, `audio-codec-name`, `estimated-vf-fps`, `frame-drop-count`, `video-bitrate`, buffer, and `streamKind` from the source: `"video+audio"` when `audioUrl != null`, else `kind.name.lowercase()`). Live: `live = source.live`, `durationMillis` = duration (window end) or position, `atLiveEdge = durationMillis - position < 10_000`.
   - On the first poll after a load where adaptive video tracks exist, apply the cap: `setProperty("vid", pickVideoTrack(tracks, source.maxHeight))` (mpv has no ABR; "Auto" = highest; note it in a `shortcut:` comment).
   - `Ended`: when `eof-reached` becomes true for an on-demand source, emit `EngineEvent.Ended` once per load into a `MutableSharedFlow(extraBufferCapacity = 8)`.
   - Commands: `play/pause` → `pause` no/yes; `stop()` → `mpv.stop()` and state reset; `seekTo` → `seek <s> absolute`; `seekToLiveEdge` → `seek 100 absolute-percent`; `setSpeed` → `speed`; `setVolume` → `volume` (×100); `setMuted` → `mute`; `setMaxHeight` → remember and re-pick `vid`; `selectAudio` → `aid`; `selectSubtitle` → `sid` (null → `no`); `frameStep` → `frame-step` / `frame-back-step`; `setQueueNavigation` → no-op (no MPRIS in v1); `release()` → `player.close()`.
   - `suspend fun screenshot(file: java.io.File): Boolean`: `screenshot-to-file <quoted path> video` on `Dispatchers.IO`, then poll up to 3 s for the file to exist (the spike waited 1.5 s).
3. `DesktopPlayerPlatform.kt`: `class DesktopPlayerPlatform(scope: CoroutineScope, private val window: () -> androidx.compose.ui.window.WindowState?) : PlayerPlatform`.
   - `engine` = one `MpvEngine(scope)` (exposed also as `val mpv: MpvEngine`).
   - `VideoSurface(modifier)`: `Box(modifier.background(Color.Black)) { MpvComposeView(Modifier.fillMaxSize(), player = mpv.player) {} }`.
   - `fullscreen`/`setFullscreen`: `window()?.placement = if (on) WindowPlacement.Fullscreen else WindowPlacement.Floating`, and mirror it in a `MutableStateFlow`.
   - `inPictureInPicture` = `MutableStateFlow(false)`.
   - `screenshot()`: dir `File(System.getProperty("user.home"), "Pictures/tyba")` (`mkdirs()`), file `tyba-yyyyMMdd-HHmmss.png`; returns the absolute path or null. Add `// shortcut: assumes ~/Pictures; a localized XDG_PICTURES_DIR is not read, upgrade if users ask`.
4. `MpvArgsTest.kt` (kotlin.test, JVM only): EDL encoding of a URL with `;` and `,`; `headerArgs` splits User-Agent case-insensitively; `parseTracks` from a fake map; `pickVideoTrack` for cap 720 over 360/720/1080, cap 240 (lowest), null (highest), no video; `quoted` escapes.
5. `packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml` `finish-args`: append
   ```yaml
     # why: screenshots (grill §8); only ~/Pictures/tyba, still no home access.
     - --filesystem=xdg-pictures/tyba:create
   ```
6. `docs/adr/0001-stack.md`: in the Decision's packaging bullets add "screenshots go to `~/Pictures/tyba` (`--filesystem=xdg-pictures/tyba:create`)", and add a short `## Addendum 2026-11-17: player step` section saying the player keeps the spike's software render path, separate A/V as EDL, and the one new permission for screenshots.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :desktop:jvmTest
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :desktop:compileKotlinJvm :core:jvmTest
grep -q -- '--filesystem=xdg-pictures/tyba:create' packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml
grep -q 'xdg-pictures/tyba' docs/adr/0001-stack.md
```

## Risks
- Nothing here runs libmpv in CI; the engine is proven by the manual checklist (004.4) inside `flatpak run` (`mst flatpak`). Keep property names identical to the spike's where they overlap.
- mpv_kmp keeps a process-wide `Mpv` singleton: never create a second `MpvEngine`.
- The software render path costs CPU (RESULT.md); hardware decoding is out of scope here.
- If `MpvComposeView` is not composed, mpv has no render target; 003.1/004.3 keep one `VideoSurface` on screen (player or mini-player) while video plays.
