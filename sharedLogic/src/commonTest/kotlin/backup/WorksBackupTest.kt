package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.zipOf
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val TITLES = """globalThis.extension = { async resolveUrl(url) {
  const m = /\/title\/(\w+)/.exec(url);
  return m ? { kind: "series", id: m[1] } : null; } };"""

/** The backups of Aniyomi and Kotatsu, which go through the mapping step of a Mihon one. The files are made up after the shapes docs/backup.md names. */
class WorksBackupTest {
    private suspend fun graph(): TestGraph {
        val l = testGraph()
        val keys = Keys()
        val repo = "https://repo.test/index.json"
        l.db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        for ((id, name, domain) in listOf(Triple("comic.ext", "Comic Site", "comics.test"), Triple("anime.ext", "Anime Site", "anime.test"))) {
            val manifest = lenientJson.encodeToString(Manifest(id, name, "1.0.0", "2.0.0", listOf(domain), setOf(Capability.DETAIL), audience = Audience.GENERAL))
            l.db.extensions().upsertInstalled(InstalledExtension(id, repo, name, "1.0.0", manifest, TITLES, keys.sign(manifest.encodeToByteArray(), TITLES.encodeToByteArray()), installedAtMillis = 1))
        }
        return l
    }

    private suspend fun TestGraph.open(name: String, bytes: ByteArray): MihonPreview = assertIs<OpenedImport.Mihon>(get<ForeignImports>().open(name, bytes)).preview

    private fun PendingProgress.mark() = listOf(chapterUrl, number, finished, page)

    // Aniyomi

    private fun ProtoWriter.show(field: Int) = message(field) {
        varint(1, 2)
        string(2, "/title/a1")
        string(3, "Show")
        string(9, "https://img.test/show.png")
        message(16) {
            string(1, "/ep/1")
            string(2, "Episode 1")
            bool(4, true)
            varint(6, 1_390_000)
            float(9, 1f)
        }
        message(16) {
            string(1, "/ep/2")
            string(2, "Episode 2")
            varint(6, 83_000)
            varint(16, 1_400_000)
            float(9, 2f)
        }
        message(16) {
            string(1, "/ep/3")
            float(9, 3f)
        }
        varint(17, 0)
        varint(17, 1)
        message(18) {
            varint(1, 1)
            string(4, "https://myanimelist.net/anime/777")
            string(5, "Show")
            float(6, 1f)
            float(8, 8f)
            varint(9, 11)
            varint(100, 777)
        }
    }

    private fun ProtoWriter.named(field: Int, name: String, number: Long) = message(field) {
        string(1, name)
        varint(2, number)
    }

    private fun aniyomi() = tachibk {
        message(1) {
            varint(1, 1)
            string(2, "/title/m1")
            string(3, "Comic")
            varint(17, 0)
        }
        named(2, "Reading", 0)
        named(101, "Comic Site", 1)
        varint(500, 0)
        show(501)
        message(501) {
            varint(1, 2)
            string(2, "/title/a2")
            string(3, "Only opened")
            bool(100, false)
        }
        named(502, "Reading", 0)
        named(502, "Seasonal", 1)
        named(503, "Anime Site", 2)
        message(505) {
            string(1, "https://anime.repo.test/index.min.json")
            string(2, "Anime repo")
        }
    }

    @Test fun anAniyomiBackupHasItsMangaAndItsAnime() = runTest {
        val p = graph().open("x.bin", aniyomi())
        assertEquals(ForeignApp.ANIYOMI, p.app)
        assertEquals(2, p.works, "an anime that is not in the library does not count")
        assertEquals(listOf(MihonCategory(0, "Reading", 2, type = null), MihonCategory(2, "Seasonal", 1, ContentType.VIDEO)), p.categories, "one name is one category, and the numbers do not clash")
        assertEquals(listOf(MihonSource(2, "Anime Site", listOf("Show")), MihonSource(1, "Comic Site", listOf("Comic"))), p.sources)
        assertEquals(listOf(MihonRepo("https://anime.repo.test", "Anime repo")), p.repos)
    }

    @Test fun anAnimeIsImportedAsATrackedSeriesWhoseEpisodesWait() = runTest {
        val l = graph()
        val p = l.open("aniyomi.tachibk", aniyomi())
        val sources = l.backup.matchMihonSources(p, null).mapValues { it.value?.extensionId }
        assertEquals(mapOf<Long, String?>(1L to "comic.ext", 2L to "anime.ext"), sources)
        val r = l.backup.importMihon(p, MihonMapping(p.defaultCategoryTargets(), sources))
        assertEquals(listOf(2, 0, 2, 2), listOf(r.added, r.merged, r.followed, r.pendingChapters))
        val show = assertNotNull(l.db.tracked().get("anime.ext", "a1"))
        assertEquals(listOf<Any?>(ContentType.VIDEO, "Show", TrackStatus.CURRENT, 80, 1), listOf(show.type, show.title, show.status, show.score, show.progress))
        assertEquals(listOf("Reading", "Seasonal"), show.tagList)
        assertEquals(ContentType.COMIC, l.db.tracked().get("comic.ext", "m1")?.type)
        val marks = l.db.pendingProgress().forWork("anime.ext", "a1").sortedBy { it.chapterUrl }
        assertEquals(listOf(listOf<Any?>("/ep/1", 1.0, true, 0), listOf("/ep/2", 2.0, false, 83_000)), marks.map { it.mark() })
        assertEquals("777", l.db.externalIds().get("tracked|anime.ext|a1", "mal")?.id)
        assertEquals("mal", l.db.trackerRecords().forWork("anime.ext", "a1").single().service)
    }

