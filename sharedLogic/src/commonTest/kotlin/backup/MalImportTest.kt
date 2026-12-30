package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.GzipSink
import okio.buffer
import okio.use
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull

// why: made up after the elements that MyAnimeList's export has, in its order
private const val ANIME = """<?xml version="1.0" encoding="UTF-8" ?>
<!--
 Created by XML Export feature at MyAnimeList.net
-->
<myanimelist>
  <myinfo>
    <user_id>1</user_id>
    <user_name>someone</user_name>
    <user_export_type>1</user_export_type>
    <user_total_anime>4</user_total_anime>
  </myinfo>
  <anime>
    <series_animedb_id>7</series_animedb_id>
    <series_title><![CDATA[Harbor & Pier]]></series_title>
    <series_type>TV</series_type>
    <series_episodes>12</series_episodes>
    <my_id>0</my_id>
    <my_watched_episodes>12</my_watched_episodes>
    <my_start_date>2024-03-01</my_start_date>
    <my_finish_date>2024-04-00</my_finish_date>
    <my_score>8</my_score>
    <my_status>Completed</my_status>
    <my_comments><![CDATA[Again some day]]></my_comments>
    <my_times_watched>2</my_times_watched>
    <my_tags><![CDATA[sea, quiet]]></my_tags>
    <my_rewatching>0</my_rewatching>
    <update_on_import>0</update_on_import>
  </anime>
  <anime>
    <series_animedb_id>8</series_animedb_id>
    <series_title><![CDATA[Static Nine]]></series_title>
    <series_episodes>0</series_episodes>
    <my_watched_episodes>3</my_watched_episodes>
    <my_start_date>0000-00-00</my_start_date>
    <my_finish_date>0000-00-00</my_finish_date>
    <my_score>0</my_score>
    <my_status>On-Hold</my_status>
    <my_times_watched>0</my_times_watched>
  </anime>
  <anime>
    <series_animedb_id>9</series_animedb_id>
    <series_title><![CDATA[Lantern Street]]></series_title>
    <my_status>Completed</my_status>
    <my_rewatching>1</my_rewatching>
  </anime>
  <anime>
    <series_title><![CDATA[No id]]></series_title>
    <my_status>Watching</my_status>
  </anime>
</myanimelist>"""

private const val MANGA = """<?xml version="1.0" encoding="UTF-8" ?>
<myanimelist>
  <myinfo><user_export_type>2</user_export_type></myinfo>
  <manga>
    <manga_mangadb_id>7</manga_mangadb_id>
    <manga_title><![CDATA[Paper Moon]]></manga_title>
    <manga_volumes>3</manga_volumes>
    <manga_chapters>30</manga_chapters>
    <my_read_volumes>1</my_read_volumes>
    <my_read_chapters>11</my_read_chapters>
    <my_status>1</my_status>
    <my_times_read>1</my_times_read>
  </manga>
</myanimelist>"""

/** docs/backup.md, "Importing other apps' files": what a list of MyAnimeList holds here. */
class MalImportTest {
    private val TestGraph.imports: ForeignImports get() = get<ForeignImports>()

    private fun gzip(text: String): ByteArray = Buffer().also { out -> GzipSink(out).buffer().use { it.writeUtf8(text) } }.readByteArray()

    private fun read(name: String, bytes: ByteArray): ForeignLibrary {
        val (app, library) = assertNotNull(readForeignFile(name, bytes))
        assertEquals(ForeignApp.MYANIMELIST, app)
        return library
    }

    @Test fun anAnimeListHoldsWhatTheUserSaidOfEachSeries() {
        val library = read("animelist_1.xml.gz", gzip(ANIME))
        val (done, paused, again) = library.works(ForeignKind.SERIES)
        assertEquals(listOf("7", "https://myanimelist.net/anime/7"), listOf(done.ref, done.link))
        val work = done.work
        assertEquals(
            listOf<Any?>(ContentType.VIDEO, "Harbor & Pier", TrackStatus.COMPLETED, 80, 12, 12, 2, "2024-03-01", null, "Again some day", emptyList<String>(), mapOf("mal" to "7")),
            listOf(work.type, work.title, work.status, work.score, work.progress, work.total, work.repeats, work.startedOn, work.finishedOn, work.notes, work.tags, work.ids),
        )
        assertEquals(listOf<Any?>(TrackStatus.PAUSED, null, 3, null, null), paused.work.run { listOf(status, score, progress, total, startedOn) })
        assertEquals(TrackStatus.REPEATING, again.work.status)
        assertEquals(1, library.unreadable, "an entry without its id")
    }

