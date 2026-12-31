package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.parseFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val FEED = "https://pod.test/feed"
private const val VIDEO = "aaaaaaaaaaa"
private const val PLAYED = 1_700_000_000_000L
private const val PUBLISHED = 1_600_000_000_000L

/** What the AntennaPod format reads. The database is made up after the tables and columns that its users and its logs show. */
class AntennaPodImportTest {
    private val schema = listOf(
        "CREATE TABLE Feeds(id INTEGER PRIMARY KEY, title TEXT, custom_title TEXT, file_url TEXT, download_url TEXT, link TEXT, description TEXT, image_url TEXT, state INTEGER)",
        "CREATE TABLE FeedItems(id INTEGER PRIMARY KEY, title TEXT, pubDate INTEGER, read INTEGER, link TEXT, payment_link TEXT, media INTEGER, feed INTEGER, item_identifier TEXT, image_url TEXT)",
        "CREATE TABLE FeedMedia(id INTEGER PRIMARY KEY, duration INTEGER, file_url TEXT, download_url TEXT, position INTEGER, mime_type TEXT, playback_completion_date INTEGER, feeditem INTEGER, played_duration INTEGER, last_played_time INTEGER)",
        "CREATE TABLE Queue(id INTEGER PRIMARY KEY, feeditem INTEGER, feed INTEGER)",
        "CREATE TABLE Favorites(id INTEGER PRIMARY KEY, feeditem INTEGER, feed INTEGER)",
        "INSERT INTO Feeds VALUES (1,'Pod','My pod',NULL,'$FEED','https://pod.test',NULL,'https://pod.test/c.jpg',0)," +
            "(2,'Folder',NULL,NULL,'antennapod_local:content://x',NULL,NULL,NULL,0)," +
            "(3,'Tube',NULL,NULL,'https://www.youtube.com/feeds/videos.xml?channel_id=UC1','https://www.youtube.com/channel/UC1',NULL,NULL,0)," +
            "(4,'Sample',NULL,NULL,'https://other.test/feed',NULL,NULL,NULL,1)",
        "INSERT INTO FeedItems VALUES (1,'One',$PUBLISHED,1,'https://pod.test/1',NULL,11,1,' g1 ',NULL),(2,'Two',$PUBLISHED,0,NULL,NULL,12,1,NULL,'https://pod.test/2.jpg')," +
            "(3,'Three',$PUBLISHED,1,NULL,NULL,13,1,'g3',NULL),(4,'Four',$PUBLISHED,-1,NULL,NULL,14,1,'g4',NULL),(5,'Local',0,1,NULL,NULL,15,2,'x',NULL)," +
            "(6,'Clip',$PUBLISHED,1,'https://www.youtube.com/watch?v=$VIDEO',NULL,NULL,3,'yt:video:$VIDEO',NULL),(7,'Seven',$PUBLISHED,0,NULL,NULL,17,4,'g7',NULL),(8,'Eight',$PUBLISHED,0,NULL,NULL,18,1,'g8',NULL)",
        "INSERT INTO FeedMedia VALUES (11,3600000,NULL,'https://pod.test/1.mp3',0,'audio/mpeg',$PLAYED,1,3600000,1000),(12,1800000,NULL,'https://pod.test/2.mp4',900000,'video/mp4',0,2,900000,${PLAYED + 5})," +
            "(13,60000,NULL,'https://pod.test/3.mp3',0,'audio/mpeg',0,3,0,0),(14,60000,NULL,'https://pod.test/4.mp3',0,'audio/mpeg',0,4,0,0),(15,1,NULL,'content://x/5',0,'audio/mpeg',0,5,0,0)," +
            "(17,60000,NULL,'https://other.test/7.mp3',0,'audio/mpeg',0,7,0,0),(18,60000,NULL,'https://pod.test/8.mp3',0,'audio/mpeg',NULL,8,0,NULL)",
        "INSERT INTO Queue VALUES (0,8,1),(1,2,1),(2,7,4)",
        "INSERT INTO Favorites VALUES (1,1,1)",
    )

