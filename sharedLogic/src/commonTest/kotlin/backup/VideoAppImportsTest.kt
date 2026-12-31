package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testZipBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.zipOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val A = "aaaaaaaaaaa"
private const val B = "bbbbbbbbbbb"
private const val C = "ccccccccccc"

private fun watch(id: String) = "https://www.youtube.com/watch?v=$id"

/** What the YouTube Takeout, NewPipe and FreeTube formats read. The files are made up after the shapes the services and their users published. */
class VideoAppImportsTest {
    private fun read(name: String, bytes: ByteArray): Pair<ForeignApp, ForeignLibrary> = checkNotNull(readForeignFile(name, bytes)) { "no format knows $name" }

    private fun read(name: String, text: String): Pair<ForeignApp, ForeignLibrary> = read(name, text.encodeToByteArray())

    private val ForeignPlaylist.ids: List<String> get() = items.map { it.item.link.url.substringAfter("v=") }

    // YouTube Takeout

    private val subscriptions = "Channel Id,Channel Url,Channel Title\nUC1,http://www.youtube.com/channel/UC1,One\n"

    private val history = """[
        {"header":"YouTube","title":"Watched First video","titleUrl":"https://www.youtube.com/watch?v\u003d$A","subtitles":[{"name":"One","url":"https://www.youtube.com/channel/UC1"}],"time":"2023-08-23T03:49:28.734Z","products":["YouTube"],"activityControls":["YouTube watch history"]},
        {"header":"YouTube Music","title":"Watched A song","titleUrl":"https://music.youtube.com/watch?v\u003d$B","subtitles":null,"time":"2023-08-22T03:49:28Z"},
        {"header":"YouTube","title":"Watched An ad","titleUrl":"https://www.youtube.com/watch?v\u003d$C","time":"2023-08-21T03:49:28Z","details":[{"name":"From Google Ads"}]},
        {"header":"YouTube","title":"Watched a video that has been removed","time":"2023-08-20T03:49:28Z"},
        {"header":"YouTube","title":"Viewed a post","titleUrl":"https://www.youtube.com/post/Ugk1","time":"2023-08-19T03:49:28Z"},
        {"header":"YouTube","title":"Watched First video","titleUrl":"https://www.youtube.com/watch?v\u003d$A","time":"2020-01-01T00:00:00Z"}
    ]"""

    @Test fun aTakeoutHistoryGivesVideosWithTheirLastTime() {
        val (app, library) = read("watch-history.json", history)
        assertEquals(ForeignApp.TAKEOUT, app)
        assertEquals(listOf(watch(A) to 1_692_762_568_734, watch(B) to 1_692_676_168_000), library.history.map { it.item.link.url to it.atMillis })
        assertEquals(listOf("First video", "A song"), library.history.map { it.item.title })
        val creator = assertNotNull(library.history[0].item.creator)
        assertEquals(SubKey(YOUTUBE_SOURCE, "UC1") to "One", creator.link.identity to creator.name)
        assertNull(library.history[1].item.creator)
        assertEquals(1, library.unreadable, "the removed video; an ad and a post are nothing the user watched")
        assertTrue(library.progress.isEmpty())
    }

    @Test fun theWordsGoogleWrapsATitleInGoInAnyLanguage() {
        fun titles(wrap: (String) -> String) = ('a'..'l').map { it.toString().repeat(11) }
            .joinToString(",", "[", "]") { """{"header":"YouTube","title":"${wrap(it)}","titleUrl":"${watch(it)}","time":"2023-08-23T03:49:28Z"}""" }
            .let { read("x.json", it).second.history.map { w -> w.item.title } }
        assertEquals(A, titles { "Você assistiu a $it" }.first())
        assertEquals(A, titles { "$it angesehen" }.first())
    }

