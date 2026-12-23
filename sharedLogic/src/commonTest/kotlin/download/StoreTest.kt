package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StoreTest {
    private val dir = tempDirectory("store")
    private val host = fakeHost(dir)
    private val a = testFile(dir, "a").apply { mkdirs() }
    private val b = testFile(dir, "b").apply { mkdirs() }
    private val outside = testFile(dir, "elsewhere").apply { mkdirs() }

    private val lib = TestGraph(Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build())
    private fun store() = DownloadStore(lib.prefs, host)
    private fun row(path: String?, subs: List<Subtitle> = emptyList()) = DownloadEntry("s", "x", ContentType.VIDEO, "T", "u", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = path, subtitlesJson = encodeSubtitles(subs), createdAtMillis = 1)

    @Test fun theFreeSpaceOfAFolderNotMadeYetIsItsParents() {
        assertTrue(assertNotNull(freeBytesAt(testFile(a, "later/downloads"))) > 0)
    }

    @Test fun managedContainment() {
        val s = store()
        assertTrue(s.managed(testFile(a, "f.mp4").path))
        assertFalse(s.managed("/tmp/elsewhere"))
        assertFalse(s.managed(testFile(a, "../elsewhere/f").path))
    }

    @Test fun deleteFilesLeavesUnmanaged() {
        val f = testFile(outside, "f.mp4").apply { writeText("x") }
        val sub = testFile(outside, "f.vtt").apply { writeText("x") }
        store().deleteFiles(row(f.path, listOf(Subtitle(sub.path, "en"))), "T", a.toOkioPath())
        assertTrue(f.exists())
        assertTrue(sub.exists())
    }

    @Test fun moveCopiesThenDeletes() {
        val f = testFile(a, "f.mp4").apply { writeText("video") }
        val sub = testFile(a, "f.en.vtt").apply { writeText("sub") }
        val old = row(f.path, listOf(Subtitle(sub.path, "en")))
        val saved = store().copyTo(old, b.toOkioPath())!!
        assertTrue(f.exists(), "the original stays until deleteOriginals")
        store().deleteOriginals(old, saved)
        assertEquals(testFile(b, "f.mp4").path, saved.path)
        assertEquals("video", testFile(b, "f.mp4").readText())
        assertEquals("sub", testFile(b, "f.en.vtt").readText())
        assertFalse(f.exists())
        assertFalse(sub.exists())
        assertEquals(null, store().copyTo(row(testFile(outside, "g").path), b.toOkioPath()))
    }

    @Test fun aFailedCopyOfASidecarTakesBackTheFileCopiedBeforeIt() {
        val f = testFile(a, "f.mp4").apply { writeText("video") }
        val sub = testFile(a, "f.en.vtt").apply { writeText("sub") }
        testFile(testFile(b, "f.en.vtt").apply { mkdirs() }, "keep").writeText("x")
        assertFails { store().copyTo(row(f.path, listOf(Subtitle(sub.path, "en"))), b.toOkioPath()) }
        assertFalse(testFile(b, "f.mp4").exists(), "the video copied before the sidecar failed is taken back")
        assertTrue(f.exists() && sub.exists(), "the originals are never touched")
    }

    @Test fun currentFallsBackAndFollowsChoose() = runTest {
        val s = store()
        assertEquals(a.path, s.current().path)
        s.choose(DownloadLocation(b.path, "SD"))
        assertEquals(b.path, s.current().path)
    }
}
