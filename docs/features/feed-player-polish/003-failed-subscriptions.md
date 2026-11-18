---
id: 003.1
title: Failed subscriptions page (Retry / Open channel / Unsubscribe), badge on Subscriptions, "Show" on the feed notice
wave: 003
depends_on: [001.1, 002.1, 002.2]
---

## Goal
Grill item 2 / answer Q2. A dedicated page reachable from Settings lists every failed subscription with its name, source and error, and per row offers Retry, Open channel and Unsubscribe. Failures are persisted (they survive a restart) and cleared by a later successful refresh of that subscription. The Subscriptions page shows a warning badge on failed subscriptions. Import failures appear in the same list. The "N feeds failed" notice after a refresh gets a "Show" action that opens the page.

Persistence already exists: `Library.refresh()` writes each failure into `subscriptions.lastError` and clears it (`null`) on success; 002.1 sets `lastError` when an imported subscription's `creator()` call fails. The failed list is therefore "subscriptions where `lastError IS NOT NULL`"; no schema change.

## Scope
In: a DAO flow, a single-subscription refresh in core, the page and its route, the Settings > Data entry row, the badge, the notice action, strings (en, pt, zh), tests.
Not in: schema changes, counting "needs an extension" subscriptions as failures (they keep their own notice), import rows skipped by the parser (they have no channel id to list), changing `SettingsSection`/`SettingsCategory`.

## Files
- `core/src/commonMain/kotlin/library/SubscriptionDao.kt`
- `core/src/commonMain/kotlin/library/Feed.kt`
- `core/src/commonTest/kotlin/library/FeedTest.kt`
- `ui/src/commonMain/kotlin/FailedSubscriptionsScreen.kt` (new)
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/Components.kt` (`Notices`, `Shell`)
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/kotlin/SubscriptionsScreen.kt`
- `ui/src/jvmTest/kotlin/FailedSubscriptionsTest.kt` (new)
- `ui/src/commonMain/composeResources/values{,-pt,-zh}/strings_data.xml`
- `ui/src/commonMain/composeResources/values{,-pt,-zh}/strings_feed.xml`
- `ui/src/commonMain/composeResources/values{,-pt,-zh}/strings_subscriptions.xml`

