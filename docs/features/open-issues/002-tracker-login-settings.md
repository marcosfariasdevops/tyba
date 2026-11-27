---
id: 002.1
title: "Trackers (2/4): sign in to AniList and MyAnimeList, Settings › Integrations"
wave: 002
depends_on: [001.7]
---

## Goal
Issue #182, second of four plans (it does not close the issue). The user connects and disconnects AniList and MyAnimeList in Settings › Integrations. Desktop: the browser opens the service's page and comes back to a loopback `http://localhost:47615/callback`; Android: the browser comes back through `tyba://anilist-auth` / `tyba://mal-auth`. The token and the user's display name are stored per device and never leave it. A service whose client id is blank in this build shows as not available. Pushing (003.1) and linking (003.2) come next.

## Scope
In: the account prefs, the login state machine, the loopback receiver, the Library hook, the Settings section and rows, the app wiring (desktop `Main.kt`, Android `MainActivity` and manifest), strings, tests with Ktor's `MockEngine` and a local socket (no live service, no client id needed).
Not in: pushing, linking, token refresh during use (003.1), any change to the clients from 001.7 beyond bug fixes.

## Files
- `sharedLogic/src/commonMain/kotlin/trackers/TrackerAccounts.kt` (new)
- `sharedLogic/src/commonMain/kotlin/trackers/TrackerLogin.kt` (new)
- `sharedLogic/src/commonMain/kotlin/trackers/LoopbackRedirect.kt` (new)
- `sharedLogic/src/commonMain/kotlin/library/Library.kt`
- `sharedLogic/src/commonTest/kotlin/trackers/TrackerLoginTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/trackers/LoopbackRedirectTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt`
- `sharedLogic/src/commonTest/kotlin/library/PrefTest.kt`
- `sharedUI/src/commonMain/kotlin/TrackerSettings.kt` (new)
- `sharedUI/src/commonMain/kotlin/IntegrationsSettings.kt`
- `sharedUI/src/commonMain/kotlin/SettingsScreen.kt`
- `sharedUI/src/commonMain/kotlin/SettingsCatalogue.kt`
- `sharedUI/src/commonMain/kotlin/App.kt`
- `sharedUI/src/jvmTest/kotlin/TrackerSettingsTest.kt` (new)
- `sharedUI/src/jvmTest/kotlin/SettingsGroupsTest.kt` (only if its expectations count Integrations sections)
- `sharedUI/src/jvmTest/kotlin/SettingsListDetailTest.kt` (same)
- `sharedUI/src/commonMain/composeResources/values/strings_trackers.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-pt/strings_trackers.xml` (new)
- `sharedUI/src/commonMain/composeResources/values-zh/strings_trackers.xml` (new)
- `desktopApp/src/main/kotlin/Main.kt`
- `androidApp/src/main/kotlin/MainActivity.kt`
- `androidApp/src/main/AndroidManifest.xml`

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

### What 001.7 left you (read these files first)
`sharedLogic/src/commonMain/kotlin/trackers/`: `TrackerService { ANILIST("anilist"), MAL("mal") }`, `TrackerAuthException`, `TrackerRedirects` (`DESKTOP = "http://localhost:47615/callback"`, `ANILIST_ANDROID`, `MAL_ANDROID`, `LOOPBACK_PORT = 47615`), `pkceVerifier()`, `aniListAuthorizeUrl(clientId)`, `malAuthorizeUrl(clientId, redirect, verifier, state)`, `aniListTokenFrom(url)`, `malCodeFrom(url, state)`, `AniListClient(http).viewerName(token)`, `MalClient(http, clientId).exchange(code, verifier, redirect, now)` -> `MalTokens`, `.userName(token)`, and the generated `TrackerClientIds` (`ANILIST_DESKTOP`, `ANILIST_ANDROID`, `MAL_DESKTOP`, `MAL_ANDROID`; blank when not configured). ADR 0097 has the decisions. If a name differs, use what is there.

