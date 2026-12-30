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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SOURCE = "ms.ext"

/** docs/backup.md, "Exporting for MyAnimeList and AniList": what goes into each list, and what stays out. */
class MalExportTest {
    private suspend fun graph(): TestGraph {
        val l = testGraph()
        val keys = Keys()
        val repo = "https://repo.test/index.json"
        val manifest = lenientJson.encodeToString(Manifest(SOURCE, "Manga Site", "1.0.0", "2.0.0", listOf("site.test"), setOf(Capability.DETAIL), audience = Audience.GENERAL))
        val bundle = "globalThis.extension = {};"
        l.db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        l.db.extensions().upsertInstalled(InstalledExtension(SOURCE, repo, "Manga Site", "1.0.0", manifest, bundle, keys.sign(manifest.encodeToByteArray(), bundle.encodeToByteArray()), installedAtMillis = 10))
        return l
    }

    private fun work(id: String, title: String, type: ContentType = ContentType.VIDEO, status: TrackStatus = TrackStatus.CURRENT) = TrackedWork(SOURCE, id, type, title, status = status, addedAtMillis = 7, updatedAtMillis = 7)

    private suspend fun TestGraph.save(work: TrackedWork, mal: String? = null, anilist: String? = null, confirmed: Boolean = true) {
        db.tracked().upsert(work)
        val key = "tracked|${work.source}|${work.seriesId}"
        mal?.let { db.externalIds().put(ExternalId(key, "mal", it, ExternalIdOrigin.USER, confirmed, 1)) }
        anilist?.let { db.externalIds().put(ExternalId(key, "anilist", it, ExternalIdOrigin.USER, confirmed, 1)) }
    }

    private fun MalExport.entries(tag: String) = Regex("<$tag>(.*?)</$tag>", RegexOption.DOT_MATCHES_ALL).findAll(text).map { it.groupValues[1] }.toList()

    private fun MalExport.one(tag: String) = entries(tag).single()

    @Test fun anAnimeListHoldsWhatTybaKnowsOfEachWork() = runTest {
        val l = graph()
        l.save(
            work("a", "Alpha", status = TrackStatus.COMPLETED).copy(score = 85, progress = 26, total = 26, repeats = 2, startedOn = "2024-03-01", finishedOn = "2024-04-02"),
            mal = "1",
        )
        val export = l.backup.exportMal(comics = false)
        assertEquals(1, export.works)
        assertEquals(false, export.comics)
        assertTrue(export.notExported.isEmpty())
        assertEquals(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <myanimelist>
              <myinfo>
                <user_export_type>1</user_export_type>
                <user_total_anime>1</user_total_anime>
              </myinfo>
              <anime>
                <series_animedb_id>1</series_animedb_id>
                <series_title><![CDATA[Alpha]]></series_title>
                <series_episodes>26</series_episodes>
                <my_watched_episodes>26</my_watched_episodes>
                <my_start_date>2024-03-01</my_start_date>
                <my_finish_date>2024-04-02</my_finish_date>
                <my_score>9</my_score>
                <my_status>Completed</my_status>
                <my_times_watched>2</my_times_watched>
                <update_on_import>1</update_on_import>
              </anime>
            </myanimelist>
            """.trimIndent() + "\n",
            export.text,
        )
    }

    @Test fun comicsAreTheMangaList() = runTest {
        val l = graph()
        l.save(work("c", "Comic", ContentType.COMIC, TrackStatus.PLANNED).copy(progress = 3), mal = "2")
        l.save(work("v", "Video"), mal = "3")
        l.save(work("l", "Live", ContentType.LIVE), mal = "4")
        l.save(work("b", "Book", ContentType.BOOK), mal = "5")
        l.save(work("m", "Music", ContentType.MUSIC), mal = "6")
        val export = l.backup.exportMal(comics = true)
        assertEquals(1, export.works)
        assertEquals(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <myanimelist>
              <myinfo>
                <user_export_type>2</user_export_type>
                <user_total_manga>1</user_total_manga>
              </myinfo>
              <manga>
                <manga_mangadb_id>2</manga_mangadb_id>
                <manga_title><![CDATA[Comic]]></manga_title>
                <my_read_chapters>3</my_read_chapters>
                <my_status>Plan to Read</my_status>
                <update_on_import>1</update_on_import>
              </manga>
            </myanimelist>
            """.trimIndent() + "\n",
            export.text,
        )
        assertEquals(listOf("4", "3"), l.backup.exportMal(comics = false).entries("series_animedb_id"), "videos and lives, by title")
        assertTrue(export.notExported.isEmpty(), "books and music are in no list")
    }

