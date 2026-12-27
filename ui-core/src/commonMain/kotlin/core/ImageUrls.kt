package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.fileUriPath
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.isTelegramPicture
import okio.Path
import okio.Path.Companion.toPath

/** Thrown for an image URL the app does not load. It extends [IllegalStateException] so the thumbnail ladder treats it as permanent and moves on. */
class BlockedImageUrl(data: String) : IllegalStateException("image URL not allowed: $data")

/**
 * Whether the image loader may load [data]: http(s) URLs, the pictures of the chosen Telegram channels ([TelegramPictures]), and local files only
 * under one of [roots].
 * Data the app made itself (bytes, null, resources, bitmaps) is not a URL and passes.
 */
fun imageAllowed(data: Any?, roots: List<Path>): Boolean = when (data) {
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
        scheme == "http" || scheme == "https" || isTelegramPicture(s) -> true
        scheme == "file" -> runCatching { fileUriPath(s).toPath() }.getOrNull()?.let { under(it, roots) } ?: false
        scheme == null || drive -> (s.startsWith("/") || drive) && under(s.toPath(), roots)
        else -> false
    }
}

// why: canonical paths stop ".." and symlink escapes, as in DownloadStore.managed
private fun under(f: Path, roots: List<Path>): Boolean = runCatching {
    val p = canonical(f).segmentsOnRoot()
    roots.any { r -> canonical(r).segmentsOnRoot().let { (root, segments) -> p.first == root && p.second.take(segments.size) == segments } }
}.getOrDefault(false)

private fun Path.segmentsOnRoot() = root to segments

// why: Okio's canonicalize needs the path to exist, so the path is walked one component at a time: an existing component is resolved (symlinks included) before the next one is read, so ".." after a link
// steps up from the link's target as the OS does, and never folds lexically across an existing component; a missing component is kept as it is
private fun canonical(p: Path): Path {
    val fs = systemFileSystem()
    var current = fs.canonicalize(if (p.isAbsolute) checkNotNull(p.root) else ".".toPath())
    for (c in p.segments) {
        when (c) {
            "", "." -> Unit

            ".." -> current = current.parent ?: current

            else -> {
                val candidate = current / c
                current = when {
                    fs.exists(candidate) -> fs.canonicalize(candidate)
                    fs.metadataOrNull(candidate)?.symlinkTarget != null -> throw okio.IOException("dangling link")
                    else -> candidate
                }
            }
        }
    }
    return current
}
