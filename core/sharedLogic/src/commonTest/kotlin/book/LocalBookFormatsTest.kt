package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FB2 = """<?xml version="1.0" encoding="utf-8"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0"><description><title-info><book-title>Fb Book</book-title></title-info></description><body><section><title><p>One</p></title><p>Text.</p></section></body></FictionBook>"""

class LocalBookFormatsTest {
    private fun stream(text: String) = Buffer().writeUtf8(text)

    @Test fun eachFormatKeepsItsExtensionAndReads() = runBlocking {
        val lib = testGraph()
        val fb = lib.localBooks.importBook(stream(FB2))
        val md = lib.localBooks.importBook(stream("# Md Book\n\nText."))
        val txt = lib.localBooks.importBook(stream("Txt Book\n\nText."))
        assertEquals(listOf("Fb Book", "Md Book", "Txt Book"), listOf(fb.title, md.title, txt.title))
        assertEquals(setOf(fb.hash + ".fb2", md.hash + ".md", txt.hash + ".txt"), lib.booksDir.children().map { it.name }.toSet())
        for (b in listOf(fb, md, txt)) {
            assertTrue(lib.localBooks.hasCopy(b.hash))
            assertEquals(b.title, lib.localBooks.open(LOCAL_SOURCE, b.hash).use { it.document.title })
            assertEquals(b.title, lib.db.tracked().get(LOCAL_SOURCE, b.hash)?.title)
        }
    }

    @Test fun theFileNameDecidesMarkdownOverText() = runBlocking {
        val lib = testGraph()
        val r = lib.localBooks.importBook(stream("Plain words."), fileName = "notes.md")
        assertTrue(lib.booksDir.children().single().name.endsWith(".md"))
        assertEquals("Plain words.", r.title)
    }

    @Test fun importingTheSameTextTwiceKeepsOneCopy() = runBlocking {
        val lib = testGraph()
        lib.localBooks.importBook(stream("Same."))
        assertTrue(lib.localBooks.importBook(stream("Same.")).alreadyThere)
        assertEquals(1, lib.booksDir.children().size)
    }

    @Test fun legacyEightBitTextStillReads() = runBlocking {
        val lib = testGraph()
        val r = lib.localBooks.importBook(Buffer().write(("caf" + Char(0xE9) + "\n\nok").map { it.code.toByte() }.toByteArray()))
        assertEquals("caf" + Char(0xE9), r.title)
    }

    @Test fun seriesPageReadsAnyFormat() = runBlocking {
        val lib = testGraph()
        val hash = lib.localBooks.importBook(stream(FB2)).hash
        val series = lib.localBooks.work(hash).series
        assertEquals("Fb Book", series.title)
        assertEquals(1, series.sections.size)
    }

    @Test fun brokenFb2AndBinaryAreRefusedLeavingNothing() = runBlocking {
        val lib = testGraph()
        assertFailsWith<BookRejected> { lib.localBooks.importBook(stream("<FictionBook><description/></FictionBook>")) }
        assertFailsWith<BookRejected> { lib.localBooks.importBook(Buffer().write("%PDF".encodeToByteArray() + byteArrayOf(0, 0))) }
        assertEquals(0, lib.booksDir.children().size)
        assertTrue(lib.db.tracked().list().isEmpty())
    }

    @Test fun pruneHandlesEveryExtensionAndSkipsOtherNames() = runBlocking {
        val lib = testGraph()
        val kept = lib.localBooks.importBook(stream("# Kept\n\nx")).hash
        val orphan = lib.localBooks.importBook(stream(FB2)).hash
        val orphanText = lib.localBooks.importBook(stream("Orphan text")).hash
        lib.db.tracked().delete(LOCAL_SOURCE, orphan)
        lib.db.tracked().delete(LOCAL_SOURCE, orphanText)
        val unrelated = (lib.booksDir / "notes.txt").also { it.writeText("x") }
        lib.localBooks.prune()
        assertTrue(lib.localBooks.hasCopy(kept))
        assertFalse(lib.localBooks.hasCopy(orphan))
        assertFalse(lib.localBooks.hasCopy(orphanText))
        assertTrue(unrelated.isFile())
    }
}
