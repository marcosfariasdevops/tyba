---
id: 001.1
title: Extension API 1.14.0 - sources, parts, time-synced comments, binary chat frames, subtitle format, binary HTTP bodies; runtime, harness and ADRs
wave: 001
depends_on: []
---

## Goal
Grill 1, 3, 4, 5, 6 (contract side) and the harness assumption. Bump `:extension-api` to 1.14.0 (additive) and make the runtime, chat session and harness speak it, so every later plan in this batch and the `bilibili-full` batch in `~/Projects/tyba-extensions` build on a fixed contract. No UI here.

## Scope
In: `Api.kt`, `Compat.kt`, `Runtime.kt`, `Http.kt`, `Chat.kt`, `Repos.kt` (`openRuntime`), `PlayItem.kt` (one field), core tests, the harness (`Harness.kt`, `Main.kt`, `HarnessTest.kt`), the `fake-channel` fixture and a new `fake-sources` fixture, ADR 0002 (1.14.0 section), ADR 0010 (amendment), new ADR 0011 (time-synced comments) and ADR 0012 (subtitle conversion).
Not in: Browse/search UI (002.1), parts playback (002.2), comment loading and drawing (002.3, 003.1), subtitle conversion code (001.2, 002.4, 003.2), the database (001.3), anything in `tyba-extensions` (`sdk/tyba.d.ts` is updated by the next batch from the TS block you write into ADR 0002).

## Contract (copy exactly)
```kotlin
// Api.kt
public const val API_VERSION: String = "1.14.0"
// Capability gains, as its last entry:
@SerialName("timed-comments") TIMED_COMMENTS,

/**
 * One of several sources an extension offers (API 1.14.0), shown by the host as its own entry in Browse, search and filters.
 * [id]: `[a-z][a-z0-9-]{0,31}`, unique in the manifest; the host passes it as the last argument of every call.
 * [name]: English; translated through [Manifest.strings]. [icon]: same rules as [Manifest.icon]; null or invalid uses the manifest's.
 * [capabilities]: a subset of the manifest's; empty means all of them.
 */
@Serializable
public data class SourceSpec(
    val id: String,
    val name: String,
    val icon: String? = null,
    val capabilities: Set<Capability> = emptySet(),
)
// Manifest gains, as its last field:
val sources: List<SourceSpec> = emptyList(),

// why: an unknown kind from a newer extension must not fail the detail on an older host
@Serializable(with = PartsKindSerializer::class)
public enum class PartsKind { PARTS, EPISODES }   // serialized lowercase; unknown reads as PARTS (same pattern as ContentTypeSerializer)

/** One part or episode of an item (API 1.14.0). [id] is what `streams(id)` and `timedComments(id, ...)` take. */
@Serializable
public data class Part(val id: String, val title: String, val durationSeconds: Long? = null, val thumbnail: String? = null)
// Detail gains, as its last fields:
/** The item's parts or episodes in play order (API 1.14.0). Non-empty: the host plays `streams(part.id)`, never `streams(item.id)`. */
val parts: List<Part> = emptyList(),
val partsKind: PartsKind = PartsKind.PARTS,

// Subtitle gains, as its last field:
/** The file's format (API 1.14.0): one of SUBTITLE_FORMATS or another name; null: the host works it out from the URL and the content. */
val format: String? = null,
public val SUBTITLE_FORMATS: List<String> = listOf("vtt", "srt", "ass", "ttml", "bcc")

// ChatEndpoint gains, as its last field:
/** API 1.14.0: every received frame reaches chatParse base64-encoded, and every `send`/`reply` entry is base64 sent as a binary frame. */
val binary: Boolean = false,

@Serializable(with = CommentPositionSerializer::class)
public enum class CommentPosition { SCROLL, TOP, BOTTOM }   // serialized lowercase; unknown reads as SCROLL

/** A comment shown at a point of the video (API 1.14.0). [color]: `#RRGGBB`, null for white. */
@Serializable
public data class TimedComment(
    val id: String,
    val text: String,
    val atSeconds: Double,
    val color: String? = null,
    val author: String? = null,
    val position: CommentPosition = CommentPosition.SCROLL,
)

