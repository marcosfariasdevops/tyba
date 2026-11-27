---
id: 003.2
title: "Trackers (4/4): Link to AniList / MyAnimeList on the series page"
wave: 003
depends_on: [001.7, 002.1]
---

## Goal
Issue #182, last of four plans: this one closes it. Works that did not come from a Mihon backup have no tracker id. On the series page of a tracked work, a "Link to AniList" / "Link to MyAnimeList" action (one per signed-in service) opens a dialog that searches the tracker by the work's title, which the user can edit before anything is sent; the user picks a result and confirms; the link is stored as a confirmed external id and the push (003.1) sends the work. Never automatic (ADR 0070, 0072). A linked work shows its link and can be changed or unlinked.

## Scope
In: search and link helpers in sharedLogic, the dialog, the series page action, strings, tests with `MockEngine` and Compose UI tests.
Not in: the push itself (003.1, a sibling in this wave), linking from Library cards, Trakt, automatic suggestions.

## Files
- `sharedLogic/src/commonMain/kotlin/trackers/TrackerLink.kt` (new)
- `sharedLogic/src/commonTest/kotlin/trackers/TrackerLinkTest.kt` (new)
- `sharedUI/src/commonMain/kotlin/TrackerLinkDialog.kt` (new)
- `sharedUI/src/commonMain/kotlin/SeriesScreen.kt`
- `sharedUI/src/jvmTest/kotlin/TrackerLinkDialogTest.kt` (new)
- `sharedUI/src/commonMain/composeResources/values/strings_tracker_link.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-pt/strings_tracker_link.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-zh/strings_tracker_link.xml` (new)

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #182`, except the last commit of this plan, which ends with `Closes #182`.
- Before each commit run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it).
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`PrefTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`, with targeted tasks; never the full `check`.
- `:sharedLogic` uses `explicitApi()`.
- Do not touch `TrackerSettings.kt`, `strings_trackers.xml`, `Startup.kt`, `ExternalIds.kt` or `PrefRegistry.kt`: the sibling plan 003.1 edits them in this wave.

### What earlier plans left you (read these files first)
- 001.7: `TrackerService` (`scheme`), `TrackerMatch(id, title, alternative, year, format, cover, total)`, `AniListClient(http).search(query, comic, token)`, `MalClient(http, clientId).search(query, comic, token)` (empty below 3 characters), `TrackerAuthException`.
- 002.1: `trackerAccountPref(service)` -> `TrackerAccount(token, ..., userName, clientId, needsLogin)`.
- Existing (verified): `ExternalIds.kt` `Library.externalIds(localKey): Flow<List<ExternalId>>`, `Library.setExternalId(localKey, scheme, id)` (stores origin USER, confirmed), `Library.removeExternalId(localKey, scheme)`, `LocalKeys.tracked(source, seriesId)`. `SeriesScreen.kt`: `val tracked by remember(route) { library.trackedWork(route.source, route.seriesId) }.collectAsState(null)`; the top bar's `OverflowAction { close -> ... OverflowItem(stringResource(Res.string.media_link_menu), Icons.Default.Link) { close(); linking = true } }` (around line 236) and `if (linking) { ... AddToMediaLinkPicker(...) }` (around line 321) show the pattern for an overflow item that opens a dialog. Dialogs in the app use Material 3 `AlertDialog` or the full-screen pattern of `MediaLinkPicker.kt`/`SaveToPlaylistDialog.kt` on compact widths; follow `SaveToPlaylistDialog.kt` (M3 adaptive: a dialog from medium, full screen on compact).

