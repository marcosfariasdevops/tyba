package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.size
import okio.Path

/** The format of a stored local copy, from its extension; null for a file that is not a book copy. */
internal fun formatOfCopy(file: Path): BookFormat? = BookFormat.entries.firstOrNull { file.name.endsWith("." + it.extension) }

private fun textOf(file: Path): String {
    if (file.size() > MAX_TEXT_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 20 MB")
    return decodeText(file.readBytes())
}

/** Opens [file] as a book of [format]; an EPUB keeps reading its file until the book closes, the other formats are read whole. */
internal fun openBookFile(file: Path, format: BookFormat): OpenedBook = when (format) {
    BookFormat.EPUB -> openEpubFile(file)

    BookFormat.FB2 -> {
        if (file.size() > MAX_TEXT_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 20 MB")
        val book = readFb2(file.readBytes())
        OpenedBook(book.document, { src -> book.images[src]?.let { BookImage.Bytes(it) } }, {})
    }

    BookFormat.MARKDOWN -> OpenedBook(readMarkdown(textOf(file)), { src -> BookImage.Url(src, emptyMap()) }, {})

    BookFormat.TEXT -> OpenedBook(readPlainText(textOf(file)), { null }, {})
}
