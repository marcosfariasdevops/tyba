---
id: 001.1
title: Search keys (trigger and per-source keys, persisted, Settings > Extensions) and a per-(query, source) search cache with a 10 min TTL
wave: 001
depends_on: []
---

## Goal
The data side of the search scope (grill "Search scope": Cache, Search keys). Add to `:core` a persisted search-key trigger (`!`, `:` or `%`, default `!`), per-source search keys (default: shortest unique lowercase prefix of the display name, at least 2 characters; built-ins youtube=`yt`, twitch=`tw`), the pure parse of `<trigger><key> ` at the start of a query, and a search cache per (query, source) with a 10 minute TTL that fetches only the sources it does not hold fresh. Add a "Search keys" section to Settings > Extensions where the trigger and each source's key are edited. Plan 002.1 wires these into the search field and BrowseScreen; this plan does not touch Browse.

## Scope
In: `core/.../library/SearchKeys.kt` (new), `core/.../library/SearchCache.kt` (new), a refactor of `searchAll` in `Browse.kt` to share its fetch and merge code, one DAO query in `SettingsDao.kt`, core tests, the Settings section (`ExtensionSettings.kt`, `SettingsScreen.kt` enum), a new string file in every locale, one UI test.
Not in: BrowseScreen, the search field, DesktopShell (002.1). No Room schema change (settings are rows of the existing `settings` table).

## Files
- `core/src/commonMain/kotlin/library/SearchKeys.kt` (new)
- `core/src/commonMain/kotlin/library/SearchCache.kt` (new)
- `core/src/commonMain/kotlin/library/Browse.kt`
- `core/src/commonMain/kotlin/library/SettingsDao.kt`
- `core/src/commonTest/kotlin/library/SearchKeysTest.kt` (new)
- `core/src/commonTest/kotlin/library/SearchCacheTest.kt` (new)
- `ui/src/commonMain/kotlin/SearchKeysSettings.kt` (new)
- `ui/src/commonMain/kotlin/ExtensionSettings.kt`
- `ui/src/commonMain/kotlin/SettingsScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_search_keys.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_search_keys.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_search_keys.xml` (new)
- `ui/src/jvmTest/kotlin/SearchKeysSettingsTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/browse-search-playlists/grill.md` (sections "Search scope": Cache, Search keys), `core/src/commonMain/kotlin/library/Browse.kt` (`searchAll`, `dedupe`, `interleave`, `SearchPage`, `SourcedItem.key`), `core/src/commonMain/kotlin/library/Interface.kt` (settings pattern: a key constant, a `Flow` reader, a setter that deletes the row for the default), `SettingsDao.kt`, `core/src/commonTest/kotlin/library/BrowseTest.kt` (how test extensions are installed with `Keys`, `manifest()`, `lenientJson`), `ui/src/commonMain/kotlin/SettingsScreen.kt` (`SettingsSection`, `Section`, `SettingRow`, `ChoiceRow`, `SettingNote`), `ui/src/commonMain/kotlin/ExtensionSettings.kt` (where sections are laid out), `ui/src/commonMain/kotlin/ExtensionIcon.kt` (`rememberBrowseSources`, `rememberSourceIcons`, `ExtensionIcon`), `ui/src/jvmTest/kotlin/InterfaceSettingsTest.kt` and `TestHost.kt`. Prototype for look only (throwaway, do not copy its globals): `git show proto/browse-playlists:ui/src/commonMain/kotlin/ProtoSearchScope.kt` (`ProtoScope.defaultKey`, `consume`, `ProtoSearchKeysSettings`). `:core` uses explicit API mode (every public declaration needs `public`). UI text only from string resources. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `SettingsDao.kt`: add
   ```kotlin
   @Query("SELECT * FROM settings WHERE `key` LIKE :prefix || '%'") public fun observePrefix(prefix: String): Flow<List<Setting>>
   ```
   (`_` is a LIKE wildcard, so callers filter again with `startsWith(prefix)`.)
