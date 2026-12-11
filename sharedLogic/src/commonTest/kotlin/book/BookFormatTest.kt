package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BookFormatTest {
    private fun detect(text: String, name: String? = null) = detectBookFormat(text.encodeToByteArray(), name)

    @Test fun extensionsAreTheStoredOnes() {
        assertEquals(listOf("epub", "fb2", "md", "txt"), BookFormat.entries.map { it.extension })
    }

    @Test fun aZipIsAnEpub() {
        assertEquals(BookFormat.EPUB, detectBookFormat(testEpub()))
    }

    @Test fun aFictionBookDocumentIsFb2WhateverTheName() {
        val xml = """<?xml version="1.0" encoding="utf-8"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0"></FictionBook>"""
        assertEquals(BookFormat.FB2, detect(xml, "book.txt"))
        assertEquals(BookFormat.FB2, detect(Char(0xFEFF) + "\n  " + xml))
        assertEquals(BookFormat.FB2, detect("<FictionBook></FictionBook>"))
    }

    @Test fun headingsAndFencesLookLikeMarkdown() {
        assertEquals(BookFormat.MARKDOWN, detect("# Title\n\nText"))
        assertEquals(BookFormat.MARKDOWN, detect("Intro\n\n```\ncode\n```\n"))
        assertEquals(BookFormat.TEXT, detect("Plain words.\n\nMore words."))
        assertEquals(BookFormat.TEXT, detect("#hashtag not a heading"))
    }

    @Test fun theFileNameBreaksTheTieBetweenTextAndMarkdown() {
        assertEquals(BookFormat.MARKDOWN, detect("Plain words.", "notes.MD"))
        assertEquals(BookFormat.MARKDOWN, detect("Plain words.", "notes.markdown"))
        assertEquals(BookFormat.TEXT, detect("# Not a heading here", "notes.txt"))
    }

    @Test fun mostlyControlBytesAreRefusedEvenWithoutNul() {
        val noise = ByteArray(200) { if (it % 5 == 0) 1 else 'a'.code.toByte() }
        assertEquals(BookRejection.NOT_EPUB, assertFailsWith<BookRejected> { detectBookFormat(noise) }.reason)
        assertEquals(BookFormat.TEXT, detectBookFormat(("tab\there\r\nline" + Char(12) + "feed").encodeToByteArray()))
    }

    @Test fun binaryDataIsRefused() {
        val pdf = "%PDF-1.4\n".encodeToByteArray() + byteArrayOf(0, 1, 2, 0)
        assertEquals(BookRejection.NOT_EPUB, assertFailsWith<BookRejected> { detectBookFormat(pdf) }.reason)
    }
}
