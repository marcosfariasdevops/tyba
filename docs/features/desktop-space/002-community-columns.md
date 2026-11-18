---
id: 002.4
title: Channel Community tab - posts in 2-3 columns on wide windows
wave: 002
depends_on: [001.1, 001.2]
---

## Goal
Grill item 6: on a channel's Community tab, wide windows show the posts in 2 or 3 columns instead of one centred 960dp column. One column below that, exactly as today.

## Scope
In: the `CreatorTab.COMMUNITY` branch (posts and their loading skeletons) in `ChannelScreen.kt`.
Not in: `PostCard.kt` (use it as is), other tabs, the channel header, `Theme.kt`/`Media.kt` (001.1 added `Sizes.postColumn`; only use it), `UiShots.kt` (the existing `channel-community` and `channel-community-more` shots cover this), new strings.

## Files
- `ui/src/commonMain/kotlin/ChannelScreen.kt`

## Steps
Context: read `ChannelScreen.kt` from `BoxWithConstraints` (~line 200) to the end of `ChannelScreen` (the `MediaGrid` items: header, tabs, error, the `when` over `page`, "Load more"), `PostCard.kt` (`PostCard(post, source, modifier)` fills the width it is given), `Media.kt` (`GridLayout`: `list`, `columns`, `inset`; `MediaGrid` padding: a list is capped at `Sizes.listMax` per column and centred, a grid has `Spacing.sm` side padding), `Theme.kt` (`Sizes.postColumn` = 440dp, `Sizes.listMax`, `Spacing`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not commit `build/`.

1. Number of post columns, computed once next to `layout`:
   ```kotlin
   // the grid's usable width: a list is capped per column, a card grid only loses its edge padding
   val gridWidth = if (layout.list) minOf(width, Sizes.listMax * layout.columns) else width - Spacing.sm * 2
   val postColumns = ((gridWidth - layout.inset * 2) / Sizes.postColumn).toInt().coerceIn(1, 3)
   ```
2. `tab == CreatorTab.COMMUNITY` branch: when `postColumns == 1`, today's code exactly (one full-span item per post, `PostCard` in a centred `Box` capped at `Sizes.listMax`). Otherwise `items(page.posts.chunked(postColumns), key = { "$tab/${it.first().id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "posts" })` rendering
   ```kotlin
   Row(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
       row.forEach { PostCard(it, route.source, Modifier.weight(1f)) }
       repeat(postColumns - row.size) { Spacer(Modifier.weight(1f)) }
   }
   ```
   Do not build a staggered/masonry grid: rows of equal-width, top-aligned cards are the decision.
3. The community loading skeletons (`page == null && tab == CreatorTab.COMMUNITY`): show one row of `postColumns` skeleton boxes (same 160dp height, `weight(1f)`, `spacedBy(Spacing.md)`) per skeleton item instead of one full-width box when `postColumns > 1`.
4. Build, then render and look: run the acceptance commands and open `build/shots/<size>/channel-community.png` and `channel-community-more.png` for `desktop`, `tablet` and `phone` with the Read tool. Expected: desktop (≈1440dp) shows 3 columns of posts aligned to the header's gutter (2 in list layout capped at 960dp); tablet and phone one column as before; "Load more" still at the bottom. Fix and re-run if not.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew -q :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'Sizes.postColumn' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'chunked(postColumns)' ui/src/commonMain/kotlin/ChannelScreen.kt
sh scripts/shots.sh 'channel*'
```

## Risks
- `channel-community-more` scrolls the first scrollable node to the text "Load more" and clicks it; keep that item full-span and last.
- 001.2 changed the `RemotePlaylistRoute(...)` call in this file (thumbnail, item count); leave it as merged.
- Keys must stay unique across pages: a row key is its first post's id, which is unique.
- Siblings 002.1–002.3 edit other files in parallel; touch only `ChannelScreen.kt`.
