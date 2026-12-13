package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.fileUriPath
import java.io.File

/** Thrown for an image URL the app does not load. It extends [IllegalStateException] so the thumbnail ladder treats it as permanent and moves on. */
internal class BlockedImageUrl(data: String) : IllegalStateException("image URL not allowed: $data")

/**
 * Whether the image loader may load [data]: http(s) URLs, and local files only under one of [roots].
 * Data the app made itself (bytes, null, resources, bitmaps) is not a URL and passes.
 */
internal fun imageAllowed(data: Any?, roots: List<File>): Boolean = when (data) {
    is String -> urlAllowed(data, roots)
    is coil3.Uri -> urlAllowed(data.toString(), roots)
    is File -> under(data, roots)
    is okio.Path -> under(data.toFile(), roots)
    else -> true
}

private fun urlAllowed(s: String, roots: List<File>): Boolean {
    val scheme = s.substringBefore(':', "").takeIf { ':' in s }?.lowercase()
    // why: a Windows drive path ("C:\x", "C:/x") looks like the scheme "c"
    val drive = scheme?.length == 1 && s.getOrNull(2).let { it == '\\' || it == '/' }
    return when {
        scheme == "http" || scheme == "https" -> true
        scheme == "file" -> runCatching { File(fileUriPath(s)) }.getOrNull()?.let { under(it, roots) } ?: false
        scheme == null || drive -> (s.startsWith("/") || drive) && under(File(s), roots)
        else -> false
    }
}

// why: canonical paths stop ".." and symlink escapes, as in DownloadStore.managed
private fun under(f: File, roots: List<File>): Boolean = runCatching { f.canonicalFile.toPath().let { p -> roots.any { p.startsWith(it.canonicalFile.toPath()) } } }.getOrDefault(false)