    private fun database(vararg more: String, version: Int = 3_120_000): ByteArray {
        val db = tempFile("fixture", ".db")
        return try {
            val c = BundledSQLiteDriver().open(db.toString())
            (schema + more + "PRAGMA user_version = $version").forEach { c.execSQL(it) }
            c.close()
            db.readBytes()
        } finally {
            db.deleteQuietly()
        }
    }

    private fun read(bytes: ByteArray): Pair<ForeignApp, ForeignLibrary> = checkNotNull(readForeignFile("download.bin", bytes)) { "no format knows it" }

    private fun episode(guid: String, feed: String = FEED): Any = SubKey(RSS_SOURCE, "$feed#$guid")

    private val everything get() = read(database()).second

    @Test fun theFeedsBecomeSubscriptions() {
        val (app, library) = read(database())
        assertEquals(ForeignApp.ANTENNAPOD, app)
        assertEquals(
            listOf<Pair<Any, String>>(SubKey(RSS_SOURCE, FEED) to "My pod", SubKey(YOUTUBE_SOURCE, "UC1") to "Tube"),
            library.subscriptions.map { it.link.identity to it.name },
            "a folder of the device has no address, and an episode was only tried from the last feed",
        )
        assertEquals("https://pod.test" to "https://pod.test/c.jpg", library.subscriptions[0].let { it.page to it.avatar })
        assertEquals(2, library.unreadable, "the folder and its episode")
    }

    @Test fun whatWasPlayedKeepsItsTimesAndPlaces() {
        val library = everything
        assertEquals(listOf(episode("https://pod.test/2.mp4") to PLAYED + 5, episode("g1") to PLAYED), library.history.map { it.item.link.identity to it.atMillis })
        val places = library.progress.associateBy { it.item.link.identity }
        assertEquals(setOf(episode("g1"), episode("https://pod.test/2.mp4"), episode("g3"), "https://www.youtube.com/watch?v=$VIDEO"), places.keys)
        fun place(id: Any) = places.getValue(id).let { listOf(it.positionMillis, it.durationMillis, it.finished, it.atMillis) }
        assertEquals(listOf<Any?>(0L, 3_600_000L, true, PLAYED), place(episode("g1")))
        assertEquals(listOf<Any?>(900_000L, 1_800_000L, false, PLAYED + 5), place(episode("https://pod.test/2.mp4")))
        assertEquals(listOf<Any?>(0L, 60_000L, true, PUBLISHED), place(episode("g3")), "marked as played without a time")
    }

    @Test fun favouritesAndTheQueueKeepTheirOrder() {
        val library = everything
        val liked = library.playlists.single()
        assertEquals(BuiltinPlaylist.LIKED to listOf(episode("g1")), liked.builtin to liked.items.map { it.item.link.identity })
        assertEquals(listOf(episode("g8"), episode("https://pod.test/2.mp4"), episode("g7", "https://other.test/feed")), library.queue.map { it.link.identity })
        val video = library.queue[1]
        assertEquals(listOf<Any?>("Two", ContentType.VIDEO, "https://pod.test/2.mp4", 1800L, "https://pod.test/2.jpg", "My pod"), listOf(video.title, video.type, video.link.url, video.durationSeconds, video.thumbnail, video.creator?.name))
        assertEquals(ContentType.PODCAST to "https://pod.test/c.jpg", library.queue[0].let { it.type to it.thumbnail })
    }

    @Test fun anEpisodeHasTheIdItsFeedGivesIt() {
        val xml = """<rss><channel><title>Pod</title><item><title>One</title><guid>g1</guid><enclosure url="https://pod.test/1.mp3" type="audio/mpeg"/></item>
            <item><title>Two</title><enclosure url="https://pod.test/2.mp4" type="video/mp4"/></item></channel></rss>"""
        val ids = parseFeed(FEED, xml, PLAYED).items.map { SubKey(it.source, it.itemId) }
        assertEquals(ids.toSet<Any>(), everything.history.map { it.item.link.identity }.toSet())
    }

