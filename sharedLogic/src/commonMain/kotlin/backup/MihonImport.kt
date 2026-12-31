package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.waitingId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ImportedWork
import kotlinx.datetime.TimeZone

/**
 * A category of a Mihon backup: [order] is its id in the backup, [works] how many library works are in it. [type]: what they are, for the words
 * of the statuses; null when they are both comics and video series.
 */
public data class MihonCategory(val order: Long, val name: String, val works: Int, val type: ContentType? = ContentType.COMIC)

/** A Mihon source of the library's works; [name] from the backup's source list, else "Source <id>". [titles]: its works, for the not-imported list. */
public data class MihonSource(val id: Long, val name: String, val titles: List<String>)

/** An extension repo the backup lists. */
public data class MihonRepo(val url: String, val name: String)

/**
 * A read backup of Mihon, or of another app whose works go through the same mapping ([app]), waiting for it; nothing is written. Only works in the
 * library (favorites) count.
 */
public class MihonPreview internal constructor(internal val backup: WorksBackup) {
    /** The app the backup is of. */
    public val app: ForeignApp = backup.app

    /** How many works the library has. */
    public val works: Int = backup.works.size

    /** The backup's categories, in its order. */
    public val categories: List<MihonCategory> = backup.categories.map { c ->
        val held = backup.works.filter { c.order in it.categories }
        val types = held.map { it.type }.distinct()
        MihonCategory(c.order, c.name, held.size, if (types.isEmpty()) ContentType.COMIC else types.singleOrNull())
    }

    private val sourceNames: Map<Long, String> = backup.sources.filter { it.name.isNotBlank() }.associate { it.sourceId to it.name }

    /** The sources of library works only, by name. */
    public val sources: List<MihonSource> = backup.works.groupBy { it.entry.source }
        .map { (id, ws) -> MihonSource(id, sourceNames[id] ?: "Source $id", ws.map { it.entry.displayTitle() }) }
        .sortedBy { it.name.lowercase() }

    /** The extension repos the backup lists. */
    public val repos: List<MihonRepo> = backup.repos

    /** For each source whose works have a whole address in the backup, the address of one of them. */
    internal val links: Map<Long, String> = backup.works.mapNotNull { w -> webAddress(w.entry.url)?.let { w.entry.source to it } }.asReversed().toMap()
}

internal fun MManga.displayTitle(): String = title.ifBlank { chapterPath(url).trim('/') }.ifBlank { url }

/** Base URL of each source id the fetched indexes list; [failed]: repos whose index could not be read. */
public data class SourceHosts(val baseUrls: Map<Long, String>, val failed: List<String>)

/** How a source found its extension. */
public enum class SourceMatch { DOMAIN, NAME, PICKED }

/** The extension a source goes to and how it was chosen. */
public data class SourcePick(val extensionId: String, val match: SourceMatch)

/** An installed extension a source can go to. */
public data class ImportExtension(val id: String, val name: String)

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

/** [sources]: Mihon source id to extension id, null or absent to skip. [baseUrls]: from [ExtensionRepository.fetchMihonSourceHosts]. */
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

/**
 * [added] new tracked works, [merged] works tracked already, [pendingChapters] chapter marks waiting for their chapter list. The works of
 * [notImported] wait in Library › To link, where [toLink] of them are new.
 */
public data class MihonImportResult(val added: Int, val merged: Int, val followed: Int, val pendingChapters: Int, val notImported: List<NotImported>, val toLink: Int = 0)

internal class ResolvedWork(val source: String, val seriesId: String, val link: String, val work: BackupWork)

internal fun absoluteLink(base: String, url: String): String = if (url.startsWith("http://") || url.startsWith("https://")) url else base.trimEnd('/') + "/" + url.trimStart('/')

/** The scheme and host of [url], a whole address. */
internal fun siteOf(url: String): String = url.substringBefore("://") + "://" + url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')

/** What the list of works without a source calls [work]: its source in the other app and its address there. */
internal fun MihonPreview.waitingIdOf(work: BackupWork): String = waitingId(app.label, work.type.name, work.entry.source.toString(), work.entry.url)

/** Its ids in the catalogues of the trackers it is on, by scheme. */
internal fun BackupWork.catalogueIds(): Map<String, String> {
    val linked = entry.tracking.mapNotNull { t -> trackerScheme(t.syncId)?.let { scheme -> t.remoteId?.let { scheme to it } } }
    // why: of two entries of one tracker the first counts
    return linked.asReversed().toMap()
}

/** This work as [mapping] says to save it, with its page here at [url]. A date counts from the start of its day in [zone]. */
internal fun BackupWork.imported(preview: MihonPreview, mapping: MihonMapping, url: String, zone: TimeZone, now: Long): ImportedWork {
    val chapters = this.chapters
    val targets = preview.categories.filter { it.order in categories }.map { mapping.categories[it.order] }
    return ImportedWork(
        type, entry.displayTitle(), url, entry.thumbnailUrl,
        status = targets.firstNotNullOfOrNull { (it as? CategoryTarget.Status)?.status }
            ?: entry.tracking.firstNotNullOfOrNull { trackerStatus(it.syncId, it.status) }
            ?: if (chapters.any { it.read }) TrackStatus.CURRENT else TrackStatus.PLANNED,
        score = entry.tracking.firstNotNullOfOrNull { trackerScore(it.syncId, it.score) },
        tags = targets.mapNotNull { (it as? CategoryTarget.Tag)?.name?.trim()?.takeIf(String::isNotEmpty) },
        startedOn = entry.tracking.firstNotNullOfOrNull { trackerDate(it.startedReadingDate, zone) },
        finishedOn = entry.tracking.firstNotNullOfOrNull { trackerDate(it.finishedReadingDate, zone) },
        addedAtMillis = if (entry.dateAdded > 0) entry.dateAdded else now,
        marks = chapters.filter { (it.read || it.lastPageRead > 0) && it.url.isNotBlank() }.map { it.mark(now) },
        ids = catalogueIds(),
        records = entry.tracking.map { it.record(zone, now) },
    )
}

private fun MChapter.mark(now: Long) = PendingProgress(
    source = "",
    seriesId = "",
    chapterPath(url),
    chapterNumber.takeIf { it >= 0 }?.toDouble(),
    name,
    finished = read,
    page = if (read) 0 else lastPageRead.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
    addedAtMillis = now,
)

private fun MTracking.record(zone: TimeZone, now: Long) = TrackerRecord(
    source = "", seriesId = "", trackerService(syncId), remoteId.orEmpty(), libraryId.takeIf { it > 0 }, title, trackingUrl,
    status, score.takeIf { it.isFinite() }?.toDouble() ?: 0.0, lastChapterRead.toDouble(), totalChapters,
    trackerDate(startedReadingDate, zone), trackerDate(finishedReadingDate, zone), now,
)
