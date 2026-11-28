---
id: 001.3
title: "Extensions: capped bodies, no POST retries, public-only DNS, fresh runtime after a timeout, chat liveness, early minApi check"
wave: 001
depends_on: []
---

## Goal
Fix Forgejo issue #365 (end the last commit message with `Closes #365`) and the extension half of #367 (also put `Refs #367` in the commit that adds the DNS filter; plan 001.4 closes #367 with the relay half). All in `sharedLogic/src/commonMain/kotlin/extension/`:
1. `Http.kt` `KtorFetcher.fetchWithoutRedirects` (about lines 62-70) reads `bodyAsText()`/`bodyAsBytes()` whole; a `shortcut:` comment admits it.
2. `RateLimit.kt` `RateLimitedHttp` (about lines 112-125) retries on 429/503 in Auto mode whatever the method, so a POST can run twice.
3. `Runtime.kt` `call` (about lines 222-246): when `withTimeoutOrNull` gives up, the JS call may still be pending in the QuickJS context, and a runtime reused for the next call (`forEachOfSource` in `Call.kt`, avatar workers) shares that context and `languages.current` with it.
4. `Chat.kt`: the WebSocket client sends no pings (a half-open socket stalls forever); a server that accepts, sends one frame and closes sets `delivered = true` and resets `failures`, so it loops every second forever; `Library.chat` wraps `emitAll` in `callSourceOrNull`, which catches the downstream collector's exceptions as source failures and may reroute.
5. `Signing.kt` `verifyExtension` and `Manual.kt` `parseUnsignedExtension` decode the whole `Manifest` before `requireLoadable`, so a newer 1.x manifest with an enum value this app does not know fails as "bad manifest" instead of "needs API x; update the app"; `Compat.kt` `requireLoadable` gates only chat, timed comments and commentSorts by `minApi`.
6. (#367) `AllowlistedHttp` checks host names only (`Trust.kt` `isAllowed`, about lines 151-154): an approved `cdn.evil.com` that resolves to 192.168.1.1 or 127.0.0.1 gives the extension a full-read request into the LAN (against ADR 0003, 0005).

## Scope
In scope: the six items above. Not in scope: relay rules (`sync/Tunnel.kt`, plan 001.4); `isPublicAddress` is reused here unchanged and gets stricter when 001.4 lands. Not in scope: requests that go through a user-set proxy or the tunnel; there the proxy resolves the name, which is the user's own network choice.

## Files
- `sharedLogic/src/commonMain/kotlin/extension/Http.kt`
- `new: sharedLogic/src/commonMain/kotlin/extension/PublicDns.kt`
- `sharedLogic/src/commonMain/kotlin/extension/RateLimit.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Runtime.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Chat.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Compat.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Signing.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Manual.kt`
- `sharedLogic/src/commonTest/kotlin/extension/HttpBodyCapTest.kt`
- `sharedLogic/src/commonTest/kotlin/extension/PublicDnsTest.kt`
- `sharedLogic/src/commonTest/kotlin/extension/RateLimitTest.kt`
- `sharedLogic/src/commonTest/kotlin/extension/RuntimeTest.kt`
- `sharedLogic/src/commonTest/kotlin/extension/ChatTest.kt`
- `sharedLogic/src/commonTest/kotlin/extension/ManualTest.kt`

## Steps
1. Body cap. Replace `bodyAsText`/`bodyAsBytes` with a streamed read through `client.prepareRequest(...).execute { res -> ... }` that refuses a `Content-Length` over the cap and reads at most cap+1 bytes from `bodyAsChannel()` (see `getCapped` in `network/Network.kt` for the pattern). Over the cap: throw `ExtensionRejected("response over 20 MB from <host>")`. Text decodes with the response charset (`res.charset()`) or UTF-8. `MAX_EXTENSION_BODY_BYTES = 20 * 1024 * 1024` as an internal const (KDoc why: the QuickJS memory limit does not cover the host side). Remove the `shortcut:` comment. Test (`HttpBodyCapTest`) with Ktor's `MockEngine` (`ktor-client-mock`, already used in `download/FetchTest.kt`; `KtorFetcher` takes the client as its constructor parameter): 20 MB passes, 20 MB + 1 throws, both with and without `Content-Length`, text and binary.
2. POST retries. Retry only when `request.method.uppercase()` is GET, HEAD or OPTIONS; a POST still feeds the pacer (`waitAskedBy`) but returns the 429/503 response. `RateLimitTest`: Auto with a POST that gets 429 calls the inner fetcher once; a GET still retries.
3. Public-only DNS (Refs #367). New `PublicDns.kt`: `internal class PublicOnlyDns(private val inner: okhttp3.Dns) : okhttp3.Dns` whose `lookup(host)` returns `inner.lookup(host)` unchanged when the host is itself local (an IP literal, `localhost`, a name ending in `.local`, `.lan`, `.home.arpa` or `.internal`; the extension's manifest or a grant named it, and the allowlist already passed), and otherwise only the addresses for which `isPublicAddress` (`sync/Tunnel.kt`) is true, throwing `java.net.UnknownHostException("<host> resolves only to local addresses")` when none is left. KDoc with the why (ADR 0003, 0005: a granted name must not reach this device's network). Use it in `KtorFetcher`'s default client: `appHttpClient { engine { config { dns(PublicOnlyDns(AppNetwork.client.dns)) } }; followRedirects = false; expectSuccess = false }` (Ktor's OkHttp engine applies `config` to `preconfigured.newBuilder()`; check that `AppNetwork.client.dns` delegates to the current resolver at call time and is not a snapshot of the DoH setting). Do the same in `KtorChatConnector`'s default client. Map the `UnknownHostException` in `KtorFetcher` to `ExtensionRejected` only if other code expects that type; otherwise let it surface as the IOException it is. `PublicDnsTest` with a fake `Dns` lambda: `cdn.example.com -> 192.168.1.1` throws; `-> 127.0.0.1, 93.184.215.14` returns only the public one; `192.168.1.5` and `nas.local` pass through; `::1` and `fd00::1` are dropped.
4. Fresh runtime after a timeout. First verify with a test what quickjs-kt does: a call whose JS awaits a fetch that never answers, `callTimeoutMillis = 100`; after the `ExtensionRejected("... timed out")`, check whether a second call on the same runtime sees state the first one left (a JS global it set after its await, and `languages.current`). Then make `ExtensionRuntime` replace its QuickJS context after a timeout: keep the context in a private `var`, move the setup that `load` does (bindings, bundle evaluation, settings) into a private function both `load` and the timeout path call, and close the old context in the timeout path. `RuntimeTest`: after a timed-out call the next call on the same runtime succeeds and does not see the first call's leftover global. If quickjs-kt cannot close a context with a pending job safely, mark the runtime closed and make further calls throw `ExtensionRejected("runtime closed after a timeout")`, and say so in the commit message.
5. Chat. `KtorChatConnector`'s client installs `WebSockets` with a ping interval of 20 s (Ktor 3: `pingInterval = 20.seconds`; with the OkHttp engine it becomes OkHttp's ping, which fails a dead socket). `chatSession` gets `stableMillis: Long = CHAT_STABLE_MILLIS` (30 000) and `now: () -> Long = { System.currentTimeMillis() }` parameters (KDoc them): reset `failures` only when the connection stayed open at least `stableMillis`, not on the first frame. `Library.chat`: open the runtime with `openRuntime(source, sourceId)` and `use` it around `emitAll(chatSession(...))` without `callSourceOrNull`, so a collector's exception propagates and is not counted as a source failure; not installed still emits `ChatEvent.Failed(notInstalled(source).message.orEmpty())`. `ChatTest` (virtual time, `now = { testScheduler.currentTime }`): a fake connector that sends one frame and closes each time ends in `ChatEvent.Failed` after `maxFailures + 1` tries; a connection that stays up `stableMillis` resets the count; an exception thrown by the collector of `Library.chat` reaches the caller.
6. Early `minApi`. Add to `Compat.kt` `internal fun requireApiOf(manifestJson: String, api: String = API_VERSION)`: parse with `lenientJson.parseToJsonElement`, read `id` and `minApi` as strings when present, and run the same major-version and `need > have` checks `requireLoadable` runs (share one private function so the messages stay the same). Call it in `verifyExtension` (after the signature check, before the decode) and in `parseUnsignedExtension` (before the decode). In `requireLoadable`, also reject manifest fields newer than `minApi`: `languages` or `nsfw` (manifest or any `SourceSpec`) need 1.28.0, `types` (manifest or any `SourceSpec`) needs 1.31.0, with messages in the style of the existing chat line. The other 1.24-1.30 additions are call results, not manifest fields, and need no gate; say that in the KDoc. `ManualTest`: a manifest with `"minApi": "1.99.0"` and a capability `"teleport"` fails with "needs API 1.99.0; update the app", not "bad manifest"; `"minApi": "2.0.0"` fails with "targets API"; `nsfw: true` with `minApi` 1.27.0 fails; with 1.28.0 it loads.
7. `./gradlew spotlessApply`, commit per step.

## Acceptance
```sh
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*extension.HttpBodyCapTest' --tests '*extension.PublicDnsTest' --tests '*extension.RateLimitTest' --tests '*extension.RuntimeTest' --tests '*extension.ChatTest' --tests '*extension.ManualTest' --tests '*extension.TrustTest' --tests '*extension.CallTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*fuzz.ParseUnsignedExtensionFuzzTest' --tests '*fuzz.ReadExtensionArchiveFuzzTest'
export ANDROID_HOME=$HOME/.local/opt/android-sdk; flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:detekt :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
! grep -n 'shortcut: bodies are read whole' sharedLogic/src/commonMain/kotlin/extension/Http.kt
```

## Risks
- Extensions that legitimately fetch a LAN host by a public name (split-horizon DNS) stop working; the fix for those is to grant the local name or IP. Note it in the commit message.
- The fuzz target for unsigned manifests must still only see `ExtensionRejected`; the new pre-decode must wrap JSON errors in `ExtensionRejected("bad manifest: ...")`.
- Recreating the QuickJS context re-runs the bundle; an extension that does work at load time does it again. That is the same cost as the per-call `openRuntime` path most callers already use.
- `Chat.kt` keeps its public API; the new `chatSession` parameters have defaults.
