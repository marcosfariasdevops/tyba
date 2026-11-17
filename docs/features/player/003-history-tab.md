---
id: 003.4
title: UI - History tab under Library (grouped by day, search, menu, clear, pause)
wave: 003
depends_on: [002.2, 002.3]
---

## Goal
A History tab next to Subscriptions and Groups (grill §3): newest first, grouped by day (Today, Yesterday, date); rows with thumbnail, title, creator and a progress bar; tap resumes; a menu with remove, add to queue, play next; search by title; "Clear history" with a confirm; a "Pause history" switch.

## Scope
In: `HistoryPane.kt`, `LibraryScreen.kt` (third tab, new optional `onPlay` parameter), strings.
Not in: starting playback itself (the caller passes `onPlay`; 004.2 wires it in `App.kt`), the Settings pause switch (003.3), the feed's watched marks (004.2).

## Files
- `ui/src/commonMain/kotlin/HistoryPane.kt`
- `ui/src/commonMain/kotlin/LibraryScreen.kt`
- `ui/src/commonMain/composeResources/values/strings.xml`
- `ui/src/commonMain/composeResources/values/strings_history.xml`

## Steps
Context: `:ui` package `io.gitlab.marcosfariasdev.tyba.ui`, Material 3, strings in `strings_history.xml` with keys `history_*` (the tab label goes in `strings.xml` as `library_tab_history`, next to the other `library_tab_*` keys). Core (merged): 002.2 `Library.history(query): Flow<List<HistoryEntry>>`, `groupByDay(entries, today, zone)`, `HistoryDay.{Today, Yesterday, On(date)}`, `Library.removeFromHistory(source, itemId)`, `Library.clearHistory()`, `Library.historyPaused()`, `Library.setHistoryPaused(b)`, `isFinished`; 002.3 `Library.enqueue(item)`, `Library.playNext(item)`; 001.1 `HistoryEntry(... positionMillis, durationMillis, finished ...)`, `HistoryEntry.toPlayItem()`. Coil 3 is on the classpath (`coil3.compose.AsyncImage`). Look at `SubscriptionsPane.kt` for list + menu style. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. `LibraryScreen.kt`: signature `fun LibraryScreen(library: Library, onPlay: (PlayItem) -> Unit = {})` (the default keeps `App.kt` compiling; 004.2 passes the real callback). Add a third `Tab` "History" (index 2) rendering `HistoryPane(library, onPlay)`.
2. `HistoryPane.kt`: `@Composable fun HistoryPane(library: Library, onPlay: (PlayItem) -> Unit)`.
   - Top row: an `OutlinedTextField` search ("Search history", leading search icon, clear button), a "Pause history" `Switch` with label, and an overflow `IconButton` with "Clear history" → `AlertDialog` ("Clear all watch history?" / "This cannot be undone." / Clear / Cancel) → `clearHistory()`.
   - When paused, a one-line notice under the row: "History is paused."
   - Body: `LazyColumn` with a sticky-style header `Text` per day group (`Today`, `Yesterday`, or `DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)` of the date; compute `today` with `LocalDate.now(zone)`), then rows keyed `"${source}/${itemId}"`: `ListItem` with leading 120×68 dp box holding `AsyncImage(thumbnail, ContentScale.Crop)` (placeholder: a surfaceVariant box) and, at its bottom, a `LinearProgressIndicator(progress = { position / duration })` when duration is known and position > 0 (full when finished); headline title (2 lines), supporting `creatorName` and "Watched" when finished. Click → `onPlay(entry.toPlayItem())`. Trailing `IconButton(Icons.Default.MoreVert)` menu: "Remove from history", "Add to queue", "Play next".
   - Empty states: no history → "Nothing watched yet."; no search match → "No matches."
3. All strings via `stringResource`; no `Text("literal")`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/HistoryPane.kt ui/src/commonMain/kotlin/LibraryScreen.kt
grep -q 'library_tab_history' ui/src/commonMain/composeResources/values/strings.xml
```

## Risks
- `Icons.Default.MoreVert`/`Search`/`Clear` must exist in `material-icons-core`; if one is missing, use another core icon (do not add `material-icons-extended`).
- Do not touch `App.kt`, `FeedScreen.kt` or the settings files.
