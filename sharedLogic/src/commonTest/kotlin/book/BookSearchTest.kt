package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BookSearchTest {
    @Test fun findsMatchesInEpubSpineOrderAndKeepsRenderedOffsets() = runTest {
        val chapters = listOf(
            "a.xhtml" to "<h1>One</h1><p>😀 A <b>Ca</b>fé here.</p>",
            "b.xhtml" to "<h1>Two</h1><p>Another CAFÉ.</p>",
        )
        val doc = readEpubPackage(testEpub(chapters = chapters)).use(::readEpub)

        val results = doc.searchBook(" café ")

        assertEquals(listOf(0, 1), results.chapters.map { it.chapter })
        val hits = results.chapters.flatMap { it.matches }
        assertEquals(listOf(BookPosition(0, 1, 5), BookPosition(1, 1, 8)), hits.map { doc.positionOf(it.offset) })
        assertEquals(listOf("Café", "CAFÉ"), hits.map { it.snippet.substring(it.matchStart, it.matchEnd) })
        assertFalse(results.hasMore)
    }

    @Test fun searchesOnlyTheRenderedHtmlEntryAndDoesNotLoadResources() = runTest {
        val html = """<p>one <a href="other.html">visible</a></p><img src="pic.png" alt="hidden">"""
        htmlBook(html, "https://example.test/", emptyMap(), "Entry", "entry") { error("Search tried to open an image") }.use { book ->
            assertEquals(1, book.document.searchBook("visible").chapters.single().matches.size)
            assertTrue(book.document.searchBook("other.html").chapters.isEmpty())
            assertTrue(book.document.searchBook("hidden").chapters.isEmpty())
            assertTrue(book.document.searchBook(" ").chapters.isEmpty())
        }
    }

    @Test fun aSnippetKeepsWholeSurrogatePairsAtItsEdges() = runTest {
        val text = "😀" + "a".repeat(39) + "🔎" + "b".repeat(39) + "😀"
        val doc = BookDocument("Book", chapters = listOf(BookChapter("c", null, listOf(Block.Preformatted(text)))))

        val hit = doc.searchBook("🔎").chapters.single().matches.single()

        assertEquals(text, hit.snippet)
        assertEquals("🔎", hit.snippet.substring(hit.matchStart, hit.matchEnd))
    }

    @Test fun boundsSnippetsAndReportsOnlyWhenResultsWereOmitted() = runTest {
        val content = "x".repeat(100) + " needle " + "y".repeat(100) + " needle"
        val doc = BookDocument("Book", chapters = listOf(BookChapter("c", null, listOf(Block.Preformatted(content)))))

        val limited = doc.searchBook("needle", maxMatches = 1)
        val hit = limited.chapters.single().matches.single()
        assertEquals(101, hit.offset)
        assertEquals("needle", hit.snippet.substring(hit.matchStart, hit.matchEnd))
        assertTrue(hit.snippet.startsWith("…") && hit.snippet.endsWith("…"))
        assertTrue(limited.hasMore)
        assertFalse(doc.searchBook("needle", maxMatches = 2).hasMore)
    }
}
