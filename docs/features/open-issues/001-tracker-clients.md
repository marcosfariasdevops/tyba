---
id: 001.7
title: "Trackers (1/4): ADR, client ids from build config, AniList and MyAnimeList clients"
wave: 001
depends_on: []
---

## Goal
Issue #182, first of four plans (it does not close the issue). Lay the shared layer for AniList and MyAnimeList: the decisions as ADR 0097, the OAuth client ids read from build config (never from code), pure mapping from a tracked work to what each tracker stores, and two small HTTP clients (OAuth token exchange, the user's name, title search, writing one list entry). Nothing is wired into the app yet; later plans add login and Settings (002.1), the push (003.1) and the Link action (003.2).

## Scope
In: `sharedLogic/src/commonMain/kotlin/trackers/` (new package `io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers`), a generated `TrackerClientIds` object, tests against Ktor's `MockEngine` (no live calls), ADR 0097, the PRD line.
Not in: storing tokens, any UI, any background job, reading list data back from a tracker (ADR 0072: write-only).

## Files
- `docs/adr/0097-anilist-and-myanimelist-write-only-sync.md` (new)
- `docs/adr/0072-media-graph-service.md`
- `docs/PRD.md`
- `sharedLogic/build.gradle.kts`
- `sharedLogic/src/commonMain/kotlin/trackers/Trackers.kt` (new)
- `sharedLogic/src/commonMain/kotlin/trackers/OAuth.kt` (new)
- `sharedLogic/src/commonMain/kotlin/trackers/AniListClient.kt` (new)
- `sharedLogic/src/commonMain/kotlin/trackers/MalClient.kt` (new)
- `sharedLogic/src/commonTest/kotlin/trackers/TrackerEntryTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/trackers/OAuthTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/trackers/AniListClientTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/trackers/MalClientTest.kt` (new)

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
- `:sharedLogic` uses `explicitApi()`: every declaration needs `public` or `internal`.