### Other code you touch (verified)
- `Pref.kt`: `Pref(key, scope, default, encode, decode)`, `PrefScope.DEVICE` keys start with `device.` and are never exported or synced. JSON prefs follow `TunnelProviderPref` in `network/TunnelProviders.kt` (a `lenientJson` encode/decode; reuse it if visible, else a local `Json { ignoreUnknownKeys = true }`).
- `PrefRegistry.kt` (commonTest): `CoreFamilies` (`"<File>Kt.<function>"`) and `AllPrefs` (e.g. `IntegrationSwitch.entries.map { it.pref }`); `PrefTest.everyPrefRoundTrips` round-trips `samplePref(p)` for each; if it needs a sample value for the new type, add it next to the other samples.
- `Library.kt`: `public class Library(...)` with lazies like `public val branding: BrandingCache by lazy { BrandingCache(this) }`.
- `SettingsScreen.kt`: `internal enum class SettingsSection(val category: SettingsCategory, val title: StringResource)` with `SPONSORBLOCK, DEARROW, RYD` under `SettingsCategory.INTEGRATIONS`.
- `IntegrationsSettings.kt`: `internal fun IntegrationsSettings(library: Library, shown: SettingsSection?)` draws `Section(SettingsSection.X, shown) { ... }` blocks with `SwitchRow`, `SettingNote`, `SettingRow`.
- `SettingsCatalogue.kt`: `Setting.add(section, title, hint, searchOnly, help, pref, androidOnly)`; e.g. `val rydEnable = add(SettingsSection.RYD, Res.string.ryd_enable, Res.string.ryd_enable_hint, pref = ...)`. Titles must not be format strings (`SettingsCataloguePrefTest`).
- `App.kt`: `fun App(library, player, desktop: DesktopUi? = null, lock, osAuth, pairLink, qrScanner: QrScanner? = null, backgroundReach) = CompositionLocalProvider(LocalQrScanner provides qrScanner, ...)`.
- `desktopApp/src/main/kotlin/Main.kt` calls `App(library, player, desktop = DesktopUi(...), lock = lock)` (~line 227). `androidApp/src/main/kotlin/MainActivity.kt` calls `setContent { App(lib, p, lock = l, osAuth = auth, pairLink = pairLink, qrScanner = scanner, backgroundReach = reach) }` and routes `tyba://pair` links in `openFrom(intent)`; `AndroidManifest.xml` has a VIEW intent-filter for `android:scheme="tyba" android:host="pair"` on MainActivity. Another plan (001.5) may have added a WireGuard scanner to MainActivity; keep it.

### 1. Tests first (red)
sharedLogic `TrackerLoginTest.kt` (`testLibrary(http = HttpClient(MockEngine { ... }) { expectSuccess = true })` from `:testing`):
- `anAniListRedirectStoresTheAccount`: `library.trackerLogin.begin(TrackerService.ANILIST, TrackerClient("id", TrackerRedirects.DESKTOP))` returns the authorize URL; `complete("http://localhost:47615/callback#access_token=tok&token_type=Bearer&expires_in=31536000")` -> `TrackerLoginResult.SignedIn(ANILIST, "Ann")` (the MockEngine answers the Viewer query), and `prefValue(trackerAccountPref(ANILIST))` holds token `tok`, user `Ann`, `clientId = "id"`, expiry now + 1 year.
- `aMalRedirectExchangesTheCode`: begin returns a URL whose `state` and `code_challenge` you read back; complete with `?code=c&state=<state>` posts `code_verifier` equal to the challenge and stores access, refresh, expiry and the user name.
- `aWrongStateIsRefused`, `aRedirectWithoutBeginIsRefused`, `anErrorRedirectIsRefused` (`?error=access_denied`): `TrackerLoginResult.Failed`, nothing stored.
- `disconnectForgetsTheAccount`: `set(trackerAccountPref(s), null)` deletes the row.
`LoopbackRedirectTest.kt`: `LoopbackRedirect(port = 0)` binds an ephemeral port on loopback (`.port` gives it); a plain `java.net.HttpURLConnection` GET of `http://127.0.0.1:<port>/callback?code=c&state=s` makes `await()` return `http://localhost:<port>/callback?code=c&state=s` and the response is a 200 HTML page; for AniList, GET `/callback` answers a page whose script sends the fragment on (`location.hash`), and a following GET `/token?access_token=t&expires_in=5` makes `await()` return `http://localhost:<port>/callback#access_token=t&expires_in=5`; `await(timeoutMillis = 200)` with no request returns null and frees the port.
sharedUI `TrackerSettingsTest.kt` (`runComposeUiTest`, `TestHost(testLibrary())`, provide `LocalTrackerConfig` and a fake `LocalUriHandler`):
- with no config: the Trackers section shows the not-available note and no Connect button;
- with an AniList client: tapping Connect (tag `tracker-connect-anilist`) opens a URL starting with `https://anilist.co/api/v2/oauth/authorize`;
- with a stored account (`library.set(trackerAccountPref(ANILIST), TrackerAccount(...userName = "Ann"...))`): the row reads "Signed in as Ann"; Disconnect, then confirm, clears the pref.

