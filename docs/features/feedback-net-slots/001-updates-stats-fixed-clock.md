---
id: 001.3
title: UpdatesSettingsTest reads one fixed clock
wave: 001
depends_on: []
---

## Goal
Issue #219. `UpdatesSettingsTest.sourceStatsShowTiersCallsAndTheSourceLimit` takes `now = System.currentTimeMillis()` for `withCalls(CallCount(40, 3), now)`, while the screen reads `library.clock()`. In UI tests that clock is `AppFixture`'s `pinned ?: System.currentTimeMillis()`, which is a different instant. The refresh round that `importAll` starts may also still write `sourceStatsPref` (`Refresh.kt` `finish`) after the test's write. Give the test library a fixed clock, wait for the round to end, then write and wait for the text.

## Scope
In: the test only. The screen already reads the injected clock: `UpdateStats.kt overviewOf` and `ChannelsList` use `library.clock()`, and `UpdatesSettings.kt` doesn't read `System.currentTimeMillis`. Confirm that with `rg -n currentTimeMillis ui/src/commonMain/kotlin/UpdatesSettings.kt core/src/commonMain/kotlin/library/UpdateStats.kt` (expect no hits).
Not in: `TestHost.kt` or any main code.

## Files
- `ui/src/jvmTest/kotlin/UpdatesSettingsTest.kt`

## Steps
Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME` if there is no `local.properties`). Commit after each step. Comments: only `// why:`.

1. In `UpdatesSettingsTest.kt`, add `private const val NOW = 1_800_000_000_000L + 30 * 60_000L`, the middle of an hour, so the hour bucket can't flip. Import `io.gitlab.marcosfariasdev.tyba.core.library.testLibrary as coreTestLibrary`.
2. In `sourceStatsShowTiersCallsAndTheSourceLimit`, replace `testLibrary()` with `testFixture(newLibrary = { d, _ -> coreTestLibrary(db = d, clock = { NOW }) }).library`. `testFixture` is internal in `TestHost.kt` and registers the fixture so `TestHost` finds it. Use `NOW` instead of `System.currentTimeMillis()`. Add `// why: the screen reads library.clock(); one fixed instant keeps the stored hour bucket and the screen's window the same`.
3. After waiting for `lastRoundMillis != null`, also wait for `withTimeout(10_000) { library.updates.first { !it.running } }`, so the round's `finish` can't overwrite the test's stats. Then `library.set(sourceStatsPref("yt"), SourceStats(retryAtMillis = NOW + 60_000).withCalls(CallCount(40, 3), NOW))`.
4. After `show(...)`, replace the immediate `assertExists()` on "40" with `waitUntil(timeoutMillis = 5_000) { onAllNodes(hasAnyAncestor(hasTestTag("source-stats-yt")) and hasText("40", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }`. Keep the remaining assertions.
5. Run `flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*UpdatesSettingsTest*' --rerun` three times; all pass. The last commit message ends with `Closes #219`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*UpdatesSettingsTest*'
```

## Risks
- A fixed clock also fixes the refresh's `lastRefreshMillis`. The channels sheet still lists "A" because `channelUpdates` lists every subscription.
- Wave 002 (002.1) adds a test to this file after this plan merges. Keep the helper pattern simple so it can be reused.
