package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import okio.Path

// why: the page URIs need the JVM, and book/Epub.kt and book/Load.kt still take java.io.File; the #719 slice "books-crash-diagnostics" moves them to okio.Path and then removes openEpubAt and checkEpubAt

/** The `file:` URI of [path], the form java.io.File.toURI gives. */
internal expect fun fileUri(path: Path): String

/** Opens the EPUB at [path] as a book; the book closes the file. Throws BookRejected for a file it refuses. */
internal expect fun openEpubAt(path: Path): OpenedBook

/** Opens the EPUB at [path] to check it is one and closes it again. Throws BookRejected for a file it refuses. */
internal expect fun checkEpubAt(path: Path)
