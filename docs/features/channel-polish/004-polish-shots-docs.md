---
id: 004.1
title: Finish - large-card skeletons, members-only post cards, screenshots of every new state, docs
wave: 004
depends_on: [003.1, 003.2, 003.3]
---

## Goal
Close the batch: the two cross-file touches the wave 003 siblings could not make without colliding, screenshot coverage of every new screen state through the fake extension, and the docs.

## Scope
In: `loadingSkeletons` passing `large`, members-only outline and lock on post cards, new shots in `UiShots.kt`, `navigation.md` and the PRD's extension capability line.
Not in: behaviour changes to screens beyond those two touches.

## Files
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/PostCard.kt`
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`
- `docs/features/ui/navigation.md`
- `docs/PRD.md`

## Steps
Context (merged before this wave): channel tabs, `PostCard`, `RemotePlaylistScreen` (003.1); `Modifier.membersOnlyOutline`, `MembersOnlyBadge` in `Media.kt` (003.2); `SkeletonCard(large)`, `ChipBarSkeleton` (003.3); `SubscribeDialog` (002.2); the shots seed with the signed `fake-channel` extension and its `Fake Channel` (`fc-full`) subscription in the `Retro` group (002.3). The fixture's data is in `harness/fixtures/fake-channel/dist/index.js`. Read `AGENTS.md`, `UiShots.kt` (`shot`, `click`, `clickDesc`, `settle`, `quiet`), `scripts/shots.sh`, `docs/features/ui/navigation.md` (Channel page section). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Media.kt` `loadingSkeletons`: `if (layout.list) SkeletonRow() else SkeletonCard(large = layout.large)`.
2. `PostCard.kt`: when `post.membersOnly`, the card gets `membersOnlyOutline(true, <the card's shape>)` and `MembersOnlyBadge()` at the end of its top row.
3. `UiShots.kt`, new shots after the existing ones (names are the contract for reviewers):
   - `channel` : `click("Subscriptions"); click("Fake Channel")` (header, tab row, Videos with two members-only cards).
   - `channel-shorts`, `channel-live`, `channel-playlists`, `channel-community`: the same, then `click("Shorts")` / `click("Live")` / `click("Playlists")` / `click("Community")`.
   - `channel-community-more`: Community, then `click("Load more")` (the second page with the poll without percentages).
   - `remote-playlist`: Playlists, then click the first playlist title from the fixture.
   - `channel-subscribe-dialog`: `click("Browse")`, type `cats` into the search field and submit (as `browse-query` does), open the first result's menu (`clickDesc("More")`) and click its "Subscribe to Shorts Only" entry (the fixture's search results belong to the unsubscribed `fc-shorts` creator).
   - `channel-single-tab`: Browse as above, then the `Shorts Only` channel chip (one tab, so no tab row).
   - `feed-members-only`: `density(FeedDensity.TWO)` on the feed (the seeded members-only items are visible in the first screen; if not, scroll is not needed: pick the density where one is on screen).
   - `player-members-only`: `e.ui.open(PlayItem("fake-channel", <a members-only uploads id from the fixture>, ContentType.VIDEO, ..., membersOnly = true))` (the fixture's `streams` throws, so the error block shows).
4. Run `sh scripts/shots.sh 'channel*'`, then `sh scripts/shots.sh` (all); look at the phone, tablet and desktop PNGs of every new shot in `build/shots/` and fix what looks wrong (only in this plan's files; report anything that needs another file).
5. `docs/features/ui/navigation.md` Channel page section: the tab row (only tabs the source reports, Videos first), Playlists opening a source playlist page, Community posts read-only (text, images, counts, embedded video, poll results; no voting or comments), members-only outline + lock on cards everywhere and the player's message, the subscribe dialog (groups multi-select, inline new group, every entry point), and "opens from cache, then refreshes in place". Keep it terse.
6. `docs/PRD.md` Extensions capabilities line: "creator page (info + uploads)" becomes "creator page (info, tabs: videos, shorts, live, playlists, community posts; members-only flag)".

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
sh scripts/check.sh
sh scripts/shots.sh 'channel*'
test -f build/shots/desktop/channel-community.png
test -f build/shots/phone/channel-playlists.png
test -f build/shots/tablet/channel-shorts.png
grep -q 'SkeletonCard(large = layout.large)' ui/src/commonMain/kotlin/Media.kt
grep -q 'membersOnlyOutline' ui/src/commonMain/kotlin/PostCard.kt
grep -qi 'community' docs/features/ui/navigation.md
grep -q 'members-only' docs/PRD.md
```

## Risks
- `sh scripts/check.sh` is the full `./gradlew check` (Android lint included) and can take several minutes; it is the batch's final gate.
- Shot steps that click by text depend on the fixture's titles; read them from `dist/index.js`, do not guess.
- If a new shot cannot reach its state reliably, drop that shot and say so in the report rather than adding sleeps.
- Skeleton and cache first-paint states are not shot: the fixture answers instantly, so they never show long enough. `ChannelTest` (002.1) covers the cache.