    @Test fun aPostInAHistoryDoesNotChangeTheTitlesOfTheVideos() {
        val videos = ('a'..'l').map { """{"header":"YouTube","title":"Você assistiu a $it","titleUrl":"${watch(it.toString().repeat(11))}","time":"2023-08-23T03:49:28Z"}""" }
        val post = """{"header":"YouTube","title":"Você viu uma postagem","titleUrl":"https://www.youtube.com/post/Ugk1","time":"2023-08-23T03:49:28Z"}"""
        val library = read("x.json", (videos + post).joinToString(",", "[", "]")).second
        assertEquals(('a'..'l').map { it.toString() }, library.history.map { it.item.title })
    }

    @Test fun aTableOfPlaylistsAndAnEmptyPlaylistAreNoSubscriptions() {
        val table = "Playlist ID,Playlist title (original),Playlist visibility\nPL1,Mine,Private\n"
        val empty = "Playlist ID,Channel ID,Time Created,Time Updated,Title,Description,Visibility\nPL1,UC9,2020-01-01 13:37:00 UTC,2020-01-01 13:37:00 UTC,Mine,,Unlisted\n\nVideo ID,Time Added\n"
        for (text in listOf(table, empty)) assertFailsWith<IllegalArgumentException> { read("playlists.csv", text) }
        assertEquals(1, read("x.csv", subscriptions).second.subscriptions.size)
    }

    @Test fun aTakeoutZipGivesAllItHolds() {
        val root = "Takeout/YouTube and YouTube Music"
        val (app, library) = read(
            "takeout.bin",
            zipOf(
                "Takeout/archive_browser.html" to "<html/>",
                "Takeout/Keep/note.csv" to "Video ID,Playlist video creation timestamp\n$C,2023-01-01T00:00:00+00:00\n",
                "$root/subscriptions/subscriptions.csv" to subscriptions,
                "$root/history/watch-history.json" to history,
                "$root/comments/comments.csv" to "Comment ID,Channel ID\nx,UC1\n",
                "$root/playlists/playlists.csv" to "Playlist ID,Add new videos to top,Playlist title (original),Playlist title (original) language,Playlist visibility\nPL1,False,Road / trip: 2024,en,Private\nPL2,False,Empty,en,Private\n",
                "$root/playlists/Road _ trip_ 2024-videos.csv" to "Video ID,Playlist video creation timestamp\n$A,2024-02-03T04:05:06+00:00\n$C,2024-02-03T04:05:07+00:00\n",
                "$root/playlists/Empty-videos.csv" to "Video ID,Playlist video creation timestamp\n",
                "$root/playlists/Watch later-videos.csv" to "Video ID,Playlist video creation timestamp\n$B,2024-02-03T04:05:06+00:00\n",
                "$root/playlists/Liked videos.csv" to "Video ID,Playlist video creation timestamp\n$B,2024-02-03T04:05:06+00:00\n",
            ),
        )
        assertEquals(ForeignApp.TAKEOUT, app)
        assertEquals(listOf("One"), library.subscriptions.map { it.name })
        assertEquals(2, library.history.size)
        assertEquals(
            mapOf("Road / trip: 2024" to listOf(A, C), "Watch later" to listOf(B), "Liked videos" to listOf(B)),
            library.playlists.associate { it.name to it.ids },
        )
        assertEquals(listOf(BuiltinPlaylist.LIKED, null, BuiltinPlaylist.WATCH_LATER), library.playlists.map { it.builtin })
        val trip = library.playlists[1].items
        assertEquals("First video" to 1_706_933_106_000, trip[0].item.title to trip[0].addedAtMillis)
        assertEquals(watch(C), trip[1].item.title, "the file has no title, and the history does not know the video")
    }

    @Test fun aTakeoutPlaylistFileOfTheOldLayoutIsRead() {
        val text = "Playlist ID,Channel ID,Time Created,Time Updated,Title,Description,Visibility\nPL1,UC9,2020-01-01 13:37:00 UTC,2020-01-01 13:37:00 UTC,\"Mine, too\",,Unlisted\n\nVideo ID,Time Added\n$A,2022-05-01 16:28:50 UTC\n $B,2022-05-01 16:31:08 UTC\n"
        val list = read("whatever.csv", text).second.playlists.single()
        assertEquals("Mine, too" to listOf(A, B), list.name to list.ids)
        assertEquals(1_651_422_530_000, list.items[0].addedAtMillis)
        assertNull(list.builtin)
        val later = read("x.csv", text.replace("PL1", "WL")).second.playlists.single()
        assertEquals(BuiltinPlaylist.WATCH_LATER, later.builtin)
    }

