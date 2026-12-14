package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.getLimited
import kotlinx.coroutines.CancellationException

/** A category of a Mihon backup: [order] is its id in the backup, [works] how many library works are in it. */
public data class MihonCategory(val order: Long, val name: String, val works: Int)

/** A Mihon source of the library's works; [name] from the backup's source list, else "Source <id>". [titles]: its works, for the not-imported list. */
public data class MihonSource(val id: Long, val name: String, val titles: List<String>)

/** An extension repo the backup lists. */
public data class MihonRepo(val url: String, val name: String)

/** A read Mihon backup, waiting for the mapping; nothing is written. Only works in the library (favorites) count. */
public class MihonPreview internal constructor(internal val backup: MBackup) {
    internal val favorites: List<MManga> = backup.manga.filter { it.favorite }.distinctBy { it.source to it.url }

    /** How many works the library has. */
    public val works: Int = favorites.size

    /** The backup's categories, by order. */
    public val categories: List<MihonCategory> = backup.categories.sortedBy { it.order }.map { c ->
        MihonCategory(c.order, c.name, favorites.count { c.order in it.categories })
    }

    private val sourceNames: Map<Long, String> = (backup.brokenSources + backup.sources).filter { it.name.isNotBlank() }.associate { it.sourceId to it.name }

    /** The sources of library works only, by name. */
    public val sources: List<MihonSource> = favorites.groupBy { it.source }
        .map { (id, ms) -> MihonSource(id, sourceNames[id] ?: "Source $id", ms.map { it.displayTitle() }) }
        .sortedBy { it.name.lowercase() }

    /** The extension repos the backup lists. */
    public val repos: List<MihonRepo> = backup.repos.filter { it.baseUrl.isNotBlank() }.map { MihonRepo(it.baseUrl, it.name) }
}

internal fun MManga.displayTitle(): String = title.ifBlank { chapterPath(url).trim('/') }.ifBlank { url }

/** Base URL of each source id the fetched indexes list; [failed]: repos whose index could not be read. */
public data class SourceHosts(val baseUrls: Map<Long, String>, val failed: List<String>)

private const val INDEX_MAX = 8 * 1024 * 1024

/** Fetches each repo's index.min.json (data only, docs/backup.md); asked for by the user each time. */
public suspend fun Library.fetchMihonSourceHosts(repos: List<MihonRepo>): SourceHosts {
    val urls = LinkedHashMap<Long, String>()
    val failed = mutableListOf<String>()
    for (repo in repos) {
        val url = mihonIndexUrl(repo.url)
        if (url == null) {
            failed += repo.url
            continue
        }
        // why: the index is read as data only and nothing from the repo is run (docs/backup.md)
        try {
            urls.putAll(parseMihonIndex(http.getLimited(url, INDEX_MAX).decodeToString()))
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Exception) {
            failed += repo.url
        }
    }
    return SourceHosts(urls, failed)
}

/** How a source found its extension. */
public enum class SourceMatch { DOMAIN, NAME, PICKED }

/** The extension a source goes to and how it was chosen. */
public data class SourcePick(val extensionId: String, val match: SourceMatch)

/** An installed extension a source can go to. */
public data class ImportExtension(val id: String, val name: String)

/** The installed extensions a source can go to, by name; local ones too. */
public suspend fun Library.importExtensions(): List<ImportExtension> = db.extensions().list().map { ImportExtension(it.id, it.name) }.sortedBy { it.name.lowercase() }

/** What a Mihon category becomes. */
public sealed interface CategoryTarget {
    /** A personal tag of this name. */
    public data class Tag(val name: String) : CategoryTarget

    /** The list the works go to. */
    public data class Status(val status: TrackStatus) : CategoryTarget

    /** Nothing. */
    public data object Skip : CategoryTarget
}

/** Every category as a new tag of the same name (docs/backup.md). */
public fun MihonPreview.defaultCategoryTargets(): Map<Long, CategoryTarget> = categories.associate { it.order to CategoryTarget.Tag(it.name) }

/** [sources]: Mihon source id to extension id, null or absent to skip. [baseUrls]: from [fetchMihonSourceHosts]. */
public data class MihonMapping(
    val categories: Map<Long, CategoryTarget>,
    val sources: Map<Long, String?>,
    val baseUrls: Map<Long, String> = emptyMap(),
    val follow: Boolean = true,
)

/** Why a work was left out. */
public enum class NotImportedReason { NO_SOURCE, NOT_RECOGNISED }

/** A work the import left out, with the name of its Mihon source. */
public data class NotImported(val title: String, val source: String, val reason: NotImportedReason)

/** [added] new tracked works, [merged] works tracked already, [pendingChapters] chapter marks waiting for their chapter list. */
public data class MihonImportResult(val added: Int, val merged: Int, val followed: Int, val pendingChapters: Int, val notImported: List<NotImported>)

internal class ResolvedWork(val source: String, val seriesId: String, val link: String, val manga: MManga)

internal fun absoluteLink(base: String, url: String): String = if (url.startsWith("http://") || url.startsWith("https://")) url else base.trimEnd('/') + "/" + url.trimStart('/')