2. `SearchKeys.kt` (new, package `...core.library`):
   ```kotlin
   public const val SEARCH_TRIGGER_SETTING: String = "search.trigger"
   public const val SEARCH_KEY_PREFIX: String = "search.key."   // + source key (e.g. "yt.ext" or "x#live")
   public val SEARCH_TRIGGERS: List<String> = listOf("!", ":", "%")
   public const val DEFAULT_SEARCH_TRIGGER: String = "!"

   public fun Library.searchTrigger(): Flow<String>              // stored value if in SEARCH_TRIGGERS, else "!"
   public suspend fun Library.setSearchTrigger(t: String)        // require(t in SEARCH_TRIGGERS); "!" deletes the row
   public fun Library.searchKeyOverrides(): Flow<Map<String, String>>   // source key -> user key, from observePrefix(SEARCH_KEY_PREFIX)
   public suspend fun Library.setSearchKey(source: String, key: String?) // normalizeSearchKey; null/blank deletes the row

   public fun normalizeSearchKey(raw: String): String           // lowercase, whitespace and trigger characters removed
   /** [names]: source key -> display name, in source order. Overrides win; the rest get a default no other source uses. */
   public fun searchKeys(names: Map<String, String>, overrides: Map<String, String>): Map<String, String>
   /** "<trigger><key> rest" -> (source key, "rest"); null when the text does not start that way or no source has that key. */
   public fun parseSearchKey(text: String, trigger: String, keys: Map<String, String>): Pair<String, String>?
   ```
   Default key rules (`searchKeys`): slug = display name lowercased, letters and digits only. A slug exactly `youtube` gets `yt`, exactly `twitch` gets `tw` (exact match only: "YouTube Music" must not also get `yt`). Otherwise the shortest prefix of the slug, length >= 2, that is not a prefix of any other source's slug and not already taken by an override or an earlier default; if none, the whole slug, and if that is taken too, the slug plus the smallest number that makes it unique. Two overrides with the same key: the first in `names` order keeps it (the settings row flags the other, step 6). `parseSearchKey`: needs a space after the key (`!yt` alone is no match, so typing is not hijacked mid-word), key match ignores case, the returned rest is the text after that first space (may be empty).
3. `SearchCache.kt` (new) and `Browse.kt`:
   - In `Browse.kt` split `searchAll` into two internal helpers it then calls: `fetchSearch(query, targets: List<Pair<String, String?>>): List<SourceResult>` (the parallel per-source calls, failures caught per source) and `mergeSearch(lists: List<Pair<String, List<SourcedItem>>>): List<SourcedItem>` (interleave in the given order + `dedupe` by (idSpace, id), the idSpace lookup as today). `searchAll`'s behaviour and its tests stay unchanged.
   - `SearchCache.kt`:
   ```kotlin
   public const val SEARCH_CACHE_TTL_MILLIS: Long = 10 * 60 * 1000L
   /** Search results per (query, source key). Not thread-safe: use it from one coroutine context (the UI's). */
   public class SearchCache(private val now: () -> Long, private val ttlMillis: Long = SEARCH_CACHE_TTL_MILLIS) {
       public fun isFresh(query: String, source: String): Boolean
       public fun clear()
       // internal: entry(query, source), put(...), append(...) ; an entry = (fetchedAtMillis, items, nextCursor)
   }
   /**
    * [more] false: fetches the first page only for [sources] not fresh in [cache], stores the successes, and returns every
    * source's cached items merged (interleaved in [sources] order, de-duplicated like searchAll), their cursors, and this round's failures.
    * [more] true: fetches the next page of each source in [sources] whose entry has a cursor, appends it to that entry (its time stays), returns the merge.
    */
   public suspend fun Library.searchScoped(cache: SearchCache, query: String, sources: List<String>, more: Boolean = false): SearchPage
   ```
   An expired entry is replaced on the next `more = false` call. A failed source is not cached (the next call retries it).
