---
id: 003.1
title: "Trackers (3/4): push linked works to AniList and MyAnimeList, first connect and every change"
wave: 003
depends_on: [001.7, 002.1]
---

## Goal
Issue #182, third of four plans (it does not close the issue; 003.2 does). While a device is signed in to a tracker, push every tracked work that has a confirmed link to it: on first connect all of them (the retroactive feed of ADR 0070), reconciled with the tracker records the Mihon import stored (#173); afterwards each work whose status, score, progress, rewatch count or dates change, from this device or from a synced one. Nothing is read back (ADR 0072, 0097).

## Scope
In: the push pass and its loop, the per-device "last pushed" state, MAL token refresh, auth failures shown in Settings, start-up wiring, tests against `MockEngine` (no live service).
Not in: the Link action (003.2), pulling anything, Trakt.

## Files
- `sharedLogic/src/commonMain/kotlin/trackers/TrackerPush.kt` (new)
- `sharedLogic/src/commonMain/kotlin/library/Startup.kt`
- `sharedLogic/src/commonMain/kotlin/library/ExternalIds.kt`
- `sharedLogic/src/commonTest/kotlin/trackers/TrackerPushTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt`
- `sharedUI/src/commonMain/kotlin/TrackerSettings.kt`
- `sharedUI/src/jvmTest/kotlin/TrackerSettingsTest.kt`
- `sharedUI/src/commonMain/composeResources/values/strings_trackers.xml`
- `sharedUI/src/commonMain/composeResources/values-pt/strings_trackers.xml`
- `sharedUI/src/commonMain/composeResources/values-zh/strings_trackers.xml`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #182` (this plan does not close the issue).
- Before each commit run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it).
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`PrefTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`, with targeted tasks; never the full `check`.
- `:sharedLogic` uses `explicitApi()`.

### What earlier plans left you (read these files first)
- 001.7, `sharedLogic/src/commonMain/kotlin/trackers/`: `TrackerService` (`scheme` `anilist`/`mal`), `TrackerEntry`, `trackerEntry(work, record)`, `TrackerEntry.fingerprint()`, `TrackerAuthException`, `AniListClient(http).save(token, mediaId, entry)`, `MalClient(http, clientId).save(token, id, comic, entry)` and `.refresh(refresh, now)`.
- 002.1: `TrackerAccount(token, refreshToken, expiresAtMillis, userName, clientId, needsLogin)`, `trackerAccountPref(service)` (device-only), `TrackerSettings.kt` (`TrackerRows`), `strings_trackers.xml`.
- Existing: `ExternalIds.kt` `ExternalIdDao` (`observe(localKey)`, `get`, `list()`, `put`, ...), `ExternalId(localKey, scheme, id, origin, confirmed, updatedAtMillis)`, `LocalKeys.tracked(source, seriesId) = "tracked|$source|$seriesId"`; `Tracking.kt` `Library.trackedWorks(): Flow<List<TrackedWork>>`, `db.tracked().list()`; `ImportedProgress.kt` `db.trackerRecords().forWork(source, seriesId)` (`TrackerRecord.service` is `"anilist"`/`"mal"`, equal to the scheme); `Startup.kt` `Library.start(...)` with its private `attempt { }` helper and `launch { runPlaylistSync() }`.

### 1. Tests first (red), `TrackerPushTest.kt`
Use `testLibrary(http = HttpClient(MockEngine { req -> ... }) { expectSuccess = true }, clock = { now })` and record every request (method, URL, body). Seed with `db.tracked().upsert(...)`, `db.externalIds().put(ExternalId(LocalKeys.tracked(s, id), "anilist", "123", ExternalIdOrigin.USER, confirmed = true, ...))`, `library.set(trackerAccountPref(ANILIST), TrackerAccount(...))`. Call `library.pushTrackersOnce(pace = Duration.ZERO)`.
- `firstConnectPushesEveryConfirmedLink`: two confirmed AniList links, one unconfirmed, one unlinked work -> exactly two `SaveMediaListEntry` requests.
- `nothingChangedNothingSent`: a second pass sends nothing.
- `aChangeIsPushedOnce`: change one work's progress (`updatedAtMillis` too) -> one request on the next pass, none on the one after.
- `theFirstPushReconcilesWithTheMihonRecord` / `laterPushesUseTyba'sRowAlone` (name it without the apostrophe): a record with score 8 and 12 chapters read fills a null score (`scoreRaw` 80) and lifts progress to 12 on the first push; after the user sets progress 3, the next push sends 3.
- `comicsGoToTheMangaList` (MAL): a COMIC work PATCHes `/manga/{id}/my_list_status`, a VIDEO work `/anime/{id}/...`; a MUSIC or PODCAST work is never pushed.
- `anExpiringMalTokenIsRefreshedFirst`: `expiresAtMillis` within a day -> one token POST, the new tokens stored, then the PATCH with the new token.
- `anAuthFailureAsksToSignInAgain`: a 401 (after one refresh for MAL) sets `needsLogin = true` on the account and stops that service's pass; other services go on.
- `signingOutForgetsWhatWasPushed`: with the account removed, the pushed state of that service is cleared, so signing in again pushes everything.
- `nothingIsReadBack`: across all tests, every request is a GraphQL mutation (`SaveMediaListEntry` in the body), a `PATCH .../my_list_status` or a MAL token POST.
sharedUI `TrackerSettingsTest.kt`: add `aRevokedSignInAsksToSignInAgain` (an account with `needsLogin = true` reads `trackers_sign_in_again` and offers Connect).

