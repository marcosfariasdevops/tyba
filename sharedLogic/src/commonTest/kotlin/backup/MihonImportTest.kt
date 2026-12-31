package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WAITING_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MS_BUNDLE = """globalThis.extension = { async resolveUrl(url) {
  const m = /mangasite\.test\/manga\/(\w+)/.exec(url);
  return m ? { kind: "series", id: m[1] } : null; } };"""

private const val OS_BUNDLE = """globalThis.extension = { async resolveUrl(url) {
  const m = /\/series\/(\w+)/.exec(url);
  return m ? { kind: "series", id: m[1] } : null; } };"""

private const val NR_BUNDLE = """globalThis.extension = { async search(q) { return { items: [] }; } };"""

class MihonImportTest {
    private val requests = mutableListOf<String>()

    private suspend fun graph(): TestGraph {
        val http = HttpClient(
            MockEngine { req ->
                if (req.url.toString() == "https://repo.example.test/index.min.json") respond(SAMPLE_MIHON_INDEX) else respond("", HttpStatusCode.NotFound)
            },
        ) { expectSuccess = true }
        val l = testGraph(
            http = http,
            extensionHttp = HttpFetcher {
                requests += it.url
                HttpResponse(it.url, 404, emptyMap(), "")
            },
        )
        val keys = Keys()
        val repo = "https://repo.test/index.json"
        l.db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        listOf(
            Triple("ms.ext", "Manga Site" to "mangasite.test", MS_BUNDLE),
            Triple("os.ext", "Other Site" to "othersite.test", OS_BUNDLE),
            Triple("nr.ext", "No Resolve" to "nr.test", NR_BUNDLE),
        ).forEachIndexed { i, (id, nd, code) ->
            val mb = lenientJson.encodeToString(Manifest(id, nd.first, "1.0.0", "2.0.0", listOf(nd.second), setOf(Capability.DETAIL), audience = Audience.GENERAL))
            l.db.extensions().upsertInstalled(InstalledExtension(id, repo, nd.first, "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray()), installedAtMillis = 10L + i))
        }
        return l
    }

    private suspend fun TestGraph.hosts() = extensions.fetchMihonSourceHosts(listOf(MihonRepo("https://repo.example.test", "Example")))

    private suspend fun TestGraph.mapping(preview: MihonPreview, withHosts: Boolean = true, categories: Map<Long, CategoryTarget> = preview.defaultCategoryTargets(), follow: Boolean = true) = MihonMapping(categories, mapOf(1001L to "ms.ext", 2002L to "os.ext"), if (withHosts) hosts().baseUrls else emptyMap(), follow)

    private suspend fun TestGraph.preview() = backup.previewMihon(sampleMihonBackup())

    private val laterPaused = mapOf<Long, CategoryTarget>(1L to CategoryTarget.Tag("Reading"), 2L to CategoryTarget.Tag("Favourites"), 3L to CategoryTarget.Status(TrackStatus.PAUSED))

    @Test fun previewCountsOnlyLibraryWorks() = runTest {
        val p = graph().preview()
        assertEquals(3, p.works)
        assertEquals(listOf(MihonCategory(1, "Reading", 1), MihonCategory(2, "Favourites", 1), MihonCategory(3, "Later", 1)), p.categories)
        assertEquals(listOf(3003L to "Gone Site", 1001L to "Manga Site", 2002L to "Other Site"), p.sources.map { it.id to it.name })
        assertEquals(listOf(MihonRepo("https://repo.example.test", "Example")), p.repos)
    }

    @Test fun previewWritesNothing() = runTest {
        val l = graph()
        l.preview()
        assertTrue(l.db.tracked().list().isEmpty())
        assertTrue(l.db.pendingProgress().list().isEmpty())
        assertTrue(l.db.subscriptions().list().isEmpty())
    }

    @Test fun fetchReadsTheIndexes() = runTest {
        val l = graph()
        val h = l.hosts()
        assertEquals("https://www.mangasite.test", h.baseUrls[1001L])
        assertTrue(h.failed.isEmpty())
        val two = l.extensions.fetchMihonSourceHosts(listOf(MihonRepo("https://repo.example.test", "A"), MihonRepo("https://gone.example.test", "B")))
        assertEquals(listOf("https://gone.example.test"), two.failed)
        assertEquals("https://www.mangasite.test", two.baseUrls[1001L])
    }

    @Test fun matchingByHostThenName() = runTest {
        val l = graph()
        val p = l.preview()
        assertEquals(
            mapOf(1001L to SourcePick("ms.ext", SourceMatch.DOMAIN), 2002L to SourcePick("os.ext", SourceMatch.NAME), 3003L to null),
            l.backup.matchMihonSources(p, l.hosts()),
        )
        assertEquals(SourcePick("ms.ext", SourceMatch.NAME), l.backup.matchMihonSources(p, null)[1001L])
        assertEquals(listOf("Manga Site", "No Resolve", "Other Site"), l.extensions.importExtensions().map { it.name })
    }

    @Test fun importMergesWorksAndWaitsForChapters() = runTest {
        val l = graph()
        val p = l.preview()
        val r = l.backup.importMihon(p, l.mapping(p, categories = laterPaused))
        assertEquals(2, r.added)
        assertEquals(0, r.merged)
        assertEquals(listOf(NotImported("Gamma", "Gone Site", NotImportedReason.NO_SOURCE)), r.notImported)
        assertEquals(4, r.pendingChapters)

        val alpha = assertNotNull(l.db.tracked().get("ms.ext", "alpha"))
        assertEquals(ContentType.COMIC, alpha.type)
        assertEquals("Alpha", alpha.title)
        assertEquals("https://img.test/a.png", alpha.poster)
        assertEquals(listOf("Favourites", "Reading"), alpha.tagList)
        assertEquals(TrackStatus.CURRENT, alpha.status)
        assertEquals(80, alpha.score)
        assertEquals(trackerDate(1_700_000_000_000, systemTimeZone()), alpha.startedOn)
        assertEquals(2, alpha.progress)
        val pending = l.db.pendingProgress().forWork("ms.ext", "alpha").associateBy { it.chapterUrl }
        assertEquals(setOf("/chapter/a1", "/chapter/a2", "/chapter/a3"), pending.keys)
        assertTrue(pending.getValue("/chapter/a1").finished && pending.getValue("/chapter/a2").finished)
        assertEquals(false, pending.getValue("/chapter/a3").finished)
        assertEquals(4, pending.getValue("/chapter/a3").page)

        val beta = assertNotNull(l.db.tracked().get("os.ext", "beta"))
        assertEquals(TrackStatus.PAUSED, beta.status)
        assertTrue(beta.tagList.isEmpty())
        assertEquals(70, beta.score)
        assertEquals(1, beta.progress)

        val a = l.db.externalIds().get("tracked|ms.ext|alpha", "mal")!!
        assertEquals("1234", a.id)
        assertEquals(ExternalIdOrigin.USER, a.origin)
        assertTrue(a.confirmed)
        assertEquals("5678", l.db.externalIds().get("tracked|os.ext|beta", "anilist")!!.id)

        val ra = l.db.trackerRecords().forWork("ms.ext", "alpha").single()
        assertEquals("mal", ra.service)
        assertEquals(1, ra.status)
        assertEquals(8.0, ra.score)
        assertEquals("anilist", l.db.trackerRecords().forWork("os.ext", "beta").single().service)

        assertEquals(setOf("alpha", "beta"), l.db.subscriptions().list().filter { it.kind == SubscriptionKind.SERIES }.map { it.creatorId }.toSet())
        assertEquals(2, r.followed)
        assertTrue(requests.isEmpty())
    }

    @Test fun aNanScoreCountsAsNoScore() = runTest {
        val l = graph()
        val p = l.backup.previewMihon(
            tachibk {
                message(1) {
                    varint(1, 1001)
                    string(2, "/manga/nan")
                    string(3, "Nan")
                    message(18) {
                        varint(1, 1)
                        varint(2, 11)
                        varint(9, 1)
                        float(8, Float.NaN)
                        string(5, "Nan")
                        varint(100, 99)
                    }
                }
                message(101) {
                    string(1, "Manga Site")
                    varint(2, 1001)
                }
            },
        )
        val r = l.backup.importMihon(p, l.mapping(p))
        assertEquals(1, r.added)
        assertNull(l.db.tracked().get("ms.ext", "nan")!!.score)
        assertEquals(0.0, l.db.trackerRecords().forWork("ms.ext", "nan").single().score)
    }

    @Test fun importingASourceOfAWorkGoesIntoTheWork() = runTest {
        val l = graph()
        val p = l.preview()
        l.db.tracked().upsert(TrackedWork("home", "h", ContentType.COMIC, "Home", status = TrackStatus.PAUSED, addedAtMillis = 1, updatedAtMillis = 1))
        l.db.workSources().upsertAll(listOf("home" to "h", "ms.ext" to "alpha").mapIndexed { i, (s, id) -> WorkSource(s, id, "home", "h", i, s, "", null, ContentType.COMIC, 1) })
        val r = l.backup.importMihon(p, l.mapping(p))
        assertEquals(1 to 1, r.added to r.merged)
        assertNull(l.db.tracked().get("ms.ext", "alpha"))
        val row = assertNotNull(l.db.tracked().get("home", "h"))
        assertEquals(listOf<Any?>("Home", TrackStatus.PAUSED, 80, 2), listOf(row.title, row.status, row.score, row.progress))
        assertEquals("1234", l.db.externalIds().get("tracked|home|h", "mal")?.id)
        assertEquals("mal", l.db.trackerRecords().forWork("home", "h").single().service)
        assertEquals(3, l.db.pendingProgress().forWork("ms.ext", "alpha").size, "the marks wait for the chapters of their own source")
    }

    @Test fun aRecordOfAnotherTitleThanTheWorksLinkIsNotImported() = runTest {
        val l = graph()
        val p = l.preview()
        l.db.workSources().upsertAll(listOf("home" to "h", "ms.ext" to "alpha").mapIndexed { i, (s, id) -> WorkSource(s, id, "home", "h", i, s, "", null, ContentType.COMIC, 1) })
        l.db.externalIds().put(ExternalId("tracked|home|h", "mal", "999", ExternalIdOrigin.USER, true, 1))
        l.backup.importMihon(p, l.mapping(p))
        assertEquals("999", l.db.externalIds().get("tracked|home|h", "mal")?.id)
        assertTrue(l.db.trackerRecords().forWork("home", "h").isEmpty())
    }

    @Test fun importIsAMerge() = runTest {
        val l = graph()
        val p = l.preview()
        l.db.tracked().upsert(TrackedWork("ms.ext", "alpha", ContentType.COMIC, "Alpha", status = TrackStatus.DROPPED, score = 50, addedAtMillis = 1, updatedAtMillis = 1).withTags(listOf("Mine")))
        l.db.externalIds().put(ExternalId("tracked|ms.ext|alpha", "mal", "999", ExternalIdOrigin.USER, true, 1))
        val old = PendingProgress("ms.ext", "alpha", "/chapter/a1", 1.0, "old", finished = false, page = 7, addedAtMillis = 5)
        l.db.pendingProgress().insertIgnore(listOf(old))
        val r = l.backup.importMihon(p, l.mapping(p))
        assertEquals(1, r.added)
        assertEquals(1, r.merged)
        val alpha = l.db.tracked().get("ms.ext", "alpha")!!
        assertEquals(TrackStatus.DROPPED, alpha.status)
        assertEquals(50, alpha.score)
        assertEquals(listOf("Favourites", "Mine", "Reading"), alpha.tagList)
        assertEquals("999", l.db.externalIds().get("tracked|ms.ext|alpha", "mal")!!.id)
        assertEquals(old, l.db.pendingProgress().forWork("ms.ext", "alpha").first { it.chapterUrl == "/chapter/a1" })
    }

    @Test fun aSkippedCategoryAddsNothing() = runTest {
        val l = graph()
        val p = l.preview()
        l.backup.importMihon(p, l.mapping(p, categories = p.categories.associate { it.order to CategoryTarget.Skip }))
        assertEquals("", l.db.tracked().get("ms.ext", "alpha")!!.tags)
    }

    @Test fun followOffAddsNoSubscription() = runTest {
        val l = graph()
        val p = l.preview()
        val r = l.backup.importMihon(p, l.mapping(p, follow = false))
        assertEquals(0, r.followed)
        assertTrue(l.db.subscriptions().list().isEmpty())
    }

    @Test fun anExtensionThatDoesNotClaimTheLinkIsNotImported() = runTest {
        val l = graph()
        val p = l.preview()
        val r = l.backup.importMihon(p, MihonMapping(p.defaultCategoryTargets(), mapOf(1001L to "nr.ext")))
        assertEquals(NotImported("Alpha", "Manga Site", NotImportedReason.NOT_RECOGNISED), r.notImported.first { it.title == "Alpha" })
        assertNull(l.db.tracked().get("nr.ext", "alpha"))
    }

    @Test fun withoutAnIndexTheExtensionsFirstDomainIsTheBase() = runTest {
        val l = graph()
        val p = l.preview()
        val r = l.backup.importMihon(p, MihonMapping(p.defaultCategoryTargets(), mapOf(1001L to "ms.ext")))
        assertEquals(1, r.added)
        assertEquals("https://mangasite.test/manga/alpha", l.db.tracked().get("ms.ext", "alpha")!!.url)
    }

    @Test fun importingTwiceChangesNothing() = runTest {
        val l = graph()
        val p = l.preview()
        val m = l.mapping(p, categories = laterPaused)
        l.backup.importMihon(p, m)
        val tracked = l.db.tracked().list().sortedBy { it.seriesId }
        val pending = l.db.pendingProgress().list().sortedBy { it.chapterUrl }
        val r = l.backup.importMihon(p, m)
        assertEquals(0, r.added)
        assertEquals(2, r.merged)
        assertEquals(0, r.pendingChapters)
        assertEquals(tracked, l.db.tracked().list().sortedBy { it.seriesId })
        assertEquals(pending, l.db.pendingProgress().list().sortedBy { it.chapterUrl })
    }

    @Test fun aWorkOfASkippedSourceWaitsForOne() = runTest {
        val l = graph()
        val p = l.preview()
        val skipped = MihonMapping(laterPaused, emptyMap(), l.hosts().baseUrls)
        val r = l.backup.importMihon(p, skipped)
        assertEquals(listOf(0, 3, 3), listOf(r.added, r.notImported.size, r.toLink))
        val alpha = l.db.pendingWorks().listAll().single { it.title == "Alpha" }
        assertEquals(listOf<Any?>("Mihon", ContentType.COMIC, "https://www.mangasite.test/manga/alpha", "mal:1234", TrackStatus.CURRENT, 80, 2, "Favourites\nReading"), listOf(alpha.app, alpha.type, alpha.link, alpha.externalIds, alpha.status, alpha.score, alpha.progress, alpha.tags))
        assertEquals(TrackStatus.PAUSED, l.db.pendingWorks().listAll().single { it.title == "Beta" }.status)
        assertEquals(setOf("/chapter/a1", "/chapter/a2", "/chapter/a3"), l.db.pendingProgress().forWork(WAITING_SOURCE, alpha.id).map { it.chapterUrl }.toSet())
        assertEquals(listOf("mal"), l.db.trackerRecords().forWork(WAITING_SOURCE, alpha.id).map { it.service })
        assertEquals(0, l.backup.importMihon(p, skipped).toLink, "the same file again adds nothing")
        assertEquals(3, l.db.pendingWorks().listAll().size)
    }

    @Test fun aWorkSavedFromAnotherSourceIsFilledInAndDoesNotWait() = runTest {
        val l = graph()
        val p = l.preview()
        l.db.tracked().upsert(TrackedWork("b.ext", "x", ContentType.COMIC, "Mine", status = TrackStatus.PAUSED, addedAtMillis = 1, updatedAtMillis = 1))
        l.db.externalIds().put(ExternalId("tracked|b.ext|x", "mal", "1234", ExternalIdOrigin.USER, true, 1))
        val skipped = MihonMapping(laterPaused, emptyMap(), l.hosts().baseUrls)
        val r = l.backup.importMihon(p, skipped)
        assertEquals(listOf(0, 1, 2, 2), listOf(r.added, r.merged, r.notImported.size, r.toLink))
        assertTrue(l.db.pendingWorks().listAll().none { it.title == "Alpha" })
        val saved = l.db.tracked().get("b.ext", "x")!!
        assertEquals(listOf<Any?>("Mine", TrackStatus.PAUSED, 80, 2), listOf(saved.title, saved.status, saved.score, saved.progress))
        assertEquals(0, l.backup.importMihon(p, skipped).pendingChapters, "the same file again adds nothing")
        assertEquals(2, l.db.tracked().get("b.ext", "x")!!.progress)
    }

    @Test fun aWorkSavedNowTakesInTheOneThatWaitsSinceAnotherFile() = runTest {
        val l = graph()
        val p = l.preview()
        val listed = PendingWork("list", "MyAnimeList", ContentType.COMIC, "Alpha", externalIds = "mal:1234", status = TrackStatus.CURRENT, progress = 5, tags = "Mine", addedAtMillis = 1, updatedAtMillis = 1)
        l.db.pendingWorks().upsertAll(listOf(listed, listed.copy(id = "video", type = ContentType.VIDEO)))
        l.db.trackerRecords().upsertAll(listOf(TrackerRecord(WAITING_SOURCE, "list", "mal", "1234", null, "Waited", "", 1, 0.0, 1.0, 0, null, null, 1)))
        l.backup.importMihon(p, l.mapping(p))
        assertTrue(l.db.trackerRecords().forWork("ms.ext", "alpha").single { it.service == "mal" }.title != "Waited", "the record of the file read now stays")
        assertEquals(listOf("video"), l.db.pendingWorks().listAll().map { it.id }.filter { it == "list" || it == "video" }, "the same number is another title among videos")
        val alpha = assertNotNull(l.db.tracked().get("ms.ext", "alpha"))
        assertEquals(5, alpha.progress, "what only the list counted")
        assertTrue("Mine" in alpha.tagList)
    }

    @Test fun aSourceMappedLaterTakesItsWorksOffTheList() = runTest {
        val l = graph()
        val p = l.preview()
        l.backup.importMihon(p, MihonMapping(laterPaused, emptyMap()))
        val r = l.backup.importMihon(p, l.mapping(p, categories = laterPaused))
        assertEquals(listOf(2, 0), listOf(r.added, r.toLink))
        assertEquals(listOf("Gamma"), l.db.pendingWorks().listAll().map { it.title })
        assertTrue(l.db.pendingProgress().list().none { it.source == WAITING_SOURCE })
    }
}