    @Test fun aSingleTakeoutPlaylistFileIsNamedAfterItself() {
        val text = "ID do vídeo,Carimbo de data/hora\n$A,2024-02-03T04:05:06+00:00\n"
        assertEquals(listOf("Rock", "Rock"), listOf("Rock-vídeos.csv", "Rock-videos(1).csv").map { read(it, text).second.playlists.single().name })
    }

    @Test fun aTakeoutWhoseHistoryIsHtmlSaysSo() {
        val e = assertFailsWith<BackupRejected> { read("takeout.zip", zipOf("Takeout/YouTube e YouTube Music/histórico/histórico-de-visualização.html" to "<html/>")) }
        assertTrue("JSON" in e.message.orEmpty())
    }

    // NewPipe

    private val schema = listOf(
        "CREATE TABLE subscriptions(uid INTEGER PRIMARY KEY, service_id INTEGER, url TEXT, name TEXT, avatar_url TEXT)",
        "CREATE TABLE streams(uid INTEGER PRIMARY KEY, service_id INTEGER, url TEXT, title TEXT, stream_type TEXT, duration INTEGER, uploader TEXT, uploader_url TEXT, thumbnail_url TEXT)",
        "CREATE TABLE stream_history(stream_id INTEGER, access_date INTEGER, repeat_count INTEGER)",
        "CREATE TABLE stream_state(stream_id INTEGER, progress_time INTEGER)",
        "CREATE TABLE playlists(uid INTEGER PRIMARY KEY, name TEXT)",
        "CREATE TABLE playlist_stream_join(playlist_id INTEGER, stream_id INTEGER, join_index INTEGER)",
        "CREATE TABLE remote_playlists(uid INTEGER PRIMARY KEY, service_id INTEGER, name TEXT, url TEXT, thumbnail_url TEXT, uploader TEXT, stream_count INTEGER)",
        "INSERT INTO subscriptions VALUES (1,0,'https://www.youtube.com/channel/UC1','One','a'),(2,4,'https://tube.test/video-channels/x','Tube',NULL),(3,0,NULL,'No link',NULL)",
        "INSERT INTO streams VALUES (1,0,'${watch(A)}','First','VIDEO_STREAM',120,'One','https://www.youtube.com/channel/UC1','https://i.test/a.jpg')," +
            "(2,0,'${watch(B)}','Second','VIDEO_STREAM',-1,'Two',NULL,NULL),(3,4,'https://tube.test/w/c','Third','VIDEO_STREAM',60,NULL,NULL,NULL),(4,0,NULL,'No link','VIDEO_STREAM',1,NULL,NULL,NULL)",
        "INSERT INTO stream_history VALUES (1,100,1),(1,300,2),(3,200,1)",
        "INSERT INTO stream_state VALUES (1,45000),(2,0)",
        "INSERT INTO playlists VALUES (1,'Mine'),(2,'Empty')",
        "INSERT INTO playlist_stream_join VALUES (1,1,1),(1,3,0),(1,4,2)",
        "INSERT INTO remote_playlists VALUES (1,0,'Theirs','https://www.youtube.com/playlist?list=PL1',NULL,'One',5)",
    )

    private fun database(vararg more: String, version: Int = 9, base: List<String> = schema): ByteArray {
        val db = tempFile("fixture", ".db")
        return try {
            val c = BundledSQLiteDriver().open(db.toString())
            (base + more + "PRAGMA user_version = $version").forEach { c.execSQL(it) }
            c.close()
            db.readBytes()
        } finally {
            db.deleteQuietly()
        }
    }

    private fun backup(vararg more: String, version: Int = 9, base: List<String> = schema): ByteArray = testZipBytes(listOf("newpipe.db" to database(*more, version = version, base = base), "newpipe.settings" to ByteArray(8)))

