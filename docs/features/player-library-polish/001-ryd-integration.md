---
id: 001.4
title: Return YouTube Dislike integration - core client, settings switch and server, ADR 0008
wave: 001
depends_on: []
---

## Goal
Grill feature 5 / Q7, core and settings side. Add Return YouTube Dislike (RYD) as a third built-in, opt-in integration beside SponsorBlock and DeArrow: a switch (off by default) and a server URL (default `https://returnyoutubedislikeapi.com`) on the Third-party integrations page, and a core function that returns the vote counts for a YouTube item. Read-only: no voting. The player shows the count in 002.3.

## Scope
In: `Integrations.kt` (setting enums, parser, fetch), its tests, the settings page section and strings, ADR 0008.
Not in: the player UI (002.3 owns `PlayerActions.kt`), caching across items (one request per item opened in the player is enough), voting or the RYD user id.

## Privacy decision (record it in ADR 0008)
RYD has no hash-prefix read endpoint, so unlike SponsorBlock and DeArrow ([ADR 0007](../../adr/0007-third-party-integrations.md): "only the first 4 hex characters of sha256(videoId) leave the device") the full video id is sent: `GET <server>/votes?videoId=<id>`. That is why it is off by default, why it is only called for the item open in the player (never for list rows), and why the settings page says so in plain words.

## Files
- `core/src/commonMain/kotlin/integrations/Integrations.kt`
- `core/src/commonTest/kotlin/integrations/IntegrationsTest.kt`
- `ui/src/commonMain/kotlin/IntegrationsSettings.kt`
- `ui/src/commonMain/composeResources/values/strings_integrations.xml`
- `docs/adr/0008-return-youtube-dislike.md` (new)

## Steps
Context: read `AGENTS.md`, `docs/adr/0007-third-party-integrations.md`, `core/src/commonMain/kotlin/integrations/Integrations.kt` (`IntegrationServer`, `IntegrationSwitch`, `youtubeVideoId`, `sponsorBlockSegments`: the fetch style to copy), `core/src/commonTest/kotlin/integrations/IntegrationsTest.kt` (`testLibrary(HttpClient(MockEngine { ... }))`), `ui/src/commonMain/kotlin/IntegrationsSettings.kt` (`SwitchRow`, `ServerField`), `strings_integrations.xml`. `:core` uses explicit API mode. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Integrations.kt`:
   - `IntegrationServer.RYD("integrations.ryd.server", "https://returnyoutubedislikeapi.com")`, `IntegrationSwitch.RYD("integrations.ryd.enabled", false)`.
   - ```kotlin
     /** Return YouTube Dislike counts; null fields are counts the server did not give. */
     public data class Votes(val likes: Long?, val dislikes: Long?)

     @Serializable private class RydVotes(val likes: Long? = null, val dislikes: Long? = null)

     /** The counts in a `/votes` response, or null when it has neither. */
     internal fun parseVotes(body: String): Votes? =
         json.decodeFromString<RydVotes>(body).let { if (it.likes == null && it.dislikes == null) null else Votes(it.likes, it.dislikes) }

     /** RYD votes for [item] when the integration is on and the item is a YouTube video; null otherwise and on any failure. Sends the full video id (ADR 0008). */
     public suspend fun Library.dislikeVotes(item: PlayItem): Votes?
     ```
     `dislikeVotes` mirrors `sponsorBlockSegments`: return null unless `integrationSwitch(IntegrationSwitch.RYD).first()`; `val id = youtubeVideoId(item.url) ?: return null`; `server = integrationServer(IntegrationServer.RYD).first()`; inside `withTimeoutOrNull(10_000)` do `http.get("$server/votes") { parameter("videoId", id) }`, read `bodyAsText()` and `parseVotes`; rethrow `CancellationException`, map any other exception to null with a `// why:` comment (RYD answers 404 for unknown ids and 400 for invalid ones). A real response looks like `{"id":"dQw4w9WgXcQ","dateCreated":"...","likes":18000000,"dislikes":500000,"rating":4.8,"viewCount":1600000000,"deleted":false}`; `json` already ignores unknown keys.
