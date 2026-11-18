---
id: 002.2
title: Subscribe dialog - pick groups (multi-select) and create one inline
wave: 002
depends_on: []
---

## Goal
Grill Q5. Every subscribe entry point (the channel page's Subscribe button and Browse's "Subscribe to <name>" item action) opens one dialog: the existing groups as checkboxes, a "New group" inline field that adds and ticks a group, and Subscribe. Subscribing with nothing ticked is allowed. The new subscription lands in the ticked groups before its uploads are fetched.

## Scope
In: a group-aware `Library.subscribe` overload in a new core file, the dialog, wiring both entry points, tests.
Not in: `Browse.kt` (002.1 edits it this wave; do not touch it), the groups screen and editor, the rest of the channel page (003.1 rewrites `ChannelScreen.kt` next wave and keeps this wiring). Groups with `allChannels = true` already include every subscription: they are listed checked and disabled, with the `groups_all_channels` text, and are not written to.

## Files
- `core/src/commonMain/kotlin/library/Subscribe.kt` (new)
- `core/src/commonTest/kotlin/library/SubscribeTest.kt` (new)
- `ui/src/commonMain/kotlin/SubscribeDialog.kt` (new)
- `ui/src/commonMain/composeResources/values/strings_subscribe.xml` (new)
- `ui/src/commonMain/kotlin/ChannelScreen.kt`
- `ui/src/commonMain/kotlin/BrowseScreen.kt`

## Steps
Context: read `AGENTS.md`, `core/.../library/Browse.kt` (`subscribe`: creates the row, then fetches uploads), `Groups.kt` (`createGroup`, `cleanName` rules: trimmed, not blank, unique ignoring case), `GroupDao.kt` (`observe`, `addMembers`, `nameTaken`), `Entities.kt` (`Group`, `GroupMember`, `Subscription`), `GroupsTest.kt` and `BrowseTest.kt` (test setup), `ui/.../ChannelScreen.kt` (the header's `FilledTonalButton` calling `library.subscribe`), `BrowseScreen.kt` (the `ItemAction` that subscribes, then `notices.show(browse_subscribed)`), `Components.kt` (`ConfirmDialog` for dialog styling, `Spacing`), `SaveToPlaylistDialog.kt` (closest existing pick-and-create dialog: copy its layout, not its code paths), `strings_groups.xml`. All text from compose resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Subscribe.kt`:
   ```kotlin
   /** Subscribes into [groupIds] (only groups with allChannels = false are written) and creates [newGroups] first, ticking them. The subscription row and memberships exist before the uploads fetch starts. Returns the ids of the created groups. */
   public suspend fun Library.subscribe(source: String, creator: CreatorRef, groupIds: Set<Long>, newGroups: List<String> = emptyList()): List<Long>
   ```
   Order: create each name in `newGroups` with `createGroup(name)` (its validation throws `IllegalArgumentException` for blank or taken names: let it propagate before anything else is written); insert the `Subscription` row exactly as `subscribe(source, creator)` does when missing (`db.subscriptions().get` ?: `upsert(Subscription(source, creator.id, creator.name, avatar = creator.avatar, addedAtMillis = clock()))`); `db.groups().addMembers(...)` for the ticked ids plus the created ids, skipping `allChannels` groups; then call the existing two-argument `subscribe(source, creator)` (it finds the row and fetches uploads). Return the created ids.
2. `SubscribeTest.kt` (install a `test.ext` with an `uploads` bundle like `BrowseTest`):
   - ticked groups get the member; an `allChannels` group gets no row; no groups ticked leaves no memberships and the subscription exists.
   - `newGroups = listOf("Fresh")` creates the group and the member is in it; a taken name (`"retro"` when `"Retro"` exists) throws and creates no subscription.
   - feed items from `uploads` are present after the call (the fetch still happens).
3. `strings_subscribe.xml` (keys prefixed `subscribe_`): `subscribe_title` = `Subscribe to %1$s`, `subscribe_groups` = `Add to groups`, `subscribe_no_groups` = `No groups yet. Create one below, or subscribe without one.`, `subscribe_new_group` = `New group`, `subscribe_add` = `Add`, `subscribe_name_taken` = `A group with this name exists`, `subscribe_confirm` = `Subscribe`, `subscribe_cancel` = `Cancel`.
4. `SubscribeDialog.kt`:
   ```kotlin
   @Composable
   internal fun SubscribeDialog(library: Library, source: String, creator: CreatorRef, onDismiss: () -> Unit, onSubscribed: () -> Unit = {})
   ```
   An `AlertDialog`: title `subscribe_title`; body: `subscribe_groups` label, then a scrollable column (`heightIn(max = 320.dp)`) with one row per group from `library.db.groups().observe()` (in `position` order): `Checkbox` + name, the whole row toggles; `allChannels` groups checked, disabled, with `groups_all_channels` as supporting text; `subscribe_no_groups` when there are none. Below, a row with an `OutlinedTextField` (placeholder `subscribe_new_group`, single line, IME action Done = Add) and a `TextButton(subscribe_add)`, enabled when the trimmed name is non-blank and not equal (ignoring case) to an existing or pending name; otherwise `subscribe_name_taken` as the field's supporting text when it is a duplicate. Add appends the name to a pending list shown as checked rows above the field (unticking removes it) and clears the field; nothing is written yet. Confirm `subscribe_confirm` runs `library.subscribe(source, creator, ticked, pending)` in the screen's scope, then `onSubscribed()` and `onDismiss()`; Cancel only dismisses (no stray groups).
5. `ChannelScreen.kt`: the header's Subscribe button opens `SubscribeDialog(library, route.source, CreatorRef(route.creatorId, name, c?.avatar ?: route.avatar), ...)` (a `var subscribing by remember { mutableStateOf(false) }`) instead of calling `library.subscribe` directly. Change nothing else in the file.
6. `BrowseScreen.kt`: the subscribe `ItemAction` opens the same dialog for `(source, creator)` (hoist a `var subscribeTo by remember { mutableStateOf<Pair<String, CreatorRef>?>(null) }`, render the dialog once outside the grid); `onSubscribed` shows the existing `browse_subscribed` notice.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*SubscribeTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'SubscribeDialog(' ui/src/commonMain/kotlin/ChannelScreen.kt
grep -q 'SubscribeDialog(' ui/src/commonMain/kotlin/BrowseScreen.kt
! grep -n 'library.subscribe(' ui/src/commonMain/kotlin/ChannelScreen.kt ui/src/commonMain/kotlin/BrowseScreen.kt
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/SubscribeDialog.kt
```

## Risks
- Kotlin overload resolution: the new `subscribe` has a required third parameter, so two-argument calls (feed imports, tests) still bind to the original in `Browse.kt`.
- `createGroup` runs its own transaction; the subscription insert happens after it, so a taken name aborts before any subscription is written (tested).
- 003.1 rewrites `ChannelScreen.kt` in the next wave and must keep `SubscribeDialog` as the only subscribe path there.
