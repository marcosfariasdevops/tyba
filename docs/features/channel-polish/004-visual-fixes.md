---
id: 004.2
title: Visual fixes from the shots - player error block, banner reservation, header name, tab row, subscribe dialog spacing
wave: 004
depends_on: []
---

## Goal
Fix four defects seen in the `build/shots/` renders of the channel-polish screens: the members-only player error block, the channel header (banner gap, wrapped name), the phone tab row, and the subscribe dialog's checkbox spacing.

## Scope
In: the four defects below, in the files listed.
Not in: new screens, new strings, behaviour changes beyond layout, the Controller's error text (core is untouched).

## Files
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/ChannelScreen.kt`
- `ui/src/commonMain/kotlin/SubscribeDialog.kt`
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt` (only if step 3b says so, or to make `player-members-only` render)

## Steps
Context: everything in this batch up to 004.1 is merged. Read `AGENTS.md` first. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Shots: `sh scripts/shots.sh '<glob>'` writes `build/shots/{phone,tablet,desktop}/<name>.png`; the shot code is `desktop/src/jvmTest/kotlin/shots/UiShots.kt` (`shot`, `tap`, `click`, `clickDesc`, `settle`, `quiet`; `channel(tab)` and `search()` helpers; `player-members-only` opens fixture item `up2`, whose `streams` throws `"Join this channel to get access to members-only content"`, see `harness/fixtures/fake-channel/dist/index.js`). Spacing tokens are in `ui/src/commonMain/kotlin/Theme.kt` (`Spacing.xs/sm/md/lg`, `Sizes`). Commit per step.

### 1. Player error block (`PlayerScreen.kt`)
Today (around line 216) the `n.error` Column is centered inside the video box and the `Controls` overlay (top row + bottom seek bar/control row) is drawn on top of it, so on a 16:9 phone video the lock icon, message and Retry overlap the control row. The raw error is shown twice: once in the block and once more as a snackbar, because `PlayerNotice.Failed` (emitted by `Controller.open` together with `error = msg`) is also collected into `snackbar.showSnackbar(n.message)` (around line 153). JS errors from extensions can carry a stack trace.
- Add `private fun shortError(s: String) = s.lineSequence().first().trim().take(160)` and use it for every place the raw error is shown.
- Snackbar: for `PlayerNotice.Failed`, skip the snackbar when `controller.nowPlaying.value?.error == n.message` (the block shows it); otherwise show `shortError(n.message)`. Other notices unchanged (`Controller.kt` line ~211 emits `Failed` for other actions; those keep the snackbar).
- `Controls`: add a parameter `failed: Boolean` (pass `n.error != null`); when true, do not draw the bottom Column (seek bar and control row); keep the top row (collapse button and title) so the user can leave.
- Error block: keep it centered, `verticalArrangement = Arrangement.spacedBy(Spacing.sm)`, `padding(horizontal = Spacing.lg, vertical = 48.dp)` so it clears the top row, `widthIn(max = 480.dp)`. Members-only: lock icon, `members_only_player` title, then `shortError(err)` once in `bodySmall`, white 70% alpha, `maxLines = 2`, `TextOverflow.Ellipsis`, `textAlign = TextAlign.Center`. Not members-only: `shortError(err)` the same way (white, `maxLines = 3`). Then Retry. Draw the block after the `AnimatedVisibility(Controls)` in the Box so it is on top.
- If the 16:9 box is still too short on phone for icon + title + one line + button, drop the `vertical = 48.dp` to what fits and verify in the shot; nothing may overlap the top row.

### 2. Channel header (`ChannelScreen.kt`, the `item(key = "header")` block)
Banner: today `Modifier.padding(bottom = Spacing.md).fillMaxWidth().aspectRatio(6f).heightIn(max = 180.dp)`; `heightIn` after `aspectRatio` does not cap the size (aspectRatio already fixed it: ~237 dp on desktop), and when the image fails nothing is drawn, leaving a large blank gap.
- Compute a fixed height from the screen width already in scope (`width`, from the outer `BoxWithConstraints`): `val bannerHeight = ((width - layout.inset * 2) / 6).coerceAtMost(120.dp)`.
- The banner Box: `Modifier.padding(bottom = Spacing.md).fillMaxWidth().height(bannerHeight).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh)`, with the `AsyncImage` inside (`fillMaxSize`, `ContentScale.Crop`). Loading, failed and loaded are then the same size; a failed image leaves a tinted strip of that size, not a gap.
- When `c.banner == null` draw nothing (as today), so channels without a banner collapse from the first frame.
Name: on phone the name wraps to two lines beside the Unsubscribe button.
- Name `Text`: `maxLines = 1`, `overflow = TextOverflow.Ellipsis`.
- When `width < Sizes.railWindow` (600 dp, compact), lay the Subscribe/Unsubscribe button out below the avatar row (start-aligned, `padding(top = Spacing.sm)`) instead of at the row's end, so the name gets the full width. At 600 dp and wider keep it at the row's end.
- `ChannelHeaderSkeleton` takes the same decision (pass `compact`): its button box moves below the row the same way, so nothing moves when the header arrives.

