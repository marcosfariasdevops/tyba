package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import okio.Path
import java.util.zip.ZipFile

// why: Okio lists a tree of unique paths and adds implicit directories, while the limit counts records as written in the central directory
internal actual fun fileZipEntryCount(path: Path): Int = ZipFile(path.toFile()).use { it.size() }