### 2. sharedLogic (green)
- `TrackerAccounts.kt`: `@Serializable public data class TrackerAccount(val token: String, val refreshToken: String? = null, val expiresAtMillis: Long, val userName: String, val clientId: String, val needsLogin: Boolean = false)`; `public fun trackerAccountPref(service: TrackerService): Pref<TrackerAccount?>` with key `device.trackers.<scheme>.account`, `PrefScope.DEVICE`, default null (null deletes the row), JSON. Register `"TrackerAccountsKt.trackerAccountPref"` in `CoreFamilies` and `TrackerService.entries.map(::trackerAccountPref)` in `AllPrefs`.
- `TrackerLogin.kt`: `public data class TrackerClient(val clientId: String, val redirect: String)`; `public data class TrackerConfig(val anilist: TrackerClient?, val mal: TrackerClient?, val loopback: Boolean) { public fun of(s: TrackerService): TrackerClient? }`; `public sealed interface TrackerLoginResult { data class SignedIn(val service: TrackerService, val userName: String); data class Failed(val service: TrackerService?, val reason: String) }`; `public class TrackerLogin internal constructor(private val library: Library)` with `public fun begin(service, client): String` (keeps one pending attempt per service in memory: client, MAL verifier and a random state) and `public suspend fun complete(redirectUrl: String): TrackerLoginResult` (picks the service by the redirect: AniList when the URL starts with the pending AniList redirect and has a fragment token, MAL when it has `code` and `state`; on success stores the account with `set(trackerAccountPref(s), ...)` and clears the pending attempt). Use `library.http` for both clients and `library.clock()` for expiry.
- `LoopbackRedirect.kt`: `public class LoopbackRedirect(port: Int = TrackerRedirects.LOOPBACK_PORT) : java.io.Closeable` with `public val port: Int` and `public suspend fun await(timeoutMillis: Long = 5 * 60_000): String?`. A `java.net.ServerSocket` on `InetAddress.getLoopbackAddress()` (also try `::1` with a second socket if it binds; browsers may resolve localhost to either), run on `Dispatchers.IO`, answering minimal HTTP/1.1 (read the request line, reply `200` with `Content-Type: text/html; charset=utf-8` and `Connection: close`). `/callback` with a query -> done; `/callback` without one -> the fragment page (`<script>location.replace('/token?' + location.hash.slice(1))</script>`, plus a no-script line); `/token?...` -> done, rebuilt as `http://localhost:<port>/callback#<query>`. The done page says the user can close the tab (plain English; it is not a Compose string). Close sockets on completion, timeout and `close()`. Never log the URL (it holds the token).
- `Library.kt`: `public val trackerLogin: io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin by lazy { ... TrackerLogin(this) }`.

