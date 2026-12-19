package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

/**
 * Runs [block] with a parser stack-overflow boundary (docs/reader.md): an XML tree deep enough to exhaust the stack is a refused book, not a crash.
 */
internal expect fun readFb2Protected(block: () -> Fb2Book): Fb2Book
