---
id: 001.2
title: Read a Mihon backup (.tachibk) and its repo index, with the pure matching rules
wave: 001
depends_on: []
---

## Goal
First part of #173 (commit ends with `Refs #173`). An own reader for Mihon's backup format: a gzip'd protobuf, read with `kotlinx-serialization-protobuf`. The app already uses kotlinx serialization and its compiler plugin, and the library is multiplatform, from JetBrains and Apache-2.0, so it is picked on its merits. No Mihon code is copied: only the field numbers of the format are used, and only the fields the import needs. Add the pure helpers that later waves need: the repo index parser, source matching by host and by name, the chapter-link normal form, and the tracker mappings. Everything is internal, test-first, and writes nothing to the database.

## Scope
In scope:
- The library dependency.
- `core/src/commonMain/kotlin/library/MihonBackup.kt` (new): models, decode, helpers.
- A public protobuf fixture writer in the `testing` module.
- `core/src/commonTest/kotlin/library/MihonBackupTest.kt`.

Not in scope:
- Database tables, the import itself, the UI (waves 002-004).
- Any network call.
- Do not touch `Backup.kt`, `Startup.kt` or `DataSettings.kt` (sibling 001.1), or the journey and `strings_series.xml` (sibling 001.3).

## Files
- `gradle/libs.versions.toml`
- `core/build.gradle.kts`
- `core/src/commonMain/kotlin/library/MihonBackup.kt` (new)
- `testing/src/commonMain/kotlin/MihonFixture.kt` (new)
- `core/src/commonTest/kotlin/library/MihonBackupTest.kt` (new)

## Steps
1. Dependency:
   - `gradle/libs.versions.toml` `[libraries]`: `serialization-protobuf = { module = "org.jetbrains.kotlinx:kotlinx-serialization-protobuf", version.ref = "serialization" }`.
   - `core/build.gradle.kts` commonMain: `implementation(libs.serialization.protobuf)`.
2. Fixture writer, `testing/src/commonMain/kotlin/MihonFixture.kt`, package `io.gitlab.marcosfariasdev.tyba.core.library`. It is public; later waves (core and ui tests) use it. It is a hand-written protobuf writer, independent of kotlinx, so the reader is tested against bytes it did not write.
   ```kotlin
   /** A minimal protobuf writer for test fixtures: fields in the order written, repeated scalars unpacked unless [packedVarints]. */
   public class ProtoWriter {
       public fun varint(field: Int, value: Long)          // wire type 0
       public fun bool(field: Int, value: Boolean)
       public fun float(field: Int, value: Float)          // wire type 5, little endian
       public fun string(field: Int, value: String)        // wire type 2
       public fun message(field: Int, build: ProtoWriter.() -> Unit)
       public fun packedVarints(field: Int, values: List<Long>)
       public fun bytes(): ByteArray
   }
   /** [build] as a .tachibk file: the protobuf, gzip'd. */
   public fun tachibk(build: ProtoWriter.() -> Unit): ByteArray
   /** The fixture of MihonBackupTest and the import tests; see the KDoc for what it holds. */
   public fun sampleMihonBackup(): ByteArray
   /** A repo index.min.json that maps source 1001 to https://www.mangasite.test. */
   public const val SAMPLE_MIHON_INDEX: String
   ```
   `sampleMihonBackup()` holds:
   - Categories (field 2): "Reading" order 1, "Favourites" order 2, "Later" order 3.
   - Sources (field 101): 1001 "Manga Site", 2002 "Other Site". Field 100, the old broken-source list, also has 3003 "Gone Site".
   - Repo (field 106): `https://repo.example.test`, name "Example".
   - Unknown fields to skip: field 104 with a nested message, and genre field 7 on a manga.
   - Manga "Alpha": source 1001, url `/manga/alpha`, thumbnail `https://img.test/a.png`, dateAdded 1_600_000_000_000, categories [1, 2]. Chapters:
     - `/chapter/a1` "Ch. 1", read, number 1.0
     - `/chapter/a2` "Ch. 2", read, number 2.0
     - `https://www.mangasite.test/chapter/a3` "Ch. 3", not read, lastPageRead 4, number 3.0
     - `/chapter/a4` "Ch. 4", unread, number 4.0
     Tracking: syncId 1 (MyAnimeList), mediaId (field 100) 1234, status 1, score 8.0, startedReadingDate 1_700_000_000_000, trackingUrl `https://myanimelist.net/manga/1234`, title "Alpha".
   - Manga "Beta": source 2002, url `/series/beta`, categories [3]. Chapter `/c/b1` "1", read, number 1.0. Tracking: syncId 2 (AniList), mediaIdInt (field 3) 5678, status 5, score 70.0.
   - Manga "Gamma": source 3003, url `/g`, no chapters.
   - Manga "Delta": source 1001, url `/manga/delta`, favorite (field 100) false.
   - `SAMPLE_MIHON_INDEX` = `[{"name":"Manga Site","pkg":"p","sources":[{"name":"Manga Site","lang":"en","id":"1001","baseUrl":"https://www.mangasite.test"}]},{"name":"Bad","sources":[{"id":"x","baseUrl":"https://bad.test"},{"id":"77"}]}]`.
