package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.getLimited
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone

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

private fun MManga.displayTitle(): String = title.ifBlank { chapterPath(url).trim('/') }.ifBlank { url }

/** Reads [bytes] as a Mihon backup and writes nothing; throws [BackupRejected] when it is not one. */
public suspend fun Library.previewMihon(bytes: ByteArray): MihonPreview = withContext(defaultDispatcher) { MihonPreview(decodeMihonBackup(bytes)) }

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

/** Each source's match: by the host of its base URL in [hosts], else by name, else null. */
public suspend fun Library.matchMihonSources(preview: MihonPreview, hosts: SourceHosts?): Map<Long, SourcePick?> {
    val exts = db.extensions().list().mapNotNull { e ->
        val m = runCatching { e.parsedManifest() }.getOrNull() ?: return@mapNotNull null
        ExtensionDomains(e.id, m.name, m.domains, m.sources.map { it.name })
    }
    return preview.sources.associate { s ->
        val byHost = hosts?.baseUrls?.get(s.id)?.let { matchByHost(it, exts) }
        val pick = if (byHost != null) {
            SourcePick(byHost, SourceMatch.DOMAIN)
        } else {
            matchByName(s.name, exts)?.let { SourcePick(it, SourceMatch.NAME) }
        }
        s.id to pick
    }
}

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

private class ResolvedWork(val source: String, val seriesId: String, val link: String, val manga: MManga)

private fun absoluteLink(base: String, url: String): String = if (url.startsWith("http://") || url.startsWith("https://")) url else base.trimEnd('/') + "/" + url.trimStart('/')