    @Test fun eachStatusHasTheNameMalGivesIt() = runTest {
        val l = graph()
        TrackStatus.entries.forEachIndexed { i, status ->
            l.save(work("v$i", "Video $i", status = status), mal = "${i + 1}")
            l.save(work("c$i", "Comic $i", ContentType.COMIC, status), mal = "${i + 1}")
        }
        val anime = l.backup.exportMal(comics = false)
        assertEquals(listOf("Watching", "Plan to Watch", "Completed", "On-Hold", "Dropped", "Watching"), anime.entries("my_status"))
        assertEquals(listOf("1"), anime.entries("my_rewatching"), "no flag is written that would clear one")
        assertEquals(listOf("Reading", "Plan to Read", "Completed", "On-Hold", "Dropped", "Reading"), l.backup.exportMal(comics = true).entries("my_status"))
    }

    @Test fun aScoreGoesToTenPointsAndNoScoreIsNotWritten() = runTest {
        val l = graph()
        listOf(null, 0, 1, 44, 45, 100).forEachIndexed { i, score -> l.save(work("v$i", "Video $i").copy(score = score), mal = "${i + 1}") }
        assertEquals(listOf("1", "4", "5", "10"), l.backup.exportMal(comics = false).entries("my_score"))
    }

    @Test fun aTitleAndADateAreWrittenSoTheFileStaysXml() = runTest {
        val l = graph()
        l.save(work("v", "A <B> & ]]> C\u0001").copy(startedOn = "soon", finishedOn = "2024-13-40"), mal = "1")
        val export = l.backup.exportMal(comics = false)
        assertEquals("<![CDATA[A <B> & ]]]]><![CDATA[> C]]>", export.one("series_title"))
        assertTrue(export.entries("my_start_date").isEmpty() && export.entries("my_finish_date").isEmpty())
    }

    @Test fun aWorkWithNothingTrackedChangesNothingOnTheAccount() = runTest {
        val l = graph()
        l.save(work("a", "A", status = TrackStatus.PLANNED), mal = "1")
        l.save(work("b", "B"), mal = "2")
        l.save(work("c", "C", status = TrackStatus.PLANNED).copy(score = 80), mal = "3")
        l.save(work("d", "D", status = TrackStatus.COMPLETED), mal = "4")
        l.save(work("e", "E").copy(progress = 1), mal = "5")
        l.save(work("f", "F", status = TrackStatus.DROPPED), mal = "6")
        val export = l.backup.exportMal(comics = false)
        assertEquals(listOf("0", "0", "0", "1", "1", "1"), export.entries("update_on_import"))
        assertEquals(listOf("1"), export.entries("my_watched_episodes"), "a count of nothing is not written")
    }

    private fun record(id: String, remoteId: String) = TrackerRecord(SOURCE, id, "mal", remoteId, null, "", "", status = 2, score = 7.0, chaptersRead = 12.0, totalChapters = 24, startedOn = "2023-01-02", finishedOn = "2023-02-03", updatedAtMillis = 1)

    @Test fun theRecordAnImportBroughtFillsWhatTheWorkLacks() = runTest {
        val l = graph()
        l.save(work("a", "A", status = TrackStatus.PLANNED), mal = "1")
        l.save(work("b", "B").copy(score = 90, progress = 20, startedOn = "2024-05-06"), mal = "2")
        l.save(work("c", "C", status = TrackStatus.PLANNED), mal = "3")
        l.db.trackerRecords().upsertAll(listOf(record("a", "1"), record("b", "2"), record("c", "99")))
        val export = l.backup.exportMal(comics = false)
        assertEquals(listOf("12", "20"), export.entries("my_watched_episodes"))
        assertEquals(listOf("7", "9"), export.entries("my_score"))
        assertEquals(listOf("2023-01-02", "2024-05-06"), export.entries("my_start_date"))
        assertEquals(listOf("2023-02-03", "2023-02-03"), export.entries("my_finish_date"))
        assertEquals(listOf("1", "1", "0"), export.entries("update_on_import"), "a record of another title says nothing")
    }

