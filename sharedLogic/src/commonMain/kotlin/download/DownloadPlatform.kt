package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import okio.Path

// why: the page URIs need the JVM's URI encoding (File.toURI), which okio does not offer

/** The `file:` URI of [path], the form File.toURI gives. */
internal expect fun fileUri(path: Path): String

// why: a backup's download path is untrusted text; okio converts it to a NIO path (which throws on a malformed one)
// and reads metadata without following links, where File.exists is false for both a malformed path and a dangling link

/** Whether the download file or folder at [path], as a backup stores it, exists, following symlinks; false for a malformed path. */
internal expect fun downloadPathExists(path: String): Boolean

/** How many bytes the app may still write on the volume that holds [path], which need not exist yet; null when the system does not say. */
internal expect fun freeBytesAt(path: Path): Long?