/** What `timedComments(id, fromSeconds)` returns: comments with atSeconds in [fromSeconds, untilSeconds); [untilSeconds] null = to the end. */
@Serializable
public data class TimedComments(val comments: List<TimedComment> = emptyList(), val untilSeconds: Double? = null)
```
Bundle side (write this into ADR 0002 as the 1.14.0 section, with the TS block below):
- With `sources`, the host appends the source id as one extra, last argument to **every** call, after all the call's own arguments (optional ones are passed as `null`): `search(query, cursor, source)`, `feeds(source)`, `feed(cursor, section, source)`, `creator(id, source)`, `uploads(creatorId, cursor, source)`, `tabItems(creatorId, tab, cursor, source)`, `playlists(creatorId, cursor, source)`, `playlist(playlistId, cursor, source)`, `resolvePlaylist(url, source)`, `posts(creatorId, cursor, source)`, `detail(id, source)`, `streams(id, source)`, `segments(contentSource, itemId, url, source)`, `chat(id, source)`, `chatParse(frames, source)`, `timedComments(id, fromSeconds, source)`. Without `sources` nothing is appended (unchanged).
- When the host has no source context (history, subscriptions, the library) it passes the first declared source. Item and creator ids stay unique per extension, so an extension must accept its ids under any of its sources. An older host ignores `sources` and appends nothing: an extension that treats a missing source as its first one needs no `minApi` bump for `sources`.
- `timedComments` and capability `timed-comments` need `minApi` 1.14.0 (an older host cannot decode the capability). `Detail.parts`, `Subtitle.format`, `ChatEndpoint.binary` and `binary` HTTP need no bump, but an older host ignores them (it plays `streams(item.id)`, so a parts item should still return its first part there).
- HTTP: `http.fetch(url, {binary: true})` (and `http.get`) resolves with `body` as base64 of the raw bytes (protobuf, deflate). Without it bodies stay text.
- TS block:
```ts
interface SourceSpec { id: string; name: string; icon?: string | null; capabilities?: string[] } // manifest.json "sources"
type PartsKind = "parts" | "episodes";
interface Part { id: string; title: string; durationSeconds?: number | null; thumbnail?: string | null }
// Detail gains: parts?: Part[]; partsKind?: PartsKind
// Subtitle gains: format?: "vtt" | "srt" | "ass" | "ttml" | "bcc" | string | null
// ChatEndpoint gains: binary?: boolean
type CommentPosition = "scroll" | "top" | "bottom";
interface TimedComment { id: string; text: string; atSeconds: number; color?: string | null; author?: string | null; position?: CommentPosition }
interface TimedComments { comments?: TimedComment[]; untilSeconds?: number | null }
// Extension gains: timedComments?(id: string, fromSeconds: number, source?: string): Promise<TimedComments>;
// every call gains a trailing `source?: string` (see the list above); HttpOptions gains binary?: boolean
```

## Files
- `extension-api/src/commonMain/kotlin/Api.kt`
- `core/src/commonMain/kotlin/extension/Compat.kt`
- `core/src/commonMain/kotlin/extension/Runtime.kt`
- `core/src/commonMain/kotlin/extension/Http.kt`
- `core/src/commonMain/kotlin/extension/Chat.kt`
- `core/src/commonMain/kotlin/extension/Repos.kt`
- `core/src/commonMain/kotlin/library/PlayItem.kt`
- `core/src/commonTest/kotlin/extension/ApiV14Test.kt` (new), `core/src/commonTest/kotlin/extension/ChatTest.kt`
- `harness/src/main/kotlin/Harness.kt`, `harness/src/main/kotlin/Main.kt`, `harness/src/test/kotlin/HarnessTest.kt`
- `harness/fixtures/fake-channel/manifest.json`, `harness/fixtures/fake-channel/dist/index.js`, `harness/fixtures/fake-channel/tests/*.json` (new ones; re-record changed ones)
- `harness/fixtures/fake-sources/` (new: `manifest.json`, `dist/index.js`, `tests/*.json`)
- `docs/adr/0002-extension-format.md`, `docs/adr/0010-live-chat.md`, `docs/adr/0011-timed-comments.md` (new), `docs/adr/0012-subtitle-conversion.md` (new)

## Steps
1. `Api.kt`: add the contract above. `PartsKindSerializer` and `CommentPositionSerializer` copy `ContentTypeSerializer` (encode `name.lowercase()`, decode case-insensitive, unknown -> default). KDoc tags say "(API 1.14.0)".
2. `Compat.kt` in `requireLoadable`:
   - `TIMED_COMMENTS` in `capabilities` with `minApi` < 1.14.0 -> `ExtensionRejected("... timed-comments needs 1.14.0")` (copy the chat rule).
   - each source id matches `Regex("[a-z][a-z0-9-]{0,31}")`, ids unique, `name` not blank, `capabilities` a subset of the manifest's; any failure -> `ExtensionRejected` naming the source.
   - add `public fun Manifest.capabilitiesOf(sourceId: String?): Set<Capability>` (the source's set, or the manifest's when the source has none, is unknown, or `sourceId` is null) and `public fun Manifest.defaultSource(): String? = sources.firstOrNull()?.id`.
3. `Runtime.kt`:
   - `load(..., sourceId: String? = null)` as the last parameter. Resolve once: no `sources` -> `null` (a passed id is ignored); a passed id not in `sources` -> `ExtensionRejected("${id}: unknown source $sourceId")`; null -> `defaultSource()`. Store it as `public val sourceId: String?`.
   - `call()` appends `JsonPrimitive(sourceId)` to `args` when `sourceId != null`. Check every method passes its full arity (all listed above already do; keep `feeds()` with no own args).
   - add `public suspend fun timedComments(id: String, fromSeconds: Double): TimedComments = call("timedComments", JsonPrimitive(id), JsonPrimitive(fromSeconds))`.
   - PRELUDE `http.fetch`: put `binary: true` in the request JSON only when `opts.binary === true`.
4. `Http.kt`: `HttpRequest` gains `val binary: Boolean = false` (last). `KtorFetcher`: `body = if (request.binary) Base64.encode(res.bodyAsBytes()) else res.bodyAsText()` (`kotlin.io.encoding.Base64`, opt in to `ExperimentalEncodingApi` if the compiler asks). `AllowlistedHttp`: a 301/302/303 hop builds `HttpRequest(next, headers = req.headers, binary = req.binary)`.
5. `Chat.kt`:
   - `ChatConnection` gains `public suspend fun sendBinary(frame: ByteArray): Unit = throw UnsupportedOperationException("binary frames")` (default body, so `UiShots.kt` and tests keep compiling).
   - `ChatConnector` (stays a `fun interface`) gains `public suspend fun connect(url: String, binary: Boolean): ChatConnection = if (binary) throw UnsupportedOperationException("binary frames") else connect(url)`.
   - `KtorChatConnector` overrides `connect(url, binary)`: when `binary`, `frames` carries `Base64.encode(...)` of every frame (`Frame.Binary` bytes; `Frame.Text` as its UTF-8 bytes) and `sendBinary` sends `Frame.Binary(true, frame)`; when not, today's behaviour. `connect(url)` calls `connect(url, false)`. Update the `ChatConnection` KDoc.
   - `chatSession`: `connector.connect(ep.url!!, ep.binary)`; send `ep.send` and `parsed.reply` with `if (ep.binary) conn.sendBinary(Base64.decode(it)) else conn.send(it)`.
   - `Library.hasChat(source: String, sourceId: String? = null)` uses `capabilitiesOf(sourceId)`; `Library.chat(source, itemId, sourceId: String? = null)` opens `openRuntime(source, sourceId)`.
6. `Repos.kt`: `Library.openRuntime(extensionId: String, sourceId: String? = null)` passes `sourceId` to `load`. Leave other callers as they are (they get the default source).
7. `PlayItem.kt`: `PlayItem` gains `val sourceId: String? = null` as its last field (in memory only, never stored; the source the item was listed under). Do not change the conversion functions.
8. Harness:
   - `Recording` gains `val sourceId: String? = null` (last). `record(..., sourceId: String? = null)`, `recordChatFrames`/`recordChatLive` gain the same; `replay` loads with `rec.sourceId`. Use named arguments for `ExtensionRuntime.load`.
   - `invoke` gains `"timedComments" -> json.encodeToJsonElement(timedComments(arg(0), args.getOrNull(1)?.toDouble() ?: 0.0))`.
   - `recordChatLive`: `connector.connect(ep.url!!, ep.binary)`, binary-aware send of `ep.send` and replies (same rule as `chatSession`); recorded batches are the base64 strings, so `replay` needs no change.
   - `Main.kt`: `record` and `record-chat` accept `--source=<id>`; update `USAGE` (mention that `--frames` lines are base64 for a binary endpoint).
   - `HarnessTest.kt`: (a) a bundle whose calls return their last argument shows the source id reaches `search`, `detail` and `feeds`, and a recording with `sourceId` replays; (b) `timedComments` records and replays; (c) a binary endpoint: a fake `ChatConnector` overriding `connect(url, binary)` and `sendBinary` gets the decoded `send` bytes and the extension gets base64 frames; (d) replay fails when a binary recording's output changes.
9. Fixtures (bundles are plain JS, no network; recordings are written by running the harness against the fixture, e.g. `harness/build/install/tyba-harness/bin/tyba-harness record harness/fixtures/fake-channel parts detail pt1`):
   - `fake-channel`: `minApi` 1.14.0, add `timed-comments` to `capabilities`. `detail("pt1")` returns 3 parts (`partsKind` parts, ids `pt1-1`..`pt1-3`, durations), `detail("ep1")` 4 episodes (`partsKind` episodes); `streams(id)` answers part ids like any item; `streams("up1")` adds a second subtitle with `format: "bcc"`; `timedComments(id, from)` returns deterministic comments in 60 s windows (`untilSeconds = from + 60`, none after 600 s), mixing scroll/top/bottom and colours; `chat("lvb")` returns a binary endpoint and `chatParse` decodes base64 frames for it. Re-record `streams.json`, add `parts.json`, `episodes.json`, `comments.json`; bump the `cases.size` floor in `fakeChannelFixtureReplays`. Keep every existing item id and output unchanged otherwise (`desktop/src/jvmTest/kotlin/shots/UiShots.kt` relies on them).
   - `fake-sources` (new, id `fake-sources`, name "Fake Sources", domain `fake-sources.example.com`, `minApi` 1.14.0): `sources` `videos` ("Fake Videos", search+feed+creator+detail+streams) and `live` ("Fake Live", search+feed+detail+streams+live); `search`/`feeds`/`feed` return items whose titles name the source id they got. Recordings `search-videos.json` and `search-live.json` (`--source=`). A test in `HarnessTest` replays the folder.
10. Docs:
   - ADR 0002: "API 1.14.0 (additive)" section: the bundle-side bullets and TS block above.
   - ADR 0010: "Amended by API 1.14.0": `ChatEndpoint.binary` (all frames base64 both ways, unambiguous for mixed sockets) and "how chat is shown: [ADR 0011](0011-timed-comments.md)".
   - ADR 0011 (new, "Status: accepted, 2026-11-18. Extends 0002 and 0010."): time-synced comments are an app feature drawn by the app on both platforms, not subtitles; windowed `timedComments(id, fromSeconds)`; the player's Comments control with Off / Side panel / Over the video, remembered per device (`player.comments`, default Side panel); live chat uses the same two modes; out of scope: posting, regular comments, filtering by keyword.
   - ADR 0012 (new): the host converts subtitles the engine cannot read to WebVTT: `Subtitle.format`, else URL suffix, else content sniffing; mpv reads vtt/srt/ass (ASS untouched), Media3 reads vtt/srt/ttml; everything else (bcc, ttml on desktop, ass on Android) becomes WebVTT; downloads store vtt/srt/ass as they are and convert the rest; a track that fails to convert is passed through as before.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ApiV14Test*' --tests '*ChatTest*' --tests '*RuntimeTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :extension-api:compileKotlinJvm :core:jvmTest :core:compileAndroidMain :harness:test :harness:installDist :ui:compileKotlinJvm :desktop:compileTestKotlinJvm
harness/build/install/tyba-harness/bin/tyba-harness replay harness/fixtures/fake-channel harness/fixtures/fake-sources
grep -q 'API_VERSION: String = "1.14.0"' extension-api/src/commonMain/kotlin/Api.kt
grep -q '@SerialName("timed-comments") TIMED_COMMENTS' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'data class SourceSpec' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'data class Part(' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'data class TimedComments' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'val binary: Boolean = false' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'fun Manifest.capabilitiesOf' core/src/commonMain/kotlin/extension/Compat.kt
grep -q 'suspend fun timedComments' core/src/commonMain/kotlin/extension/Runtime.kt
grep -q 'sendBinary' core/src/commonMain/kotlin/extension/Chat.kt
grep -q 'val sourceId: String? = null' core/src/commonMain/kotlin/library/PlayItem.kt
grep -q -- '--source=' harness/src/main/kotlin/Main.kt
grep -q 'API 1.14.0' docs/adr/0002-extension-format.md
test -f docs/adr/0011-timed-comments.md && test -f docs/adr/0012-subtitle-conversion.md
```

## Risks
- Cross-repo contract: `tyba-extensions` copies names and the TS block from ADR 0002. Do not rename after merge.
- The trailing source argument is positional: a call that forgets an optional argument shifts it. `ApiV14Test` must cover every runtime method's arity (a bundle that returns `arguments.length` and the last argument per function).
- `UiShots.kt` implements `ChatConnection` and installs `fake-channel`; the default bodies keep it compiling. Do not edit `UiShots.kt` here (002.1 owns it next wave).
- Re-recording `fake-channel/tests/streams.json` is expected; any other changed recording means you changed existing fixture output, which breaks the UI shots.
