package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ImportOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.isMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseFreeTube
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseNewPipeJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseNewPipeZip
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseTakeout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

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
    fun aByteOrderMarkIsIgnored() = runTest {
        assertEquals(parseTakeout(takeout).subs.map { it.creatorId }, parseTakeout("\uFEFF" + takeout).subs.map { it.creatorId })
        assertEquals(parseFreeTube(freeTube).subs.map { it.creatorId }, parseFreeTube("\uFEFF" + freeTube).subs.map { it.creatorId })
        assertEquals(3, parseFreeTube("\uFEFF" + freeTube).subs.size)
    }

    @Test
    fun newPipeZipWithoutGroups() = runTest {
        val db = File.createTempFile("fixture", ".db")
        val bytes = try {
            val c = BundledSQLiteDriver().open(db.path)
            c.execSQL("CREATE TABLE subscriptions(uid INTEGER PRIMARY KEY, service_id INTEGER, url TEXT, name TEXT, avatar_url TEXT)")
            c.execSQL("INSERT INTO subscriptions VALUES (1,0,'https://www.youtube.com/channel/UC1','One','a'),(2,0,'https://www.youtube.com/channel/UC2','Two',NULL)")
            c.close()
            ByteArrayOutputStream().also { o ->
                ZipOutputStream(o).use { z ->
                    z.putNextEntry(ZipEntry("newpipe.db"))
                    z.write(db.readBytes())
                    z.closeEntry()
                }
            }.toByteArray()
        } finally {
            db.delete()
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
        val db = File.createTempFile("fixture", ".db")
        val bytes = try {
            val c = BundledSQLiteDriver().open(db.path)
            c.execSQL("CREATE TABLE subscriptions(uid INTEGER PRIMARY KEY, service_id INTEGER, url TEXT, name TEXT, avatar_url TEXT)")
            c.execSQL("CREATE TABLE feed_group(uid INTEGER PRIMARY KEY, name TEXT, icon_id INTEGER, sort_order INTEGER)")
            c.execSQL("CREATE TABLE feed_group_subscription_join(group_id INTEGER, subscription_id INTEGER)")
            c.execSQL("INSERT INTO subscriptions VALUES (1,0,'https://www.youtube.com/channel/UC1','One','a'),(2,0,'https://www.youtube.com/channel/UC2','Two',NULL),(3,3,'https://x/y','Z',NULL)")
            c.execSQL("INSERT INTO feed_group VALUES (10,'B',0,2),(11,'A',0,1)")
            c.execSQL("INSERT INTO feed_group_subscription_join VALUES (10,1),(10,2),(11,2),(11,3)")
            c.close()
            ByteArrayOutputStream().also { o ->
                ZipOutputStream(o).use { z ->
                    z.putNextEntry(ZipEntry("newpipe.db"))
                    z.write(db.readBytes())
                    z.closeEntry()
                }
            }.toByteArray()
        } finally {
            db.delete()
        }
        val p = parseNewPipeZip(bytes)
        assertEquals(listOf("A", "B"), p.groups.map { it.first })
        assertEquals(1, p.skipped)
        val lib = testGraph()
        assertEquals(ImportResult(2, 0, 2, 1), lib.backup.importNewPipe(bytes))
        assertEquals(ImportResult(0, 2, 2, 1), lib.backup.importNewPipe(bytes))
        assertFailsWith<IllegalArgumentException> {
            parseNewPipeZip(
                ByteArrayOutputStream().also {
                    ZipOutputStream(it).use { z ->
                        z.putNextEntry(ZipEntry("x"))
                        z.closeEntry()
                    }
                }.toByteArray(),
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
        val emptyZip = ByteArrayOutputStream().also {
            ZipOutputStream(it).use { z ->
                z.putNextEntry(ZipEntry("x"))
                z.closeEntry()
            }
        }.toByteArray()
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
        val bytes = ByteArrayOutputStream().also { o ->
            ZipOutputStream(o).use { z ->
                z.putNextEntry(ZipEntry("newpipe.db"))
                z.write(ByteArray(2048))
                z.closeEntry()
            }
        }.toByteArray()
        assertFailsWith<BackupRejected> { parseNewPipeZip(bytes, 1024) }
    }
}
