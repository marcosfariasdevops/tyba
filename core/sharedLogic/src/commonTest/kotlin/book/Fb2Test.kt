package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private val PIC = byteArrayOf(1, 2, 3, 4)

/** Where windows-1251 has the letters from А to я, in the order of Unicode. */
private const val WINDOWS_1251_CYRILLIC = 0xC0

private fun fb2(body: String = FB2_BODY, encoding: String = "utf-8", title: String = "The Book") = """<?xml version="1.0" encoding="$encoding"?>
<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
<description><title-info><genre>prose</genre><author><first-name>Ann</first-name><middle-name>B.</middle-name><last-name>Author</last-name></author>
<book-title>$title</book-title><annotation><p>About it.</p></annotation><lang>en</lang></title-info></description>
$body
<binary id="pic" content-type="image/png">AQIDBA==</binary>
</FictionBook>"""

private const val FB2_BODY = """<body><title><p>The Book</p></title>
<section id="s1"><title><p>One</p></title><p>First <emphasis>words</emphasis> and <strong>bold</strong> with note<a l:href="#n1" type="note">[1]</a>.</p><empty-line/><p>Second.</p>
<section><title><p>Nested</p></title><p>Deep.</p></section></section>
<section><title><p>Two</p></title><p>Link <a l:href="https://e.org/x">web</a>.</p><image l:href="#pic"/>
<poem><stanza><v>line a</v><v>line b</v></stanza></poem></section></body>
<body name="notes"><section id="n1"><title><p>1</p></title><p>The note.</p></section></body>"""

class Fb2Test {
    private val book = readFb2(fb2().encodeToByteArray())
    private val doc = book.document

    @Test fun readsTheDescription() {
        assertEquals("The Book", doc.title)
        assertEquals(listOf("Ann B. Author"), doc.authors)
        assertEquals("en", doc.language)
        assertEquals("About it.", doc.description)
    }

    @Test fun eachTopLevelSectionAndTheNotesBodyAreChapters() {
        assertEquals(listOf("One", "Two", null), doc.chapters.map { it.title })
    }

    @Test fun marksAndNestedHeadingsSurvive() {
        val ch = doc.chapters[0]
        val runs = ch.blocks.filterIsInstance<Block.Paragraph>().flatMap { it.runs }
        assertTrue(runs.any { it.text == "words" && TextMark.ITALIC in it.marks })
        assertTrue(runs.any { it.text == "bold" && TextMark.BOLD in it.marks })
        val nested = ch.blocks.filterIsInstance<Block.Heading>().single { it.text == "Nested" }
        assertEquals(2, nested.level)
    }

    @Test fun emptyLinesMakeNoBlocks() {
        assertTrue(doc.chapters.flatMap { it.blocks }.filter { it !is Block.Image && it !is Block.Rule }.all { it.text.isNotBlank() })
    }

    @Test fun tocPointsAtTheHeadings() {
        assertEquals(listOf("One", "Nested", "Two"), doc.toc.map { it.title })
        assertEquals(listOf(0, 1, 0), doc.toc.map { it.depth })
        val nested = doc.toc[1]
        assertEquals("Nested", doc.chapters[nested.chapter].blocks[nested.block].text)
    }

    @Test fun noteLinksLandOnTheNote() {
        val link = doc.chapters[0].blocks.filterIsInstance<Block.Paragraph>().flatMap { it.runs }.single { it.text == "[1]" }.link!!
        val notes = doc.chapters.last()
        assertEquals(notes.href + "#n1", link)
        assertEquals(0, notes.anchors["n1"])
    }

    @Test fun duplicateIdsKeepTheFirstChapterMapping() {
        val body = """<body>
<section id="dup"><title><p>One</p></title><p id="same">First <a l:href="#same">to same</a>.</p></section>
<section id="dup"><title><p>Two</p></title><p id="same">Second <a l:href="#dup">to dup</a> and <a l:href="#same">to same again</a>.</p></section>
</body>"""
        val d = readFb2(fb2(body = body).encodeToByteArray()).document
        fun links(chapter: Int) = d.chapters[chapter].blocks.filterIsInstance<Block.Paragraph>().flatMap { it.runs }.mapNotNull { it.link }
        assertEquals("c0#same", links(0).single())
        assertEquals(listOf("c0#dup", "c0#same"), links(1))
    }

    @Test fun webLinksStayAndPoemLinesAreKept() {
        val ch = doc.chapters[1]
        assertTrue(ch.blocks.filterIsInstance<Block.Paragraph>().flatMap { it.runs }.any { it.link == "https://e.org/x" })
        assertTrue(ch.blocks.any { "line a" in it.text && "line b" in it.text })
    }

    @Test fun imagesComeFromTheBinaries() {
        val image = doc.chapters[1].blocks.filterIsInstance<Block.Image>().single()
        assertContentEquals(PIC, book.images.getValue(image.src))
    }

    @Test fun theDeclaredEncodingDecodesTheText() {
        val bytes = fb2(encoding = "windows-1251", title = "Книга").map { if (it in 'А'..'я') (it - 'А' + WINDOWS_1251_CYRILLIC).toByte() else it.code.toByte() }.toByteArray()
        assertEquals("Книга", readFb2(bytes).document.title)
    }

    @Test fun aBodyWithoutSectionsIsOneChapter() {
        val one = readFb2(fb2(body = "<body><p>Just text.</p></body>").encodeToByteArray()).document
        assertEquals(1, one.chapters.size)
        assertEquals("Just text.", one.chapters[0].blocks.single().text)
    }

    @Test fun utf16WithAByteOrderMarkIsDecoded() {
        val xml = fb2(encoding = "utf-16", title = "Book16")
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + xml.flatMap { listOf(it.code.toByte(), (it.code shr 8).toByte()) }
        assertEquals("Book16", readFb2(bytes).document.title)
        val be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + xml.flatMap { listOf((it.code shr 8).toByte(), it.code.toByte()) }
        assertEquals("Book16", readFb2(be).document.title)
    }

    @Test fun untitledSectionsStillGetATableOfContents() {
        val body = "<body><section><p>Alpha text</p></section><section><p>Beta</p></section></body>"
        val d = readFb2(fb2(body = body).encodeToByteArray()).document
        assertEquals(listOf("Alpha text", "Beta"), d.toc.map { it.title })
        assertEquals(listOf(0, 1), d.toc.map { it.chapter })
    }

    @Test fun anythingElseIsRejected() {
        assertEquals(BookRejection.BROKEN, assertFailsWith<BookRejected> { readFb2("<html><body>x</body></html>".encodeToByteArray()) }.reason)
        assertEquals(BookRejection.BROKEN, assertFailsWith<BookRejected> { readFb2(byteArrayOf()) }.reason)
        assertEquals(BookRejection.BROKEN, assertFailsWith<BookRejected> { readFb2("<FictionBook><description/></FictionBook>".encodeToByteArray()) }.reason)
    }

    @Test fun deeplyNestedElementsAreRejectedAsBroken() {
        val depth = 5_000
        val body = buildString {
            append("<body>")
            repeat(depth) { append("<section>") }
            append("<p>Deep.</p>")
            repeat(depth) { append("</section>") }
            append("</body>")
        }
        val rejected = assertFailsWith<BookRejected> { readFb2(fb2(body = body).encodeToByteArray()) }
        assertEquals(BookRejection.BROKEN, rejected.reason)
    }
}