    @Test fun aNewPipeBackupGivesAllItHolds() {
        val (app, library) = read("backup.bin", backup())
        assertEquals(ForeignApp.NEWPIPE, app)
        assertEquals(listOf(SubKey(YOUTUBE_SOURCE, "UC1"), "https://tube.test/video-channels/x"), library.subscriptions.map { it.link.identity })
        val mine = library.playlists.single()
        assertEquals("Mine" to listOf("https://tube.test/w/c", watch(A)), mine.name to mine.items.map { it.item.link.url })
        assertEquals(listOf("Theirs" to "https://www.youtube.com/playlist?list=PL1"), library.bookmarks.map { it.name to it.link.url })
        assertEquals(listOf(watch(A) to 300L, "https://tube.test/w/c" to 200L), library.history.map { it.item.link.url to it.atMillis })
        val first = library.history[0].item
        assertEquals(listOf<Any?>("First", 120L, "One", "https://i.test/a.jpg"), listOf(first.title, first.durationSeconds, first.creator?.name, first.thumbnail))
        assertEquals(listOf(Triple(watch(A), 45_000L, 120_000L)), library.progress.map { Triple(it.item.link.url, it.positionMillis, it.durationMillis) })
        assertEquals(2, library.unreadable, "a subscription and a playlist item without a link")
    }

    @Test fun aNewPipeDatabaseInWalModeIsRead() {
        val bytes = testZipBytes(listOf("newpipe.db" to database(base = listOf("PRAGMA journal_mode = WAL") + schema)))
        assertEquals(2, read("x.zip", bytes).second.history.size)
    }

    @Test fun anOlderNewPipeDatabaseIsReadWithoutWhatItLacks() {
        val old = read("x.zip", backup("ALTER TABLE streams DROP COLUMN uploader_url", "DROP TABLE stream_state", "DROP TABLE remote_playlists", version = 3)).second
        assertEquals("One", old.history[0].item.creator?.name)
        assertTrue(old.progress.isEmpty() && old.bookmarks.isEmpty())
    }

    @Test fun aTableWithoutItsColumnsCountsAsUnreadable() {
        val library = read("x.zip", backup("ALTER TABLE stream_history RENAME COLUMN access_date TO opened")).second
        assertTrue(library.history.isEmpty())
        assertEquals(1, library.playlists.size)
        assertEquals(2 + 3, library.unreadable)
    }

    @Test fun aStreamsTableWithoutItsColumnsCountsAsUnreadable() {
        val library = read("x.zip", backup("ALTER TABLE streams RENAME COLUMN title TO label")).second
        assertTrue(library.history.isEmpty() && library.playlists.isEmpty() && library.progress.isEmpty())
        assertEquals(2, library.subscriptions.size)
        assertEquals(1 + 4, library.unreadable, "a subscription without a link and the four streams")
    }

    @Test fun aDatabaseOfAPipePipeForkIsReadAndANewerNewPipeOneIsNot() {
        assertEquals(2, read("x.zip", backup("ALTER TABLE playlists ADD COLUMN display_index INTEGER", version = 902)).second.history.size)
        for (version in listOf(10, 899, 1000)) {
            val e = assertFailsWith<BackupRejected> { read("x.zip", backup(version = version)) }
            assertTrue("$version" in e.message.orEmpty(), e.message)
        }
    }

    @Test fun aNewPipeDatabaseIsReadUpToALimitOfRows() {
        ImportFile(backup()).use { file ->
            assertFailsWith<BackupRejected> { file.database("newpipe.db") { readNewPipe(it, maxRows = 5) } }
            assertEquals(1, file.database("newpipe.db") { readNewPipe(it, maxRows = 50) }.playlists.size)
        }
    }

    @Test fun aTableThatNeverEndsIsCountedUpToTheLimit() {
        val endless = "CREATE VIEW streams AS WITH RECURSIVE n(x) AS (SELECT 1 UNION ALL SELECT x + 1 FROM n) SELECT x FROM n"
        ImportFile(backup("DROP TABLE streams", endless)).use { file -> assertTrue(file.database("newpipe.db") { readNewPipe(it, maxRows = 50) }.unreadable >= 50) }
    }

