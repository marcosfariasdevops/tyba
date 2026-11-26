---
id: 001.1
title: Comic item menu - reading actions only
wave: 001
depends_on: []
---

## Goal
Grill Q1: the item menu (right click, long press and the overflow button) on a comic chapter offers reading actions only: open (the tap), mark read / unread, download (one, no audio only), save to playlist, open in browser (share/copy link) and the link to the series/creator in the header. No Play next, no Add to queue, no Like / Dislike, no Watch later, no audio-only download. Video, live, podcast and music items keep today's menu exactly.

## Scope
In: the pure rule `itemActions` in core, the menu's labels and header art for a comic in `Media.kt`, new strings, tests.
Not in: the player context (`ItemContext.Player`) and the player action row; series cards (`ItemKind.SERIES`, already only Open in browser); skeletons and portrait art (002.1); the reader.

## Files
- `core/src/commonMain/kotlin/library/ItemActions.kt`
- `core/src/commonTest/kotlin/library/ItemActionsTest.kt`
- `ui/src/commonMain/kotlin/Media.kt` (only `offerLook`, `ItemMenuBody`, `rememberItemPerform` callers if needed)
- `ui/src/commonMain/composeResources/values/strings_comic_menu.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_comic_menu.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_comic_menu.xml` (new)
- `ui/src/jvmTest/kotlin/ItemMenuTest.kt`

## Steps
Context: read `AGENTS.md` and `docs/features/comic-polish/grill.md`. Package `io.gitlab.marcosfariasdev.tyba.ui` (ui) / `io.gitlab.marcosfariasdev.tyba.core.library` (core), Material 3, explicit API mode in core. Comments follow the repo style (`// why:` lines, KDoc on non-obvious internals). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not touch files owned by the other plans of this batch (listed under Risks).

Reading list: `core/.../library/ItemActions.kt` (`itemActions`, the `ItemContext.Menu` branch), `core/.../library/ItemTraits.kt` (`ContentType.paged`: true only for `COMIC`), `ItemActionsTest.kt` (`menuOffersEverythingInOrder`, `aComicChapterOffersOneDownloadWithoutAudioOnly`, `anUnavailableChapterOffersOnlyWhatWorksOnItsPage`), `ui/.../Media.kt` (`offerLook` ~line 380, `ItemMenu` ~419, `ItemMenuBody` ~449, `VoteAndDownload`, `QuickAction`), `ItemMenuTest.kt`.

1. Core rule (`itemActions`, `ItemContext.Menu` branch, non-series): when `item.type.paged`:
   - builtins: drop `BuiltinPlaylist.LIKED`, `DISLIKED` and `WATCH_LATER` (add none of them);
   - never add `ItemAction.PlayNext` or `ItemAction.Queue`, whatever `context.queue` says;
   - keep `HideChannel`, `SaveToPlaylist`, `Watched`, the single `Download` (the audio-only one is already skipped for paged) and `OpenInBrowser`.
   Add a `// why:` line citing grill Q1 (a chapter is read, not played: no queue, votes or watch later). Leave the `ItemContext.Player` branch untouched.
2. `ItemActionsTest.kt`:
   - new `aComicChapterOffersReadingActionsOnly`: `itemActions(item(ContentType.COMIC), menu, ItemState(canHide = true, downloadKnown = true))` equals `[HideChannel, SaveToPlaylist, Watched(false), Download(AVAILABLE), OpenInBrowser]`;
   - new `aComicChapterHasNoQueueEvenWhenTheMenuAllowsIt`: no `PlayNext`/`Queue`/`Builtin` in the list for `ItemContext.Menu(queue = true)`;
   - update `anUnavailableChapterOffersOnlyWhatWorksOnItsPage` to `[HideChannel, SaveToPlaylist, OpenInBrowser]`;
   - `menuOffersEverythingInOrder` (a video) must still pass unchanged.
3. Strings, new file `strings_comic_menu.xml` in `values`, `values-pt`, `values-zh`: `item_mark_read` = "Mark as read" / "Marcar como lido" / "标记为已读"; `item_mark_unread` = "Mark as unread" / "Marcar como não lido" / "标记为未读".
4. `Media.kt`:
   - `offerLook` gets the item type (e.g. `offerLook(a: ItemOffer, paged: Boolean = false)`); for `ItemOffer.Watched` with `paged` it returns `item_mark_read` / `item_mark_unread` with the same icons. Update its callers in `ItemMenuBody` (pass `item.type.paged`); other callers (player action row) keep the default.
   - `ItemMenuBody` header art: for a paged item draw the 2:3 portrait box (`Modifier.size(36.dp, 54.dp)`, i.e. `PORTRAIT_ASPECT` at the same 54dp height) instead of 96x54.
   - The quick row, `VoteAndDownload` and rows need no other change: they draw only what core offers (with no votes and one download, `VoteAndDownload` shows a plain Download button).
5. `ItemMenuTest.kt`: add `aComicMenuOffersNoQueueNorVotes`: `PlayItem("test", "c", ContentType.COMIC, "Ch 1", "https://x/c", creatorName = "Manga")` in `ItemMenu(true, {}, item)`; assert no node with content description `playlists_like`/`playlists_dislike` and no node with text `item_menu_queue`/`item_menu_play_next`/`item_menu_later`; assert a node with text `item_mark_read` exists (use `onAllNodesWithText(...).assertCountEquals(0)` / `onNodeWithText(...).assertExists()`). Keep `likeToggleFlipsWhenClicked` passing (video).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ItemActionsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*ItemMenuTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :core:compileAndroidMain
grep -q 'item_mark_read' ui/src/commonMain/composeResources/values-pt/strings_comic_menu.xml
grep -q 'item_mark_read' ui/src/commonMain/composeResources/values-zh/strings_comic_menu.xml
```

## Risks
- Watch later is dropped for comics because grill Q1's list of kept actions does not include it; if review disagrees, it is one line in the rule.
- Other callers of `itemActions` (`offered`, `offeredNow`, the player row) must not change for non-paged types: run the whole `ItemActionsTest`.
- Do not edit `loadingSkeletons`, `SkeletonCard`, `MediaRow`'s thumbnail or `MediaEntry` in `Media.kt` (002.1 owns them); do not edit `Components.kt`, `RefreshBox.kt`, `ComicVolumes.kt` or `SubscriptionsScreen.kt`.
- feat/202-deepening-6 refactors ui actions onto an action runner: keep the `Media.kt` diff small and local.
