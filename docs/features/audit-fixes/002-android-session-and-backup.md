---
id: 002.7
title: Android - media session only for trusted controllers, no system backup (findings 6, 7)
wave: 002
depends_on: []
---

## Goal
Issue #198, findings 6 and 7 on Android:
- 6: `PlaybackService.onGetSession` returns the session to any app that binds, so any installed app can read what plays and control the player.
- 7: `android:allowBackup` defaults to true, so the app database (proxy password, sync key, app-lock hash) goes to Google cloud backup.

## Scope
In:
- 6: `onGetSession` returns the session only to controllers Media3 marks as trusted (`controllerInfo.isTrusted`: system UI, the media notification, Bluetooth/AVRCP, Android Auto, apps holding `MEDIA_CONTENT_CONTROL` or an enabled notification listener) or to this app's own package (`controllerInfo.packageName == packageName`); any other gets null (Media3 then refuses the connection).
- 7: `android:allowBackup="false"` on `<application>` in `androidApp/src/main/AndroidManifest.xml`; the app's own backup (Settings > Data) covers the data (grill).
Not in: the player platform, `Media3Engine`, data-extraction rules for device-to-device transfer, UI.
No unit test: both are Android platform behaviour with no JVM test source set in `androidApp` (there is no `androidApp/src/test`); acceptance compiles the app, merges the manifest and checks the attribute (grill: platform-only fixes need no unit test when none is practical).

## Files
- `androidApp/src/main/kotlin/player/PlaybackService.kt`
- `androidApp/src/main/AndroidManifest.xml`

## Steps
Ground rules (every step):
- Work only in your feature worktree. Read `AGENTS.md` first. Never add source or scraping code (ADR 0003).
- Gradle is shared with parallel agents: always run it as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew ...` (worktrees have no `local.properties`). Never run `./gradlew --stop` or kill Kotlin daemons: other agents use them.
- Tests first: write the test, run it and see it fail for the reason the finding names, then fix. Tests use real in-memory libraries (`testLibrary()`, the `:testing` module) and hand-written fakes like the neighbouring tests; no mocking libraries (`mstack check` runs `no-mocks`).
- Comments: only `// why: ...` comments, KDoc on public items; no other comments. `:core` uses explicit API mode (`public`/`internal` on every declaration).
- Settings only through `pref`/`prefValue`/`set` on a `Pref`; never a function that only forwards to a public `Pref`.
- Commit per step with Conventional Commits (`fix(<area>): ...`), and end every commit message with a line `Refs #198` (your branch name may not carry the issue number, so the hook will not add it). Run `mstack check` before each commit.

Context: package `io.gitlab.marcosfariasdev.tyba.player`. Media3 is 1.11.1 (`gradle/libs.versions.toml`). Read `PlaybackService.kt` and the `<application>` element of `AndroidManifest.xml` (note its `<!-- why: ... -->` comment style for manifest attributes).

1. Finding 6: in `PlaybackService`, `override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session.takeIf { controllerInfo.isTrusted || controllerInfo.packageName == packageName }` with a `// why:` (any app could bind and read or drive playback; the system's own controllers are trusted per Media3). If `isTrusted` does not compile on 1.11.1 (it is a Java getter `isTrusted()`; Kotlin exposes it as `isTrusted`), use the name the compiler suggests; do not add a dependency. Commit.
2. Finding 7: add `android:allowBackup="false"` to `<application>`, with an XML `<!-- why: ... -->` comment above the element in the manifest's style (the database holds the proxy password, the sync key and the lock hash; the app's own backup covers the data). Commit.
3. Run the acceptance commands. In your report, list the manual check: on a device, playback controls still show in the notification, on the lock screen and over Bluetooth.

## Acceptance
```sh
grep -q 'android:allowBackup="false"' androidApp/src/main/AndroidManifest.xml
grep -q 'isTrusted' androidApp/src/main/kotlin/player/PlaybackService.kt
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} flock /tmp/tyba-gradle.lock ./gradlew -q :androidApp:compileDebugKotlin :androidApp:processDebugMainManifest
```

## Risks
- A controller Media3 does not consider trusted (a third-party remote app without notification access) loses access; that is the intent.
- On Android 12+ `allowBackup="false"` still allows device-to-device transfer; out of scope (grill picked `allowBackup` only).
- `:androidApp:tasks` fails in this repo (Compose Preview task creation); run the named tasks directly as above.
