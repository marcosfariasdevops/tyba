package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openEpubFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openEpubPackage
import okio.Path

internal actual fun fileUri(path: Path): String = path.toFile().toURI().toString()

internal actual fun openEpubAt(path: Path): OpenedBook = openEpubFile(path.toFile())

internal actual fun checkEpubAt(path: Path) {
    openEpubPackage(path.toFile()).use { }
}
