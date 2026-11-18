---
id: 001.1
title: Extension API 1.2.0 - members-only flag, creator tabs, playlists, community posts; runtime, harness and a fake extension
wave: 001
depends_on: []
---

## Goal
Grill Q1-Q4, contract side. Bump `:extension-api` to 1.2.0 (additive, ADR 0002) so an extension can flag members-only items, report which channel tabs exist (Videos, Shorts, Live, Playlists, Community), page each tab, page a playlist, and return read-only community posts. Wire the new calls through `ExtensionRuntime` and the harness, and add a deterministic fake extension (no network) so the UI waves can be built and screenshotted without the real YouTube extension. The tyba-extensions repo implements the same contract in its own plan, so the shapes below are the source of truth: copy them exactly.

## Scope
In: `Api.kt`, `ExtensionRuntime`, harness `invoke`, the fake-extension fixture with its recordings, tests, an ADR 0002 addendum.
Not in: the database, `:core` library functions (`Channel.kt`, `Feed.kt`, `Browse.kt`: 002.1), UI, the YouTube/PeerTube extensions (tyba-extensions repo). No new `Capability`: the tabs a creator has are reported per creator in `Creator.tabs`, so the manifest format does not change.

## Files
- `extension-api/src/commonMain/kotlin/Api.kt`
- `core/src/commonMain/kotlin/extension/Runtime.kt`
- `core/src/commonTest/kotlin/extension/TabsApiTest.kt` (new)
- `core/src/commonTest/kotlin/extension/SegmentsApiTest.kt`
- `harness/src/main/kotlin/Harness.kt`
- `harness/src/test/kotlin/HarnessTest.kt`
- `harness/fixtures/fake-channel/manifest.json` (new)
- `harness/fixtures/fake-channel/dist/index.js` (new)
- `harness/fixtures/fake-channel/tests/` (new, recordings written by the harness)
- `docs/adr/0002-extension-format.md`

