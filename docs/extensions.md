# Extensions

Sources live outside the app: it ships no scraping code. An extension is a sandboxed JavaScript bundle installed from a signed repo or by hand.

## Sandbox and API

- **Format.** An extension is one bundled `.js` plus `manifest.json` (`id`, `name`, `version`, `minApi`, `domains`, `capabilities`, `audience`, and optional fields such as `sources`, `settings`, `strings`, `idSpace`, `userDomains`). Extensions are written in TypeScript against an SDK generated from `:extension-api` (`extension-api/src/commonMain/kotlin/Api.kt`, `API_VERSION` 2.8.0). The bundle sets `globalThis.extension` to an object of optional async functions returning plain JSON. Since API 2.1.0, music items can include a `releaseKind` of `album`, `ep`, `single` or `track`. The host reads values case-insensitively, treats unknown values as `track`, and stores the result on the feed row. An omitted or null value stays null.
- **Sandbox.** Bundles run in QuickJS with 64 MB of memory. A call that uses it up, or that recurses without end, fails and leaves the app and the next call alone. What a bundle throws is that call's failure, even when it names the error after a Java `Error` or a cancellation. The host exposes only `http` (Ktor, every redirect hop checked against the allowlist, text or base64 bodies), `html`, `json`, a per-extension `store`, `settings`, `grants` and a few read-only globals. Nothing else is reachable. JS is slower than native, so hot paths such as HTML parsing are host functions. Podcasts over RSS/OPML are native, not an extension.
- **Versioning.** The extension's `minApi` must have the same major version as the app's API and be at or below it. For an older major the app reports `<id> targets API <minApi>; update the extension (this app speaks <api>)`. For a newer version within the same major the app asks the user to update the app. Within a major version changes are additive only. A function the host can check for (`resolveUrl`, `comments`, `series`, `pages`) needs no capability or minimum beyond the API baseline.
- **Holding the contract.** CI runs `checkKotlinAbi`, which fails when the public API of `:extension-api` differs from the dumps in `extension-api/api/`. After a change, run `./gradlew -Pios :extension-api:updateKotlinAbi` (without `-Pios` the klib dump keeps its old text and the `ios` job fails) and commit the dumps. A change to the API raises `API_VERSION` in the same pull request: the minor for an addition, the major for a removal, a rename, or a changed type or meaning; KDoc alone raises nothing. Extensions are JavaScript, so the binary check does not see all they depend on (serialized names, values read as a fallback): `PublishedExtensionsTest` checks that every field and value in the manifests and recorded answers of published extensions is still read, kept in `extension-api/src/jvmTest/resources/published/`.
- **Calls at the same time.** Each call or batch has an engine of its own, so two calls of one extension can run at once: a video's `streams` beside its `detail`, comments beside both. An engine reads `store` as it was when it opened, and the last write of a key wins, so a call must not count on another one having run. The player asks for `streams` once more behind `detail`, in the same engine, when the first ask failed at once ([player](player.md#pipeline)); an extension with `webview` gets the two in order from the start.
- **Request time limit (API 2.5.0).** `http.fetch(url, { timeoutMillis })` and `http.get` fail that one request when no whole answer arrived in time, redirects included one by one and the wait for the rate limit not counted, so a script can check several servers at once and drop the ones that hang. Without it a request lasts as long as the call. An older app ignores the option, so no `minApi` is needed.
- **Gateway errors.** With the Automatic rate limit, a `GET`, `HEAD` or `OPTIONS` that gets 502 or 504 is tried up to twice more, after 1 and 2 seconds, only while less than 5 seconds have passed since the first try; the pace of other requests does not change.
- **What will play (API 2.6.0).** While `streams` runs, the read-only global `playback` says what the player will do with the answer: `maxHeight` (the tallest picture that will play, null for no cap, with the Data saver and, when the series is known before the streams are asked for, its pick counted), `audioLanguage` (preferred, null for the original), `subtitleLanguages` (the one that would show first, then the languages the user reads) and `failedUrls`. It is a hint for what to check first: the answer still holds every variant, since a change of quality asks for nothing, and a ceiling is not one variant (Android adapts below it). It is null for a download and a watch together check, and in every other call. After a playback that failed or stalled the player asks `streams` again by itself ([player](player.md#pipeline)) with the addresses that did not play in `failedUrls`, so the source can answer with another server. An older app has no `playback`, so read it as `globalThis.playback`; no `minApi` is needed.
- **Title languages (API 2.1.0).** The read-only globals `contentLanguage` (the target for languages the user does not read, or `original`) and `keptLanguages` (a frozen array of the tags the user reads, fixed for the runtime) say what the user wants ([ADR 0026](adr/0026-title-languages.md)); the host never sends an empty `keptLanguages` once it resolves the setting (an unset list means the app language), so an empty array means a host that does not say. A source sends what it knows: `Item.originalTitle` (the title as written, when `title` is a translation), `Item.originalLanguage` (the tag of the original title and description), `Item.textLanguage` (the tag of `title` as sent), `Detail.originalDescription` and `Detail.textLanguages` (the tags it can translate the item into, in its own order). `Series` carries the same metadata for its own title and description (API 2.2.0): `Series.originalTitle`, `Series.originalLanguage` (the tag of the series' own title and description, independent of `Series.languages`, the languages its entries come in), `Series.textLanguage`, `Series.originalDescription` and `Series.textLanguages`. The optional `localizedText(itemId, language)` returns `{title, description?}` in that language, or null when it has none; the optional `localizedSeriesText(seriesId, language)` (API 2.2.0) does the same for a series' title and description. The host calls them only when the user asks for another language. The host picks the text to show ([docs/library.md](library.md#languages-and-titles)).
- **Whole works (API 2.8.0).** A source that knows an item is a whole work, such as a film, sends `kind: "work"` in its lists and in `detail`, with its upright cover as `thumbnail` and its first release as `publishedAtMillis`. It plays, queues and downloads like any item of its type. Its `Detail` can add the work's `year` and `genres`. An app that does not know the kind reads it as `media`, so no `minApi` is needed; a home video or a clip stays `media`.
- **Source audience.** Every manifest declares `audience` as the default for its sources. Each source can override it with its own `audience`. Use `general` for sources with no adult works, `mixed` for general sources that also host adult works and rate works individually, and `adult` for mostly adult sources. Unknown values read as `adult`. When a compatible manifest omits the field, the app reports `<id> declares no audience; update the extension`.
- **URL claiming.** An extension may implement `resolveUrl(url)` returning `{kind, id, timeSeconds?}` or null. The host calls it lazily on tap, extension by extension, within 3 s in total, cached per session. A throw means "mine, but failed". Ties go to the extension whose `idSpace` (or id) matches the current source, then to installation order. A link cannot be styled as "opens in X" before the tap.
- **Settings.** Types `region`, `choice`, `toggle`, `text`, `secret` and `server`. `server` is an http(s) URL (IPv4/IPv6 literals and single-label LAN names allowed, matched exactly) that grants its host once the user saves it; only a manifest with `userDomains: true` may declare one, and an extension has one server (several would need a list setting). `secret` values live in the Secrets backup section (encrypted backups only), never in logs, crash reports or plain backups, and the settings screen warns when one would go to a non-private `http` host. Extensions read settings but never write them. The harness records secrets as `{{secret:<key>}}` placeholders. `tyba-harness record --cookies=<host>:<name>=<value>` and `--user-agent=` run a `webview` extension with a signed-in browser's session; values of 6 characters or more that those cookie names take are saved as `tyba-cookie-<n>`; a derived form, or a cookie the server sets under another name, is saved as it is. `record` and `record-chat` load the pages of a `webview` extension in the system's own engine.
- **WebView.** Capability `webview` exposes a frozen `webview` global (`load`, `cookies`, `userAgent`, `clearCookies`) and an interactive sign-in window opened from the extension's settings page. The OS engine is used (Android WebView, WebKitGTK 6.0 or 4.1 on Linux, WebView2 on Windows, WKWebView on macOS and iOS), run through a reusable JVM worker per extension on desktop; outside the Flatpak Linux needs `webkitgtk` installed. Every layer enforces the extension's allowlist: host calls, navigation and sub-resources, and a per-session loopback proxy with a random credential that dials through the app's network (proxy, DNS-over-HTTPS, WireGuard, fail closed, public-only DNS) or through the source's routed peer relay without a direct fallback. Cookies and the `User-Agent` are stored per extension in device-only preferences, excluded from sync and unencrypted backups, and wiped on uninstall, repo removal or "Clear browser data". Every driver applies the request's `headers` on the initial navigation (Android `loadUrl(url, headers)`, WebKitGTK `WebKitURIRequest` headers with `webkit_web_view_load_request`, WebView2 `CreateWebResourceRequest` with `NavigateWithWebResourceRequest`, WKWebView `NSMutableURLRequest.allHTTPHeaderFields`); invalid or oversized header names, values and 64-header lists are dropped before reaching an engine. `webview.load` shares the source's rate limit and `Pacers` slot with `http.fetch` by extension id, lowercase canonical host and peer device id, serializes per extension (including the session update) with a coroutine `Mutex` in `Pacers`, and bounds the backend wait to the requested timeout capped at 30 s. Extension calls default to a 60 s outer budget when the manifest declares `webview` (30 s otherwise), keeping an explicit shorter timeout. The host also supplies that session to media without opening a runtime: extension-sourced image requests tagged with the owning extension id get missing `Cookie` and `User-Agent` headers from that extension's session when the URL passes its policy (manifest domains, user grants and server hosts), never for local files, non-extension sources or a header the request already set; no global URL lookup is used. For a `webview` extension, `Pages.headers`, `Streams.playerHeaders` and `BookContent.headers` merge the same allowlisted session defaults at read time (never persisted in caches or download metadata), case-insensitively; explicit extension headers win and a cookie is included only when it matches every URL the map is used for (book HTML images match their own URLs), and page image requests also carry the owning extension id. Redirect-aware transports (Coil images, Ktor downloads, EPUB and subtitle fetches, and Android Media3 playback) re-resolve the allowlist, cookie match and headers for every redirect hop, so session `Cookie` and `User-Agent` never reach a host outside the policy or a path or domain the cookie does not match while explicit extension headers stay on every hop; same-allowlist redirects keep working. The desktop mpv engine routes `ExtensionRequestHeaders` media through `SessionMediaBridge.kt` without opening a runtime or exposing headers to native arguments: mpv's source, extra audio, subtitles and HLS/DASH resources get random per-resource opaque loopback URLs (no open proxy) that fetch only registered resources. The bridge follows redirects itself with automatic redirects disabled and bounded hops, re-resolving `requestHeadersFor` on every hop over `AppNetwork.okHttp(relay)`, forwards Range and HEAD and streams bodies, and rewrites HLS relative/absolute URIs and DASH BaseURL/SegmentTemplate/SegmentURL links (including templates) back to its routes, rejecting inherited templates whose descendant BaseURL would change the base instead of fetching the wrong upstream path. Manifest reads are size-bounded, DASH XML rejects DOCTYPE/entities/XInclude/xlink with secure parser settings, unsupported schemes or routing fail closed, and the bridge cancels calls and stops its server on stop and source change. mpv connects to the 127.0.0.1 bridge directly, has it as its only proxy and gets no session credentials. The desktop's ffprobe and ffmpeg fetch manifest downloads through a `DownloadBridge`, which resolves the headers per address the same way ([Network](network.md#one-network-for-the-app)). Non-session sources keep the static explicit-header path in mpv. Downloaded/offline pages keep their local file URLs and no headers. Each intercepted XHR send owns its response capture, including synchronous completion. Reopening a request discards any unfinished capture.
- **WebView in the harness.** `tyba-harness record` and `record-chat` drive the engine of the desktop app (`desktop-webview`): the same allowlist, loopback proxy and cookie rules, on the default network settings. Without the engine the load fails and names it (`No WebView engine: WebKitGTK (webkitgtk-6.0 or webkit2gtk-4.1) is not installed`). Linux needs a display (`xvfb-run` gives one). Windows needs `-Dtyba.webview2=<full path of WebView2Loader.dll>` in `JAVA_OPTS`, since only the app's package ships that file. The session lives in a private folder that is deleted after the call, on macOS in memory, and never touches the app's. A cookie value of 6 characters or more that the engine brings back is saved as `tyba-cookie-<n>` whatever its name, and so are the values in the `Cookie` and `Authorization` headers of the requests it saw, unless the extension's code, its manifest or the call's arguments hold the same text. What else a page shows is saved, so read a recording before committing it. `replay` answers each load from the recording, at the time it was made so that no cookie has expired, and needs neither network nor engine.
- **Async scripts and interception (API 2.3.0).** `webview.load(url, { script })` evaluates the script in the page and awaits a returned Promise across driver polls inside the same load timeout budget; strings stay strings, other non-null values are `JSON.stringify`-encoded, null/undefined become `scriptResult` null, and rejection or a thrown script error yields null (with `scriptError`, API 2.7.0). A script that never settles times out the load as `ExtensionRejected` without hanging past the budget; the temporary page state global is non-enumerable and deleted after use. Interception covers `webview.load(url, { intercept: [...] })`: native sub-resources on Android (URL, method, request headers) and WebKitGTK (URL, method, `SoupMessageHeaders`) are combined with a document-start fetch/XHR hook on every engine that records URL, method and request headers from fetch `Headers`/init and XHR `setRequestHeader`. The hook and the host both enforce the allowlist and intercept patterns, and native plus hook entries for the same URL and method merge instead of double-reporting. With `captureResponseBody: true`, matched allowlisted fetch/XHR responses also capture `responseStatus` and a bounded `responseBody` plus `responseBodyTruncated`; the hook reads streams with a 256 KiB (262,144-character) per-body cap, the host enforces that same per-body cap, a 1 MiB (1,048,576-character) total-body cap across entries, 64 headers (name 128 and value 4096 characters), and at most 500 intercepted entries, stripping bodies when capture was not requested. Capture failures never break the page's fetch/XHR. When `Response.body.getReader` or `TextDecoder` is unavailable, the fetch/XHR hook skips fetch response-body capture fail-closed: `responseBody` stays null and `responseBodyTruncated` false while `responseStatus` is still captured. The GTK interactive window provides Back, Reload, Clear cookies (clears the isolated session's website data and reloads), Done and a blocked-domain notice; Android shows its blocked-domain notice as a toast.
- **Why the hidden browser gave nothing (API 2.7.0).** `scriptError` holds the message of a `script` that threw or rejected. `initScript` (at most 64 KiB of characters) runs in the top frame at document start, before the page's own scripts, only in a hidden load and never in the sign-in window; an Android WebView without document-start scripts runs it as the page starts. With `captureResponseBody`, each intercepted entry also has the `responseHeaders` the page could read, never `set-cookie`. A load that ends on a Cloudflare check page throws the same `VERIFY` challenge as a `fetch`, so the app offers the sign-in window; while the load waits for a selector or a request, a check that stays for 10 seconds ends the wait (a shorter `timeoutMillis` times out first).
- **What an extension used.** `ExtensionUsageRepository` (`core/sharedLogic/src/commonMain/kotlin/extension/ExtensionUsage.kt`) counts, per extension, host and local day, the pages opened in the hidden browser, those with an `initScript`, an `intercept` or a `captureResponseBody` that applies, and the browser checks (`VERIFY`) the person finished in a window. A page is noted once the allowlist and the rate limit let it through, right before the engine gets it, so one that times out counts and a refused one does not. A sign-in, a window the person closed and one they opened unasked from the extension's page are not counted. Only the host is kept, never a URL, script or body, in the `extension_usage` table of this device: today and the 29 days before, with the start of the counting in `device.extensionUsage.since`. The rows leave with the extension and stay after "Clear browser data". Its page in Settings shows them with the cookies kept and not expired and the addresses it may reach (`reachableAddresses` in `extension/Trust.kt`; [ui.md](ui.md#settings)): what it asked Tyba to do, which is not why it asked.
- **Clear browser data.** It removes the saved cookies and the `User-Agent` at once, and the engine's storage once a hidden page or window of the extension that is open has ended, also when the person leaves the page meanwhile. A call still running and an open window save no session again; the next call starts one of its own. An uninstall or repo removal ends the open sessions the same way.
- **Challenges and recovery.** `ChallengeDetector` diagnoses a challenge from an extension's HTTP response using its allowlisted final URL. A case-insensitive `cf-mitigated: challenge` header diagnoses `VERIFY`. An HTML body with a Cloudflare interstitial marker does the same on 403 or 503, while a 403 or 503 status alone does not. An HTML sign-in wall diagnoses `SIGN_IN`: a password input with a login-specific document title, primary heading or explicit sign-in-required text on 200 or 403, or a password input on 401. `WWW-Authenticate` alone is not evidence of sign-in, and a programmatic 401 (JSON, plain text or Bearer with no real password form) is returned unchanged to extension code. A diagnosis throws `ExtensionChallengeException` with `kind` `VERIFY` or `SIGN_IN`, the extension id and the final URL; its message never contains the URL, query or credentials. Generic 403/429 responses, normal HTML, optional sign-in forms, incidental sign-in links, and body markers in JSON, plain text or binary bodies are ignored. The runtime host fetch throws the typed challenge and typed network failures (`ProxyAuthException`, `TunnelDownException`, policy and rate-limit `ExtensionRejected`, missing WebView backend) directly; when QuickJS instead wraps a host failure in a `QuickJsException`, the runtime restores the original exception by matching its message, without reconstructing URLs or identities from JS error text, and a JS handler may catch it and succeed. Only actionable failures from HTTP fetch and WebView policy/engine bindings are retained until the extension call ends: unrelated host bindings and successful calls do not clear the failure, and the call boundary clears it. `diagnoseSourceError` classifies typed failures through wrapped causes (`SourceErrorKind`), and `SourceRelay.looksBlocked` recognizes typed challenges while ignoring policy rejections. The shared `SourceRecovery` composable shows a localized diagnostic and Material action: for `VERIFY`/`SIGN_IN` it uses the installed extension's `WEBVIEW` capability and an available device backend to call `ExtensionRepository.openInteractiveWebView(extensionId, url, challenge)`, which revalidates the URL against the extension policy; a completed, non-cancelled session retries once. An unavailable device WebView backend shows the localized missing-browser diagnostic, and an open failure shows a localized browser error. Cancelled sessions, open errors and stale results never retry, and no challenge state or raw URL is persisted. Generic errors stay on the existing UI.

The repositories reach a source through the interface `ExtensionRuntime` (`extension/Runtime.kt`), which `QuickJsRuntime` answers with an extension's bundle and a [built-in source](#built-in-sources) with its own class. The call path of one extension request, from `SourceCalls` through the QuickJS sandbox to the network and back:

```mermaid
sequenceDiagram
    participant L as SourceCalls
    participant X as ExtensionRepository
    participant Q as QuickJsRuntime
    participant A as AllowlistedHttp
    participant R as RateLimitedHttp
    participant K as KtorFetcher
    participant H as Remote host
    participant D as ChallengeDetector
    L->>X: openRuntime re-verifies the signature for repo installs
    L->>Q: callSource runs search, detail or streams
    Q->>A: http.fetch with a request
    A->>A: isAllowed against domains, grants and server host
    Note over A: a host outside the list throws ExtensionRejected
    A->>R: fetchWithoutRedirects
    Note over R: SourceRelay.fetcher may send it through a paired device instead
    R->>K: fetchWithoutRedirects
    K->>H: AppNetwork.httpClient with publicOnlyDns
    H-->>K: HTTP response up to 20 MB
    K-->>A: HttpResponse back through RateLimitedHttp
    Note over A: a redirect repeats the check, 5 hops at most
    A-->>Q: HTTP response from the guarded fetch
    Q->>D: detect(extensionId, response) on the allowlisted final URL
    alt diagnosed interstitial or sign-in wall
        D-->>Q: ExtensionChallengeException
        Q-->>L: typed failure (JS may handle it and succeed instead)
    else ordinary HTTP response
        Note over Q: typed network and policy failures stay typed through the host fetch
        Q-->>L: response returned unchanged as plain JSON
    end
```

The WebView engine connects through a per-session loopback proxy. After URL validation, `webview.load` takes the per-extension lock and resolves `SourceRelay.proxyFor(extensionId)` once. It then acquires the same pacing slot as `http.fetch` for that host and route. The proxy checks the allowlist before dialing through the selected peer or the local app network. An unavailable peer fails closed. A coroutine timeout bounds the backend wait. Interactive sign-in shares the lock and routing logic so each session finishes updating cookies before the next session starts.

Desktop workers accept one JSON line per request and return one JSON line after that request's native session closes. Calls for the same extension run in sequence and different extensions can run independently. Each call sets up a fresh native context with its own proxy endpoint and credentials. A worker stops after 60 seconds idle or after a failed, cancelled or timed-out request. Failed requests return an error without replay. The next call starts a new worker. Clearing browser data or uninstalling an extension stops its worker before deleting its storage.

On Windows, WebView2 also reports allowlisted native HTTP(S) request metadata that matches an intercept pattern. The base resource filter can omit iframe requests and headers added later by the network stack. The helper caps native metadata at 1 MiB of characters, excludes proxy authentication headers and merges overlapping hook entries. WKWebView on macOS and iOS reports fetch/XHR through the document hook. Its public custom-scheme handler cannot observe built-in HTTP(S) requests.

On iOS each load or sign-in window is a WKWebView in the app's process on a website data store in memory, so cookies, storage and cache end with it and only the cookies the app keeps pass from one to the next. WebKit takes the session's proxy with no fallback, but connects to this device's own addresses past it. `WebViewRules` therefore turns the allowlist, without any host that names a local address, into a content rule list that WebKit applies to every request of the page, and each navigation is checked against the same rules. A name that only resolves to a local address is refused by the proxy. What WebKit sends past the proxy is off: WebRTC and WebTransport, video and sound (the system's player fetches what a playlist names by itself), looking up names ahead and the check for known bad sites. All but the last are turned off in WebKit's own list of features, which has no public API, so they are off in workers, empty frames and `data:` addresses too; on an iOS whose list lacks WebRTC or the player, no page opens. A page's own player therefore finds no format it can play and may never ask for its playlist, so an extension that waits for that request with an intercept pattern gets nothing on iOS. A page gets neither the camera, the microphone nor the motion sensors. In the sign-in window a link that asks for a new window opens in the same one, and a refused or failed page says so in the bar.

```mermaid
sequenceDiagram
    participant Q as QuickJsRuntime
    participant C as Pacers rate limit and Mutex
    participant R as SourceRelay
    participant B as WebViewBackend
    participant P as WebViewProxy
    participant N as AppNetwork or RelayProxy
    participant S as WebViewSessionStore
    Q->>Q: webview.load validates URL with WebViewPolicy
    Q->>C: lock per-extension Mutex
    Q->>R: proxyFor(extensionId) once per session
    R-->>Q: RelayProxy or null
    Note over Q,R: RelayUnavailable fails closed without a direct fallback
    Q->>C: acquire same extension host route slot with rateLimit
    Note over C: route is the peer deviceId; wait over 30 s refuses before any backend call
    Q->>S: snapshot session
    Q->>B: loadHeadless timeout capped at 30 s, bounded wait
    Note over B: Desktop reuses one JVM worker per extension and opens a fresh native session per request
    B->>B: apply initial headers, run hook and bounded async script inside the budget
    B->>P: page and sub-resource requests with proxy credential
    P->>P: policy.isHostAllowed before dial
    Note over P: a disallowed host gets 403 Forbidden and no dial
    alt peer route
        P->>N: RelayProxy.dial
    else direct
        P->>N: dialWebViewUpstream with tunnel, proxy and public-only DNS checks
    end
    N-->>P: upstream connection or failure
    P-->>B: bytes of the page or 502
    Note over B: Desktop closes the native session before it returns the result
    B-->>Q: WebViewLoadOutcome with cookies and User-Agent
    Q->>S: replace cookies and userAgent inside the lock
    Note over S: CookieJarHttp reuses them for http.fetch
    Note over Q,C: failure, timeout or cancellation releases the lock
```

## Built-in sources

A source the app has itself is Kotlin code behind the same calls (`extension/BuiltInSources.kt`), so search, Browse, channels, the feed, series, streams and downloads need no branch for it. RSS, torrents and the books on the device stay branches in the repositories.

- **Registering.** A provider implements `BuiltInSources` and binds it in Koin (`single { MySources(get()) } bind BuiltInSources::class`). It has one id, such as `@name`, and `sources`, a flow of the `BrowseSource`s there are now, so they come and go while the app runs. `SourceCalls` opens one by its key, `@name#source`; a source not in the flow answers as one that is not installed, or with what this device lacks when the provider says it (`lacks`, a `BuiltInFailure`). A call that names only an item or a channel (a feed refresh, a download) reaches the provider while it lists any source, so the provider refuses what the person has not picked.
- **Ids.** The leading `@` decides who answers, before anything is looked up. An extension's id cannot have it, whether installed from a repo, by hand or through sync, so none can take a built-in id, and an extension row under one is never opened. An extension whose `idSpace` or `segmentSources` names such an id does not load, so it cannot stand in for a built-in source in a merged search or be told what plays from it. A provider with an id without the mark, `@device` (the books on the device) or another provider's id is refused.
- **Ads.** `ads` is for a source whose service asks every app to show its ads: the channel page and the viewer end with one (`AdAtEnd`), and a video in fullscreen has those of `inVideo` over it (`VideoAds`).
- **What it skips.** Signatures, repo trust, the domain allowlist, the WebView session and the relay through a paired device, since it is the app's own code. It also picks no image size, so a source gives the one `thumbnail` to show. An extension's stream must be a web address; a built-in source's stands as given, so it can be a server on 127.0.0.1.
- **What still holds.** The age limit, the reading languages, the content gate, and the pick between a title and its translation. A provider rates every item it returns, because a stored row keeps only the id, `@name`, also on a device where the feature is off. An item without a rating counts by the most adult audience among the provider's sources; a saved work that was never opened counts as its creator. The id of a creator holds no `:`, and the id of a work, such as a series, begins with it and a `:`, so whatever knows only the work finds the creator. A stored row counts at least as its creator does now, where that creator is a source of the provider, or is one that is only away (`rated`), as after a sign-out.
- **What it is not asked.** Links and `@handles` to claim, segments and live chat, which only extensions answer. Nothing limits how long its call takes, so it sets its own limit.
- **Files it holds itself.** `play` gives the players an item that reaches them through the app, and `file` gives the downloads and the book reader one that the provider saves by itself (`SourceFile`), where an extension's comes from a web address. A file that may not be kept opens and is never downloaded.
- **Pictures and mixed media.** `picture` answers a picture that no web address leads to, such as a comic's page for a download. `media` (`MediaSource`) lists what its creators publish, pictures and files included, for the *Media* section of a channel's page. `works` (`WorkSource`) is for a source that says of no work what belongs to it and puts entries together by their names, for the *Series* section. `extension-api` has none of them.
- **What is stored.** Its pages and headers are cached as an extension's are, unless the provider turns that off (`keepsPages`). Then the pins of its sources in Browse stay on the device too, since the key of a source may say what the person chose.

```mermaid
flowchart LR
    R["Repositories and DownloadManager"] --> C["SourceCalls"]
    C --> M{"id starts with @?"}
    M -->|"no"| E["ExtensionRepository: signature, trust, relay"]
    E --> Q["QuickJsRuntime"]
    M -->|"yes"| B["BuiltInSourceRegistry: is it in sources now?"]
    B --> K["The provider's own ExtensionRuntime"]
    K --> H["HostedBuiltIn: age limit, languages, titles"]
    Q --> S{"Streams.fromSource"}
    H --> S
    S -->|"extension: web addresses only"| P["Players and downloads"]
    S -->|"built in: as given"| P
```

## Comic page reconstruction (API 2.4.0)

A comic extension can return optional `PageImage.descramble` metadata from `pages(itemId)`. Set `minApi` to `2.4.0` when a page depends on it. Omit the field or send null for a regular page.

- `PageDescramble.width` and `height` set the output canvas in pixels. Each `DescrambleRect` copies `sw` × `sh` pixels from `(sx, sy)` in the decoded source to `(dx, dy)` in the output. Coordinates start at the top left of each full-size image and use zero-based pixels. Tiles can read any in-bounds source area. Their destinations must cover the canvas exactly once, without gaps or overlaps. Use smaller tiles for remainder edges.
- An omitted or empty `rects` list keeps the pixels in place and requires the source size to match the canvas. This supports a page that only needs its byte mask removed.
- Optional `xorKey` is repeating XOR over the encoded response, starting at byte zero. Bare keys and keys prefixed with `hex:` are case-insensitive hexadecimal with an even number of digits. `base64:` selects canonical standard base64 with required padding where applicable. For example, `a5`, `hex:A5` and `base64:pQ==` all encode one byte. Whitespace and empty keys are invalid. Omit the key or send null to skip XOR.
- The host accepts at most 64 decoded key bytes, 32 MiB of encoded page data and 1,024 rectangles. Both source and canvas are limited to 16,384 pixels per dimension and 16,777,216 total pixels each. Invalid specs fail the page load. Reconstruction uses the platform's still-image decode path and existing format support. See [Reader image formats](reader.md#image-formats).

## Repos and signing

- A repo publishes `index.json` (`{publicKey, extensions: [{id, name, version, manifest, bundle, signature}]}`) and an Ed25519 key.
- Each entry can include an optional `audience` string for the repo browser: `general`, `mixed`, or `adult`. The harness writes the most adult audience among the manifest's sources (the manifest's own when it lists none) using each source's effective audience. An unknown string reads as `adult`. A missing or non-string value reads as absent. The signed manifest remains authoritative for installation and trust.
- The signature covers `sha256(manifest.json) || sha256(bundle.js)`, so a repo cannot widen `domains` without re-signing.
- When adding a repo the user sees the key fingerprint (first 16 bytes of `sha256(publicKey)`, hex in groups of 4) and trusts it once.
- An update signed with another key is refused; rotation means removing and re-adding the repo. A version that asks for more domains needs approval again.
- The hidden browser is approved like a domain: a first install whose manifest has `webview`, or an update that adds it, answers `NeedsApproval` with `hiddenBrowser`, from a repo and by hand, also with no `domains`. An update that already had it does not ask again. An extension that arrives by sync keeps the approval given on the other device, and one from a backup what its `hiddenBrowser` says; a backup that says nothing counts as approved.
- A first run without the official repo has nothing installed until the user adds a repo.

How a repo install is trusted and checked. A manual install joins at `checkInstall` through the `local:` repo and skips the key and the signature:

```mermaid
flowchart TD
    A["Add repo: previewRepo"] --> B["Fetch index.json"]
    B --> C{"checkRepoKey"}
    C -->|"Mismatch"| R["ExtensionRejected"]
    C -->|"FirstUse"| D["User trusts the fingerprint: trustRepo stores the Repo key"]
    C -->|"Trusted"| E["install: fetch manifest and bundle"]
    D --> E
    E --> F{"verifyExtension: Ed25519 over sha256 of manifest and bundle"}
    F -->|"signature check failed"| R
    F -->|"valid"| G{"checkInstall: id from another repo?"}
    M["Install manually: installUnsigned"] --> G
    G -->|"yes"| R
    G -->|"no"| H{"repo install older than installed? (manual install skips this)"}
    H -->|"yes"| R
    H -->|"no"| I{"domains or hidden browser not yet approved?"}
    I -->|"yes, any other"| N["NeedsApproval: user approves, the install runs again with approved and approvedHiddenBrowser"]
    I -->|"yes, but only domains named on the row of a first install from the official repo and key"| J
    N -->|"repo install"| E
    N -->|"manual install"| M
    I -->|"no"| J["upsertInstalled: Installed"]
```

- Code: `ExtensionRepository.kt` in `core/sharedLogic/src/commonMain/kotlin/extension/` and `core/sharedLogic/src/nonWebMain/kotlin/extension/` (built by Koin from the database, the HTTP clients, the settings, the platform state and network policy, the source relay and the store write queue) holds the installed extensions, repos and grants (`installed`, `repos`, `grants`), adding, trusting and removing repos (`seedOfficialRepo`, `addOfficialRepo`, `previewRepo`, `trustRepo`, `removeRepo`), what the official repo offers (`officialOffers`), installs (`install`, `installOfficial`, `installUnsigned`, `uninstall`), grants (`addGrant`, `removeGrant`), opening a runtime with its rate limit, settings and image quality (`openRuntime`, `settings`, `imagePrefs`), chat (`hasChat`, `chat`), the WebView session (`webViewStorageDir`, `observeWebViewSession`, `openInteractiveWebView`, `clearWebViewSession`) and the extension side of a Mihon import (`importExtensions`, `fetchMihonSourceHosts`). Below it, the same file holds the extension side of a backup restore as database extensions the backup tables call (`reinstallExtensions`, `restoreStore`), and `extension/Repos.kt` the queue that writes the extensions' stores in order (`StoreWrites`). The trust rules it applies stay in `extension/Trust.kt`, and `SourceCalls` (`extension/SourceCalls.nonWeb.kt`, in Koin) calls a source through `openRuntime` (`callSource`, `callSourceOrNull`, `forEachOfSource`) and keeps the page cache in front of those calls (`read`, `write`, `cachedOrFetch`).

## Domains

- The allowlist is the signed `domains` plus the user's grants, stored per extension on the device; a repo update cannot add, see or remove them.
- A manifest with `userDomains: true` may have empty `domains`. The user adds hosts (validated like manifest domains), and a `server` setting also grants its host. Grants to an extension without `userDomains` are refused.
- The extension reads its grants from the frozen `grants.domains`. Items of federated extensions (PeerTube and the like, on hosts no signed list can cover) carry the host in their id (`host/...`).
- Image URLs load only over http(s), and local files only under the download folders and the app cache. A link from an extension, a peer or a backup opens in the system only if it is an http(s) address with a host, and an HLS variant or audio URI must be one too.

## Manual install

- Settings > Sources & extensions > Install manually takes a zip, jar, tar, tar.gz or pasted text with `manifest.json` and the bundle, checked like a repo install but unsigned, after a warning and approval of every listed domain and of the hidden browser. The dialog shows all of them each time, also those approved for the version before, because no repo vouches for the code.
- It hangs off a keyless `local:` repo row that is never fetched, listed or backed up. It has no updates; installing again replaces it. An id installed from a repo is refused.
- Trust in a manual extension rests on the user alone; the allowlist and sandbox still apply. Manual extensions do not travel in backups or sync.

## Restore trust

- Restoring a backup previews its repos against the pinned ones (new, same key, different key) and the user ticks which to trust; only same-key repos start ticked.
- Ticking a different key replaces the pinned one like remove and re-add, taking the old extensions and their grants. An unticked repo is not restored and its extensions' grants are dropped.
- Bad grants are dropped and counted. A grant for a not-yet-installed extension stays pending until a trusted repo installs it and its signed manifest accepts it; a manual install never inherits pending grants.
- `Trust.nonWeb.kt` is the only writer of the repos, extensions and grants tables.

How a restore decides which repos to trust again:

```mermaid
flowchart TD
    A["Restore a backup"] --> B["compareRepos: RestoreRepo per repo"]
    B --> C{"RepoRestore status"}
    C -->|"SAME_KEY"| D["Ticked by default"]
    C -->|"NEW or OTHER_KEY"| E["Unticked by default"]
    D --> F{"User ticks the repo?"}
    E --> F
    F -->|"no"| G["Repo not restored: grants of its installed extensions dropped"]
    F -->|"yes"| H["restoreTrust: NEW pins the key, OTHER_KEY replaces it and drops its extensions, SAME_KEY writes nothing"]
    H --> I{"requireDomain and signed manifest accept the grant?"}
    I -->|"no"| J["Grant dropped and counted"]
    I -->|"extension not installed yet"| K["Grant pending until a trusted repo installs it"]
    I -->|"yes"| L["Grant kept"]
```

`compareRepos` has already left out the manual `local:` repo, a URL that is not in its normalized form, a key that does not decode and the official URL under another key.

## Official repo

- `tyba-official-extensions` is pre-added with its URL and key (no trust step); nothing is installed by default. The user can remove it and re-add it in Settings > Sources & extensions. A leak of its key needs an app release with a new key.
- The introduction lists its extensions ([UI](ui.md#the-introduction)). `officialOffers` reads the index and each manifest, and leaves out and counts an extension whose manifest is broken, too new for the app or another extension's. A manifest read for the list is not checked against the signature, so it only describes the row.
- **Install as approval.** A row there names every domain of the manifest, and pressing Install approves them without the approval dialog. It never approves the hidden browser, which the row does not name: an extension that has `webview` opens the dialog, with its domains too. `installOfficial` gets the domains the row named and `approvedByTap` (`Trust.nonWeb.kt`) answers with them only when the repo is the official address with the built-in key (`Repo.isOfficial`, never the address alone) and the extension is not installed yet. The install then checks the signature and compares the signed manifest, which must be that extension's, with them, so a domain the row did not name still opens the dialog. Settings > Add extension, other repos, manual installs and updates always ask.
- Neither the index nor the manifest has a description of the source; the list shows the media types, the domains and a line for each group.
- It holds only sources for servers the user runs (Jellyfin, Plex, Subsonic, OPDS, Audiobookshelf) and public-domain or openly licensed media from the publisher's own API or feed. Nothing that scrapes a commercial site, bypasses a paywall, DRM or sign-in, or breaks a source's terms.

## Opt-in integrations

Settings has a **Third-party integrations** page. Every integration is off by default, sends nothing while off, and has its own server URL, so a mirror or self-hosted instance works. The settings text states what each one sends. They are built-in clients (two HTTP calls each), not extensions; a server API change is an app release. Each one is a class in `sharedLogic`'s `integrations` package: SponsorBlock and AniSkip are `SegmentProvider`s and Return YouTube Dislike is the `VoteProvider`, the interfaces `StreamRepository` asks, and DeArrow is `BrandingCache`. An item counts as a YouTube video when its `url` is a YouTube watch, shorts, live, embed or `youtu.be` URL; core never reads a source or extension id for this. Turning one on tells its server what the user browses or watches.

- **SponsorBlock and DeArrow** use the hash-prefix endpoints: only the first 4 hex characters of `sha256(videoId)` leave the device. SponsorBlock segments merge with those from extensions declaring `segments`; the per-category action (skip, ask, ignore) and colour apply to both. DeArrow replaces titles and thumbnails in lists and the player only for locked submissions or those with votes >= 0.
- **Return YouTube Dislike** calls `GET <server>/votes?videoId=<id>` (default `https://returnyoutubedislikeapi.com`) only for the item open in the player. It has no hash-prefix endpoint, so it is the one integration that sends the full id, and the page says so. It is read-only, shows an estimate next to Dislike, and any failure means no count.
- **AniSkip** (`https://api.aniskip.com`, read-only) calls `GET {server}/v2/skip-times/{malId}/{episode}` only for a video entry numbered 1 or more, with types `op`, `ed`, `mixed-op`, `mixed-ed`, `recap`. The MAL id comes from the work's MyAnimeList tracker link, then a media link member (`mal:<id>` or a MyAnimeList URL), then the work's AniList link resolved through AniList's `idMal` (not stored, since a stored MAL link would be pushed to the tracker). No id means no request. `op`/`mixed-op` map to INTRO, `ed`/`mixed-ed` to OUTRO, and `recap` to `SegmentCategory.RECAP` (never sent to SponsorBlock).
- **AniList and MyAnimeList** are trackers, each a `Tracker` in `sharedLogic`'s `trackers` package: sign-in, search, push and [the import of its lists](backup.md#importing-the-lists-of-a-tracking-service) ask that interface, so another service is a class behind it, an entry in `TrackerService`, its row in Settings and what its Client ID page says. Tyba ships no client: each person registers one of their own on the service's site and pastes its Client ID into Settings › Trackers (`TrackerKeyScreen`), which keeps it on the device (`device.trackers.<service>.clientId`) and signs in with it. The same registration serves every device, since the redirect is the same everywhere. No client secret is used or asked for. AniList uses the implicit grant (token in the redirect fragment, `state` echoed and checked) with GraphQL `SaveMediaListEntry` and `scoreRaw` 0-100; MyAnimeList uses authorization code with PKCE `plain` and a refresh token, with `PATCH /anime|manga/{id}/my_list_status`, score 0-10. The redirect is `http://localhost:47615/callback` on every platform: `TrackerLogin` binds the port on both loopback addresses before the page opens, fails when another program has either, and takes one answer (`LoopbackRedirects`). The page opens in the browser on desktop and Android, where a short foreground service (`SignInService`) keeps the app running meanwhile, and in the system's sign-in window over the app on iOS, which stops an app that leaves the screen. One sign-in waits at a time, for five minutes (`TrackerSignIns`). Status maps CURRENT, PLANNED, COMPLETED, PAUSED, DROPPED and REPEATING to each service's equivalents. Tokens are device-only prefs, never backed up or synced.
- **Tracker push.** It sends status, score, progress, rewatch count and dates per confirmed link; it reads nothing back. Linking is a confirmed search: the user taps Link, edits the prefilled title and picks a result. On first push of a work, the Mihon tracker record fills what tyba lacks and progress never goes below it. Only a 401 or "Invalid token" signs the user out; a refused work is skipped and retried on the next change; 429, 5xx and network errors stop the pass for a backoff retry. What was sent is kept per service (`device.trackers.<service>.pushed`) and belongs to the account it went to: signing in as somebody else empties it, and a pass still running for the account before no longer writes it.

How the two YouTube-keyed integrations are reached. Both are built-in clients on the app's `HttpClient` (`AppNetwork.httpClient` without `publicOnlyDns`), not extensions, with separate switches and servers, and nothing leaves the device while a switch is off. SponsorBlock runs from `StreamRepository.fetchSegments`:

```mermaid
sequenceDiagram
    participant P as fetchSegments
    participant L as SponsorBlock (a SegmentProvider)
    participant S as SponsorBlock server
    P->>L: segments with the PlayItem
    L->>L: IntegrationSwitch.SPONSORBLOCK off returns an empty list with no request
    L->>L: youtubeVideoId of item.url, null returns an empty list
    L->>S: GET skipSegments with hashPrefix, the first 4 hex characters of the id hash
    S-->>L: segments of every video under the prefix
    L->>L: parseSponsorBlock keeps the matching videoID
    L-->>P: Segment list, empty on any failure
```

Return YouTube Dislike runs from `PlayerViewModel` (sharedUI) for the open item:

```mermaid
sequenceDiagram
    participant U as PlayerViewModel
    participant R as StreamRepository
    participant L as ReturnYouTubeDislike (the VoteProvider)
    participant S as RYD server
    U->>R: dislikeVotes with the PlayItem
    R->>L: votes with the PlayItem
    L->>L: IntegrationSwitch.RYD off returns null with no request
    L->>L: youtubeVideoId of item.url, null returns null
    L->>S: GET votes with the full videoId
    S-->>L: likes and dislikes
    L-->>R: Votes, null on any failure
    R-->>U: the same Votes
```

## Decisions

[Sources are sandboxed extensions](adr/0003-extensions-are-sandboxed-scripts.md), [repo trust](adr/0004-extension-trust.md), [opt-in integrations](adr/0005-opt-in-integrations.md).
