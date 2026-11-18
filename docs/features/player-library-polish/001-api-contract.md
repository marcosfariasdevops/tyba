---
id: 001.1
title: Extension API 1.3.0 - manifest icon, Detail.related; icon decoding in core, fake extension fixture, ADR addendum
wave: 001
depends_on: []
---

## Goal
Grill Q2 and Q3, contract side. Bump `:extension-api` to 1.3.0 (additive, ADR 0002): a manifest may carry an `icon`, and `detail()` may return `related` items (the player's "Up next" suggestions). Add the core helper that turns a manifest icon into image bytes, extend the deterministic fake extension fixture so later UI plans and screenshots have an icon, chapters and related items, and record the contract in ADR 0002. The `tyba-extensions` repo implements the same contract in its own batch (`tyba-extensions/docs/features/player-library-polish/`), so the shapes below are the source of truth: copy them exactly.

## Scope
In: `Api.kt`, a new core `Icon.kt` with its test, the API-version tests, the fake-channel fixture (manifest, bundle, recordings), the harness test count, the ADR 0002 addendum.
Not in: any UI (002.1 shows icons, 002.2 shows related items), the YouTube/PeerTube extensions (other repo), `Compat.kt` (a minor bump needs no rule change), the database.

## The contract (copy exactly)
```kotlin
API_VERSION = "1.3.0"

// Manifest gains, as its last field:
/** Optional source icon: a `data:image/png;base64,...` URI, square, at most 64 KiB decoded. Signed with the manifest; the host never fetches icons. */
val icon: String? = null,

// Detail gains, as its last field:
/** Suggested items to watch next, in the source's order ("Up next" in the player). Empty when the source has none. */
val related: List<Item> = emptyList(),
```
JSON names: manifest key `"icon"`, detail key `"related"` (an array of the existing `Item` shape). Both are optional, and every decoder in core is lenient (`ignoreUnknownKeys`), so 1.0-1.2 apps ignore them and 1.0-1.2 extensions still load.

## Files
- `extension-api/src/commonMain/kotlin/Api.kt`
- `core/src/commonMain/kotlin/extension/Icon.kt` (new)
- `core/src/commonTest/kotlin/extension/ApiV13Test.kt` (new)
- `core/src/commonTest/kotlin/extension/TabsApiTest.kt`
- `core/src/commonTest/kotlin/extension/SegmentsApiTest.kt`
- `harness/fixtures/fake-channel/manifest.json`
- `harness/fixtures/fake-channel/dist/index.js`
- `harness/fixtures/fake-channel/tests/detail.json` (new, written by the harness)
- `harness/src/test/kotlin/HarnessTest.kt`
- `docs/adr/0002-extension-format.md`

## Steps
Context: read `AGENTS.md`, `docs/adr/0002-extension-format.md` (the 1.1.0 and 1.2.0 sections are the style to follow), `extension-api/src/commonMain/kotlin/Api.kt`, `core/src/commonMain/kotlin/extension/Repos.kt` (`InstalledExtension.parsedManifest()`), `core/src/commonMain/kotlin/extension/Signing.kt` (`lenientJson`, `kotlin.io.encoding.Base64` use), `core/src/commonTest/kotlin/extension/TabsApiTest.kt` and `Fixtures.kt` (how bundles and manifests are built in tests), `harness/src/main/kotlin/Harness.kt` (`invoke`, `replay`), `harness/src/test/kotlin/HarnessTest.kt` (`fakeChannelFixtureReplays`), `harness/fixtures/fake-channel/dist/index.js`. `:core` and `:extension-api` use explicit API mode: every public declaration needs `public`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Api.kt`: set `API_VERSION` to `"1.3.0"`; add `icon` as the last field of `Manifest` and `related` as the last field of `Detail`, exactly as in the contract above (with the KDoc lines).
2. `core/src/commonMain/kotlin/extension/Icon.kt` (new, package `io.gitlab.marcosfariasdev.tyba.core.extension`):
   ```kotlin
   public const val MAX_ICON_BYTES: Int = 64 * 1024
   /** The icon's PNG bytes, or null when there is none or it is not a valid `data:image/png;base64,` URI of at most [MAX_ICON_BYTES]. Never throws. */
   public fun Manifest.iconBytes(): ByteArray?
   /** Same for an installed extension; null when its stored manifest does not parse. */
   public fun InstalledExtension.iconBytes(): ByteArray?
   ```
   Rules: trim; prefix must be exactly `data:image/png;base64,` (case-sensitive); decode the rest with `kotlin.io.encoding.Base64.Default` inside `runCatching`; reject when decoding fails, the result is empty, larger than `MAX_ICON_BYTES`, or does not start with the PNG signature `0x89 'P' 'N' 'G' 0x0D 0x0A 0x1A 0x0A`. An invalid icon never rejects the extension (do not touch `requireLoadable`). Add `@OptIn(ExperimentalEncodingApi::class)` only if the compiler asks for it.
3. `ApiV13Test.kt` (new, same style as `TabsApiTest`):
   - `requireLoadable(manifest(minApi = "1.3.0"))` passes; `"1.2.0"` and `"1.0.0"` still pass; `"1.4.0"` throws `ExtensionRejected`.
   - `iconBytes()`: the fixture data URI from step 5 decodes to bytes starting with the PNG signature; `null` icon, `"https://example.org/i.png"`, `"data:image/svg+xml;base64,PHN2Zz4="`, `"data:image/png;base64,!!!"`, a valid base64 of non-PNG bytes, and a PNG-signature payload of `MAX_ICON_BYTES + 1` bytes all give `null`.
   - Manifest JSON with `"icon": "<uri>"` decodes through `lenientJson` to that string; without the key to `null`.
   - A bundle whose `detail(id)` returns `{ item, related: [two items] }` decodes to `Detail.related` of size 2 with the right ids; a bundle returning no `related` key gives `emptyList()` (load with `ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.3.0"), code), { error("no http") }, MemoryStore())` as `TabsApiTest` does).
4. `TabsApiTest.kt` and `SegmentsApiTest.kt`: the cases asserting that `"1.3.0"` is refused now pass it; change them to `"1.4.0"`.
5. Fake fixture `harness/fixtures/fake-channel/` (a deterministic fixture with no network, not a source; ADR 0003 does not apply):
   - `manifest.json`: add `"icon"` with exactly this value (a 32x32 teal rounded square with a white play triangle):
     `data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAAcElEQVR42mNgwAU6q/9TFRMFqG0pSY6hl+VYHUFvyzEcMbIdMFCWwx0x6gASFIPAgDsABgbcAVRzBCUOoIpDqOEAihxCTQeQ5RBaOIAkhwxLB4y8RDgyC6KRWRmNtgeGX7twtFk+eLpmg6JzOkDdcwAms0lpqDCpCwAAAABJRU5ErkJggg==`
     Keep the file a single line of JSON as it is now, and `"minApi":"1.2.0"` (the fields are optional).
   - `dist/index.js` `detail(id)`: also return `chapters` (`[{ title: "Intro", startSeconds: 0 }, { title: "Main part", startSeconds: 95 }, { title: "Wrap-up", startSeconds: 380 }]`) and `related`: 6 items built with the existing `video(...)` helper, ids `rel1`..`rel6`, titles `"Related video 1"`..`"Related video 6"`, creator `FC` except `rel4`/`rel5` whose creator is `{ id: "fc-shorts", name: "Shorts Only" }`, never containing `id` itself. Extend `find(id)` (add `rel` to the id regex `/^(up|sh|lv|pv|search)(\d+)$/`) so `rel1`..`rel6` resolve too, so opening a related item in the player gets a detail. No `Date.now()` or randomness.
   - Record: `ANDROID_HOME=... ./gradlew :harness:installDist`, then `harness/build/install/tyba-harness/bin/tyba-harness record harness/fixtures/fake-channel detail detail up1`. Re-run `replay` on the fixture; existing recordings must still pass unchanged.
6. `HarnessTest.kt` `fakeChannelFixtureReplays`: the fixture has 12 recordings today; change `cases.size >= 10` to `cases.size >= 13` so `detail.json` is counted.
7. `docs/adr/0002-extension-format.md`: append `## API 1.3.0 (additive)` in the style of the 1.2.0 section: `Manifest.icon` (optional `data:image/png;base64,` URI, square, at most 64 KiB decoded, 64x64 or larger recommended; covered by the signature because it is in the manifest; the host never fetches an icon, and ignores an invalid one and shows a letter avatar), `Detail.related` (items suggested next, shown as "Up next" in the player; tap to play, no autoplay; empty when the source has none), "1.0.0, 1.1.0 and 1.2.0 extensions still load; an extension needs `minApi` 1.3.0 only if it relies on the host reading these fields".

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ApiV13Test*' --tests '*TabsApiTest*' --tests '*SegmentsApiTest*' --tests '*RuntimeTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :extension-api:compileKotlinJvm :core:jvmTest :core:compileAndroidMain :harness:test :harness:installDist :ui:compileKotlinJvm
harness/build/install/tyba-harness/bin/tyba-harness replay harness/fixtures/fake-channel
grep -q 'API_VERSION: String = "1.3.0"' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'val icon: String? = null' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'val related: List<Item> = emptyList()' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'fun Manifest.iconBytes' core/src/commonMain/kotlin/extension/Icon.kt
grep -q '"icon":"data:image/png;base64,' harness/fixtures/fake-channel/manifest.json
grep -q '"related"' harness/fixtures/fake-channel/tests/detail.json
grep -q '## API 1.3.0' docs/adr/0002-extension-format.md
```

## Risks
- Cross-repo coupling: `tyba-extensions` mirrors these names by hand in `sdk/tyba.d.ts` (`icon?: string`, `related?: Item[]`) and replays its recordings with this repo's harness. Do not rename `icon`/`related` or change the data-URI rule after merge without a matching change there.
- The harness encodes outputs without defaults, so an empty `related` is omitted from recordings; keep it that way so existing tyba-extensions recordings stay byte-identical where nothing changed.
- `UiShots.kt` installs the fixture's real manifest and bundle into the shots seed, so the icon and related items appear in screenshots without touching `UiShots.kt` here (003.1 owns it).
- Downloads store `Detail` in their metadata sidecar; `related` rides along. Harmless; do not special-case it.
