package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import java.io.File

/** The format of a stored local copy, from its extension; null for a file that is not a book copy. */
internal fun formatOfCopy(file: File): BookFormat? = BookFormat.entries.firstOrNull { file.name.endsWith("." + it.extension) }

private fun textOf(file: File): String {
    if (file.length() > MAX_TEXT_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 20 MB")
    return decodeText(file.readBytes())
}

/** Opens [file] as a book of [format]; an EPUB keeps its file open until the book closes, the other formats are read whole. */
internal fun openBookFile(file: File, format: BookFormat): OpenedBook = when (format) {
    BookFormat.EPUB -> openEpubFile(file)

    BookFormat.FB2 -> {
        if (file.length() > MAX_TEXT_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 20 MB")
        val book = readFb2(file.readBytes())
        OpenedBook(book.document, { src -> book.images[src]?.let { BookImage.Bytes(it) } }, {})
    }

    BookFormat.MARKDOWN -> OpenedBook(readMarkdown(textOf(file)), { src -> BookImage.Url(src, emptyMap()) }, {})

    BookFormat.TEXT -> OpenedBook(readPlainText(textOf(file)), { null }, {})
}
