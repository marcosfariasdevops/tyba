package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testZipBytes
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Source
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun <T> withFile(bytes: ByteArray, block: (Path) -> T): T {
    val f = tempFile("epub", ".epub")
    try {
        f.writeBytes(bytes)
        return block(f)
    } finally {
        f.deleteQuietly()
    }
}

private fun reasonOf(bytes: ByteArray): BookRejection {
    val viaBytes = assertFailsWith<BookRejected> { readEpubPackage(bytes) }.reason
    val viaFile = assertFailsWith<BookRejected> { withFile(bytes) { openEpubPackage(it) } }.reason
    assertEquals(viaBytes, viaFile)
    return viaBytes
}

private fun zipOf(vararg entries: Pair<String, String>): ByteArray = testZipBytes(entries.map { it.first to it.second.encodeToByteArray() })

class EpubPackageTest {
    @Test fun readsEpub3() {
        val nav = """<html xmlns:epub="x"><body><nav epub:type="toc"><ol>
            <li><a href="c1.xhtml">One</a><ol><li><a href="c1.xhtml#s1">Section</a></li></ol></li>
            <li><a href="c2.xhtml">Two</a></li></ol></nav></body></html>"""
        readEpubPackage(testEpub(title = "Tale", authors = listOf("A", "B"), language = "pt", tocXml = nav)).use { p ->
            assertEquals(3, p.version)
            assertEquals("Tale", p.title)
            assertEquals(listOf("A", "B"), p.authors)
            assertEquals("pt", p.language)
            assertEquals(listOf("OEBPS/c1.xhtml", "OEBPS/c2.xhtml"), p.spine)
            assertEquals(
                listOf(
                    EpubTocEntry("One", "OEBPS/c1.xhtml", 0),
                    EpubTocEntry("Section", "OEBPS/c1.xhtml#s1", 1),
                    EpubTocEntry("Two", "OEBPS/c2.xhtml", 0),
                ),
                p.toc,
            )
            assertTrue(p.has("OEBPS/c1.xhtml#s1"))
            assertTrue(p.text("OEBPS/c1.xhtml").contains("First chapter."))
            assertFalse(p.rightToLeft)
        }
    }

    @Test fun readsEpub2WithNcx() {
        readEpubPackage(testEpub(version = 2)).use { p ->
            assertEquals(2, p.version)
            assertEquals(listOf(EpubTocEntry("One", "OEBPS/c1.xhtml", 0), EpubTocEntry("Two", "OEBPS/c2.xhtml", 0)), p.toc)
        }
    }

    @Test fun nestedNcx() {
        val ncx = """<ncx><navMap><navPoint><navLabel><text>A</text></navLabel><content src="c1.xhtml"/>
            <navPoint><navLabel><text>B</text></navLabel><content src="c2.xhtml"/></navPoint></navPoint></navMap></ncx>"""
        readEpubPackage(testEpub(version = 2, tocXml = ncx)).use { p ->
            assertEquals(listOf(EpubTocEntry("A", "OEBPS/c1.xhtml", 0), EpubTocEntry("B", "OEBPS/c2.xhtml", 1)), p.toc)
        }
    }

    @Test fun noTocGivesEmptyList() {
        readEpubPackage(testEpub(withToc = false)).use { assertEquals(emptyList(), it.toc) }
        readEpubPackage(testEpub(withToc = false, version = 2)).use { assertEquals(emptyList(), it.toc) }
    }

    @Test fun findsTheCover() {
        val images = mapOf("img/a.png" to TINY_PNG, "img/b.png" to TINY_PNG)
        readEpubPackage(testEpub(images = images, cover = "img/b.png")).use { assertEquals("OEBPS/img/b.png", it.coverHref) }
        readEpubPackage(testEpub(images = images, cover = "img/b.png", version = 2)).use { assertEquals("OEBPS/img/b.png", it.coverHref) }
        readEpubPackage(testEpub(images = images)).use { assertNull(it.coverHref) }
    }

    @Test fun readsTheDirection() {
        readEpubPackage(testEpub(rightToLeft = true)).use { assertTrue(it.rightToLeft) }
    }

    @Test fun opfInTheRootAndNested() {
        readEpubPackage(testEpub(opfDir = "")).use { p ->
            assertEquals(listOf("c1.xhtml", "c2.xhtml"), p.spine)
            assertEquals("c1.xhtml", p.toc.first().href)
        }
        readEpubPackage(testEpub(opfDir = "a/b")).use { assertEquals("a/b/c1.xhtml", it.spine.first()) }
    }

    @Test fun resolvesHrefs() {
        assertEquals("OEBPS/img/a.png", resolveHref("OEBPS/text/c1.xhtml", "../img/a.png"))
        assertEquals("OEBPS/text/a b.png", resolveHref("OEBPS/text/c1.xhtml", "./a%20b.png"))
        assertEquals("OEBPS/text/c2.xhtml#top", resolveHref("OEBPS/text/c1.xhtml", "c2.xhtml#top"))
        assertEquals("OEBPS/text/c1.xhtml#x", resolveHref("OEBPS/text/c1.xhtml", "#x"))
        assertEquals("c.xhtml", resolveHref("c1.xhtml", "c.xhtml"))
        assertEquals("é.png", resolveHref("c1.xhtml", "%C3%A9.png"))
        assertNull(resolveHref("OEBPS/c1.xhtml", "http://x.com/a.png"))
        assertNull(resolveHref("OEBPS/c1.xhtml", "mailto:a@b.c"))
        assertNull(resolveHref("OEBPS/c1.xhtml", "data:image/png;base64,AA"))
        assertNull(resolveHref("OEBPS/c1.xhtml", "../../x.png"))
        assertNull(resolveHref("OEBPS/c1.xhtml", "%2E%2E/%2E%2E/x.png"))
    }

