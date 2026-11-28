---
id: 001.5
title: "Trackers: only an auth error signs out, one failing work does not block the rest, AniList sign-in carries state"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #371 (end the commit message with `Closes #371`). All paths are under `sharedLogic/src/commonMain/kotlin/trackers/`:
1. `AniListClient.call` (about lines 76-97) throws `TrackerAuthException` on any GraphQL `errors`, so `TrackerPush` calls `signInAgain()` (needsLogin) on a removed media id or a rate-limit message.
2. `TrackerPush.pushService` (about lines 66-127) stops the pass at the first non-auth error and the runner retries it forever, so works sorted after it never sync.
3. `pushService` writes a stale local `account` copy back (`refresh()`, `signInAgain()`), which brings back an account the user signed out meanwhile.
4. `pushService` rewrites the whole `pushed` map after every send (O(n²)).
5. `TrackerLogin.begin`/`complete` (about lines 37-75) use AniList's implicit grant with no `state`, so any app can feed a token into the custom-scheme redirect.

## Scope
In scope: the five fixes, their tests, and an ADR 0097 update.
Out of scope: MAL's flow (it already has PKCE and state), the UI (`TrackerSettings.kt` is owned by another plan in this wave), and App Links or loopback on Android.

## Files
- `sharedLogic/src/commonMain/kotlin/trackers/Trackers.kt`
- `sharedLogic/src/commonMain/kotlin/trackers/AniListClient.kt`
- `sharedLogic/src/commonMain/kotlin/trackers/TrackerPush.kt`
- `sharedLogic/src/commonMain/kotlin/trackers/TrackerLogin.kt`
- `sharedLogic/src/commonMain/kotlin/trackers/OAuth.kt`
- `sharedLogic/src/commonMain/kotlin/library/Pref.kt`
- `sharedLogic/src/commonTest/kotlin/trackers/AniListClientTest.kt`
- `sharedLogic/src/commonTest/kotlin/trackers/TrackerPushTest.kt`
- `sharedLogic/src/commonTest/kotlin/trackers/TrackerLoginTest.kt`
- `sharedLogic/src/commonTest/kotlin/trackers/OAuthTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/PrefTest.kt`
- `docs/adr/0097-anilist-and-myanimelist-write-only-sync.md`

## Steps
1. `Trackers.kt`: add `/** A tracker answered with an error that is not about the sign-in; [status] is the HTTP-like status when it gave one. */ public class TrackerApiException(message: String, public val status: Int?) : Exception(message)`.
2. `AniListClient.call`: on non-empty `errors`, throw `TrackerAuthException` only when some error has `status` 401 (AniList puts an integer `status` in each error object) or a message equal to `"Invalid token"` (ignore case). Otherwise throw `TrackerApiException(message, status of the first error)`. On a `ResponseException` that is not 401, throw `TrackerApiException(e.message, e.response.status.value)` (MalClient keeps its own handling, but `pushService` treats a `ResponseException` the same way, see step 4).
3. `Pref.kt`: add `/** Writes [value] only while [p] still holds [expected], in one write transaction; false when it changed meanwhile. */ public suspend fun <T> Library.setIf(p: Pref<T>, expected: T, value: T): Boolean`. Run it in `db.useWriterConnection { it.immediateTransaction { ... } }` (imports `androidx.room.useWriterConnection` and `androidx.room.immediateTransaction`, as `sync/SyncStore.kt` does), reading with `prefValue(p)` and writing with `set(p, value)` inside. It is not a forwarder, so `ArchitectureTest.noFunctionOnlyForwardsToAPublicPref` is not concerned. Add two cases to the existing `sharedLogic/src/commonTest/kotlin/library/PrefTest.kt`: it writes when the value is unchanged and refuses when it changed.
4. `TrackerPush.pushService`:
   - Keep `val stored = account` as the value last read from the pref. `refresh()` and `signInAgain()` write with `setIf(trackerAccountPref(service), stored, new)`, then update `stored`. When `setIf` returns false (signed out or signed in again meanwhile), stop the pass for this service and return `sent to true` without writing anything else.
   - Per-work errors: wrap each work's send in its own try. `TrackerAuthException` keeps today's refresh-and-retry, then sign-in-again path. A `TrackerApiException` with status 429 or >= 500, a `ResponseException` with status 429 or >= 500, or a `java.io.IOException` (network; ktor's IO errors extend it on the JVM) stops the pass with `sent to false` (the runner backs off). Any other `Exception` (a removed media id, a 400) skips that work: it is not recorded as pushed, the pass goes on, and it does not mark the service failed. Rethrow `CancellationException` first, and put `@Suppress("TooGenericExceptionCaught")` with a `why:` on the broad catch (docs/testing.md).
   - Persist `pushed` every `PUSHED_FLUSH_EVERY = 20` sends and once at the end, in a `finally` that writes only when the map changed. This also covers an early return.
5. `OAuth.kt`: `aniListAuthorizeUrl(clientId: String, state: String)` appends `state`. Add `aniListStateFrom(redirectUrl)` or extend `aniListTokenFrom` to return the fragment's `state` (keep the existing function's contract for its other callers and tests, so add a new function).
6. `TrackerLogin`: `begin(ANILIST)` stores `Pending(client, null, state = pkceVerifier())` and passes it to the URL. In `complete`, the AniList branch requires `fragment["state"] == anilist.state`, else it returns `TrackerLoginResult.Failed(TrackerService.ANILIST, "wrong state")` without removing the pending sign-in (the same way MAL treats a wrong state).
7. Tests (MockEngine, as the files do now; no mocking library):
   - `AniListClientTest`: a 200 response with `errors: [{message: "Not Found.", status: 404}]` throws `TrackerApiException`. One with `{message: "Invalid token", status: 400}` or `status: 401` throws `TrackerAuthException`.
   - `TrackerPushTest`: with three linked works where the server answers 404 for the second, the first and third are pushed, the account is not set to `needsLogin`, and the report does not mark AniList failed. A 429 for the first stops the pass and reports failed. When the account pref is cleared while a send is in flight (do it from the MockEngine handler), the pass does not write the account back. Read the existing helpers at the top of the file first.
   - `TrackerLoginTest`/`OAuthTest`: update the AniList redirects to carry the `state` from `begin` (parse it from the returned URL). A redirect with a wrong or missing state fails with "wrong state".
8. ADR 0097: append `## Update (2026-11-28): errors and state`. It says: AniList's authorize URL carries a `state` the redirect must echo; only a 401 or "Invalid token" signs the user out; a work the tracker refuses is skipped and retried on the next change; a 429, a 5xx or a network error stops the pass, which retries with backoff (#371).
9. `./gradlew spotlessApply`, commit with `Closes #371`.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*trackers.AniListClientTest' --tests '*trackers.TrackerPushTest' --tests '*trackers.TrackerLoginTest' --tests '*trackers.OAuthTest' --tests '*library.PrefTest'
```

## Risks
- AniList's implicit grant is Laravel Passport's, which returns `state` in the fragment when the request carries one. This cannot be verified offline. Put "sign in to AniList on Android and on desktop" on the manual test list in your PR body.
- `ResponseException` only appears when the client has `expectSuccess = true`. Check how `Library.http` is built in tests (`testLibrary`) so the 429 test exercises the real path.
- The desktop loopback flow (`LoopbackRedirect` -> `complete`) also goes through the state check; `LoopbackRedirectTest` must not depend on a state-less AniList URL (run it if it does).