/** Merges the library of [preview] into the tracked works as [mapping] says, without loading any chapter list (docs/backup.md). */
public suspend fun Library.importMihon(preview: MihonPreview, mapping: MihonMapping): MihonImportResult {
    val installed = db.extensions().list().associateBy { it.id }
    val sourceNames = preview.sources.associate { it.id to it.name }
    val zone = TimeZone.currentSystemDefault()
    val notImported = mutableListOf<NotImported>()
    val resolved = mutableListOf<ResolvedWork>()
    for (m in preview.favorites) {
        val name = sourceNames[m.source] ?: "Source ${m.source}"
        val ext = mapping.sources[m.source]?.let { installed[it] }
        if (ext == null) {
            notImported += NotImported(m.displayTitle(), name, NotImportedReason.NO_SOURCE)
            continue
        }
        val domain = runCatching { ext.parsedManifest().domains.firstOrNull() }.getOrNull()
        val base = mapping.baseUrls[m.source] ?: domain?.let { "https://$it" }
        val link = if (base == null && !(m.url.startsWith("http://") || m.url.startsWith("https://"))) null else absoluteLink(base.orEmpty(), m.url)
        val id = if (link == null || "resolveUrl" !in ext.code) {
            null
        } else {
            try {
                callSourceOrNull(ext.id) { it.resolveUrl(link) }?.takeIf { it.kind == UrlKind.SERIES && it.id.isNotBlank() }?.id
            } catch (e: CancellationException) {
                throw e
            } catch (ignored: Exception) {
                null
            }
        }
        if (id == null || link == null) {
            notImported += NotImported(m.displayTitle(), name, NotImportedReason.NOT_RECOGNISED)
            continue
        }
        resolved += ResolvedWork(ext.id, id, link, m)
    }

    val now = clock()
    var added = 0
    var merged = 0
    var pendingChapters = 0
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val written = mutableListOf<TrackedWork>()
            for (w in resolved) {
                val m = w.manga
                val inCategories = preview.categories.filter { it.order in m.categories }
                val status = inCategories.firstNotNullOfOrNull { (mapping.categories[it.order] as? CategoryTarget.Status)?.status }
                    ?: m.tracking.firstNotNullOfOrNull { trackerStatus(it.syncId, it.status) }
                    ?: if (m.chapters.any { it.read }) TrackStatus.CURRENT else TrackStatus.PLANNED
                val tags = inCategories.mapNotNull { (mapping.categories[it.order] as? CategoryTarget.Tag)?.name?.trim()?.takeIf(String::isNotEmpty) }
                val score = m.tracking.firstNotNullOfOrNull { trackerScore(it.syncId, it.score) }
                val started = m.tracking.firstNotNullOfOrNull { trackerDate(it.startedReadingDate, zone) }
                val finished = m.tracking.firstNotNullOfOrNull { trackerDate(it.finishedReadingDate, zone) }
                val old = db.tracked().get(w.source, w.seriesId)
                val row = if (old == null) {
                    added++
                    TrackedWork(
                        w.source, w.seriesId, ContentType.COMIC, m.displayTitle(), w.link, m.thumbnailUrl, status, score,
                        startedOn = started, finishedOn = finished, addedAtMillis = if (m.dateAdded > 0) m.dateAdded else now, updatedAtMillis = now,
                    ).withTags(tags.distinct().sortedBy { it.lowercase() })
                } else {
                    merged++
                    val next = old.withTags((old.tagList + tags).distinct().sortedBy { it.lowercase() })
                        .copy(score = old.score ?: score, startedOn = old.startedOn ?: started, finishedOn = old.finishedOn ?: finished)
                    if (next != old) next.copy(updatedAtMillis = now) else old
                }
                db.tracked().upsert(row)
                written += row

                val pending = m.chapters.filter { (it.read || it.lastPageRead > 0) && it.url.isNotBlank() }.map { c ->
                    PendingProgress(
                        w.source,
                        w.seriesId,
                        chapterPath(c.url),
                        c.chapterNumber.takeIf { it >= 0 }?.toDouble(),
                        c.name,
                        finished = c.read,
                        page = if (c.read) 0 else c.lastPageRead.toInt(),
                        addedAtMillis = now,
                    )
                }
                pendingChapters += db.pendingProgress().insertIgnore(pending).count { it != -1L }

                val key = LocalKeys.tracked(w.source, w.seriesId)
                for (t in m.tracking) {
                    val scheme = trackerScheme(t.syncId)
                    val remote = t.remoteId
                    if (scheme != null && remote != null && db.externalIds().get(key, scheme) == null) {
                        db.externalIds().put(ExternalId(key, scheme, remote, ExternalIdOrigin.USER, confirmed = true, updatedAtMillis = now))
                    }
                }
                db.trackerRecords().upsertAll(
                    m.tracking.map { t ->
                        TrackerRecord(
                            w.source, w.seriesId, trackerService(t.syncId), t.remoteId.orEmpty(), t.libraryId.takeIf { it > 0 }, t.title, t.trackingUrl,
                            t.status, t.score.takeIf { it.isFinite() }?.toDouble() ?: 0.0, t.lastChapterRead.toDouble(), t.totalChapters,
                            trackerDate(t.startedReadingDate, zone), trackerDate(t.finishedReadingDate, zone), now,
                        )
                    },
                )
            }
            // why: one grouped count per source instead of a history scan per work
            for (source in written.map { it.source }.distinct()) {
                val counts = db.tracked().finishedEntriesBySeries(source).associate { it.seriesId to it.n }
                for (row in written.filter { it.source == source }) {
                    val progress = counts[row.seriesId] ?: 0
                    if (progress != row.progress) db.tracked().upsert(row.copy(progress = progress))
                }
            }
        }
    }

    // why: only the rows are written; the next refresh round loads each followed series, so the import never waits on a source
    val followed = if (mapping.follow && resolved.isNotEmpty()) {
        subscriptions.importAll(
            resolved.map { w ->
                Subscription(w.source, w.seriesId, w.manga.displayTitle(), url = w.link, avatar = w.manga.thumbnailUrl, kind = SubscriptionKind.SERIES)
            },
        ).added
    } else {
        0
    }
    return MihonImportResult(added, merged, followed, pendingChapters, notImported)
}