## Steps
Context: read `AGENTS.md`, `docs/adr/0002-extension-format.md` (bundle contract, API 1.1.0 section), `extension-api/src/commonMain/kotlin/Api.kt`, `core/src/commonMain/kotlin/extension/Runtime.kt` (`call`, `js()`), `core/src/commonMain/kotlin/extension/Compat.kt` (`requireLoadable`), `core/src/commonTest/kotlin/extension/RuntimeTest.kt` and `SegmentsApiTest.kt` (how bundles are loaded in tests), `harness/src/main/kotlin/Harness.kt` and `Main.kt` (`invoke`, `record`, `replay`, `ExtensionDir`: `manifest.json`, `dist/index.js`, `tests/*.json`), `harness/src/test/kotlin/HarnessTest.kt`. Explicit API mode (every public declaration needs `public`). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Api.kt`: `API_VERSION = "1.2.0"` and these additions (all new fields have defaults, so 1.0/1.1 extensions decode unchanged):
   ```kotlin
   @Serializable
   public enum class CreatorTab {
       @SerialName("videos") VIDEOS,
       @SerialName("shorts") SHORTS,
       @SerialName("live") LIVE,
       @SerialName("playlists") PLAYLISTS,
       @SerialName("community") COMMUNITY,
   }

   // Item gains, as its last field:
   val membersOnly: Boolean = false,

   // Creator gains, as its last field:
   /** Tabs this creator has content in, in display order. Empty (1.0/1.1 extensions): the host shows Videos only, from uploads(). */
   val tabs: List<CreatorTab> = emptyList(),

   @Serializable
   public data class PlaylistRef(
       val id: String,
       val title: String,
       val url: String,
       val thumbnail: String? = null,
       val itemCount: Long? = null,
       val creator: CreatorRef? = null,
   )

   @Serializable
   public data class PollChoice(val text: String, val votePercent: Double? = null, val image: String? = null)

   @Serializable
   public data class Poll(val choices: List<PollChoice>, val totalVotes: Long? = null)

   /** A read-only community post. [video]: an embedded video, opened like any item. [votePercent] is 0..100, null when the source hides results. */
   @Serializable
   public data class Post(
       val id: String,
       val url: String,
       val creator: CreatorRef? = null,
       val text: String = "",
       val publishedAtMillis: Long? = null,
       val images: List<String> = emptyList(),
       val likes: Long? = null,
       val comments: Long? = null,
       val video: Item? = null,
       val poll: Poll? = null,
       val membersOnly: Boolean = false,
   )
   ```
   New bundle functions (each may be async, returns plain JSON):
   - `tabItems(creatorId, tab, cursor)` -> `Page<Item>`; `tab` is `"shorts"` or `"live"` only. Videos stays `uploads(creatorId, cursor)`.
   - `playlists(creatorId, cursor)` -> `Page<PlaylistRef>`.
   - `playlist(playlistId, cursor)` -> `Page<Item>`.
   - `posts(creatorId, cursor)` -> `Page<Post>`.
   An extension lists a tab in `Creator.tabs` only when it implements the matching function and the creator has content there.
2. `Runtime.kt`: add, next to `uploads`:
   ```kotlin
   public suspend fun tabItems(creatorId: String, tab: CreatorTab, cursor: String? = null): Page<Item>  // require(tab == SHORTS || tab == LIVE); passes the tab's serial name ("shorts"/"live")
   public suspend fun playlists(creatorId: String, cursor: String? = null): Page<PlaylistRef>
   public suspend fun playlist(playlistId: String, cursor: String? = null): Page<Item>
   public suspend fun posts(creatorId: String, cursor: String? = null): Page<Post>
   ```
   Encode the tab with `lenientJson.encodeToJsonElement(CreatorTab.serializer(), tab)` so the wire name comes from `@SerialName`.
3. `SegmentsApiTest.kt`: its "newer minApi is refused" case uses `"1.2.0"`, which is now loadable; change it to `"1.3.0"`.
4. `TabsApiTest.kt` (new, same style as `SegmentsApiTest`/`RuntimeTest`): a bundle implementing all four calls plus `creator` and `uploads`:
   - a 1.2.0 manifest passes `requireLoadable`; a 1.0.0 manifest still does; `"1.3.0"` is refused.
   - `creator` with `tabs: ["videos","shorts","live","playlists","community"]` decodes to the five enum values in order; a creator JSON without `tabs` decodes to `emptyList()`.
   - an item with `membersOnly: true` decodes to `true`; one without the key to `false`.
   - `tabItems(id, CreatorTab.LIVE)` reaches JS with the string `"live"` (the bundle echoes the tab into the item title; assert it); `tabItems(id, CreatorTab.PLAYLISTS)` throws `IllegalArgumentException` without calling JS.
   - `playlists`, `playlist`, `posts` decode a full `PlaylistRef` and a `Post` with images, likes, comments, an embedded `video` item and a `poll` with two choices (one `votePercent` null).
5. `Harness.kt` `invoke`: add `"tabItems"` (`arg(0)`, `arg(1)` decoded with `json.decodeFromString<CreatorTab>("\"${arg(1)}\"")`, `args.getOrNull(2)`), `"playlists"`, `"playlist"`, `"posts"` (id + optional cursor), same pattern as `uploads`. The CLI already passes `-` as a null arg, so `tyba-harness record <dir> <name> tabItems UC123 shorts -` works with no `Main.kt` change.
6. Fake extension fixture `harness/fixtures/fake-channel/` (not a source: it makes no HTTP calls and returns fixed data; ADR 0003 is about scrapers):
   - `manifest.json`: `{"id":"fake-channel","name":"Fake Channel","version":"1.0.0","minApi":"1.2.0","domains":["fake-channel.example.com"],"capabilities":["search","creator","detail","streams"]}`.
   - `dist/index.js`: a plain script setting `globalThis.extension`, starting with a comment saying it is the deterministic fixture for tests and `scripts/shots.sh`, and how to load it in a dev build (`tyba-harness index <out> <key> harness/fixtures/fake-channel`, serve `<out>` on `http://localhost:<port>/`, add `http://localhost:<port>/index.json` as a repo). No `Date.now()` or randomness: timestamps are fixed constants (e.g. `1763300000000` minus multiples of an hour), so replays are stable. Thumbnails/images are `https://fake-channel.example.com/...` URLs (they fail offline and the UI shows its fallback; that is fine). Behaviour:
     - `creator("fc-full")`: name `"Fake Channel"`, url, avatar, banner, description, `subscribers: 1250000`, `tabs` = all five in the enum order. `creator("fc-plain")`: no `tabs` key (the legacy path). `creator("fc-shorts")`: `tabs: ["shorts"]` only. `creator("dead")` throws `Error("gone")`.
     - `uploads(id, cursor)`: page 1 has 6 video items (items 2 and 5 `membersOnly: true`, durations set, `creator: {id, name: "Fake Channel"}`) and `nextCursor: "p2"`; with `"p2"` 3 more and no cursor.
     - `tabItems(id, "shorts", cursor)`: 8 video items with `durationSeconds` under 60, one page. `tabItems(id, "live", cursor)`: 1 item `type: "live"` (no duration) then 4 past streams `type: "video"`, one page. Any other tab throws.
     - `playlists(id, cursor)`: 4 `PlaylistRef`s (`itemCount` 3, 12, 40 and null). `playlist(playlistId, cursor)`: 3 items, the second `membersOnly: true`.
     - `posts(id, cursor)`: page 1 has 4 posts and `nextCursor: "p2"`: text only (a long multi-line text), text + 2 images, text + embedded `video` item, a poll with 3 choices and `votePercent` 52.5, 30, 17.5 and `totalVotes: 2048`; each with `likes` and `comments`; one `membersOnly: true`. Page `"p2"`: 1 text post, a poll whose choices have no `votePercent`, no cursor.
     - `search(query, cursor)`: 4 items whose title contains the query, one `membersOnly: true`, creator `{ id: "fc-shorts", name: "Shorts Only" }` (not subscribed in the shots seed, so the subscribe dialog can be shot). `creator("fc-shorts")` has name `"Shorts Only"`.
     - `detail(id)`: `{ item: <the matching item or a generic one>, description: "Fixture item", views: 1234 }`.
     - `streams(id)`: for a members-only id throws `Error("Join this channel to get access to members-only content")`; otherwise `{ streams: [{ url: "https://fake-channel.example.com/" + id + ".mp4", kind: "progressive", height: 720 }] }`.
   - `tests/`: after `./gradlew :harness:installDist`, record with `H=harness/build/install/tyba-harness/bin/tyba-harness; D=harness/fixtures/fake-channel` (no network is touched, so every recording has `exchanges: []`): `$H record $D creator-full creator fc-full`, `creator-plain creator fc-plain`, `uploads uploads fc-full -`, `uploads-next uploads fc-full p2`, `shorts tabItems fc-full shorts -`, `live tabItems fc-full live -`, `playlists playlists fc-full -`, `playlist playlist pl1 -`, `posts posts fc-full -`, `posts-next posts fc-full p2`, `search search cats -`, `streams streams <a normal item id>` (the members-only `streams` call throws, so it has no recording; `TabsApiTest` or the UI covers it).
