package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RoomBackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEFAULT_BACKUP_SECTIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ImportOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.KdfParams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UnlockOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sampleMihonBackup
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OpenFileTest {
    private val fast = KdfParams(iterations = 1, memoryKiB = 8, parallelism = 1)
    private val sub = Subscription(RSS_SOURCE, "http://a", "A", url = "http://a")

    private val takeout = "Channel Id,Channel Url,Canal\r\n" +
        "UC1,http://www.youtube.com/channel/UC1,One\r\n" +
        "UC2,http://www.youtube.com/channel/UC2,\"Two, \"\"the\"\" best\"\r\n" +
        "UC3,http://www.youtube.com/channel/UC3,Three\r\n\r\n"

    private fun gzip(text: String): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.encodeToByteArray()) } }.toByteArray()

    @Test
    fun aTybaBackupOpensItsRestorePreview() = runTest {
        val src = testGraph()
        src.subscriptions.importAll(listOf(sub), emptyList(), 0)
        val dest = testGraph()
        val o = dest.backup.openFile("anything.bin", src.backup.export())
        assertIs<ImportOutcome.Restore>(o)
        assertTrue(BackupSection.TITLES in o.preview.sections)
        assertEquals(emptyList(), dest.subscriptions.all().first())
    }

    @Test
    fun anEncryptedBackupIsLockedAndAWrongPasswordIsAnOutcome() = runTest {
        val lib = testGraph()
        val bytes = (lib.backup as RoomBackupRepository).export(DEFAULT_BACKUP_SECTIONS, "correct horse", fast)
        val o = lib.backup.openFile("b.json.gz", bytes)
        assertIs<ImportOutcome.Locked>(o)
        assertEquals(UnlockOutcome.WrongPassword, o.unlock("wrong pass"))
        assertIs<UnlockOutcome.Opened>(o.unlock("correct horse"))
    }

    @Test
    fun aMihonBackupOpensItsPreview() = runTest {
        assertIs<ImportOutcome.Mihon>(testGraph().backup.openFile("Library.tachibk", sampleMihonBackup()))
    }

    @Test
    fun aMihonNameWithBytesThatAreNotOneIsRejected() = runTest {
        assertIs<ImportOutcome.Rejected>(testGraph().backup.openFile("x.tachibk", "nope".encodeToByteArray()))
    }

    @Test
    fun aBrokenTybaBackupIsRejected() = runTest {
        val o = testGraph().backup.openFile("x.json.gz", gzip("{not json"))
        assertIs<ImportOutcome.Rejected>(o)
        assertTrue(o.reason.isNotBlank())
    }

    @Test
    fun subscriptionFilesAreImported() = runTest {
        val lib = testGraph()
        val t = lib.backup.openFile("Subs.CSV", takeout.encodeToByteArray())
        assertIs<ImportOutcome.Imported>(t)
        assertEquals(3, t.result.added)
        val opml = """<opml version="2.0"><body><outline type="rss" text="A" xmlUrl="https://a.com/rss"/></body></opml>"""
        val o = testGraph().backup.openFile("a.opml", opml.encodeToByteArray())
        assertIs<ImportOutcome.Imported>(o)
        assertEquals(1, o.result.added)
    }

    @Test
    fun aBrokenSubscriptionFileIsRejected() = runTest {
        val emptyZip = ByteArrayOutputStream().also {
            ZipOutputStream(it).use { z ->
                z.putNextEntry(ZipEntry("x"))
                z.closeEntry()
            }
        }.toByteArray()
        assertIs<ImportOutcome.Rejected>(testGraph().backup.openFile("np.zip", emptyZip))
    }

    @Test
    fun anUnknownFileIsUnknown() = runTest {
        assertEquals(ImportOutcome.Unknown, testGraph().backup.openFile("notes.txt", "garbage".encodeToByteArray()))
    }
}
