package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import okio.Path
import java.io.File

internal actual fun fileUri(path: Path): String = path.toFile().toURI().toString()

internal actual fun downloadPathExists(path: String): Boolean = File(path).exists()

// why: File answers 0 for a path that is not there, and the download folder is made by the first download, so its nearest parent speaks for it;
// a volume with no size at all is one the system does not tell about, while a full one has 0 left
internal actual fun freeBytesAt(path: Path): Long? = generateSequence(path.toFile().absoluteFile) { it.parentFile }.firstOrNull { it.exists() }?.takeIf { it.totalSpace > 0 }?.usableSpace
