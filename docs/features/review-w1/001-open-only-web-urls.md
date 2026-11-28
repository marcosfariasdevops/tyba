---
id: 001.3
title: "Security: only http(s) URLs reach the OS URL handler and mpv's HLS open path"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #366 (end the commit message with `Closes #366`). Extension, synced or backup URLs reach `UriHandler.openUri` unchecked at `sharedUI/src/commonMain/kotlin/PostCard.kt:58` (`post.url`), at `sharedUI/src/commonMain/kotlin/Media.kt:527` (`ItemFeedback.Open(item.url)` from `sharedLogic/.../library/ItemActions.kt:206`) and at `sharedUI/src/commonMain/kotlin/player/PlaybackError.kt:152`. A `file://` URL, a UNC path or a custom scheme can run a file on Windows or fire any deep link on Android. Also, in `desktopApp/src/main/kotlin/player/MpvArgs.kt` `hlsOpenPath`, the variant and audio URIs from a remote master playlist become the top-level mpv path (`file://`, `av://` and `edl://` all load).

## Scope
In scope:
- One public check, `isWebUrl(url)`, in sharedLogic, built on the existing `WEB_URL` (`sharedLogic/src/commonMain/kotlin/player/Resolve.kt:50`).
- One sharedUI helper, `UriHandler.openWeb(url)`, that opens only web URLs. Every `openUri` call in sharedUI goes through it, including the ones with constant URLs, so one Konsist rule covers all of them.
- `hlsOpenPath` returns null (the caller then opens the master URL itself, which `fromExtension` already vetted) when the chosen variant or audio URI is not a web URL.
- A Konsist rule and an ADR 0003 update.

Out of scope: the image loader (it already checks), and `ItemActions.kt` (the check happens where the URL is opened).

## Files
- `sharedLogic/src/commonMain/kotlin/player/Resolve.kt`
- `sharedLogic/src/commonTest/kotlin/player/WebUrlTest.kt`
- `sharedUI/src/commonMain/kotlin/OpenWeb.kt`
- `sharedUI/src/jvmTest/kotlin/OpenWebTest.kt`
- `sharedUI/src/commonMain/kotlin/PostCard.kt`
- `sharedUI/src/commonMain/kotlin/Media.kt`
- `sharedUI/src/commonMain/kotlin/player/PlaybackError.kt`
- `sharedUI/src/commonMain/kotlin/AboutSettings.kt`
- `sharedUI/src/commonMain/kotlin/DevicesSettings.kt`
- `sharedUI/src/commonMain/kotlin/TrackerSettings.kt`
- `sharedUI/src/commonMain/kotlin/LinkedText.kt`
- `sharedUI/src/commonMain/kotlin/reader/ReaderScreen.kt`
- `desktopApp/src/main/kotlin/player/MpvArgs.kt`
- `desktopApp/src/test/kotlin/player/HlsOpenPathTest.kt`
- `testing/src/jvmTest/kotlin/ArchitectureTest.kt`
- `docs/adr/0003-extension-trust.md`

## Steps
1. `Resolve.kt`: add `/** Whether [url] is an http(s) address with a host: the only kind an extension, a peer or a backup may hand to a player or the system. */ public fun isWebUrl(url: String): Boolean = WEB_URL.containsMatchIn(url)` next to `WEB_URL`, and use it in `fromExtension`.
2. `WebUrlTest` (commonTest, package `...sharedlogic.player`): accepts `https://a.b/c` and `HTTP://x`. Rejects `file:///etc/passwd`, `\\\\host\\share`, `intent://x#Intent;end`, `javascript:alert(1)`, `edl://...`, `av://lavfi:...`, `https:///nohost` and `""`.
3. `sharedUI/src/commonMain/kotlin/OpenWeb.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedui`): `/** Opens [url] in the system browser when it is a web address (isWebUrl); anything else is ignored. Returns whether it opened. */ internal fun UriHandler.openWeb(url: String): Boolean`. It returns false for a non-web URL, and false when `openUri` throws (wrap the call in `runCatching`, as the call sites do today).
4. Replace every `openUri(` call in `sharedUI/src/commonMain` with `openWeb(`, dropping the call site's own `runCatching`: `PostCard.kt`, `Media.kt` (`is ItemFeedback.Open -> uriHandler.openWeb(f.url)`), `player/PlaybackError.kt`, `AboutSettings.kt` (3 calls), `DevicesSettings.kt`, `TrackerSettings.kt` (2 calls: the authorize URL is https), `LinkedText.kt` (`openOutside`) and `reader/ReaderScreen.kt` (its `url.startsWith("http")` check becomes `openWeb`, which checks). Check with `grep -rn 'openUri(' sharedUI/src/commonMain desktopApp/src/main androidApp/src/main`: only `OpenWeb.kt` may remain.
5. `OpenWebTest` (sharedUI jvmTest): a recording `UriHandler` (an `object : UriHandler` or a private class not named `Fake*`). Assert that `openWeb("https://x/y")` opens and returns true, and that `file:///x`, `intent://x` and `myapp://open` neither reach `openUri` nor return true.
6. `MpvArgs.kt` `hlsOpenPath`: after picking `variant` and `audio`, return null when `!isWebUrl(variant.third)` or when `audio != null && !isWebUrl(audio)`. Add a `why:` comment: the master comes from a remote server, and mpv would open a `file://`, `av://` or `edl://` variant as its top-level path. Import `io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl` (desktopApp sees sharedLogic through sharedUI's `api`).
7. `HlsOpenPathTest`: a master whose variant line is `file:///etc/passwd` gives null. A master whose chosen variant's audio rendition `URI` is `av://lavfi:sine` gives null. The existing cases stay green.
8. `ArchitectureTest`: add `@Test fun onlyOpenWebOpensAUri()`. Over `project.files` whose path contains `/src/commonMain/`, `/src/jvmMain/`, `/src/androidMain/` or `/src/main/` (not tests), report every file other than `OpenWeb.kt` whose `text` contains `.openUri(`. Use `assertNone("open links with openWeb, which accepts only web addresses", found)` like the other rules, plus a `why:` comment.
9. `docs/adr/0003-extension-trust.md`: append a section `## Update (2026-11-28): links opened outside the app` saying that a link from an extension, a peer or a backup opens in the system only when it is an http(s) address with a host (`openWeb`), and that an HLS variant or audio URI from a master playlist must be one too, or mpv opens the master URL instead (#366).
10. `./gradlew spotlessApply`, commit with `Closes #366`.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*WebUrlTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*OpenWebTest' --tests '*LinkedTextTest' --tests '*TrackerSettingsTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:test --tests '*HlsOpenPathTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :testing:jvmTest --tests '*ArchitectureTest'
test -z "$(grep -rln 'openUri(' sharedUI/src/commonMain desktopApp/src/main androidApp/src/main | grep -v '/OpenWeb.kt$')"
```

## Risks
- `LinkedTextTest` and `TrackerSettingsTest` install their own `UriHandler` and check what was opened. They must still pass with https URLs; if one opens a non-web URL on purpose, the test is wrong about the new rule, so update it.
- Konsist scans the whole project, so the rule must skip test source sets (fakes override `openUri`).
- `isWebUrl` becomes public API of sharedLogic: give it KDoc (public-item docs are the only allowed non-`why:` comments).
