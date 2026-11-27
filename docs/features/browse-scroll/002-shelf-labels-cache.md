---
id: 002.3
title: Browse keeps each shown shelf's title and type in a device cache, so skeletons can name them before the catalog loads
wave: 002
depends_on: [001.2]
---

## Goal
Groundwork for issue #248 item 6 (real skeletons; the UI is plan 003.1). The stored pins (`BrowseShelvesPref`) hold only `(sourceKey, sectionId)`; a section's title and content type are known only once its source's sections load. Store, per device, the title and type of each shelf the catalog last showed, in shelf order, so the next Browse can draw its real shelves (title, source, type) on the first frame.

## Scope
In: a `ShelfLabel` type, a device `Pref` holding the list, `BrowseCatalog` reading and saving it, wiring in `Library.browseCatalog`, the prefs registry, tests.
Not in: any UI (003.1), the synced pins themselves, the sections cache (ADR 0062).

## Files
- `sharedLogic/src/commonMain/kotlin/library/BrowseTypes.kt`
- `sharedLogic/src/commonMain/kotlin/library/BrowseCatalog.kt`
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt`
- `sharedLogic/src/commonTest/kotlin/library/BrowseCatalogTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/BrowseTypesTest.kt`

## Steps
Context: read `AGENTS.md` (settings only through `pref`, `set` or `rememberPref`; no function that only forwards to a public `Pref`), `docs/adr/0080-browse-by-type.md`, `docs/adr/0062-cache-spares-the-sources.md`, `sharedLogic/src/commonMain/kotlin/library/BrowseTypes.kt` (`ShelfPin`, `BrowseShelvesPref`, `pinJson`), `sharedLogic/src/commonMain/kotlin/library/BrowseCatalog.kt` (constructor, the `pins.collect` in `init`, `update()`, `Library.browseCatalog`; 001.2 added `more` to its `OpenFeed`, leave that alone), `sharedLogic/src/commonTest/kotlin/library/BrowseCatalogTest.kt` (`CatalogFx`), `PrefRegistry.kt` (`AllPrefs`). `:sharedLogic` is explicit API mode. Comment style: KDoc on declarations; inline comments only `// why: <reason>`. Run Gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop`. Commit per step; messages end with `Refs #248`.

1. `BrowseTypes.kt`:
   ```kotlin
   /** What a shelf showed last time: its pin, the section's title as the source gave it, and its type when known. */
   @Serializable
   public data class ShelfLabel(val pin: ShelfPin, val title: String, val type: ContentType? = null)

   /** The shelves Browse last showed on this device, in shelf order: what its skeletons draw before the catalog loads. A cache, so device scoped. */
   public val BrowseShelfLabelsPref: Pref<List<ShelfLabel>> = Pref(
       "device.browse.shelfLabels", PrefScope.DEVICE, emptyList(),
       { pinJson.encodeToString(labelList, it) },
       { s -> runCatching { pinJson.decodeFromString(labelList, s) }.getOrNull() },
   )
   ```
   with `private val labelList = ListSerializer(ShelfLabel.serializer())`. `ContentType` is already `@Serializable` (it reads an unknown name as VIDEO). Add `BrowseShelfLabelsPref` to `AllPrefs` in `PrefRegistry.kt` next to `BrowseShelvesPref, BrowseTypePref`.
2. `BrowseCatalog` constructor gains, after `savePins`: `labels: Flow<List<ShelfLabel>> = flowOf(emptyList())` and `private val saveLabels: suspend (List<ShelfLabel>) -> Unit = {}`. Keep the last read list in a private `var known: List<ShelfLabel>` (collected in `init` like `pins`; reading it must not hold up `update()`, so the catalog does not wait for it).
   In `update()`, after `pins` and `catalog` are computed (not in the hidden branch): `val next = pins.mapNotNull { p -> catalog section of p?.let { ShelfLabel(p, it.title, it.type) } ?: known.firstOrNull { it.pin == p } }`. Write only a full answer: when every source of `pins` has its sections listed (`sections != null`) or failed, and `next != known`, set `known = next` and `scope.launch { saveLabels(next) }`. A pin whose section is gone is not in `pins` and drops out.
   `Library.browseCatalog` passes `pref(BrowseShelfLabelsPref)` and `{ set(BrowseShelfLabelsPref, it) }` as the new arguments.
3. Tests:
   - `BrowseTypesTest`: the pref round-trips a list with a null and a non-null type through `lib.set` / `lib.pref(...).first()`, undecodable text reads as empty, and its scope is `DEVICE`.
   - `BrowseCatalogTest` (extend `CatalogFx` with `val labels = MutableStateFlow<List<ShelfLabel>>(emptyList())` passed as `labels = labels, saveLabels = { labels.value = it }`): after two sources' sections load, `labels` holds the shown pins in order with their titles and types; a type told only by the first page (`catSec("s2")` without a type, source with several types) is saved once that page lands; while one source's sections are still loading (`silent`), nothing is saved yet; unpinning a shelf (`togglePin`) drops it from the saved list; with no change, `saveLabels` is not called again (count calls).
4. Run the acceptance commands, fix, commit.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :sharedLogic:jvmTest --tests '*BrowseCatalogTest*' --tests '*BrowseTypesTest*' --tests '*PrefTest*' --tests '*PrefRoutingTest*'
grep -q 'public data class ShelfLabel' sharedLogic/src/commonMain/kotlin/library/BrowseTypes.kt
grep -q '"device.browse.shelfLabels"' sharedLogic/src/commonMain/kotlin/library/BrowseTypes.kt
grep -q 'BrowseShelfLabelsPref' sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt
grep -q 'BrowseShelfLabelsPref' sharedLogic/src/commonMain/kotlin/library/BrowseCatalog.kt
sh scripts/check.sh
mstack check
```

## Risks
- Saving on every `update()` would write the settings table on each page load; compare with `known` first.
- Backups and sync follow the key prefix: `device.` keeps it on this device, which is what a cache wants. Check that backup tests that list device keys (grep `device.browse.type` under `sharedLogic/src/commonTest`) still pass.
- 002.1 and 002.2 run beside you; neither touches these files.