    @Test fun theOlderLayoutOfAnikkuIsReadToo() = runTest {
        val p = graph().open(
            "x.bin",
            tachibk {
                show(3)
                named(4, "Seasonal", 1)
                named(103, "Anime Site", 2)
                message(106) {
                    string(1, "eu.kanade.some.extension")
                    string(2, "not a repository")
                }
                message(107) {
                    string(1, "https://anime.repo.test")
                    string(2, "Anime repo")
                }
            },
        )
        assertEquals(ForeignApp.ANIYOMI to 1, p.app to p.works)
        assertEquals(listOf(MihonCategory(0, "Seasonal", 1, ContentType.VIDEO)), p.categories)
        assertEquals(listOf(MihonRepo("https://anime.repo.test", "Anime repo")), p.repos)
    }

    @Test fun aRepositoryFieldOfAnotherKindDoesNotRefuseTheLibrary() = runTest {
        val p = graph().open(
            "x.bin",
            tachibk {
                show(3)
                message(107) { varint(1, 5) }
            },
        )
        assertEquals(1, p.works)
        assertTrue(p.repos.isEmpty())
    }

    @Test fun theStatusesOfAnAnimeAreTold() {
        assertEquals(listOf(TrackStatus.CURRENT, TrackStatus.PLANNED, TrackStatus.REPEATING), listOf(11, 16, 17).map { trackerStatus(1, it) })
        assertEquals(listOf(TrackStatus.CURRENT, TrackStatus.PLANNED, TrackStatus.REPEATING), listOf(11, 15, 16).map { trackerStatus(2, it) })
        assertNull(trackerStatus(1, 15))
        assertEquals(listOf("simkl", "jellyfin"), listOf(101, 102).map { trackerService(it) })
    }

    // Kotatsu

    private fun favourite(id: Long, category: Long, source: String = "COMICSITE", url: String = "https://comics.test/title/k$id", at: Long = 1_600_000_000_000) = """{"manga_id":$id,"category_id":$category,"sort_key":0,"pinned":false,"created_at":$at,"manga":{"id":$id,"title":"Work $id","alt_title":null,"url":"/title/k$id","public_url":"$url","rating":-1.0,"nsfw":false,"cover_url":"https://img.test/s$id.png","large_cover_url":null,"state":"ONGOING","author":null,"source":"$source","tags":[]}}"""

    private fun read(id: Long, percent: String, chapters: String = ",\"chapters\":10", page: Int = 4) = """{"manga_id":$id,"created_at":1,"updated_at":2,"chapter_id":-8123,"page":$page,"scroll":0.0,"percent":$percent$chapters,"manga":{"id":$id}}"""

    private fun array(vararg rows: String) = rows.joinToString(",", "[", "]")

    private val categories = array(
        """{"category_id":2,"created_at":1,"sort_key":1,"title":"Later","order":"NEWEST","track":true,"show_in_lib":true}""",
        """{"category_id":1,"created_at":1,"sort_key":0,"title":"Read later","order":"NEWEST"}""",
    )

    private fun kotatsu(favourites: String, history: String = "[]") = zipOf(
        "index" to """[{"app_id":"org.koitharu.kotatsu","app_version":1,"created_at":1}]""",
        "favourites" to favourites,
        "history" to history,
        "categories" to categories,
        "bookmarks" to "[]",
        "settings" to "[]",
        "sources" to "[]",
    )

    @Test fun aKotatsuBackupHasItsFavouritesOnceEach() = runTest {
        val l = graph()
        val bytes = kotatsu(array(favourite(1, 1, at = 1_600_000_000_000), favourite(1, 2, at = 1_500_000_000_000), favourite(2, 0, "GONE", "https://gone.test/title/k2"), """{"manga_id":3}"""))
        val p = l.open("kotatsu.bk.zip", bytes)
        assertEquals(ForeignApp.KOTATSU to 2, p.app to p.works)
        assertEquals(listOf(MihonCategory(1, "Read later", 1), MihonCategory(2, "Later", 1)), p.categories, "in the order the app shows them")
        assertEquals(listOf(MihonSource(1, "COMICSITE", listOf("Work 1")), MihonSource(2, "GONE", listOf("Work 2"))), p.sources)
        assertEquals(mapOf(1L to SourcePick("comic.ext", SourceMatch.DOMAIN), 2L to null), l.backup.matchMihonSources(p, null), "by the address of a work, with nothing fetched")
        assertIs<ImportOutcome.Mihon>(l.backup.openFile("x.bin", bytes))
    }

