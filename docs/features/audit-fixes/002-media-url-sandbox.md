---
id: 002.6
title: Extension media URLs stay on the web, ffmpeg locked down, mpv release stops the poll (findings 5, 11, 14)
wave: 002
depends_on: []
---

## Goal
Issue #198, findings 5, 11 and 14:
- 5: stream and subtitle URLs an extension returns may be `file:` URLs or bare paths; the app then reads local files (`prepareSubtitles` reads `file:` and bare paths, mpv and Media3 open any path, ffmpeg opens any protocol). That breaks the extension sandbox (ADR 0003). ffmpeg/ffprobe also have no protocol whitelist.
- 11: ffmpeg/ffprobe get no `-rw_timeout`, so a stalled server hangs a download forever; header names/values with CR or LF are passed into `-headers`, letting a source inject extra headers.
- 14: `MpvEngine.release()` closes mpv while the poll loop keeps calling into it every 250 ms.

## Scope
In:
- 5 (core): one gate in `player/Resolve.kt` applied to everything `resolveMedia` gets **from an extension** (the `callSource` branch, for playing and for downloads, which use `resolveMedia(forDownload = true)`): every `Stream.url` must be an `http://` or `https://` URL with a host, else `resolveMedia` throws `ExtensionRejected("The source returned a stream that is not a web address")`; a `Subtitle` whose `url` is not http(s) is dropped; a `translateUrl` that is not http(s) becomes null. Local files keep working because they never come from an extension: finished downloads come from `localMedia` (the app's own download rows, managed locations) and podcast transcripts from the app's cache dir; both bypass the gate. `prepareSubtitles` keeps reading local paths (only app-made paths reach it now).
- 5 + 11 (desktop, `download/Ffmpeg.kt`): network inputs (`probeArgs`, `manifestArgs`) get `-protocol_whitelist http,https,tls,tcp,crypto,httpproxy` and `-rw_timeout 30000000` before `-i`; `muxArgs` (two local files the app wrote) gets `-protocol_whitelist file` before each `-i`. `ffmpegHeaderArgs` strips CR and LF from header names and values (User-Agent included) and drops a header whose name is empty after stripping.
- 14 (desktop, `player/MpvEngine.kt`): `release()` stops the poll loop and clears `source` before `port.close()`, and no poll touches the port after it.
Not in: comic page image URLs (`pages()`), live chat sockets, RSS enclosures, Android `Media3Engine`, `DesktopDownloadHost.kt`, `subtitle/Prepare.kt`.

## Files
- `core/src/commonMain/kotlin/player/Resolve.kt`
- `core/src/commonTest/kotlin/player/ResolveTest.kt`
- `desktopApp/src/main/kotlin/download/Ffmpeg.kt`
- `desktopApp/src/test/kotlin/download/FfmpegTest.kt`
- `desktopApp/src/main/kotlin/player/MpvEngine.kt`
- `desktopApp/src/test/kotlin/player/MpvReleaseTest.kt`

## Steps
Ground rules (every step):
- Work only in your feature worktree. Read `AGENTS.md` first. Never add source or scraping code (ADR 0003).
- Gradle is shared with parallel agents: always run it as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew ...` (worktrees have no `local.properties`). Never run `./gradlew --stop` or kill Kotlin daemons: other agents use them.
- Tests first: write the test, run it and see it fail for the reason the finding names, then fix. Tests use real in-memory libraries (`testLibrary()`, the `:testing` module) and hand-written fakes like the neighbouring tests; no mocking libraries (`mstack check` runs `no-mocks`).
- Comments: only `// why: ...` comments, KDoc on public items; no other comments. `:core` uses explicit API mode (`public`/`internal` on every declaration).
- Settings only through `pref`/`prefValue`/`set` on a `Pref`; never a function that only forwards to a public `Pref`.
- Commit per step with Conventional Commits (`fix(<area>): ...`), and end every commit message with a line `Refs #198` (your branch name may not carry the issue number, so the hook will not add it). Run `mstack check` before each commit.

Context: read `docs/adr/0003-extension-trust.md`. Core package `io.gitlab.marcosfariasdev.tyba.core.player`; desktop packages `io.gitlab.marcosfariasdev.tyba.desktop.download` and `io.gitlab.marcosfariasdev.tyba.desktop.player` (desktop is not in explicit API mode; keep `internal` for helpers). Read `Resolve.kt` (`resolveMedia`, `podcastMedia`), `download/Offline.kt` (`localMedia`), `extension-api/src/commonMain/kotlin/Api.kt` (`Streams`, `Stream`, `Subtitle` with `translateUrl` holding `{lang}`), `ResolveTest.kt`, `desktopApp/.../download/Ffmpeg.kt`, `DesktopDownloadHost.kt` (how the args are run, with `http_proxy` in the environment), `FfmpegTest.kt`, `MpvEngine.kt` (`init` poll loop, `poll()`, `stop()`, `release()`, `stateLock`), `MpvPort.kt` and `MpvEngineContractTest.kt` (its private `FakeMpv`).

1. Finding 5 in core, test first. In `Resolve.kt` add `internal fun Streams.fromExtension(): Streams` (KDoc: what an extension may hand the players, ADR 0003). Web URL test: `Regex("^(?i)https?://[^/?#\\s]+")` matched at the start (a regex, not `URI`, because `translateUrl` carries `{lang}`). In `ResolveTest.kt` add tests: a `Streams` with an https stream plus subtitles `https://x/a.vtt`, `file:///etc/passwd`, `/home/u/.ssh/id_rsa` and `content://x` keeps only the https subtitle; a subtitle with `translateUrl = "file:///x?{lang}"` keeps its https `url` and gets `translateUrl = null`, one with `https://t/{lang}` keeps it; a stream `file:///etc/passwd` or `/etc/passwd` makes `fromExtension()` throw `ExtensionRejected`; `HTTPS://X/V.MP4` passes. Then make `resolveMedia` apply it: `it.streams(id).fromExtension()` in both extension branches. Add a `// why:` at the call (finished downloads and transcripts are the app's own files and come from other branches). Commit.
2. Findings 5 and 11 in ffmpeg, tests first, in `FfmpegTest.kt`:
   - `ffmpegHeaderArgs(mapOf("User-Agent" to "UA\r\nX-Evil: 1", "Referer" to "r\nX: y", "Bad\r\n" to "v", "\r\n" to "z"))` gives `-user_agent UAX-Evil: 1` and `-headers` `"Referer: rX: y\r\nBad: v\r\n"` (CR/LF removed inside names and values; an empty name dropped; the `\r\n` separators between headers stay).
   - `probeArgs("https://x/m.m3u8", emptyMap())` and `manifestArgs("https://x/m.m3u8", emptyMap(), listOf(0), "o")` contain `-protocol_whitelist` `http,https,tls,tcp,crypto,httpproxy` and `-rw_timeout` `30000000`, both before `-i`; the existing `probeArgsPassTheUrlAsInput` (`-i` url last) stays green.
   - `muxArgs("v", "a", "o.mkv")` has `-protocol_whitelist file` right before each of its two `-i`; update the existing mux assertion if it compares the whole list.
   Fix in `Ffmpeg.kt`: `private val NETWORK_INPUT = listOf("-protocol_whitelist", "http,https,tls,tcp,crypto,httpproxy", "-rw_timeout", "30000000")` with a `// why:` (a source's URL must not open local files or other protocols; `httpproxy` is how ffmpeg tunnels https through the relay/proxy in `http_proxy`; 30 s stall timeout in microseconds); `private val LOCAL_INPUT = listOf("-protocol_whitelist", "file")`; a private `clean(s) = s.replace("\r", "").replace("\n", "")` used for every header name and value. Update KDocs. Commit.
3. Finding 14, test first. New `desktopApp/src/test/kotlin/player/MpvReleaseTest.kt` with its own fake `MpvPort` that records each `get`/`set`/`command`/`load` and sets `closed = true` in `close()`, counting every call made after `closed` (use an `AtomicInteger`; the poll runs on `Dispatchers.Default`). Make it answer `get("path")` with the loaded path so `poll()` goes on. Build `MpvEngine(CoroutineScope(Dispatchers.Default), port, autoPoll = true, fetch = { _, _, _ -> null })`, `load(MediaSource("https://x/v.mp4", StreamKind.PROGRESSIVE))` (check `MediaSource`'s required fields in `core/src/commonMain/kotlin/player/Engine.kt`), wait ~600 ms (`Thread.sleep` is fine) so polls run, `release()`, wait ~1 s, and assert zero calls after close. Cancel the scope at the end. It fails today.
   Fix in `MpvEngine`: keep the poll loop's `Job` (`private val pollJob: Job?`), add `private val pollLock = Any()` and `@Volatile private var released = false`; the loop body becomes `synchronized(pollLock) { if (!released && source != null) runCatching { poll() } }`; `release()` does `synchronized(pollLock) { released = true; source = null }`, then `pollJob?.cancel()`, then `port.close()`. A `// why:` on `pollLock` (a poll already running must finish before mpv is closed under it). Commit.
4. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:jvmTest --tests '*ResolveTest*' --tests '*ControllerTest*' --tests '*PrepareSubtitlesTest*' --tests '*ManagerTest*' --tests '*ArtifactTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :desktopApp:test --tests '*FfmpegTest*' --tests '*DesktopDownloadHostTest*' --tests '*MpvReleaseTest*' --tests '*MpvEngineContractTest*' --tests '*MpvArgsTest*' --tests '*MpvHlsQualityTest*' --tests '*MpvLiveSeekTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :core:compileAndroidMain
```

## Risks
- A source that legitimately returned a `data:` or other non-web stream URL now fails with a clear error; none of the shipped extensions does (they return https). Check `ControllerTest` and `ManagerTest` fixtures: if one uses a non-http stream URL through an extension, switch the fixture to `https://`; do not widen the gate.
- If HLS through the relay breaks with `Protocol 'X' not on whitelist`, add exactly that protocol name to `NETWORK_INPUT` and say so in the commit; never add `file`.
- `synchronized(pollLock)` around a poll blocks `release()` for at most one poll (a few property reads).
- Comic page image URLs from `pages()` are a similar surface left out of this finding; it is reported to the orchestrator, not fixed here.
