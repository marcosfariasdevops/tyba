package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import kotlinx.coroutines.flow.Flow

/** A series or comic of a source, with what the source says of it, to join to a work. */
public data class WorkSourceInfo(val key: WorkKey, val name: String, val url: String, val poster: String?, val type: ContentType)

/** The sources of each work and where the user put their entries (ADR 0030). Any source's key names its work. */
public interface WorkSourceRepository {
    /** The sources of [work], preferred first; empty when it was never joined with another. */
    public fun sources(work: WorkKey): Flow<List<WorkSource>>

    /**
     * Joins the work of [other], with all its sources, into the work of [into], after its own. The row of [into] in the lists wins: its empty
     * fields fill from the one of [other], the tags are united, the notes appended and the earliest start date kept, and the progress is counted
     * over all the sources. The grouping with the own volumes, the cover, and each tracker's id and record come from [other] where [into] has
     * none. What [other] had saved also stays under its own key, out of sight, so [removeSource] gives it back.
     * False, with nothing written, when the two are not of one content type, or when one is a film, which is one video and has no entries to match.
     */
    public suspend fun join(into: WorkSourceInfo, other: WorkSourceInfo): Boolean

    /** Joins [source] alone to the work of [home], as [join] does, and takes it out of the work it was in. */
    public suspend fun addSource(home: WorkSourceInfo, source: WorkSourceInfo): Boolean

    /**
     * Takes [source] out of the work of [home]; nothing happens when it is not of that work or is its only source. When it is the home, what is
     * saved of the work moves to the next source: status, score, dates, notes, tags and progress, grouping and own volumes, cover, tracker records and
     * tracker ids. The chapters moved by hand into an own volume keep the ids of [source], which the next source does not know. History, imported
     * progress waiting for its chapters, and the follow stay with [source]; the work goes on being followed, on another source when [source] was the only
     * one followed. The entries finished on [source] alone stay finished in the work, as marks that wait for the entries of the home it is left with.
     */
    public suspend fun removeSource(home: WorkKey, source: WorkKey)

    /** Puts the sources of the work of [home] in [order], the first being the preferred one; those left out go last, in the order they had. */
    public suspend fun reorder(home: WorkKey, order: List<WorkKey>)

    /** Puts [entry] of the series [seriesId] at [place] in its work, or apart from every other entry when the place has no number. */
    public suspend fun placeEntry(entry: EntryKey, seriesId: String, place: EntryPlace)

    /** Puts [entry] back where its source says. */
    public suspend fun clearPlace(entry: EntryKey)
}