### 1. Tests first (red)
`TrackerLinkTest.kt` (`testLibrary(http = MockEngine ...)`):
- `searchUsesTheSignedInAccount`: with an AniList account, `searchTracker(ANILIST, "Moon Saga", comic = true)` sends one GraphQL search with type MANGA and the bearer token and returns the parsed matches; with no account it throws `IllegalStateException` (the UI only offers signed-in services).
- `malSearchSendsTheClientIdWhenNeeded`: with a MAL account, the request carries the bearer token; type VIDEO searches `/anime`.
- `linkingStoresAConfirmedUserId`: `linkTracker(work, MAL, "42")` stores `ExternalId(LocalKeys.tracked(...), "mal", "42", USER, confirmed = true, ...)`; `unlinkTracker` removes it; `trackerLinks(source, seriesId)` emits `{MAL: "42"}` then `{}`.
`TrackerLinkDialogTest.kt` (`runComposeUiTest`, `TestHost(library)`; a library whose MockEngine answers the search):
- the query field starts with the work's title and **no request is made before Search is tapped**;
- editing the query and tapping Search (tag `tracker-search`) sends the edited text;
- tapping a result, then Link (tag `tracker-link-confirm`), stores the external id and closes the dialog;
- a linked work's dialog shows the current link and an Unlink action that removes it.

### 2. sharedLogic (green), `TrackerLink.kt`
```kotlin
/** Searches [service] for [query] (ADR 0072: only when the user asks, with the text they confirmed); [comic] picks manga over anime. */
public suspend fun Library.searchTracker(service: TrackerService, query: String, comic: Boolean): List<TrackerMatch>
/** Links [work] to [id] on [service], as the user's confirmed choice; the push (ADR 0097) sends it. */
public suspend fun Library.linkTracker(work: TrackedWork, service: TrackerService, id: String)
public suspend fun Library.unlinkTracker(work: TrackedWork, service: TrackerService)
/** The tracker ids [source]/[seriesId] is linked to, by service. */
public fun Library.trackerLinks(source: String, seriesId: String): Flow<Map<TrackerService, String>>
```
Use `prefValue(trackerAccountPref(service))` for the token and the MAL `clientId`; `library.http` for the clients. `comic` is `work.type == ContentType.COMIC`.

### 3. sharedUI
- `TrackerLinkDialog.kt`: `@Composable internal fun TrackerLinkDialog(library: Library, work: TrackedWork, service: TrackerService, onDismiss: () -> Unit)`: a query `OutlinedTextField` prefilled with `work.title`, a Search button (tag `tracker-search`; disabled for MAL below 3 characters with a hint), a `LoadingIndicator` while searching, results as `ListItem`s (cover with Coil as other rows do, title, alternative title, year · format · total), a selected result, and Link (tag `tracker-link-confirm`) / Cancel; when already linked, a line "Linked to <id>" with Unlink. Errors read `tracker_link_failed`. Nothing is sent until Search.
- `SeriesScreen.kt`: when `tracked != null` and its type is VIDEO, LIVE or COMIC, for each service with a stored account (`rememberPref(library, trackerAccountPref(s)).value != null`), an `OverflowItem` "Link to AniList" / "Link to MyAnimeList" (or "AniList link" / "MyAnimeList link" when already linked, from `trackerLinks`), icon `Icons.Default.Link`, opening `TrackerLinkDialog`.
- Strings, new file `strings_tracker_link.xml` (three locales): `tracker_link_anilist` "Link to AniList", `tracker_link_mal` "Link to MyAnimeList", `tracker_linked_anilist` "AniList link", `tracker_linked_mal` "MyAnimeList link", `tracker_link_title` "Find on %1$s", `tracker_link_query` "Title", `tracker_link_search` "Search", `tracker_link_min` "Type at least 3 characters", `tracker_link_none` "No results", `tracker_link_confirm` "Link", `tracker_link_current` "Linked to %1$s", `tracker_unlink` "Unlink", `tracker_link_failed` "Search failed. Check the connection and try again.", `tracker_link_privacy` "Only the title you search for is sent." Translate to Brazilian Portuguese and Simplified Chinese.

### 4. Close the issue
The last commit of this plan ends with `Closes #182`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*TrackerLinkTest*' --tests '*ExternalIdsTest*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*TrackerLinkDialogTest*' --tests '*StringResourcesTest*' --tests '*TrackingTagsTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin :androidApp:compileDebugKotlin
```

## Risks
- The sibling 003.1 lands in the same wave; this plan must not depend on its code (the push picks up new links by itself once both are merged).
- MAL search titles are often in romaji; the editable query is the user's tool for that, do not add fuzzy matching.
- Cover images go through Coil and the app's network; the data saver may block them, which is fine (show a placeholder).
