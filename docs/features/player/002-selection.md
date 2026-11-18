---
id: 002.1
title: Stream selection - quality, audio language, audio-only, podcasts, default quality setting
wave: 002
depends_on: [001.1]
---

## Goal
Pure functions in `:core` that turn an item's `Streams` (or an RSS enclosure) plus the user's choices into the one `MediaSource` the engine plays, and the list of choices the pickers show (grill §7, §1, §6 audio only). The default quality is a global setting, "best up to 1080p".

## Scope
In: `core/src/commonMain/kotlin/player/Selection.kt` and its test.
Not in: the controller that calls this (003.1), track selection inside adaptive manifests (the engines do it from `maxHeight`/`audioLanguage`), UI.

## Files
- `core/src/commonMain/kotlin/player/Selection.kt`
- `core/src/commonTest/kotlin/player/SelectionTest.kt`

## Steps
Context from 001.1: `io.gitlab.marcosfariasdev.tyba.core.library.PlayItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds)`, `io.gitlab.marcosfariasdev.tyba.core.player.MediaSource(url, kind, audioUrl, headers, subtitles, live, maxHeight, audioLanguage, audioOnly, startMillis, title, artist, artworkUrl)`. Extension API (`io.gitlab.marcosfariasdev.tyba.extensionapi`): `Streams(streams, subtitles, playerHeaders, live)`, `Stream(url, kind, mimeType, height, bitrate, language)`, `StreamKind { PROGRESSIVE, HLS, DASH, VIDEO_ONLY, AUDIO_ONLY }`. Settings: `library.db.settings().get(key)/observe(key)/put(Setting(key, value))` (`io.gitlab.marcosfariasdev.tyba.core.library.Setting`). Package `io.gitlab.marcosfariasdev.tyba.core.player`, explicit `public`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. In `Selection.kt` define:
   ```kotlin
   public sealed interface Quality {
       public data object Auto : Quality
       public data class Max(val height: Int) : Quality
   }
   public val DEFAULT_QUALITY: Quality = Quality.Max(1080)
   public const val QUALITY_SETTING: String = "player.quality"   // "auto" or a height, e.g. "720"
   public fun Quality.encode(): String
   public fun decodeQuality(v: String?): Quality              // null/garbage -> DEFAULT_QUALITY
   public fun Library.defaultQuality(): Flow<Quality>
   public suspend fun Library.setDefaultQuality(q: Quality)
   ```
2. Choices for the pickers:
   - `public fun heightsOf(streams: Streams): List<Int>`: distinct non-null heights of `PROGRESSIVE` and `VIDEO_ONLY` streams, descending.
   - `public fun audioLanguagesOf(streams: Streams): List<String?>`: distinct `language` of `AUDIO_ONLY` streams in list order (null = unknown).
   - `public fun hasAdaptive(streams: Streams): Boolean`: any `HLS` or `DASH`.
3. `public fun pickAudioLanguage(available: List<String?>, systemLanguage: String): String?`: compare primary subtags case-insensitively (`"pt-BR"` matches `"pt"`). Return the first available whose primary subtag equals the system's; otherwise the "original", which is the first entry of `available` (assumption: extensions list the original audio first); null when `available` is empty.
4. `public fun buildSource(item: PlayItem, streams: Streams, quality: Quality, audioLanguage: String?, audioOnly: Boolean, startMillis: Long): MediaSource`. Rules, in order (throw `IllegalArgumentException("no playable stream")` when nothing fits):
   - Common fields: `headers = streams.playerHeaders`, `subtitles = streams.subtitles`, `live = streams.live || item.type == ContentType.LIVE`, `startMillis = if (live) 0 else startMillis`, `title = item.title`, `artist = item.creatorName`, `artworkUrl = item.thumbnail`, `audioLanguage = audioLanguage`.
   - Audio only: the best `AUDIO_ONLY` stream (language match first if `audioLanguage != null`, then highest `bitrate`, nulls last) → `MediaSource(url, AUDIO_ONLY, audioOnly = true)`. If there is no audio-only stream, fall through to the video rules with `audioOnly = true` (the engine disables video).
   - Adaptive first: if there is an `HLS` or `DASH` stream (prefer DASH, then HLS), use it with `maxHeight = (quality as? Quality.Max)?.height`.
   - Otherwise pick a video stream among `PROGRESSIVE` and `VIDEO_ONLY`: with `Quality.Max(h)` the highest height `<= h` (if none is `<= h`, the lowest height); with `Auto` the highest height. Streams without a height rank below any with one; on equal height prefer `PROGRESSIVE` (one stream, fewer moving parts). A `VIDEO_ONLY` pick gets `audioUrl` = the best `AUDIO_ONLY` stream as above (no audio stream: play video-only).
   - A lone `AUDIO_ONLY` stream (no video at all) plays as audio only.
5. `public fun podcastStreams(item: PlayItem): Streams = Streams(listOf(Stream(item.url, StreamKind.PROGRESSIVE)))`: RSS items play their enclosure (grill §1).
6. `SelectionTest.kt` (kotlin.test, `runTest` for the settings part with `testLibrary()` from `core/src/commonTest/kotlin/library/TestLibrary.kt`; it is `internal` in the same module, import `io.gitlab.marcosfariasdev.tyba.core.library.testLibrary`): DASH preferred and capped at 1080 by default; Auto gives `maxHeight == null`; separate 720 video-only gets the language-matched audio; cap 480 with only 720/1080 picks 720 (lowest); progressive wins a tie; audio only picks highest bitrate in the language; `pickAudioLanguage(listOf("en", "pt"), "pt-BR") == "pt"`, `pickAudioLanguage(listOf("de", "en"), "fr") == "de"`; live forces `startMillis == 0`; quality setting round-trips and garbage decodes to `DEFAULT_QUALITY`; empty streams throw.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*SelectionTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- Settings are synced by backup (no `device.` prefix), on purpose: the default quality follows the user.
- "Original audio = first listed" is an assumption about extensions; document it in the KDoc of `pickAudioLanguage`.
