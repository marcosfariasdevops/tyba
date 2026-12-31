package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.encodeUriPath
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSFileManager

internal actual fun fileUri(path: Path): String {
    val absolute = if (path.isAbsolute) path else NSFileManager.defaultManager.currentDirectoryPath.toPath() / path
    // why: File.toURI ends the URI of an existing folder with a slash
    val folder = systemFileSystem().metadataOrNull(absolute)?.isDirectory == true && !absolute.isRoot
    return "file:" + encodeUriPath(absolute.toString()) + if (folder) "/" else ""
}

internal actual fun downloadPathExists(path: String): Boolean = '\u0000' !in path && NSFileManager.defaultManager.fileExistsAtPath(path)
