---
id: 002.1
title: Library Queue - two panes on wide windows (now-playing card left, Up next right)
wave: 002
depends_on: [001.1]
---

## Goal
Grill item 1: when something is playing and the Queue section is at least `Sizes.twoPane` (1100dp) wide, show two panes: a large now-playing card on the left, the Up next list (reorder and remove kept) on the right. Narrower, or with nothing playing, keep today's single list exactly.

## Scope
In: `QueueSection` in `LibraryScreen.kt`.
Not in: other Library sections, the section list/tabs, `Media.kt`/`Theme.kt` (001.1 already added `Sizes.twoPane` and `GridLayout(..., multiColumnList = false)`; only use them), `UiShots.kt` (the existing `library-queue-playing` and `library-queue` shots cover this), new strings.

## Files
- `ui/src/commonMain/kotlin/LibraryScreen.kt`

## Steps
Context: read `LibraryScreen.kt` in full (`LibraryScreen` passes `width` = the section's content width, which is ≈1200dp at a 1440dp desktop window because of the 240dp side list), `Media.kt` (`MediaCard` with `large`, `MediaRow`, `GridLayout`, `MediaGrid`, `sectionHeader`, `sectionNote`), `Theme.kt` (`Sizes.twoPane`, `Sizes.singleCardMax`, `Sizes.largeCard`, `Spacing`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not commit `build/`.

1. Extract the Up next part (the section header, the empty note and the `itemsIndexed` rows with `ReorderButtons` and the remove action) into a `LazyGridScope` extension or a local lambda so both layouts share it unchanged.
2. In `QueueSection`, in the `else` branch (queue loaded, something to show): `val twoPane = current != null && width >= Sizes.twoPane`.
   - `!twoPane`: today's `MediaGrid` exactly (now-playing row, then Up next).
   - `twoPane`: `Row(Modifier.fillMaxSize())`:
     - Left: `Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(Spacing.sm))` holding `SectionHeader(stringResource(Res.string.queue_now_playing))` and `MediaCard(current, { player.expanded = true }, Modifier.widthIn(max = Sizes.singleCardMax), status = stringResource(Res.string.queue_now_playing), statusColor = MaterialTheme.colorScheme.primary, large = true, queueActions = false)`. (If the header repeats the status too obviously, drop the `status` and keep the header; look at the shot and pick one.)
     - Right: `BoxWithConstraints(Modifier.weight(1f).fillMaxHeight())` with `val l = GridLayout(FeedDensity.LIST, maxWidth, multiColumnList = false)` and `MediaGrid(l, gridState) { <Up next part> }`.
     - No divider is needed; if the panes read as one, add a `VerticalDivider()` between them.
   - The `AppBar` (Clear) and `tabs()` stay above both panes; the clear confirm dialog is unchanged.
3. Build, then render and look: run the acceptance commands and open `build/shots/desktop/library-queue-playing.png`, `build/shots/desktop/library-queue.png` and the `tablet/` and `phone/` versions with the Read tool. Expected: desktop `library-queue-playing` shows the big now-playing card on the left (16:9 artwork, large title, "Now playing") and Up next rows with reorder buttons on the right, both starting under the app bar; desktop `library-queue` (nothing playing) and every tablet/phone shot look as before. Fix and re-run if not.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew -q :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/LibraryScreen.kt
grep -q 'Sizes.twoPane' ui/src/commonMain/kotlin/LibraryScreen.kt
grep -q 'multiColumnList = false' ui/src/commonMain/kotlin/LibraryScreen.kt
sh scripts/shots.sh 'library-queue*'
sh scripts/shots.sh 'empty-queue'
```

## Risks
- `width` is the section's width, not the window's; compare it, not a window size, with `Sizes.twoPane`.
- `ScrollToTopOnReselect` takes `gridState`: keep passing the right pane's (or the single list's) state.
- Siblings 002.2–002.4 edit other files in parallel; touch only `LibraryScreen.kt`.
