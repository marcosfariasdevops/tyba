package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import okio.Buffer
import okio.GzipSource
import okio.buffer
import okio.use
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SERIES_BUNDLE = """globalThis.extension = { async resolveUrl(url) {
  const m = /\/(?:manga|series)\/(\w+)/.exec(url);
  return m ? { kind: "series", id: m[1] } : null; } };"""

/** The messages of a Mihon backup with the fields that Mihon itself cannot do without, which it refuses the whole file for. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
private class StrictBackup(@ProtoNumber(1) val manga: List<StrictManga>, @ProtoNumber(2) val categories: List<StrictCategory> = emptyList(), @ProtoNumber(101) val sources: List<StrictSource> = emptyList())

@OptIn(ExperimentalSerializationApi::class)
@Serializable
private class StrictManga(
    @ProtoNumber(1) val source: Long,
    @ProtoNumber(2) val url: String,
    @ProtoNumber(16) val chapters: List<StrictChapter> = emptyList(),
    @ProtoNumber(18) val tracking: List<StrictTracking> = emptyList(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
private class StrictChapter(@ProtoNumber(1) val url: String, @ProtoNumber(2) val name: String)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
private class StrictCategory(@ProtoNumber(1) val name: String)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
private class StrictTracking(@ProtoNumber(1) val syncId: Int, @ProtoNumber(2) val libraryId: Long)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
private class StrictSource(@ProtoNumber(1) val name: String = "", @ProtoNumber(2) val sourceId: Long)

/** docs/backup.md, "Exporting to Mihon": what goes into the file, and what stays out. */
class MihonExportTest {
    private val listNames = mapOf(
        TrackStatus.CURRENT to "Reading",
        TrackStatus.PLANNED to "Plan to read",
        TrackStatus.COMPLETED to "Read",
        TrackStatus.PAUSED to "On hold",
        TrackStatus.DROPPED to "Dropped",
        TrackStatus.REPEATING to "Rereading",
    )

    private suspend fun graph(): TestGraph {
        val l = testGraph()
        val keys = Keys()
        val repo = "https://repo.test/index.json"
        l.db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        listOf(Triple("ms.ext", "Manga Site", "mangasite.test"), Triple("os.ext", "Other Site", "othersite.test"), Triple("nr.ext", "Newcomer", "nr.test")).forEachIndexed { i, (id, name, domain) ->
            val mb = lenientJson.encodeToString(Manifest(id, name, "1.0.0", "2.0.0", listOf(domain), setOf(Capability.DETAIL), audience = Audience.GENERAL))
            l.db.extensions().upsertInstalled(InstalledExtension(id, repo, name, "1.0.0", mb, SERIES_BUNDLE, keys.sign(mb.encodeToByteArray(), SERIES_BUNDLE.encodeToByteArray()), installedAtMillis = 10L + i))
        }
        return l
    }

    private suspend fun imported(): TestGraph = graph().also { l ->
        val preview = l.backup.previewMihon(sampleMihonBackup())
        l.backup.importMihon(preview, MihonMapping(preview.defaultCategoryTargets(), mapOf(1001L to "ms.ext", 2002L to "os.ext")))
    }

    private fun comic(source: String, id: String, title: String, url: String, status: TrackStatus = TrackStatus.CURRENT) = TrackedWork(source, id, ContentType.COMIC, title, url, status = status, addedAtMillis = 7, updatedAtMillis = 7)

    private fun chapter(source: String, series: String, id: String, number: Double?, url: String, title: String = "Ch. $id", finished: Boolean = true, page: Long = 0) = HistoryEntry(source, id, ContentType.COMIC, title, url, positionMillis = page, lastWatchedAtMillis = 1, finished = finished, entry = EntryRef(series, series, number = number))

    private suspend fun TestGraph.exported() = backup.exportMihon(listNames)

    private fun MihonExport.read(): MBackup = decodeMihonBackup(bytes)

    private fun MBackup.work(title: String) = manga.single { it.title == title }

    private fun MBackup.categoriesOf(m: MManga) = m.categories.map { order -> categories.single { it.order == order }.name }

    private fun MManga.marks() = chapters.map { listOf(it.url, it.read, it.lastPageRead, it.chapterNumber) }

