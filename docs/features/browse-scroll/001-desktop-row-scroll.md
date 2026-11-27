---
id: 001.1
title: One shared desktop scroll frame for horizontal rows (Shift+wheel, horizontal wheel, mouse drag, hover edge buttons) on every LazyRow
wave: 001
depends_on: []
---

## Goal
Issue #248 item 5. Horizontal rows (`LazyRow`) cannot be scrolled with a mouse on desktop. Add one shared composable, `HorizontalScrollFrame`, that wraps a horizontal lazy list and gives it the desktop convention: the vertical wheel keeps scrolling the page, Shift+wheel and a trackpad's horizontal swipe scroll the row, a mouse click-and-drag scrolls it, and while a mouse hovers the row round previous/next buttons at its edges page it by one viewport, each hidden at its end. Touch input (Android) is unchanged. Use it on every horizontal row listed below.

## Scope
In: the new frame and its pure helpers, two new strings (en, pt, zh), applying the frame to the five `LazyRow`s below, tests.
Not in: changing what the rows show (card sizes, the shelf's row count: plan 002.2 makes a source page's single shelf two rows tall later, and it keeps this frame), the vertical grids, keyboard paging.

Rows to wrap (locate by symbol, line numbers moved):
- `SourceTiles` and `ShelfRow` in `sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt`
- `ChannelStrip` in `sharedUI/src/commonMain/kotlin/SearchChannels.kt`
- `VolumeShelf` in `sharedUI/src/commonMain/kotlin/ComicVolumes.kt`
- the "More like this" `LazyRow` (after `music_more_like_this`) in `sharedUI/src/commonMain/kotlin/player/MusicPlayer.kt`

## Files
- `sharedUI/src/commonMain/kotlin/HorizontalScrollFrame.kt` (new)
- `sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt`
- `sharedUI/src/commonMain/kotlin/SearchChannels.kt`
- `sharedUI/src/commonMain/kotlin/ComicVolumes.kt`
- `sharedUI/src/commonMain/kotlin/player/MusicPlayer.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_rows.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-pt/strings_rows.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-zh/strings_rows.xml` (new)
- `sharedUI/src/jvmTest/kotlin/HorizontalScrollFrameTest.kt` (new)

## Steps
Context: read `AGENTS.md`. Package `io.gitlab.marcosfariasdev.tyba.sharedui`, all declarations `internal`. Comment style of the repo: KDoc (`/** */`) on declarations, and inline comments only as `// why: <reason>` (mstack comment policy, `mstack check` enforces it). UI text only from string resources (`Res.string.*`, generated from `composeResources`). Pointer code in commonMain already exists for reference: `sharedUI/src/commonMain/kotlin/RefreshBox.kt` (`PointerEventType.Scroll`), `player/SeekBar.kt` (`PointerType.Mouse`), `reader/ReaderScreen.kt` (wheel handling). Run Gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop`. Commit per step (Conventional Commits, body ends with `Refs #248`).

1. Strings, `strings_rows.xml` in `values`, `values-pt`, `values-zh` (same `<resources>` layout as the other `strings_*.xml`; no escaped apostrophes, `StringResourcesTest` checks that):
   - `row_scroll_back`: "Scroll back" / pt "Rolar para trás" / zh "向后滚动"
   - `row_scroll_forward`: "Scroll forward" / pt "Rolar para a frente" / zh "向前滚动"
