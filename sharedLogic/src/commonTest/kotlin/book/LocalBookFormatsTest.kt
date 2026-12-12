package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FB2 = """<?xml version="1.0" encoding="utf-8"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0"><description><title-info><book-title>Fb Book</book-title></title-info></description><body><section><title><p>One</p></title><p>Text.</p></section></body></FictionBook>"""

class LocalBookFormatsTest {
    private fun stream(text: String) = ByteArrayInputStream(text.encodeToByteArray())

    @Test fun eachFormatKeepsItsExtensionAndReads() = runBlocking {
        val lib = testLibrary()
        val fb = lib.importLocalBook(stream(FB2))
        val md = lib.importLocalBook(stream("# Md Book\n\nText."))
        val txt = lib.importLocalBook(stream("Txt Book\n\nText."))
        assertEquals(listOf("Fb Book", "Md Book", "Txt Book"), listOf(fb.title, md.title, txt.title))
        assertEquals(setOf(fb.hash + ".fb2", md.hash + ".md", txt.hash + ".txt"), lib.booksDir.list()!!.toSet())
        for (b in listOf(fb, md, txt)) {
            assertTrue(lib.hasLocalCopy(b.hash))
            assertEquals(b.title, lib.openBook(LOCAL_SOURCE, b.hash).use { it.document.title })
            assertEquals(b.title, lib.db.tracked().get(LOCAL_SOURCE, b.hash)?.title)
        }
    }

    @Test fun theFileNameDecidesMarkdownOverText() = runBlocking {
        val lib = testLibrary()
        val r = lib.importLocalBook(stream("Plain words."), fileName = "notes.md")
        assertTrue(lib.booksDir.list()!!.single().endsWith(".md"))
        assertEquals("Plain words.", r.title)
    }

    @Test fun importingTheSameTextTwiceKeepsOneCopy() = runBlocking {
        val lib = testLibrary()
        lib.importLocalBook(stream("Same."))
        assertTrue(lib.importLocalBook(stream("Same.")).alreadyThere)
        assertEquals(1, lib.booksDir.list()!!.size)
    }

    @Test fun legacyEightBitTextStillReads() = runBlocking {
        val lib = testLibrary()
        val r = lib.importLocalBook(ByteArrayInputStream(("caf" + Char(0xE9) + "\n\nok").toByteArray(Charsets.ISO_8859_1)))
        assertEquals("caf" + Char(0xE9), r.title)
    }

    @Test fun seriesPageReadsAnyFormat() = runBlocking {
        val lib = testLibrary()
        val hash = lib.importLocalBook(stream(FB2)).hash
        assertEquals("Fb Book", lib.localBookSeries(hash).title)
        assertEquals(1, lib.localBookSeries(hash).sections.size)
    }

    @Test fun brokenFb2AndBinaryAreRefusedLeavingNothing() = runBlocking {
        val lib = testLibrary()
        assertFailsWith<BookRejected> { lib.importLocalBook(stream("<FictionBook><description/></FictionBook>")) }
        assertFailsWith<BookRejected> { lib.importLocalBook(ByteArrayInputStream("%PDF".encodeToByteArray() + byteArrayOf(0, 0))) }
        assertEquals(0, lib.booksDir.list()!!.size)
        assertTrue(lib.db.tracked().list().isEmpty())
    }

    @Test fun pruneHandlesEveryExtensionAndSkipsOtherNames() = runBlocking {
        val lib = testLibrary()
        val kept = lib.importLocalBook(stream("# Kept\n\nx")).hash
        val orphan = lib.importLocalBook(stream(FB2)).hash
        val orphanText = lib.importLocalBook(stream("Orphan text")).hash
        lib.db.tracked().delete(LOCAL_SOURCE, orphan)
        lib.db.tracked().delete(LOCAL_SOURCE, orphanText)
        val unrelated = File(lib.booksDir, "notes.txt").apply { writeText("x") }
        lib.pruneLocalBooks()
        assertTrue(lib.hasLocalCopy(kept))
        assertFalse(lib.hasLocalCopy(orphan))
        assertFalse(lib.hasLocalCopy(orphanText))
        assertTrue(unrelated.isFile)
    }
}
