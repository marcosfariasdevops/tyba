---
id: 002.2
title: Player - side panel token, thumbnails in the Queue tab, richer details under the video
wave: 002
depends_on: [001.1]
---

## Goal
Grill item 4: on desktop the expanded player keeps a ~360dp side panel (`Sizes.sidePanel`) whose Queue and Up next tabs both show rows with thumbnails, and the description and metadata sit full width under the video.

Today (see `build/shots/desktop/player-tabs.png`): the side panel is already 360dp (a literal) and Up next already uses `MediaRow` with thumbnails, but the Queue tab (`QueuePanel`) is a text-only row with four icon buttons, and the details under the video are a bare title, actions, creator link and a 3-line description.

## Scope
In: `QueuePanel` rows become `MediaRow`s with thumbnails; `SidePanel`/`PlayerScreen` use `Sizes.sidePanel` and `Sizes.wideWindow` instead of the `360.dp`/`840.dp` literals; `Details` gets a creator row with avatar and a metadata line (views, category) and the description in a full-width tonal block.
Not in: the controls overlay, pickers, `PlayerActions.kt`, chapters list, mini/floating player, `Theme.kt`/`Media.kt` (only use what is there), `UiShots.kt` (the existing `player*` shots cover this).

## Files
- `ui/src/commonMain/kotlin/player/QueuePanel.kt`
- `ui/src/commonMain/kotlin/player/SidePanel.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_player.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_player.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_player.xml`

## Steps
Context: read `player/SidePanel.kt`, `player/QueuePanel.kt`, `player/PlayerScreen.kt` (the `when` that picks fullscreen / wide Row with `SidePanel` / Column, and `Details`), `Media.kt` (`MediaRow` and its `actions`, `queueActions`, `trailing`; `ItemAction`; `creatorLink`), `Components.kt` (`ReorderButtons`, `Avatar`), `ChannelScreen.kt` (`compactCount`), `Categories.kt` (`categoryLabelOrSourceName`), `Theme.kt` (`Sizes.sidePanel`, `Sizes.wideWindow`, `Spacing`), and `extension-api/.../Api.kt` (`Detail`: `views`, `category`, `description`). Library's queue rows in `LibraryScreen.kt` `QueueSection` are the pattern for the Queue rows. All UI text from compose resources; new strings also in `values-pt` and `values-zh`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not commit `build/`.

1. `QueuePanel`: each entry becomes
   ```kotlin
   MediaRow(
       item, { onPlay(e) }, Modifier.animateItem(),
       actions = listOf(ItemAction(stringResource(Res.string.queue_remove), Icons.Default.Close) { scope.launch { library.removeFromQueue(e.id) } }),
       queueActions = false,
       trailing = { ReorderButtons(canUp = i > 0, canDown = i < entries.lastIndex, onUp = { ...moveInQueue(e.id, i - 1) }, onDown = { ...moveInQueue(e.id, i + 1) }) },
   )
   ```
   with `val item = remember(e) { e.toPlayItem() }`. Download stays reachable through `MediaRow`'s own menu (`downloadActions` defaults on for non-live). Drop the now-unused download/`LocalPlayerUi` code and imports. The Clear button row and the empty text stay.
2. `PlayerScreen.kt`: `val wide = maxWidth >= Sizes.wideWindow`; the wide `SidePanel` gets `Modifier.width(Sizes.sidePanel).fillMaxHeight()`. No other layout change: the left column (video, then `Details`) already takes the rest of the width, and narrow windows keep the panel under the details.
3. Strings (`strings_player.xml`): `player_views` = `%1$s views`; pt: `%1$s visualizações`; zh: `%1$s 次观看`.
4. `Details`: keep the title and `PlayerActions(n, compact = false, ...)`. Then:
   - Creator row (`Row`, `CenterVertically`, `padding(top = Spacing.sm)`): `Avatar(name, null, Sizes.avatar)` then the creator name (clickable to the channel exactly as today when `creatorLink(n.item)` is non-null, `titleSmall`), shown only when `creatorName` is non-null.
   - Metadata line (`bodyMedium`, `onSurfaceVariant`): `listOfNotNull(detail.views?.let { stringResource(Res.string.player_views, compactCount(it)) }, detail.category?.let { categoryLabelOrSourceName(it) }).joinToString(" · ")`, only when not empty.
   - Description: inside `Column(Modifier.fillMaxWidth().padding(top = Spacing.md).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(Spacing.md))`, the same expand/collapse text and Show more/less button as today. No width cap: it spans the column under the video.
5. Build, then render and look: run the acceptance commands and open `build/shots/desktop/player-tabs.png`, `player-tabs-up-next.png`, `player-tabs-empty-queue.png`, `player.png`, and the same names under `tablet/` and `phone/` with the Read tool. Expected: desktop side panel 360dp; Queue tab rows have 16:9 thumbnails, two-line titles, stacked reorder arrows and a More button; Up next unchanged; under the video: title, action buttons, avatar + channel, metadata line when the fixture has it, description block full width of the video column. Phone/tablet: same content stacked, nothing clipped. Fix and re-run if not.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew -q :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/QueuePanel.kt ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'MediaRow(' ui/src/commonMain/kotlin/player/QueuePanel.kt
grep -q 'Sizes.sidePanel' ui/src/commonMain/kotlin/player/PlayerScreen.kt
! grep -n 'width(360.dp)' ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'player_views' ui/src/commonMain/composeResources/values-pt/strings_player.xml
grep -q 'player_views' ui/src/commonMain/composeResources/values-zh/strings_player.xml
sh scripts/shots.sh 'player*'
sh scripts/shots.sh 'mini-player'
```

## Risks
- `player-tabs` waits for the texts "Queue", "Up next", "Chapters" (the tab labels); keep them.
- `MediaRow` opens the item menu on right click and long press; inside the side panel that is the wanted behaviour.
- Siblings 002.1, 002.3, 002.4 edit other files in parallel; touch only the files above.