### 2. Code (green)
- `TrackerPush.kt`:
```kotlin
/** What was last sent per work to [service]: LocalKeys.tracked key -> TrackerEntry.fingerprint(). Device-only (ADR 0097). */
public fun trackerPushedPref(service: TrackerService): Pref<Map<String, String>>   // key device.trackers.<scheme>.pushed, JSON, default emptyMap()
/** How one pass went, per service. */
public data class TrackerPushReport(val sent: Map<TrackerService, Int>, val failed: Set<TrackerService>)
/** One pass over every signed-in service: pushes each confirmed link whose entry changed since the last push; [pace] between requests. */
internal suspend fun Library.pushTrackersOnce(pace: Duration = ...): TrackerPushReport
/** Runs [pushTrackersOnce] at start and whenever tracked works, links or accounts change (5 s debounce); after a failed pass retries from 1 min, doubling to 1 h. */
internal suspend fun Library.runTrackerPush()
```
  Per service: no account -> clear its pushed pref if not empty, skip; `needsLogin` -> skip. Links: `db.externalIds().list()` (or the new flow) filtered to `localKey` starting with `"tracked|"`, `scheme == service.scheme`, `confirmed`; join with tracked works by key; types VIDEO and LIVE push as anime, COMIC as manga, others are skipped. Entry: `trackerEntry(work, record = if (key !in pushed) db.trackerRecords().forWork(...).firstOrNull { it.service == service.scheme } else null)`; skip when `pushed[key] == entry.fingerprint()`. MAL: refresh first when `expiresAtMillis - clock() < 1 day` and a refresh token exists. On `TrackerAuthException`: MAL refreshes once and retries; then `needsLogin = true` and stop the service. Any other exception stops that service's pass and marks it failed (the loop retries). Write the pushed pref after each successful request so a crash loses at most one. Pace: AniList 2 s, MyAnimeList 1 s (`delay(pace)` between requests).
  Register `"TrackerPushKt.trackerPushedPref"` in `CoreFamilies` and `TrackerService.entries.map(::trackerPushedPref)` in `AllPrefs` (`PrefRegistry.kt`).
- `ExternalIds.kt`: add `@Query("SELECT * FROM external_ids WHERE localKey LIKE 'tracked|%'") public fun observeTracked(): Flow<List<ExternalId>>` to `ExternalIdDao` (a query only; the schema does not change, so no migration and no new schema JSON).
- `Startup.kt`: in `Library.start`, `launch { runTrackerPush() }` next to `launch { runPlaylistSync() }`.
- `TrackerSettings.kt`: with `needsLogin`, the row reads `trackers_sign_in_again` ("Signed out by %1$s. Connect again to keep sending changes.") and shows Connect; Connect replaces the account on success, which clears `needsLogin`. Add the string in all three locales.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*TrackerPushTest*' --tests '*TrackerLoginTest*' --tests '*PrefTest*' --tests '*ExternalIdsTest*' --tests '*MigrationTest*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*TrackerSettingsTest*' --tests '*StringResourcesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin :androidApp:compileDebugKotlin
```

## Risks
- Room checks queries at compile time (KSP); a typo in `observeTracked` fails the build, not a test.
- AniList rate-limits (about 30-90 requests a minute); a first connect with hundreds of linked works takes minutes at 2 s each, which is fine in the background. A 429 counts as a failed pass and is retried later.
- Two signed-in devices both push the same change; the write is idempotent, so that is harmless.
- `runTrackerPush` must not keep the app busy when nobody is signed in: collect the account prefs and suspend while both are null.