    @Test fun aFilmIsNotListedAsLeftOut() = runTest {
        val l = graph()
        l.save(work("tyba.film:x", "A film"))
        l.save(work("s", "A series"))
        assertEquals(listOf("A series"), l.backup.exportMal(comics = false).notExported.map { it.title })
    }

    @Test fun aWorkWithoutAMalIdIsListedWithWhy() = runTest {
        val l = graph()
        l.save(work("a", "Both"), mal = " 7 ", anilist = "8")
        l.save(work("b", "AniList only"), anilist = "9")
        l.save(work("c", "Neither"))
        l.save(work("d", "Not confirmed"), mal = "10", confirmed = false)
        l.save(work("e", "Not a number"), mal = "abc")
        val export = l.backup.exportMal(comics = false)
        assertEquals(listOf("7"), export.entries("series_animedb_id"))
        assertEquals(
            listOf(
                NotExported("AniList only", "Manga Site", NotExportedReason.ANILIST_ONLY),
                NotExported("Neither", "Manga Site", NotExportedReason.NO_MAL_ID),
                NotExported("Not a number", "Manga Site", NotExportedReason.NO_MAL_ID),
                NotExported("Not confirmed", "Manga Site", NotExportedReason.NO_MAL_ID),
            ),
            export.notExported,
        )
    }

    @Test fun twoWorksOfOneMalIdAreOneEntry() = runTest {
        val l = graph()
        l.save(work("a", "Older").copy(progress = 1), mal = "1")
        l.save(work("b", "Newer").copy(progress = 5, updatedAtMillis = 9), mal = "1")
        val export = l.backup.exportMal(comics = false)
        assertEquals("5", export.one("my_watched_episodes"))
        assertEquals("1", export.one("user_total_anime"))
        assertEquals(listOf(NotExported("Older", "Manga Site", NotExportedReason.SAME_MAL_ID)), export.notExported)
    }

    /** Two works rated for adults, one with a MyAnimeList id, beside one left out that anyone may see. */
    private suspend fun withAdultWorks(style: SfwStyle?, max: ContentRating = ContentRating.PORNOGRAPHIC): MalExport {
        val l = graph()
        l.save(work("x", "Night"))
        l.save(work("y", "Late"), mal = "1")
        l.save(work("z", "Day"))
        l.db.history().insertAll(
            listOf("x", "y").map { HistoryEntry(SOURCE, "${it}1", ContentType.VIDEO, it, "https://site.test/$it", positionMillis = 0, lastWatchedAtMillis = 1, finished = true, entry = EntryRef(it, it, number = 1.0), contentRating = ContentRating.EROTICA) },
        )
        l.prefs.set(MaxContentRatingPref, max)
        l.prefs.set(SfwModePref, style != null)
        l.prefs.set(SfwStylePref, style ?: SfwStyle.BLUR)
        return l.backup.exportMal(comics = false)
    }

    private fun MalExport.listed() = notExported.map { it.title to it.blurred }

    @Test fun whatTheGateHidesIsInTheFileAndNotInTheList() = runTest {
        for (export in listOf(withAdultWorks(SfwStyle.HIDE), withAdultWorks(null, max = ContentRating.SUGGESTIVE))) {
            assertEquals(listOf("Day" to false), export.listed())
            assertEquals(listOf("1"), export.entries("series_animedb_id"))
            assertEquals(1, export.works)
        }
    }

    @Test fun whatTheGateBlursIsListedAsBlurred() = runTest {
        assertEquals(listOf("Day" to false, "Night" to true), withAdultWorks(SfwStyle.BLUR).listed())
        assertEquals(listOf("Day" to false, "Night" to false), withAdultWorks(null).listed())
    }

    @Test fun anEmptyLibraryGivesAnEmptyList() = runTest {
        val export = graph().backup.exportMal(comics = true)
        assertEquals(0, export.works)
        assertEquals("0", export.one("user_total_manga"))
        assertTrue(export.entries("manga").isEmpty())
    }
}
