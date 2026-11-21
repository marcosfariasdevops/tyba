---
id: 003.2
title: UI - subscription list, set groups, unsubscribe, add RSS by URL
wave: 003
depends_on: [002.1, 002.2, 002.5, 002.6]
---

## Goal
The Library > Subscriptions tab: every subscription with its source and groups, a "groups" dialog, unsubscribe with confirm, and, since #64, no add button: "Add podcast or RSS feed" by URL lives in Settings > Data > Subscriptions (grill §2, §7).

## Scope
In: `SubscriptionsPane.kt` (replace the 002.6 stub, same signature) and its strings file.
Not in: subscribing to extension creators (waits for Browse, grill §7), thumbnails/avatars (no image loader yet), UI tests (PRD).

## Files
- `ui/src/commonMain/kotlin/SubscriptionsPane.kt`
- `ui/src/commonMain/composeResources/values/strings_subscriptions.xml`

## Steps
Context: `:ui` package `io.gitlab.marcosfariasdev.tyba.ui`, flat files; Material 3; every user-visible string in `strings_subscriptions.xml` (`<resources><string name="subs_…">…</string></resources>`, use `stringResource(Res.string.x, args)` with `%1$s`/`%1$d` for arguments; `import io.gitlab.marcosfariasdev.tyba.ui.resources.*`). Core APIs (`io.gitlab.marcosfariasdev.tyba.core.library` unless noted): `library.db.subscriptions().observe(): Flow<List<Subscription>>`, `db.subscriptions().delete(source, creatorId)`, `db.groups().observe()`, `Library.groupsBySubscription(): Flow<Map<SubKey, List<Group>>>`, `Library.setGroupsOf(key, groupIds)`, `Library.addRssFeed(url): Subscription` (throws on bad URL / not a feed / network), `RSS_SOURCE`, `Subscription.key`; `library.db.extensions().observeInstalled(): Flow<List<InstalledExtension>>`. Use `collectAsState(emptyList())` and `rememberCoroutineScope()`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. Layout: `Box(fillMaxSize)` with a `LazyColumn` of rows. Empty state text when there are no subscriptions, with an action that opens Settings > Data (add a feed and import live there).
2. Row (`ListItem`): headline = name; supporting = source label + groups line. Source label: `rss` -> "Podcast / RSS"; an installed extension -> its `name`; otherwise "<source> · no extension installed" (grill §4). Groups line: "Groups: A, B" or nothing. Trailing: an overflow `IconButton` (`Icons.Default.MoreVert`) with a `DropdownMenu`: "Groups…", "Unsubscribe".
3. "Groups…" -> `AlertDialog` with a checkbox per group (all groups in order) preselected from the current membership; Save -> `setGroupsOf(key, selectedIds)`. When there are no groups, the dialog says to create one in the Groups tab.
4. "Unsubscribe" -> confirm `AlertDialog` naming the channel -> `db.subscriptions().delete(...)` (cascades its feed items and memberships).
5. Add feed dialog (now in `DataSettings.kt`, opened by an action row next to the OPML import): `OutlinedTextField` (URL keyboard, single line), Add button disabled while blank or busy, a `CircularProgressIndicator` while `addRssFeed` runs, the exception message (prefixed by a localized "Could not add feed:") on failure; close on success.
6. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/SubscriptionsPane.kt
```

## Risks
- Sibling wave-3 plans also add strings: prefix every key with `subs_` to avoid duplicate resource names across files (a duplicate fails the build only after merge).
- Do not edit `LibraryScreen.kt`, `App.kt` or `strings.xml`.
