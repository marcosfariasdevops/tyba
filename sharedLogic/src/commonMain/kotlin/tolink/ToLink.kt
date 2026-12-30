package io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingFind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.SavedImport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** A series of the extension [source] that a [PendingWork] can be linked to. [entries]: how many episodes or chapters it says it has. */
public data class LinkTarget(val source: String, val seriesId: String, val type: ContentType, val title: String, val url: String, val poster: String? = null, val entries: Int? = null)

/** Why a [WorkFind] is the work. */
public sealed interface FindEvidence {
    /** Both have the same id in the catalogue [scheme], such as `mal`. */
    public data class SameId(val scheme: String) : FindEvidence

    /** The other app had the work from this very page. */
    public data object SamePage : FindEvidence
}

/** What one source has for a [PendingWork]. [sourceKey] names the source as `sourceKey` does. */
public data class WorkFind(
    val target: LinkTarget,
    val sourceKey: String,
    val evidence: FindEvidence,
    val year: Int? = null,
    val contentRating: ContentRating? = null,
)

/**
 * A work that waits for a source, with what the installed ones have for it, in the user's order of sources: the first is the one offered. [refused]:
 * what they have that the user said it is not, which still says how the work is rated.
 */
public data class WaitingWork(val work: PendingWork, val finds: List<WorkFind>, val refused: List<WorkFind> = emptyList())

/** The search for the waiting works while it runs: [extensions] are asked, and [done] of [total] works wait for no more answers in this round. */
public data class Looking(val extensions: Int, val done: Int, val total: Int)

/** What [ToLinkRepository.link] did to [count] works, for [ToLinkRepository.undo]. */
public class LinkedWorks internal constructor(internal val works: List<LinkedWork>) {
    public val count: Int get() = works.size
}

/** [row]: the saved work once every work of the same call was linked. */
internal class LinkedWork(val waiting: WaitingRows, val saved: SavedImport, val row: TrackedWork)

/** What the user took off the list, for [ToLinkRepository.restore]. */
public class RemovedWork internal constructor(internal val rows: WaitingRows)

/** What the user said is not the work, for [ToLinkRepository.offerAgain]: each work's refused series from before. */
public class RefusedFinds internal constructor(internal val before: Map<String, String>)

/** Everything kept of one [PendingWork]. */
internal class WaitingRows(val work: PendingWork, val marks: List<PendingProgress> = emptyList(), val records: List<TrackerRecord> = emptyList(), val finds: List<PendingFind> = emptyList())

/**
 * Library › To link (docs/library.md): the works an import brought that no source here had. Installed extensions are searched for each, and a
 * series is only offered, never linked, until the user confirms it. Koin builds it in `repositoryModule`.
 */
public interface ToLinkRepository {
    /** The works that wait, by title; those the user refused are not among their finds. */
    public fun works(): Flow<List<WaitingWork>>

    /** The search that runs now; null when none does. */
    public val looking: StateFlow<Looking?>

    /** Searches for the works that wait whenever one is added or an extension is installed, until cancelled. Each source is asked once for each work. */
    public suspend fun run()

    /** Whether the user has saved the work that the series is a source of. */
    public suspend fun isSaved(source: String, seriesId: String): Boolean

    /**
     * Links each work, by its id, to a series, and takes it off the list. A series that is not saved is saved with the work's status, score,
     * progress, dates, tags and notes; one that is keeps what it has, and only gets the score and dates it lacks, the tags, and marks past its progress.
     */
    public suspend fun link(targets: Map<String, LinkTarget>): LinkedWorks

    /** Puts [linked] back on the list and takes its marks off the series. A work changed since then stays linked. */
    public suspend fun undo(linked: LinkedWorks)

    /** Takes everything found for the works [ids] back and never offers it for them again. */
    public suspend fun refuse(ids: Set<String>): RefusedFinds

    /** The undo of [refuse]. */
    public suspend fun offerAgain(refused: RefusedFinds)

    /** Takes the work off the list without linking it; null when it is not there. */
    public suspend fun remove(id: String): RemovedWork?

    public suspend fun restore(removed: RemovedWork)
}

/** [item], a result of a search of [source], as what a work can be linked to. */
public fun linkTargetOf(source: String, item: Item): LinkTarget = LinkTarget(source, item.id, item.type, item.title, item.url, item.thumbnail)

/** The id of the extension [PendingFind.source] is a source of. */
internal val PendingFind.extensionId: String get() = parseSourceKey(source).first
