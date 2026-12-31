package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

/** An EPUB held in memory, read entry by entry; [BookRejected] for a file it refuses. */
internal expect fun bytesZip(bytes: ByteArray): ZipSource
