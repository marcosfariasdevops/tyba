package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem

/** Results as they are listed, and the [SearchPage.groups] they came in. */
internal class MergedSearch(val items: List<SourcedItem> = emptyList(), val groups: List<String> = emptyList()) {
    /** Without the sources that [keep] refuses. */
    fun only(keep: (String) -> Boolean): MergedSearch = MergedSearch(items.filter { keep(it.key) }, groups.filter(keep))
}

/** A merge that only adds to what is [shown], which keeps its order, so nothing on screen moves. [idSpace] gives a source's id space and is asked once for each. */
internal class SearchMerge(private val shown: MergedSearch, private val idSpace: suspend (String) -> String) {
    private val items = ArrayList(shown.items)
    private val groups = LinkedHashSet(shown.groups)
    private val spaces = HashMap<String, String>()
    private var known: HashSet<Pair<String, String>>? = null

    val merged: MergedSearch get() = MergedSearch(items.toList(), groups.toList())

    /** Adds the items of [lists] (source key to items) that are not here yet, interleaved in the given order and de-duplicated by (id space, id). */
    suspend fun add(lists: List<Pair<String, List<SourcedItem>>>) {
        val id = { i: SourcedItem -> (spaces[i.source] ?: i.source) to i.item.id }
        prepare(lists.map { it.first })
        val here = known ?: run {
            read(shown.items.map { it.source })
            shown.items.mapTo(HashSet(), id).also { known = it }
        }
        val added = dedupe(interleave(lists.map { it.second }), id).filter { here.add(id(it)) }
        items += added
        val from = added.mapTo(HashSet()) { it.key }
        lists.forEach { (key, _) -> if (key in from) groups += key }
    }

    /** Reads the id spaces of the sources [keys] ahead of their results. */
    suspend fun prepare(keys: List<String>): Unit = read(keys.map { parseSourceKey(it).first })

    private suspend fun read(sources: List<String>) = sources.forEach { if (it !in spaces) spaces[it] = idSpace(it) }
}

/**
 * One round of a search over [sources] through [cache]: the first page of each source that is not fresh there, or with [more] the next page of each with a cursor.
 * With [streamed] the results already listed keep their places in the first round too. Used from one coroutine, as the cache is.
 */
internal class SearchRound(
    private val cache: SearchCache,
    private val query: String,
    private val sources: List<String>,
    private val more: Boolean,
    streamed: Boolean,
    idSpace: suspend (String) -> String,
) {
    /** The sources to ask, each with the cursor to ask from. */
    val targets: List<Pair<String, String?>> = if (more) {
        sources.mapNotNull { s -> cache.entry(query, s)?.nextCursor?.let { s to it } }
    } else {
        sources.filter { !cache.isFresh(query, it) }.map { it to null }
    }
    private val rank = targets.withIndex().associate { (i, t) -> t.first to i }
    private val failures = HashMap<String, SourceResult>()
    private val merge: SearchMerge

    init {
        if (!more) targets.forEach { (s, _) -> cache.remove(query, s) }
        val shown = if (more || streamed) cache.merged(query, sources) else MergedSearch()
        merge = SearchMerge(if (more) shown else shown.only { it !in rank }, idSpace)
    }

    private fun held() = sources.mapNotNull { s -> cache.entry(query, s)?.let { s to it } }

    /** Gets ready to list what the [targets] answer, while they are out. */
    suspend fun prepare(): Unit = merge.prepare(targets.map { it.first })

    /** Lists everything the cache holds for the round's sources that is not listed yet. */
    suspend fun listHeld(): Unit = merge.add(held().map { (s, e) -> s to e.items })

    /** Lists what [answers] brought; [store] keeps it. */
    suspend fun list(answers: List<SourceResult>): Unit = merge.add(answers.sortedBy { rank.getValue(it.key) }.map { it.key to it.sourced() })

    /** Keeps an answer in the cache, or its failure for this round's pages. */
    fun store(answer: SourceResult) {
        if (answer.error != null) {
            failures[answer.key] = answer
            return
        }
        val e = cache.entry(query, answer.key)
        if (more && e != null) {
            e.items += answer.sourced()
            e.nextCursor = answer.cursor
        } else {
            cache.put(query, answer.key, answer.sourced(), answer.cursor)
        }
    }

    /** What is listed now, with this round's failures so far. */
    fun page(): SearchPage {
        val merged = merge.merged
        cache.putMerged(query, sources, merged)
        val failed = targets.mapNotNull { failures[it.first] }
        return SearchPage(
            merged.items,
            held().mapNotNull { (s, e) -> e.nextCursor?.let { s to it } }.toMap(),
            failed.mapNotNull { r -> r.error?.let { r.key to it } }.toMap(),
            failed.mapNotNull { r -> r.errorCause?.let { r.key to it } }.toMap(),
            merged.groups,
        )
    }
}
