package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import okio.Path

// why: the page URIs need the JVM's URI encoding (java.io.File.toURI), which okio does not offer

/** The `file:` URI of [path], the form java.io.File.toURI gives. */
internal expect fun fileUri(path: Path): String
