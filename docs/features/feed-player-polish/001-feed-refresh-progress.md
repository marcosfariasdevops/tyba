---
id: 001.1
title: Feed refresh shows a determinate progress bar with "n / total"
wave: 001
depends_on: []
---

## Goal
Grill item 1 / answer Q1. While the feed refreshes, a determinate linear progress bar sits directly under the Feed app bar with a "n / total" count of subscriptions done. `Library.refresh()` reports progress through a callback. Pull-to-refresh keeps its own indicator unchanged.

## Scope
In: a progress callback on `Library.refresh()`, the bar and count in `FeedScreen`, one new string (en, pt, zh), a core test.
Not in: the "N failed" notice and its "Show" action (003.1), per-subscription retry (003.1), any other screen, the database.

## Files
- `core/src/commonMain/kotlin/library/Feed.kt`
- `core/src/commonTest/kotlin/library/FeedTest.kt`
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_feed.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_feed.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_feed.xml`

## Steps
Context: read `AGENTS.md`, `core/src/commonMain/kotlin/library/Feed.kt` (`refresh()`), `core/src/commonTest/kotlin/library/FeedTest.kt` (`refreshMixed` builds a library with RSS, extension and missing-extension subscriptions), `ui/src/commonMain/kotlin/FeedScreen.kt` (`refresh()` local function, `AppBar`, `ArchiveBanner`, `PullToRefreshBox`). `:core` uses explicit API mode: public declarations need `public`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...` (a worktree has no `local.properties`). After the last gradle run: `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Feed.kt`:
   - Add `public data class RefreshProgress(val done: Int, val total: Int)`.
   - Change the signature to `public suspend fun Library.refresh(onProgress: (RefreshProgress) -> Unit = {}): RefreshResult` (existing callers keep compiling).
   - `total = subs.size`. Call `onProgress(RefreshProgress(0, total))` once before any work. Keep a `done` counter guarded by the same lock as `failed` (`synchronized(failed)`), and after each subscription finishes (success or failure inside `attempt`) increment it and call `onProgress` with the new value. A source group whose `openRuntime` throws or returns null (no extension) counts all its subscriptions as done at once (one `onProgress` call). Call `onProgress` outside the `synchronized` block with the value captured inside it, so callers never run under the lock. `done` must end equal to `total`.
2. `FeedTest.kt`: add `refreshReportsProgress`: same setup as `refreshMixed` (extract the setup into a private helper if that keeps both tests short), collect every `RefreshProgress` into a `Collections.synchronizedList`, then assert: first is `RefreshProgress(0, 4)`, last is `RefreshProgress(4, 4)`, every `total == 4`, `done` never decreases in call order. Keep `refreshMixed` passing unchanged in its assertions.
3. Strings: add to `strings_feed.xml` `<string name="feed_progress">Updating %1$d / %2$d</string>`; pt `Atualizando %1$d / %2$d`; zh `正在更新 %1$d / %2$d`. No `\'` escapes (StringResourcesTest).
4. `FeedScreen.kt`:
   - `var progress by remember { mutableStateOf<RefreshProgress?>(null) }`. In `refresh()` call `library.refresh { progress = it }` and set `progress = null` in the `finally`.
   - Directly after the `AppBar(...)` call (before `ArchiveBanner`), when `refreshing && progress != null && progress.total > 0`, show a `Row`/`Column` with `LinearProgressIndicator(progress = { done.toFloat() / total }, Modifier.fillMaxWidth())` (Material 3, determinate) and below it, end-aligned, `Text(stringResource(Res.string.feed_progress, done, total), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)` with `Spacing.gutter` horizontal padding. Give the column `Modifier.testTag("feed-progress")`. Do not change the `PullToRefreshBox` or its indicator.
   - If the reduce-motion setting matters for the indicator, the determinate bar has no looping animation; nothing else to do.
5. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*FeedTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:jvmTest :desktop:compileKotlinJvm
grep -q 'data class RefreshProgress' core/src/commonMain/kotlin/library/Feed.kt
grep -q 'feed_progress' ui/src/commonMain/composeResources/values-pt/strings_feed.xml
grep -q 'feed_progress' ui/src/commonMain/composeResources/values-zh/strings_feed.xml
grep -q 'feed-progress' ui/src/commonMain/kotlin/FeedScreen.kt
```

## Risks
- `onProgress` runs on IO threads; writing a Compose `mutableStateOf` from there is allowed (global snapshot) but must not block. Never call it while holding the lock.
- 003.1 later adds a per-subscription retry to `Feed.kt` and a "Show" action to the failed notice in `FeedScreen.kt`; keep `refresh()`'s structure (the `attempt` helper) recognizable.
