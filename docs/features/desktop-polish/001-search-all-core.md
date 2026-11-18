---
id: 001.4
title: Search core - search every source at once and merge the results
wave: 001
depends_on: []
---

## Goal
Grill Q4, data side: one call that searches every searchable source in parallel, interleaves their results, keeps each source's next cursor for "Load more", and reports failed sources without failing the whole search. 003.2 builds the Browse UI on it.

## Scope
In: `library/Browse.kt`, `BrowseTest.kt`.
Not in: UI, the extension API (no change), channel lookups (Q5 uses result creators only).

## Files
- `core/src/commonMain/kotlin/library/Browse.kt`
- `core/src/commonTest/kotlin/library/BrowseTest.kt`

## Steps
Context: read `AGENTS.md`, `Browse.kt` (`runtime`, `search`, `toPlayItem`), `BrowseTest.kt` (how it installs a signed test extension: `Keys`, `manifest()`, `Repo`, `InstalledExtension`), `core/src/commonTest/kotlin/extension/Fixtures.kt` (`manifest()` returns id `test.ext`; use `.copy(id = ...)`; the signature covers the encoded manifest, so encode the copied one). Explicit API mode. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. `Browse.kt`:
   ```kotlin
   public data class SourcedItem(val source: String, val item: Item)

   /** [cursors]: next cursor per source that has more; [failed]: error message per source that failed this round. */
   public data class SearchPage(val items: List<SourcedItem>, val cursors: Map<String, String>, val failed: Map<String, String>)

   /** Round-robin: the first of each list, then the second of each, ... */
   public fun <T> interleave(lists: List<List<T>>): List<T>

   /**
    * Searches [sources] in parallel. [cursors] null = first page from every source; otherwise only the sources in [cursors], each from its cursor.
    * Results are interleaved in [sources] order and de-duplicated by (source, id).
    */
   public suspend fun Library.searchAll(query: String, sources: List<String>, cursors: Map<String, String>? = null): SearchPage
   ```
   Implementation: `coroutineScope { targets.map { (s, c) -> async { ... search(s, query, c) ... } }.awaitAll() }`; per source `try { ... } catch (e: CancellationException) { throw e } catch (e: Exception) { failed[s] = e.message ?: e::class.simpleName ?: "error" }`. Keep `search()` as is.
2. `BrowseTest.kt`: generalize the private `library()` helper to install several `(id, bundle)` pairs (existing tests keep `test.ext` + `BUNDLE`). New tests:
   - `interleaveRoundRobin`: `interleave(listOf(listOf(1, 2, 3), listOf(10), emptyList(), listOf(20, 21)))` == `[1, 10, 20, 2, 21, 3]`.
   - `searchAllMergesPagesAndFailures`: `a.ext` returns items `a0, a1, a2` and `nextCursor: "p2"` on the first page, `a3` and no cursor on `p2`; `b.ext` returns `b0`, no cursor; `c.ext` throws. `searchAll("q", listOf("a.ext", "b.ext", "c.ext"))` gives ids `[a0, b0, a1, a2]` with matching `source`s, `cursors == mapOf("a.ext" to "p2")`, `"c.ext" in failed`. Then `searchAll("q", sameSources, page.cursors)` gives only `a3`, empty cursors, empty failed.
   - `searchAllDeduplicates`: a source returning the same id twice yields it once.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*BrowseTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain :ui:compileKotlinJvm
grep -q 'fun Library.searchAll' core/src/commonMain/kotlin/library/Browse.kt
```

## Risks
- Each call opens one QuickJS runtime per source (as `search()` does today); with many sources that is a burst of runtimes. Acceptable for now; do not add a pool.
- A slow source delays the whole page until its 30 s call timeout. Accept; note it with a `// shortcut:` comment if you do not stream results.