### 3. sharedUI
- `SettingsScreen.kt`: add `TRACKERS(SettingsCategory.INTEGRATIONS, Res.string.trackers_title)` after `RYD`.
- `SettingsCatalogue.kt`: `val trackersAnilist = add(SettingsSection.TRACKERS, Res.string.trackers_anilist, Res.string.trackers_anilist_hint)` and `val trackersMal = add(SettingsSection.TRACKERS, Res.string.trackers_mal, Res.string.trackers_mal_hint)` (no pref: they are action rows).
- `App.kt`: a new parameter `trackers: TrackerConfig? = null`, provided as `LocalTrackerConfig` (declare `internal val LocalTrackerConfig = staticCompositionLocalOf<TrackerConfig?> { null }` in `TrackerSettings.kt`).
- `TrackerSettings.kt`: `@Composable internal fun TrackerRows(library: Library)`; for each service: `SettingRow(Setting.trackersX, <state text>)` with a trailing button: "Connect" (tag `tracker-connect-<scheme>`) when no account, "Disconnect" (tag `tracker-disconnect-<scheme>`, opens a `ConfirmDialog` as `HistorySection` uses) when signed in; while a desktop sign-in waits, the text reads "Waiting for the browser…" with Cancel. Connect: `val url = library.trackerLogin.begin(s, client)`; `LocalUriHandler.current.openUri(url)`; when `config.loopback`, in a coroutine `LoopbackRedirect().use { it.await() }?.let { library.trackerLogin.complete(it) }` and show a failure note (`trackers_failed`) on `Failed` or timeout. With no client for a service, the row is disabled and reads `trackers_unavailable`. Read the account with `rememberPref(library, trackerAccountPref(s))`. Above the rows a `SettingNote(stringResource(Res.string.trackers_privacy))`.
- `IntegrationsSettings.kt`: `Section(SettingsSection.TRACKERS, shown) { TrackerRows(library) }` after RYD.
- Strings, new file `strings_trackers.xml` (all three locales): `trackers_title` "Trackers"; `trackers_anilist` "AniList"; `trackers_mal` "MyAnimeList"; `trackers_anilist_hint` / `trackers_mal_hint` "Send your list changes to AniList" / "... to MyAnimeList"; `trackers_connect` "Connect"; `trackers_disconnect` "Disconnect"; `trackers_signed_in` "Signed in as %1$s"; `trackers_not_connected` "Not connected"; `trackers_waiting` "Waiting for the browser…"; `trackers_cancel` "Cancel"; `trackers_failed` "Sign-in did not finish. Try again."; `trackers_unavailable` "Not available in this build"; `trackers_disconnect_title` "Disconnect %1$s?"; `trackers_disconnect_body` "Tyba stops sending changes. Your list on the site stays as it is."; `trackers_privacy` "Tyba only sends: the status, score, progress and dates of the works you link. It reads nothing back but your user name." Translate to Brazilian Portuguese and Simplified Chinese.

### 4. Apps
- `desktopApp/.../Main.kt`: pass `trackers = TrackerConfig(anilist = TrackerClientIds.ANILIST_DESKTOP.takeIf { it.isNotBlank() }?.let { TrackerClient(it, TrackerRedirects.DESKTOP) }, mal = <same with MAL_DESKTOP>, loopback = true)` to `App`.
- `androidApp/.../MainActivity.kt`: the same with `ANILIST_ANDROID`/`MAL_ANDROID` and `TrackerRedirects.ANILIST_ANDROID`/`MAL_ANDROID`, `loopback = false`; in `openFrom(intent)`, before the pairing branch's fallthrough, take `tyba://anilist-auth` and `tyba://mal-auth` URIs: `lifecycleScope.launch { lib.trackerLogin.complete(uri.toString()) }`, clear `intent.data`, return.
- `AndroidManifest.xml`: a second VIEW/BROWSABLE intent-filter on MainActivity with `<data android:scheme="tyba" android:host="anilist-auth" />` and `<data android:scheme="tyba" android:host="mal-auth" />`, with a `<!-- why: ADR 0097 ... -->` comment like the pairing one.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*TrackerLoginTest*' --tests '*LoopbackRedirectTest*' --tests '*PrefTest*' --tests '*TrackerEntryTest*' --tests '*OAuthTest*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*TrackerSettingsTest*' --tests '*SettingsCataloguePrefTest*' --tests '*SettingsSearchTest*' --tests '*SettingsGroupsTest*' --tests '*SettingsListDetailTest*' --tests '*StringResourcesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :desktopApp:compileKotlin :androidApp:compileDebugKotlin
```

## Risks
- Port 47615 may be taken; then `LoopbackRedirect` throws on bind: show `trackers_failed` and do not fall back to another port (the service would refuse the redirect).
- Browsers resolve `localhost` to `::1` first on some systems; binding both loopbacks avoids a "connection refused".
- `SettingsGroupsTest`/`SettingsListDetailTest` may count Integrations sections; update their expectations if they fail because of the new section (they are only listed in this wave by this plan).
- Never put the token in a log line, a crash report or a `toString` (override `TrackerAccount.toString` to hide `token`/`refreshToken`).