### Where things are today (verified)
- ADR 0070 (tracking lists) and ADR 0072 (media graph service) decided: AniList and MyAnimeList are opt-in integrations under Settings › Integrations, OAuth login, links between a tracked work and a tracker id live in the `external_ids` table (`ExternalIds.kt`: `ExternalId(localKey, scheme, id, origin, confirmed, updatedAtMillis)`, `LocalKeys.tracked(source, seriesId) = "tracked|$source|$seriesId"`, schemes `anilist` and `mal`), and the sync is **write-only**: tyba pushes status, score, progress, dates and rewatch count; nothing is read back.
- `Tracking.kt`: `TrackedWork(source, seriesId, type: ContentType, title, url, poster, status: TrackStatus, score: Int? (0-100), progress: Int, total: Int?, ongoing, repeats: Int, startedOn: String? (ISO date), finishedOn: String?, notes, addedAtMillis, updatedAtMillis, tags)`; `enum class TrackStatus { CURRENT, PLANNED, COMPLETED, PAUSED, DROPPED, REPEATING }`.
- `ImportedProgress.kt`: `TrackerRecord(source, seriesId, service, remoteId, libraryId, title, url, status, score: Double, chaptersRead: Double, totalChapters, startedOn, finishedOn, updatedAtMillis)`, written by the Mihon import (#173, ADR 0087) with `service` = `trackerService(syncId)` (`"mal"`, `"anilist"`, ...), its score in the tracker's own scale (MAL 0-10; AniList 0-10 or 0-100; see `trackerScore` in `MihonBackup.kt`).
- `Library.http` is the app's Ktor `HttpClient` (`expectSuccess = true`, through the proxy/tunnel); tests build `HttpClient(MockEngine { ... }) { expectSuccess = true }` as `MullvadApiTest` does. `libs.ktor.client.mock` is already a `commonTest` dependency; kotlinx.serialization JSON is available (`alias(libs.plugins.kotlin.serialization)`).
- `sharedLogic/build.gradle.kts` uses the `tyba.kmp.library` convention; the build runs with the configuration cache on.

### 1. ADR 0097 and docs
Write `docs/adr/0097-anilist-and-myanimelist-write-only-sync.md` (style of ADR 0092; Status accepted, 2026-11-27, Issue #182; builds on 0070, 0072, 0087). Decisions to record (these bind plans 002.1-003.2):
- **Client ids from build config.** Gradle properties or `local.properties` keys `anilist.clientId.desktop`, `anilist.clientId.android`, `mal.clientId.desktop`, `mal.clientId.android` (env `ANILIST_CLIENT_ID_DESKTOP` etc. in CI) are generated into `TrackerClientIds`; a blank id hides that service on that platform. No client secret is ever used (AniList implicit grant; MyAnimeList PKCE).
- **Redirects.** Desktop: loopback `http://localhost:47615/callback` (fixed, as both services want the exact URI registered); Android: `tyba://anilist-auth` and `tyba://mal-auth`. One client per platform because AniList takes one redirect per client.
- **AniList**: implicit grant (`https://anilist.co/api/v2/oauth/authorize?client_id=..&response_type=token`), the token arrives in the redirect's fragment and lasts a year; GraphQL at `https://graphql.anilist.co`; writes with `SaveMediaListEntry` using `scoreRaw` (0-100, so tyba's score needs no conversion).
- **MyAnimeList**: authorization code with PKCE `plain` (the only method MAL supports), token at `https://myanimelist.net/v1/oauth2/token`, refresh token; API v2 `https://api.myanimelist.net/v2`; writes with `PATCH /anime/{id}/my_list_status` or `/manga/{id}/my_list_status` (comics use manga), score 0-10.
- **Status mapping** (ADR 0070): CURRENT/PLANNED/COMPLETED/PAUSED/DROPPED/REPEATING -> AniList CURRENT/PLANNING/COMPLETED/PAUSED/DROPPED/REPEATING; MAL watching|reading, plan_to_watch|plan_to_read, completed, on_hold, dropped, and REPEATING as watching|reading with is_rewatching|is_rereading true.
- **Tokens are device-only** prefs, never in a backup (not even with Secrets) and never synced; each device signs in on its own. A signed-in device pushes changes from every device, since tracked rows sync.
- **Write-only push**: what is sent per linked work (status, score when set, progress, rewatch count, dates when set); only confirmed links are pushed; on the first push of a work the Mihon tracker record (#173) fills what tyba lacks (score, dates) and progress never goes below it; after that, tyba's row alone. The user's display name is the only thing read, to show who is signed in.
- **Linking** is a confirmed search (ADR 0070, 0072): the user taps Link, edits the prefilled title, picks a result.
Add to ADR 0072's Status line: ", detailed by [0097](0097-anilist-and-myanimelist-write-only-sync.md) (AniList and MyAnimeList login and push)". In `docs/PRD.md`, the tracking bullet (it ends "Built to sync with MyAnimeList, AniList and Trakt later ([ADR 0070](adr/0070-tracking-lists.md))."): change that sentence to "Pushed to AniList and MyAnimeList when the user signs in, write-only ([ADR 0097](adr/0097-anilist-and-myanimelist-write-only-sync.md)); Trakt later." Commit.

### 2. Client ids (build config)
In `sharedLogic/build.gradle.kts` register a configuration-cache-safe task `generateTrackerClientIds` (an abstract `@CacheableTask` class with `@get:Input` `MapProperty<String, String>` and an `@get:OutputDirectory`) that writes `trackers/TrackerClientIds.kt` under `layout.buildDirectory.dir("generated/trackerClientIds/kotlin")`, and add that directory to `kotlin.sourceSets.commonMain` (`kotlin.srcDir(task)` so compilation depends on it). Values: for each of the four keys, `providers.gradleProperty(key)` or `providers.environmentVariable(...)` or the key in `local.properties` (read with `providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText` and `java.util.Properties`; missing file -> blank), default `""`. Generated content:
```kotlin
package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

/** OAuth client ids from the build (ADR 0097); blank when this build has none. Generated by :sharedLogic:generateTrackerClientIds. */
public object TrackerClientIds {
    public const val ANILIST_DESKTOP: String = "..."
    public const val ANILIST_ANDROID: String = "..."
    public const val MAL_DESKTOP: String = "..."
    public const val MAL_ANDROID: String = "..."
}
```
Escape the values as Kotlin string literals. Do not commit any id. Check `flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:compileKotlinJvm` (and that it is reused from the configuration cache on a second run). Commit.

### 3. Tests first (red), then the code
`Trackers.kt`:
```kotlin
/** A tracker tyba pushes to (ADR 0097); [scheme] is its external id scheme. */
public enum class TrackerService(public val scheme: String) { ANILIST("anilist"), MAL("mal") }
/** What one tracker list entry holds, as tyba sends it. Null fields are left as the tracker has them. */
public data class TrackerEntry(val status: TrackStatus, val score: Int?, val progress: Int, val repeats: Int, val startedOn: String?, val finishedOn: String?)
/** [work] as a tracker entry; [record], the tracker's own record from a Mihon import, only on the first push: it fills a missing score or date and progress never drops below it. */
public fun trackerEntry(work: TrackedWork, record: TrackerRecord?): TrackerEntry
/** A stable text of [entry] to tell whether it changed since the last push (enum names, not hash codes). */
public fun TrackerEntry.fingerprint(): String
/** A search result to link a work to (ADR 0070: picked by the user). */
public data class TrackerMatch(val id: String, val title: String, val alternative: String?, val year: Int?, val format: String?, val cover: String?, val total: Int?)
```
Record score: `score <= 0` -> none; `<= 10` -> `*10`; else as is; clamp 0-100.
`TrackerEntryTest.kt`: every status maps (via the client mappers below); a null tyba score with a record score 8 (MAL) becomes 80; tyba's own score wins over the record; progress is `max(work.progress, record.chaptersRead.toInt())` with a record, `work.progress` without; dates fall back to the record's; the fingerprint changes when any field changes and is equal for equal entries.

`OAuth.kt`:
```kotlin
/** Fixed redirects (ADR 0097). */
public object TrackerRedirects { public const val DESKTOP: String = "http://localhost:47615/callback"; public const val ANILIST_ANDROID: String = "tyba://anilist-auth"; public const val MAL_ANDROID: String = "tyba://mal-auth"; public const val LOOPBACK_PORT: Int = 47615 }
/** A PKCE verifier (43-128 chars of [A-Za-z0-9-._~], from SecureRandom); MAL takes it as the plain challenge. */
public fun pkceVerifier(): String
public fun aniListAuthorizeUrl(clientId: String): String
public fun malAuthorizeUrl(clientId: String, redirect: String, verifier: String, state: String): String
/** The token in an AniList redirect: the fragment's access_token and expires_in (seconds); null when absent. */
public fun aniListTokenFrom(redirectUrl: String): Pair<String, Long>?
/** The code in a MAL redirect when its state matches [state]; null otherwise (a mismatched state is refused). */
public fun malCodeFrom(redirectUrl: String, state: String): String?
```
`OAuthTest.kt`: URL parameters (decoded with Ktor's `Url`), verifier length and alphabet, fragment parsing (`http://localhost:47615/callback#access_token=abc&token_type=Bearer&expires_in=31536000` and the same with `tyba://anilist-auth#...`), state mismatch -> null, an error redirect (`?error=access_denied`) -> null.

`AniListClient.kt`: `public class AniListClient(private val http: HttpClient, private val endpoint: String = "https://graphql.anilist.co")` with `suspend fun viewerName(token: String): String`, `suspend fun search(query: String, comic: Boolean, token: String?): List<TrackerMatch>` (`Page(perPage: 10) { media(search:, type: ANIME|MANGA) { id title { romaji english } coverImage { medium } format startDate { year } episodes chapters } }`), `suspend fun save(token: String, mediaId: String, entry: TrackerEntry)` (the `SaveMediaListEntry` mutation with `mediaId`, `status`, `scoreRaw` only when set, `progress`, `repeat`, `startedAt`/`completedAt` as `{year, month, day}` only when set), and `internal fun aniListStatus(s: TrackStatus): String`. Requests are POST JSON `{"query": ..., "variables": {...}}` with `Authorization: Bearer <token>`; a GraphQL `errors` array or HTTP 401 throws `TrackerAuthException` (declare it in `Trackers.kt`: `public class TrackerAuthException(message: String) : Exception(message)`), other failures throw as Ktor does.
`AniListClientTest.kt` (MockEngine): the save request is a POST to the endpoint with the bearer header and variables `mediaId` (Int), `status`, `scoreRaw`, `progress`, `repeat`, `startedAt {year,month,day}`; a null score sends no `scoreRaw`; search parses two results; 401 -> `TrackerAuthException`; no request ever asks for `MediaListCollection` or `mediaListEntry` (write-only).

`MalClient.kt`: `public class MalClient(private val http: HttpClient, private val clientId: String, private val api: String = "https://api.myanimelist.net/v2", private val auth: String = "https://myanimelist.net/v1/oauth2")` with `public data class MalTokens(val access: String, val refresh: String, val expiresAtMillis: Long)`, `suspend fun exchange(code: String, verifier: String, redirect: String, now: Long): MalTokens` and `suspend fun refresh(refresh: String, now: Long): MalTokens` (form posts to `$auth/token` with `client_id`, `grant_type`, ...), `suspend fun userName(token: String): String` (`GET /users/@me`), `suspend fun search(query: String, comic: Boolean, token: String?): List<TrackerMatch>` (`GET /anime` or `/manga` with `q`, `limit=10`, `fields=alternative_titles,start_date,num_episodes,num_chapters,media_type`; with no token send `X-MAL-CLIENT-ID`; MAL wants `q` of at least 3 characters: return empty below that), `suspend fun save(token: String, id: String, comic: Boolean, entry: TrackerEntry)` (`PATCH /anime/{id}/my_list_status` or `/manga/{id}/my_list_status`, form fields: `status`, `is_rewatching`|`is_rereading`, `score` (0-10, only when set: `(score / 10.0).roundToInt()`), `num_watched_episodes`|`num_chapters_read`, `num_times_rewatched`|`num_times_reread`, `start_date`/`finish_date` only when set). 401 -> `TrackerAuthException`.
`MalClientTest.kt` (MockEngine): exchange posts the verifier and redirect and computes `expiresAtMillis = now + expires_in * 1000`; refresh; anime vs manga paths and field names for a comic; REPEATING sends watching/reading plus the flag; no score field for a null score; search without a token sends `X-MAL-CLIENT-ID`; a 2-character query makes no request; 401 -> `TrackerAuthException`.
Run the tests red first, then implement until green. Commit after each file pair.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*TrackerEntryTest*' --tests '*OAuthTest*' --tests '*AniListClientTest*' --tests '*MalClientTest*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:compileKotlinJvm :desktopApp:compileKotlin
test -f docs/adr/0097-anilist-and-myanimelist-write-only-sync.md
```

## Risks
- The generator task must not read `local.properties` with plain `File.readText` at configuration time; the configuration cache would then miss changes. Use `providers.fileContents`.
- AniList's `mediaId` is an Int in GraphQL; tyba stores ids as strings in `external_ids`; convert at the edge and refuse a non-numeric id with `IllegalArgumentException`.
- Keep the clients free of `Library`: later plans pass `library.http` in, so the proxy and tunnel apply.
