package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import okio.IOException
import okio.Path
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { z ->
        entries.forEach { (name, text) ->
            z.putNextEntry(ZipEntry(name))
            z.write(text.encodeToByteArray())
            z.closeEntry()
        }
    }
    return out.toByteArray()
}

class DownloadFilesTest {
    private val root: Path = Files.createTempDirectory("dlfiles").toFile().also { it.deleteOnExit() }.toOkioPath()

    @Test fun writeBytesReplacesAndLastModifiedIsZeroWhenMissing() {
        val p = root / "w.bin"
        p.writeBytes(byteArrayOf(1, 2, 3))
        p.writeBytes(byteArrayOf(4))
        assertEquals(listOf<Byte>(4), p.readBytes().toList())
        assertTrue(p.lastModifiedMillis() > 0L)
        assertEquals(0L, (root / "gone").lastModifiedMillis())
    }

    @Test fun openZipListsTheEntriesAndRefusesAPlainFile() {
        val p = root / "z.zip"
        p.writeBytes(zipOf("a/b.txt" to "hi"))
        val zip = p.openZip()
        assertEquals("hi", zip.read("/a/b.txt".toPath()) { readUtf8() })
        val plain = root / "plain.txt"
        plain.writeText("not a zip")
        assertFailsWith<IOException> { plain.openZip() }
    }

    @Test fun missingPathsReadAsAbsent() {
        val p = root / "none"
        assertFalse(p.exists())
        assertFalse(p.isFile())
        assertFalse(p.isDirectory())
        assertEquals(0L, p.size())
        assertTrue(p.children().isEmpty())
        assertFalse(p.deleteQuietly())
        assertTrue(p.deleteTree())
    }

    @Test fun mkdirsOnAPlainFileReturnsFalseAndKeepsTheFile() {
        val p = root / "plain"
        p.writeText("x")
        assertFalse(p.mkdirs())
        assertFalse((p / "child").mkdirs())
        assertEquals("x", p.readText())
        assertTrue((root / "new" / "dir").mkdirs())
        assertTrue((root / "new" / "dir").mkdirs())
    }

    @Test fun readsBytesAndListsNothingUnderAFile() {
        val p = root / "b.bin"
        p.writeText("ab")
        assertEquals(listOf<Byte>(97, 98), p.readBytes().toList())
        assertTrue(p.children().isEmpty())
        assertEquals(0L, root.size().coerceAtMost(0L))
    }

    @Test fun writesReadsAndSizesAFile() {
        val p = root / "f.txt"
        p.writeText("héllo")
        assertEquals("héllo", p.readText())
        assertEquals(6L, p.size())
        assertTrue(p.isFile())
        assertTrue(p.deleteQuietly())
        assertFalse(p.exists())
    }

    @Test fun deleteQuietlyKeepsAFullFolderAndDeleteTreeTakesIt() {
        val dir = root / "d"
        (dir / "sub").mkdirs()
        (dir / "sub" / "x").writeText("x")
        assertFalse(dir.deleteQuietly())
        assertTrue(dir.exists())
        assertTrue(dir.deleteTree())
        assertFalse(dir.exists())
    }

    @Test fun renameOverReplacesTheTargetAndReportsFailure() {
        val from = root / "from"
        val to = root / "to"
        from.writeText("new")
        to.writeText("old")
        assertTrue(from.renameOver(to))
        assertEquals("new", to.readText())
        assertFalse(from.renameOver(root / "gone" / "x"))
    }

    @Test fun copyTreeCopiesFoldersAndOverwrites() {
        val src = root / "src"
        (src / "a").mkdirs()
        (src / "a" / "f").writeText("1")
        (src / "g").writeText("2")
        val dst = root / "dst"
        (dst).mkdirs()
        (dst / "g").writeText("old")
        src.copyTreeTo(dst)
        assertEquals("1", (dst / "a" / "f").readText())
        assertEquals("2", (dst / "g").readText())
        assertEquals(listOf("a", "g"), dst.children().map { it.name }.sorted())
    }

    @Test fun copyFileCreatesTheFoldersAbove() {
        val src = root / "one"
        src.writeText("x")
        src.copyFileTo(root / "deep" / "er" / "two")
        assertEquals("x", (root / "deep" / "er" / "two").readText())
    }

    @Test fun canonicalKeepsAMissingTailAndResolvesDotDot() {
        (root / "real").mkdirs()
        val p = (root.toString() + "/real/../real/missing/file").toPath()
        assertEquals(root.toFile().canonicalFile.toOkioPath() / "real" / "missing" / "file", p.canonical())
    }

    @Test fun canonicalOfAMissingRelativeNameIsItself() {
        val name = "tyba-missing-relative-name".toPath()
        assertEquals(name.name, name.canonical().name)
    }

    @Test fun isUnderIncludesTheBaseItself() {
        val base = root / "base"
        assertTrue(base.isUnder(base))
        assertTrue((base / "a" / "b").isUnder(base))
        assertFalse((root / "base2").isUnder(base))
    }

    @Test fun plainChildRefusesNamesThatAreNotOneFileName() {
        assertEquals(root / "ok.mp3", root.plainChild("ok.mp3"))
        assertNull(root.plainChild(""))
        assertNull(root.plainChild("a/b"))
        assertNull(root.plainChild("/abs"))
    }
}