## Steps
Context: read `AGENTS.md`, `core/src/commonMain/kotlin/library/Entities.kt` (`Subscription.lastError`, `lastRefreshMillis`), `SubscriptionDao.kt`, `Feed.kt` (`refresh()`, its `attempt` helper and the per-source runtime handling, `RefreshProgress` from 001.1), `Channel.kt` (`unsubscribe`), `core/src/commonTest/kotlin/library/FeedTest.kt` (`refreshMixed` setup), `ui/src/commonMain/kotlin/App.kt` (`Routes`, `NavHost`, `Shell(...)` construction, `inSettings`), `Components.kt` (`Notices`, `Shell`, `ConfirmDialog`, `AppBar`, `EmptyState`, `Avatar`), `SettingsScreen.kt` (`SettingRow`, `SettingsPage`, `SettingsGroup`), `DataSettings.kt` (the SUBSCRIPTIONS section), `FeedScreen.kt` (`refresh()` notices), `SubscriptionsScreen.kt` (`ChannelAvatar`, source label logic), `ui/src/jvmTest/kotlin/TestHost.kt` and `SearchKeysSettingsTest.kt` (test style). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. Core.
   - `SubscriptionDao.kt`: `@Query("SELECT * FROM subscriptions WHERE lastError IS NOT NULL ORDER BY name COLLATE NOCASE") public fun observeFailed(): Flow<List<Subscription>>`.
   - `Feed.kt`: `/** Refreshes one subscription like [refresh] does; returns the error message or null on success (which clears lastError). */ public suspend fun Library.refreshSubscription(source: String, creatorId: String): String?`. RSS: `fetchFeed(creatorId)`; extension: `openRuntime(source)` (null -> error `"extension not installed: $source"`, written to `lastError`), then `uploads`, `toFeedItem`, `upsertAll`. Write `setRefreshed(source, creatorId, clock(), error)` in every case. Reuse the code `refresh()` uses (extract a private helper) rather than duplicating it; `refresh()`'s behaviour and 001.1's progress reporting must stay identical. Call `categorizeLater()` on success as `refresh()` does. Missing subscription row -> return `"not subscribed"` without writing.
   - `FeedTest.kt`: `failedListAndRetry`: with the `refreshMixed` setup, after `refresh()` `observeFailed().first()` holds only the bad RSS row; then point the mock so `/bad` succeeds (make the mock's behaviour switchable through a `var`), `refreshSubscription(RSS_SOURCE, "https://h/bad")` returns null and `observeFailed().first()` is empty; a `refreshSubscription` for `"youtube"`/`"yt1"` (no extension) returns a non-null error and the row now appears in `observeFailed()`.
2. `Components.kt`:
   - `Notices.show(message: String, action: String? = null, onAction: () -> Unit = {})`: `scope.launch { if (host.showSnackbar(message, action) == SnackbarResult.ActionPerformed) onAction() }`. Existing callers compile unchanged.
   - `Shell` gains `val openFailedSubscriptions: () -> Unit = {}` as the last constructor parameter (default keeps `testShell` in `TestHost.kt` compiling).
3. `FailedSubscriptionsScreen.kt` (new): `@Composable internal fun FailedSubscriptionsScreen(library: Library, onBack: () -> Unit)`. `AppBar(stringResource(Res.string.failed_title), onBack)`; collects `library.db.subscriptions().observeFailed()` and installed extensions (for the source label: RSS -> `Res.string.source_rss`, else the extension's name, else `subs_source_missing`, as `SubscriptionsScreen` does). Empty -> `EmptyState(Icons.Default.CheckCircle, stringResource(Res.string.failed_empty))`. Otherwise a `SettingsPage` with a `SettingsGroup` of rows, one per subscription (`Modifier.testTag("failed-row")`): leading `Avatar(sub.name, sub.avatar)`, title = name, hint = "source · error" (error = first line of `lastError`, max 2 lines), trailing `TextButton` Retry (`failed_retry`; shows a small `LoadingIndicator`/disabled while that row is retrying; on finish show a notice `failed_retry_ok` or `failed_retry_failed` with the new error) and an overflow `IconButton` (`Icons.Default.MoreVert`, label `common_more`) with a `DropdownMenu`: Open channel (`channel_open`, -> `LocalShell.current.openChannel(ChannelRoute(sub.source, sub.creatorId, sub.name, sub.avatar))`) and Unsubscribe (`subs_unsubscribe`, -> `ConfirmDialog` with `subs_unsub_title`/`subs_unsub_body`, destructive, then `library.unsubscribe(sub.source, sub.creatorId)`). Retry uses `library.refreshSubscription`. Each row's actions must be reachable by keyboard and screen reader (buttons, not gestures).
4. `App.kt`: add `const val FAILED_SUBSCRIPTIONS = "settings/failed"` to `Routes`; `composable(Routes.FAILED_SUBSCRIPTIONS) { FailedSubscriptionsScreen(library, onBack = back) }`; pass `openFailedSubscriptions = { player.expanded = false; nav.navigate(Routes.FAILED_SUBSCRIPTIONS) { launchSingleTop = true } }` to `Shell(...)`; make `inSettings` true for that route too (`current == Routes.SETTINGS || current == Routes.FAILED_SUBSCRIPTIONS`) so the nav highlights Settings. Leave the expanded-player block (002.2's fix) untouched.
5. `DataSettings.kt`: in the SUBSCRIPTIONS section, first row: `SettingRow(stringResource(Res.string.failed_title), hint = pluralised count or failed_none, onClick = LocalShell.current.openFailedSubscriptions)` with `Modifier.testTag("failed-entry")`, the count from `observeFailed()`; when the count is > 0 show a small error-coloured `Badge` with the number as the trailing content.
6. `FeedScreen.kt`: the `feed_failed` notice becomes `notices.show(getString(Res.string.feed_failed, n), getString(Res.string.feed_failed_show)) { shell.openFailedSubscriptions() }` with `val shell = LocalShell.current`. Keep 001.1's progress bar and 002.1's start-up call.
7. `SubscriptionsScreen.kt` `ChannelAvatar`: when `sub.lastError != null`, overlay `Icons.Default.Warning` at `Alignment.TopEnd` on an `errorContainer` circle (same size/shape as the always-archive badge), tint `onErrorContainer`, content description `subs_failed_badge`; add `Modifier.testTag("failed-badge")`.
8. Strings (en / pt / zh):
   - `strings_data.xml`: `failed_title` Failed subscriptions / Inscrições com falha / 更新失败的订阅; `failed_empty` All subscriptions updated fine. / Todas as inscrições foram atualizadas. / 所有订阅均已正常更新。; `failed_none` None right now / Nenhuma no momento / 目前没有; `failed_count` `%1$d failing` / `%1$d com falha` / `%1$d 个失败`; `failed_retry` Retry / Tentar de novo / 重试; `failed_retry_ok` Updated / Atualizada / 已更新; `failed_retry_failed` `Still failing: %1$s` / `Ainda com falha: %1$s` / `仍然失败：%1$s`.
   - `strings_feed.xml`: `feed_failed_show` Show / Mostrar / 查看.
   - `strings_subscriptions.xml`: `subs_failed_badge` Last update failed / A última atualização falhou / 上次更新失败.
   No `\'` escapes.
9. `FailedSubscriptionsTest.kt` (new, `runComposeUiTest`, `TestHost(library, shell = testShell(...))`): seed `testLibrary()` with two subscriptions, one with `lastError = "boom"`; `FailedSubscriptionsScreen` shows exactly one `failed-row` containing the name and "boom"; Unsubscribe through the menu and the confirm dialog removes it (`waitUntil` the DAO list lacks it) and the empty state shows. A second test: `SubscriptionsScreen` shows one `failed-badge`. A third: `DataSettings` via `SettingsScreen(library, SettingsSection.SUBSCRIPTIONS, {}, null)` shows `failed-entry`, and clicking it calls a `Shell` whose `openFailedSubscriptions` sets a flag (build the `Shell` directly; `testShell` has no parameter for it).
10. Run the acceptance commands.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*FeedTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*FailedSubscriptionsTest*' --tests '*StringResourcesTest*' --tests '*ScreensSemanticsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain :ui:jvmTest :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'fun observeFailed' core/src/commonMain/kotlin/library/SubscriptionDao.kt
grep -q 'fun Library.refreshSubscription' core/src/commonMain/kotlin/library/Feed.kt
grep -q 'FAILED_SUBSCRIPTIONS' ui/src/commonMain/kotlin/App.kt
grep -q 'failed_title' ui/src/commonMain/composeResources/values-zh/strings_data.xml
grep -q 'feed_failed_show' ui/src/commonMain/composeResources/values-pt/strings_feed.xml
```

## Risks
- `refresh()` is shared with 001.1's progress callback; extracting the helper must not change the order or count of `onProgress` calls (the `refreshReportsProgress` test guards it).
- A failure from 002.1's avatar sweep (creator() failed) is cleared only by a successful feed refresh/retry of that subscription, per the grill; a successful avatar fetch does not clear it.
- The page is a nav route, not a `SettingsSection`: `SettingsScreen` renders whole categories (`CategoryContent(..., null)`), so a section could not be a page of its own. Do not touch `SettingsSection`.
- Snackbar actions: `Notices.show` is fire-and-forget; the action lambda runs later from the app scope, so it must only navigate (no screen-local state).