    @Test fun aFavouriteBecomesATrackedComicWithThePlaceInIt() = runTest {
        val l = graph()
        val p = l.open("k.zip", kotatsu(array(favourite(1, 1), favourite(1, 2, at = 1_500_000_000_000), favourite(2, 1)), array(read(1, "0.25"))))
        val r = l.backup.importMihon(p, MihonMapping(mapOf(1L to CategoryTarget.Tag("Mine"), 2L to CategoryTarget.Status(TrackStatus.PAUSED)), mapOf(1L to "comic.ext")))
        assertEquals(listOf(2, 0, 2, 3), listOf(r.added, r.merged, r.followed, r.pendingChapters))
        val first = assertNotNull(l.db.tracked().get("comic.ext", "k1"))
        assertEquals(listOf<Any?>("Work 1", "https://comics.test/title/k1", "https://img.test/s1.png", TrackStatus.PAUSED, 2, 1_500_000_000_000), listOf(first.title, first.url, first.poster, first.status, first.progress, first.addedAtMillis))
        assertEquals(listOf("Mine"), first.tagList)
        assertEquals(TrackStatus.PLANNED, l.db.tracked().get("comic.ext", "k2")?.status)
        val marks = l.db.pendingProgress().forWork("comic.ext", "k1").sortedBy { it.number }
        assertEquals(listOf(listOf<Any?>(1.0, true, 0), listOf(2.0, true, 0), listOf(3.0, false, 4)), marks.map { it.mark().drop(1) })
        assertEquals(0, l.backup.importMihon(p, MihonMapping(emptyMap(), mapOf(1L to "comic.ext"))).pendingChapters, "the same file twice adds nothing")
    }

    /** Number, read and page of the last chapter that [row] marks; null when it tells no place. */
    private suspend fun placeOf(row: String): Triple<Float, Boolean, Long>? {
        val chapters = graph().open("k.zip", kotatsu(array(favourite(1, 1)), array(row))).backup.works.single().chapters
        return chapters.lastOrNull()?.let { Triple(it.chapterNumber, it.read, it.lastPageRead) }
    }

    @Test fun aPlaceIsWorkedOutFromTheCountOfChapters() = runTest {
        assertEquals(Triple(3f, false, 4L), placeOf(read(1, "0.25")))
        assertEquals(Triple(3f, false, 4L), placeOf(read(1, "0.30000001192092896")), "the end of a chapter, however the percent was rounded, and still not read")
        assertEquals(Triple(10f, false, 4L), placeOf(read(1, "1.0")), "a place is never a read mark, since it is an estimate")
        assertEquals(Triple(1f, false, 0L), placeOf(read(1, "0.0", page = 0)))
        for (row in listOf(read(1, "-1.0"), read(1, "0.5", chapters = ""), read(1, "0.5", chapters = ",\"chapters\":0"), read(1, "0.5", chapters = ",\"chapters\":99999999"), read(1, "null"))) assertNull(placeOf(row), row)
    }

    @Test fun whatWasDeletedInKotatsuStaysOut() = runTest {
        fun String.deleted(at: Long) = replaceFirst("\"created_at\"", "\"deleted_at\":$at,\"created_at\"")
        val works = graph().open(
            "k.zip",
            kotatsu(array(favourite(1, 1).deleted(0), favourite(1, 2).deleted(9), favourite(2, 1).deleted(9), favourite(3, 1)), array(read(1, "0.25").deleted(0), read(3, "0.25").deleted(9))),
        ).backup.works
        assertEquals(listOf("Work 1" to setOf(1L), "Work 3" to setOf(1L)), works.map { it.entry.title to it.categories })
        assertEquals(listOf(3, 0), works.map { it.chapters.size })
    }

    @Test fun aCoverOfKotatsuIsAWebAddressOrNone() = runTest {
        val cover = "\"cover_url\":\"https://img.test/s1.png\",\"large_cover_url\":null"
        suspend fun coverOf(fields: String) = graph().open("k.zip", kotatsu(array(favourite(1, 1).replace(cover, fields)))).backup.works.single().entry.thumbnailUrl
        assertEquals("https://img.test/s1.png", coverOf(cover))
        assertEquals("https://img.test/s1.png", coverOf("\"cover_url\":\"https://img.test/s1.png\",\"large_cover_url\":\"file:///data/x.png\""))
        assertNull(coverOf("\"cover_url\":\"content://x/1\""))
    }

    @Test fun aKotatsuBackupThatCannotBeReadIsRefused() = runTest {
        val imports = graph().get<ForeignImports>()
        assertIs<OpenedImport.Rejected>(imports.open("k.zip", zipOf("index" to "[]", "history" to "[]")))
        assertIs<OpenedImport.Rejected>(imports.open("k.zip", zipOf("favourites" to "{}")))
        assertFailsWith<IllegalArgumentException> { readWorksBackup("k.zip", zipOf("favourites" to "nope")) }
        assertNull(readWorksBackup("x.zip", zipOf("newpipe.db" to "x")))
    }
}
