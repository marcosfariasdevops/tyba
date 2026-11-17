---
id: 004.1
title: UI - Subscriptions feed with group chips and type/source chips
wave: 004
depends_on: [003.1]
---

## Goal
The Feed tab: the merged chronological Subscriptions feed with a group chip row ("All", then groups in user order) and type/source chips narrowing it (AND), refreshed on app start and on pull-to-refresh (grill §3, §6).

## Scope
In: `FeedScreen.kt` (replace the 002.6 stub, same signature `FeedScreen(library: Library)`) and its strings file.
Not in: thumbnails (no image loader yet), playback (step 5: tapping opens the item URL in the browser for now), per-source browse tabs (Browse screen), UI tests.

## Files
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_feed.xml`

## Steps
Context: `:ui` package `io.gitlab.marcosfariasdev.tyba.ui`; Material 3; every user-visible string in `strings_feed.xml`, keys prefixed `feed_` (content type labels too). Core (`io.gitlab.marcosfariasdev.tyba.core.library`): from 003.1 `FeedFilter(groupId, types, sources)`, `Library.feed(filter): Flow<List<FeedItem>>`, `Library.refresh(): RefreshResult(refreshed, failed, noExtension)`; from 001.1 `db.groups().observe()`, `db.subscriptions().observe()`, `db.extensions().observeInstalled()`, `RSS_SOURCE`; `FeedItem(source, itemId, creatorName, type, title, url, durationSeconds, publishedAtMillis, …)`; `ContentType` (`io.gitlab.marcosfariasdev.tyba.extensionapi`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. State: `var filter by remember { mutableStateOf(FeedFilter()) }`; `val items by remember(filter) { library.feed(filter) }.collectAsState(emptyList())`; groups, subscriptions, installed extensions via `collectAsState`. If the selected group disappears, reset `groupId` to null.
2. Refresh: `var refreshing by remember { mutableStateOf(false) }`; a `refresh()` lambda launching `library.refresh()` in `rememberCoroutineScope()`, setting `refreshing`, then showing a `Snackbar` (via `SnackbarHostState`) when `failed` or `noExtension` is non-zero ("%1$d feeds failed", "%1$d subscriptions need an extension"). Refresh on app start once per process: a private top-level `private var refreshedOnStart = false` checked in `LaunchedEffect(Unit)`.
3. Layout (`Scaffold` with the snackbar host, or a `Box`):
   - Row 1: horizontally scrollable `FilterChip`s: "All" (groupId null) then each group by position (single select); trailing `IconButton(Icons.Default.Refresh)` with a content description (desktop has no pull gesture).
   - Row 2: `FilterChip`s for Video / Live / Podcast (multi-select into `filter.types`) and one per distinct subscription source (multi-select into `filter.sources`; label: installed extension `name`, `rss` -> "Podcasts / RSS", else the id).
   - Body: `PullToRefreshBox(isRefreshing = refreshing, onRefresh = refresh)` (Material 3) around a `LazyColumn(key = { "${it.source}/${it.itemId}" })` of `ListItem`s: headline = title (max 2 lines); supporting = "creatorName · type · date" (date with `java.time` `DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)` in the system zone; omit when null; duration as `h:mm:ss`/`m:ss` when present). Click -> `LocalUriHandler.current.openUri(item.url)` in `runCatching`.
   - Empty state: no subscriptions -> "Add subscriptions in Library or import them in Settings"; subscriptions but no items -> "Nothing here yet. Pull to refresh.".
4. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/FeedScreen.kt
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :android:assembleDebug
```

## Risks
- `PullToRefreshBox` needs `@OptIn(ExperimentalMaterial3Api::class)` in some Material 3 versions; add it if the compiler asks.
- Do not edit `App.kt` or other screens; only this file and its strings.