    @Test fun refusesDrm() {
        assertEquals(BookRejection.DRM, reasonOf(testEpub(drm = EpubDrm.RIGHTS)))
        assertEquals(BookRejection.DRM, reasonOf(testEpub(drm = EpubDrm.ENCRYPTED)))
    }

    @Test fun fontObfuscationAloneOpens() {
        readEpubPackage(testEpub(drm = EpubDrm.FONT_OBFUSCATION)).use { assertEquals(2, it.spine.size) }
    }

    @Test fun refusesFixedLayout() {
        assertEquals(BookRejection.FIXED_LAYOUT, reasonOf(testEpub(fixedLayout = true)))
    }

    @Test fun refusesNonEpubs() {
        assertEquals(BookRejection.NOT_EPUB, reasonOf("definitely not a zip".encodeToByteArray()))
        assertEquals(BookRejection.NOT_EPUB, reasonOf(zipOf("a.txt" to "hello")))
    }

    @Test fun refusesBrokenPackages() {
        assertEquals(BookRejection.BROKEN, reasonOf(testEpub(chapters = emptyList())))
        assertEquals(BookRejection.BROKEN, reasonOf(zipOf("mimetype" to "application/epub+zip")))
    }

    @Test fun capsResourceSize() {
        readEpubPackage(testEpub()).use { p ->
            assertEquals(BookRejection.TOO_LARGE, assertFailsWith<BookRejected> { p.bytes("OEBPS/c1.xhtml", max = 10) }.reason)
        }
        withFile(testEpub()) { f ->
            openEpubPackage(f).use { p ->
                assertEquals(BookRejection.TOO_LARGE, assertFailsWith<BookRejected> { p.bytes("OEBPS/c1.xhtml", max = 10) }.reason)
                assertEquals(BookRejection.BROKEN, assertFailsWith<BookRejected> { p.bytes("OEBPS/none.xhtml") }.reason)
            }
        }
    }

    @Test fun capsEntryCount() {
        assertEquals(BookRejection.TOO_LARGE, reasonOf(testZipBytes(List(MAX_ENTRIES + 1) { "e$it" to ByteArray(0) })))
    }

    @Test fun implicitDirectoriesDoNotCountAsEntries() {
        val bytes = zipOf(*Array(MAX_ENTRIES) { "implicit/e$it" to "" })
        withFile(bytes) { f ->
            FileZip(f).use { zip -> assertEquals(MAX_ENTRIES, zip.names.size) }
        }
    }

    @Test fun repeatedPathsCountAsSeparateEntries() {
        val bytes = zipOf(*Array(MAX_ENTRIES + 1) { "e" + it.toString().padStart(5, '0') to "" })
        // why: ZipOutputStream refuses duplicate names, so rename the last one in both headers after writing
        val last = "e$MAX_ENTRIES".encodeToByteArray()
        val duplicate = "e00000".encodeToByteArray()
        val positions = (0..bytes.size - last.size).filter { i -> last.indices.all { bytes[i + it] == last[it] } }
        assertEquals(2, positions.size)
        positions.forEach { duplicate.copyInto(bytes, it) }
        assertEquals(BookRejection.TOO_LARGE, reasonOf(bytes))
    }

    @Test fun fileAndBytesAgree() {
        val bytes = testEpub(images = mapOf("a.png" to TINY_PNG), cover = "a.png")
        readEpubPackage(bytes).use { a ->
            withFile(bytes) { f ->
                openEpubPackage(f).use { b ->
                    assertEquals(a.spine, b.spine)
                    assertEquals(a.toc, b.toc)
                    assertEquals(a.title, b.title)
                    assertEquals(a.coverHref, b.coverHref)
                    assertTrue(a.bytes("OEBPS/a.png").contentEquals(b.bytes("OEBPS/a.png")))
                }
            }
        }
    }

    @Test fun anEntryTheZipReaderRefusesIsBroken() {
        listOf(IOException("cut short"), IllegalStateException("closed"), IllegalArgumentException("byteCount < 0: -5")).forEach { refusal ->
            val zip = object : ForwardingFileSystem(systemFileSystem()) {
                override fun source(file: Path): Source = throw refusal
            }
            val said = assertFailsWith<BookRejected> { zip.readEntry("a.txt", max = 10) }
            assertEquals(BookRejection.BROKEN, said.reason)
            assertEquals(refusal, said.cause)
        }
    }

    @Test fun closeClosesTheFile() {
        withFile(testEpub()) { f ->
            val p = openEpubPackage(f)
            p.bytes("OEBPS/c1.xhtml")
            p.close()
            assertFailsWith<BookRejected> { p.bytes("OEBPS/c1.xhtml") }
        }
    }
}