4. `SearchKeysTest.kt` (core): trigger default is `!`, set `:` reads back `:`, set `!` deletes the row, `setSearchTrigger("#")` throws; overrides round-trip and blank deletes; `searchKeys`: `{yt.ext: "YouTube", tw.ext: "Twitch", ytm.ext: "YouTube Music", pt.ext: "PeerTube", pi.ext: "Piped"}` gives `yt`, `tw`, `youtubem`-style unique prefix for YouTube Music (assert it is unique, starts with `yo`, and is not `yt`), `pe`, `pi`; an override `pe` for Piped pushes PeerTube to another key; `parseSearchKey("!yt gta", "!", keys) == ("yt.ext" to "gta")`, `"!YT gta"` matches, `"!yt"` and `"!ytgta"` and `"yt gta"` and `":yt gta"` (trigger `!`) are null, unknown key is null.
5. `SearchCacheTest.kt` (core, same extension setup as `BrowseTest`, copy its private `library(...)` helper and bundles): two sources; first `searchScoped` returns both merged; then uninstall one extension (`l.uninstall(id)`, `core/.../extension/Repos.kt`) and call again with the same query: still served from cache (no failure for it), proving no refetch; advance the injected clock past the TTL and call again: that source now appears in `failed`. Adding a third source to the list fetches only that one (delete the first two first, so a refetch would fail). `more = true` appends source A's second page and keeps B's items. Same id from two sources with one idSpace is de-duplicated as in `searchAllMergesSharedIdSpacePreferringMusic`.
6. UI section. `SettingsScreen.kt`: add `SEARCH_KEYS(SettingsCategory.EXTENSIONS, Res.string.search_keys_title)` after `INSTALLED`. `SearchKeysSettings.kt` (new): `@Composable internal fun SearchKeysSection(library: Library, shown: SettingsSection?)` shown inside `Section(SettingsSection.SEARCH_KEYS, shown)` only when 2 or more browse sources have `Capability.SEARCH` (with one source keys do nothing). Content:
   - `SettingNote(stringResource(Res.string.search_keys_hint, "${trigger}${firstKey} gta"))`.
   - `ChoiceRow(title = search_keys_trigger, options = SEARCH_TRIGGERS.map { it to it }, selected = trigger) { scope.launch { library.setSearchTrigger(it) } }`.
   - One row per searchable source in `rememberBrowseSources` order: `ExtensionIcon` + name (`LocalExtensionTexts.current.of(extensionId, name)`) + an `OutlinedTextField` (width ~140.dp, single line) whose value is the override, placeholder the default key (`searchKeys(names, emptyMap())` for that source), saved with `setSearchKey` on each change (whitespace stripped). When the typed key equals another source's effective key, `isError = true` and `supportingText = search_keys_duplicate(<other name>)`.
   Call `SearchKeysSection(library, shown)` in `ExtensionSettings.kt` right after the INSTALLED section.
7. Strings, new file `strings_search_keys.xml` in `values`, `values-pt`, `values-zh` (same names in each):
   - `search_keys_title`: "Search keys" / "Teclas de busca" / "搜索快捷键"
   - `search_keys_hint`: "Start a search with the trigger and a source's key to search only there, e.g. %1$s" / "Comece a busca com o gatilho e a tecla de uma fonte para buscar só nela, por exemplo %1$s" / "以触发符和来源快捷键开头即可只搜索该来源，例如 %1$s"
   - `search_keys_trigger`: "Trigger" / "Gatilho" / "触发符"
   - `search_keys_duplicate`: "Also used by %1$s" / "Também usada por %1$s" / "已被 %1$s 使用"
   No `\'` in any string (`StringResourcesTest`).
8. `SearchKeysSettingsTest.kt` (ui, `runComposeUiTest`, `TestHost`, `testLibrary()`): install two searchable test extensions in the test library the way existing UI tests do (if no UI test installs extensions, insert `InstalledExtension` rows with a signed manifest as in core `BrowseTest`; if that is impractical from `:ui`, test the composable through a parameter-free internal overload that takes the source list and names). Assert the trigger chip/menu sets `search.trigger` to `:` (`library.searchTrigger().first()`), and typing `zz` into the first source's field stores the override.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*SearchKeysTest*' --tests '*SearchCacheTest*' --tests '*BrowseTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*SearchKeysSettingsTest*' --tests '*StringResourcesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:compileAndroidMain :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'fun Library.searchScoped' core/src/commonMain/kotlin/library/SearchCache.kt
grep -q 'fun parseSearchKey' core/src/commonMain/kotlin/library/SearchKeys.kt
for l in values values-pt values-zh; do grep -q 'name="search_keys_title"' ui/src/commonMain/composeResources/$l/strings_search_keys.xml || exit 1; done
grep -q 'SEARCH_KEYS(' ui/src/commonMain/kotlin/SettingsScreen.kt
```

## Risks
- `searchAll` keeps its exact output; its five `BrowseTest` cases must still pass after the split.
- Settings keys have no `device.` prefix on purpose: backups carry them like other preferences.
- Source keys contain `.` and `#`; they are stored verbatim after the prefix. Do not `trim` the source part.
- The UI test may not be able to install a JS extension from `:ui`; keep the fallback in step 8 rather than skipping the test.
