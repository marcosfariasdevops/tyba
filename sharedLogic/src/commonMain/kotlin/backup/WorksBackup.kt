package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

/**
 * The library of a comic or anime app, in one shape for every app whose works go through the mapping step (docs/backup.md). [categories] are in
 * the order the app shows them, and [BackupWork.categories] names them by [MCategory.order]. A repeated work counts once.
 */
internal class WorksBackup(val app: ForeignApp, works: List<BackupWork>, categories: List<MCategory>, val sources: List<MSource>, val repos: List<MihonRepo> = emptyList()) {
    val works: List<BackupWork> = works.distinctBy { it.entry.source to it.entry.url }
    val categories: List<MCategory> = categories.distinctBy { it.order }
}

/** A work of the library. [place]: how far it was read, for an app that keeps only that instead of a mark for each chapter. */
internal class BackupWork(val type: ContentType, val entry: MManga, val categories: Set<Long>, private val place: ListPlace? = null) {
    /** Its chapters or episodes, as far as the backup has them. */
    val chapters: List<MChapter> get() = place?.marks() ?: entry.chapters
}

/** A place in a list of chapters by its 1-based [position]: every chapter before it was read, and it was too when [finished], else up to [page]. */
internal data class ListPlace(val position: Int, val finished: Boolean, val page: Long) {
    // why: made when they are written and not kept, since a library can have hundreds of thousands
    fun marks(): List<MChapter> = (1..position).map { n ->
        val read = n < position || finished
        MChapter(url = "$PLACE_LINK$n", read = read, lastPageRead = if (read) 0 else page, chapterNumber = n.toFloat())
    }
}

// why: the mark's key; no chapter has such a link, so the mark finds its chapter by number only
private const val PLACE_LINK = "place|"

/** The library of a Mihon backup, and of one of Aniyomi or Anikku, which add anime to it. */
internal fun MBackup.toWorks(): WorksBackup {
    val comicCategories = categories.sortedBy { it.order }
    // why: Aniyomi numbers the categories of anime and manga apart, and two of one name become one list here anyway
    val free = (comicCategories.lastOrNull()?.order ?: -1) + 1
    val keys = LinkedHashMap<Long, MCategory>()
    animeCategories.sortedBy { it.order }.forEachIndexed { i, c ->
        keys[c.order] = comicCategories.firstOrNull { it.name == c.name } ?: MCategory(c.name, free + i)
    }
    val comics = manga.filter { it.favorite }.map { BackupWork(ContentType.COMIC, it, it.categories.toSet()) }
    val series = anime.filter { it.favorite }.map { a -> BackupWork(ContentType.VIDEO, a, a.categories.mapNotNullTo(LinkedHashSet()) { keys[it]?.order }) }
    return WorksBackup(
        app = if (hasAnime) ForeignApp.ANIYOMI else ForeignApp.MIHON,
        works = comics + series,
        categories = comicCategories + keys.values,
        sources = brokenSources + sources + animeSources,
        // why: in the older layout of Aniyomi the field of the repositories holds the installed extensions, by package name
        repos = (repos + animeRepos).filter { webAddress(it.baseUrl) != null }.distinctBy { it.baseUrl }.map { MihonRepo(it.baseUrl.trimEnd('/').removeSuffix("/index.min.json"), it.name) },
    )
}

/** The library in the file [name], for the apps whose backup goes through the mapping step; null for any other file. */
internal fun readWorksBackup(name: String, bytes: ByteArray): WorksBackup? = when {
    isMihonBackup(name) || looksLikeMihonBackup(bytes) -> decodeMihonBackup(bytes).toWorks()
    else -> ImportFile(bytes, name = name).use { file -> if (looksLikeKotatsu(file)) readKotatsu(file) else null }
}
