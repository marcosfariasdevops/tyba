package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StoreTest {
    private val dir = Files.createTempDirectory("store").toFile().also { it.deleteOnExit() }
    private val host = FakeDownloadHost(dir)
    private val a = File(dir, "a").apply { mkdirs() }
    private val b = File(dir, "b").apply { mkdirs() }
    private val outside = File(dir, "elsewhere").apply { mkdirs() }

    private val lib = TestGraph(Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build())
    private fun store() = DownloadStore(lib.prefs, host)
    private fun row(path: String?, subs: List<Subtitle> = emptyList()) = DownloadEntry("s", "x", ContentType.VIDEO, "T", "u", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = path, subtitlesJson = encodeSubtitles(subs), createdAtMillis = 1)

    @Test fun managedContainment() {
        val s = store()
        assertTrue(s.managed(File(a, "f.mp4").path))
        assertFalse(s.managed("/tmp/elsewhere"))
        assertFalse(s.managed(File(a, "../elsewhere/f").path))
    }

    @Test fun deleteFilesLeavesUnmanaged() {
        val f = File(outside, "f.mp4").apply { writeText("x") }
        val sub = File(outside, "f.vtt").apply { writeText("x") }
        store().deleteFiles(row(f.path, listOf(Subtitle(sub.path, "en"))), "T", a.toOkioPath())
        assertTrue(f.exists())
        assertTrue(sub.exists())
    }

    @Test fun moveCopiesThenDeletes() {
        val f = File(a, "f.mp4").apply { writeText("video") }
        val sub = File(a, "f.en.vtt").apply { writeText("sub") }
        val old = row(f.path, listOf(Subtitle(sub.path, "en")))
        val saved = store().copyTo(old, b.toOkioPath())!!
        assertTrue(f.exists(), "the original stays until deleteOriginals")
        store().deleteOriginals(old, saved)
        assertEquals(File(b, "f.mp4").path, saved.path)
        assertEquals("video", File(b, "f.mp4").readText())
        assertEquals("sub", File(b, "f.en.vtt").readText())
        assertFalse(f.exists())
        assertFalse(sub.exists())
        assertEquals(null, store().copyTo(row(File(outside, "g").path), b.toOkioPath()))
    }

    @Test fun aFailedCopyOfASidecarTakesBackTheFileCopiedBeforeIt() {
        val f = File(a, "f.mp4").apply { writeText("video") }
        val sub = File(a, "f.en.vtt").apply { writeText("sub") }
        File(File(b, "f.en.vtt").apply { mkdirs() }, "keep").writeText("x")
        assertFails { store().copyTo(row(f.path, listOf(Subtitle(sub.path, "en"))), b.toOkioPath()) }
        assertFalse(File(b, "f.mp4").exists(), "the video copied before the sidecar failed is taken back")
        assertTrue(f.exists() && sub.exists(), "the originals are never touched")
    }

    @Test fun currentFallsBackAndFollowsChoose() = runTest {
        val s = store()
        assertEquals(a.path, s.current().path)
        s.choose(DownloadLocation(b.path, "SD"))
        assertEquals(b.path, s.current().path)
    }
}