    @Test fun aMangaListIsOfComics() {
        val entry = read("list.xml", MANGA.encodeToByteArray()).works(ForeignKind.COMICS).single()
        assertEquals("https://myanimelist.net/manga/7", entry.link)
        assertEquals(listOf<Any?>(ContentType.COMIC, "Paper Moon", TrackStatus.CURRENT, 11, 30, 1), entry.work.run { listOf(type, title, status, progress, total, repeats) })
    }

    @Test fun theListTybaExportsIsRead() = runTest {
        val l = testGraph()
        l.db.tracked().upsert(TrackedWork("m", "s", ContentType.VIDEO, "Mine ]]> & more", status = TrackStatus.REPEATING, score = 90, progress = 4, total = 12, addedAtMillis = 1, updatedAtMillis = 1))
        l.db.externalIds().put(ExternalId(LocalKeys.tracked("m", "s"), "mal", "5", ExternalIdOrigin.USER, true, 1))
        val work = read("tyba.xml", l.backup.exportMal(comics = false).text.encodeToByteArray()).works(ForeignKind.SERIES).single().work
        assertEquals(listOf<Any?>("Mine ]]> & more", TrackStatus.REPEATING, 90, 4, 12), work.run { listOf(title, status, score, progress, total) })
    }

    @Test fun theWorksGoToTheListOrToTheSavedOne() = runTest {
        val l = testGraph()
        l.db.tracked().upsert(TrackedWork("m", "s", ContentType.VIDEO, "Mine", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1))
        l.db.externalIds().put(ExternalId(LocalKeys.tracked("m", "s"), "mal", "7", ExternalIdOrigin.USER, true, 1))
        val preview = assertIs<OpenedImport.Ready>(l.imports.open("animelist_1.xml.gz", gzip(ANIME))).preview
        assertEquals(mapOf(ForeignKind.SERIES to 3), preview.counts)
        assertEquals(KindCount(merged = 1, toLink = 2), l.imports.apply(preview).counts[ForeignKind.SERIES])
        assertEquals(setOf("Static Nine", "Lantern Street"), l.db.pendingWorks().listAll().map { it.title }.toSet())
        assertEquals(80, l.db.tracked().get("m", "s")?.score)
    }

    @Test fun aFileThatUnpacksToTooMuchIsRefused() {
        val packed = gzip("x".repeat(4096))
        assertFailsWith<BackupRejected> { ungzipped(packed, maxBytes = 1024) }
        val cut = packed.copyOf(packed.size / 2)
        assertFailsWith<IllegalArgumentException> { ungzipped(cut) }
    }

    @Test fun aListThatIsCutShortIsRefused() {
        assertFailsWith<IllegalArgumentException> { read("list.xml", ANIME.substringBeforeLast("</anime>").encodeToByteArray()) }
    }

    @Test fun aRepeatWrittenAsAWordIsAgain() {
        val anime = """<myanimelist version="1"><anime><series_animedb_id>1</series_animedb_id><my_status>Watching</my_status><my_rewatching>YES</my_rewatching></anime></myanimelist>"""
        val manga = """<myanimelist><manga><manga_mangadb_id>1</manga_mangadb_id><my_status>Reading</my_status><my_rereading>Yes</my_rereading></manga><manga><manga_mangadb_id>2</manga_mangadb_id><my_status>Reading</my_status><my_rereading>NO</my_rereading></manga></myanimelist>"""
        assertEquals(listOf(TrackStatus.REPEATING), read("a.xml", anime.encodeToByteArray()).works(ForeignKind.SERIES).map { it.work.status })
        assertEquals(listOf(TrackStatus.REPEATING, TrackStatus.CURRENT), read("m.xml", manga.encodeToByteArray()).works(ForeignKind.COMICS).map { it.work.status })
    }

    @Test fun aScoreIsReadOnlyInTheTenPoints() {
        val scores = listOf("7.5", "10", "45", "-1", "x").withIndex().joinToString("") { (i, score) -> "<anime><series_animedb_id>${i + 1}</series_animedb_id><my_score>$score</my_score></anime>" }
        assertEquals(listOf(75, 100, null, null, null), read("a.xml", "<myanimelist>$scores</myanimelist>".encodeToByteArray()).works(ForeignKind.SERIES).map { it.work.score })
    }
}
