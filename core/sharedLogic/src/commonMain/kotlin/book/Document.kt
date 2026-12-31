package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

private val urlScheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

internal fun String.isWebUrl(): Boolean = startsWith("http://", ignoreCase = true) || startsWith("https://", ignoreCase = true)

/** The document of an opened EPUB: each spine item through htmlBlocks, the TOC mapped to chapters and blocks (docs/reader.md). */
public fun readEpub(pkg: EpubPackage): BookDocument {
    val tocTitles = HashMap<String, String>()
    for (t in pkg.toc) {
        val _ = tocTitles.getOrPut(t.href.substringBefore('#')) { t.title }
    }
    val chapters = pkg.spine.map { href -> readEpubChapter(pkg, href, tocTitles[href]) }
    val index = pkg.spine.withIndex().associate { (i, h) -> h to i }
    val mapped = pkg.toc.mapNotNull { t ->
        val chapter = index[t.href.substringBefore('#')] ?: return@mapNotNull null
        val frag = t.href.substringAfter('#', "")
        TocEntry(t.title, chapter, chapters[chapter].anchors[frag] ?: 0, t.depth)
    }
    val toc = mapped.ifEmpty { chapters.mapIndexedNotNull { i, c -> c.title?.let { TocEntry(it, i) } } }
    return BookDocument(pkg.title, pkg.authors, pkg.language, pkg.description, chapters, toc, pkg.rightToLeft)
}

private fun readEpubChapter(pkg: EpubPackage, href: String, tocTitle: String?): BookChapter {
    val parsed = try {
        htmlBlocks(pkg.text(href)) { raw -> epubTarget(pkg, href, raw) }
    } catch (e: BookRejected) {
        if (e.reason == BookRejection.TOO_LARGE) throw e
        null
    }
    return BookChapter(
        href,
        tocTitle ?: parsed?.title,
        parsed?.blocks.orEmpty(),
        parsed?.anchors.orEmpty(),
        parsed?.anchorEnds.orEmpty(),
        parsed?.noteAnchors.orEmpty(),
    )
}

private fun epubTarget(pkg: EpubPackage, chapter: String, raw: String): String? {
    val t = raw.trim()
    return when {
        t.isWebUrl() -> t
        urlScheme.containsMatchIn(t) -> null
        else -> resolveHref(chapter, t)?.takeIf { pkg.has(it.substringBefore('#')) }
    }
}
