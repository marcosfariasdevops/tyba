---
id: 003.1
title: Mihon import in core: preview, source matching, mapping and merge
wave: 003
depends_on: [002.1]
---

## Goal
Third part of #173 (commit ends with `Refs #173`). Core API for the mapping screen and the import, per ADR 0087:
- preview a `.tachibk` (writes nothing);
- fetch the backup's repo indexes when the user consents (data only);
- match each Mihon source to an installed Tyba extension by host, then by name;
- import with the user's category and source mapping, merging into the library.

The import writes tracked works (comics), personal tags or statuses, pending chapter progress, external ids, tracker records, and optionally series subscriptions, without loading any chapter list. It lives with the other imports (`Imports.kt`).

## Scope
In scope: `MihonImport.kt` (new) with the public API below, `isMihonBackup` in `Imports.kt`, and tests.

Not in scope:
- UI (004.1).
- Trusting repos: the UI does it with the existing `previewRepo` and `trustRepo`.
- Tracker network (#182).
- Any source or scraping code (ADR 0003). Only installed extensions' `resolveUrl` is called.

## Files
- `core/src/commonMain/kotlin/library/MihonImport.kt` (new)
- `core/src/commonMain/kotlin/library/Imports.kt`
- `core/src/commonTest/kotlin/library/MihonImportTest.kt` (new)
- `core/src/commonTest/kotlin/library/ImportsTest.kt`

## Steps
1. Public API in `MihonImport.kt`, each item with a doc comment:
   ```kotlin
   public data class MihonCategory(val order: Long, val name: String, val works: Int)
   /** A Mihon source of the library's works; [name] from the backup's source list, else "Source <id>". [titles]: its works, for the not-imported list. */
   public data class MihonSource(val id: Long, val name: String, val titles: List<String>)
   public data class MihonRepo(val url: String, val name: String)
   /** A read Mihon backup, waiting for the mapping; nothing is written. Only works in the library (favorites) count. */
   public class MihonPreview internal constructor(internal val backup: MBackup) {
       public val works: Int
       public val categories: List<MihonCategory>   // by order
       public val sources: List<MihonSource>        // sources of library works only, by name
       public val repos: List<MihonRepo>
   }
   public suspend fun Library.previewMihon(bytes: ByteArray): MihonPreview   // decode on Dispatchers.Default; throws BackupRejected
   /** Base URL of each source id the fetched indexes list; [failed]: repos whose index could not be read. */
   public data class SourceHosts(val baseUrls: Map<Long, String>, val failed: List<String>)
   /** Fetches each repo's index.min.json (data only, ADR 0087); asked for by the user each time. */
   public suspend fun Library.fetchMihonSourceHosts(repos: List<MihonRepo>): SourceHosts
   public enum class SourceMatch { DOMAIN, NAME, PICKED }
   public data class SourcePick(val extensionId: String, val match: SourceMatch)
   public data class ImportExtension(val id: String, val name: String)
   /** The installed extensions a source can go to, by name; local ones too. */
   public suspend fun Library.importExtensions(): List<ImportExtension>
   /** Each source's match: by the host of its base URL in [hosts], else by name, else null. */
   public suspend fun Library.matchMihonSources(preview: MihonPreview, hosts: SourceHosts?): Map<Long, SourcePick?>
   public sealed interface CategoryTarget {
       public data class Tag(val name: String) : CategoryTarget
       public data class Status(val status: TrackStatus) : CategoryTarget
       public data object Skip : CategoryTarget
   }
   /** Every category as a new tag of the same name (ADR 0087). */
   public fun MihonPreview.defaultCategoryTargets(): Map<Long, CategoryTarget>
   /** [sources]: Mihon source id to extension id, null or absent to skip. [baseUrls]: from [fetchMihonSourceHosts]. */
   public data class MihonMapping(val categories: Map<Long, CategoryTarget>, val sources: Map<Long, String?>, val baseUrls: Map<Long, String> = emptyMap(), val follow: Boolean = true)
   public enum class NotImportedReason { NO_SOURCE, NOT_RECOGNISED }
   public data class NotImported(val title: String, val source: String, val reason: NotImportedReason)
   /** [added] new tracked works, [merged] works tracked already, [pendingChapters] chapter marks waiting for their chapter list. */
   public data class MihonImportResult(val added: Int, val merged: Int, val followed: Int, val pendingChapters: Int, val notImported: List<NotImported>)
   public suspend fun Library.importMihon(preview: MihonPreview, mapping: MihonMapping): MihonImportResult
   ```
   In `Imports.kt`: `public fun isMihonBackup(name: String): Boolean` = the lowercased name ends with `.tachibk` or `.proto.gz`. Doc comment: such a file goes through [previewMihon] and its mapping step, not [importFile].
2. Tests first, `MihonImportTest.kt`, with `sampleMihonBackup()` and `SAMPLE_MIHON_INDEX` from the `testing` module (001.2).
   - Install a fake extension the way `LinkResolverTest.library` does: a repo row plus `upsertInstalled` with a signed manifest. Id `ms.ext`, name "Manga Site", domains `["mangasite.test"]`. Its bundle:
     ```js
     globalThis.extension = { async resolveUrl(url) {
       const m = /mangasite\.test\/manga\/(\w+)/.exec(url);
       return m ? { kind: "series", id: m[1] } : null; } };
     ```
   - A second extension `os.ext`, name "Other Site", domains `["othersite.test"]`, whose `resolveUrl` claims `/series/(\w+)` on any host.
   - A third, `nr.ext`, without `resolveUrl`.
   - The http client is `HttpClient(MockEngine { req -> if (req.url.toString() == "https://repo.example.test/index.min.json") respond(SAMPLE_MIHON_INDEX) else respond("", NotFound) })`, passed to `testLibrary(http = ...)`.

   Tests:
   - `previewCountsOnlyLibraryWorks`: works 3 (Delta is not a favorite); 3 categories with counts; sources 1001, 2002 and 3003 named from the backup (3003 from the broken list); one repo.
   - `previewWritesNothing`: tracked, pending and subscriptions are all empty afterwards.
   - `fetchReadsTheIndexes`: `baseUrls[1001] == "https://www.mangasite.test"`, `failed` is empty. A second repo that 404s is in `failed`.
   - `matchingByHostThenName`:
     - with hosts: 1001 -> `SourcePick("ms.ext", DOMAIN)`; 2002 ("Other Site") -> `SourcePick("os.ext", NAME)`; 3003 -> null;
     - without hosts (`null`): 1001 -> NAME ("Manga Site" equals the extension's name).
   - `importMergesWorksAndWaitsForChapters`: mapping = default categories, but "Later" -> `Status(PAUSED)`; sources `{1001: "ms.ext", 2002: "os.ext"}` (3003 absent); `baseUrls` from the fetch; follow on.
     - **Result**: added 2, notImported = `[Gamma / Gone Site / NO_SOURCE]`.
     - **Alpha**: a tracked row `("ms.ext", "alpha")` with type COMIC, title Alpha, poster, tags `["Favourites", "Reading"]`, status CURRENT (the MyAnimeList record, since no category maps to a status), score 80, `startedOn` from the record, progress 2.
     - **Alpha pending rows**: `/chapter/a1` and `/chapter/a2` finished, `/chapter/a3` page 4; none for a4.
     - **Beta**: status PAUSED (category wins over AniList's PLANNED), tag none, score 70, progress 1.
     - **External ids**: `tracked|ms.ext|alpha` has `mal:1234` (USER, confirmed); `tracked|os.ext|beta` has `anilist:5678`.
     - **Tracker records**: one per tracker, `service` "mal" and "anilist", raw status and score kept.
     - **Subscriptions**: kind SERIES for alpha and beta; `followed == 2`; no section or series call was made (the fake http of `extensionHttp` saw no request).
   - `importIsAMerge`: Alpha already tracked with status DROPPED, score 50, tags `["Mine"]`. After import: status DROPPED, score 50, tags `["Favourites", "Mine", "Reading"]` (sorted as `withTags` keeps them, i.e. union), `merged == 1`. An existing `mal` external id with another value stays. A pending row already there for `/chapter/a1` stays as it was.
   - `aSkippedCategoryAddsNothing` and `followOffAddsNoSubscription`.
   - `anExtensionThatDoesNotClaimTheLinkIsNotImported`: 1001 -> `nr.ext` gives Alpha `NOT_RECOGNISED`.
   - `withoutAnIndexTheExtensionsFirstDomainIsTheBase`: no `baseUrls`, 1001 -> `ms.ext`: the link resolved is `https://mangasite.test/manga/alpha`, so Alpha is imported.
   - `importingTwiceChangesNothing`: second run: added 0, merged 2, same pending rows and tags.
   - In `ImportsTest`: `isMihonBackup("Library.TACHIBK")` true, `("x.proto.gz")` true, `("x.json.gz")` false.
3. Implementation notes for `importMihon`:
   1. Load the installed extensions with `db.extensions().list()`.
   2. For each favorite manga (distinct by source and url), outside any transaction:
      - The extension is `mapping.sources[m.source]` and must be installed, else NO_SOURCE.
      - The base is `mapping.baseUrls[m.source]`, else `"https://" + manifest.domains.first()`.
      - The link is `m.url` when absolute, else `base.trimEnd('/') + "/" + m.url.trimStart('/')`.
      - If `"resolveUrl" !in ext.code` (as `LinkResolver` skips such bundles), or `callSourceOrNull(ext.id) { it.resolveUrl(link) }` gives no `UrlKind.SERIES` with a non-blank id, or throws (rethrow `CancellationException`), the work is NOT_RECOGNISED.
      - The key is `(ext.id, target.id)`: the source key is the extension id, as `LinkedText.kt:177` opens a claimed series. Works resolving to the same key merge.
   3. Status: walk `preview.categories` in order and take the first of the work's categories whose target is a `Status`. Else `trackerStatus` of the first tracking that maps. Else CURRENT when any chapter is read, PLANNED otherwise.
   4. Tags: the `Tag` targets' names, trimmed.
   5. Score, `startedOn` and `finishedOn`: the first tracking that has each (`trackerScore` and `trackerDate`, system zone).
   6. One `db.useWriterConnection { it.immediateTransaction { ... } }` for all rows:
      - **New work**: `TrackedWork(source, seriesId, ContentType.COMIC, title, link, thumbnailUrl, status, score, startedOn = ..., finishedOn = ..., addedAtMillis = dateAdded > 0 ? dateAdded : now, updatedAtMillis = now).withTags(tags)`.
      - **Existing work**: `row.withTags(row.tagList + tags)` with `score ?: imported`, `startedOn ?: imported`, `finishedOn ?: imported`; bump `updatedAtMillis` only when something changed.
      - **Pending rows**: one per chapter that is read or has `lastPageRead > 0`, with a non-blank url: `PendingProgress(source, seriesId, chapterPath(url), number = chapterNumber >= 0 ? chapterNumber : null, title = name, finished = read, page = read ? 0 : lastPageRead, addedAtMillis = now)`, through `insertIgnore`. Count the ones inserted.
      - **External ids**: for each tracking with `trackerScheme` and `remoteId`, put `ExternalId(LocalKeys.tracked(source, seriesId), scheme, id, USER, confirmed = true, now)` only when no row of that scheme exists.
      - **Tracker records**: upsert `TrackerRecord(source, seriesId, trackerService(syncId), remoteId.orEmpty(), libraryId.takeIf { it > 0 }, title, trackingUrl, status, score, lastChapterRead, totalChapters, dates, now)`.
      - **Progress**: finally set `progress = db.tracked().finishedEntries(source, seriesId)` on the stored row.
   7. After the transaction, with follow on, call `subscriptions.importAll(...)` with `Subscription(source, seriesId, title, url = link, avatar = thumbnailUrl, kind = SubscriptionKind.SERIES)` for works not subscribed yet. It inserts without loading anything, and the next refresh round loads them (`why:` comment). `followed` is the number it added.
   8. `fetchMihonSourceHosts`: for each repo, `mihonIndexUrl` (skip it into `failed` when null), then `http.getLimited(url, 8 * 1024 * 1024)` (the internal helper in `extension/Repos.kt`), then `parseMihonIndex`. Merge the maps; any failure puts the repo in `failed`. Add a `why:` comment: data only, nothing is run (ADR 0087).
   9. `matchMihonSources`: build `ExtensionDomains` from each installed extension's `parsedManifest()` (`domains`, `name`, `sources.map { it.name }`; skip ones whose manifest does not parse). Then `matchByHost` on the base URL if known, else `matchByName`.
4. Run the acceptance commands; commit with `Refs #173`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*MihonImportTest*' --tests '*ImportsTest*' --tests '*MihonBackupTest*' --tests '*PendingProgressTest*'
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest
grep -q 'fun Library.importMihon' core/src/commonMain/kotlin/library/MihonImport.kt
grep -q 'fun isMihonBackup' core/src/commonMain/kotlin/library/Imports.kt
flock /tmp/tyba-gradle.lock sh scripts/check.sh
```

## Risks
- `resolveUrl` runs extension JS once per work. A big library (hundreds of works) takes a while; the UI shows progress (004.1). An extension's `resolveUrl` that does network calls would load its source; this is the same path as opening a link, which the ADR accepts.
- `getLimited` and `parsedManifest` are `internal` and `public` in the `extension` package of the same module, so they can be used directly.
- Mihon's `title` may be blank: fall back to the url path for display.
- Status mapping only knows MyAnimeList and AniList codes (001.2); other trackers fall through to the read-chapters default.