3. Tests first, `MihonBackupTest.kt`:
   - `readsTheFieldsTheImportNeeds`: decode `sampleMihonBackup()`. Check every value above: favorites, categories, chapters with read, page and number, tracking with mediaId and mediaIdInt, sources from both 100 and 101, and the repo.
   - `aMissingFavoriteMeansInTheLibrary`: a manga without field 100 has `favorite == true`; Delta is false.
   - `packedCategoriesReadToo`: `packedVarints(17, listOf(1, 2))` decodes like the unpacked form.
   - `notAGzipOrNotAProtobufIsRejected`: plain bytes -> `BackupRejected`; gzip of garbage -> `BackupRejected`.
   - `aFileTooLargeIsRejected`: `decodeMihonBackup(bytes, maxBytes = 1024)` on a fixture larger than 1 KiB unpacked -> `BackupRejected`.
   - `readsARepoIndex`: `parseMihonIndex(SAMPLE_MIHON_INDEX) == mapOf(1001L to "https://www.mangasite.test")`; bad ids and missing baseUrls are skipped. Numeric `"id": 1001` reads too. Non-JSON -> empty map.
   - `theIndexUrl`: `mihonIndexUrl("https://raw.example/repo/") == "https://raw.example/repo/index.min.json"`; an `http://` or non-URL base -> null.
   - `matchesAnExtensionByHost`:
     - baseUrl `https://www.mangasite.test` matches an extension with domains `["mangasite.test"]`;
     - also one with `["www.mangasite.test"]`;
     - `https://m.mangasite.test` matches `["mangasite.test"]` (subdomain);
     - an exact host beats a parent-domain match;
     - nothing -> null.
   - `matchesAnExtensionByName`: "Manga Site" matches an extension named "MangaSite" or with a `SourceSpec` named "manga site" (case, spaces and punctuation ignored); two candidates -> null.
   - `chapterPaths`:
     - `chapterPath("https://www.site.test/c/1/?p=2") == "/c/1?p=2"` (trailing slash before the query dropped);
     - `chapterPath("/c/1/") == "/c/1"`;
     - `chapterPath("c/1") == "/c/1"`;
     - `chapterPath("") == ""`.
   - `trackerMappings`:
     - `trackerService(1) == "mal"`, `(2) "anilist"`, `(7) "mangaupdates"`, `(99) "mihon-tracker-99"`;
     - `trackerScheme` gives an external id scheme only for mal, anilist and mangaupdates (ADR 0072's known schemes), else null;
     - `trackerStatus(1, 1) == CURRENT`, `(1, 6) == PLANNED`, `(1, 7) == REPEATING`, `(2, 5) == PLANNED`, `(2, 3) == PAUSED`, `(3, 1) == null`;
     - `trackerScore(1, 8f) == 80`, `(2, 70f) == 70`, `(7, 7.5f) == 75`, `(1, 0f) == null`;
     - `trackerDate(0, zone) == null`, and a known millis gives its ISO date in the zone.
4. `MihonBackup.kt`. Each class gets a doc comment naming its message. Use `@OptIn(ExperimentalSerializationApi::class)`, `@Serializable` and `@ProtoNumber`, with Kotlin defaults for absent fields:
   - `MBackup`: 1 `manga: List<MManga>`, 2 `categories: List<MCategory>`, 100 `brokenSources: List<MSource>`, 101 `sources: List<MSource>`, 106 `repos: List<MRepo>`, each defaulting to `emptyList()`.
   - `MManga`: 1 `source: Long = 0`, 2 `url: String = ""`, 3 `title: String = ""`, 9 `thumbnailUrl: String? = null`, 13 `dateAdded: Long = 0`, 16 `chapters: List<MChapter>`, 17 `categories: List<Long>` (category `order` values), 18 `tracking: List<MTracking>`, 100 `favorite: Boolean = true` (`why:` Mihon leaves the field out when it is true).
   - `MChapter`: 1 `url = ""`, 2 `name = ""`, 4 `read = false`, 6 `lastPageRead: Long = 0` (0-based), 9 `chapterNumber: Float = 0f` (negative: unknown).
   - `MCategory`: 1 `name = ""`, 2 `order: Long = 0`.
   - `MTracking`: 1 `syncId: Int = 0`, 2 `libraryId: Long = 0`, 3 `mediaIdInt: Int = 0`, 4 `trackingUrl = ""`, 5 `title = ""`, 6 `lastChapterRead: Float = 0f`, 7 `totalChapters: Int = 0`, 8 `score: Float = 0f`, 9 `status: Int = 0`, 10 `startedReadingDate: Long = 0`, 11 `finishedReadingDate: Long = 0`, 100 `mediaId: Long = 0`. Add `val remoteId: String? get()` = `mediaId` when > 0, else `mediaIdInt` when > 0, as a string.
   - `MSource`: 1 `name = ""`, 2 `sourceId: Long = 0`. `MRepo`: 1 `baseUrl = ""`, 2 `name = ""`.
   - `internal const val MIHON_MAX_BYTES = 64 * 1024 * 1024`.
   - `internal fun decodeMihonBackup(bytes: ByteArray, maxBytes: Int = MIHON_MAX_BYTES): MBackup`:
     - Require the gzip magic `0x1f 0x8b`, else `BackupRejected("Not a Mihon backup")`.
     - Gunzip with the cap, as `decode` in `Backup.kt` does, giving `BackupRejected("Backup is too large")`.
     - `ProtoBuf.decodeFromByteArray(MBackup.serializer(), raw)`; a `SerializationException` or `IllegalArgumentException` becomes `BackupRejected("Not a Mihon backup")`.
   - `internal fun parseMihonIndex(json: String): Map<Long, String>`: a JSON array of extensions, each with `sources: [{id, baseUrl}]`. The id is a string or a number (`toLongOrNull`). Use `Json { ignoreUnknownKeys = true }` and `JsonElement` walking; anything unreadable is skipped.
   - `internal fun mihonIndexUrl(repoBaseUrl: String): String?`: https only (`why:` the fetch must not go in the clear).
   - `internal data class ExtensionDomains(val id: String, val name: String, val domains: List<String>, val sourceNames: List<String>)`.
   - `internal fun matchByHost(baseUrl: String, extensions: List<ExtensionDomains>): String?`:
     - The host is `linkDomain(baseUrl)` (`Links.kt`; it lowercases and drops `www.`).
     - An exact match is a domain with `www.` stripped equal to the host.
     - Otherwise `hostAllowed(host, domains)` (`extension/Trust.kt`).
     - Exact matches win; ties go to the first extension in the list.
   - `internal fun matchByName(name: String, extensions: List<ExtensionDomains>): String?`: compare `lowercase().filter(Char::isLetterOrDigit)` against the extension name and each source name. Exactly one extension must match, else null.
   - `internal fun chapterPath(url: String): String`: drop the scheme and host when there is `://`; ensure a leading `/`; trim a trailing `/` before the query and at the end (keep `/` alone); keep the query; drop a `#fragment`. A blank input gives "".
   - `internal fun trackerService(syncId: Int): String`: 1 mal, 2 anilist, 3 kitsu, 4 shikimori, 5 bangumi, 6 komga, 7 mangaupdates, 8 kavita, 9 suwayomi, else `mihon-tracker-<id>`.
   - `internal fun trackerScheme(syncId: Int): String?`: mal, anilist and mangaupdates only.
   - `internal fun trackerStatus(syncId: Int, status: Int): TrackStatus?`:
     - MyAnimeList (1): 1 CURRENT, 2 COMPLETED, 3 PAUSED, 4 DROPPED, 6 PLANNED, 7 REPEATING.
     - AniList (2): 1 CURRENT, 2 COMPLETED, 3 PAUSED, 4 DROPPED, 5 PLANNED, 6 REPEATING.
     - Others: null.
   - `internal fun trackerScore(syncId: Int, score: Float): Int?`: 0 or less gives null. AniList (2), or any score over 10, is already on 100 points; otherwise multiply by 10. Round and clamp to 1..100. Add a `why:` comment on the scales.
   - `internal fun trackerDate(millis: Long, zone: ZoneId): String?`: 0 or less gives null; otherwise the ISO `LocalDate` in the zone.
5. Run the acceptance commands; commit with `Refs #173`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*MihonBackupTest*'
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest
grep -q 'kotlinx-serialization-protobuf' gradle/libs.versions.toml
test -f core/src/commonMain/kotlin/library/MihonBackup.kt
test -f testing/src/commonMain/kotlin/MihonFixture.kt
```

## Risks
- The field numbers and tracker status codes come from the published format as understood here. The fixture is hand-written from the same understanding, so it cannot catch a wrong number. If a real `.tachibk` is at hand, check that it decodes and that counts look right; note in the PR whether that was done.
- kotlinx protobuf and packed repeated varints: if `packedCategoriesReadToo` fails, keep `categories` unpacked in the model and add a fallback that reads field 17 by hand. Do not drop the test.
- Nullable `thumbnailUrl` with protobuf: if the serializer rejects a nullable string, use `String = ""` and map blank to null at use.
- Siblings: 001.1 owns `Backup.kt`, `Startup.kt`, `DataSettings.kt`, `BackupDialogs.kt`, `strings_data.xml`, `PrefRegistry.kt`, `ModulePrefs.kt` and `testing/src/commonMain/kotlin/MemoryBackupFolder.kt`. 001.3 owns the journey and `strings_series.xml`. Do not edit them.
