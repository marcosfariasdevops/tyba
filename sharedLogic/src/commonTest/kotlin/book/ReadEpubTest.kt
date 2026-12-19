package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NAV_HEAD = """<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>Contents</title></head><body><nav epub:type="toc"><ol>"""
private const val NAV_TAIL = "</ol></nav></body></html>"

private val readEpubChapters = listOf(
    "c1.xhtml" to """<h1>One</h1><p>First <a href="c2.xhtml#x">next</a> and <a href="https://e.org/a">web</a> and <a href="mailto:a@b.c">mail</a>.</p><img src="img/a.png" alt="pic"/>""",
    "c2.xhtml" to """<h1>Two</h1><p id="x">Second chapter.</p>""",
)

private fun <T> opened(bytes: ByteArray, block: (OpenedBook) -> T): T {
    val f = tempFile("read-epub", ".epub")
    try {
        f.writeBytes(bytes)
        return openEpubFile(f).use(block)
    } finally {
        f.deleteQuietly()
    }
}

class ReadEpubTest {
    private val images = mapOf("img/a.png" to TINY_PNG)

    @Test fun chaptersFollowTheSpineWithTheirBlocks() = opened(testEpub(chapters = readEpubChapters, images = images)) { b ->
        val d = b.document
        assertEquals("A Test Book", d.title)
        assertEquals(listOf("Ann Author"), d.authors)
        assertEquals("en", d.language)
        assertEquals(listOf("OEBPS/c1.xhtml", "OEBPS/c2.xhtml"), d.chapters.map { it.href })
        assertEquals(listOf("One", "Two"), d.chapters.map { it.title })
        assertTrue(d.chapters.all { it.blocks.isNotEmpty() })
        assertEquals("Second chapter.", d.chapters[1].blocks.last().text)
    }

    @Test fun tocEntriesMapToChapterAndAnchorBlockAndDropNonSpineHrefs() {
        val nav = NAV_HEAD + """<li><a href="c1.xhtml">First</a></li><li><a href="c2.xhtml#x">Second sec</a><ol><li><a href="c2.xhtml">Deep</a></li></ol></li><li><a href="nav.xhtml">Nav</a></li><li><a href="gone.xhtml">Gone</a></li>""" + NAV_TAIL
        opened(testEpub(chapters = readEpubChapters, images = images, tocXml = nav)) { b ->
            val d = b.document
            val anchor = d.chapters[1].anchors.getValue("x")
            assertTrue(anchor > 0)
            assertEquals(listOf(TocEntry("First", 0, 0, 0), TocEntry("Second sec", 1, anchor, 0), TocEntry("Deep", 1, 0, 1)), d.toc)
            assertEquals("First", d.chapters[0].title, "the TOC title wins")
        }
    }

    @Test fun duplicateTocHrefsKeepTheFirstTitleForTheChapter() {
        val nav = NAV_HEAD + """<li><a href="c1.xhtml">First</a></li><li><a href="c1.xhtml#x">Second</a></li><li><a href="c2.xhtml">Two</a></li>""" + NAV_TAIL
        opened(testEpub(chapters = readEpubChapters, images = images, tocXml = nav)) { b ->
            assertEquals(listOf("First", "Two"), b.document.chapters.map { it.title })
            assertEquals(listOf("First", "Second", "Two"), b.document.toc.map { it.title })
        }
    }

    @Test fun anEmptyTocFallsBackToOneEntryPerChapter() = opened(testEpub(chapters = readEpubChapters, withToc = false)) { b ->
        assertEquals(listOf(0, 1), b.document.toc.map { it.chapter })
        assertEquals(listOf("One", "Two"), b.document.toc.map { it.title })
    }

    @Test fun linksAreStoredAsHrefWithFragmentOrKeptOrDropped() = opened(testEpub(chapters = readEpubChapters, images = images)) { b ->
        val runs = (b.document.chapters[0].blocks[1] as Block.Paragraph).runs
        assertEquals("OEBPS/c2.xhtml#x", runs.first { it.text == "next" }.link)
        assertEquals("https://e.org/a", runs.first { it.text == "web" }.link)
        assertTrue(runs.none { it.link?.startsWith("mailto") == true })
        assertTrue(runs.filter { it.link == null }.any { "mail" in it.text })
    }

    @Test fun anImageSrcIsResolvedAndItsBytesAreReadable() = opened(testEpub(chapters = readEpubChapters, images = images)) { b ->
        val image = b.document.chapters[0].blocks.filterIsInstance<Block.Image>().single()
        assertEquals("OEBPS/img/a.png", image.src)
        assertContentEquals(TINY_PNG, (b.image(image.src) as BookImage.Bytes).bytes)
        assertNull(b.image("OEBPS/img/none.png"))
    }

    @Test fun anImageNotInTheArchiveIsDropped() = opened(testEpub(chapters = readEpubChapters)) { b ->
        assertTrue(b.document.chapters[0].blocks.none { it is Block.Image })
    }

    @Test fun theRightToLeftFlagIsCopied() {
        opened(testEpub(rightToLeft = true)) { assertTrue(it.document.rightToLeft) }
        opened(testEpub()) { assertEquals(false, it.document.rightToLeft) }
    }
}