    @Test fun anImportedLibraryGoesBackAsItCame() = runTest {
        val export = imported().exported()
        assertEquals(2, export.works)
        assertTrue(export.notExported.isEmpty())
        val b = export.read()
        assertEquals(setOf(1001L to "Manga Site", 2002L to "Other Site"), b.sources.map { it.sourceId to it.name }.toSet())
        val alpha = b.work("Alpha")
        assertEquals(1001L to "/manga/alpha", alpha.source to alpha.url)
        assertEquals("https://img.test/a.png", alpha.thumbnailUrl)
        assertEquals(1_600_000_000_000, alpha.dateAdded)
        assertTrue(alpha.favorite)
        assertEquals(setOf("Reading", "Favourites"), b.categoriesOf(alpha).toSet())
        assertEquals(listOf<List<Any>>(listOf("/chapter/a1", true, 0L, 1f), listOf("/chapter/a2", true, 0L, 2f), listOf("/chapter/a3", false, 4L, 3f)), alpha.marks())
        val mal = alpha.tracking.single()
        assertEquals(listOf<Any?>(1, "1234", 11L, 1, 8f, 2f), listOf(mal.syncId, mal.remoteId, mal.libraryId, mal.status, mal.score, mal.lastChapterRead))
        assertEquals("https://myanimelist.net/manga/1234", mal.trackingUrl)
        assertEquals(trackerDate(1_700_000_000_000, systemTimeZone()), trackerDate(mal.startedReadingDate, systemTimeZone()))
        val beta = b.work("Beta")
        assertEquals(listOf("Plan to read", "Later"), b.categoriesOf(beta))
        val aniList = beta.tracking.single()
        assertEquals(listOf<Any?>(2, "5678", 5, 70f), listOf(aniList.syncId, aniList.remoteId, aniList.status, aniList.score))
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun mihonCanReadEveryMessage() = runTest {
        val l = imported()
        l.db.tracked().upsert(comic("ms.ext", "gamma", "Gamma", "https://mangasite.test/manga/gamma"))
        l.db.history().upsert(chapter("ms.ext", "gamma", "g1", 1.0, "https://mangasite.test/chapter/g1", title = ""))
        l.db.externalIds().put(ExternalId("tracked|ms.ext|gamma", "anilist", "77", ExternalIdOrigin.USER, true, 1))
        val raw = GzipSource(Buffer().write(l.exported().bytes)).buffer().use { it.readByteArray() }
        val b = ProtoBuf.decodeFromByteArray(StrictBackup.serializer(), raw)
        assertEquals(3, b.manga.size)
        assertEquals("", b.manga.single { it.url == "/manga/gamma" }.chapters.single().name)
        assertEquals(listOf(0L), b.manga.single { it.url == "/manga/gamma" }.tracking.map { it.libraryId })
        assertTrue(b.categories.isNotEmpty() && b.sources.size == 2)
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun whatMihonNeedsIsWrittenAlsoWhenItIsEmpty() {
        val backup = MBackup(listOf(MManga(chapters = listOf(MChapter()), tracking = listOf(MTracking()))), listOf(MCategory()), sources = listOf(MSource()))
        val raw = GzipSource(Buffer().write(encodeMihonBackup(backup))).buffer().use { it.readByteArray() }
        val b = ProtoBuf.decodeFromByteArray(StrictBackup.serializer(), raw)
        assertEquals(0L to "", b.manga.single().source to b.manga.single().url)
        assertEquals("", b.categories.single().name)
        assertEquals(0L, b.sources.single().sourceId)
    }

    @Test fun aWorkFoundHereGetsTheAddressMihonHasForIt() = runTest {
        val l = imported()
        // why: a source may show a work at another address than the one Mihon's extension keeps
        l.db.tracked().upsert(comic("ms.ext", "gamma", "Gamma", "https://mangasite.test/title/gamma", TrackStatus.PAUSED).copy(score = 65))
        l.db.history().insertAll(
            listOf(
                chapter("ms.ext", "gamma", "g1", 1.0, "https://mangasite.test/chapter/g1/?v=2"),
                chapter("ms.ext", "gamma", "g2", 2.5, "https://mangasite.test/chapter/g2", finished = false, page = 3),
                chapter("ms.ext", "gamma", "g3", 3.0, "https://mangasite.test/chapter/g3", finished = false),
                chapter("ms.ext", "gamma", "gx", null, ""),
            ),
        )
        l.db.externalIds().put(ExternalId("tracked|ms.ext|gamma", "mal", "42", ExternalIdOrigin.USER, true, 1))
        l.db.externalIds().put(ExternalId("tracked|ms.ext|gamma", "anilist", "43", ExternalIdOrigin.SERVICE, false, 1))
        val b = l.exported().read()
        val gamma = b.work("Gamma")
        assertEquals(1001L to "/manga/gamma", gamma.source to gamma.url)
        assertEquals(listOf("On hold"), b.categoriesOf(gamma))
        assertEquals(listOf<List<Any>>(listOf("gx", true, 0L, -1f), listOf("/chapter/g1/?v=2", true, 0L, 1f), listOf("/chapter/g2", false, 3L, 2.5f)), gamma.marks())
        val mal = gamma.tracking.single()
        assertEquals(listOf<Any?>(1, "42", 3, 6.5f, 1f), listOf(mal.syncId, mal.remoteId, mal.status, mal.score, mal.lastChapterRead))
        assertEquals("https://myanimelist.net/manga/42", mal.trackingUrl)
        assertEquals("Gamma", mal.title)
    }

    @Test fun aWorkWhoseExtensionHasNoMihonSourceIsListed() = runTest {
        val l = imported()
        l.db.tracked().insertAll(
            listOf(
                comic("nr.ext", "n", "New", "https://nr.test/manga/n"),
                comic("gone.ext", "g", "Gone", "https://gone.test/manga/g"),
                comic("nr.ext", "v", "Video", "https://nr.test/v").copy(type = ContentType.VIDEO),
                comic("nr.ext", "b", "Book", "https://nr.test/b").copy(type = ContentType.BOOK),
            ),
        )
        val export = l.exported()
        assertEquals(2, export.works)
        assertEquals(setOf(NotExported("New", "Newcomer", NotExportedReason.NO_SOURCE), NotExported("Gone", "gone.ext", NotExportedReason.NO_SOURCE)), export.notExported.toSet())
        assertEquals(setOf("Alpha", "Beta"), export.read().manga.map { it.title }.toSet())
    }

    /** A comic that is left out and one that is not, both rated for adults, beside one left out that anyone may see. */
    private suspend fun withAdultWorks(style: SfwStyle?, max: ContentRating = ContentRating.PORNOGRAPHIC): MihonExport {
        val l = imported()
        l.db.tracked().insertAll(
            listOf(
                comic("nr.ext", "n", "New", "https://nr.test/manga/n"),
                comic("nr.ext", "x", "Night", "https://nr.test/manga/x"),
                comic("ms.ext", "gamma", "Gamma", "https://mangasite.test/manga/gamma"),
            ),
        )
        l.db.history().insertAll(
            listOf(
                chapter("nr.ext", "x", "x1", 1.0, "https://nr.test/c/1").copy(contentRating = ContentRating.EROTICA),
                chapter("ms.ext", "gamma", "g1", 1.0, "https://mangasite.test/chapter/g1").copy(contentRating = ContentRating.EROTICA),
            ),
        )
        l.prefs.set(MaxContentRatingPref, max)
        l.prefs.set(SfwModePref, style != null)
        l.prefs.set(SfwStylePref, style ?: SfwStyle.BLUR)
        return l.exported()
    }

    private fun MihonExport.listed() = notExported.map { it.title to it.blurred }

    @Test fun whatTheGateHidesIsInTheFileAndNotInTheList() = runTest {
        for (export in listOf(withAdultWorks(SfwStyle.HIDE), withAdultWorks(null, max = ContentRating.SUGGESTIVE))) {
            assertEquals(listOf("New" to false), export.listed())
            assertEquals(setOf("Alpha", "Beta", "Gamma"), export.read().manga.map { it.title }.toSet())
        }
    }

    @Test fun whatTheGateBlursIsListedAsBlurred() = runTest {
        val export = withAdultWorks(SfwStyle.BLUR)
        assertEquals(listOf("New" to false, "Night" to true), export.listed())
        assertEquals(3, export.works)
        assertEquals(listOf("New" to false, "Night" to false), withAdultWorks(null).listed())
    }

    @Test fun aLoginInAnAddressStaysOutOfTheFile() = runTest {
        val l = imported()
        // why: an import learns a source without a base when it writes its addresses whole
        l.prefs.set(MihonSourcesPref, listOf(MihonSourceLink(9, "Home server", "nr.ext", 1, null)))
        l.db.tracked().upsert(comic("nr.ext", "n", "New", "https://ann:pass@nr.test/manga/n").copy(poster = "https://ann:pass@nr.test/n.png"))
        l.db.history().upsert(chapter("nr.ext", "n", "n1", 1.0, "https://ann:pass@nr.test/c/1"))
        val new = l.exported().read().work("New")
        assertEquals(listOf("https://nr.test/manga/n", "https://nr.test/n.png", "https://nr.test/c/1"), listOf(new.url, new.thumbnailUrl, new.chapters.single().url))
    }

    @Test fun onlyTheLoginLeavesAnAddress() {
        assertEquals("https://a.test/m", withoutUserInfo("https://ann:p@ss@a.test/m"))
        assertEquals("https://a.test?q=1", withoutUserInfo("https://ann@a.test?q=1"))
        for (url in listOf("https://a.test/@ann", "https://a.test?mail=a@b", "https://a.test#a@b", "/@ann/1", "a@b", "")) assertEquals(url, withoutUserInfo(url))
    }

    @Test fun aWorkGoesByWhicheverOfItsSourcesMihonHas() = runTest {
        val l = imported()
        l.db.tracked().delete("ms.ext", "alpha")
        l.db.pendingProgress().deleteForWork("ms.ext", "alpha")
        l.db.tracked().upsert(comic("nr.ext", "h", "Home", "https://nr.test/manga/h"))
        l.db.workSources().upsertAll(
            listOf("nr.ext" to "h", "ms.ext" to "alpha").mapIndexed { i, (s, id) -> WorkSource(s, id, "nr.ext", "h", i, s, if (s == "ms.ext") "https://mangasite.test/manga/alpha" else "https://nr.test/manga/h", null, ContentType.COMIC, 1) },
        )
        l.db.history().insertAll(
            listOf(
                chapter("nr.ext", "h", "h1", 1.0, "https://nr.test/c/1"),
                chapter("nr.ext", "h", "h2", 2.0, "https://nr.test/c/2"),
                chapter("nr.ext", "h", "h3", 3.0, "https://nr.test/c/3", finished = false, page = 2),
                chapter("ms.ext", "alpha", "a1", 1.0, "https://mangasite.test/chapter/a1", finished = false, page = 5),
            ),
        )
        val export = l.exported()
        val home = export.read().work("Home")
        assertEquals(1001L to "/manga/alpha", home.source to home.url)
        assertEquals(listOf<List<Any>>(listOf("/chapter/a1", true, 0L, 1f), listOf("/c/2", true, 0L, 2f)), home.marks(), "what was read elsewhere counts by number")
        assertTrue(export.notExported.isEmpty())
    }

    @Test fun theListsKeepTheirOrderAndEachIsOnce() = runTest {
        val l = imported()
        l.db.tracked().upsert(comic("ms.ext", "gamma", "Gamma", "https://mangasite.test/manga/gamma", TrackStatus.DROPPED).withTags(listOf("Reading", "Art")))
        val b = l.exported().read()
        assertEquals(listOf("Reading", "Plan to read", "Dropped", "Art", "Favourites", "Later"), b.categories.map { it.name })
        assertEquals(b.categories.indices.map { it.toLong() }, b.categories.map { it.order })
        assertEquals(listOf("Reading", "Dropped", "Art"), b.categoriesOf(b.work("Gamma")))
    }

    @Test fun theSourcesOfAKotatsuBackupAreNotMihons() = runTest {
        val l = graph()
        val work = BackupWork(ContentType.COMIC, MManga(source = 5, url = "https://mangasite.test/manga/alpha", title = "Alpha"), emptySet())
        val preview = MihonPreview(WorksBackup(ForeignApp.KOTATSU, listOf(work), emptyList(), listOf(MSource("SITE", 5))))
        assertEquals(1, l.backup.importMihon(preview, MihonMapping(emptyMap(), mapOf(5L to "ms.ext"))).added)
        assertEquals(listOf(NotExported("Alpha", "Manga Site", NotExportedReason.NO_SOURCE)), l.exported().notExported)
    }

    @Test fun anEmptyLibraryGivesAnEmptyBackup() = runTest {
        val export = graph().exported()
        assertEquals(0, export.works)
        assertTrue(export.read().manga.isEmpty())
    }

    private fun source(base: String?, slash: Boolean = true, before: String? = null, after: String = "", id: Long = 1, works: Int = 1) = MihonSourceLink(id, "S", "x", works, base, slash, before, after)

    @Test fun anAddressIsWrittenAsTheSourceWritesIt() {
        assertEquals("/manga/a?b=1", source("https://a.test").linkOf("a", "https://a.test/manga/a?b=1"))
        assertEquals("/manga/a", source("https://a.test/en/").linkOf("a", "https://a.test/en/manga/a"))
        assertEquals("/manga/a", source("https://a.test").linkOf("a", "https://www.a.test/manga/a"))
        assertEquals("/", source("https://a.test").linkOf("a", "https://b.test"))
        assertEquals("manga/a", source("https://a.test", slash = false).linkOf("a", "https://a.test/manga/a"))
        assertEquals("https://a.test/manga/a", source(null).linkOf("a", "https://a.test/manga/a"))
        assertEquals("/m/a.html", source("https://a.test", before = "/m/", after = ".html").linkOf("a", ""))
        assertNull(source("https://a.test").linkOf("a", ""))
    }

    @Test fun theSourceServingTheAddressWinsThenTheOneWithMoreWorks() {
        val sources = listOf(source("https://a.test", id = 1), source("https://b.test", id = 2, works = 9), source("https://b.test", id = 3))
        assertEquals(1L, sources.ofExtension("x", "https://a.test/m")?.id)
        assertEquals(2L, sources.ofExtension("x", "https://c.test/m")?.id)
        assertNull(sources.ofExtension("y", "https://a.test/m"))
    }

    private fun resolved(url: String, id: String, source: Long = 1, base: String = "https://a.test") = ResolvedWork("x", id, absoluteLink(base, url), BackupWork(ContentType.COMIC, MManga(source = source, url = url, title = id), emptySet()))

    @Test fun anImportLearnsHowASourceWritesItsAddresses() {
        fun learn(vararg works: ResolvedWork) = mihonSourcesOf(works.toList(), mapOf(1L to "S")).single()
        assertEquals(source("https://a.test", before = "/m/", after = ".html", works = 2), learn(resolved("/m/one.html", "one"), resolved("/m/two.html", "two")))
        assertEquals(source("https://a.test", works = 2), learn(resolved("/m/one-x", "one"), resolved("/m/two-y", "two")), "no one shape for both")
        assertEquals(source("https://a.test", before = null), learn(resolved("/m/12", "2")), "an id inside another word is no id")
        assertEquals(source("https://a.test", slash = false, before = ""), learn(resolved("one", "one")))
        assertEquals(source(null, slash = false, before = "https://a.test/m/"), learn(resolved("https://a.test/m/one", "one")))
        val series = ResolvedWork("x", "v", "https://a.test/v", BackupWork(ContentType.VIDEO, MManga(source = 1, url = "/v"), emptySet()))
        assertTrue(mihonSourcesOf(listOf(series), emptyMap()).isEmpty(), "Mihon has no video")
    }

    @Test fun trackersAndTheirCodesGoBack() {
        for (id in listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 101, 102, 55)) assertEquals(id, trackerSyncId(trackerService(id)))
        assertNull(trackerSyncId("nope"))
        for (tracker in listOf(1, 2)) for (status in TrackStatus.entries) assertEquals(status, trackerStatus(tracker, checkNotNull(trackerCode(tracker, status))))
        assertEquals(listOf(0, 1, 2, 3, 4, 0), listOf(TrackStatus.CURRENT, TrackStatus.PLANNED, TrackStatus.COMPLETED, TrackStatus.DROPPED, TrackStatus.PAUSED, TrackStatus.REPEATING).map { trackerCode(7, it) })
        assertNull(trackerCode(3, TrackStatus.CURRENT))
        assertEquals(80, trackerScore(1, trackerPoints(1, 80)))
        assertEquals(80, trackerScore(2, trackerPoints(2, 80)))
    }

    @Test fun theSourcesAreKeptAcrossImports() {
        val old = listOf(source("https://a.test", id = 1, works = 3), source("https://b.test", id = 2))
        assertEquals(setOf(1L to 5, 2L to 1), old.learned(listOf(source("https://a.test", id = 1, works = 5))).map { it.id to it.works }.toSet())
        val pref = MihonSourcesPref
        assertEquals(old, pref.decode(pref.encode(old)))
        assertNull(pref.decode("{"))
        assertEquals(old, pref.decode(pref.encode(old).replace("{", "{\"later\":true,")), "a device with a later version syncs a field this one does not know")
    }
}
