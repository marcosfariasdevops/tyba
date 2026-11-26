---
id: 001.4
title: Subscriptions - a Media links filter chip
wave: 001
depends_on: []
---

## Goal
Grill Q3: the Subscriptions screen's filter bar gets a "Media links" chip; while it is on, the list shows only media-link rows (`SubscriptionRow.Linked`), hiding standalone subscriptions. Off again shows everything. It combines with the group and category chips (AND).

## Scope
In: `SubscriptionsScreen.kt` (filter bar and the rows it lists), a test.
Not in: `FeedFilter`/`LibraryScopeState` persistence (the chip is screen-local, like the device chips in History), the Feed's filters, core `subscriptionRows`.

## Files
- `ui/src/commonMain/kotlin/SubscriptionsScreen.kt`
- `ui/src/jvmTest/kotlin/SubscriptionsLinkFilterTest.kt` (new)

## Steps
Context: read `AGENTS.md` and `docs/features/comic-polish/grill.md`. Package `io.gitlab.marcosfariasdev.tyba.ui` (ui) / `io.gitlab.marcosfariasdev.tyba.core.library` (core), Material 3, explicit API mode in core. Comments follow the repo style (`// why:` lines, KDoc on non-obvious internals). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step. Do not touch files owned by the other plans of this batch (listed under Risks).

Reading list: `SubscriptionsScreen.kt` (~lines 118-230: `scopeState`, `rows = subscriptionRows(shown, links, unfiltered = ...)`, the `AppBar(filters = { OverflowChipRow(...) })` block), `OverflowChipRow.kt` (`ChipSegment`, `RowChip`), `Components.kt` `groupSegment` and `Categories.kt` `categorySegment` (how segments are built), core `MediaLinks.kt` (`SubscriptionRow.Single`/`Linked`, `subscriptionRows`), `MediaLinkUiTest.kt` (how tests seed subscriptions and media links: `db.subscriptions().insertIgnore`, `library.newMediaLink(a.asMember(), b.asMember())`, `awaitTag`).

1. `var linksOnly by rememberSaveable { mutableStateOf(false) }`.
2. Visible rows: `val visible = if (linksOnly) rows?.filterIsInstance<SubscriptionRow.Linked>() else rows`; use `visible` for the grid items, the empty states and `latestRows`. When `linksOnly` yields nothing, show the existing `subs_group_empty` empty state (or the group-empty one already used); no new string.
3. Filter bar: show the `OverflowChipRow` also when there are media links (`!links?.links.isNullOrEmpty()`), with a first segment `ChipSegment(listOf(RowChip("links", linksOnly, pinned = true) { FilterChip(linksOnly, { linksOnly = !linksOnly }, { Text(stringResource(Res.string.groups_media_links)) }, Modifier.testTag("subs-filter-links")) }), divider = true)` before the group and category segments. Reuse `groups_media_links` ("Media links", already translated); add no string. If there are no links and `linksOnly` is on, reset it to false.
4. Tag the rows so the test can count them: `Modifier.testTag("subs-row-single")` on the `Single` row's Box and `"subs-row-linked"` on the `Linked` row's Box (only if no tag exists already; check `MediaLinkUiTest` for tags it relies on and keep them).
5. `SubscriptionsLinkFilterTest.kt` (`runDesktopComposeUiTest(1000, 800)`, `TestHost(library, shell = testShell())` if the screen needs a shell, see `MediaLinkUiTest`): three subscriptions, two of them in one media link. Render `SubscriptionsScreen(library, {}, {})`; wait for one `subs-row-linked` and one `subs-row-single`; click `subs-filter-links`; wait until `subs-row-single` count is 0 and `subs-row-linked` is 1; click again; the single row is back. A second test: with no media link the chip does not exist.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*SubscriptionsLinkFilterTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*MediaLinkUiTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm
```

## Risks
- `subscriptionRows(..., unfiltered = shown.size == subs.size)` adds links with no followed member only when unfiltered; keep that call unchanged and filter after it.
- Do not edit `OverflowChipRow.kt`, `Components.kt`, `LibraryScopeState.kt`, `RefreshBox.kt` (001.2), `Media.kt` or core files.