    // FreeTube

    private val freeTubeHistory = listOf(
        """{"videoId":"$A","title":"Old title","author":"One","authorId":"UC1","lengthSeconds":19,"watchProgress":1,"timeWatched":1700000000000,"isLive":false,"type":"video","_id":"h1"}""",
        """{"videoId":"$B","title":"Second","author":"","authorId":"","lengthSeconds":0,"watchProgress":0,"timeWatched":1700000000500,"_id":"h2"}""",
        """{"videoId":"$C","title":"Deleted","timeWatched":1700000000600,"_id":"h3"}""",
        """{"videoId":"$A","title":"First","author":"One","authorId":"UC1","published":1114313512000,"viewCount":3,"lengthSeconds":19,"watchProgress":4.404224,"timeWatched":1705512414087,"isLive":false,"type":"video","_id":"h1"}""",
        """{"${'$'}${'$'}deleted":true,"_id":"h3"}""",
        """{"title":"No id","timeWatched":1,"videoId":"x","_id":"h4"}""",
    )

    @Test fun aFreeTubeHistoryGivesTheLastStateOfEachVideo() {
        val (app, library) = read("history.bin", freeTubeHistory.joinToString("\n"))
        assertEquals(ForeignApp.FREETUBE, app)
        assertEquals(listOf(watch(A) to 1_705_512_414_087, watch(B) to 1_700_000_000_500), library.history.map { it.item.link.url to it.atMillis })
        val first = library.history[0].item
        assertEquals(listOf<Any?>("First", 19L, SubKey(YOUTUBE_SOURCE, "UC1")), listOf(first.title, first.durationSeconds, first.creator?.link?.identity))
        assertNull(library.history[1].item.creator)
        val place = library.progress.single()
        assertEquals(listOf<Any?>(4_404L, 19_000L, 1_705_512_414_087), listOf(place.positionMillis, place.durationMillis, place.atMillis))
        assertEquals(1, library.unreadable)
    }

    private fun freeTubeList(name: String, id: String = "") = """{"playlistName":"$name","protected":false,"videos":[{"videoId":"$A","title":"First","author":"One","authorId":"UC1","lengthSeconds":"19","timeAdded":1678031317894,"type":"video"},{"title":"No id"}],"_id":"$id"}"""

    @Test fun freeTubePlaylistsAreReadFromTheDatabaseAndTheExport() {
        val library = read("playlists.db", listOf(freeTubeList("Favorites", "favorites"), freeTubeList("Later", "watchLater"), freeTubeList("Mine", "x1")).joinToString("\n")).second
        assertEquals(listOf("Favorites" to BuiltinPlaylist.LIKED, "Later" to BuiltinPlaylist.WATCH_LATER, "Mine" to null), library.playlists.map { it.name to it.builtin })
        assertEquals(listOf(A), library.playlists[2].ids)
        assertEquals(1_678_031_317_894 to 19L, library.playlists[2].items[0].let { it.addedAtMillis to it.item.durationSeconds })
        assertEquals(3, library.unreadable)
        val (app, export) = read("export.bin", "[${freeTubeList("Favorites")}]")
        assertEquals(ForeignApp.FREETUBE to BuiltinPlaylist.LIKED, app to export.playlists.single().builtin)
    }

    @Test fun aFreeTubeProfileChangedLaterCountsOnce() {
        val text = listOf(
            """{"name":"Music","subscriptions":[{"id":"UC1","name":"One"}],"_id":"a"}""",
            """{"name":"Songs","subscriptions":[{"id":"UC2","name":"Two"}],"_id":"a"}""",
        ).joinToString("\n")
        val library = read("profiles.db", text).second
        assertEquals(listOf("Songs"), library.groups.map { it.name })
        assertEquals(listOf("Two"), library.subscriptions.map { it.name })
    }
}
