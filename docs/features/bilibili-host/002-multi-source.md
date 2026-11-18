---
id: 002.1
title: Several sources per extension - each source its own entry in Browse, the search picker and the result filters
wave: 002
depends_on: [001.1]
---

## Goal
Grill 1 and 2 (host side). An extension whose manifest declares `sources` (API 1.14.0, 001.1) shows as one entry per source everywhere the user picks where content comes from: Explore's source menu and its All view, the search source set, and the result filter chips. Each call made from such an entry passes that source's id. The extension stays installed, signed, configured and subscribed once (subscriptions, groups and the feed stay keyed by extension id). Extensions without `sources` look and behave exactly as before.

## Background (what 001.1 already gives you)
- `Manifest.sources: List<SourceSpec>` (`id`, `name`, `icon`, `capabilities`; empty capabilities = the manifest's), `Manifest.capabilitiesOf(sourceId)`, `Manifest.defaultSource()` in `core/.../extension/Compat.kt`.
- `Library.openRuntime(extensionId, sourceId = null)`; the runtime appends the source id to every call (null = the first source).
- `PlayItem.sourceId: String? = null` (in memory only).
- Fixture `harness/fixtures/fake-sources` (sources `videos` "Fake Videos" and `live` "Fake Live"; item titles name the source id they were asked under).
- In this codebase "source" means the extension id (`PlayItem.source`, `Subscription.source`). Keep that. The new thing is the **source id** inside an extension, and a **source key** that names one Browse entry.

## Scope
In: a new core `extension/Sources.kt`, `Icon.kt` (small refactor), `library/Browse.kt`, Browse and Explore UI, the extension page, icons, strings, tests, one UI shot.
Not in: subscriptions, groups, feed and their source filters (one subscription covers every source of an extension, grill 1); the player (002.2 passes `PlayItem.sourceId` to `openRuntime`); `Api.kt`.

## Files
- `core/src/commonMain/kotlin/extension/Sources.kt` (new)
- `core/src/commonMain/kotlin/extension/Icon.kt`
- `core/src/commonMain/kotlin/library/Browse.kt`
- `core/src/commonTest/kotlin/extension/SourcesTest.kt` (new), `core/src/commonTest/kotlin/library/BrowseTest.kt`
- `ui/src/commonMain/kotlin/BrowseScreen.kt`, `ui/src/commonMain/kotlin/ExplorePane.kt`, `ui/src/commonMain/kotlin/ExtensionIcon.kt`, `ui/src/commonMain/kotlin/ExtensionPage.kt`
- `ui/src/commonMain/composeResources/values/strings_extensions.xml`, `values-pt/strings_extensions.xml`, `values-zh/strings_extensions.xml`
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`

## Steps
1. `Icon.kt`: extract `public fun pngDataUriBytes(uri: String?): ByteArray?` from `Manifest.iconBytes()` (same checks), and make `iconBytes()` call it.
2. `Sources.kt`:
   ```kotlin
   /** One Browse entry: a whole extension (sourceId null) or one of its declared sources. [name] is English; the UI translates it with the extension's strings. [icon]: the source's data URI, else the manifest's. */
   public data class BrowseSource(val extensionId: String, val sourceId: String?, val name: String, val icon: String?, val capabilities: Set<Capability>) {
       val key: String get() = sourceKey(extensionId, sourceId)
   }
   public fun sourceKey(extensionId: String, sourceId: String?): String = if (sourceId == null) extensionId else "$extensionId#$sourceId"
   public fun parseSourceKey(key: String): Pair<String, String?>   // inverse; no '#' -> (key, null)
   /** One entry per declared source (manifest order), or one for the whole extension without `sources`. Empty when the manifest does not parse. Never throws. */
   public fun InstalledExtension.browseSources(): List<BrowseSource>
   ```
   A source icon that fails `pngDataUriBytes` falls back to the manifest icon.
3. `Browse.kt`:
   - `runtime(source, sourceId: String? = null)` -> `openRuntime(source, sourceId)`.
   - `search(source, query, cursor = null, sourceId: String? = null)`, `feeds(source, sourceId: String? = null)`, `feed(source, section, cursor = null, sourceId: String? = null)`.
   - `SourcedItem(val source: String, val item: Item, val sourceId: String? = null)` with `val key get() = sourceKey(source, sourceId)`.
   - `searchAll(query, sources: List<String>, cursors)`: `sources` are now **source keys** (a plain extension id is still a valid key, so old callers and tests keep working); `cursors` and `failed` are keyed by source key; parse each key, call `search(ext, query, cursor, sourceId)`, build `SourcedItem(ext, it, sourceId)`; the id space is the extension's (`idSpace ?: extensionId`), so the same id from two sources of one extension shows once (first source wins, the existing music-over-video rule still applies).
   - `Item.toPlayItem(source, sourceId: String? = null)` sets `PlayItem.sourceId`.
4. `ExtensionIcon.kt`: add `rememberSourceIcons(library): Map<String, ByteArray>` keyed by source key (both plain extension ids and `ext#source` keys) and `rememberBrowseSources(library): List<BrowseSource>?` (null until loaded, flattening `observeInstalled()` through `browseSources()`). Keep `rememberExtensionIcons` for other screens.
5. `BrowseScreen.kt`:
   - `searchable`/`feedable` become `List<BrowseSource>` filtered on `capabilities`; `names` map source key -> translated name (`LocalExtensionTexts.current.of(extensionId, name)`), icons from `rememberSourceIcons`.
   - `run()` passes `searchable.map { it.key }`; `session.filter` holds a source key; chips iterate `searchable` (label = translated name, icon by key); the result filter compares `it.key`; `failed` messages look names up by key; `distinctBy { it.key to it.item.id }`.
   - `sourcedItems(...)`: names/icons by `it.key`, `item.toPlayItem(source, sourceId)`; subscribe keeps passing the extension id (`source`).
   - `ChannelChips`: filter by the chip's extension (`parseSourceKey(filter).first`), since channels belong to the extension.
6. `ExplorePane.kt`: `ExploreView.sources: List<BrowseSource>`; `ExploreSession.source`, `sections`, `picked` and the feed-state keys use the source key; `loadSections(library, key)` and `load(library, key, section, more)` parse the key and call `feeds(ext, sourceId)` / `feed(ext, section, cursor, sourceId)`; items are `SourcedItem(ext, it, sourceId)`; menus list sources by translated name and icon; `texts.of(...)` gets the extension id from the key. `ALL_SOURCES` stays the All view (every feedable source's first section).
7. `ExtensionPage.kt`: when the manifest has `sources`, show one line "Sources: Bilibili Videos, Bilibili Live, ..." (translated names) under the existing details. New string `extension_sources` ("Sources: %1$s") in the three `strings_extensions.xml` (pt: "Fontes: %1$s", zh: "来源：%1$s").
8. `UiShots.kt`: install `fake-sources` from `fixtures.dir` next to `fake-channel` (same signing code, its own repo row), and add shots `browse-sources` (Explore with the source menu open) and `browse-sources-search` (search "cats", the chips show "Fake Videos" and "Fake Live"). Check the existing Browse shots still render (an extra installed extension adds chips; that is expected).
9. Tests:
   - `SourcesTest`: expansion with and without `sources`, key round trip (`a.b-c#live`), capability inheritance, icon fallback, a broken manifest -> empty list.
   - `BrowseTest`: one extension with two sources: `searchAll(query, listOf("x#videos", "x#live"))` calls each with its id (bundle echoes the last argument into titles), keys in `cursors`/`failed` are source keys, a shared id dedupes; `feed(..., sourceId)` reaches the bundle; `toPlayItem` keeps `sourceId`; old single-source tests unchanged.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*SourcesTest*' --tests '*BrowseTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:compileKotlinJvm :ui:compileAndroidMain :ui:jvmTest :desktop:compileTestKotlinJvm
grep -q 'data class BrowseSource' core/src/commonMain/kotlin/extension/Sources.kt
grep -q 'fun InstalledExtension.browseSources' core/src/commonMain/kotlin/extension/Sources.kt
grep -q 'sourceId' core/src/commonMain/kotlin/library/Browse.kt
grep -q 'browseSources\|rememberBrowseSources' ui/src/commonMain/kotlin/BrowseScreen.kt
grep -q 'name="extension_sources"' ui/src/commonMain/composeResources/values-pt/strings_extensions.xml
grep -q 'name="extension_sources"' ui/src/commonMain/composeResources/values-zh/strings_extensions.xml
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/BrowseScreen.kt ui/src/commonMain/kotlin/ExplorePane.kt
sh scripts/shots.sh 'browse-explore-*'
sh scripts/shots.sh 'browse-sources*'
sh scripts/shots.sh 'browse-query'
```

## Risks
- `searchAll`'s keys change meaning; grep the repo for other callers of `searchAll`, `feeds(`, `feed(` and `SourcedItem(` and keep them compiling (a plain extension id is a valid key).
- `feat/mihon-ui` and `feat/ui-player` touch shared UI; `git merge dev` before finishing and resolve in their favour where they restyled, keeping the source-key logic.
- Translated source names come from `Manifest.strings`; when missing, the English name shows. That is the 1.12.0 rule, not a bug.