2. `IntegrationsTest.kt` (reuse its `id` and `item`):
   - `votesParse`: the sample above gives `Votes(18000000, 500000)`; `{"id":"x"}` gives null.
   - `votesOnlyWhenOnAndYouTube`: a `MockEngine` that counts calls, asserts `req.url.encodedPath == "/votes"` and `req.url.parameters["videoId"] == id`, and responds with the sample. Off (default): `dislikeVotes(item)` is null with 0 calls. After `setIntegrationSwitch(IntegrationSwitch.RYD, true)`: returns the votes; a PeerTube URL item returns null; total calls 1.
   - `votesServerSetting`: default server is `https://returnyoutubedislikeapi.com`; after `setIntegrationServer(IntegrationServer.RYD, "https://ryd.test/")` the request goes to host `ryd.test`.
   - `votesNotFoundIsNull`: an engine answering 404 with `expectSuccess = true` gives null.
3. `strings_integrations.xml`:
   - change `settings_integrations_hint` to "SponsorBlock, DeArrow and Return YouTube Dislike, off until you turn them on";
   - change `integrations_privacy` to start "SponsorBlock and DeArrow get only the first 4 characters ..." (keep the rest of the sentence);
   - add `ryd_title` "Return YouTube Dislike", `ryd_enable` "Show dislike counts", `ryd_enable_hint` "Estimated dislike counts for YouTube videos, shown in the player", `ryd_privacy` "Unlike the others, this sends the id of each YouTube video you open in the player to the server.".
4. `IntegrationsSettings.kt`: after the DeArrow section add a section in the same pattern: `SectionHeader(ryd_title)`, `SwitchRow(ryd_enable, ryd_enable_hint, ryd)` writing `IntegrationSwitch.RYD`, `SettingNote(ryd_privacy)`, and when on a `ServerField(integrations_server, server(IntegrationServer.RYD), IntegrationServer.RYD.default) { library.setIntegrationServer(IntegrationServer.RYD, it) }`.
5. `docs/adr/0008-return-youtube-dislike.md` (new; format of 0007: Status line "accepted, 2026-11-18. Amends [0007](0007-third-party-integrations.md)", Context, Decision, Consequences): RYD is a built-in, opt-in integration with its own server URL; read-only `/votes?videoId=`; only for the item open in the player and only for YouTube URLs (`youtubeVideoId`); it is the one integration that sends the full video id, because RYD has no hash-prefix read endpoint; the count is an estimate, shown next to the Dislike button; no voting (that needs RYD's user registration and puzzle, out of scope).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*IntegrationsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain :ui:compileKotlinJvm :ui:compileAndroidMain
grep -q 'RYD("integrations.ryd.server", "https://returnyoutubedislikeapi.com")' core/src/commonMain/kotlin/integrations/Integrations.kt
grep -q 'RYD("integrations.ryd.enabled", false)' core/src/commonMain/kotlin/integrations/Integrations.kt
grep -q 'suspend fun Library.dislikeVotes' core/src/commonMain/kotlin/integrations/Integrations.kt
grep -q 'IntegrationSwitch.RYD' ui/src/commonMain/kotlin/IntegrationsSettings.kt
grep -q 'name="ryd_privacy"' ui/src/commonMain/composeResources/values/strings_integrations.xml
test -f docs/adr/0008-return-youtube-dislike.md
```

## Risks
- `strings_integrations.xml` is edited again by 002.3 (one string) in a later wave; keep the new keys grouped under a `ryd_` prefix.
- Do not touch `PlayerActions.kt` (001.3 owns it in this wave).
- `UiShots.kt` has a `settings-integrations-on` shot that may click switches by label; renamed hint text is fine, but do not rename the SponsorBlock/DeArrow switch labels.
- The RYD API is unofficial and may change shape; the parser tolerates missing fields and any failure means "no count".