    @Test fun aSchemaNotKnownIsRefusedWithItsVersion() {
        for (version in listOf(0, 17, 4_000_000)) {
            val e = assertFailsWith<BackupRejected> { read(database(version = version)) }
            assertTrue("$version" in e.message.orEmpty(), e.message)
        }
        assertEquals(2, read(database(version = 1_091_000)).second.subscriptions.size)
    }

    @Test fun aDatabaseWithoutSomeColumnsGivesTheRest() {
        val old = read(database("ALTER TABLE Feeds DROP COLUMN custom_title", "ALTER TABLE Feeds DROP COLUMN state", "ALTER TABLE FeedMedia DROP COLUMN playback_completion_date", "DROP TABLE Favorites")).second
        assertEquals(listOf("Pod", "Tube", "Sample"), old.subscriptions.map { it.name })
        assertTrue(old.playlists.isEmpty())
        assertEquals(PLAYED + 5, old.history.first().atMillis)
        val renamed = read(database("ALTER TABLE FeedItems RENAME COLUMN read TO state")).second
        assertTrue(renamed.history.isEmpty() && renamed.queue.isEmpty())
        assertEquals(1 + 8, renamed.unreadable, "the folder and every episode")
    }

    @Test fun anotherDatabaseIsNotTakenForOne() = runTest {
        val l = testGraph()
        val db = tempFile("other", ".db")
        val bytes = try {
            val c = BundledSQLiteDriver().open(db.toString())
            c.execSQL("CREATE TABLE x(y)")
            c.close()
            db.readBytes()
        } finally {
            db.deleteQuietly()
        }
        assertEquals(OpenedImport.Unknown, l.get<ForeignImports>().open("other.bin", bytes))
        assertIs<OpenedImport.Rejected>(l.get<ForeignImports>().open("cut.db", database().copyOf(5000)))
    }

    @Test fun aDatabaseIsImportedOnce() = runTest {
        val l = testGraph()
        val imports = l.get<ForeignImports>()
        val preview = assertIs<OpenedImport.Ready>(imports.open("AntennaPodBackup-2026-12-30.db", database())).preview
        assertEquals(mapOf(ForeignKind.SUBSCRIPTIONS to 2, ForeignKind.PLAYLISTS to 1, ForeignKind.HISTORY to 2, ForeignKind.PROGRESS to 4, ForeignKind.QUEUE to 3), preview.counts)
        val r = imports.apply(preview)
        assertEquals(KindCount(3, 0, 0), r.counts[ForeignKind.QUEUE])
        assertEquals(KindCount(3, 0, 1), r.counts[ForeignKind.PROGRESS], "the video waits for the YouTube extension")
        val one = assertNotNull(l.db.history().get(RSS_SOURCE, "$FEED#g1"))
        assertEquals(listOf<Any?>("One", true, PLAYED, FEED, "https://pod.test/1.mp3"), listOf(one.title, one.finished, one.lastWatchedAtMillis, one.creatorId, one.url))
        assertEquals(PUBLISHED, l.db.history().get(RSS_SOURCE, "$FEED#g3")?.lastWatchedAtMillis)
        assertNull(l.db.history().get(RSS_SOURCE, "$FEED#g4"))
        assertEquals(setOf(SubKey(RSS_SOURCE, FEED), SubKey(YOUTUBE_SOURCE, "UC1")), l.db.subscriptions().list().map { it.key }.toSet())
        val queue = l.db.queue().list()
        assertEquals(listOf("$FEED#g8", "$FEED#https://pod.test/2.mp4", "https://other.test/feed#g7").map { ItemKey(RSS_SOURCE, it) }, queue.map { ItemKey(it.source, it.itemId) })
        assertEquals(KindCount(0, 3, 0), imports.apply(preview).counts[ForeignKind.QUEUE])
        assertEquals(queue, l.db.queue().list())
    }
}
