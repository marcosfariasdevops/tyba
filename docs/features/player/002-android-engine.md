---
id: 002.6
title: Android engine on Media3 - MediaSessionService, notification, PiP, fullscreen, screenshot
wave: 002
depends_on: [001.1]
---

## Goal
`PlayerEngine` and `PlayerPlatform` for Android on Media3 (ADR 0001, grill §6, §7, §8, §11): ExoPlayer with DASH/HLS/progressive and merged separate A/V, a `MediaSessionService` so playback continues in the background with notification and lock-screen controls (next/previous reach the app's queue), automatic PiP when leaving the app with video playing, landscape immersive fullscreen, and screenshots into MediaStore `Pictures/tyba`.

## Scope
In: engine, service, platform, manifest entries.
Not in: wiring into `MainActivity.kt`/`App` (003.1 calls the platform; do not edit `MainActivity.kt`), any shared UI, tests (Android unit tests are not set up; compile and assemble are the gate).

## Files
- `android/src/main/kotlin/player/Media3Engine.kt`
- `android/src/main/kotlin/player/PlaybackService.kt`
- `android/src/main/kotlin/player/AndroidPlayerPlatform.kt`
- `android/src/main/AndroidManifest.xml`

## Steps
Context from 001.1: `io.gitlab.marcosfariasdev.tyba.core.player.{PlayerEngine, EngineState, EngineEvent, MediaSource, Track, PlaybackStats}` and `io.gitlab.marcosfariasdev.tyba.ui.player.PlayerPlatform` (read both in full; implement every member as its KDoc says). `:android` depends on `media3-exoplayer`, `-exoplayer-dash`, `-exoplayer-hls`, `-session` (1.11.1) and gets Compose foundation through `:ui`. A probe in 001.1's scratch build compiled `ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultHttpDataSource.Factory()))`, `MergingMediaSource(...)`, a `MediaSessionService` subclass and `AndroidView(factory = { SurfaceView(it).also(player::setVideoSurfaceView) })`. Package `io.gitlab.marcosfariasdev.tyba.player` (files under `android/src/main/kotlin/player/`). Media3 APIs marked unstable need `@OptIn(UnstableApi::class)` (`androidx.annotation.OptIn`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. `Media3Engine.kt`: `class Media3Engine(context: Context) : PlayerEngine`, one per process.
   - `val exo: ExoPlayer` built with `setAudioAttributes(AudioAttributes(USAGE_MEDIA, AUDIO_CONTENT_TYPE_MOVIE), handleAudioFocus = true)`, `setHandleAudioBecomingNoisy(true)`, `setWakeMode(C.WAKE_MODE_NETWORK)`.
   - `load(source)`: data source `DefaultHttpDataSource.Factory().setDefaultRequestProperties(source.headers)` (+ `setUserAgent` when a `User-Agent` header exists); `DefaultMediaSourceFactory(dataSourceFactory)`. MediaItem: uri `source.url`, `setMimeType` for HLS (`MimeTypes.APPLICATION_M3U8`) and DASH (`MimeTypes.APPLICATION_MPD`), `setSubtitleConfigurations` from `source.subtitles` (mime from the URL extension: `.vtt` → `TEXT_VTT`, `.srt` → `APPLICATION_SUBRIP`, `.ttml`/`.xml` → `APPLICATION_TTML`, else `TEXT_VTT`; language, label), `setMediaMetadata(title, artist, artworkUri)`, and for live `setLiveConfiguration` defaults. When `audioUrl != null`: `MergingMediaSource(factory.createMediaSource(videoItem), factory.createMediaSource(MediaItem.fromUri(audioUrl)))`. Track selection parameters: `setMaxVideoSize(Int.MAX_VALUE, maxHeight)` or `clearVideoSizeConstraints()`, `setPreferredAudioLanguage(audioLanguage)`, `setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)`, text disabled by default (`setIgnoredTextSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)` + no preferred text language). `setMediaSource(ms, source.startMillis)` for on-demand (live: default position = live edge), `prepare()`, `play()`.
   - State: a `Player.Listener` plus a 250 ms main-thread ticker (`Handler(Looper.getMainLooper())` or a coroutine on `Dispatchers.Main`) publishing `EngineState`: position, duration (`C.TIME_UNSET` → null), buffered, `isPlaying`, `STATE_BUFFERING`, `STATE_ENDED`, error message, speed, volume, live (`isCurrentMediaItemLive`), `seekableStartMillis = 0` and `atLiveEdge = currentLiveOffset < 10_000` for live (DVR seeking works inside the window), `videoHeights` from the current `Tracks` video groups (distinct heights, descending), audio tracks (`id` = `"<groupIndex>:<trackIndex>"`, label, language), subtitle tracks likewise, the selected ones, stats from `videoFormat`/`audioFormat` (`width`, `height`, `codecs`/`sampleMimeType`, `frameRate`, `bitrate`), `videoDecoderCounters?.droppedBufferCount`, `totalBufferedDuration`, and `streamKind`.
   - Emit `EngineEvent.Ended` on `STATE_ENDED` (once per load) via `MutableSharedFlow(extraBufferCapacity = 8)`.
   - Commands map onto `exo`: `seekTo`, `seekToDefaultPosition()` for the live edge, `setPlaybackSpeed`, `volume`, mute = volume 0 with the old volume remembered, `setMaxHeight` via track selection parameters, `selectAudio`/`selectSubtitle` via `TrackSelectionOverride` (subtitle null → `setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)`), frame step: `seekTo(position ± 1000 / fps)` with fps from the video format (default 30) while paused (shortcut comment: approximate, Media3 has no frame step), `stop()` → `stop()` + `clearMediaItems()`, `release()`.
   - Session player: `val sessionPlayer: Player = object : ForwardingPlayer(exo) { … }` that advertises `COMMAND_SEEK_TO_NEXT`/`COMMAND_SEEK_TO_PREVIOUS` (plus the `_MEDIA_ITEM` variants) when `setQueueNavigation` says so, and whose `seekToNext()`/`seekToPrevious()` (and `_MediaItem` variants) emit `NextRequested`/`PreviousRequested` instead of moving in the ExoPlayer playlist. Fire `onAvailableCommandsChanged` to listeners when navigation changes (keep the listeners you get in `addListener`).
   - `fun connect(context: Context)`: build a `MediaController` for `SessionToken(context, ComponentName(context, PlaybackService::class.java))` once (`buildAsync()`, keep the future); binding the service is what lets Media3 promote it to a foreground service with the media notification while playing.
2. `PlaybackService.kt`: `class PlaybackService : MediaSessionService()`; `onCreate` creates `MediaSession.Builder(this, engine.sessionPlayer).build()` where `engine` comes from a process-wide holder (`AndroidPlayerPlatform.instance` from step 3, created lazily with `applicationContext`); `onGetSession` returns it; `onTaskRemoved` stops the service when not playing (`if (!session.player.playWhenReady || session.player.mediaItemCount == 0) stopSelf()`); `onDestroy` releases the session (not the player: the engine is process-wide).
3. `AndroidPlayerPlatform.kt`: `class AndroidPlayerPlatform private constructor(context: Context) : PlayerPlatform` with `companion object { fun get(context: Context): AndroidPlayerPlatform }` (one per process, `applicationContext`).
   - `engine` = `Media3Engine` (also `val media3`), `connect(context)` on creation.
   - `VideoSurface(modifier)`: a black `Box(modifier, contentAlignment = Center)`; inside, an `AndroidView(factory = { SurfaceView(it).also { v -> media3.exo.setVideoSurfaceView(v); surface = v } })` with `Modifier.aspectRatio(w / h)` from `state.stats` when both are known (else `fillMaxSize()`); `onRelease` clears the surface (`exo.clearVideoSurfaceView(v)`) so a second surface (mini-player ↔ full player) can take over.
   - `fun attach(activity: ComponentActivity)`: keeps a weak reference and registers (all via ComponentActivity APIs, no overrides needed):
     - PiP: `activity.addOnPictureInPictureModeChangedListener { inPip.value = it.isInPictureInPictureMode }`. API 31+: whenever engine state changes, `activity.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(videoPlaying).setAspectRatio(Rational(w, h) clamped to 1:2.39..2.39:1).build())`. API 26–30: `activity.addOnUserLeaveHintListener { if (videoPlaying) activity.enterPictureInPictureMode(params) }`. `videoPlaying` = playing and not audio-only and video height known.
     - Fullscreen: `setFullscreen(on)` sets `requestedOrientation` (`SCREEN_ORIENTATION_SENSOR_LANDSCAPE` / `UNSPECIFIED`) and hides/shows system bars with `WindowCompat.getInsetsController(window, decorView)` (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`). `androidx.core` comes transitively with activity; if `WindowCompat` does not resolve, use `window.insetsController` on API 30+ and `systemUiVisibility` flags below.
   - `screenshot()`: `PixelCopy.request(surfaceView, bitmap, listener, Handler(mainLooper))` into a bitmap of the surface size (suspend with `suspendCancellableCoroutine`), compress PNG, then save: API 29+ `MediaStore.Images.Media` insert with `RELATIVE_PATH = "Pictures/tyba"` and `IS_PENDING` 1 → write → 0; API 26–28 write to `context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)/tyba/` (no storage permission; `// shortcut: pre-Android-10 screenshots stay in app storage, add WRITE_EXTERNAL_STORAGE if users ask`). Return `"Pictures/tyba/<name>.png"` (or the file path) or null.
4. `AndroidManifest.xml`:
   - permissions: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`.
   - `<activity android:name=".MainActivity" …>` add `android:supportsPictureInPicture="true"`, `android:resizeableActivity="true"`, `android:launchMode="singleTask"` and `android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation|keyboard|keyboardHidden|navigation|uiMode"` (rotation and PiP must not recreate the activity and the composition).
   - `<service android:name=".player.PlaybackService" android:exported="true" android:foregroundServiceType="mediaPlayback">` with `<intent-filter><action android:name="androidx.media3.session.MediaSessionService" /></intent-filter>`.
   Media session notifications are exempt from the Android 13 notification permission, so no runtime prompt.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
grep -q 'androidx.media3.session.MediaSessionService' android/src/main/AndroidManifest.xml
grep -q 'supportsPictureInPicture="true"' android/src/main/AndroidManifest.xml
grep -q 'FOREGROUND_SERVICE_MEDIA_PLAYBACK' android/src/main/AndroidManifest.xml
```

## Risks
- Everything here is proven only by the manual checklist on a device/emulator (004.4); keep the code close to the Media3 docs' patterns.
- `MergingMediaSource` needs both streams to have the same duration; extensions' separate DASH-style files do.
- Two `SurfaceView`s attached to one ExoPlayer fight; the `onRelease` clear plus "one VideoSurface on screen" (KDoc) avoids it.
- `configChanges` means the activity handles rotation itself; Compose re-lays out on configuration change, which is what we want.
