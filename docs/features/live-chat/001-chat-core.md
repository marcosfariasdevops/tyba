---
id: 001.1
title: Live chat core - ADR 0010, extension API 1.9.0, chat session over ktor WebSockets, harness record-chat and chat replay
wave: 001
depends_on: []
---

## Goal
Grill decisions 1, 2, 6, 7, 8, 9: the contract and engine side of read-only live chat. Bump `:extension-api` to 1.9.0 (additive): a `chat` capability and two one-shot bundle calls, `chat(id)` (where to connect, what to send first) and `chatParse(frames)` (a batch of received text frames to messages, plus frames to send back). The app owns the socket: core opens it with Ktor's client WebSockets, gates the URL (`wss` only, host in the manifest `domains` plus the user's grants), batches incoming frames into `chatParse`, sends the replies, reconnects with bounded backoff and stops when the collector is cancelled (the player leaves the item). The harness gets `record-chat` and replays chat recordings offline. The UI comes in 002.1.

## Scope
In: `Api.kt` (version, capability, chat models), `Compat.kt`, `Runtime.kt`, `Http.kt` (only if you put the URL check there; see step 3), a new core `extension/Chat.kt`, `Library.kt` (one constructor parameter), core tests, the harness (`Harness.kt`, `Main.kt`, `HarnessTest.kt`), the fake-channel fixture, ADR 0010, the ADR 0002 addendum.
Not in: any UI (002.1), the Twitch/Kick extensions and `sdk/tyba.d.ts` (other repo, second batch), YouTube polling chat, sending messages, login, third-party emotes, message deletions/subs/raids, VOD chat replay.

## The contract (copy exactly; the other repo copies the TS shape from ADR 0010)
```kotlin
// Api.kt
public const val API_VERSION: String = "1.9.0"
// Capability gains, as its last entry:
@SerialName("chat") CHAT,

/** Where the host opens the chat socket (API 1.9.0): a `wss://` URL on an allowed host, and text frames to send right after connecting. */
@Serializable
public data class ChatEndpoint(val url: String, val send: List<String> = emptyList())

/** A user badge (moderator, subscriber, ...). [image]: a URL the host loads like a thumbnail; null shows [name] as a small label. */
@Serializable
public data class ChatBadge(val name: String, val image: String? = null)

@Serializable
public data class ChatEmote(val name: String, val image: String)

/** One run of a message: exactly one of [text] or [emote] is set. */
@Serializable
public data class ChatPart(val text: String? = null, val emote: ChatEmote? = null)

/** [color]: the author's colour as `#RRGGBB`, null for the host's default. */
@Serializable
public data class ChatMessage(
    val id: String,
    val author: String,
    val color: String? = null,
    val badges: List<ChatBadge> = emptyList(),
    val parts: List<ChatPart> = emptyList(),
    val timeMillis: Long,
)

