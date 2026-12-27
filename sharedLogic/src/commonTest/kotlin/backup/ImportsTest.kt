package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testZipBytes
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ImportsTest {
    private val takeout = "Channel Id,Channel Url,Canal\r\n" +
        "UC1,http://www.youtube.com/channel/UC1,One\r\n" +
        "UC2,http://www.youtube.com/channel/UC2,\"Two, \"\"the\"\" best\"\r\n" +
        "UC3,http://www.youtube.com/channel/UC3,Three\r\n\r\n"

    private val freeTube = """
        {"name":"All Channels","subscriptions":[{"id":"UC1","name":"One","thumbnail":"https://t/1"},{"id":"UC2","name":"Two"},{"id":"UC3","name":"Three"}],"_id":"allChannels"}
        {"name":"Music","subscriptions":[{"id":"UC1","name":"One"},{"id":"UC2","name":"Two"}],"_id":"a"}
        {"name":"News","subscriptions":[{"id":"UC2","name":"Two"}],"_id":"b"}
    """.trimIndent()

    @Test
    fun takeout() = runTest {
        val p = parseTakeout(takeout)
        assertEquals(listOf("UC1", "UC2", "UC3"), p.subs.map { it.creatorId })
        assertEquals("Two, \"the\" best", p.subs[1].name)
        val lib = testGraph()
        assertEquals(ImportResult(3, 0, 0), lib.backup.importTakeout(takeout))
        assertEquals(ImportResult(0, 3, 0), lib.backup.importTakeout(takeout))
    }

    @Test
    fun freeTube() = runTest {
        val lib = testGraph()
        assertEquals(ImportResult(3, 0, 2), lib.backup.importFreeTube(freeTube))
        val p = parseFreeTube(freeTube)
        assertEquals(listOf("Music", "News"), p.groups.map { it.first })
        assertEquals(2, p.groups.count { SubKey(YOUTUBE_SOURCE, "UC2") in it.second })
        assertEquals("https://t/1", p.subs[0].avatar)
        val old = parseFreeTube("""{"channelId":"UC9","channelName":"Old","channelThumbnail":"x"}""")
        assertEquals("Old", old.subs.single().name)
        assertEquals(0, old.groups.size)
        assertFailsWith<IllegalArgumentException> { parseFreeTube("garbage\nmore") }
    }

    @Test
    fun freeTubeKeepsTheFirstDetailsForDuplicateChannels() {
        val text = listOf(
            """{"channelId":"UC1","channelName":"First","channelThumbnail":"first.png"}""",
            """{"channelId":"UC1","channelName":"Second","channelThumbnail":"second.png"}""",
            """{"name":"One","subscriptions":[{"id":"UC2","name":"Alpha","thumbnail":"a.png"}],"_id":"a"}""",
            """{"name":"Two","subscriptions":[{"id":"UC2","name":"Beta","thumbnail":"b.png"}],"_id":"b"}""",
        ).joinToString("\n")
        val p = parseFreeTube(text)
        assertEquals(listOf("UC1", "UC2"), p.subs.map { it.creatorId })
        assertEquals("First", p.subs[0].name)
        assertEquals("first.png", p.subs[0].avatar)
        assertEquals("Alpha", p.subs[1].name)
        assertEquals("a.png", p.subs[1].avatar)
        assertEquals(listOf("One", "Two"), p.groups.map { it.first })
        assertTrue(p.groups.all { SubKey(YOUTUBE_SOURCE, "UC2") in it.second })
    }

    @Test
    fun aByteOrderMarkIsIgnored() = runTest {
        assertEquals(parseTakeout(takeout).subs.map { it.creatorId }, parseTakeout("\uFEFF" + takeout).subs.map { it.creatorId })
        assertEquals(parseFreeTube(freeTube).subs.map { it.creatorId }, parseFreeTube("\uFEFF" + freeTube).subs.map { it.creatorId })
        assertEquals(3, parseFreeTube("\uFEFF" + freeTube).subs.size)
    }

    @Test
    fun newPipeZipWithoutGroups() = runTest {
        val db = tempFile("fixture", ".db")
        val bytes = try {
            val c = BundledSQLiteDriver().open(db.toString())
            c.execSQL("CREATE TABLE subscriptions(uid INTEGER PRIMARY KEY, service_id INTEGER, url TEXT, name TEXT, avatar_url TEXT)")
            c.execSQL("INSERT INTO subscriptions VALUES (1,0,'https://www.youtube.com/channel/UC1','One','a'),(2,0,'https://www.youtube.com/channel/UC2','Two',NULL)")
            c.close()
            testZipBytes(listOf("newpipe.db" to db.readBytes()))
        } finally {
            db.deleteQuietly()
        }
        val p = parseNewPipeZip(bytes)
        assertEquals(listOf("UC1", "UC2"), p.subs.map { it.creatorId })
        assertEquals(emptyList(), p.groups)
    }

    @Test
    fun newPipeJson() = runTest {
        val j = """{"app_version":"0.27","subscriptions":[
            {"service_id":0,"url":"https://www.youtube.com/channel/UC1","name":"One"},
            {"service_id":3,"url":"https://media.ccc.de/c/x","name":"X"},
            {"service_id":0,"url":"https://www.youtube.com/@handle","name":"H"}]}"""
        val lib = testGraph()
        assertEquals(ImportResult(1, 0, 0, 2), lib.backup.importNewPipe(j.encodeToByteArray()))
    }

    @Test
    fun newPipeZip() = runTest {
        val db = tempFile("fixture", ".db")
        val bytes = try {
            val c = BundledSQLiteDriver().open(db.toString())
            c.execSQL("CREATE TABLE subscriptions(uid INTEGER PRIMARY KEY, service_id INTEGER, url TEXT, name TEXT, avatar_url TEXT)")
            c.execSQL("CREATE TABLE feed_group(uid INTEGER PRIMARY KEY, name TEXT, icon_id INTEGER, sort_order INTEGER)")
            c.execSQL("CREATE TABLE feed_group_subscription_join(group_id INTEGER, subscription_id INTEGER)")
            c.execSQL("INSERT INTO subscriptions VALUES (1,0,'https://www.youtube.com/channel/UC1','One','a'),(2,0,'https://www.youtube.com/channel/UC2','Two',NULL),(3,3,'https://x/y','Z',NULL)")
            c.execSQL("INSERT INTO feed_group VALUES (10,'B',0,2),(11,'A',0,1)")
            c.execSQL("INSERT INTO feed_group_subscription_join VALUES (10,1),(10,2),(11,2),(11,3)")
            c.close()
            testZipBytes(listOf("newpipe.db" to db.readBytes()))
        } finally {
            db.deleteQuietly()
        }
        val p = parseNewPipeZip(bytes)
        assertEquals(listOf("A", "B"), p.groups.map { it.first })
        assertEquals(1, p.skipped)
        val lib = testGraph()
        assertEquals(ImportResult(2, 0, 2, 1), lib.backup.importNewPipe(bytes))
        assertEquals(ImportResult(0, 2, 2, 1), lib.backup.importNewPipe(bytes))
        assertFailsWith<IllegalArgumentException> {
            parseNewPipeZip(
                testZipBytes(listOf("x" to ByteArray(0))),
            )
        }
    }

    @Test
    fun mihonBackupsAreRecognisedByName() {
        assertEquals(true, isMihonBackup("Library.TACHIBK"))
        assertEquals(true, isMihonBackup("x.proto.gz"))
        assertEquals(false, isMihonBackup("x.json.gz"))
    }

    @Test
    fun importFileDispatchesByNameAndSniff() = runTest {
        fun imported(r: ImportOutcome) = (r as ImportOutcome.Imported).result
        val lib = testGraph()
        assertEquals(3, imported(lib.backup.importFile("Subs.CSV", takeout.encodeToByteArray())).added)
        assertEquals(ImportResult(0, 3, 0), imported(lib.backup.importFile("s.csv", takeout.encodeToByteArray())))
        assertEquals(ImportResult(3, 0, 2), imported(testGraph().backup.importFile("ft.db", freeTube.encodeToByteArray())))
        assertEquals(ImportResult(3, 0, 2), imported(testGraph().backup.importFile("ft.json", freeTube.encodeToByteArray())))
        val np = """{"app_version":"0.27","subscriptions":[{"service_id":0,"url":"https://www.youtube.com/channel/UC1","name":"One"}]}"""
        assertEquals(ImportResult(1, 0, 0), imported(testGraph().backup.importFile("np.json", np.encodeToByteArray())))
        val opml = """<opml version="2.0"><body><outline type="rss" text="A" xmlUrl="https://a.com/rss"/></body></opml>"""
        assertEquals(1, imported(testGraph().backup.importFile("a.opml", opml.encodeToByteArray())).added)
        assertEquals(1, imported(testGraph().backup.importFile("a.xml", opml.encodeToByteArray())).added)
        val emptyZip = testZipBytes(listOf("x" to ByteArray(0)))
        assertFailsWith<IllegalArgumentException> { lib.backup.importFile("np.zip", emptyZip) }
        assertEquals(ImportOutcome.Unknown, lib.backup.importFile("notes.txt", "garbage".encodeToByteArray()))
        assertEquals(ImportOutcome.Unknown, lib.backup.importFile("noext", ByteArray(0)))
    }

    @Test
    fun newPipeJsonSkipsEntriesWithABadServiceId() {
        val json = """{"subscriptions":[{"service_id":"x","url":"https://www.youtube.com/channel/UC9","name":"A"},{"service_id":{},"url":"https://www.youtube.com/channel/UC8","name":"B"},{"service_id":0,"url":"https://www.youtube.com/channel/UC1","name":"One"}]}"""
        val p = parseNewPipeJson(json)
        assertEquals(1, p.subs.size)
        assertEquals(2, p.skipped)
    }

    @Test
    fun newPipeZipRefusesAnOversizedDatabase() {
        val bytes = testZipBytes(listOf("newpipe.db" to ByteArray(2048)))
        assertFailsWith<BackupRejected> { parseNewPipeZip(bytes, 1024) }
    }
}
