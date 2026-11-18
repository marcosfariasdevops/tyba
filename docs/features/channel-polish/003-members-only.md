---
id: 003.2
title: Members-only items - outline and lock on every media card and row, clear player message
wave: 003
depends_on: [002.1]
---

## Goal
Grill Q4. Any item the source flags `membersOnly` is drawn with an outline and a lock icon wherever a media card or row appears (channel tabs, feed, search, remote playlists, embedded post videos). It stays clickable. If its streams fail, the player says "Members only" plainly instead of only the raw extension error.

## Scope
In: `Thumbnail`/`MediaCard`/`MediaRow` in `Media.kt` (reading `PlayItem.membersOnly`, so no screen needs a change), the player's error block, a strings file.
Not in: post cards (004.1 reuses the helpers from this plan), skeletons (003.3), screens (they already pass `PlayItem`s that carry the flag after 002.1), `UiShots.kt` (004.1).

## Files
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_members.xml` (new)

## Steps
Context (merged before this wave): `PlayItem.membersOnly` (001.2) set from `Item.membersOnly` by `Item.toPlayItem(source)` and from feed rows by `FeedItem.toPlayItem()` (002.1); the shots seed marks feed items `i % 7 == 3` members-only (002.3). Read `AGENTS.md`, `Media.kt` (`Thumbnail` with its badge `Row` at `TopStart`, `BadgeBox`, `BadgeIcon`, `MediaCard`, `MediaRow`), `Theme.kt` (`Scrim`, `OnScrim`, colours), `player/PlayerScreen.kt` (the `n.error?.let { err -> ... }` block over the video), `core/.../player/Controller.kt` (`NowPlaying.item`, `error`). All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

To see it: `sh scripts/shots.sh 'feed-auto'` and `'feed-list'` (seeded members-only feed items).

1. `strings_members.xml` (keys prefixed `members_`): `members_only` = `Members only`, `members_only_player` = `Members only. This video is for channel members, so it may not play without a membership.`
2. `Media.kt`:
   - `internal fun Modifier.membersOnlyOutline(on: Boolean, shape: Shape): Modifier`: when `on`, `border(2.dp, MaterialTheme.colorScheme.tertiary, shape)` (make it `@Composable` or pass the colour in; pick one and document it in a KDoc line). 004.1 reuses it for post cards.
   - `@Composable internal fun MembersOnlyBadge()`: a `BadgeBox` with `BadgeIcon(Icons.Default.Lock, stringResource(Res.string.members_only))`.
   - `Thumbnail` gets `membersOnly: Boolean = false`: applies `membersOnlyOutline(membersOnly, shape)` on its outer `Box` (after `clip`, so the border follows the rounded shape), and puts `MembersOnlyBadge()` first in the existing `TopStart` row (before the source `badge` and the watched check; the row now shows when any of the three is set).
   - `MediaCard` and `MediaRow` pass `membersOnly = item.membersOnly` to `Thumbnail`. No new parameters on `MediaCard`/`MediaRow`/`MediaEntry`: the flag rides on `PlayItem`.
   - Semantics: the card/row's click label stays as is; the lock's content description gives screen readers "Members only".
3. `player/PlayerScreen.kt`: in the error block, when `n.item.membersOnly`, show `members_only_player` (`titleSmall`, white) with a `Lock` icon above, then the raw `err` below in `bodySmall` at 70% alpha, then the existing Retry button. Non-members-only errors are unchanged. Change nothing else in the file.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm :desktop:jvmTest
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/Media.kt ui/src/commonMain/kotlin/player/PlayerScreen.kt
grep -q 'membersOnly = item.membersOnly' ui/src/commonMain/kotlin/Media.kt
grep -q 'fun Modifier.membersOnlyOutline' ui/src/commonMain/kotlin/Media.kt
grep -q 'fun MembersOnlyBadge' ui/src/commonMain/kotlin/Media.kt
grep -q 'members_only_player' ui/src/commonMain/kotlin/player/PlayerScreen.kt
```

## Risks
- `border` after `clip` draws inside the clipped bounds; check the outline is visible on both light and dark themes in the shots (`tertiary` is distinct from the thumbnail's surface fallback).
- History, queue, downloads and local playlists do not store the flag, so an item opened from there shows no lock (grill scope is channel, feed and search).
- Do not touch `loadingSkeletons` or `Components.kt` (003.3) or any screen file (003.1 owns `ChannelScreen.kt`).