7. `HarnessTest.kt`: `fakeChannelFixtureReplays`: for every `fixtures/fake-channel/tests/*.json` (Gradle runs harness tests from the `harness/` dir), `replay(ExtensionDir(File("fixtures/fake-channel")).load(), json.decodeFromString(it.readText()))`; assert at least 10 cases ran.
8. `docs/adr/0002-extension-format.md`: append `## API 1.2.0 (additive)` in the style of the 1.1.0 section: `Item.membersOnly`, `Creator.tabs` (empty = Videos only via `uploads`), the four bundle functions with their return types, `PlaylistRef`/`Post`/`Poll`/`PollChoice` shapes (one line each), "1.0.0 and 1.1.0 extensions still load".

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*TabsApiTest*' --tests '*SegmentsApiTest*' --tests '*RuntimeTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :extension-api:compileKotlinJvm :core:jvmTest :core:compileAndroidMain :harness:test :harness:installDist
harness/build/install/tyba-harness/bin/tyba-harness replay harness/fixtures/fake-channel
grep -q 'API_VERSION: String = "1.2.0"' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'val membersOnly: Boolean = false' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'val tabs: List<CreatorTab> = emptyList()' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'suspend fun posts' core/src/commonMain/kotlin/extension/Runtime.kt
grep -q '"tabItems"' harness/src/main/kotlin/Harness.kt
test "$(ls harness/fixtures/fake-channel/tests/*.json | wc -l)" -ge 10
grep -q '## API 1.2.0' docs/adr/0002-extension-format.md
```

## Risks
- `UiShots.kt` seeds manifests with `"minApi":"1.0.0"`: still loadable, leave it (002.3 owns that file).
- The harness `replay` compares output JSON exactly, and `json` there does not encode defaults: `membersOnly: false` and empty `tabs` are omitted from recordings. Keep it that way so the tyba-extensions recordings stay small.
- Do not edit `Compat.kt`: a minor bump needs no rule change.
