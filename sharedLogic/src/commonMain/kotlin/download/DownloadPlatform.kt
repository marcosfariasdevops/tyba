package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import okio.Path

// why: the book code (#719, still on java.io.File) and the page URIs need the JVM; these three are all the downloader takes from it

/** The `file:` URI of [path], the form java.io.File.toURI gives. */
internal expect fun fileUri(path: Path): String

/** Opens the EPUB at [path] as a book; the book closes the file. Throws BookRejected for a file it refuses. */
internal expect fun openEpubAt(path: Path): OpenedBook

/** Opens the EPUB at [path] to check it is one and closes it again. Throws BookRejected for a file it refuses. */
internal expect fun checkEpubAt(path: Path)
