package io.gitlab.marcosfariasdev.tyba.sharedlogic.reader

import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import okio.IOException

/** The extension of a comic that is one zip file of page images. */
internal const val COMIC_ARCHIVE: String = "cbz"

/** Why a comic file was refused. */
public enum class ComicRejection { TOO_LARGE, BROKEN, EMPTY }

/** A comic file the app does not open: anyone may have made it, so it is held to [ComicLimits]. */
public class ComicRejected(public val reason: ComicRejection, message: String, cause: Throwable? = null) : IOException(message, cause)

/** A chapter's pages, which may be read until it is closed. */
public class OpenedChapter(public val pages: Pages, private val onClose: () -> Unit = {}) : AutoCloseable {
    override fun close(): Unit = onClose()
}