### 3. Tab row (`ChannelScreen.kt`, the `tabs.size > 1` branch)
a) Clipped tabs: `PrimaryScrollableTabRow` uses the default 90 dp min tab width plus Material's 16 dp text padding, so on the 411 dp phone "Community" is clipped to "C".
- Pass `minTabWidth = 0.dp` (the parameter exists in material3 1.12.0-alpha03) and `edgePadding = (layout.inset - Spacing.md).coerceAtLeast(0.dp)`.
- Use the content overload of `Tab` so the padding is ours: `Tab(t == tab, { savedTab = t.name }, Modifier.height(48.dp)) { Text(t.label(), Modifier.padding(horizontal = Spacing.md), maxLines = 1, style = MaterialTheme.typography.titleSmall) }` (the Column inside `Tab` centers it). Check that the label colour still follows selected/unselected.
- Goal: all five labels fully visible on the phone shot (411 dp). On narrower phones the row may still scroll; that is fine.
b) Stray highlight: the tab last clicked (Shorts in `channel-shorts`, Videos when selected by click) shows a faint filled rectangle. Find out which state it is: temporarily add `onAllNodes(isRoot()).onFirst().performMouseInput { exit() }` after the click in `tap()` in `UiShots.kt` and re-render `channel-shorts`.
- If it disappears, it is the hover state left by the test pointer, not an app defect: keep that pointer exit in `tap()` (it applies to every shot; re-render all with `sh scripts/shots.sh` and confirm nothing else changed for the worse).
- If it stays, it is focus indication from the click: drop the temporary change and, in the tab's onClick, also call `focusManager.clearFocus()` (`val focusManager = LocalFocusManager.current`). The indicator line already shows the selection.

### 4. Subscribe dialog (`SubscribeDialog.kt`)
Labels touch the checkboxes (`Checkbox(on, null)` has no touch-target padding).
- Each group Row and pending Row: `Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(...)`, and the label (the `Column` with name/subtitle, and the pending `Text`) gets `Modifier.padding(start = Spacing.md)`.

### 5. Verify
Run the acceptance commands, then view (Read) these PNGs and fix until they look right: `build/shots/{phone,tablet,desktop}/player-members-only.png` (message once, nothing over the controls, no stack trace, no snackbar repeating it), `channel.png` and `channel-shorts.png` (tinted banner strip of modest height, single-line name, button placement, all tabs readable on phone, no highlight on the selected tab), `channel-subscribe-dialog.png` (label spacing). Today `player-members-only.png` is missing from `build/shots/`: if the shot fails, the gradle output lists `failures`; fix the cause (in `UiShots.kt` if it is the shot's steps) so it renders. Report what you saw in each.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :desktop:jvmTest
sh scripts/shots.sh 'channel*'
sh scripts/shots.sh 'player-members-only'
test -f build/shots/phone/player-members-only.png
test -f build/shots/desktop/player-members-only.png
test -f build/shots/phone/channel.png
test -f build/shots/desktop/channel.png
test -f build/shots/phone/channel-shorts.png
test -f build/shots/phone/channel-subscribe-dialog.png
grep -q 'shortError' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'failed' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'minTabWidth' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'bannerHeight' ui/src/commonMain/kotlin/ChannelScreen.kt
! grep -q 'aspectRatio(6f)' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'padding(start = Spacing.md)' ui/src/commonMain/kotlin/SubscribeDialog.kt
```

## Risks
- `:desktop:jvmTest` may include the shots test; if it is slow, run it in the background and keep going.
- The 16:9 phone video box is short (~230 dp); the error block must fit inside it with the bottom controls hidden. Verify in the phone shot, do not trust the code.
- The fixture's banner URL never loads in shots, so the shot shows only the failed state; the loaded state has the same size by construction (fixed `height`).
- Hiding the bottom controls on error also hides play/next; Retry and the top row's collapse remain, which is enough for a failed item.
- `tap()` changes affect every shot: re-render the full set if you touch it.