2. `HorizontalScrollFrame.kt`:
   ```kotlin
   /** The step one wheel notch moves a row, as a desktop list scrolls by. */
   internal val WheelStep: Dp = 64.dp

   /**
    * The row's share of a wheel event, in pixels (positive scrolls forward), or null when the event belongs to the page: a horizontal delta
    * (trackpad swipe, tilt wheel) always goes to the row, a vertical one only with Shift held. [delta] is the event's scrollDelta, [stepPx] one notch.
    */
   internal fun horizontalWheelDelta(delta: Offset, shift: Boolean, stepPx: Float): Float?
   // rules: if abs(delta.x) > abs(delta.y) -> delta.x * stepPx; else if shift && delta.y != 0f -> delta.y * stepPx; else null.

   /** Which edge buttons show: none without a hovering mouse; back only when the row can scroll backward, forward only when it can scroll forward. */
   internal fun edgeButtons(hovered: Boolean, canBack: Boolean, canForward: Boolean): Pair<Boolean, Boolean>

   /** How far an edge button pages: one viewport, so the next unseen card lands at the start. */
   internal fun pageDistance(viewportPx: Int): Float = viewportPx.toFloat()

   /**
    * A horizontal lazy row ([content], built on [state]) that a mouse can scroll: wheel and trackpad per [horizontalWheelDelta], click-and-drag,
    * and on hover round back/forward buttons at its edges. Touch input goes to the row untouched.
    */
   @Composable
   internal fun HorizontalScrollFrame(state: ScrollableState, modifier: Modifier = Modifier, content: @Composable () -> Unit)
   ```
   Implementation of the frame:
   - A `Box(modifier.fillMaxWidth().onSizeChanged { width = it.width }.hoverable(interaction).pointerInput(state) { ... })` with `content()` inside and the two buttons on top. `hovered` comes from `interaction.collectIsHoveredAsState()` (hover only comes from a mouse, so touch never shows the buttons).
   - Wheel: in `awaitPointerEventScope`, `awaitPointerEvent(PointerEventPass.Initial)`; for `PointerEventType.Scroll`, take `changes.first().scrollDelta` and `keyboardModifiers.isShiftPressed`; when `horizontalWheelDelta(...)` is non-null and the state can scroll that way (`canScrollForward` for > 0, `canScrollBackward` for < 0), call `state.dispatchRawDelta(px)` and consume every change, so the page does not also scroll; otherwise leave the event alone (the page scrolls). Get `stepPx` from `LocalDensity` and `WheelStep`. Check on the JVM whether the row already reacts to a horizontal delta by itself (Compose desktop's `scrollable`); if it does, still route through this frame so both directions behave the same, and make sure the delta is not applied twice (consuming in the Initial pass prevents the inner `scrollable` from seeing it).
   - Drag: only for `PointerType.Mouse` with the primary button pressed. Track the press in the Initial pass; once the pointer has moved more than `viewConfiguration.touchSlop` horizontally, start dragging: for every later move `state.dispatchRawDelta(-dx)` and consume the change in the Initial pass (a card's `clickable` then sees a consumed change and cancels its click, so a drag never opens a card); a press released before the slop is a plain click and is not consumed. Touch pointers are ignored by this code, so Android touch scrolling and flinging are unchanged.
   - Buttons: `val (back, forward) = edgeButtons(hovered, state.canScrollBackward, state.canScrollForward)`. Each is a small round `FilledTonalIconButton` (`Icons.AutoMirrored.Filled.KeyboardArrowLeft` / `KeyboardArrowRight`, contentDescription `row_scroll_back` / `row_scroll_forward`), aligned `CenterStart` / `CenterEnd` with `padding(horizontal = Spacing.xs)`, drawn only when shown; onClick `scope.launch { state.animateScrollBy(-pageDistance(width)) }` / `(+pageDistance(width))`. Use `AnimatedVisibility(fadeIn/fadeOut)` or plain `if`; keep it simple.
3. Apply the frame. At each row hoist the state (`val rowState = rememberLazyListState()`; `VolumeShelf` already has `state`) and wrap: `HorizontalScrollFrame(rowState) { LazyRow(state = rowState, ...) }`, keeping every existing argument of the `LazyRow` (padding, arrangement, modifiers, test tags). `ShelfRow` builds a new state per shelf: key it with `remember(feed)`-free `rememberLazyListState()` (it lives in a lazy grid item, which is fine). Do not change anything else in those files.
4. `HorizontalScrollFrameTest.kt` (`sharedUI/src/jvmTest/kotlin`, `@OptIn(ExperimentalTestApi::class)`, see `BrowseShelvesTest.kt` for `runDesktopComposeUiTest` and `TestHost`):
   - `horizontalWheelDelta`: vertical delta without Shift is null; vertical with Shift gives `delta.y * step`; a horizontal delta gives `delta.x * step` with or without Shift; a zero delta is null.
   - `edgeButtons`: not hovered -> (false, false); hovered at the start -> (false, true); in the middle -> (true, true); at the end -> (true, false).
   - `pageDistance(500) == 500f`.
   - A compose test, `runDesktopComposeUiTest(400, 300)`: a `HorizontalScrollFrame` around a `LazyRow` of 30 `Box(Modifier.size(100.dp).testTag("cell$it"))`; `onRoot().performMouseInput { scroll(3f, ScrollWheel.Horizontal) }` moves `state.firstVisibleItemIndex` above 0; then after scrolling back to 0, `performMouseInput { moveTo(center) }` shows the node with contentDescription "Scroll forward" and not "Scroll back"; clicking "Scroll forward" moves `firstVisibleItemIndex` to at least 3. If `scroll(..., ScrollWheel.Horizontal)` is not available in this Compose version, cover the wheel only by the pure test and keep the hover/button part.
5. Run the acceptance commands, fix, commit.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :sharedUI:jvmTest --tests '*HorizontalScrollFrameTest*' --tests '*BrowseShelvesTest*' --tests '*SearchChannelsTest*' --tests '*ComicVolumesTest*' --tests '*StringResourcesTest*'
test -f sharedUI/src/commonMain/kotlin/HorizontalScrollFrame.kt
test "$(grep -c 'HorizontalScrollFrame(' sharedUI/src/commonMain/kotlin/BrowseCatalogUi.kt)" -ge 2
grep -q 'HorizontalScrollFrame(' sharedUI/src/commonMain/kotlin/SearchChannels.kt
grep -q 'HorizontalScrollFrame(' sharedUI/src/commonMain/kotlin/ComicVolumes.kt
grep -q 'HorizontalScrollFrame(' sharedUI/src/commonMain/kotlin/player/MusicPlayer.kt
grep -q 'row_scroll_forward' sharedUI/src/commonMain/composeResources/values-pt/strings_rows.xml
grep -q 'row_scroll_forward' sharedUI/src/commonMain/composeResources/values-zh/strings_rows.xml
sh scripts/check.sh
mstack check
```

## Risks
- Consuming in the Initial pass is what keeps the page from also scrolling on Shift+wheel and keeps a drag from clicking a card; consume only when the row really moved (it can scroll that way), so the wheel at a row's end still scrolls the page vertically.
- Do not touch touch input: test `PointerType.Mouse` before any drag handling.
- `SearchChannels.kt` and `BrowseCatalogUi.kt` are edited again in wave 002 (002.1, 002.2); keep your change to wrapping the rows so those plans apply cleanly.
