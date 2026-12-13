package io.gitlab.marcosfariasdev.tyba.sharedui

import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import java.net.URI

/** Thrown for an image URL the app does not load. It extends [IllegalStateException] so the thumbnail ladder treats it as permanent and moves on. */
internal class BlockedImageUrl(data: String) : IllegalStateException("image URL not allowed: $data")

/**
 * Whether the image loader may load [data]: http(s) URLs, and local files only under one of [roots].
 * Data the app made itself (bytes, null, resources, bitmaps) is not a URL and passes.
 */
internal fun imageAllowed(data: Any?, roots: List<Path>): Boolean = when (data) {
    is String -> urlAllowed(data, roots)
    is coil3.Uri -> urlAllowed(data.toString(), roots)
    is Path -> under(data, roots)
    else -> true
}

private fun urlAllowed(s: String, roots: List<Path>): Boolean {
    val scheme = s.substringBefore(':', "").takeIf { ':' in s }?.lowercase()
    // why: a Windows drive path ("C:\x", "C:/x") looks like the scheme "c"
    val drive = scheme?.length == 1 && s.getOrNull(2).let { it == '\\' || it == '/' }
    return when {
        scheme == "http" || scheme == "https" -> true
        scheme == "file" -> runCatching { fileUriPath(s) }.getOrNull()?.let { under(it, roots) } ?: false
        scheme == null || drive -> (s.startsWith("/") || drive) && under(s.toPath(), roots)
        else -> false
    }
}

// why: a file: URI names a local file only when it is a plain absolute one, as File(URI) requires
private fun fileUriPath(s: String): Path {
    val uri = URI(s)
    require(!uri.isOpaque && uri.rawAuthority == null && uri.rawQuery == null && uri.rawFragment == null && uri.path.startsWith("/")) { "not a file URI" }
    return uri.path.toPath()
}

// why: canonical paths stop ".." and symlink escapes, as in DownloadStore.managed
private fun under(f: Path, roots: List<Path>): Boolean = runCatching {
    val p = canonical(f).segmentsOnRoot()
    roots.any { r -> canonical(r).segmentsOnRoot().let { (root, segments) -> p.first == root && p.second.take(segments.size) == segments } }
}.getOrDefault(false)

private fun Path.segmentsOnRoot() = root to segments

// why: a root or an image that does not exist yet has no canonical form in Okio, so ".." is folded lexically (as File.canonicalPath does) and the nearest existing parent is resolved
private fun canonical(p: Path): Path = try {
    FileSystem.SYSTEM.canonicalize(p)
} catch (_: okio.IOException) {
    val absolute = if (p.isAbsolute) p else FileSystem.SYSTEM.canonicalize(".".toPath()) / p
    val folded = absolute.normalized()
    folded.parent?.let { canonical(it) / folded.name } ?: folded
}
