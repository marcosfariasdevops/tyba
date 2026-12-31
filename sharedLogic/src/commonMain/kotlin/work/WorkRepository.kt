package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * What a page shows of works with several sources (ADR 0030): a work and its merged entries, what a source would bring to it, and which works
 * look like the same one or like another format of it. It joins nothing by itself: [WorkSourceRepository] does, when the user says so.
 */
public interface WorkRepository {
    /** The work that [key] is a source of; null while the app has nothing of it: neither saved, followed, joined nor in a media link. */
    public fun work(key: WorkKey): Flow<Work?>

    /**
     * The entries of the work that [key] is a source of, those of the sources read so far. Each source is read to its end once per collection, and a
     * new order or an entry placed by hand reads none again. Each value of [retries] reads those that failed
     * again, whose kept entries stay until the answer. Never throws for a source.
     */
    public fun entries(key: WorkKey, retries: Flow<*> = emptyFlow<Unit>()): Flow<WorkEntries>

    /** The entries the work of [home] would have with [source] added, before [WorkSourceRepository.addSource]; it writes nothing. */
    public suspend fun preview(home: WorkKey, source: WorkKey): SourcePreview

    /** Every two works that look like the same one, those with the strongest evidence first, then by title. */
    public fun suggestions(): Flow<List<WorkSuggestion>>

    /** The [suggestions] of the work of [series], which need not be saved yet. */
    public fun suggestions(series: WorkSourceInfo): Flow<List<WorkSuggestion>>

    /** The works that look like the work of [series] in another format, those of a media link with it first, then by title. */
    public fun related(series: WorkSourceInfo): Flow<List<Work>>

    /** Never suggests the works of [suggestions] as one again, here and on every synced device. */
    public suspend fun keepSeparate(suggestions: Collection<WorkSuggestion>)

    /** The pairs that would be [suggestions] had the user not kept them separate, in the same order. */
    public fun keptSeparate(): Flow<List<WorkSuggestion>>

    /** Takes back [keepSeparate] for [suggestions], here and on every synced device. */
    public suspend fun suggestAgain(suggestions: Collection<WorkSuggestion>)
}
