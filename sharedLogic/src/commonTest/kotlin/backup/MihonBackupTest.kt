package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExtensionDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SAMPLE_MIHON_INDEX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.chapterPath
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.decodeMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.matchByHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.matchByName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mihonIndexUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseMihonIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sampleMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tachibk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerScheme
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerScore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerStatus
import kotlinx.datetime.TimeZone
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MihonBackupTest {
    private fun ext(id: String, name: String = id, domains: List<String> = emptyList(), sources: List<String> = emptyList()) = ExtensionDomains(id, name, domains, sources)

    @Test fun readsTheFieldsTheImportNeeds() {
        val b = decodeMihonBackup(sampleMihonBackup())
        assertEquals(listOf("Reading" to 1L, "Favourites" to 2L, "Later" to 3L), b.categories.map { it.name to it.order })
        assertEquals(listOf(1001L, 2002L), b.sources.map { it.sourceId })
        assertEquals(listOf("Manga Site", "Other Site"), b.sources.map { it.name })
        assertEquals(listOf(3003L to "Gone Site"), b.brokenSources.map { it.sourceId to it.name })
        assertEquals(listOf("https://repo.example.test" to "Example"), b.repos.map { it.baseUrl to it.name })
        assertEquals(listOf("Alpha", "Beta", "Gamma", "Delta"), b.manga.map { it.title })
        val a = b.manga[0]
        assertEquals(1001L, a.source)
        assertEquals("/manga/alpha", a.url)
        assertEquals("https://img.test/a.png", a.thumbnailUrl)
        assertEquals(1_600_000_000_000, a.dateAdded)
        assertEquals(listOf(1L, 2L), a.categories)
        assertEquals(listOf("/chapter/a1", "/chapter/a2", "https://www.mangasite.test/chapter/a3", "/chapter/a4"), a.chapters.map { it.url })
        assertEquals(listOf("Ch. 1", "Ch. 2", "Ch. 3", "Ch. 4"), a.chapters.map { it.name })
        assertEquals(listOf(true, true, false, false), a.chapters.map { it.read })
        assertEquals(4L, a.chapters[2].lastPageRead)
        assertEquals(listOf(1f, 2f, 3f, 4f), a.chapters.map { it.chapterNumber })
        val t = a.tracking.single()
        assertEquals(1, t.syncId)
        assertEquals("1234", t.remoteId)
        assertEquals(1, t.status)
        assertEquals(8f, t.score)
        assertEquals(1_700_000_000_000, t.startedReadingDate)
        assertEquals("https://myanimelist.net/manga/1234", t.trackingUrl)
        assertEquals("Alpha", t.title)
        val bt = b.manga[1].tracking.single()
        assertEquals(2, bt.syncId)
        assertEquals(5678, bt.mediaIdInt)
        assertEquals("5678", bt.remoteId)
        assertEquals(5, bt.status)
        assertEquals(70f, bt.score)
        assertEquals(listOf(3L), b.manga[1].categories)
        assertEquals(0, b.manga[2].chapters.size)
    }

    @Test fun aMissingFavoriteMeansInTheLibrary() {
        val b = decodeMihonBackup(sampleMihonBackup())
        assertTrue(b.manga[0].favorite)
        assertFalse(b.manga[3].favorite)
    }

    @Test fun packedCategoriesReadToo() {
        val bytes = tachibk {
            message(1) {
                varint(1, 1)
                string(2, "/x")
                packedVarints(17, listOf(1, 2))
            }
        }
        assertEquals(listOf(1L, 2L), decodeMihonBackup(bytes).manga.single().categories)
    }

    @Test fun notAGzipOrNotAProtobufIsRejected() {
        assertFailsWith<BackupRejected> { decodeMihonBackup("plain".encodeToByteArray()) }
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(ByteArray(64) { 0xFF.toByte() }) }
        assertFailsWith<BackupRejected> { decodeMihonBackup(out.toByteArray()) }
    }

    @Test fun aTruncatedGzipHeaderIsRejected() {
        for (n in 2..17) assertFailsWith<BackupRejected> { decodeMihonBackup(byteArrayOf(0x1f, 0x8b.toByte()) + ByteArray(n - 2)) }
    }

    @Test fun aFileTooLargeIsRejected() {
        val bytes = tachibk { repeat(100) { message(106) { string(1, "https://repo.example.test/" + "x".repeat(30)) } } }
        assertFailsWith<BackupRejected> { decodeMihonBackup(bytes, maxBytes = 1024) }
    }

    @Test fun readsARepoIndex() {
        assertEquals(mapOf(1001L to "https://www.mangasite.test"), parseMihonIndex(SAMPLE_MIHON_INDEX))
        assertEquals(
            mapOf(1001L to "https://a.test"),
            parseMihonIndex("""[{"sources":[{"id":1001,"baseUrl":"https://a.test"}]}]"""),
        )
        assertEquals(emptyMap(), parseMihonIndex("not json"))
    }

    @Test fun theIndexUrl() {
        assertEquals("https://raw.example/repo/index.min.json", mihonIndexUrl("https://raw.example/repo/"))
        assertNull(mihonIndexUrl("http://raw.example/repo"))
        assertNull(mihonIndexUrl("nonsense"))
    }

    @Test fun matchesAnExtensionByHost() {
        val url = "https://www.mangasite.test"
        assertEquals("a", matchByHost(url, listOf(ext("a", domains = listOf("mangasite.test")))))
        assertEquals("a", matchByHost(url, listOf(ext("a", domains = listOf("www.mangasite.test")))))
        assertEquals("a", matchByHost("https://m.mangasite.test", listOf(ext("a", domains = listOf("mangasite.test")))))
        assertEquals(
            "b",
            matchByHost("https://m.mangasite.test", listOf(ext("a", domains = listOf("mangasite.test")), ext("b", domains = listOf("m.mangasite.test")))),
        )
        assertNull(matchByHost(url, listOf(ext("a", domains = listOf("other.test")))))
    }

    @Test fun matchesAnExtensionByName() {
        assertEquals("a", matchByName("Manga Site", listOf(ext("a", name = "MangaSite"), ext("b", name = "Other"))))
        assertEquals("b", matchByName("Manga Site", listOf(ext("a", name = "Other"), ext("b", name = "X", sources = listOf("manga site")))))
        assertNull(matchByName("Manga Site", listOf(ext("a", name = "MangaSite"), ext("b", name = "Manga-Site"))))
        assertNull(matchByName("Nothing", listOf(ext("a", name = "MangaSite"))))
    }

    @Test fun chapterPaths() {
        assertEquals("/c/1?p=2", chapterPath("https://www.site.test/c/1/?p=2"))
        assertEquals("/c/1", chapterPath("/c/1/"))
        assertEquals("/c/1", chapterPath("c/1"))
        assertEquals("/c/1", chapterPath("https://site.test/c/1#frag"))
        assertEquals("/", chapterPath("/"))
        assertEquals("", chapterPath(""))
    }

    @Test fun trackerMappings() {
        assertEquals("mal", trackerService(1))
        assertEquals("anilist", trackerService(2))
        assertEquals("mangaupdates", trackerService(7))
        assertEquals("mihon-tracker-99", trackerService(99))
        assertEquals(listOf("mal", "anilist", "mangaupdates", null, null), listOf(1, 2, 7, 3, 99).map { trackerScheme(it) })
        assertEquals(TrackStatus.CURRENT, trackerStatus(1, 1))
        assertEquals(TrackStatus.PLANNED, trackerStatus(1, 6))
        assertEquals(TrackStatus.REPEATING, trackerStatus(1, 7))
        assertEquals(TrackStatus.PLANNED, trackerStatus(2, 5))
        assertEquals(TrackStatus.PAUSED, trackerStatus(2, 3))
        assertNull(trackerStatus(3, 1))
        assertEquals(80, trackerScore(1, 8f))
        assertEquals(70, trackerScore(2, 70f))
        assertEquals(75, trackerScore(7, 7.5f))
        assertNull(trackerScore(1, 0f))
        assertNull(trackerScore(1, Float.NaN))
        assertNull(trackerScore(2, Float.POSITIVE_INFINITY))
        assertNull(trackerScore(1, Float.NEGATIVE_INFINITY))
        val zone = TimeZone.UTC
        assertNull(trackerDate(0, zone))
        assertEquals("2023-11-14", trackerDate(1_700_000_000_000, zone))
    }
}