/** What `chatParse(frames)` returns: the messages in those frames, and text frames to send back (e.g. an IRC PONG). */
@Serializable
public data class ChatBatch(val messages: List<ChatMessage> = emptyList(), val reply: List<String> = emptyList())
```
TS shape for ADR 0010 (the second batch pastes it into `sdk/tyba.d.ts`):
```ts
interface ChatEndpoint { url: string; send?: string[] }
interface ChatBadge { name: string; image?: string | null }
interface ChatEmote { name: string; image: string }
type ChatPart = { text: string } | { emote: ChatEmote };
interface ChatMessage { id: string; author: string; color?: string | null; badges?: ChatBadge[]; parts: ChatPart[]; timeMillis: number }
interface ChatBatch { messages?: ChatMessage[]; reply?: string[] }
// Extension gains:
chat?(id: string): Promise<ChatEndpoint>;
chatParse?(frames: string[]): Promise<ChatBatch>;
// manifest capability: "chat" (needs "minApi": "1.9.0")
```

## Files
- `extension-api/src/commonMain/kotlin/Api.kt`
- `core/src/commonMain/kotlin/extension/Compat.kt`
- `core/src/commonMain/kotlin/extension/Runtime.kt`
- `core/src/commonMain/kotlin/extension/Chat.kt` (new)
- `core/src/commonMain/kotlin/library/Library.kt`
- `core/src/commonTest/kotlin/extension/ChatTest.kt` (new)
- `harness/src/main/kotlin/Harness.kt`
- `harness/src/main/kotlin/Main.kt`
- `harness/src/test/kotlin/HarnessTest.kt`
- `harness/fixtures/fake-channel/manifest.json`
- `harness/fixtures/fake-channel/dist/index.js`
- `harness/fixtures/fake-channel/chat-frames.txt` (new)
- `harness/fixtures/fake-channel/tests/chat.json` (new, written by the harness)
- `docs/adr/0010-live-chat.md` (new)
- `docs/adr/0002-extension-format.md`

## Steps
Context: read `AGENTS.md`, `docs/features/live-chat/grill.md`, `docs/adr/0002-extension-format.md` (the 1.x sections are the style), `docs/adr/0005-user-granted-domains.md`, `docs/adr/0008-return-youtube-dislike.md` (ADR format), `extension-api/src/commonMain/kotlin/Api.kt`, `core/src/commonMain/kotlin/extension/{Runtime.kt,Http.kt,Compat.kt,Repos.kt}` (`openRuntime`), `core/src/commonMain/kotlin/library/{Library.kt,Browse.kt}`, `core/src/commonTest/kotlin/extension/{ApiV13Test.kt,Fixtures.kt}`, `harness/src/main/kotlin/{Harness.kt,Main.kt}`, `harness/src/test/kotlin/HarnessTest.kt`, `harness/fixtures/fake-channel/dist/index.js`. `:core` and `:extension-api` use explicit API mode: every public declaration needs `public`. Ktor's client WebSockets plugin (`io.ktor.client.plugins.websocket.*`) ships inside `ktor-client-core` 3.6.1 and the OkHttp engine supports it, so no new dependency: do not edit `gradle/libs.versions.toml` or any `build.gradle.kts` (if compilation proves otherwise, add `ktor-client-websockets` with `version.ref = "ktor"` to the catalog and core's `commonMain` and say so in the commit). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Api.kt`: `API_VERSION = "1.9.0"`; add `CHAT` as the last `Capability`; add the five chat classes from the contract (put them after `Segment`), with their KDoc.
2. `Compat.kt`:
   - make `ExtensionRejected` `public open class` (step 3 subclasses it);
   - in `requireLoadable`, after the segments rule: `if (Capability.CHAT in m.capabilities && semver(m.minApi) < semver("1.9.0")) throw ExtensionRejected("${m.id} declares chat but targets API ${m.minApi}; chat needs 1.9.0")` (use the private `compareTo` already in the file). Why: a pre-1.9 host cannot decode the `chat` capability at all, so an extension that declares it must say it needs 1.9.0.
