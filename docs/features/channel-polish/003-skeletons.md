---
id: 003.3
title: No layout shift on feed and search - skeletons sized like the real cards, rows and chip bars
wave: 003
depends_on: [002.2]
---

## Goal
Grill Q6, feed and search. The first frame of the feed and of a search holds placeholders of exactly the size of what replaces them, so content fills in place: skeleton cards and rows measure like `MediaCard`/`MediaRow`, the feed's chip bar has a placeholder while subscriptions load, and a new search shows skeletons instead of an empty area.

## Scope
In: `SkeletonCard`/`SkeletonRow` in `Components.kt`, the feed's loading branch and chip bar, Browse's loading state.
Not in: the channel page (003.1 draws its own header/tab skeletons and calls `loadingSkeletons`), `Media.kt` (003.2 owns it; `loadingSkeletons` there keeps calling `SkeletonCard()`/`SkeletonRow()`, and 004.1 passes `large` through), `UiShots.kt` (004.1).

## Files
- `ui/src/commonMain/kotlin/Components.kt`
- `ui/src/commonMain/kotlin/FeedScreen.kt`
- `ui/src/commonMain/kotlin/BrowseScreen.kt`

## Steps
Context (merged before this wave): `BrowseScreen.kt` opens `SubscribeDialog` from its subscribe action (002.2: keep it). Read `AGENTS.md`, `Components.kt` (`SkeletonBlock`, `SkeletonRow`, `SkeletonCard`, `ChipRow`), `Media.kt` (read only: `MediaCard` = `Column(padding sm)` { 16:9 `Thumbnail`; `Row(padding top sm)` { title `titleSmall` (or `titleMedium` when `large`), 2 lines } ; meta `bodySmall` 1 line, `padding(top = 2.dp)` }; `MediaRow` = `Row(padding start gutter, end xs, vertical sm)` { thumbnail `Sizes.rowThumbnail` 16:9; title 2 lines `titleSmall`; meta 1 line; 48.dp overflow button }; `loadingSkeletons`), `FeedScreen.kt` (`current == null || layout == null || subs == null` branch, `FilterBar`), `BrowseScreen.kt` (`run`, `results`, `loading`, the `when` over `list`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

To see it: `sh scripts/shots.sh 'empty-*'` and `'feed-*'`; to compare sizes, temporarily render a `SkeletonCard` next to a `MediaCard` in a scratch shot (do not commit `UiShots.kt`).

1. `Components.kt`:
   - `SkeletonCard(large: Boolean = false)`: same outer `padding(Spacing.sm)` as `MediaCard`; 16:9 block; then a `Box` whose height is exactly two lines of the title style (`with(LocalDensity.current) { style.lineHeight.toDp() } * 2`, style `titleMedium` when `large` else `titleSmall`) with `padding(top = Spacing.sm)` above it, holding two bars (100% and 60% width, each a bit shorter than a line); then a `Box` of one `bodySmall` (`bodyMedium` when `large`) line height with `padding(top = 2.dp)` holding one 50% bar. No `spacedBy` (it added height the real card does not have).
   - `SkeletonRow()`: same paddings as `MediaRow` (start `Spacing.gutter`, end `Spacing.xs`, vertical `Spacing.sm`), the `Sizes.rowThumbnail` 16:9 block, a text column with the same start/end padding as the row's, two title-line bars and a meta-line bar in boxes of the real line heights, and a trailing 48.dp spacer where the overflow button sits.
   - `@Composable internal fun ChipBarSkeleton()`: a `ChipRow` of 4 rounded `SkeletonBlock`s 32.dp tall (chip height) and 72.dp wide, inside the same paddings `ChipRow` uses, so it matches `FilterBar`.
   - KDoc on each: "Measures like X; keep in step when X changes."
2. `FeedScreen.kt`:
   - While `subs == null`, show `ChipBarSkeleton()` where `FilterBar` goes (`FilterBar` appears only for non-empty subs; once `subs` is known and empty, nothing). 
   - Loading branch: when `layout == null` (density not read yet), use `GridLayout(FeedDensity.AUTO, width)` for the skeletons instead of drawing nothing, so the skeleton grid is there from frame one.
3. `BrowseScreen.kt`:
   - A fresh search (`run(more = false)`) sets `results = null` before launching, so the old results do not linger and then jump.
   - When `loading && results == null && layout != null`: `MediaGrid(layout) { loadingSkeletons(layout) }` in place of the empty `{}` branch. Load more keeps the existing results and the progress bar.
   - Do not change the subscribe action or `ChannelChips`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :desktop:jvmTest
grep -q 'fun SkeletonCard(large: Boolean = false)' ui/src/commonMain/kotlin/Components.kt
grep -q 'fun ChipBarSkeleton' ui/src/commonMain/kotlin/Components.kt
grep -q 'ChipBarSkeleton()' ui/src/commonMain/kotlin/FeedScreen.kt
grep -q 'loadingSkeletons(layout)' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'SubscribeDialog(' ui/src/commonMain/kotlin/BrowseScreen.kt
```

## Risks
- Line heights come from the theme's typography; if a style has `TextUnit.Unspecified` line height, fall back to `fontSize * 1.4`.
- The archive banner on the feed can still appear after first paint on first run only (one-time card); out of scope.
- Do not edit `Media.kt` (003.2), `ChannelScreen.kt` (003.1) or `UiShots.kt` (004.1).
