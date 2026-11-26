---
id: 001.3
title: Volume shelf - centred outline and a View cover menu
wave: 001
depends_on: []
---

## Goal
On a series' volume shelf: (a) the selected volume's outline sits centred on its cover, the same inset on every side (today it is wider on the right); (b) right click (desktop) or long press (touch) on a volume opens a small menu with "View cover", which opens the existing `CoverViewer` on that volume's cover.

## Scope
In: `VolumeBook` in `ComicVolumes.kt`, a test.
Not in: the volume chapters list, the volume dialogs, the series header's cover viewer behaviour, skeletons (002.1 changes the `loadingSkeletons` calls in this file in wave 002).

## Files
- `ui/src/commonMain/kotlin/ComicVolumes.kt`
- `ui/src/jvmTest/kotlin/ComicVolumesTest.kt`

## Steps
Context: read `AGENTS.md` and `docs/features/comic-polish/grill.md`. Package `io.gitlab.marcosfariasdev.tyba.ui` (ui) / `io.gitlab.marcosfariasdev.tyba.core.library` (core), Material 3, explicit API mode in core. Comments follow the repo style (`// why:` lines, KDoc on non-obvious internals). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not touch files owned by the other plans of this batch (listed under Risks).

Reading list: `ComicVolumes.kt` (`VolumeBook` ~lines 222-250, `SHELF_COVER`, `volumeTitle`), `CoverViewer.kt` (`CoverViewer(model, title, onChange, onReset, onDismiss)`, `rememberCoverPicker`), `SeriesScreen.kt` ~line 299 (how the series cover viewer is shown), `Media.kt` `mediaGestures` (right click via `awaitPointerEvent(PointerEventPass.Initial)` + `e.buttons.isSecondaryPressed`, long press via `combinedClickable`), `SubscriptionsScreen.kt` ~line 285-297 (`menuGestures`, the same pattern), `ComicVolumesTest.kt`.

1. Outline. Today the `outline` border is applied before `aspectRatio`/`clip` on the custom-cover branch and passed as `modifier` into `Thumbnail` on the other, so it is drawn on a box that is not exactly the cover. Draw it once, the same way in both branches: wrap the cover in `Box(Modifier.width(width).aspectRatio(PORTRAIT_ASPECT).testTag("volume-cover-${v.id}"))`, put the cover (custom `AsyncImage` box or `Thumbnail` with `Modifier.fillMaxSize()`) inside, and when selected draw a sibling `Box(Modifier.matchParentSize().border(3.dp, primary, MaterialTheme.shapes.small).testTag("volume-outline-${v.id}"))` on top. No `outline` modifier passed into `Thumbnail` any more.
2. Menu. `VolumeBook` gets a `var menu by remember { mutableStateOf(false) }` and opens it on right click (a `pointerInput` at `PointerEventPass.Initial` that consumes a secondary press) and on long press (`combinedClickable` with `onLongClick`, `onLongClickLabel = stringResource(Res.string.common_more)`), keeping the current tap-to-select (`selectable(..., role = Role.Tab)` becomes `combinedClickable(role = Role.Tab, onClick = open)` plus `semantics { selected = ... }`, or keep `selectable` and add the long press via `pointerInput { detectTapGestures(onLongPress = ...) }`; the selected state must still be exposed, the existing `assertIsSelected` tests depend on it). While a chapter selection is active (`st.selected.isNotEmpty()`) the tap stays disabled as today, the menu may still open.
   The menu is a `DropdownMenu(menu, { menu = false })` with one `DropdownMenuItem` "View cover" (`Res.string.series_cover_view`, already translated, icon `Icons.Outlined.Image` or similar) tagged `volume-view-cover`. Choosing it sets `viewing = true` and shows `CoverViewer(model = own bytes ?: art, title = volumeTitle(b, v), onChange = <the existing cover picker for this volume if VolumeActions/rememberCoverPicker already offers one for own volumes, else {}>, onReset = null) { viewing = false }`. Look at how own-volume covers are picked today (`volumeCoverRef`, `customCover`); if wiring "Change" is not trivial, pass a no-op and hide nothing else - viewing is the requirement.
3. `ComicVolumesTest.kt`:
   - `theSelectedOutlineIsCentredOnTheCover`: open the series like `theShelfListsTheVolumesAndPickingOneListsItsChapters`; read `onNodeWithTag("volume-cover-v1").getBoundsInRoot()` and `onNodeWithTag("volume-outline-v1").getBoundsInRoot()`; assert left, top, right and bottom are equal (within 0.5dp).
   - `rightClickOnAVolumeOffersViewCover`: `onNodeWithTag("volume-v2").performMouseInput { rightClick() }`; `onNodeWithTag("volume-view-cover").assertExists().performClick()`; then the cover viewer is shown (assert a node from `CoverViewer`, e.g. its title text "Volume 2" in a dialog or a tag you add to `CoverViewer` only if it has none - prefer existing text). Assert `volume-v1` is still the selected one (right click does not select).
   - `longPressOnAVolumeOffersViewCover`: `performTouchInput { longClick() }` on `volume-v2`; `volume-view-cover` exists.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*ComicVolumesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*ComicOwnVolumesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm
```

## Risks
- Right click must not also select the volume: consume the secondary press at the Initial pass, as `mediaGestures` does.
- Do not edit `CoverViewer.kt` unless a test tag is unavoidable; do not edit `Media.kt`, `Components.kt`, `SeriesScreen.kt`, `RefreshBox.kt` or `SubscriptionsScreen.kt`.
- Leave the two `loadingSkeletons(layout, 6)` calls in this file as they are (002.1 changes them).