3. `core/src/commonMain/kotlin/extension/Chat.kt` (new, package `io.gitlab.marcosfariasdev.tyba.core.extension`):
   ```kotlin
   public class ChatUrlRejected(message: String) : ExtensionRejected(message)

   /** A chat socket URL is allowed when it is `wss` and its host is one of [domains] or a subdomain of one (same host rule as [isAllowed]). */
   public fun isAllowedChatUrl(url: Url, domains: List<String>): Boolean

   /** An open chat socket: [frames] are the text frames received (closed when the socket drops); binary frames are ignored. */
   public interface ChatConnection {
       public val frames: ReceiveChannel<String>
       public suspend fun send(frame: String)
       public suspend fun close()
   }

   public fun interface ChatConnector {
       public suspend fun connect(url: String): ChatConnection
   }

   /** Ktor WebSockets on the platform engine (OkHttp). The client is created on first use. */
   public class KtorChatConnector(client: () -> HttpClient = { HttpClient { install(WebSockets) } }) : ChatConnector

   public const val CHAT_BATCH_MILLIS: Long = 250
   public const val CHAT_BATCH_MAX: Int = 100
   public const val CHAT_BUFFER: Int = 500
   public val CHAT_BACKOFF_MILLIS: List<Long> = listOf(1_000, 2_000, 5_000, 10_000, 30_000)
   public const val CHAT_MAX_FAILURES: Int = 8

   /** Waits for one frame, then takes more for up to [windowMillis] or until [max] frames. Null when the channel closed before any frame. */
   public suspend fun ReceiveChannel<String>.nextBatch(windowMillis: Long = CHAT_BATCH_MILLIS, max: Int = CHAT_BATCH_MAX): List<String>?

   /** [old] + [new] without messages whose id is already in [old], keeping the last [max]. */
   public fun appendChat(old: List<ChatMessage>, new: List<ChatMessage>, max: Int = CHAT_BUFFER): List<ChatMessage>

   public sealed interface ChatEvent {
       public data object Connecting : ChatEvent
       public data object Connected : ChatEvent
       public data class Messages(val messages: List<ChatMessage>) : ChatEvent
       public data class Reconnecting(val inMillis: Long, val reason: String) : ChatEvent
       public data class Failed(val reason: String) : ChatEvent
   }

   /** Runs chat for [itemId] on [rt] until cancelled or [Failed]. Does not close [rt]. */
   public fun chatSession(
       rt: ExtensionRuntime, itemId: String, connector: ChatConnector,
       backoffMillis: List<Long> = CHAT_BACKOFF_MILLIS, maxFailures: Int = CHAT_MAX_FAILURES,
   ): Flow<ChatEvent>

   /** True when [source] is installed and declares [Capability.CHAT]. */
   public suspend fun Library.hasChat(source: String): Boolean

   /** Chat for one item: opens the source's runtime, runs [chatSession] with [Library.chatConnector], closes the runtime when the flow ends. Emits [ChatEvent.Failed] when the source is not installed. */
   public fun Library.chat(source: String, itemId: String): Flow<ChatEvent>
   ```
   Rules:
   - `isAllowedChatUrl`: `url.protocol.name == "wss"`, then the same host comparison as `isAllowed` in `Http.kt` (lowercase, trim trailing dot, equal or `.domain` suffix). Do not change `isAllowed` (it must keep refusing `wss` for `http`).
   - `KtorChatConnector.connect`: `val s = client.webSocketSession(url)`; `frames` = `s.produce { for (f in s.incoming) if (f is Frame.Text) send(f.readText()) }` (opt in to `ExperimentalCoroutinesApi` if needed); `send` = `s.send(Frame.Text(frame))`; `close` = `s.close()`. Hold the client in a `by lazy` from the lambda so building a `Library` in tests never creates an OkHttp client.
   - `nextBatch`: `receiveCatching().getOrNull() ?: return null`, then inside `withTimeoutOrNull(windowMillis)` keep `receiveCatching().getOrNull() ?: break` until `max`.
   - `appendChat`: `val seen = old.mapTo(HashSet()) { it.id }; (old + new.filter { it.id !in seen }).takeLast(max)`. The UI keys its list by id, so ids must be unique in the buffer.
   - `chatSession`: build it with `channelFlow` (not `flow`: the body catches exceptions around code that emits, which would break `flow`'s exception transparency). Loop: `send(Connecting)`; `val ep = rt.chat(itemId)`; `val conn = connector.connect(ep.url)`; inside `try { ... } finally { withContext(NonCancellable) { runCatching { conn.close() } } }`: send each `ep.send` frame, `send(Connected)`, then `while (true) { val batch = conn.frames.nextBatch() ?: break; val parsed = rt.chatParse(batch); parsed.reply.forEach { conn.send(it) }; delivered = true; if (parsed.messages.isNotEmpty()) send(Messages(parsed.messages)) }`; a clean close has reason `"connection closed"`. Rethrow `CancellationException`; on `ChatUrlRejected` send `Failed(message)` and stop (not transient); any other exception (from `chat`, `connect`, `chatParse`, `send`) becomes the reason. After a connection: if `delivered`, reset `failures` to 0; then `failures++`; if `failures > maxFailures` send `Failed(reason)` and stop; else `val wait = backoffMillis[minOf(failures - 1, backoffMillis.lastIndex)]`, `send(Reconnecting(wait, reason))`, `delay(wait)`, loop (calling `rt.chat` again: Kick resolves the chatroom and Twitch picks a nick per connect).
   - `Library.chat`: `flow { val rt = openRuntime(source) ?: run { emit(ChatEvent.Failed("extension not installed: $source")); return@flow }; rt.use { emitAll(chatSession(it, itemId, chatConnector)) } }`.
   - `Library.hasChat`: `db.extensions().installed(source)?.parsedManifest()?.capabilities?.contains(Capability.CHAT) == true`.
4. `Runtime.kt`:
   - keep the allowlist: add `public val allowedDomains: List<String>` to the private constructor, passed `ext.manifest.domains + grantedDomains` from `load`.
   - `public suspend fun chat(id: String): ChatEndpoint` = `call<ChatEndpoint>("chat", JsonPrimitive(id))`, then `val url = runCatching { Url(ep.url) }.getOrNull()`; if null or `!isAllowedChatUrl(url, allowedDomains)` throw `ChatUrlRejected("${manifest.id}.chat: socket not allowed: ${ep.url}")`; return `ep.copy(url = url.toString())` (re-serialized from the parse that was checked, like `AllowlistedHttp`).
   - `public suspend fun chatParse(frames: List<String>): ChatBatch` = `call("chatParse", lenientJson.encodeToJsonElement(frames))` (one argument: the array). The 30 s call timeout applies to both.
5. `Library.kt`: add `public val chatConnector: ChatConnector = KtorChatConnector(),` as the LAST constructor parameter (callers use named arguments; tests and `UiShots` pass a scripted one).
6. `ChatTest.kt` (new, `core/src/commonTest/kotlin/extension/`, style of `ApiV13Test`; manifests via `manifest(...).copy(capabilities = setOf(Capability.CHAT))` as needed):
   - `apiGate`: `minApi` `"1.9.0"` loads, `"1.10.0"` throws; a chat manifest with `minApi = "1.8.0"` throws, with `"1.9.0"` loads; `lenientJson` decodes `"capabilities":["chat"]` to `CHAT`.
   - `chatUrlRule`: for domains `["twitch.tv"]`: `wss://irc-ws.chat.twitch.tv` and `wss://twitch.tv/x` true; `ws://irc-ws.chat.twitch.tv`, `https://irc-ws.chat.twitch.tv`, `wss://eviltwitch.tv`, `wss://twitch.tv.evil.com` false.
   - `runtimeChat`: a bundle whose `chat(id)` returns `{ url: "wss://chat.example.org/" + id, send: ["HI " + id] }` gives that endpoint; one returning `ws://chat.example.org` or `wss://other.net` throws `ChatUrlRejected`; with `manifest(domains = emptyList(), userDomains = true)` and grant `"peer.example"`, `wss://peer.example/c` is allowed.
   - `runtimeChatParse`: a bundle whose `chatParse(frames)` maps each frame to a message (`id` = frame, `author` "a", `color` "#112233", one badge `{name:"moderator"}`, parts `[{text:"hi "},{emote:{name:"wave",image:"https://example.org/wave.png"}}]`, `timeMillis` 5) and returns `reply: ["PONG"]` decodes to the expected `ChatBatch`; a bundle returning `{}` gives `ChatBatch()`.
   - `nextBatch`: a `Channel<String>` with 3 frames sent then closed gives `[a,b,c]` then null; with `max = 2` gives `[a,b]` then `[c]`; under `runTest` a frame sent after `windowMillis` lands in the next batch.
   - `appendChat`: dedupes by id and keeps the last `max`.
   - `sessionRuns`: a scripted `ChatConnector` backed by `Channel<String>`s, recording every `connect` URL and every sent frame; the bundle from `runtimeChatParse` plus `chat` above, and `chatParse` replying `PONG` to a `PING` frame. Collect `chatSession(...)` with `take(...)`/`toList` under `runTest`: events start `Connecting, Connected, Messages`; the sent frames are `["HI lv1", "PONG"]`; closing the frames channel gives `Reconnecting(1_000, "connection closed")` then a second connect; a connector that always throws gives `maxFailures` `Reconnecting` events then `Failed`; a `chat` returning `ws://...` gives `Connecting, Failed` and no connect; cancelling the collector calls `close()` on the open connection. Load runtimes with `ExtensionRuntime.load(VerifiedExtension(m, code), { error("no http") }, MemoryStore())`.
7. Fake fixture (`harness/fixtures/fake-channel/`, deterministic, no network, not a source; ADR 0003 does not apply):
   - `manifest.json`: add `"chat"` to `capabilities` and set `"minApi":"1.9.0"`. Keep it one line.
   - `dist/index.js`: add to the extension object (keep everything else unchanged):
     ```js
     chat(id) {
       if (!/^lv\d+$/.test(id)) throw new Error("fake-channel: no chat for " + id);
       return { url: "wss://chat.fake-channel.example.com/" + id, send: ["JOIN " + id] };
     },
     chatParse(frames) {
       const messages = [], reply = [];
       for (const f of frames) {
         if (f === "PING") { reply.push("PONG"); continue; }
         const m = /^MSG (\S+) (\d+) (\S+) (\S+) (.*)$/.exec(f);
         if (!m) continue;
         const [, id, time, author, color, text] = m;
         const parts = text.split(/(:[a-z]+:)/).filter((s) => s !== "").map((s) => {
           const e = /^:([a-z]+):$/.exec(s);
           return e ? { emote: { name: e[1], image: BASE + "emote/" + e[1] + ".png" } } : { text: s };
         });
         const badges = author.startsWith("mod_") ? [{ name: "moderator", image: BASE + "badge/moderator.png" }]
           : author.startsWith("sub_") ? [{ name: "subscriber" }] : [];
         messages.push(Object.assign({ id, author, badges, parts, timeMillis: Number(time) }, color === "-" ? {} : { color }));
       }
       return { messages, reply };
     },
     ```
   - `chat-frames.txt` (new): one text frame per line; a blank line ends a batch. Exactly:
     ```
     :tmi.fake welcome
     MSG m1 1763300000000 viewer_one #1E90FF hello chat
     MSG m2 1763300001000 mod_anna #FF4500 welcome everyone :wave:
     PING

     MSG m3 1763300002000 sub_bo - nice stream :heart: :wave:
     MSG m4 1763300003000 viewer_two #9ACD32 what game is this?
     ```
8. Harness (`Harness.kt`):
   - `Recording` gains, as its last fields, `val chatBatches: List<List<String>> = emptyList()` and `val chatOutputs: List<JsonElement> = emptyList()`. The harness `json` does not encode defaults, so every existing recording stays byte-identical.
   - `invoke`: add `"chat" -> json.encodeToJsonElement(chat(arg(0)))`.
   - `suspend fun recordChatFrames(ext: VerifiedExtension, itemId: String, batches: List<List<String>>, live: HttpFetcher, grants: List<String> = emptyList()): Recording`: one runtime (tapped fetcher as in `record`); `output = invoke("chat", listOf(itemId))`; each batch goes to `chatParse`, its result encoded into `chatOutputs`; returns `Recording("chat", listOf(itemId), exchanges, output, grants, batches, outputs)`.
   - `suspend fun recordChatLive(ext: VerifiedExtension, itemId: String, seconds: Int, connector: ChatConnector, live: HttpFetcher, grants: List<String> = emptyList()): Recording`: same, but connects to the endpoint with `connector`, sends `send`, and for `seconds` (`withTimeoutOrNull`) takes `nextBatch()` batches, parses each, sends `reply` back and records batch and output; closes the connection in `finally`. Share the parse-and-record part with `recordChatFrames`.
   - `replay`: keep one runtime for the whole recording (`use { rt -> ... }`): compare the call's output as today, then fail with `ReplayFailure("chat recording has ${b} batches but ${o} outputs")` if the sizes differ, then feed each batch to `rt.chatParse` and compare with `chatOutputs[i]`, failing with `ReplayFailure("chat batch ${i + 1} changed\n--- recorded\n...\n--- now\n...")`.
9. `Main.kt`: add to `USAGE` and to `run`:
   `record-chat [--grant=<host>]... [--seconds=<n>] [--frames=<file>] <ext-dir> <name> <item-id>` "connect to the item's chat and record what arrives for n seconds (default 30), or parse the frames in <file> instead (one per line, a blank line ends a batch); saves tests/<name>.json". Parse leading `--` options in any order; without `--frames` use `recordChatLive(..., KtorChatConnector(), KtorFetcher(), grants)`; print `wrote <file> (<n> batches, <m> messages)`.
10. Record the fixture: `ANDROID_HOME=... ./gradlew :harness:installDist`, then `harness/build/install/tyba-harness/bin/tyba-harness record-chat --frames=harness/fixtures/fake-channel/chat-frames.txt harness/fixtures/fake-channel chat lv0`. Check `tests/chat.json` has 2 batches, 4 messages and a `"PONG"` reply; then `replay harness/fixtures/fake-channel` must pass every recording.
11. `HarnessTest.kt`: `fakeChannelFixtureReplays` now expects `cases.size >= 14`. Add `chatRecordsAndReplays`: `recordChatFrames` on the fixture with two batches, a JSON round-trip, then `replay` passes; changing one recorded output (e.g. replace the first `chatOutputs` element with `JsonObject(emptyMap())`) makes `replay` throw `ReplayFailure`. Add `chatLiveRecordSendsReplies`: `recordChatLive` with a scripted `ChatConnector` (a `Channel` pre-filled with `"PING"` and one `MSG` line, then closed) and `seconds = 5`: the connector received `"JOIN lv0"` then `"PONG"`, and the recording has one message.
12. `docs/adr/0010-live-chat.md` (new; format of 0008: `Status: accepted, 2026-11-18. Extends [0002](0002-extension-format.md) and [0005](0005-user-granted-domains.md).`, then Context, Decision, Consequences):
    - Context: read-only live chat for Twitch (anonymous IRC over WebSocket, `wss://irc-ws.chat.twitch.tv`, nick `justinfan<digits>`) and Kick (public Pusher WebSocket); extensions run one-shot calls in QuickJS with a 30 s timeout and have no sockets; YouTube live chat (HTTP polling) must fit later.
    - Decision: the app owns the socket, the extension owns the protocol: `chat(id)` -> `ChatEndpoint`, `chatParse(frames)` -> `ChatBatch`, batched (up to 100 frames or 250 ms), replies sent back on the socket; the URL must be `wss` and its host must pass the same allowlist as `http` (manifest `domains` + user grants); the app reconnects with backoff 1, 2, 5, 10, 30 s, calling `chat` again each time, gives up after 8 failed connections in a row, and stops when the player leaves the item; one runtime per chat session, so an extension may keep state between `chatParse` calls; read-only: no sending, no login, no deletions, subs, raids or third-party emotes; live items only.
    - The exact TS shape from the contract section above, verbatim.
    - Later, additive: YouTube polling can add an optional `ChatEndpoint.pollMillis` with `url` left empty, the host then calls `chatParse([])` on that interval and the extension fetches through `http`; that is a minor bump, not a break.
    - Tests: the harness `record-chat` records `chat`'s output, the received frames per batch and each `chatParse` output; `replay` feeds the frames back. No live socket in tests.
    - Consequences: an extension that declares `chat` needs `minApi` 1.9.0 (older hosts cannot decode the capability); Kick needs Pusher's host (e.g. `pusher.com`) in its `domains`, which asks the user to approve the new domain on update; emote and badge images load like thumbnails and are not gated by `domains`.
13. `docs/adr/0002-extension-format.md`: append `## API 1.9.0 (additive)`: capability `chat`; the bundle may implement `chat(id)` -> `{url, send}` and `chatParse(frames)` -> `{messages, reply}`; message shape in one line; details and gating in [ADR 0010](0010-live-chat.md); "an extension that declares `chat` needs `minApi` 1.9.0; older extensions still load".

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ChatTest*' --tests '*ApiV13Test*' --tests '*RuntimeTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :extension-api:compileKotlinJvm :core:jvmTest :core:compileAndroidMain :harness:test :harness:installDist :ui:compileKotlinJvm :desktop:compileTestKotlinJvm
harness/build/install/tyba-harness/bin/tyba-harness replay harness/fixtures/fake-channel
grep -q 'API_VERSION: String = "1.9.0"' extension-api/src/commonMain/kotlin/Api.kt
grep -q '@SerialName("chat") CHAT' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'data class ChatMessage' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'fun chatSession' core/src/commonMain/kotlin/extension/Chat.kt
grep -q 'fun isAllowedChatUrl' core/src/commonMain/kotlin/extension/Chat.kt
grep -q 'suspend fun chatParse' core/src/commonMain/kotlin/extension/Runtime.kt
grep -q 'chatConnector' core/src/commonMain/kotlin/library/Library.kt
grep -q 'record-chat' harness/src/main/kotlin/Main.kt
grep -q '"chat"' harness/fixtures/fake-channel/manifest.json
grep -q '"PONG"' harness/fixtures/fake-channel/tests/chat.json
grep -q 'chatParse?(frames: string\[\]): Promise<ChatBatch>' docs/adr/0010-live-chat.md
grep -q '## API 1.9.0' docs/adr/0002-extension-format.md
```

## Risks
- Cross-repo coupling: tyba-extensions copies the TS shape and the `chat`/`chatParse` names from ADR 0010 and replays its chat recordings with this repo's harness. Do not rename fields after merge without a matching change there.
- Making the fixture's `minApi` 1.9.0 is required by the new chat rule; `desktop/src/jvmTest/kotlin/shots/UiShots.kt` installs the fixture manifest, which still loads on a 1.9.0 host. Do not edit `UiShots.kt` here (002.1 owns it).
- The grill's "no fake socket" is about extension tests (they replay recorded frames). Core's session and the harness live recorder are still tested with an in-memory `ChatConnector`; `KtorChatConnector` itself is a thin wrapper and is not exercised offline.
- `chatSession` uses virtual time for backoff and batching under `runTest`, but runtime calls run on `Dispatchers.Default` in real time; keep test bundles synchronous and fast.
- WebSockets in `ktor-client-core`: if the OkHttp engine refuses `wss` upgrades at runtime, that shows up only in a live `record-chat`; it does not affect the acceptance.
